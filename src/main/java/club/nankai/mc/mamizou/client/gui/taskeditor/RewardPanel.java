package club.nankai.mc.mamizou.client.gui.taskeditor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 阶段奖励结构化编辑面板（去除 CycleButton，用 Button 循环类型）
 */
public class RewardPanel {

    private static final String[] TYPES = {"item", "xp", "command"};
    private final Font font;
    private final Consumer<AbstractWidget> adder;
    private final Listener listener;
    private final List<Row> rows = new ArrayList<>();
    private int x, y, width;
    private List<RewardModels.RewardEntry> entries;
    private Button addBtn;
    private Button rawBtn;
    private boolean built = false;
    private boolean visible = true;
    public RewardPanel(Font font,
                       int x, int y, int width,
                       List<RewardModels.RewardEntry> entries,
                       Consumer<AbstractWidget> adder,
                       Listener listener) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.entries = entries;
        this.adder = adder;
        this.listener = listener;
    }

    public void setBounds(int x, int y, int w) {
        this.x = x;
        this.y = y;
        this.width = w;
        layout();
    }

    public void setVisible(boolean v) {
        this.visible = v;
        updateVisibility();
    }

    public List<RewardModels.RewardEntry> getEntries() {
        applyRows();
        return entries;
    }

    public void setEntries(List<RewardModels.RewardEntry> list) {
        this.entries = list;
        rebuildRows();
    }

    public void renderOverlay(GuiGraphics gfx) {
        if (!visible) return;
        gfx.drawString(font, "Stage Rewards (" + entries.size() + ")", x, y - 12, 0xFFFFFFFF, false);
    }

    public void build() {
        if (built) return;
        built = true;
        addBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.reward.add_reward"), b -> {
            entries.add(new RewardModels.RewardEntry());
            rebuildRows();
            if (listener != null) listener.onChanged();
        }).pos(x, y).size(70, 20).build();
        adder.accept(addBtn);

        rawBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.reward.raw"), b -> {
            applyRows();
            if (listener != null) listener.onOpenRaw(entries);
        }).pos(x + width - 56, y).size(50, 20).build();
        adder.accept(rawBtn);

        rebuildRows();
    }

    private void rebuildRows() {
        if (!built) build();
        for (Row r : rows) r.setVisible(false);
        rows.clear();
        int baseY = y + 24;
        int idx = 0;
        for (RewardModels.RewardEntry e : entries) {
            Row row = new Row(e);
            row.build(baseY + idx * 22);
            rows.add(row);
            idx++;
        }
        layout();
    }

    private void layout() {
        if (!built) return;
        addBtn.setX(x);
        addBtn.setY(y);
        rawBtn.setX(x + width - 56);
        rawBtn.setY(y);
        int baseY = y + 24;
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).relayout(baseY + i * 22);
        }
    }

    private void applyRows() {
        for (Row r : rows) r.flush();
    }

    private void updateVisibility() {
        if (!built) return;
        addBtn.visible = visible;
        rawBtn.visible = visible;
        for (Row r : rows) r.setVisible(visible);
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    public interface Listener {
        void onChanged();

        void onOpenRaw(List<RewardModels.RewardEntry> entries);
    }

    private class Row {
        RewardModels.RewardEntry entry;
        Button typeBtn;
        EditBox itemBox;
        EditBox countBox;
        EditBox cmdBox;
        Button removeBtn;
        int typeIndex = 0;

        Row(RewardModels.RewardEntry e) {
            this.entry = e;
            // init index by entry.type
            for (int i = 0; i < TYPES.length; i++) {
                if (TYPES[i].equalsIgnoreCase(e.type)) {
                    typeIndex = i;
                    break;
                }
            }
        }

        void build(int rowY) {
            int colTypeW = 66;
            typeBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.reward." + TYPES[typeIndex]), b -> {
                typeIndex = (typeIndex + 1) % TYPES.length;
                entry.type = TYPES[typeIndex];
                typeBtn.setMessage(Component.translatable("gui.mamizou.task_editor.reward." + entry.type));
                updateFieldVisibility();
                if (listener != null) listener.onChanged();
            }).pos(x, rowY).size(colTypeW, 20).build();
            adder.accept(typeBtn);

            itemBox = new EditBox(font, x + colTypeW + 4, rowY, 120, 20, Component.translatable("gui.mamizou.task_editor.reward.item"));
            itemBox.setValue(entry.itemId == null ? "minecraft:stone" : entry.itemId);
            itemBox.setResponder(s -> {
                entry.itemId = s.trim();
                if (listener != null) listener.onChanged();
            });
            adder.accept(itemBox);

            countBox = new EditBox(font, x + colTypeW + 4 + 124, rowY, 48, 20, Component.translatable("gui.mamizou.task_editor.reward.count_xp"));
            countBox.setValue(String.valueOf(Math.max(1, entry.count)));
            countBox.setResponder(s -> {
                entry.count = parseInt(s, 1);
                if (entry.count < 1) entry.count = 1;
                countBox.setValue(String.valueOf(entry.count));
                if (listener != null) listener.onChanged();
            });
            adder.accept(countBox);

            cmdBox = new EditBox(font, x + colTypeW + 4, rowY, 180, 20, Component.translatable("gui.mamizou.task_editor.reward.command"));
            cmdBox.setValue(entry.cmd == null ? "" : entry.cmd);
            cmdBox.setResponder(s -> {
                entry.cmd = s;
                if (listener != null) listener.onChanged();
            });
            adder.accept(cmdBox);

            removeBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.reward.remove"), b -> {
                entries.remove(entry);
                rebuildRows();
                if (listener != null) listener.onChanged();
            }).pos(x + width - 22, rowY).size(20, 20).build();
            adder.accept(removeBtn);

            updateFieldVisibility();
        }

        void relayout(int yPos) {
            if (typeBtn == null) return;
            int colTypeW = 66;
            typeBtn.setX(x);
            typeBtn.setY(yPos);
            itemBox.setX(x + colTypeW + 4);
            itemBox.setY(yPos);
            countBox.setX(x + colTypeW + 4 + 124);
            countBox.setY(yPos);
            cmdBox.setX(x + colTypeW + 4);
            cmdBox.setY(yPos);
            removeBtn.setX(x + width - 22);
            removeBtn.setY(yPos);
            updateFieldVisibility();
        }

        void updateFieldVisibility() {
            if (typeBtn == null) return;
            String t = TYPES[typeIndex];
            boolean it = t.equals("item");
            boolean xp = t.equals("xp");
            boolean cmd = t.equals("command");
            itemBox.visible = visible && it;
            countBox.visible = visible && (it || xp);
            cmdBox.visible = visible && cmd;
            removeBtn.visible = visible;
        }

        void setVisible(boolean v) {
            if (typeBtn == null) return;
            typeBtn.visible = v;
            itemBox.visible = v;
            countBox.visible = v;
            cmdBox.visible = v;
            removeBtn.visible = v;
            updateFieldVisibility();
        }

        void flush() {
            if (!visible) return;
            entry.type = TYPES[typeIndex];
            switch (entry.type) {
                case "item" -> {
                    entry.itemId = itemBox.getValue().trim();
                    entry.count = parseInt(countBox.getValue(), 1);
                    if (entry.count < 1) entry.count = 1;
                }
                case "xp" -> {
                    entry.count = parseInt(countBox.getValue(), 1);
                    if (entry.count < 1) entry.count = 1;
                }
                case "command" -> {
                    entry.cmd = cmdBox.getValue();
                }
            }
        }
    }
}