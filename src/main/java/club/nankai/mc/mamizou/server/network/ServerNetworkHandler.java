package club.nankai.mc.mamizou.server.network;

import club.nankai.mc.mamizou.dialogue.api.DialogueEngines;
import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.network.packet.*;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;
import club.nankai.mc.mamizou.storage.ConversationStorage;
import club.nankai.mc.mamizou.storage.NPCStorage;
import club.nankai.mc.mamizou.storage.NPCStorage.NPCDef;
import club.nankai.mc.mamizou.util.Log;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side network handling:
 * - Registers all C->S handlers and S->C declarations
 * - Responsible for broadcasting NPC definitions/deletions, API configs, conversation history, task logs, etc.
 * - Added: initial NPC definition sync on player login/interaction to prevent clients from missing skins/prompts after server restarts
 */
public final class ServerNetworkHandler {
    private static final Set<String> RECENTLY_DELETED = ConcurrentHashMap.newKeySet();

    /* ==================== Permission checks ==================== */
    /**
     * World-wide bounding box (used to scan all NPC entities)
     */
    private static final AABB WORLD_BOUNDS = new AABB(-30_000_000, -30_000_000, -30_000_000,
            30_000_000, 30_000_000, 30_000_000);

    private ServerNetworkHandler() {
    }

    /* ==================== State / Constants ==================== */

    private static boolean canEditConfig(ServerPlayer sp) {
        return sp != null && sp.hasPermissions(2);
    }

    private static boolean canEditNpc(ServerPlayer sp) {
        return sp != null && sp.hasPermissions(2);
    }

    /* ==================== Registration entry points ==================== */

    public static void registerAllChannels(PayloadRegistrar registrar) {
        registerServerToClientDeclarations(registrar);
        registerClientToServerHandlers(registrar);
    }

    public static void registerServerInboundHandlers(PayloadRegistrar registrar) {
        registerClientToServerHandlers(registrar);
    }

