package club.nankai.mc.mamizou.client.gui;

import club.nankai.mc.mamizou.task.model.TaskLogEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 简易任务日志查看界面（首版只读）
 * 修复：renderBackground 需要 4 个参数 (1.21.1)
 */
public class TaskLogScreen extends Screen {

    private final List<TaskLogEntry> entries;
    private int scroll;
    private boolean showCompleted = false;
    private int contentHeight; // 预计算总高度
    private int listTop;
    private int listHeight;
    private int completedHeaderY = -1;

    public TaskLogScreen(List<TaskLogEntry> entries) {
        super(Component.translatable("gui.mamizou.task_log.title"));
        this.entries = new ArrayList<>(entries);
        // 排序：活动任务在前，已完成按 taskId
        this.entries.sort(Comparator.<TaskLogEntry, Boolean>comparing(TaskLogEntry::completed)
                .thenComparing(TaskLogEntry::taskId));
    }

    public static void open(List<TaskLogEntry> entries) {
        Minecraft.getInstance().setScreen(new TaskLogScreen(entries));
    }

    @Override
    protected void init() {
        int closeW = 60;
        addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.task_log.close"), b -> onClose())
                .pos(this.width - closeW - 8, 8).size(closeW, 20).build());
        listTop = 36;
        listHeight = this.height - listTop - 12;
        recomputeContentHeight();
    }

    private void recomputeContentHeight() {
        int lineH = font.lineHeight + 2;
        int h = 0;
        h += lineH; // Active header
        for (TaskLogEntry e : entries) {
            if (e.completed()) continue;
            h += entryHeight(e, lineH);
        }
        h += lineH; // Completed header
        if (showCompleted) {
            for (TaskLogEntry e : entries) {
                if (!e.completed()) continue;
                h += entryHeight(e, lineH);
            }
        }
        contentHeight = h;
    }

    private int entryHeight(TaskLogEntry e, int lineH) {
        int lines = 1; // head
        if (e.stageDescription() != null && !e.stageDescription().isBlank()) lines++;
        lines += e.objectivesProgress().size();
        lines++; // blank
        return lines * lineH;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        // 修复调用：需要传 4 个参数
        this.renderBackground(gfx, mouseX, mouseY, partialTick);
        super.render(gfx, mouseX, mouseY, partialTick);

        int lineH = font.lineHeight + 2;
        int y = listTop - scroll;
        int x = 12;
        int right = this.width - 12;
        int clipTop = listTop;
        int clipBottom = listTop + listHeight;

        gfx.drawString(font, "Active Tasks", x, y, 0xFFFFFF, false);
        y += lineH;

        for (TaskLogEntry e : entries) {
            if (e.completed()) continue;
            y = renderEntryIfVisible(gfx, e, x, right, y, lineH, clipTop, clipBottom);
        }

        completedHeaderY = y;
        String compTitle = showCompleted
                ? "Completed Tasks (click to collapse)"
                : "Completed Tasks (" + countCompleted() + ") (click to expand)";
        gfx.drawString(font, compTitle, x, y, 0xFFD0A0, false);
        y += lineH;

        if (showCompleted) {
            for (TaskLogEntry e : entries) {
                if (!e.completed()) continue;
                y = renderEntryIfVisible(gfx, e, x, right, y, lineH, clipTop, clipBottom);
            }
        }

        drawScrollbar(gfx);
    }

    private int renderEntryIfVisible(GuiGraphics gfx, TaskLogEntry e, int x, int right, int y, int lineH, int clipTop, int clipBottom) {
        int h = entryHeight(e, lineH);
        if (y + h < clipTop) return y + h;
        if (y > clipBottom) return y + h;

        int curY = y;
        String head = "[" + e.taskId() + "] " + (e.title() == null ? "" : e.title());
        if (!e.completed()) {
            head += " (Stage " + (e.stageIndex() + 1) + "/" + Math.max(1, totalStagesGuess(e)) + ")";
        } else {
            head += " (Completed)";
        }
        gfx.drawString(font, head, x, curY, e.completed() ? 0x70FF70 : 0xFFFFFF, false);
        curY += lineH;

        if (e.stageDescription() != null && !e.stageDescription().isBlank()) {
            gfx.drawString(font, e.stageDescription(), x + 6, curY, 0xAAAAAA, false);
            curY += lineH;
        }

        for (String p : e.objectivesProgress()) {
            gfx.drawString(font, "- " + p, x + 10, curY, 0xCCCCFF, false);
            curY += lineH;
        }

        curY += lineH; // blank
        return y + h;
    }

    private int totalStagesGuess(TaskLogEntry e) {
        return e.completed() ? e.stageIndex() : (e.stageIndex() + 1);
    }

    private int countCompleted() {
        int c = 0;
        for (TaskLogEntry e : entries) if (e.completed()) c++;
        return c;
    }

    private void drawScrollbar(GuiGraphics gfx) {
        if (contentHeight <= listHeight) return;
        int barX1 = this.width - 8;
        int barX2 = this.width - 4;
        int trackH = listHeight;
        int maxScroll = contentHeight - listHeight;
        float ratio = listHeight / (float) contentHeight;
        int barH = Math.max(20, (int) (trackH * ratio));
        int barY = listTop + (int) ((trackH - barH) * (scroll / (float) maxScroll));
        gfx.fill(barX1, listTop, barX2, listTop + trackH, 0x40000000);
        gfx.fill(barX1, barY, barX2, barY + barH, 0xFFAAAAAA);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (completedHeaderY >= 0) {
            // 注意：completedHeaderY 是逻辑坐标，需要减去 scroll 后和屏幕坐标比较
            double headerScreenY = completedHeaderY - scroll;
            if (mouseY >= headerScreenY && mouseY < headerScreenY + font.lineHeight + 2) {
                showCompleted = !showCompleted;
                recomputeContentHeight();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (contentHeight > listHeight) {
            int max = contentHeight - listHeight;
            scroll -= scrollY > 0 ? 20 : -20;
            if (scroll < 0) scroll = 0;
            if (scroll > max) scroll = max;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}