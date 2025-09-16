package club.nankai.mc.mamizou.client.gui;

import club.nankai.mc.mamizou.client.config.ClientApiConfigCache;
import club.nankai.mc.mamizou.client.gui.components.DialogNpcPreviewWidget;
import club.nankai.mc.mamizou.client.util.ScreenBlurController;
import club.nankai.mc.mamizou.client.voice.VoiceRecorder;
import club.nankai.mc.mamizou.network.packet.*;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.*;

/**
 * 对话主界面
 * <p>
 * 修订说明：
 * - 修复“加载中”标志（LOADING 气泡）文本宽度未在布局阶段计入，导致动态 spinner 文本溢出气泡背景的问题。
 * 解决方案：在重建气泡布局时为 LOADING 类型预留一个最大宽度探针字符串（LOADING_BUBBLE_PROBE），
 * 用其宽度参与 bubbleW 计算；spinner() 运行时输出的实际帧长度不会超过该探针，避免溢出。
 */
public class DialogScreen extends Screen {

    private static final List<String> DEFAULT_SUGGESTIONS = List.of(
            Component.translatable("suggestion.mamizou.default.1").getString(),
            Component.translatable("suggestion.mamizou.default.2").getString(),
            Component.translatable("suggestion.mamizou.default.3").getString()
    );
    /* Bubble constants */
    private static final int BUBBLE_PADDING_H = 6;
    private static final int BUBBLE_PADDING_V = 4;
    private static final int BUBBLE_LINE_SPACING = 2;
    private static final int AVATAR_SIZE = 18;
    private static final int AVATAR_MARGIN = 4;
    private static final int AVATAR_INSET_Y = 2;
    /* 为 LOADING 气泡预留的最大宽度探针（包含 spinner 最大帧长度：符号 + 两侧空格 + 3 个点） */
    private static final String LOADING_BUBBLE_PROBE = " | ...";
    private final String npcId;
    private final List<Msg> messages = new ArrayList<>();
    /* Suggestions / Tasks */
    private final List<String> tasks = new ArrayList<>();
    private final Map<Integer, List<String>> pendingSuggestions = new HashMap<>();
    private final List<SugItem> sugItems = new ArrayList<>();
    private final Set<Integer> canceledLocalRequests = new HashSet<>();
    /* Bubble layout & scrolling */
    private final List<Bubble> bubbleLayout = new ArrayList<>();
    private final StringBuilder voiceCommitted = new StringBuilder();
    private List<String> suggestions = new ArrayList<>();
    private boolean taskMode = false;
    private boolean showSuggestions = true;
    /* Suggestion bar layout */
    private int sugBarY;
    private int sugBarH = 28;
    private int sugScrollX = 0;
    private int sugContentW = 0;
    private int sugBarX;
    private int sugBarW;
    /* Input & buttons */
    private EditBox input;
    private Button sendBtn, cancelBtn, historyBtn, voiceBtn;
    /* State */
    private boolean waiting;
    private int currentRequestId;
    private UUID playerUUID;
    private boolean handshakeSentOnce = false;
    /* Layout (messages) */
    private int bottomBarY;
    private int messageAreaTop;
    private int messageAreaBottom;
    private int messageAreaX;
    private int messageAreaW;
    private int contentHeight;
    private int scrollPixels;
    /* Voice */
    private VoiceRecorder recorder;
    private boolean recording;
    private double lastRms;
    private String activeVoiceSessionId;
    private int streamSeq;
    private long lastChunkMs;
    private String voiceShadow = "";
    private int tickCounter;
    private boolean blurPushed;
    /* NPC preview */
    private DialogNpcPreviewWidget npcPreview;
    private int previewX = 10, previewY = 14, previewW = 110, previewH = 150;
    public DialogScreen(String npcId, List<String> initTasks) {
        super(Component.translatable("gui.mamizou.dialog.title", npcId));
        this.npcId = npcId;
        if (initTasks != null) tasks.addAll(initTasks);
        if (!blurPushed) {
            ScreenBlurController.pushDisable();
            blurPushed = true;
        }
    }

    public static void applyDialogModeUpdate(String npcId, boolean taskMode, boolean unused, boolean showQuestionSuggestions) {
        DialogScreen s = DialogScreens.get(npcId);
        if (s != null) {
            s.taskMode = taskMode;
            s.showSuggestions = showQuestionSuggestions;
            s.rebuildSuggestions();
        }
    }