    /**
     * Declare all S->C payloads (sent by the logical server in either dedicated or integrated setups)
     */
    public static void registerServerToClientDeclarations(PayloadRegistrar registrar) {
        registrar.playToClient(AIResponsePacket.TYPE, AIResponsePacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(SuggestedQuestionsPacket.TYPE, SuggestedQuestionsPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(OpenDialogPacket.TYPE, OpenDialogPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(NpcDataUpdatedPacket.TYPE, NpcDataUpdatedPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(NpcRemovedPacket.TYPE, NpcRemovedPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(DialogModeUpdatePacket.TYPE, DialogModeUpdatePacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(TaskListUpdatePacket.TYPE, TaskListUpdatePacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(TaskStageAdvancePacket.TYPE, TaskStageAdvancePacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(ConversationHistoryPacket.TYPE, ConversationHistoryPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(TaskLogSnapshotPacket.TYPE, TaskLogSnapshotPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(VoiceStreamPartialPacket.TYPE, VoiceStreamPartialPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(ApiProviderSyncPacket.TYPE, ApiProviderSyncPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(ApiConfigSnapshotPacket.TYPE, ApiConfigSnapshotPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToClient(OpenNpcEditorPacket.TYPE, OpenNpcEditorPacket.STREAM_CODEC, (p, ctx) -> {
        });
    }

    private static void registerClientToServerHandlers(PayloadRegistrar registrar) {
        registrar.playToServer(PlayerInputPacket.TYPE, PlayerInputPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (!(pl instanceof ServerPlayer sp)) return;
            ctx.enqueueWork(() -> {
                NPCDef def = NPCStorage.get(p.npcId());
                String sys = def == null ? null : def.systemPrompt;
                DialogueEngines.get().submit(p.npcId(), sp.getUUID(), p.message(), p.requestId(), sys);
            });
        });

        registrar.playToServer(CancelAIRequestPacket.TYPE, CancelAIRequestPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (pl instanceof ServerPlayer sp) {
                ctx.enqueueWork(() -> DialogueEngines.get().cancel(p.npcId(), sp.getUUID(), p.requestId()));
            }
        });

        registrar.playToServer(SaveNpcDataPacket.TYPE, SaveNpcDataPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (!(pl instanceof ServerPlayer sp)) return;
            ctx.enqueueWork(() -> {
                if (!canEditNpc(sp)) return;
                NPCDef def = p.toDef();
                NPCStorage.putAndSave(def);
                updateNpcEntityNames(def); // synchronize entity display names
                broadcastNpc(def);
            });
        });

        registrar.playToServer(DeleteNpcPacket.TYPE, DeleteNpcPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (!(pl instanceof ServerPlayer sp)) return;
            ctx.enqueueWork(() -> {
                if (!canEditNpc(sp)) return;
                String npcId = p.npcId();
                NPCStorage.removeAndSave(npcId);
                int removed = removeNpcEntities(npcId);
                RECENTLY_DELETED.add(npcId);
                broadcast(new NpcRemovedPacket(npcId));
                Log.info("NPC delete: id={} removedEntities={} (storage & clients synced)", npcId, removed);
            });
        });

        registrar.playToServer(TaskSelectPacket.TYPE, TaskSelectPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToServer(RequestConversationHistoryPacket.TYPE, RequestConversationHistoryPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (pl instanceof ServerPlayer sp) ctx.enqueueWork(() -> sendHistory(sp, p.npcId()));
        });
        registrar.playToServer(ResetConversationPacket.TYPE, ResetConversationPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (pl instanceof ServerPlayer sp) {
                ctx.enqueueWork(() -> DialogueEngines.get().reset(p.npcId(), sp.getUUID()));
            }
        });
        registrar.playToServer(RequestTaskLogPacket.TYPE, RequestTaskLogPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (pl instanceof ServerPlayer sp) ctx.enqueueWork(() -> sendTaskLog(sp));
        });
        registrar.playToServer(VoiceStreamStartPacket.TYPE, VoiceStreamStartPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToServer(VoiceStreamChunkPacket.TYPE, VoiceStreamChunkPacket.STREAM_CODEC, (p, ctx) -> {
        });
        registrar.playToServer(SaveApiConfigPacket.TYPE, SaveApiConfigPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (!(pl instanceof ServerPlayer sp)) return;
            ctx.enqueueWork(() -> {
                ApiConfig cfg = ApiConfigStorage.load();
                if (!canEditConfig(sp)) {
                    sendApiConfigSnapshot(sp, cfg);
                    return;
                }
                try {
                    cfg.provider = ApiConfigStorage.Provider.valueOf(p.provider());
                } catch (Exception ignored) {
                }
                cfg.base_url = p.baseUrl();
                cfg.provider_path = p.path();
                cfg.model = p.model();
                cfg.max_messages = p.maxMessages() <= 0 ? null : p.maxMessages();
                cfg.max_chars = p.maxChars() <= 0 ? null : p.maxChars();
                cfg.volc_app_id = p.volcAppId();
                cfg.volc_token = p.volcToken();
                cfg.volc_cluster = p.volcCluster();
                cfg.volc_asr_workflow = p.volcWorkflow();
                cfg.volc_result_type = p.volcResultType();
                cfg.volc_show_utterances = p.volcShowUtterances();
                cfg.volc_recv_timeout_sec = p.volcRecvTimeout() <= 0 ? 5 : p.volcRecvTimeout();
                if (!p.apiKey().isEmpty()) {
                    if ("__CLEAR__".equals(p.apiKey())) cfg.api_key = "";
                    else cfg.api_key = p.apiKey();
                }
                if (!p.volcToken().isEmpty()) {
                    if ("__CLEAR__".equals(p.volcToken())) cfg.volc_token = "";
                    else cfg.volc_token = p.volcToken();
                }
                ApiConfigStorage.save(cfg);
                sendApiConfigSnapshot(sp, cfg);
                broadcastProvider(cfg);
            });
        });
        registrar.playToServer(RequestApiConfigPacket.TYPE, RequestApiConfigPacket.STREAM_CODEC, (p, ctx) -> {
            var pl = ctx.player();
            if (pl instanceof ServerPlayer sp)
                ctx.enqueueWork(() -> sendApiConfigSnapshot(sp, ApiConfigStorage.load()));
        });
    }

    /* ==================== NPC definition sync helpers (added) ==================== */

    /**
     * Build a single NPC definition update packet (centralized to avoid missing fields/defaults).
     */
    private static NpcDataUpdatedPacket buildNpcPacket(NPCDef def) {
        if (def == null) return null;
        String name = def.name == null ? "" : def.name;
        var skin = def.skin;
        String srcType = (skin == null || skin.getSourceType() == null) ? "PLAYER_NAME" : skin.getSourceType().name();
        String skinValue = (skin == null || skin.getValue() == null) ? "Steve" : skin.getValue();
        String modelType = (skin == null || skin.getModelType() == null) ? "STEVE" : skin.getModelType().name();
        String prompt = def.systemPrompt == null ? "" : def.systemPrompt;
        List<String> tasks = def.associatedTasks == null ? List.of() : List.copyOf(def.associatedTasks);
        return new NpcDataUpdatedPacket(def.id, name, srcType, skinValue, modelType, prompt, tasks);
    }

    /**
     * Send all current NPC definitions to the specified player (called on player login / reload).
     */
    public static void sendAllNpcDefs(ServerPlayer sp) {
        if (sp == null) return;
        Map<String, NPCDef> map = NPCStorage.loadAll();
        for (NPCDef def : map.values()) {
            if (def == null || def.id == null) continue;
            var pkt = buildNpcPacket(def);
            if (pkt != null) PacketDistributor.sendToPlayer(sp, pkt);
        }
        Log.debug("Sent {} NPC definitions to player {}", map.size(), sp.getGameProfile().getName());
    }

    /**
     * Broadcast all NPC definitions to all online players (useful for /mamizou reload).
     */
    public static void broadcastAllNpcDefs() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        Map<String, NPCDef> map = NPCStorage.loadAll();
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            for (NPCDef def : map.values()) {
                if (def == null || def.id == null) continue;
                var pkt = buildNpcPacket(def);
                if (pkt != null) PacketDistributor.sendToPlayer(sp, pkt);
            }
        }
        Log.info("Broadcasted {} NPC definitions to {} players",
                map.size(), server.getPlayerList().getPlayers().size());
    }

    /**
     * Update existing entities' custom names according to the latest definition
     */
    private static void updateNpcEntityNames(NPCDef def) {
        if (def == null || def.id == null) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        String name = (def.name == null || def.name.isBlank()) ? null : def.name;
        for (ServerLevel level : server.getAllLevels()) {
            List<NPCEntity> list = level.getEntitiesOfClass(NPCEntity.class, WORLD_BOUNDS);
            for (NPCEntity e : list) {
                if (e != null && def.id.equals(e.getNpcId())) {
                    if (name != null) {
                        e.setCustomName(Component.literal(name));
                        e.setCustomNameVisible(true);
                    } else {
                        e.setCustomName(null);
                    }
                }
            }
        }
    }

    /**
     * Broadcast a single NPC definition (called after save or partial refresh).
     * Ensure entity display names are updated before sending the definition packet.
     */
    private static void broadcastNpc(NPCDef def) {
        if (def == null) return;
        updateNpcEntityNames(def);
        var pkt = buildNpcPacket(def);
        if (pkt != null) broadcast(pkt);
    }

    /* ==================== Entity operations ==================== */

    private static int removeNpcEntities(String npcId) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || npcId == null || npcId.isBlank()) return 0;
        int removed = 0;
        for (ServerLevel level : server.getAllLevels()) {
            // The old call (with predicate) no longer compiles under current mappings; fetch then filter instead
            List<NPCEntity> list = level.getEntitiesOfClass(NPCEntity.class, WORLD_BOUNDS);
            for (NPCEntity e : list) {
                if (e != null && npcId.equals(e.getNpcId())) {
                    e.discard();
                    removed++;
                }
            }
        }
        if (removed == 0) {
            Log.debug("No NPCEntity found for npcId={} during delete", npcId);
        }
        return removed;
    }

    /* ==================== History & config sync ==================== */

    private static void sendHistory(ServerPlayer sp, String npcId) {
        List<String> lines = new ArrayList<>();
        var msgs = ConversationStorage.load(npcId, sp.getUUID());
        int idx = 0;
        for (var m : msgs) {
            if (m == null) continue;
            var role = m.getRole();
            var content = m.getContent() == null ? "" : m.getContent().trim();
            if (role == club.nankai.mc.mamizou.api.model.ChatMessage.Role.system) {
                idx++;
                continue;
            }
            if (idx == 0
                    && role == club.nankai.mc.mamizou.api.model.ChatMessage.Role.user
                    && !content.isEmpty()
                    && content.contains("要和你聊天")) {
                idx++;
                continue;
            }
            switch (role) {
                case user -> lines.add("You: " + content);
                case assistant -> lines.add(npcId + ": " + content);
                default -> {
                }
            }
            idx++;
        }
        PacketDistributor.sendToPlayer(sp, new ConversationHistoryPacket(npcId, lines));
    }

    private static void sendTaskLog(ServerPlayer sp) {
        PacketDistributor.sendToPlayer(sp, new TaskLogSnapshotPacket(List.of()));
    }

    private static void sendApiConfigSnapshot(ServerPlayer sp, ApiConfig cfg) {
        boolean edit = canEditConfig(sp);
        ApiConfigSnapshotPacket pkt = new ApiConfigSnapshotPacket(
                cfg.provider.name(),
                cfg.base_url,
                cfg.provider_path,
                cfg.model,
                cfg.effectiveMaxMessages(),
                cfg.effectiveMaxChars(),
                cfg.volc_app_id,
                cfg.volc_cluster,
                cfg.volc_asr_workflow,
                cfg.volc_result_type,
                cfg.volc_show_utterances,
                cfg.volc_recv_timeout_sec == null ? 5 : cfg.volc_recv_timeout_sec,
                cfg.api_key != null && !cfg.api_key.isBlank(),
                cfg.volc_token != null && !cfg.volc_token.isBlank(),
                edit,
                edit
        );
        PacketDistributor.sendToPlayer(sp, pkt);
    }

    private static void broadcastProvider(ApiConfig cfg) {
        broadcast(new ApiProviderSyncPacket(cfg.provider.name()));
    }

    /* ==================== Broadcast utilities ==================== */

    private static <T extends net.minecraft.network.protocol.common.custom.CustomPacketPayload> void broadcast(T pkt) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(sp, pkt);
        }
    }
}

