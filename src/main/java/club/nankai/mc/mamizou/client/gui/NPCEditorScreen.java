package club.nankai.mc.mamizou.client.gui;

import club.nankai.mc.mamizou.client.gui.components.SkinPreviewWidget;
import club.nankai.mc.mamizou.client.skin.ClientSkinTextures;
import club.nankai.mc.mamizou.network.packet.DeleteNpcPacket;
import club.nankai.mc.mamizou.network.packet.SaveNpcDataPacket;
import club.nankai.mc.mamizou.skin.SkinData;
import club.nankai.mc.mamizou.storage.NPCStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * NPC 编辑界面
 * <p>
 * 修改内容：
 * 1. BUG 修复（删除按钮失效）：
 * - 新增客户端本地移除：NPCStorage.clientRemove(def.id)，立即从客户端缓存移除，等待服务器广播 NpcRemovedPacket 再次校准。
 * 2. BUG 修复（提示词未换行且被截断）：
 * - 将 promptBox 从 EditBox 替换为 MultiLineEditBox，支持多行输入与自动换行。
 * 3. 按钮行：保持之前的五按钮布局。
 */
public class NPCEditorScreen extends Screen {
    private final String npcId;
    private final List<AbstractWidget> scrollables = new ArrayList<>();
    private final List<Integer> baseYPositions = new ArrayList<>();
    private EditBox nameBox;
    private MultiLineEditBox promptBox;           // 改为多行
    private NPCStorage.NPCDef def;
    private CycleButton<SkinData.SourceType> sourceTypeBtn;
    private CycleButton<SkinData.ModelType> modelTypeBtn;
    private EditBox skinValueBox;
    private EditBox tasksBox;
    private int labelX;
    private int fieldX;
    private int nameY;
    private int promptY;
    private int skinSelectorsY;
    private int skinValueY;
    private int tasksY;
    private int scrollOffset = 0;
    private int maxScroll = 0;
    private int contentBottom = 0;

    private SkinPreviewWidget skinPreviewWidget;
    private SkinData.SourceType lastSourceType;
    private SkinData.ModelType lastModelType;
    private String lastSkinValue;

    public NPCEditorScreen(String npcId) {
        super(Component.translatable("gui.mamizou.npc_editor.title", npcId));
        this.npcId = npcId;
    }

