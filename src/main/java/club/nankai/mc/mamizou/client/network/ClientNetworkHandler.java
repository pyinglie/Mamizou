package club.nankai.mc.mamizou.client.network;

import club.nankai.mc.mamizou.client.config.ClientApiConfigCache;
import club.nankai.mc.mamizou.client.gui.*;
import club.nankai.mc.mamizou.client.skin.ClientSkinTextures;
import club.nankai.mc.mamizou.client.task.TaskClientCache;
import club.nankai.mc.mamizou.network.packet.*;
import club.nankai.mc.mamizou.skin.SkinData;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;
import club.nankai.mc.mamizou.storage.NPCStorage;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Register client-side handlers (server -> client).
 * Fix: ApiConfigSnapshotPacket did not trigger the UI update, causing the API config screen to remain in "waiting server snapshot... / Loading..." state.
 * - Now fully construct an ApiConfig object
 * - Write it into ApiConfigStorage.updateFromServer cache
 * - Call ApiConfigScreen.applySnapshotNoSecrets() to update the currently open screen
 */
public final class ClientNetworkHandler {
    private ClientNetworkHandler() {
    }

    public static void registerAllChannels(PayloadRegistrar registrar) {
        // S -> C handlers
        registrar.playToClient(AIResponsePacket.TYPE, AIResponsePacket.STREAM_CODEC, (packet, ctx) ->
                ctx.enqueueWork(() -> {
                    DialogScreen screen = DialogScreens.get(packet.npcId());
                    if (screen != null) {
                        screen.updateWithAIResponse(packet.reply(), packet.suggestions(), packet.requestId(),
                                packet.canceled(), packet.errorType(), packet.errorMessage());
                    }
                })
        );
        registrar.playToClient(SuggestedQuestionsPacket.TYPE, SuggestedQuestionsPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    DialogScreen s = DialogScreens.get(p.npcId());
                    if (s != null) s.applySuggestedQuestions(p.questions(), p.requestId());
                })
        );
        registrar.playToClient(OpenDialogPacket.TYPE, OpenDialogPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> Minecraft.getInstance()
                        .setScreen(new DialogScreen(p.npcId(), p.tasks())))
        );
        registrar.playToClient(NpcDataUpdatedPacket.TYPE, NpcDataUpdatedPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    var def = NPCStorage.build(
                            p.npcId(), p.name(),
                            SkinData.SourceType.valueOf(p.skinSourceType()),
                            p.skinValue(),
                            SkinData.ModelType.valueOf(p.modelType()),
                            p.systemPrompt(), p.associatedTasks());
                    NPCStorage.applyServerUpdate(def);
                    ClientSkinTextures.invalidate(p.npcId());
                })
        );
        registrar.playToClient(NpcRemovedPacket.TYPE, NpcRemovedPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    NPCStorage.clientRemove(p.npcId());
                    ClientSkinTextures.invalidate(p.npcId());
                })
        );
        registrar.playToClient(DialogModeUpdatePacket.TYPE, DialogModeUpdatePacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() ->
                        DialogScreen.applyDialogModeUpdate(p.npcId(), p.taskMode(), p.showTaskButtons(), p.showQuestionSuggestions()))
        );
        registrar.playToClient(TaskListUpdatePacket.TYPE, TaskListUpdatePacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    DialogScreen s = DialogScreens.get(p.npcId());
                    if (s != null) s.updateTaskList(p.tasks());
                })
        );
        registrar.playToClient(TaskStageAdvancePacket.TYPE, TaskStageAdvancePacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    TaskClientCache.add(p);
                    var mc = Minecraft.getInstance();
                    if (mc.player != null) {
                        String msg = p.completed()
                                ? "[Task] " + p.taskId() + " completed."
                                : "[Task] " + p.taskId() + " advanced to stage " + p.newStageIndex();
                        if (!p.rewardSummary().isEmpty()) msg += " Reward: " + p.rewardSummary();
                        mc.player.sendSystemMessage(net.minecraft.network.chat.Component.literal(msg));
                    }
                })
        );
        registrar.playToClient(ConversationHistoryPacket.TYPE, ConversationHistoryPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    if (Minecraft.getInstance().screen instanceof DialogHistoryScreen hs
                            && hs.getTitle().getString().contains(p.npcId())) {
                        hs.applyServerHistory(p.lines());
                    }
                })
        );
        registrar.playToClient(TaskLogSnapshotPacket.TYPE, TaskLogSnapshotPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> TaskLogScreen.open(p.entries()))
        );
        registrar.playToClient(VoiceStreamPartialPacket.TYPE, VoiceStreamPartialPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    DialogScreen s = DialogScreens.get(p.npcId());
                    if (s != null) s.applyVoiceStreamPartial(p.sessionId(), p.text(), p.isFinal());
                })
        );
        registrar.playToClient(ApiProviderSyncPacket.TYPE, ApiProviderSyncPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> ClientApiConfigCache.updateProvider(p.providerName()))
        );
        registrar.playToClient(ApiConfigSnapshotPacket.TYPE, ApiConfigSnapshotPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> {
                    // Build config object
                    ApiConfig cfg = new ApiConfig();
                    try {
                        cfg.provider = ApiConfigStorage.Provider.valueOf(p.provider());
                    } catch (Exception ignored) {
                        cfg.provider = ApiConfigStorage.Provider.OPENAI;
                    }
                    cfg.base_url = p.baseUrl();
                    cfg.provider_path = p.providerPath();
                    cfg.model = p.model();
                    cfg.max_messages = p.maxMessages() <= 0 ? null : p.maxMessages();
                    cfg.max_chars = p.maxChars() <= 0 ? null : p.maxChars();
                    cfg.volc_app_id = p.volcAppId();
                    cfg.volc_cluster = p.volcCluster();
                    cfg.volc_asr_workflow = p.volcWorkflow();
                    cfg.volc_result_type = p.volcResultType();
                    cfg.volc_show_utterances = p.volcShowUtterances();
                    cfg.volc_recv_timeout_sec = p.volcRecvTimeoutSec();

                    // Cache provider (for other client logic)
                    ClientApiConfigCache.updateProvider(cfg.provider.name());
                    // Update client-side (non-persistent) cache
                    ApiConfigStorage.updateFromServer(cfg);
                    // Apply immediately if the screen is currently open
                    ApiConfigScreen.applySnapshotNoSecrets(
                            cfg,
                            p.hasApiKey(),
                            p.hasVolcToken(),
                            p.secretsEditable(),
                            p.configEditable()
                    );
                })
        );
        registrar.playToClient(OpenNpcEditorPacket.TYPE, OpenNpcEditorPacket.STREAM_CODEC,
                (p, ctx) -> ctx.enqueueWork(() -> Minecraft.getInstance().setScreen(new NPCEditorScreen(p.npcId())))
        );
    }
}