    public String getNpcId() {
        return npcId;
    }

    @Override
    protected void init() {
        DialogScreens.register(this);
        if (Minecraft.getInstance().player != null) playerUUID = Minecraft.getInstance().player.getUUID();
        computeLayout();

        npcPreview = new DialogNpcPreviewWidget(npcId, previewX, previewY, previewW, previewH);

        int spacing = 6;
        int sendW = 70;
        int cancelW = 70;
        int historyW = 70;
        int voiceW = 80;
        int totalBtn = sendW + cancelW + historyW + voiceW + spacing * 4;
        int inputW = this.width - 20 - totalBtn;

        input = addRenderableWidget(new EditBox(font, 10, bottomBarY, inputW, 20, Component.translatable("gui.mamizou.dialog.input")));
        input.setMaxLength(2048);

        sendBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.dialog.send"), b -> sendCurrent())
                .pos(10 + inputW + spacing, bottomBarY).size(sendW, 20).build());
        cancelBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.dialog.cancel"), b -> cancelCurrent())
                .pos(sendBtn.getX() + sendW + spacing, bottomBarY).size(cancelW, 20).build());
        historyBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.dialog.history"), b ->
                        Minecraft.getInstance().setScreen(new DialogHistoryScreen(this, npcId, playerUUID)))
                .pos(cancelBtn.getX() + cancelW + spacing, bottomBarY).size(historyW, 20).build());
        voiceBtn = addRenderableWidget(Button.builder(Component.translatable(useStreamingVoice() ? "gui.mamizou.dialog.voice" : "gui.mamizou.dialog.voice_off"), b -> {
            if (useStreamingVoice()) toggleVoice();
        }).pos(historyBtn.getX() + historyW + spacing, bottomBarY).size(voiceW, 20).build());

        if (suggestions.isEmpty())
            suggestions = new ArrayList<>(DEFAULT_SUGGESTIONS);

        // 初次进入 -> 发送欢迎提示（不显示用户气泡）
        if (!handshakeSentOnce && messages.isEmpty() && !waiting) {
            sendInitialGreeting();
            handshakeSentOnce = true;
        }

        rebuildSuggestions();
        rebuildBubbles();
        updateCancelVisibility();
    }

    private void computeLayout() {
        bottomBarY = this.height - 30;
        sugBarH = 28;
        sugBarY = bottomBarY - sugBarH - 6;
        messageAreaTop = 14;
        messageAreaBottom = sugBarY - 8;
        previewW = Math.min(120, Math.max(90, this.width / 7));
        previewH = 150;
        previewX = 10;
        previewY = messageAreaTop;
        messageAreaX = previewX + previewW + 12;
        messageAreaW = this.width - messageAreaX - 12;

        sugBarX = 10;
        sugBarW = this.width - 20;
    }

    /* ============================== Init ============================== */

    private void sendInitialGreeting() {
        if (Minecraft.getInstance().player == null) return;
        String playerName = Minecraft.getInstance().player.getName().getString();
        String greet = playerName + "要和你聊天，和他打个招呼吧。";
        nextRequestId();
        setWaiting(true);
        appendSystem("(connecting...)");
        // 不 appendUser(greet) 以免在界面显示这条提示
        DialogueSend(greet, currentRequestId);
    }

    private void rebuildSuggestions() {
        sugItems.clear();
        int xCursor = sugBarX + 8;
        int yCenter = sugBarY + sugBarH / 2;
        List<String> merged = new ArrayList<>(tasks);
        if (showSuggestions && !taskMode) merged.addAll(suggestions);
        for (int i = 0; i < merged.size(); i++) {
            String t = merged.get(i);
            boolean task = i < tasks.size();
            int tw = font.width(t);
            int bw = tw + 16;
            SugItem it = new SugItem();
            it.text = t;
            it.isTask = task;
            it.x1 = xCursor;
            it.x2 = xCursor + bw;
            it.y1 = yCenter - 10;
            it.y2 = yCenter + 10;
            sugItems.add(it);
            xCursor += bw + 10;
        }
        sugContentW = Math.max(0, xCursor - (sugBarX + 8));
        clampSugScroll();
    }

    /* ============================== Initial Greeting ============================== */

    private void clampSugScroll() {
        int max = Math.max(0, sugContentW - (sugBarW - 16));
        if (sugScrollX < 0) sugScrollX = 0;
        if (sugScrollX > max) sugScrollX = max;
    }

    /* ============================== Suggestions ============================== */

    private void renderSuggestionBar(GuiGraphics gfx) {
        gfx.fill(sugBarX - 2, sugBarY - 2, sugBarX + sugBarW + 2, sugBarY + sugBarH + 2, 0x30000000);
        gfx.enableScissor(sugBarX, sugBarY, sugBarX + sugBarW, sugBarY + sugBarH);
        for (SugItem it : sugItems) {
            int rx1 = it.x1 - sugScrollX;
            int rx2 = it.x2 - sugScrollX;
            if (rx2 < sugBarX || rx1 > sugBarX + sugBarW) continue;
            int bg = it.isTask ? 0xFFB28CFF : 0xFF4AA3E6;
            int fg = it.isTask ? 0xFF1E1E1E : 0xFFFFFFFF;
            gfx.fill(rx1, it.y1, rx2, it.y2, bg);
            gfx.drawString(font, it.text, rx1 + 8, it.y1 + 5, fg, false);
        }
        gfx.disableScissor();

        if (sugContentW > sugBarW - 16) {
            int trackH = 3;
            int ty = sugBarY + sugBarH - trackH - 2;
            int trackW = sugBarW - 16;
            int barW = Math.max(30, (int) (trackW * ((sugBarW - 16) / (float) (sugContentW))));
            int maxScroll = sugContentW - (sugBarW - 16);
            int barX = sugBarX + 8 + (int) ((trackW - barW) * (sugScrollX / (float) maxScroll));
            gfx.fill(sugBarX + 8, ty, sugBarX + 8 + trackW, ty + trackH, 0x25000000);
            gfx.fill(barX, ty, barX + barW, ty + trackH, 0xFFBBBBBB);
        }
    }

    private void rebuildBubbles() {
        bubbleLayout.clear();
        int yCursor = messageAreaTop;
        int usableWidth = (int) (messageAreaW * 0.75f) - AVATAR_SIZE - AVATAR_MARGIN;
        for (Msg m : messages) {
            // 对 LOADING 气泡使用探针文本确保宽度
            String base = m.text.isEmpty()
                    ? (m.type == Msg.Type.LOADING ? LOADING_BUBBLE_PROBE : "")
                    : m.text;
            List<String> lines = wrap(base, usableWidth);
            if (m.type == Msg.Type.LOADING && lines.isEmpty()) {
                lines = List.of(LOADING_BUBBLE_PROBE);
            }
            int lineH = font.lineHeight + BUBBLE_LINE_SPACING;
            int textH = Math.max(1, lines.size()) * lineH;
            // 计算最大行宽；LOADING 取探针最大值，防止 spinner 动态帧溢出
            int maxLineW = 0;
            for (String l : lines) maxLineW = Math.max(maxLineW, font.width(l));
            if (m.type == Msg.Type.LOADING) {
                maxLineW = Math.max(maxLineW, font.width(LOADING_BUBBLE_PROBE));
            }
            int bubbleW = maxLineW + BUBBLE_PADDING_H * 2;
            int bubbleH = textH + BUBBLE_PADDING_V * 2;

            boolean npcLike = (m.type == Msg.Type.NPC || m.type == Msg.Type.LOADING);
            boolean userLike = (m.type == Msg.Type.USER);
            boolean showAvatar = npcLike || userLike;

            int bx;
            int avatarX = 0;
            boolean avatarLeft = npcLike;
            if (npcLike) {
                bx = messageAreaX + AVATAR_SIZE + AVATAR_MARGIN + 4;
                avatarX = messageAreaX + 4;
            } else if (userLike) {
                bx = messageAreaX + messageAreaW - bubbleW - 4 - AVATAR_SIZE - AVATAR_MARGIN;
                avatarX = messageAreaX + messageAreaW - AVATAR_SIZE - 4;
            } else {
                bx = messageAreaX + (messageAreaW - bubbleW) / 2;
            }

            int bg, fg;
            switch (m.type) {
                case USER -> {
                    bg = 0xFF2E73D8;
                    fg = 0xFFFFFFFF;
                }
                case NPC, LOADING -> {
                    bg = 0xFFE6B64A;
                    fg = 0xFF1E1E1E;
                }
                case SYSTEM -> {
                    bg = 0x80404040;
                    fg = 0xFFE0E0E0;
                }
                default -> {
                    bg = 0x80303030;
                    fg = 0xFFFFFFFF;
                }
            }

            Bubble b = new Bubble();
            b.msg = m;
            b.lines = lines;
            b.width = bubbleW;
            b.height = bubbleH;
            b.x = bx;
            b.y = yCursor;
            b.bgColor = bg;
            b.textColor = fg;
            b.showAvatar = showAvatar;
            b.avatarLeft = avatarLeft;
            b.avatarX = avatarX;
            b.avatarY = b.y + AVATAR_INSET_Y;
            bubbleLayout.add(b);

            yCursor += bubbleH + 6;
        }
        contentHeight = yCursor - messageAreaTop;
        clampScroll();
    }

    private List<String> wrap(String text, int maxWidth) {
        List<String> out = new ArrayList<>();
        if (text == null) return out;
        String rest = text;
        while (!rest.isEmpty()) {
            String part = font.plainSubstrByWidth(rest, maxWidth);
            out.add(part);
            if (part.length() >= rest.length()) break;
            rest = rest.substring(part.length());
        }
        if (out.isEmpty()) out.add("");
        return out;
    }

    /* ============================== Bubble Layout ============================== */

    private void clampScroll() {
        int viewH = messageAreaBottom - messageAreaTop;
        int max = Math.max(0, contentHeight - viewH);
        if (scrollPixels < 0) scrollPixels = 0;
        if (scrollPixels > max) scrollPixels = max;
    }

    private void autoScrollToBottom() {
        int viewH = messageAreaBottom - messageAreaTop;
        scrollPixels = contentHeight > viewH ? contentHeight - viewH : 0;
    }

    private void addMessage(Msg m) {
        messages.add(m);
        while (messages.size() > 800) messages.removeFirst();
        rebuildBubbles();
        autoScrollToBottom();
    }

    private void appendUser(String text) {
        addMessage(new Msg(text, Msg.Type.USER, false));
    }

    /* ============================== Messages Helpers ============================== */

    private void appendNpc(String text) {
        addMessage(new Msg(text, Msg.Type.NPC, false));
    }

    private void appendSystem(String text) {
        addMessage(new Msg(text, Msg.Type.SYSTEM, false));
    }

    private void insertLoading() {
        addMessage(new Msg("", Msg.Type.LOADING, true));
    }

    private void removeLoadingIfAny() {
        boolean changed = messages.removeIf(m -> m.type == Msg.Type.LOADING);
        if (changed) rebuildBubbles();
    }

    @Deprecated
    private void sendInitialHandshake() {
    }

    private void nextRequestId() {
        currentRequestId++;
    }

    /* ============================== Networking / Triggers ============================== */

    private void DialogueSend(String message, int reqId) {
        PacketDistributor.sendToServer(new PlayerInputPacket(npcId, playerUUID, message, reqId));
        insertLoading();
    }

    private void sendCurrent() {
        if (waiting) return;
        String txt = input.getValue().trim();
        if (txt.isEmpty()) return;
        appendUser(txt);
        input.setValue("");
        nextRequestId();
        setWaiting(true);
        DialogueSend(txt, currentRequestId);
    }

    private void cancelCurrent() {
        if (!waiting || playerUUID == null) return;
        int cancelId = currentRequestId;
        PacketDistributor.sendToServer(new CancelAIRequestPacket(npcId, playerUUID, cancelId));
        removeLoadingIfAny();
        appendSystem("(canceled)");
        canceledLocalRequests.add(cancelId);
        setWaiting(false);
    }

    public void localResetConversation() {
        canceledLocalRequests.clear();
        pendingSuggestions.clear();
        messages.clear();
        rebuildBubbles();
        waiting = false;
        updateCancelVisibility();
    }

    public void updateWithAIResponse(String reply,
                                     List<String> newSuggestions,
                                     int requestId,
                                     boolean canceled,
                                     String errorType,
                                     String errorMessage) {
        if (requestId != currentRequestId) {
            if (canceledLocalRequests.contains(requestId)) canceledLocalRequests.remove(requestId);
            return;
        }
        if (canceledLocalRequests.remove(requestId)) {
            return;
        }

        removeLoadingIfAny();
        if (canceled) {
            appendSystem("(canceled)");
        } else if (errorType != null && !"NONE".equalsIgnoreCase(errorType)) {
            appendSystem("(AI error: " + (errorMessage == null || errorMessage.isBlank()
                    ? errorType : errorMessage) + ")");
        } else {
            if (reply != null && !reply.isBlank()) {
                appendNpc(reply);
            }
            List<String> candidate;
            if (newSuggestions != null && !newSuggestions.isEmpty()) {
                if (isDefaultSuggestions(newSuggestions) && pendingSuggestions.containsKey(requestId)) {
                    candidate = pendingSuggestions.get(requestId);
                } else {
                    candidate = newSuggestions;
                }
            } else {
                candidate = pendingSuggestions.get(requestId);
            }
            if (!taskMode && candidate != null && !candidate.isEmpty()) {
                suggestions = new ArrayList<>(candidate);
                rebuildSuggestions();
            }
        }
        pendingSuggestions.remove(requestId);
        setWaiting(false);
    }

    private boolean isDefaultSuggestions(List<String> list) {
        if (list.size() != DEFAULT_SUGGESTIONS.size()) return false;
        for (int i = 0; i < list.size(); i++) {
            if (!Objects.equals(list.get(i), DEFAULT_SUGGESTIONS.get(i))) return false;
        }
        return true;
    }

    public void applySuggestedQuestions(List<String> qs, int requestId) {
        if (qs == null || qs.isEmpty()) return;
        pendingSuggestions.put(requestId, new ArrayList<>(qs));
    }

    public void updateTaskList(List<String> list) {
        tasks.clear();
        if (list != null) tasks.addAll(list);
        rebuildSuggestions();
    }

    /* ============================== Waiting State ============================== */
    private void setWaiting(boolean w) {
        waiting = w;
        if (input != null) input.setEditable(!w);
        if (sendBtn != null) sendBtn.active = !w;
        if (historyBtn != null) historyBtn.active = !w;
        updateCancelVisibility();
    }

    private void updateCancelVisibility() {
        if (cancelBtn != null) {
            cancelBtn.visible = waiting;
            cancelBtn.active = waiting;
        }
    }

    /* ============================== Voice ============================== */
    private boolean useStreamingVoice() {
        return ClientApiConfigCache.getProvider() == ApiConfigStorage.Provider.VOLCENGINE;
    }

    private void toggleVoice() {
        if (recording) stopRecording(true);
        else startRecording();
    }

    private void startRecording() {
        if (!useStreamingVoice()) return;
        if (recorder == null) {
            recorder = new VoiceRecorder(new VoiceRecorder.Listener() {
                @Override
                public void onMaxDuration() {
                    stopRecording(true);
                }

                @Override
                public void onSilenceTimeout() {
                    stopRecording(true);
                }
            });
        }
        recorder.start();
        recording = recorder.isRecording();
        if (recording) {
            voiceBtn.setMessage(Component.translatable("gui.mamizou.dialog.stop"));
            voiceCommitted.setLength(0);
            voiceShadow = "";
            activeVoiceSessionId = UUID.randomUUID().toString();
            streamSeq = 0;
            lastChunkMs = 0;
            PacketDistributor.sendToServer(new VoiceStreamStartPacket(
                    npcId, playerUUID, activeVoiceSessionId, recorder.sampleRate(), "pcm16le"));
            appendSystem("(开始录音)");
        } else {
            appendSystem("(录音启动失败)");
        }
    }

    private void stopRecording(boolean sendLast) {
        if (!recording) return;
        recorder.stop();
        recording = false;
        voiceBtn.setMessage(Component.translatable("gui.mamizou.dialog.voice"));
        if (sendLast) {
            byte[] remain = recorder.drainAll();
            if (remain != null && remain.length > 0) {
                PacketDistributor.sendToServer(new VoiceStreamChunkPacket(activeVoiceSessionId, streamSeq++, false, remain));
            }
            PacketDistributor.sendToServer(new VoiceStreamChunkPacket(activeVoiceSessionId, streamSeq, true, new byte[0]));
            appendSystem("(录音结束，等待...)");
        } else {
            appendSystem("(录音取消)");
        }
    }

    public void applyVoiceStreamPartial(String sessionId, String text, boolean isFinal) {
        if (activeVoiceSessionId == null || !activeVoiceSessionId.equals(sessionId)) return;
        if (isFinal) {
            if (!text.isBlank()) {
                voiceCommitted.append(text);
                if (!text.endsWith(" ")) voiceCommitted.append(' ');
            }
            voiceShadow = "";
        } else {
            voiceShadow = text;
        }
        input.setValue(voiceCommitted.toString() + voiceShadow);
        input.moveCursorToEnd(false);
        if (isFinal) appendSystem("(语音识别完成)");
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (input != null && input.isFocused() && (keyCode == 257 || keyCode == 335)) {
            sendCurrent();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= messageAreaX && mx <= messageAreaX + messageAreaW && my >= messageAreaTop && my <= messageAreaBottom) {
            scrollPixels -= (int) Math.signum(sy) * 24;
            clampScroll();
            return true;
        }
        if (my >= sugBarY && my <= sugBarY + sugBarH && mx >= sugBarX && mx <= sugBarX + sugBarW) {
            sugScrollX += (int) (-sy * 40);
            clampSugScroll();
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (my >= sugBarY && my <= sugBarY + sugBarH && mx >= sugBarX && mx <= sugBarX + sugBarW) {
            for (SugItem it : sugItems) {
                int rx1 = it.x1 - sugScrollX;
                int rx2 = it.x2 - sugScrollX;
                if (mx >= rx1 && mx <= rx2 && my >= it.y1 && my <= it.y2) {
                    if (waiting) return true;
                    if (it.isTask) {
                        setWaiting(true);
                        insertLoading();
                        PacketDistributor.sendToServer(new TaskSelectPacket(npcId, it.text.split(":", 2)[0]));
                    } else {
                        input.setValue(it.text);
                        sendCurrent();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    /* ============================== Input / Tick ============================== */

    @Override
    public void tick() {
        super.tick();
        tickCounter++;
        if (recording && recorder != null) {
            recorder.tick();
            lastRms = recorder.getLastRms();
            if (useStreamingVoice()) {
                long now = System.currentTimeMillis();
                if (now - lastChunkMs >= 320) {
                    byte[] frame = recorder.drainFrame(5120);
                    if (frame != null && frame.length > 0) {
                        PacketDistributor.sendToServer(new VoiceStreamChunkPacket(activeVoiceSessionId, streamSeq++, false, frame));
                    }
                    lastChunkMs = now;
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partial) {
        renderBackground(gfx, mouseX, mouseY, partial);
        super.render(gfx, mouseX, mouseY, partial);

        gfx.pose().pushPose();
        gfx.pose().translate(0, 0, 500);

        if (npcPreview != null) npcPreview.render(gfx, mouseX, mouseY, partial);

        if (npcPreview != null) {
            String name = npcPreview.getDisplayName();
            int sw = font.width(name);
            gfx.drawString(font, name, previewX + previewW / 2 - sw / 2, previewY + previewH + 2, 0xFFFFFFFF, false);
        }

        renderMessages(gfx);
        renderSuggestionBar(gfx);
        renderScrollbar(gfx);
        if (recording) renderVoiceMeter(gfx);

        gfx.pose().popPose();
    }

    private void renderMessages(GuiGraphics gfx) {
        gfx.fill(messageAreaX - 4, messageAreaTop - 4, messageAreaX + messageAreaW + 4, messageAreaBottom + 4, 0x20000000);

        int scLeft = messageAreaX - 22;
        int scRight = messageAreaX + messageAreaW + 22;
        gfx.enableScissor(scLeft, messageAreaTop - 2, scRight, messageAreaBottom + 2);

        int lineH = font.lineHeight + BUBBLE_LINE_SPACING;

        for (Bubble b : bubbleLayout) {
            int by = b.y - scrollPixels;
            if (by + b.height < messageAreaTop) continue;
            if (by > messageAreaBottom) break;

            gfx.fill(b.x - 2, by - 2, b.x + b.width + 2, by + b.height + 2, 0x40000000);
            gfx.fill(b.x, by, b.x + b.width, by + b.height, b.bgColor);

            int lineY = by + BUBBLE_PADDING_V;
            for (int i = 0; i < b.lines.size(); i++) {
                String line = b.lines.get(i);
                if (b.msg.type == Msg.Type.LOADING && i == 0) {
                    line = spinner();
                }
                int drawY = lineY + i * lineH;
                if (drawY + font.lineHeight > by + b.height) break;
                gfx.drawString(font, line, b.x + BUBBLE_PADDING_H, drawY, b.textColor, false);
            }

            if (b.showAvatar) drawAvatar(gfx, b, by);
        }

        gfx.disableScissor();
    }

    private String spinner() {
        char[] sp = {'|', '/', '-', '\\'};
        char c = sp[(tickCounter / 6) % sp.length];
        int dots = (tickCounter / 20) % 4;
        return " " + c + " " + ".".repeat(dots);
    }

    /* ============================== Rendering ============================== */

    private void drawAvatar(GuiGraphics gfx, Bubble b, int by) {
        int ax = b.avatarX;
        int ay = b.avatarY - scrollPixels;
        if (ay + AVATAR_SIZE < messageAreaTop || ay > messageAreaBottom) return;
        gfx.fill(ax - 1, ay - 1, ax + AVATAR_SIZE + 1, ay + AVATAR_SIZE + 1, 0x50000000);

        ResourceLocation skin;
        if (b.msg.type == Msg.Type.USER) {
            skin = getPlayerSkin();
        } else {
            var e = npcPreview == null ? null : npcPreview.getEntity();
            skin = club.nankai.mc.mamizou.client.skin.ClientSkinTextures.getTextureFor(e);
        }
        gfx.blit(skin, ax, ay, AVATAR_SIZE, AVATAR_SIZE, 8.0f, 8.0f, 8, 8, 64, 64);
        gfx.blit(skin, ax, ay, AVATAR_SIZE, AVATAR_SIZE, 40.0f, 8.0f, 8, 8, 64, 64);
    }

    private ResourceLocation getPlayerSkin() {
        var p = Minecraft.getInstance().player;
        if (p == null) {
            return net.minecraft.client.resources.DefaultPlayerSkin.getDefaultTexture();
        }
        return p.getSkin().texture();
    }

    private void renderScrollbar(GuiGraphics gfx) {
        int viewH = messageAreaBottom - messageAreaTop;
        if (contentHeight <= viewH) return;
        int barX1 = this.width - 8;
        int barX2 = barX1 + 4;
        float ratio = viewH / (float) contentHeight;
        int barH = Math.max(24, (int) (viewH * ratio));
        int maxScroll = contentHeight - viewH;
        int barY = messageAreaTop + (int) ((viewH - barH) * (scrollPixels / (float) maxScroll));
        gfx.fill(barX1, messageAreaTop, barX2, messageAreaBottom, 0x40000000);
        gfx.fill(barX1, barY, barX2, barY + barH, 0xFFAAAAAA);
    }

    private void renderVoiceMeter(GuiGraphics gfx) {
        int meterW = 10, meterH = 80;
        int x = voiceBtn.getX() + voiceBtn.getWidth() / 2 - meterW / 2;
        int y = voiceBtn.getY() - meterH - 6;
        gfx.fill(x - 2, y - 2, x + meterW + 2, y + meterH + 2, 0x40000000);
        double norm = Math.min(1.0, lastRms / 10000.0);
        int filled = (int) (meterH * norm);
        gfx.fill(x, y + (meterH - filled), x + meterW, y + meterH, 0xFF55FF55);
        gfx.drawString(font, "REC", x - 8, y - 10, 0xFFFF5555, false);
    }

    /* ============================== History Snapshot ============================== */
    public List<String> getHistorySnapshot() {
        List<String> list = new ArrayList<>();
        for (Msg m : messages) {
            switch (m.type) {
                case LOADING -> list.add(npcId + ": (...)");
                case USER -> list.add("You: " + m.text);
                case NPC -> list.add(npcId + ": " + m.text);
                default -> list.add(m.text);
            }
        }
        return list;
    }

    @Override
    public void onClose() {
        if (recording) stopRecording(false);
        if (waiting && playerUUID != null) {
            PacketDistributor.sendToServer(new CancelAIRequestPacket(npcId, playerUUID, currentRequestId));
        }
        if (blurPushed) {
            ScreenBlurController.popRestore();
            blurPushed = false;
        }
        DialogScreens.unregister(this);
        Minecraft.getInstance().setScreen(null);
        super.onClose();
    }

    @Override
    public void resize(Minecraft mc, int width, int height) {
        super.resize(mc, width, height);
        clearWidgets();
        computeLayout();
        init();
    }

    /* ================= 数据模型 ================= */
    private record Msg(String text, Type type, boolean dynamic) {
        enum Type {USER, NPC, SYSTEM, LOADING}
    }

    /* ============================== Close / Resize ============================== */

    private static final class SugItem {
        String text;
        boolean isTask;
        int x1, x2, y1, y2;
    }

    private static final class Bubble {
        Msg msg;
        List<String> lines;
        int width, height, x, y;
        int bgColor, textColor;
        int avatarX, avatarY;
        boolean avatarLeft;
        boolean showAvatar;
    }
}