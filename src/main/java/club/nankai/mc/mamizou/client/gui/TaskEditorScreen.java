package club.nankai.mc.mamizou.client.gui;

import club.nankai.mc.mamizou.client.gui.taskeditor.*;
import club.nankai.mc.mamizou.storage.JsonUtils;
import club.nankai.mc.mamizou.storage.TaskStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.*;

/**
 * 多层级 / 递进式 任务编辑器 (Progressive Disclosure)
 * <p>
 * 修复:
 * - 上一版 addDyn 仅接受 Button，导致 addDyn(taskIdBox) 等调用编译错误 (EditBox -> Button)。
 * 现改为泛型 <T extends AbstractWidget> addDyn(T w) 支持所有部件。
 */
public class TaskEditorScreen extends Screen {

    private final Map<Integer, Integer> stageObjectiveIndex = new HashMap<>();
    private final String focusNpcId;
    private final List<String> validationErrors = new ArrayList<>();
    private final List<Button> taskButtons = new ArrayList<>();
    /* ================ 右侧动态控件集合 ================ */
    private final List<AbstractWidget> dynamic = new ArrayList<>();
    /* ================ 基础数据 ================ */
    private Map<String, TaskStorage.TaskDef> taskMap = new LinkedHashMap<>();
    private TaskStorage.TaskDef curTask;
    private int curStageIndex = -1;
    private boolean dirty = false;
    /* ================ 布局相关 ================ */
    private int leftWidth = 210;
    private int contentX;
    private int contentWidth;
    /* ================ 左列控件 ================ */
    private EditBox searchBox;
    private Button newTaskBtn;
    private Button copyTaskBtn;
    private Button deleteTaskBtn;
    private int taskScroll;
    private int taskButtonsBaseY;
    private ViewMode mode = ViewMode.TASK_LIST_ROOT;
    /* ================ BASIC 控件 ================ */
    private EditBox taskIdBox, taskDisplayBox, taskPrereqBox, taskMultiNpcBox;
    private MultiLineEditBox taskDescBox;
    /* ================ STAGE 编辑控件 ================ */
    private EditBox stageNpcBox, stageDisplayBox, stageMultiBox;
    private MultiLineEditBox stageResponseBox;
    /* ================ OBJECTIVE 面板控件 ================ */
    private ObjectivePanel objectivePanel;
    private Button objPrevBtn, objNextBtn, objAddBtn, objDelBtn, objCopyBtn, objRawBtn;
    /* ================ REWARD 面板 ================ */
    private RewardPanel finalRewardPanel;
    private RewardPanel stageRewardPanel;
    /* ================ JSON 编辑控件 ================ */
    private MultiLineEditBox jsonBox;
    private Button jsonToggleBtn;
    private boolean jsonEditable = false;
    public TaskEditorScreen(String focusNpcId) {
        super(Component.translatable("gui.mamizou.task_editor.title"));
        this.focusNpcId = focusNpcId;
    }

    @Override
    protected void init() {
        clearWidgets();
        loadTasks();
        selectDefaultTask();
        computeLayout();
        buildLeftColumn();
        buildModeUI();
        validateCurrent();
    }

    private void computeLayout() {
        leftWidth = Math.min(240, Math.max(180, this.width / 5));
        contentX = leftWidth + 8;
        contentWidth = this.width - contentX - 8;
    }

    private void loadTasks() {
        taskMap = new LinkedHashMap<>(TaskStorage.loadAll());
    }

    private void selectDefaultTask() {
        if (curTask == null && !taskMap.isEmpty()) {
            curTask = taskMap.values().iterator().next();
            curStageIndex = curTask.stages.isEmpty() ? -1 : 0;
        }
    }

