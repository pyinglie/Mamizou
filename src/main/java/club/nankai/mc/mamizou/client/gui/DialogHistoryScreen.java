package club.nankai.mc.mamizou.client.gui;

import club.nankai.mc.mamizou.client.util.ScreenBlurController;
import club.nankai.mc.mamizou.network.packet.RequestConversationHistoryPacket;
import club.nankai.mc.mamizou.network.packet.ResetConversationPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 历史记录界面
 * <p>
 * 修改（前景层被背景模糊覆盖问题修复）：
 * 1. 原逻辑：先绘制历史文本，再调用 super.render()。一些开启 “Menu Background Blur” / 外部模组
 * 在 super.render() 期间或之后绘制全屏半透明/模糊层，导致历史文本区域被盖住。
 * 2. 现逻辑：调整渲染顺序为：
 * renderBackground -> super.render() (按钮/子控件) -> pushPose(Z=500) 绘制历史文本区域 -> popPose
 * 与 DialogScreen 一致，通过抬高 Z 并位于 blur 后绘制，避免被遮挡。
 * 3. 已有 ScreenBlurController.pushDisable() 继续保留；即便用户开启全局模糊，本界面优先关闭或绕过。
 */
public class DialogHistoryScreen extends Screen {

    private final DialogScreen parent;
    private final String npcId;
    private final UUID playerUUID;
    private final List<String> wrapped = new ArrayList<>();
    private int scroll;
    private int lineHeight;
    private int historyTop;
    private int historyHeight;
    private int contentWidth;
    private int visibleLines;
    private List<String> rawLines = new ArrayList<>();

    private boolean blurPushed;

    public DialogHistoryScreen(DialogScreen parent, String npcId, UUID playerUUID) {
        super(Component.translatable("gui.mamizou.dialog_history.title", npcId));
        this.parent = parent;
        this.npcId = npcId;
        this.playerUUID = playerUUID;
        if (!blurPushed) {
            ScreenBlurController.pushDisable();
            blurPushed = true;
        }
    }

    private void computeLayout() {
        historyTop = 44;
        historyHeight = this.height - historyTop - 20;
        lineHeight = font.lineHeight + 4;
        contentWidth = this.width - 40;
        visibleLines = Math.max(1, historyHeight / lineHeight);
    }

    private void rebuildWrapped() {
        wrapped.clear();
        for (String raw : rawLines) {
            if (raw == null) continue;
            String rest = raw;
            while (!rest.isEmpty()) {
                String part = font.plainSubstrByWidth(rest, contentWidth);
                wrapped.add(part);
                if (part.length() >= rest.length()) break;
                rest = rest.substring(part.length());
            }
        }
        scroll = Mth.clamp(scroll, 0, Math.max(0, wrapped.size() - visibleLines));
    }

    @Override
    public void resize(Minecraft mc, int w, int h) {
        super.resize(mc, w, h);
        clearWidgets();
        init();
    }

    @Override
    public void render(GuiGraphics gfx, int mx, int my, float partial) {
        // 1. 背景（可能被其它模组替换 / 模糊）
        renderBackground(gfx, mx, my, partial);

        // 2. 先绘制子组件（按钮等），让外部可能的后置模糊完成
        super.render(gfx, mx, my, partial);

        // 3. 提升 Z 绘制我们的主体文本，确保在模糊 Quad 之上
        gfx.pose().pushPose();
        gfx.pose().translate(0, 0, 500);

        int total = wrapped.size();
        scroll = Mth.clamp(scroll, 0, Math.max(0, total - visibleLines));

        // 背景框
        gfx.fill(20, historyTop - 6, this.width - 20, historyTop + historyHeight + 6, 0x60000000);

        int start = scroll;
        int end = Math.min(total, start + visibleLines);
        int y = historyTop;
        for (int i = start; i < end; i++) {
            String line = wrapped.get(i);
            int color = 0xFFEFEFEF;
            if (line.startsWith("You:")) color = 0xFFB2D6FF;
            else if (line.startsWith(npcId + ":")) color = 0xFFFFE7A8;
            gfx.drawString(font, line, 26, y, color, false);
            y += lineHeight;
        }

        // 滚动条
        if (total > visibleLines) {
            int barX1 = this.width - 14;
            int barX2 = barX1 + 6;
            int trackH = historyHeight;
            float ratio = visibleLines / (float) total;
            int barH = Math.max(20, (int) (trackH * ratio));
            int maxScroll = total - visibleLines;
            int barY = historyTop + (int) ((trackH - barH) * (scroll / (float) maxScroll));
            gfx.fill(barX1, historyTop, barX2, historyTop + trackH, 0x40000000);
            gfx.fill(barX1, barY, barX2, barY + barH, 0xFFAAAAAA);
        }

        gfx.drawString(font, total + " lines", 26, historyTop - 12, 0xAAAAAA, false);

        gfx.pose().popPose();
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= 20 && mx <= this.width - 20 && my >= historyTop && my <= historyTop + historyHeight) {
            scroll -= (int) Math.signum(sy) * 3;
            if (scroll < 0) scroll = 0;
            if (scroll > Math.max(0, wrapped.size() - visibleLines))
                scroll = Math.max(0, wrapped.size() - visibleLines);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void onClose() {
        if (blurPushed) {
            ScreenBlurController.popRestore();
            blurPushed = false;
        }
        Minecraft.getInstance().setScreen(parent);
        super.onClose();
    }

    @Override
    protected void init() {
        int btnW = 70;
        addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.dialog_history.close"), b -> Minecraft.getInstance().setScreen(parent))
                .pos(this.width - btnW - 10, 10).size(btnW, 20).build());

        addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.dialog_history.reset"), b -> {
            PacketDistributor.sendToServer(new ResetConversationPacket(npcId));
            parent.localResetConversation();
            rawLines.clear();
            rebuildWrapped();
        }).pos(this.width - btnW - 10 - (btnW + 8), 10).size(btnW, 20).build());

        computeLayout();

        // 初始从父屏的快速快照（可能含旧版本 system / 引导语，需过滤）
        rawLines = new ArrayList<>(parent.getHistorySnapshot());
        filterLinesInPlace(rawLines);
        rebuildWrapped();

        addRenderableWidget(Button.builder(Component.literal("CopyAll"), b -> {
            StringBuilder all = new StringBuilder();
            for (String s : rawLines) {
                all.append(s).append('\n');
            }
            Minecraft.getInstance().keyboardHandler.setClipboard(all.toString());
        }).pos(10, 10).size(80, 20).build());

        PacketDistributor.sendToServer(new RequestConversationHistoryPacket(npcId));
    }

    public void applyServerHistory(List<String> lines) {
        // 服务器已过滤，但为了兼容旧服再做一次防御处理
        this.rawLines = lines == null ? new ArrayList<>() : new ArrayList<>(lines);
        filterLinesInPlace(this.rawLines);
        rebuildWrapped();
    }

    private void filterLinesInPlace(List<String> list) {
        if (list == null || list.isEmpty()) return;
        // 去除 [SYS] 开头
        list.removeIf(s -> s != null && s.startsWith("[SYS]"));
        // 去除首条引导 “You: xxx要和你聊天” / “You: ...打个招呼”
        if (!list.isEmpty()) {
            String first = list.getFirst();
            if (first != null
                    && first.startsWith("You:")
                    && (first.contains("要和你聊天"))) {
                list.removeFirst();
            }
        }
    }
}