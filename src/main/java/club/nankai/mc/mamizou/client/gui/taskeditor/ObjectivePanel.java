package club.nankai.mc.mamizou.client.gui.taskeditor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 结构化单目标编辑面板（去除 CycleButton，使用 Button 循环类型）
 * <p>
 * 修复: 防止 setResponder 内再次 setValue 造成无限递归 (StackOverflowError)。
 * 做法:
 * - 引入 suppressResponder 标志，程序化更新时屏蔽回调
 * - 仅在需要纠正用户输入时且值确实不同再写回
 */
public class ObjectivePanel {

    private static final String[] TYPES = {"dialogue", "kill", "collect"};
    private final Font font;
    private final Listener listener;
    private final Consumer<AbstractWidget> adder;
    // collect
    private final List<CollectRow> collectRows = new ArrayList<>();
    private final List<AbstractWidget> allWidgets = new ArrayList<>();
    private int x, y, width;
    private ObjectiveModels.ObjectiveModel model;
    // 类型循环按钮
    private Button typeBtn;
    private int typeIndex = 0;
    // dialogue
    private EditBox dlgNpc;
    private EditBox dlgTimes;
    // kill
    private EditBox killTarget;
    private EditBox killCount;
    private Button addCollectBtn;

    private Button rawBtn;
    private boolean visible = true;
    private boolean built = false;
    private boolean invalidCollect = false; // collect 为空标记
    // 防止递归更新的统一标志
    private boolean suppressResponder = false;