    /* ---------------- 左列 ---------------- */
    private void buildLeftColumn() {
        taskButtons.clear();
        int x = 6;
        int y = 8;

        searchBox = new EditBox(font, x, y, leftWidth - 12, 18, Component.translatable("gui.mamizou.task_editor.search"));
        searchBox.setResponder(s -> rebuildTaskButtons());
        addRenderableWidget(searchBox);
        y += 22;

        newTaskBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.task_editor.new_task"), b -> {
            if (!maybeSwitchTask()) return;
            createNewTask();
        }).pos(x, y).size(leftWidth - 12, 20).build());
        y += 22;

        copyTaskBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.task_editor.copy_task"), b -> {
            if (curTask != null) copyCurrentTask();
        }).pos(x, y).size(leftWidth - 12, 20).build());
        y += 22;

        deleteTaskBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.task_editor.delete_task"), b -> {
            if (curTask != null) deleteCurrentTask();
        }).pos(x, y).size(leftWidth - 12, 20).build());
        y += 28;

        taskButtonsBaseY = y;
        rebuildTaskButtons();
    }

    private void rebuildTaskButtons() {
        for (Button b : taskButtons) removeWidget(b);
        taskButtons.clear();

        List<TaskStorage.TaskDef> list = new ArrayList<>(taskMap.values());
        list.sort(Comparator.comparing(t -> t.id));
        String filter = searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        if (!filter.isEmpty()) list.removeIf(t -> t.id == null || !t.id.toLowerCase(Locale.ROOT).contains(filter));

        int entryH = 18;
        int maxVisible = Math.max(3, (this.height - taskButtonsBaseY - 50) / (entryH + 2));
        int maxScroll = Math.max(0, list.size() - maxVisible);
        taskScroll = Math.min(taskScroll, maxScroll);

        int start = taskScroll;
        int end = Math.min(list.size(), start + maxVisible);
        int y = taskButtonsBaseY;
        int x = 6;
        for (int i = start; i < end; i++) {
            TaskStorage.TaskDef def = list.get(i);
            String label = (dirty && def == curTask ? "*" : "") + def.id;
            Button btn = Button.builder(Component.literal(label), b -> {
                if (curTask != def) {
                    if (!maybeSwitchTask()) return;
                    curTask = def;
                    curStageIndex = def.stages.isEmpty() ? -1 : 0;
                    stageObjectiveIndex.clear();
                    mode = ViewMode.TASK_LIST_ROOT;
                    dirty = false;
                    buildModeUI();
                }
            }).pos(x, y).size(leftWidth - 12, entryH).build();
            if (def == curTask) btn.active = false;
            addRenderableWidget(btn);
            taskButtons.add(btn);
            y += entryH + 2;
        }

        if (list.size() > maxVisible) {
            Button up = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.task_editor.up"), b -> {
                taskScroll = Math.max(0, taskScroll - 1);
                rebuildTaskButtons();
            }).pos(x, y + 2).size((leftWidth - 18) / 2, 18).build());
            Button down = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.task_editor.down"), b -> {
                taskScroll = Math.min(maxScroll, taskScroll + 1);
                rebuildTaskButtons();
            }).pos(x + (leftWidth - 18) / 2 + 6, y + 2).size((leftWidth - 18) / 2, 18).build());
            taskButtons.add(up);
            taskButtons.add(down);
        }
    }

    /* ---------------- 多层模式 ---------------- */
    private void buildModeUI() {
        clearDynamic();
        switch (mode) {
            case TASK_LIST_ROOT -> buildRootOverview();
            case TASK_BASICS -> buildTaskBasicsUI();
            case STAGE_LIST -> buildStageListUI();
            case STAGE_EDIT -> buildStageEditUI();
            case OBJECTIVE_EDIT -> buildObjectiveEditUI();
            case REWARD_EDIT -> buildRewardEditUI();
            case JSON_EDIT -> buildJsonUI();
        }
        validateCurrent();
    }

    private void clearDynamic() {
        for (AbstractWidget w : dynamic) removeWidget(w);
        dynamic.clear();
    }

    /* ---------- Root Overview ---------- */
    private void buildRootOverview() {
        if (curTask == null) {
            addDyn(label(Component.translatable("gui.mamizou.task_editor.no_task_selected"), contentX, 16));
            return;
        }
        int y = 16;
        addDyn(label(Component.translatable("gui.mamizou.task_editor.task", curTask.id), contentX, y));
        y += 14;
        addDyn(label(Component.translatable("gui.mamizou.task_editor.display", (curTask.display == null ? "" : curTask.display)), contentX, y));
        y += 14;
        addDyn(label(Component.translatable("gui.mamizou.task_editor.stages", curTask.stages.size()), contentX, y));
        y += 14;

        int dialogue = 0, kill = 0, collectItems = 0;
        for (TaskStorage.StageDef st : curTask.stages) {
            List<Map<String, Object>> objs = ensureObjectivesList(st);
            for (Map<String, Object> m : objs) {
                switch (Objects.toString(m.get("type"), "")) {
                    case "dialogue" -> dialogue++;
                    case "kill" -> {
                        Object c = m.get("count");
                        if (c instanceof Number n) kill += Math.max(1, n.intValue());
                    }
                    case "collect" -> {
                        Object items = m.get("items");
                        if (items instanceof List<?> list) collectItems += list.size();
                    }
                }
            }
        }
        addDyn(label(Component.translatable("gui.mamizou.task_editor.dialogue_obj", dialogue), contentX, y));
        y += 14;
        addDyn(label(Component.translatable("gui.mamizou.task_editor.kill_total", kill), contentX, y));
        y += 14;
        addDyn(label(Component.translatable("gui.mamizou.task_editor.collect_entries", collectItems), contentX, y));
        y += 20;

        int btnW = 140;
        addDyn(createButton("Edit Basics", contentX, y, btnW, 20, () -> {
            applyEdits();
            mode = ViewMode.TASK_BASICS;
            buildModeUI();
        }));
        y += 22;
        addDyn(createButton("Stages", contentX, y, btnW, 20, () -> {
            applyEdits();
            mode = ViewMode.STAGE_LIST;
            buildModeUI();
        }));
        y += 22;
        addDyn(createButton("Objectives", contentX, y, btnW, 20, () -> {
            if (curStageIndex < 0 || curStageIndex >= curTask.stages.size()) {
                if (!curTask.stages.isEmpty()) curStageIndex = 0;
            }
            if (curStageIndex >= 0) {
                applyEdits();
                mode = ViewMode.OBJECTIVE_EDIT;
                buildModeUI();
            }
        })).setTooltip(Tooltip.create(Component.translatable("gui.mamizou.task_editor.edit_objectives_tooltip")));
        y += 22;
        addDyn(createButton("Rewards", contentX, y, btnW, 20, () -> {
            applyEdits();
            mode = ViewMode.REWARD_EDIT;
            buildModeUI();
        }));
        y += 22;
        addDyn(createButton("JSON", contentX, y, btnW, 20, () -> {
            applyEdits();
            mode = ViewMode.JSON_EDIT;
            buildModeUI();
        }));
        y += 22;

        y += 8;
        addDyn(label(Component.translatable("gui.mamizou.task_editor.stage_preview"), contentX, y));
        y += 12;
        int maxPreview = (this.height - y - 40) / 14;
        for (int i = 0; i < curTask.stages.size() && i < maxPreview; i++) {
            TaskStorage.StageDef st = curTask.stages.get(i);
            String name = (i == curStageIndex ? ">" : " ") + (i + 1) + ". " + (st.display == null ? "" : st.display);
            int finalI = i;
            Button b = createButton(name, contentX, y, Math.min(220, contentWidth - 8), 18, () -> {
                curStageIndex = finalI;
                dirty = true;
                buildModeUI();
            });
            if (i == curStageIndex) b.active = false;
            addDyn(b);
            y += 20;
        }

        int bottomY = this.height - 50;
        addDyn(createButton("Save (Ctrl+S)", contentX, bottomY, 150, 20, this::saveAll));
        addDyn(createButton("Revert", contentX + 160, bottomY, 90, 20, this::revertCurrent));
    }

    /* ---------- Task Basics ---------- */
    private void buildTaskBasicsUI() {
        addDyn(backButton(() -> {
            applyEdits();
            mode = ViewMode.TASK_LIST_ROOT;
            buildModeUI();
        }));
        if (curTask == null) {
            addDyn(label(Component.literal("No task selected."), contentX, 40));
            return;
        }
        int y = 40;
        int lineH = 18;
        int gap = 6;
        int half = contentWidth / 2 - 6;

        taskIdBox = new EditBox(font, contentX, y, half, lineH, Component.literal("Task ID"));
        taskDisplayBox = new EditBox(font, contentX + half + 8, y, half, lineH, Component.literal("Display"));
        addDyn(taskIdBox);
        addDyn(taskDisplayBox);
        y += lineH + gap;

        taskPrereqBox = new EditBox(font, contentX, y, contentWidth, lineH, Component.literal("Prerequisites (csv)"));
        addDyn(taskPrereqBox);
        y += lineH + gap;

        taskMultiNpcBox = new EditBox(font, contentX, y, 120, lineH, Component.literal("MultiNPC?"));
        addDyn(taskMultiNpcBox);
        y += lineH + gap;

        taskDescBox = new MultiLineEditBox(font, contentX, y, contentWidth, 60, Component.literal("Description (placeholder)"), Component.empty());
        addDyn(taskDescBox);
        y += 60 + 12;

        taskIdBox.setValue(curTask.id == null ? "" : curTask.id);
        taskDisplayBox.setValue(curTask.display == null ? "" : curTask.display);
        taskPrereqBox.setValue(String.join(",", curTask.prerequisites));
        taskMultiNpcBox.setValue(Boolean.toString(curTask.isMultiNPC));

        addDyn(createButton("Apply", contentX, y, 80, 20, () -> {
            applyEdits();
            mode = ViewMode.TASK_LIST_ROOT;
            buildModeUI();
        }));
    }

    /* ---------- Stage List ---------- */
    private void buildStageListUI() {
        addDyn(backButton(() -> {
            applyEdits();
            mode = ViewMode.TASK_LIST_ROOT;
            buildModeUI();
        }));
        if (curTask == null) {
            addDyn(label(Component.literal("No task selected"), contentX, 40));
            return;
        }
        int y = 40;
        addDyn(createButton("+ Add Stage", contentX, y, 120, 20, this::quickAddStage));
        y += 26;

        int cardW = Math.min(420, contentWidth - 8);
        for (int i = 0; i < curTask.stages.size(); i++) {
            TaskStorage.StageDef st = curTask.stages.get(i);
            String header = (i == curStageIndex ? ">" : "") + "Stage " + (i + 1) + " : " + (st.display == null ? "" : st.display);
            int finalI = i;
            Button open = createButton(header, contentX, y, cardW, 22, () -> {
                curStageIndex = finalI;
                mode = ViewMode.STAGE_EDIT;
                buildModeUI();
            });
            if (i == curStageIndex) open.active = false;
            addDyn(open);
            y += 24;
            List<Map<String, Object>> objs = ensureObjectivesList(st);
            StringBuilder types = new StringBuilder();
            for (int k = 0; k < objs.size(); k++) {
                if (k > 0) types.append(", ");
                types.append(Objects.toString(objs.get(k).get("type"), "?"));
            }
            addDyn(label(Component.literal("  Objectives: [" + types + "]"), contentX + 8, y));
            y += 12;
            addDyn(label(Component.literal("  Reward: " + (st.reward == null || st.reward.isEmpty() ? "None" : "Yes")), contentX + 8, y));
            y += 14;
        }

        if (curStageIndex >= 0) {
            int bottom = this.height - 52;
            addDyn(createButton("Stage ↑", contentX, bottom, 80, 20, () -> moveStage(-1)));
            addDyn(createButton("Stage ↓", contentX + 86, bottom, 80, 20, () -> moveStage(1)));
            addDyn(createButton("Delete", contentX + 172, bottom, 80, 20, this::deleteStage));
        }
    }

    /* ---------- Stage Edit ---------- */
    private void buildStageEditUI() {
        addDyn(backButton(() -> {
            applyEdits();
            mode = ViewMode.STAGE_LIST;
            buildModeUI();
        }));
        if (curTask == null || curStageIndex < 0 || curStageIndex >= curTask.stages.size()) {
            addDyn(label(Component.literal("No stage selected"), contentX, 40));
            return;
        }
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        int y = 40;
        int lineH = 18;
        int gap = 6;
        int half = contentWidth / 2 - 6;

        stageNpcBox = new EditBox(font, contentX, y, half, lineH, Component.literal("NPC"));
        stageDisplayBox = new EditBox(font, contentX + half + 8, y, half, lineH, Component.literal("Display"));
        addDyn(stageNpcBox);
        addDyn(stageDisplayBox);
        y += lineH + gap;

        stageResponseBox = new MultiLineEditBox(font, contentX, y, contentWidth, 60, Component.literal("Response"), Component.empty());
        addDyn(stageResponseBox);
        y += 60 + gap;

        stageMultiBox = new EditBox(font, contentX, y, 160, lineH, Component.literal("requires_multiple_interactions"));
        addDyn(stageMultiBox);
        y += lineH + 10;

        addDyn(createButton("Objectives", contentX, y, 110, 20, () -> {
            applyEdits();
            mode = ViewMode.OBJECTIVE_EDIT;
            buildModeUI();
        }));
        addDyn(createButton("Stage Rewards", contentX + 120, y, 120, 20, () -> {
            applyEdits();
            mode = ViewMode.REWARD_EDIT;
            buildModeUI();
        }));
        y += 26;

        stageNpcBox.setValue(st.npc == null ? "" : st.npc);
        stageDisplayBox.setValue(st.display == null ? "" : st.display);
        stageResponseBox.setValue(st.response == null ? "" : st.response);
        stageMultiBox.setValue(Boolean.toString(st.requires_multiple_interactions));

        int bottom = this.height - 50;
        addDyn(createButton("Apply", contentX, bottom, 70, 20, () -> {
            applyEdits();
            mode = ViewMode.STAGE_LIST;
            buildModeUI();
        }));
        addDyn(createButton("Delete", contentX + 80, bottom, 70, 20, this::deleteStage));
        addDyn(createButton("↑", contentX + 160, bottom, 30, 20, () -> moveStage(-1)));
        addDyn(createButton("↓", contentX + 194, bottom, 30, 20, () -> moveStage(1)));
    }

    /* ---------- Objective Edit ---------- */
    private void buildObjectiveEditUI() {
        addDyn(backButton(() -> {
            applyEdits();
            mode = ViewMode.STAGE_EDIT;
            buildModeUI();
        }));
        if (curTask == null || curStageIndex < 0 || curStageIndex >= curTask.stages.size()) {
            addDyn(label(Component.literal("No stage selected"), contentX, 40));
            return;
        }
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        int idx = getCurrentObjectiveIndex();
        if (idx >= objs.size()) {
            idx = 0;
            setCurrentObjectiveIndex(idx);
        }

        int y = 38;
        objPrevBtn = createButton("<", contentX, y, 22, 18, () -> switchObjective(-1));
        objNextBtn = createButton(">", contentX + 26, y, 22, 18, () -> switchObjective(1));
        objAddBtn = createButton("+", contentX + 52, y, 22, 18, this::addObjective);
        objDelBtn = createButton("-", contentX + 76, y, 22, 18, this::deleteObjective);
        objCopyBtn = createButton("Copy", contentX + 100, y, 50, 18, this::copyObjective);
        objRawBtn = createButton("Raw", contentX + 154, y, 40, 18, this::openObjectiveRaw);
        addDyn(objPrevBtn);
        addDyn(objNextBtn);
        addDyn(objAddBtn);
        addDyn(objDelBtn);
        addDyn(objCopyBtn);
        addDyn(objRawBtn);
        y += 24;

        objectivePanel = new ObjectivePanel(font, contentX, y, contentWidth,
                ObjectiveModels.parse(objs.get(idx)),
                w -> {
                    addRenderableWidget(w);
                    dynamic.add(w);
                },
                new ObjectivePanel.Listener() {
                    @Override
                    public void onChanged() {
                        markDirty();
                    }

                    @Override
                    public void onOpenRaw(ObjectiveModels.ObjectiveModel model) {
                        minecraft.setScreen(new RawJsonPopupScreen(TaskEditorScreen.this, "Objective JSON", () -> model.toMap()));
                    }
                });
        objectivePanel.build();
        objectivePanel.setVisible(true);

        addDyn(label(Component.literal("Objective " + (idx + 1) + "/" + objs.size()), contentX + 210, 40));
        addDyn(createButton("Apply", contentX, this.height - 50, 70, 20, () -> {
            flushObjectivePanel();
            applyEdits();
            mode = ViewMode.STAGE_EDIT;
            buildModeUI();
        }));
        updateObjectiveNavButtons(objs);
    }

    private void updateObjectiveNavButtons(List<Map<String, Object>> objs) {
        int size = objs.size();
        objPrevBtn.active = size > 1;
        objNextBtn.active = size > 1;
        objDelBtn.active = size > 1;
    }

    /* ---------- Reward Edit ---------- */
    private void buildRewardEditUI() {
        addDyn(backButton(() -> {
            applyEdits();
            mode = (curStageIndex >= 0 && curStageIndex < (curTask == null ? 0 : curTask.stages.size()))
                    ? ViewMode.STAGE_EDIT : ViewMode.TASK_LIST_ROOT;
            buildModeUI();
        }));
        if (curTask == null) {
            addDyn(label(Component.literal("No task selected"), contentX, 40));
            return;
        }
        int baseY = 40;
        finalRewardPanel = new RewardPanel(font, contentX, baseY, contentWidth,
                RewardModels.parseRewardMap(curTask.rewards),
                w -> {
                    addRenderableWidget(w);
                    dynamic.add(w);
                },
                new RewardPanel.Listener() {
                    @Override
                    public void onChanged() {
                        markDirty();
                    }

                    @Override
                    public void onOpenRaw(List<RewardModels.RewardEntry> entries) {
                        minecraft.setScreen(new RawJsonPopupScreen(TaskEditorScreen.this, "Final Rewards JSON", () -> RewardModels.toRewardMap(entries)));
                    }
                });
        finalRewardPanel.build();
        finalRewardPanel.setVisible(true);

        stageRewardPanel = new RewardPanel(font, contentX, baseY + 210, contentWidth,
                (curStageIndex >= 0 && curStageIndex < curTask.stages.size())
                        ? RewardModels.parseRewardMap(curTask.stages.get(curStageIndex).reward)
                        : new ArrayList<>(),
                w -> {
                    addRenderableWidget(w);
                    dynamic.add(w);
                },
                new RewardPanel.Listener() {
                    @Override
                    public void onChanged() {
                        markDirty();
                    }

                    @Override
                    public void onOpenRaw(List<RewardModels.RewardEntry> entries) {
                        minecraft.setScreen(new RawJsonPopupScreen(TaskEditorScreen.this, "Stage Rewards JSON", () -> RewardModels.toRewardMap(entries)));
                    }
                });
        stageRewardPanel.build();
        stageRewardPanel.setVisible(true);

        addDyn(createButton("Apply", contentX, this.height - 50, 70, 20, () -> {
            applyEdits();
            mode = ViewMode.STAGE_EDIT;
            buildModeUI();
        }));
    }

    /* ---------- JSON Edit ---------- */
    private void buildJsonUI() {
        addDyn(backButton(() -> {
            applyEdits();
            mode = ViewMode.TASK_LIST_ROOT;
            buildModeUI();
        }));
        if (curTask == null) {
            addDyn(label(Component.literal("No task selected"), contentX, 40));
            return;
        }
        jsonBox = new MultiLineEditBox(font, contentX, 40, contentWidth, this.height - 120,
                Component.literal("Task JSON"), Component.empty());
        jsonBox.setValue(JsonUtils.GSON.toJson(curTask));
        addDyn(jsonBox);

        jsonToggleBtn = createButton(jsonEditable ? "Apply JSON" : "Edit JSON",
                contentX, this.height - 70, 100, 20, this::toggleJsonMode);
        addDyn(jsonToggleBtn);

        addDyn(createButton("Save", contentX + 110, this.height - 70, 70, 20, this::saveAll));
    }

    private void toggleJsonMode() {
        if (curTask == null) return;
        if (!jsonEditable) {
            jsonEditable = true;
            jsonToggleBtn.setMessage(Component.literal("Apply JSON"));
        } else {
            try {
                TaskStorage.TaskDef parsed = JsonUtils.GSON.fromJson(jsonBox.getValue(), TaskStorage.TaskDef.class);
                if (parsed != null && parsed.id != null && !parsed.id.isBlank()) {
                    taskMap.remove(curTask.id);
                    taskMap.put(parsed.id, parsed);
                    curTask = parsed;
                    curStageIndex = curTask.stages.isEmpty() ? -1 : Math.min(curStageIndex, curTask.stages.size() - 1);
                    dirty = true;
                }
            } catch (Exception ignored) {
            }
            jsonEditable = false;
            jsonToggleBtn.setMessage(Component.literal("Edit JSON"));
            jsonBox.setValue(JsonUtils.GSON.toJson(curTask));
        }
    }

    /* ---------------- 多目标辅助 ---------------- */
    private List<Map<String, Object>> ensureObjectivesList(TaskStorage.StageDef st) {
        if (st.objectives == null) st.objectives = new ArrayList<>();
        if (st.objectives.isEmpty()) {
            if (st.objective != null && !st.objective.isEmpty()) {
                st.objectives.add(new LinkedHashMap<>(st.objective));
            } else {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("type", "dialogue");
                m.put("times", 1);
                st.objectives.add(m);
            }
        }
        return st.objectives;
    }

    private int getCurrentObjectiveIndex() {
        return stageObjectiveIndex.getOrDefault(curStageIndex, 0);
    }

    private void setCurrentObjectiveIndex(int idx) {
        stageObjectiveIndex.put(curStageIndex, idx);
    }

    private void switchObjective(int delta) {
        if (curTask == null || curStageIndex < 0 || curStageIndex >= curTask.stages.size()) return;
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        int cur = getCurrentObjectiveIndex();
        cur = Math.floorMod(cur + delta, objs.size());
        setCurrentObjectiveIndex(cur);
        flushObjectivePanel();
        mode = ViewMode.OBJECTIVE_EDIT;
        buildModeUI();
        markDirty();
    }

    private void addObjective() {
        if (curTask == null || curStageIndex < 0) return;
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", "dialogue");
        m.put("times", 1);
        objs.add(m);
        setCurrentObjectiveIndex(objs.size() - 1);
        markDirty();
        buildModeUI();
    }

    private void deleteObjective() {
        if (curTask == null || curStageIndex < 0) return;
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        if (objs.size() <= 1) return;
        int idx = getCurrentObjectiveIndex();
        objs.remove(idx);
        if (idx >= objs.size()) idx = objs.size() - 1;
        setCurrentObjectiveIndex(idx);
        markDirty();
        buildModeUI();
    }

    private void copyObjective() {
        if (curTask == null || curStageIndex < 0) return;
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        int idx = getCurrentObjectiveIndex();
        if (idx < 0 || idx >= objs.size()) return;
        Map<String, Object> copy = JsonUtils.GSON.fromJson(JsonUtils.GSON.toJson(objs.get(idx)), Map.class);
        objs.add(idx + 1, copy);
        setCurrentObjectiveIndex(idx + 1);
        markDirty();
        buildModeUI();
    }

    private void openObjectiveRaw() {
        if (curTask == null || curStageIndex < 0) return;
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        int idx = getCurrentObjectiveIndex();
        if (idx < 0 || idx >= objs.size()) return;
        Map<String, Object> obj = objs.get(idx);
        minecraft.setScreen(new RawJsonPopupScreen(this, "Objective JSON", () -> obj));
    }

    private void flushObjectivePanel() {
        if (mode != ViewMode.OBJECTIVE_EDIT) return;
        if (curTask == null || curStageIndex < 0 || curStageIndex >= curTask.stages.size()) return;
        if (objectivePanel == null) return;
        TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
        List<Map<String, Object>> objs = ensureObjectivesList(st);
        int idx = getCurrentObjectiveIndex();
        if (idx < 0 || idx >= objs.size()) return;
        ObjectiveModels.ObjectiveModel model = objectivePanel.getModel();
        objs.set(idx, model.toMap());
        if (objs.size() == 1) st.objective = new LinkedHashMap<>(objs.getFirst());
        else st.objective = new LinkedHashMap<>();
    }

    /* ---------------- CRUD 任务/阶段 ---------------- */
    private void createNewTask() {
        String base = "new_task";
        String id = base;
        int i = 1;
        while (taskMap.containsKey(id)) id = base + "_" + i++;
        TaskStorage.TaskDef def = new TaskStorage.TaskDef();
        def.id = id;
        def.display = "New Task";
        taskMap.put(def.id, def);
        curTask = def;
        curStageIndex = -1;
        dirty = true;
        rebuildTaskButtons();
        buildModeUI();
    }

    private void copyCurrentTask() {
        if (curTask == null) return;
        TaskStorage.TaskDef copy = JsonUtils.GSON.fromJson(JsonUtils.GSON.toJson(curTask), TaskStorage.TaskDef.class);
        String base = copy.id + "_copy";
        String id = base;
        int i = 1;
        while (taskMap.containsKey(id)) id = base + "_" + i++;
        copy.id = id;
        taskMap.put(id, copy);
        curTask = copy;
        curStageIndex = copy.stages.isEmpty() ? -1 : 0;
        dirty = true;
        rebuildTaskButtons();
        buildModeUI();
    }

    private void deleteCurrentTask() {
        if (curTask == null) return;
        taskMap.remove(curTask.id);
        if (taskMap.isEmpty()) {
            curTask = null;
            curStageIndex = -1;
        } else {
            curTask = taskMap.values().iterator().next();
            curStageIndex = curTask.stages.isEmpty() ? -1 : 0;
        }
        dirty = true;
        rebuildTaskButtons();
        buildModeUI();
    }

    private void quickAddStage() {
        if (curTask == null) return;
        TaskStorage.StageDef st = new TaskStorage.StageDef();
        st.npc = focusNpcId;
        st.display = "Stage " + (curTask.stages.size() + 1);
        st.response = "";
        st.objective = new LinkedHashMap<>();
        st.objective.put("type", "dialogue");
        st.objective.put("times", 1);
        st.objectives = new ArrayList<>();
        st.objectives.add(new LinkedHashMap<>(st.objective));
        curTask.stages.add(st);
        curStageIndex = curTask.stages.size() - 1;
        stageObjectiveIndex.put(curStageIndex, 0);
        dirty = true;
        buildModeUI();
    }

    private void deleteStage() {
        if (curTask == null || curStageIndex < 0 || curStageIndex >= curTask.stages.size()) return;
        curTask.stages.remove(curStageIndex);
        if (curTask.stages.isEmpty()) curStageIndex = -1;
        else curStageIndex = Math.min(curStageIndex, curTask.stages.size() - 1);
        dirty = true;
        buildModeUI();
    }

    private void moveStage(int delta) {
        if (curTask == null || curStageIndex < 0) return;
        int newIdx = curStageIndex + delta;
        if (newIdx < 0 || newIdx >= curTask.stages.size()) return;
        Collections.swap(curTask.stages, curStageIndex, newIdx);
        curStageIndex = newIdx;
        dirty = true;
        buildModeUI();
    }

    /* ---------------- 保存 / 还原 ---------------- */
    private void saveAll() {
        applyEdits();
        for (TaskStorage.TaskDef t : taskMap.values()) {
            if (t.stages == null) continue;
            for (TaskStorage.StageDef st : t.stages) {
                if (st.objectives != null) {
                    if (st.objectives.size() == 1) st.objective = new LinkedHashMap<>(st.objectives.getFirst());
                    else st.objective = new LinkedHashMap<>();
                }
            }
        }
        TaskStorage.saveAll(taskMap.values());
        dirty = false;
        rebuildTaskButtons();
        validateCurrent();
    }

    private void revertCurrent() {
        if (curTask == null) {
            loadTasks();
            selectDefaultTask();
            rebuildTaskButtons();
            buildModeUI();
            return;
        }
        String id = curTask.id;
        loadTasks();
        curTask = taskMap.get(id);
        if (curTask == null) selectDefaultTask();
        curStageIndex = curTask == null || curTask.stages.isEmpty() ? -1 : Math.min(curStageIndex, curTask.stages.size() - 1);
        dirty = false;
        rebuildTaskButtons();
        buildModeUI();
    }

    private void applyEdits() {
        if (curTask == null) return;
        switch (mode) {
            case TASK_BASICS -> {
                String newId = taskIdBox.getValue().trim();
                if (!newId.isEmpty() && !newId.equals(curTask.id) && !taskMap.containsKey(newId)) {
                    taskMap.remove(curTask.id);
                    curTask.id = newId;
                    taskMap.put(curTask.id, curTask);
                }
                curTask.display = taskDisplayBox.getValue().trim();
                curTask.prerequisites = new ArrayList<>();
                for (String p : taskPrereqBox.getValue().split(",")) {
                    p = p.trim();
                    if (!p.isEmpty()) curTask.prerequisites.add(p);
                }
                curTask.isMultiNPC = Boolean.parseBoolean(taskMultiNpcBox.getValue().trim());
            }
            case STAGE_EDIT -> {
                if (curStageIndex >= 0 && curStageIndex < curTask.stages.size()) {
                    TaskStorage.StageDef st = curTask.stages.get(curStageIndex);
                    st.npc = stageNpcBox.getValue().trim();
                    st.display = stageDisplayBox.getValue().trim();
                    st.response = stageResponseBox.getValue();
                    st.requires_multiple_interactions = Boolean.parseBoolean(stageMultiBox.getValue().trim());
                }
            }
            case OBJECTIVE_EDIT -> flushObjectivePanel();
            case REWARD_EDIT -> {
                curTask.rewards = RewardModels.toRewardMap(finalRewardPanel.getEntries());
                if (curStageIndex >= 0 && curStageIndex < curTask.stages.size()) {
                    curTask.stages.get(curStageIndex).reward = RewardModels.toRewardMap(stageRewardPanel.getEntries());
                }
            }
            case JSON_EDIT, TASK_LIST_ROOT -> {
            }
        }
    }

    private boolean maybeSwitchTask() {
        return true;
    }

    /* ---------------- 校验 ---------------- */
    private void validateCurrent() {
        validationErrors.clear();
        if (curTask == null) {
            validationErrors.add("No task selected");
            return;
        }
        if (curTask.id == null || curTask.id.isBlank()) {
            validationErrors.add("Task ID missing");
        } else {
            int count = 0;
            for (TaskStorage.TaskDef t : taskMap.values()) if (Objects.equals(t.id, curTask.id)) count++;
            if (count > 1) validationErrors.add("Duplicate task id");
        }
        for (String pre : curTask.prerequisites) {
            if (!pre.isBlank() && !taskMap.containsKey(pre)) validationErrors.add("Missing prerequisite: " + pre);
        }
        if (curTask.stages == null || curTask.stages.isEmpty()) {
            validationErrors.add("No stages");
        } else {
            for (int i = 0; i < curTask.stages.size(); i++) {
                TaskStorage.StageDef st = curTask.stages.get(i);
                if (st == null) {
                    validationErrors.add("Stage " + (i + 1) + " null");
                    continue;
                }
                List<Map<String, Object>> objs = ensureObjectivesList(st);
                if (objs.isEmpty()) validationErrors.add("Stage " + (i + 1) + " no objectives");
            }
        }
    }

    /* ---------------- 渲染 ---------------- */
    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        renderBackground(gfx, mouseX, mouseY, partialTick);
        gfx.fill(0, 0, leftWidth, this.height, 0x80202020);
        gfx.drawString(font, "Tasks", 8, 4, 0xFFFFFF, false);
        gfx.fill(contentX - 4, 0, this.width, this.height, 0x80101010);
        gfx.drawString(font, "View: " + mode.name(), contentX, 4, 0xFFFFFF, false);
        super.render(gfx, mouseX, mouseY, partialTick);
        drawValidation(gfx);
    }

    private void drawValidation(GuiGraphics gfx) {
        if (validationErrors.isEmpty()) {
            gfx.drawString(font, "Validation: OK" + (dirty ? " (Unsaved)" : ""),
                    contentX, this.height - 14,
                    dirty ? 0xFFE8C060 : 0xFF60E880, false);
            return;
        }
        int y = this.height - 14 - validationErrors.size() * (font.lineHeight + 2);
        gfx.drawString(font, "Validation:", contentX, y - 12, 0xFFFF8080, false);
        int cur = y;
        for (String e : validationErrors) {
            gfx.drawString(font, "- " + e, contentX, cur, 0xFFFFC0C0, false);
            cur += font.lineHeight + 2;
        }
    }

    /* ---------------- 输入 / Tick ---------------- */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((modifiers & 2) != 0 && keyCode == 83) { // Ctrl+S
            saveAll();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void tick() {
        super.tick();
        if (curTask == null) return;
        switch (mode) {
            case TASK_BASICS -> {
                if (focused(taskIdBox) || focused(taskDisplayBox) || focused(taskPrereqBox)
                        || focused(taskMultiNpcBox) || focused(taskDescBox)) dirty = true;
            }
            case STAGE_EDIT -> {
                if (focused(stageNpcBox) || focused(stageDisplayBox) || focused(stageResponseBox)
                        || focused(stageMultiBox)) dirty = true;
            }
            case OBJECTIVE_EDIT -> {
            }
            case JSON_EDIT -> {
                if (jsonEditable && jsonBox != null && jsonBox.isFocused()) dirty = true;
            }
            default -> {
            }
        }
    }

    private boolean focused(AbstractWidget w) {
        return w != null && w.isFocused();
    }

    /* ---------------- 关闭 / Resize ---------------- */
    @Override
    public void onClose() {
        if (dirty) saveAll();
        Minecraft.getInstance().setScreen(null);
        super.onClose();
    }

    @Override
    public void resize(Minecraft mc, int width, int height) {
        super.resize(mc, width, height);
        init();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /* ---------------- 工具 ---------------- */
    private Button createButton(String text, int x, int y, int w, int h, Runnable action) {
        return Button.builder(Component.literal(text), btn -> action.run()).pos(x, y).size(w, h).build();
    }

    private Button backButton(Runnable back) {
        Button b = createButton("← Back", contentX, 12, 70, 20, back);
        b.setTooltip(Tooltip.create(Component.literal("返回上一级")));
        return addDyn(b);
    }

    private Button label(Component c, int x, int y) {
        Button fake = Button.builder(c, b -> {
        }).pos(x, y - 2).size(Math.min(contentWidth, 260), 12).build();
        fake.active = false;
        return fake;
    }

    private <T extends AbstractWidget> T addDyn(T w) {
        addRenderableWidget(w);
        dynamic.add(w);
        return w;
    }

    private void markDirty() {
        dirty = true;
        rebuildTaskButtons();
    }

    /* ================ 当前层级模式 ================ */
    private enum ViewMode {
        TASK_LIST_ROOT,
        TASK_BASICS,
        STAGE_LIST,
        STAGE_EDIT,
        OBJECTIVE_EDIT,
        REWARD_EDIT,
        JSON_EDIT
    }
}