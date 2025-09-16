package club.nankai.mc.mamizou.dialogue.engine;

import club.nankai.mc.mamizou.api.AIApiClient;
import club.nankai.mc.mamizou.api.AIApiFactory;
import club.nankai.mc.mamizou.api.internal.AIErrorType;
import club.nankai.mc.mamizou.api.model.AIRequest;
import club.nankai.mc.mamizou.api.model.ChatMessage;
import club.nankai.mc.mamizou.core.events.GlobalEventBus;
import club.nankai.mc.mamizou.dialogue.api.DialogueEngine;
import club.nankai.mc.mamizou.dialogue.api.DialogueRequestHandle;
import club.nankai.mc.mamizou.dialogue.config.DialogueConfigStorage;
import club.nankai.mc.mamizou.dialogue.events.DialogueRequestSubmitted;
import club.nankai.mc.mamizou.dialogue.events.DialogueResponseReady;
import club.nankai.mc.mamizou.dialogue.model.ExtMessage;
import club.nankai.mc.mamizou.network.packet.AIResponsePacket;
import club.nankai.mc.mamizou.network.packet.SuggestedQuestionsPacket;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import club.nankai.mc.mamizou.storage.ConversationStorage;
import club.nankai.mc.mamizou.util.Log;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

/**
 * Server-side dialogue engine implementation:
 * - Manages per-(npcId, player) conversation context and request sequencing
 * - Concurrency safety: primarily achieved via local objects + ConcurrentMap + RequestRegistry
 * - NEW: concurrently generates suggested follow-up questions (SuggestedQuestionsPacket) to avoid empty suggestions
 */
public final class DialogueEngineImpl implements DialogueEngine {