    public ObjectivePanel(Font font,
                          int x, int y, int width,
                          ObjectiveModels.ObjectiveModel initModel,
                          Consumer<AbstractWidget> adder,
                          Listener listener) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.model = initModel;
        this.adder = adder;
        this.listener = listener;
    }

    public void setBounds(int x, int y, int w) {
        this.x = x;
        this.y = y;
        this.width = w;
        layout();
    }

    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean v) {
        this.visible = v;
        updateVisibility();
    }

    public ObjectiveModels.ObjectiveModel getModel() {
        applyToModel();
        return model;
    }

    public void setModel(ObjectiveModels.ObjectiveModel m) {
        this.model = m;
        if (!built) build();
        String t = m == null ? "dialogue" : m.type();
        for (int i = 0; i < TYPES.length; i++) {
            if (TYPES[i].equalsIgnoreCase(t)) {
                typeIndex = i;
                break;
            }
        }
        syncFromModel();
    }

    public boolean isCollectInvalid() {
        applyToModel();
        return invalidCollect;
    }

    public void renderOverlay(GuiGraphics gfx) {
        if (!visible) return;
        gfx.drawString(font, "Objective (" + TYPES[typeIndex] + ")", x, y - 12, 0xFFFFFFFF, false);
        if (invalidCollect) {
            gfx.drawString(font, "Collect 列表不能为空", x + 140, y - 12, 0xFFFF6060, false);
        }
    }

    public void build() {
        if (built) return;
        built = true;

        int lineY = y;

        typeBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.objective." + TYPES[typeIndex]), b -> {
            cycleType();
            if (listener != null) listener.onChanged();
        }).pos(x, lineY).size(80, 20).build();
        add(typeBtn);

        rawBtn = Button.builder(Component.literal("Raw"), b -> {
            applyToModel();
            if (listener != null) listener.onOpenRaw(model);
        }).pos(x + width - 56, lineY).size(50, 20).build();
        add(rawBtn);

        // dialogue controls
        dlgNpc = new EditBox(font, x + 84, lineY, 120, 20, Component.literal("NPC Override"));
        dlgNpc.setResponder(s -> {
            if (suppressResponder) return;
            if (model instanceof ObjectiveModels.Dialogue d) {
                d.npcOverride = s.trim();
                if (listener != null) listener.onChanged();
            }
        });
        add(dlgNpc);

        dlgTimes = new EditBox(font, x + 208, lineY, 50, 20, Component.literal("Times"));
        dlgTimes.setResponder(s -> {
            if (suppressResponder) return;
            int parsed = parseInt(s, 1);
            if (parsed < 1) parsed = 1;
            if (model instanceof ObjectiveModels.Dialogue d) {
                if (d.times != parsed) {
                    d.times = parsed;
                }
            }
            // 仅当显示值需要纠正时才回写，避免递归
            String corrected = String.valueOf(parsed);
            if (!Objects.equals(corrected, dlgTimes.getValue())) {
                safeSet(dlgTimes, corrected);
            }
            if (listener != null) listener.onChanged();
        });
        add(dlgTimes);

        // kill row below (lineY + 24)
        int killY = lineY + 24;
        killTarget = new EditBox(font, x + 84, killY, 140, 20, Component.translatable("gui.mamizou.task_editor.objective.kill_target"));
        killTarget.setResponder(s -> {
            if (suppressResponder) return;
            if (model instanceof ObjectiveModels.Kill k) {
                k.target = s.trim().isEmpty() ? "minecraft:zombie" : s.trim();
                if (listener != null) listener.onChanged();
            }
        });
        add(killTarget);

        killCount = new EditBox(font, x + 228, killY, 50, 20, Component.translatable("gui.mamizou.task_editor.objective.count"));
        killCount.setResponder(s -> {
            if (suppressResponder) return;
            int parsed = parseInt(s, 1);
            if (parsed < 1) parsed = 1;
            if (model instanceof ObjectiveModels.Kill k) {
                if (k.count != parsed) k.count = parsed;
            }
            String corrected = String.valueOf(parsed);
            if (!Objects.equals(corrected, killCount.getValue())) {
                safeSet(killCount, corrected);
            }
            if (listener != null) listener.onChanged();
        });
        add(killCount);

        // collect rows base (lineY + 48)
        addCollectBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.objective.add_item"), b -> {
            addCollectRow("minecraft:stone", 1);
            if (listener != null) listener.onChanged();
        }).pos(x + 84, lineY + 48).size(60, 20).build();
        add(addCollectBtn);

        switchType(TYPES[typeIndex]);
        syncFromModel();
    }

    private void safeSet(EditBox box, String value) {
        if (Objects.equals(box.getValue(), value)) return;
        suppressResponder = true;
        box.setValue(value);
        suppressResponder = false;
    }

    private String typeLabel() {
        String key = "gui.mamizou.task_editor.objective." + TYPES[typeIndex];
        return Component.translatable(key).getString();
    }

    private void cycleType() {
        typeIndex = (typeIndex + 1) % TYPES.length;
        switchType(TYPES[typeIndex]);
        typeBtn.setMessage(Component.translatable("gui.mamizou.task_editor.objective." + TYPES[typeIndex]));
    }

    private void layout() {
        if (!built) return;
        typeBtn.setX(x);
        typeBtn.setY(y);
        rawBtn.setX(x + width - 56);
        rawBtn.setY(y);
        dlgNpc.setX(x + 84);
        dlgNpc.setY(y);
        dlgTimes.setX(x + 208);
        dlgTimes.setY(y);

        killTarget.setX(x + 84);
        killTarget.setY(y + 24);
        killCount.setX(x + 228);
        killCount.setY(y + 24);

        addCollectBtn.setX(x + 84);
        addCollectBtn.setY(y + 48);

        int startY = y + 72;
        for (int i = 0; i < collectRows.size(); i++) {
            CollectRow row = collectRows.get(i);
            int ry = startY + i * 22;
            row.itemBox.setX(x + 84);
            row.itemBox.setY(ry);
            row.countBox.setX(x + 240);
            row.countBox.setY(ry);
            row.removeBtn.setX(x + 300);
            row.removeBtn.setY(ry);
        }
    }

    private void switchType(String type) {
        applyToModel();
        switch (type) {
            case "dialogue" -> {
                if (!(model instanceof ObjectiveModels.Dialogue)) model = new ObjectiveModels.Dialogue();
            }
            case "kill" -> {
                if (!(model instanceof ObjectiveModels.Kill)) model = new ObjectiveModels.Kill();
            }
            case "collect" -> {
                if (!(model instanceof ObjectiveModels.Collect)) model = new ObjectiveModels.Collect();
            }
        }
        syncFromModel();
        updateVisibility();
    }

    private void syncFromModel() {
        if (!built || model == null) return;
        suppressResponder = true;
        try {
            if (model instanceof ObjectiveModels.Dialogue d) {
                safeSet(dlgNpc, d.npcOverride == null ? "" : d.npcOverride);
                if (d.times < 1) d.times = 1;
                safeSet(dlgTimes, String.valueOf(d.times));
            } else if (model instanceof ObjectiveModels.Kill k) {
                safeSet(killTarget, k.target == null ? "" : k.target);
                if (k.count < 1) k.count = 1;
                safeSet(killCount, String.valueOf(k.count));
            } else if (model instanceof ObjectiveModels.Collect c) {
                rebuildCollectRows(c);
            }
        } finally {
            suppressResponder = false;
        }
        layout();
    }

    private void applyToModel() {
        if (model instanceof ObjectiveModels.Dialogue d) {
            d.npcOverride = dlgNpc.getValue().trim();
            int parsed = parseInt(dlgTimes.getValue(), 1);
            if (parsed < 1) parsed = 1;
            d.times = parsed;
        } else if (model instanceof ObjectiveModels.Kill k) {
            k.target = killTarget.getValue().trim().isEmpty() ? "minecraft:zombie" : killTarget.getValue().trim();
            int parsed = parseInt(killCount.getValue(), 1);
            if (parsed < 1) parsed = 1;
            k.count = parsed;
        } else if (model instanceof ObjectiveModels.Collect c) {
            c.items.clear();
            for (CollectRow row : collectRows) {
                String id = row.itemBox.getValue().trim();
                if (id.isBlank()) continue;
                int cnt = parseInt(row.countBox.getValue(), 1);
                if (cnt < 1) cnt = 1;
                ObjectiveModels.Collect.CollectItem ci = new ObjectiveModels.Collect.CollectItem();
                ci.itemId = id;
                ci.count = cnt;
                c.items.add(ci);
            }
            invalidCollect = c.items.isEmpty();
        }
    }

    private void rebuildCollectRows(ObjectiveModels.Collect c) {
        clearCollectRows();
        if (c.items.isEmpty()) {
            addCollectRow("minecraft:stone", 1);
        } else {
            for (ObjectiveModels.Collect.CollectItem it : c.items) {
                addCollectRow(it.itemId, it.count);
            }
        }
    }

    private void clearCollectRows() {
        for (CollectRow r : collectRows) {
            removeWidget(r.itemBox);
            removeWidget(r.countBox);
            removeWidget(r.removeBtn);
        }
        collectRows.clear();
    }

    private void addCollectRow(String item, int count) {
        CollectRow row = new CollectRow();
        row.itemBox = new EditBox(font, x + 84, y + 72, 150, 20, Component.translatable("gui.mamizou.task_editor.objective.item"));
        row.itemBox.setValue(item);
        row.itemBox.setResponder(s -> {
            if (suppressResponder) return;
            if (listener != null) listener.onChanged();
        });
        row.countBox = new EditBox(font, x + 240, y + 72, 50, 20, Component.translatable("gui.mamizou.task_editor.objective.count"));
        row.countBox.setValue(String.valueOf(Math.max(1, count)));
        row.countBox.setResponder(s -> {
            if (suppressResponder) return;
            if (listener != null) listener.onChanged();
        });
        row.removeBtn = Button.builder(Component.translatable("gui.mamizou.task_editor.objective.remove"), b -> {
            collectRows.remove(row);
            removeWidget(row.itemBox);
            removeWidget(row.countBox);
            removeWidget(row.removeBtn);
            layout();
            if (listener != null) listener.onChanged();
        }).pos(x + 300, y + 72).size(18, 20).build();
        add(row.itemBox);
        add(row.countBox);
        add(row.removeBtn);
        collectRows.add(row);
        layout();
    }

    private void add(AbstractWidget w) {
        adder.accept(w);
        allWidgets.add(w);
    }

    private void removeWidget(AbstractWidget w) {
        if (w == null) return;
        w.visible = false;
    }

    private void updateVisibility() {
        if (!built) return;
        boolean showDialogue = visible && model instanceof ObjectiveModels.Dialogue;
        boolean showKill = visible && model instanceof ObjectiveModels.Kill;
        boolean showCollect = visible && model instanceof ObjectiveModels.Collect;

        typeBtn.visible = visible;
        rawBtn.visible = visible;

        dlgNpc.visible = showDialogue;
        dlgTimes.visible = showDialogue;

        killTarget.visible = showKill;
        killCount.visible = showKill;

        addCollectBtn.visible = showCollect;
        for (CollectRow r : collectRows) {
            r.itemBox.visible = showCollect;
            r.countBox.visible = showCollect;
            r.removeBtn.visible = showCollect;
        }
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

        void onOpenRaw(ObjectiveModels.ObjectiveModel model);
    }

    private static final class CollectRow {
        EditBox itemBox;
        EditBox countBox;
        Button removeBtn;
    }
}