    @Override
    protected void init() {
        this.clearWidgets();

        var map = NPCStorage.loadAll();
        def = map.getOrDefault(npcId, new NPCStorage.NPCDef());
        if (def.id == null) def.id = npcId;

        int formWidth = Math.min(400, this.width - 60);
        int centerX = this.width / 2;
        int fieldWidth = formWidth - 110;
        int labelWidth = 100;
        labelX = centerX - formWidth / 2;
        fieldX = labelX + labelWidth + 4;

        int top = Math.max(30, this.height / 12);
        int y = top;
        int h = 20;
        int gap = 26;

        // 名称
        nameY = y;
        nameBox = new EditBox(font, fieldX, nameY, fieldWidth, h, Component.translatable("gui.mamizou.npc_editor.name"));
        nameBox.setValue(def.name);
        addRenderableWidget(nameBox);
        y += gap;

        // Prompt (多行)
        promptY = y;
        int promptHeight = Math.min(180, Math.max(120, this.height / 4));
        promptBox = new MultiLineEditBox(font, fieldX, promptY, fieldWidth, promptHeight,
                Component.translatable("gui.mamizou.npc_editor.prompt"), Component.empty());
        promptBox.setValue(def.systemPrompt == null ? "" : def.systemPrompt);
        addRenderableWidget(promptBox);
        y += promptHeight + 10;

        // Skin selectors
        skinSelectorsY = y;
        int btnWidth = (fieldWidth - 6) / 2;
        sourceTypeBtn = addRenderableWidget(
                CycleButton.builder((SkinData.SourceType v) -> Component.literal(v.name()))
                        .withValues(SkinData.SourceType.values())
                        .withInitialValue(def.skin.getSourceType())
                        .create(fieldX, skinSelectorsY, btnWidth, h, Component.translatable("gui.mamizou.npc_editor.source"),
                                (btn, val) -> {
                                    def.skin = new SkinData(val, skinValueBox.getValue(), modelTypeBtn.getValue());
                                    ClientSkinTextures.invalidate(def.id);
                                    refreshPreviewTexture();
                                })
        );
        modelTypeBtn = addRenderableWidget(
                CycleButton.builder((SkinData.ModelType v) -> Component.literal(v.name()))
                        .withValues(SkinData.ModelType.values())
                        .withInitialValue(def.skin.getModelType())
                        .displayOnlyValue()
                        .create(fieldX + btnWidth + 6, skinSelectorsY, btnWidth, h,
                                Component.translatable("gui.mamizou.npc_editor.model"),
                                (btn, val) -> {
                                    def.skin = new SkinData(def.skin.getSourceType(), def.skin.getValue(), val);
                                    ClientSkinTextures.setEditorModelOverride(def.id, val);
                                    ClientSkinTextures.invalidate(def.id);
                                    refreshPreviewTexture();
                                })
        );
        lastSourceType = def.skin.getSourceType();
        lastModelType = def.skin.getModelType();
        lastSkinValue = def.skin.getValue();
        y += gap;

        // Skin value
        skinValueY = y;
        skinValueBox = new EditBox(font, fieldX, skinValueY, fieldWidth, h, Component.translatable("gui.mamizou.npc_editor.skin"));
        skinValueBox.setValue(def.skin.getValue());
        addRenderableWidget(skinValueBox);
        y += gap;

        // Tasks
        tasksY = y;
        tasksBox = new EditBox(font, fieldX, tasksY, fieldWidth, h, Component.translatable("gui.mamizou.npc_editor.tasks"));
        tasksBox.setValue(String.join(",", def.associatedTasks));
        addRenderableWidget(tasksBox);
        y += gap;

        // 五个按钮
        int buttonsY = y;
        int buttonCount = 5;
        int spacing = 6;
        int totalSpacing = spacing * (buttonCount - 1);
        int totalWidth = fieldWidth - totalSpacing;
        int baseWidth = totalWidth / buttonCount;
        int remainder = totalWidth % buttonCount;

        int curX = fieldX;
        Button saveBtn = Button.builder(Component.translatable("gui.mamizou.npc_editor.save"), b -> onSave())
                .pos(curX, buttonsY).size(baseWidth + (remainder-- > 0 ? 1 : 0), h).build();
        curX = saveBtn.getX() + saveBtn.getWidth() + spacing;

        Button delBtn = Button.builder(Component.translatable("gui.mamizou.npc_editor.delete"), b -> onDelete())
                .pos(curX, buttonsY).size(baseWidth + (remainder-- > 0 ? 1 : 0), h).build();
        curX = delBtn.getX() + delBtn.getWidth() + spacing;

        Button tasksBtn = Button.builder(Component.translatable("gui.mamizou.npc_editor.tasks"), b -> openTaskEditor())
                .pos(curX, buttonsY).size(baseWidth + (remainder-- > 0 ? 1 : 0), h).build();
        curX = tasksBtn.getX() + tasksBtn.getWidth() + spacing;

        Button apiBtn = Button.builder(Component.translatable("gui.mamizou.npc_editor.api"), b -> openApiConfig())
                .pos(curX, buttonsY).size(baseWidth + (remainder-- > 0 ? 1 : 0), h).build();
        curX = apiBtn.getX() + apiBtn.getWidth() + spacing;

        Button closeBtn = Button.builder(Component.translatable("gui.mamizou.npc_editor.close"), b -> onClose())
                .pos(curX, buttonsY).size(baseWidth + (remainder-- > 0 ? 1 : 0), h).build();

        addRenderableWidget(saveBtn);
        addRenderableWidget(delBtn);
        addRenderableWidget(tasksBtn);
        addRenderableWidget(apiBtn);
        addRenderableWidget(closeBtn);

        y = buttonsY + h + 8;

        contentBottom = y + 20;

        scrollables.clear();
        baseYPositions.clear();
        scrollOffset = 0;
        registerScrollable(nameBox);
        registerScrollable(promptBox);
        registerScrollable(sourceTypeBtn);
        registerScrollable(modelTypeBtn);
        registerScrollable(skinValueBox);
        registerScrollable(tasksBox);
        registerScrollable(saveBtn);
        registerScrollable(delBtn);
        registerScrollable(tasksBtn);
        registerScrollable(apiBtn);
        registerScrollable(closeBtn);

        computeMaxScroll();

        int previewSize = Math.min(140, Math.max(100, this.height / 4));
        int previewX = labelX - previewSize - 12;
        if (previewX < 10) previewX = this.width - previewSize - 10;
        int previewY = Math.max(20, this.height / 10);
        skinPreviewWidget = new SkinPreviewWidget(previewX, previewY, previewSize, previewSize, npcId);
        skinPreviewWidget.updateSkin(ClientSkinTextures.fetchOrLoad(skinPreviewWidget.getOrCreateEntity()),
                lastModelType == SkinData.ModelType.ALEX);

        applyLiveModelOverride();
    }

    private void registerScrollable(AbstractWidget w) {
        if (w == null) return;
        scrollables.add(w);
        baseYPositions.add(w.getY());
    }

    private void computeMaxScroll() {
        maxScroll = Math.max(0, contentBottom - (this.height - 30));
    }

    private void applyScroll() {
        for (int i = 0; i < scrollables.size(); i++) {
            scrollables.get(i).setY(baseYPositions.get(i) - scrollOffset);
        }
    }

    public void openTaskEditor() {
        Minecraft.getInstance().setScreen(new TaskEditorScreen(this.def.id));
    }