    private final RequestRegistry registry = new RequestRegistry();
    private final Map<String, ConversationHistory> cache = new ConcurrentHashMap<>();
    private final ScheduledExecutorService cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "Mamizou-DialogueCleaner");
        t.setDaemon(true);
        return t;
    });
    private final SuggestionStrategy suggestionStrategy = new DefaultSuggestionStrategy();

    public DialogueEngineImpl() {
        cleaner.scheduleAtFixedRate(this::cleanHiddenAndStale, 60, 60, TimeUnit.SECONDS);
    }

    private String key(String npc, UUID p) {
        return npc + "|" + p;
    }

    @Override
    public DialogueRequestHandle submit(String npcId,
                                        UUID player,
                                        String userMessage,
                                        int clientRequestId,
                                        String systemPrompt) {
        ConversationHistory history = cache.computeIfAbsent(key(npcId, player),
                k -> ConversationHistory.load(npcId, player));
        boolean first = history.all().isEmpty();
        history.ensureSystem(systemPrompt);

        if (first) {
            if (userMessage == null || userMessage.isBlank()) {
                String playerName = resolvePlayerName(player);
                String intro = playerName + "要和你聊天，和他打个招呼吧。";
                history.addUser(intro);
                Log.debug("dialogue.intro (server injected) npc={} player={}", npcId, player);
            } else if (!userMessage.contains("要和你聊天") || !userMessage.contains("打个招呼吧")) {
                history.addUser(userMessage);
            } else {
                history.addUser(userMessage);
            }
        } else {
            if (userMessage != null && !userMessage.isBlank()) history.addUser(userMessage);
        }

        registry.register(npcId, player, clientRequestId);
        GlobalEventBus.post(new DialogueRequestSubmitted(npcId, player, clientRequestId, userMessage));

        // NEW: schedule suggestion generation in parallel (do not block the main response)
        scheduleSuggestions(npcId, player, clientRequestId, systemPrompt, userMessage, history);

        // Main response runs asynchronously
        sendAsync(npcId, player, clientRequestId, history);
        return new DialogueRequestHandle(npcId, player, clientRequestId, System.currentTimeMillis());
    }

    @Override
    public boolean cancel(String npcId, UUID player, int clientRequestId) {
        registry.cancel(npcId, player, clientRequestId);
        return true;
    }

    @Override
    public void reset(String npcId, UUID player) {
        cache.remove(key(npcId, player));
        ConversationStorage.delete(npcId, player);
        Log.debug("dialogue.reset npc={} player={}", npcId, player);
    }

    @Override
    public CompletableFuture<List<String>> requestSuggestions(String npcId,
                                                              UUID player,
                                                              String lastUserMessage,
                                                              String systemPrompt,
                                                              int relatedRequestId) {
        ConversationHistory history = cache.computeIfAbsent(key(npcId, player),
                k -> ConversationHistory.load(npcId, player));
        ApiConfigStorage.ApiConfig apiCfg = ApiConfigStorage.load();
        DialogueConfigStorage.DialogueConfig dlgCfg = DialogueConfigStorage.load();

        int pairs = dlgCfg.effectivePairs();
        List<ChatMessage> ctx = suggestionStrategy.buildContext(history, systemPrompt, lastUserMessage, pairs);
        ctx.add(new ChatMessage(ChatMessage.Role.user, """
                根据以上上下文，生成三个玩家可能继续提出的简短后续问题。
                只输出严格 JSON：{"questions":["问题1","问题2","问题3"]}，不添加其它文字。
                """));

        AIApiClient client = AIApiFactory.create(apiCfg);
        AIRequest req = AIRequest.builder()
                .addMessages(ctx)
                .mode(AIRequest.Mode.SUGGESTIONS)
                .maxTokens(96)
                .build();

        return client.chatAsync(req, apiCfg)
                .thenApply(r -> r.errorType == AIErrorType.NONE ? parseQuestions(r.content) : defaultSuggestions())
                .exceptionally(ex -> {
                    Log.warn("dlg.suggest.error npc={} ex={}", npcId, ex.toString());
                    return defaultSuggestions();
                });
    }

    /* ============================================================= */
    /* NEW: schedule suggestion generation (runs in parallel with main response) */
    /* ============================================================= */
    private void scheduleSuggestions(String npcId,
                                     UUID player,
                                     int requestId,
                                     String systemPrompt,
                                     String lastUserMessage,
                                     ConversationHistory historySnapshot) {
        try {
            // Copy the last user message for context (prevents races if history is modified later)
            String lastMsg = (lastUserMessage == null || lastUserMessage.isBlank())
                    ? extractLastUserMessage(historySnapshot)
                    : lastUserMessage;

            requestSuggestions(npcId, player, lastMsg, systemPrompt, requestId)
                    .thenAccept(list -> {
                        boolean latest = registry.isLatest(npcId, player, requestId);
                        boolean canceled = registry.isCanceled(npcId, player, requestId);
                        if (!latest || canceled) {
                            Log.debug("dlg.suggest.drop npc={} req={} latest={} canceled={}",
                                    npcId, requestId, latest, canceled);
                            return;
                        }
                        sendSuggestionsPacket(player, npcId, list, requestId);
                        Log.debug("dlg.suggest.sent npc={} req={} list={}", npcId, requestId, list);
                    })
                    .exceptionally(ex -> {
                        Log.warn("dlg.suggest.unexpected npc={} req={} ex={}", npcId, requestId, ex.toString());
                        return null;
                    });
        } catch (Exception e) {
            Log.warn("dlg.suggest.schedule.fail npc={} req={} ex={}", npcId, requestId, e.toString());
        }
    }

    private String extractLastUserMessage(ConversationHistory history) {
        List<ExtMessage> all = history.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            ChatMessage m = all.get(i).toChatMessage();
            if (m.getRole() == ChatMessage.Role.user) return m.getContent();
        }
        return "";
    }

    /* ============================================================= */

    private void sendAsync(String npcId, UUID player, int requestId, ConversationHistory history) {

        ApiConfigStorage.ApiConfig apiCfg = ApiConfigStorage.load();
        DialogueConfigStorage.DialogueConfig dlgCfg = DialogueConfigStorage.load();

        AIApiClient client = AIApiFactory.create(apiCfg);
        AIRequest req = AIRequest.builder()
                .addMessages(history.forModel())
                .mode(AIRequest.Mode.NORMAL)
                .build();

        client.chatAsync(req, apiCfg).thenAccept(resp -> {
            boolean latest = registry.isLatest(npcId, player, requestId);
            boolean canceled = registry.isCanceled(npcId, player, requestId);

            try {
                if (!latest) {
                    // Non-latest responses may still be cached as hidden: prevents players from seeing them when they roll back
                    if (!canceled
                            && resp.errorType == AIErrorType.NONE
                            && dlgCfg.keepHidden()
                            && resp.content != null && !resp.content.isBlank()) {
                        history.addAssistant(resp.content, true, false);
                    }
                    GlobalEventBus.post(new DialogueResponseReady(npcId, player, requestId,
                            canceled, resp.errorType, resp.content, true));
                    return;
                }

                if (!canceled && resp.errorType == AIErrorType.NONE) {
                    history.addAssistant(resp.content, false, true);
                    int mm = dlgCfg.max_messages != null ? dlgCfg.max_messages : apiCfg.effectiveMaxMessages();
                    int mc = dlgCfg.max_chars != null ? dlgCfg.max_chars : apiCfg.effectiveMaxChars();
                    history.trim(mm, mc);
                    history.save(npcId, player);
                }

                List<String> suggestions;
                if (canceled) {
                    suggestions = List.of();
                } else if (resp.suggestions != null && !resp.suggestions.isEmpty()) {
                    suggestions = resp.suggestions;
                } else {
                    // Main response didn't include suggestions -> allow client to use previously sent SuggestedQuestionsPacket
                    suggestions = List.of(); // leave empty to let client fallback
                }

                sendAIResponsePacket(player, new AIResponsePacket(
                        npcId,
                        canceled ? "" : resp.content,
                        suggestions,
                        requestId,
                        canceled,
                        resp.errorType.name(),
                        resp.errorMessage
                ));

                GlobalEventBus.post(new DialogueResponseReady(npcId, player, requestId,
                        canceled, resp.errorType, resp.content, false));
            } finally {
                registry.clearCancel(npcId, player, requestId);
            }
        }).exceptionally(ex -> {
            try {
                Log.warn("dlg.error npc={} req={} ex={}", npcId, requestId, ex.toString());
                sendAIResponsePacket(player, new AIResponsePacket(
                        npcId, "", defaultSuggestions(), requestId, false, AIErrorType.UNKNOWN.name(), "AI internal error"));
                GlobalEventBus.post(new DialogueResponseReady(npcId, player, requestId,
                        false, AIErrorType.UNKNOWN, "", false));
            } finally {
                registry.clearCancel(npcId, player, requestId);
            }
            return null;
        });
    }

    private void sendAIResponsePacket(UUID playerUuid, AIResponsePacket pkt) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer sp = server.getPlayerList().getPlayer(playerUuid);
        if (sp == null) return;
        PacketDistributor.sendToPlayer(sp, pkt);
    }

    // NEW: helper to send suggested questions packet
    private void sendSuggestionsPacket(UUID playerUuid,
                                       String npcId,
                                       List<String> qs,
                                       int requestId) {
        if (qs == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        ServerPlayer sp = server.getPlayerList().getPlayer(playerUuid);
        if (sp == null) return;
        PacketDistributor.sendToPlayer(sp,
                new SuggestedQuestionsPacket(npcId, qs, requestId));
    }

    private String resolvePlayerName(UUID playerUuid) {
        MinecraftServer srv = ServerLifecycleHooks.getCurrentServer();
        if (srv != null) {
            ServerPlayer sp = srv.getPlayerList().getPlayer(playerUuid);
            if (sp != null && sp.getGameProfile() != null) {
                String n = sp.getGameProfile().getName();
                if (n != null && !n.isBlank()) return n;
            }
        }
        return "玩家";
    }

    private List<String> parseQuestions(String content) {
        if (content == null) return defaultSuggestions();
        content = content.trim();
        int si = content.indexOf('{');
        int ei = content.lastIndexOf('}');
        if (si >= 0 && ei > si) {
            String json = content.substring(si, ei + 1);
            try {
                var obj = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
                if (obj.has("questions")) {
                    var arr = obj.getAsJsonArray("questions");
                    List<String> list = new ArrayList<>();
                    for (var el : arr) {
                        String q = el.getAsString().trim();
                        if (!q.isEmpty()) list.add(q);
                        if (list.size() >= 5) break;
                    }
                    if (list.size() >= 3) return list;
                }
            } catch (Exception ignored) {
            }
        }
        return defaultSuggestions();
    }

    private List<String> defaultSuggestions() {
        return List.of("你在这里有什么事吗？", "这里是什么地方？", "我可以问你一些问题吗？");
    }

    private void cleanHiddenAndStale() {
        try {
            DialogueConfigStorage.DialogueConfig cfg = DialogueConfigStorage.load();
            long ttl = cfg.hiddenTtlSec() * 1000L;
            for (ConversationHistory h : cache.values()) {
                h.pruneHiddenOlderThan(ttl);
            }
        } catch (Exception ignored) {
        }
    }
}