    private void openApiConfig() {
        Minecraft.getInstance().setScreen(new ApiConfigScreen(this));
    }

    private void applyLiveModelOverride() {
        ClientSkinTextures.setEditorModelOverride(npcId, modelTypeBtn.getValue());
        ClientSkinTextures.invalidate(npcId);
    }

    private void refreshPreviewTexture() {
        if (skinPreviewWidget != null) {
            skinPreviewWidget.updateSkin(
                    ClientSkinTextures.fetchOrLoad(skinPreviewWidget.getOrCreateEntity()),
                    modelTypeBtn.getValue() == SkinData.ModelType.ALEX
            );
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (modelTypeBtn.getValue() != lastModelType) {
            lastModelType = modelTypeBtn.getValue();
            applyLiveModelOverride();
            refreshPreviewTexture();
        }
    }

    private void onSave() {
        def.name = nameBox.getValue();
        def.systemPrompt = promptBox.getValue();
        def.skin = new SkinData(sourceTypeBtn.getValue(), skinValueBox.getValue(), modelTypeBtn.getValue());
        def.associatedTasks.clear();
        for (String s : tasksBox.getValue().split(",")) {
            s = s.trim();
            if (!s.isEmpty()) def.associatedTasks.add(s);
        }
        PacketDistributor.sendToServer(new SaveNpcDataPacket(
                def.id,
                def.name,
                def.skin.getSourceType().name(),
                def.skin.getValue(),
                def.skin.getModelType().name(),
                def.systemPrompt,
                def.associatedTasks
        ));
        ClientSkinTextures.clearEditorModelOverride(def.id);
        ClientSkinTextures.invalidate(def.id);
        onClose();
    }

    private void onDelete() {
        PacketDistributor.sendToServer(new DeleteNpcPacket(def.id));
        // 立即在客户端缓存中移除，提升反馈速度
        NPCStorage.clientRemove(def.id);
        ClientSkinTextures.clearEditorModelOverride(def.id);
        ClientSkinTextures.invalidate(def.id);
        onClose();
    }

    private void refreshPreviewIfChanged() {
        if (skinPreviewWidget == null) return;
        var curSrc = sourceTypeBtn.getValue();
        var curModel = modelTypeBtn.getValue();
        var curVal = skinValueBox.getValue();
        if (curSrc != lastSourceType || curModel != lastModelType || !curVal.equals(lastSkinValue)) {
            lastSourceType = curSrc;
            lastModelType = curModel;
            lastSkinValue = curVal;
            skinPreviewWidget.updateSkin(
                    ClientSkinTextures.fetchOrLoad(skinPreviewWidget.getOrCreateEntity()),
                    curModel == SkinData.ModelType.ALEX
            );
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll > 0) {
            scrollOffset -= (int) Math.signum(scrollY) * 24;
            if (scrollOffset < 0) scrollOffset = 0;
            if (scrollOffset > maxScroll) scrollOffset = maxScroll;
            applyScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (skinPreviewWidget != null && skinPreviewWidget.mouseClicked(mouseX, mouseY, button)) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (skinPreviewWidget != null && skinPreviewWidget.mouseReleased(mouseX, mouseY, button)) return true;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (skinPreviewWidget != null && skinPreviewWidget.mouseDragged(mouseX, mouseY, button, dragX, dragY))
            return true;
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(gfx, mouseX, mouseY, partialTick);
        if (skinPreviewWidget != null) skinPreviewWidget.render(gfx, mouseX, mouseY, partialTick);
        applyScroll();
        super.render(gfx, mouseX, mouseY, partialTick);

        int color = 0xFFFFFFFF;
        int off = scrollOffset;
        gfx.drawString(font, Component.translatable("gui.mamizou.npc_editor.name").getString() + ":", labelX, nameY + 6 - off, color, false);
        gfx.drawString(font, Component.translatable("gui.mamizou.npc_editor.prompt").getString() + ":", labelX, promptY + 6 - off, color, false);
        gfx.drawString(font, Component.translatable("gui.mamizou.npc_editor.skin").getString() + ":", labelX, skinSelectorsY + 6 - off, color, false);
        gfx.drawString(font, Component.translatable("gui.mamizou.npc_editor.skin").getString() + " Value:", labelX, skinValueY + 6 - off, color, false);
        gfx.drawString(font, Component.translatable("gui.mamizou.npc_editor.tasks").getString() + ":", labelX, tasksY + 6 - off, color, false);

        if (maxScroll > 0) {
            int barHeight = Math.max(24, (int) (this.height * (1 - (maxScroll / (float) contentBottom))));
            int barY = (int) ((this.height - barHeight) * (scrollOffset / (float) maxScroll));
            gfx.fill(this.width - 6, barY + 2, this.width - 2, barY + barHeight, 0x80000000);
        }
    }

    @Override
    public void resize(Minecraft mc, int width, int height) {
        super.resize(mc, width, height);
        init();
    }
}