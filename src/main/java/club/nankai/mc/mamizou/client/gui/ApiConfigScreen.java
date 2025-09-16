package club.nankai.mc.mamizou.client.gui;

import club.nankai.mc.mamizou.network.packet.RequestApiConfigPacket;
import club.nankai.mc.mamizou.network.packet.SaveApiConfigPacket;
import club.nankai.mc.mamizou.storage.ApiConfigStorage;
import club.nankai.mc.mamizou.storage.ApiConfigStorage.ApiConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * API 配置界面（安全版，不回显密钥）。
 * <p>
 * 流程：
 * - 打开界面即向服务器发送 RequestApiConfigPacket 请求当前快照。
 * - 收到 ApiConfigSnapshotPacket 后由 ApiConfigScreen.applySnapshotNoSecrets 应用。
 * <p>
 * 密钥输入规则：
 * - "<unchanged>": 保持原值不变（发送包时传空字符串，不覆盖）
 * - "__CLEAR__" : 在保存时让服务器清空该字段
 * - 其它非空   : 替换新值
 * <p>
 * 权限：
 * - secretsEditable=false: 隐藏/禁止编辑密钥框
 * - configEditable=false : 禁用保存按钮
 * <p>
 * 注意：
 * - 客户端远程模式下不直接读本地 api_config.json（由服务器统一下发）。
 * - 所有 EditBox 增加 setMaxLength 以支持长 URL / 模型名。
 */
public class ApiConfigScreen extends Screen {

    /* ------------ 可配置长度上限 ------------ */
    private static final int LEN_URL_LONG = 512;
    private static final int LEN_PATH = 256;
    private static final int LEN_MODEL = 256;
    private static final int LEN_SECRET = 512;
    private static final int LEN_VOLC_FIELD = 256;
    private static final int LEN_NUMERIC = 12;
    private static final int LEN_BOOL = 8;
    private final Screen parent;
    private CycleButton<ApiConfigStorage.Provider> providerBtn;
    private EditBox baseUrlBox;
    private EditBox pathBox;
    private EditBox modelBox;
    private EditBox maxMessagesBox;
    private EditBox maxCharsBox;
    private EditBox apiKeyBox;          // 输入新 key 或 __CLEAR__
    private EditBox volcAppIdBox;
    private EditBox volcClusterBox;
    private EditBox volcWorkflowBox;
    private EditBox volcResultTypeBox;
    private EditBox volcShowUtterancesBox;
    private EditBox volcTimeoutBox;
    private EditBox volcTokenBox;       // 输入新 token 或 __CLEAR__
    private Button saveBtn;
    private Button closeBtn;
    private boolean loaded = false;
    private boolean hasApiKey = false;
    private boolean hasVolcToken = false;
    private boolean secretsEditable = false;
    private boolean configEditable = false;

    public ApiConfigScreen(Screen parent) {
        super(Component.translatable("gui.mamizou.api_config.title"));
        this.parent = parent;
    }

    /**
     * 由 ClientNetworkHandler 回调注入。
     */
    public static void applySnapshotNoSecrets(ApiConfig cfg,
                                              boolean hasApiKey,
                                              boolean hasVolcToken,
                                              boolean secretsEditable,
                                              boolean configEditable) {
        if (!(Minecraft.getInstance().screen instanceof ApiConfigScreen scr)) return;
        scr.loaded = true;
        scr.hasApiKey = hasApiKey;
        scr.hasVolcToken = hasVolcToken;
        scr.secretsEditable = secretsEditable;
        scr.configEditable = configEditable;

        // 写入非敏感字段
        scr.providerBtn.setValue(cfg.provider);
        scr.baseUrlBox.setValue(cfg.base_url);
        scr.pathBox.setValue(cfg.provider_path);
        scr.modelBox.setValue(cfg.model);
        scr.maxMessagesBox.setValue(String.valueOf(cfg.effectiveMaxMessages()));
        scr.maxCharsBox.setValue(String.valueOf(cfg.effectiveMaxChars()));
        scr.volcAppIdBox.setValue(cfg.volc_app_id);
        scr.volcClusterBox.setValue(cfg.volc_cluster);
        scr.volcWorkflowBox.setValue(cfg.volc_asr_workflow);
        scr.volcResultTypeBox.setValue(cfg.volc_result_type);
        scr.volcShowUtterancesBox.setValue(String.valueOf(cfg.volc_show_utterances));
        scr.volcTimeoutBox.setValue(String.valueOf(cfg.volc_recv_timeout_sec == null ? 5 : cfg.volc_recv_timeout_sec));

        // 密钥输入框占位
        if (scr.secretsEditable) {
            scr.apiKeyBox.setValue("<unchanged>");
            scr.volcTokenBox.setValue("<unchanged>");
        }

        scr.rebuildVisibility();
    }

    @Override
    protected void init() {
        clearWidgets();
        int formWidth = Math.min(560, this.width - 40);
        int centerX = this.width / 2;
        int fieldWidth = formWidth - 160 - 10;
        int xLabel = centerX - formWidth / 2;
        int xField = xLabel + 160 + 6;
        int y = Math.max(28, this.height / 14);
        int h = 20;
        int gap = 26;

        ApiConfig cfg = new ApiConfig(); // 占位；真正数据等待快照

        providerBtn = addRenderableWidget(
                CycleButton.builder((ApiConfigStorage.Provider p) -> Component.literal(p.name()))
                        .withValues(ApiConfigStorage.Provider.values())
                        .withInitialValue(cfg.provider)
                        .create(xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.provider"),
                                (btn, val) -> rebuildVisibility())
        );
        y += gap;

        baseUrlBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.base_url"));
        baseUrlBox.setValue("Loading...");
        baseUrlBox.setMaxLength(LEN_URL_LONG);
        addRenderableWidget(baseUrlBox);
        y += gap;

        pathBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.api_path"));
        pathBox.setValue("Loading...");
        pathBox.setMaxLength(LEN_PATH);
        addRenderableWidget(pathBox);
        y += gap;

        modelBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.model"));
        modelBox.setValue("Loading...");
        modelBox.setMaxLength(LEN_MODEL);
        addRenderableWidget(modelBox);
        y += gap;

        maxMessagesBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.max_messages"));
        maxMessagesBox.setValue("...");
        maxMessagesBox.setMaxLength(LEN_NUMERIC);
        addRenderableWidget(maxMessagesBox);
        y += gap;

        maxCharsBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.max_chars"));
        maxCharsBox.setValue("...");
        maxCharsBox.setMaxLength(LEN_NUMERIC);
        addRenderableWidget(maxCharsBox);
        y += gap;

        // Secrets (占位) —— 先创建，后根据权限隐藏
        apiKeyBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.api_key"));
        apiKeyBox.setValue("<unchanged>");
        apiKeyBox.setMaxLength(LEN_SECRET);
        addRenderableWidget(apiKeyBox);
        y += gap;

        volcTokenBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_token"));
        volcTokenBox.setValue("<unchanged>");
        volcTokenBox.setMaxLength(LEN_SECRET);
        addRenderableWidget(volcTokenBox);
        y += gap;

        // Volc extended
        volcAppIdBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_app_id"));
        volcAppIdBox.setValue("...");
        volcAppIdBox.setMaxLength(LEN_VOLC_FIELD);
        addRenderableWidget(volcAppIdBox);
        y += gap;

        volcClusterBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_cluster"));
        volcClusterBox.setValue("...");
        volcClusterBox.setMaxLength(LEN_VOLC_FIELD);
        addRenderableWidget(volcClusterBox);
        y += gap;

        volcWorkflowBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_workflow"));
        volcWorkflowBox.setValue("...");
        volcWorkflowBox.setMaxLength(LEN_VOLC_FIELD);
        addRenderableWidget(volcWorkflowBox);
        y += gap;

        volcResultTypeBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_result_type"));
        volcResultTypeBox.setValue("...");
        volcResultTypeBox.setMaxLength(LEN_VOLC_FIELD);
        addRenderableWidget(volcResultTypeBox);
        y += gap;

        volcShowUtterancesBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_show_utterances"));
        volcShowUtterancesBox.setValue("...");
        volcShowUtterancesBox.setMaxLength(LEN_BOOL);
        addRenderableWidget(volcShowUtterancesBox);
        y += gap;

        volcTimeoutBox = new EditBox(font, xField, y, fieldWidth, h, Component.translatable("gui.mamizou.api_config.volc_timeout"));
        volcTimeoutBox.setValue("...");
        volcTimeoutBox.setMaxLength(LEN_NUMERIC);
        addRenderableWidget(volcTimeoutBox);

        int buttonY = this.height - 36;
        int buttonWidth = (fieldWidth - 8) / 2;
        saveBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.api_config.save"), b -> onSave())
                .pos(xField, buttonY).size(buttonWidth, h).build());
        closeBtn = addRenderableWidget(Button.builder(Component.translatable("gui.mamizou.api_config.close"), b -> onClose())
                .pos(xField + buttonWidth + 8, buttonY).size(buttonWidth, h).build());

        rebuildVisibility();

        // 请求服务器快照
        PacketDistributor.sendToServer(new RequestApiConfigPacket());
    }

    private void rebuildVisibility() {
        boolean volc = providerBtn.getValue() == ApiConfigStorage.Provider.VOLCENGINE;
        volcAppIdBox.visible = volc;
        volcClusterBox.visible = volc;
        volcWorkflowBox.visible = volc;
        volcResultTypeBox.visible = volc;
        volcShowUtterancesBox.visible = volc;
        volcTimeoutBox.visible = volc;
        volcTokenBox.visible = volc && secretsEditable;
        apiKeyBox.visible = secretsEditable;

        saveBtn.active = loaded && configEditable;
    }

    private int parseInt(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private boolean parseBool(String s, boolean def) {
        try {
            return Boolean.parseBoolean(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private String prepareSecret(EditBox box) {
        if (box == null) return "";
        String raw = box.getValue().trim();
        if (raw.isEmpty() || raw.equals("<unchanged>")) return "";          // 不修改
        if ("__CLEAR__".equals(raw)) return "__CLEAR__";                    // 清空
        return raw;
    }

    private void onSave() {
        if (!loaded || !configEditable) return;

        String baseUrl = baseUrlBox.getValue().trim();
        String path = pathBox.getValue().trim();
        String model = modelBox.getValue().trim();
        int maxMessages = parseInt(maxMessagesBox.getValue(), 0);
        int maxChars = parseInt(maxCharsBox.getValue(), 0);

        String newApiKey = secretsEditable ? prepareSecret(apiKeyBox) : "";
        String newVolcToken = secretsEditable ? prepareSecret(volcTokenBox) : "";

        String appid = volcAppIdBox.getValue().trim();
        String cluster = volcClusterBox.getValue().trim();
        String workflow = volcWorkflowBox.getValue().trim();
        String resultType = volcResultTypeBox.getValue().trim();
        boolean showUtt = parseBool(volcShowUtterancesBox.getValue(), true);
        int timeout = parseInt(volcTimeoutBox.getValue(), 5);

        PacketDistributor.sendToServer(new SaveApiConfigPacket(
                providerBtn.getValue().name(),
                baseUrl,
                path,
                model,
                newApiKey,
                maxMessages,
                maxChars,
                appid,
                newVolcToken,
                cluster,
                workflow,
                resultType,
                showUtt,
                timeout
        ));
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        renderBackground(gfx, mouseX, mouseY, partialTick);
        super.render(gfx, mouseX, mouseY, partialTick);

        int formWidth = Math.min(560, this.width - 40);
        int centerX = this.width / 2;
        int xLabel = centerX - formWidth / 2;
        int labelColor = 0xFFFFFFFF;
        int gap = 26;
        int y = Math.max(28, this.height / 14);

        gfx.drawString(font, "Provider:", xLabel, y + 6, labelColor, false);
        y += gap;
        gfx.drawString(font, "Base URL:", xLabel, y + 6, labelColor, false);
        y += gap;
        gfx.drawString(font, "API Path:", xLabel, y + 6, labelColor, false);
        y += gap;
        gfx.drawString(font, "Model:", xLabel, y + 6, labelColor, false);
        y += gap;
        gfx.drawString(font, "Max Messages:", xLabel, y + 6, labelColor, false);
        y += gap;
        gfx.drawString(font, "Max Chars:", xLabel, y + 6, labelColor, false);
        y += gap;

        if (secretsEditable) {
            gfx.drawString(font,
                    "API Key (" + (hasApiKey ? "已设置" : "未设置") + ") :", xLabel, y + 6, labelColor, false);
            y += gap;
        }
        if (secretsEditable && providerBtn.getValue() == ApiConfigStorage.Provider.VOLCENGINE) {
            gfx.drawString(font,
                    "Volc Token (" + (hasVolcToken ? "已设置" : "未设置") + ") :", xLabel, y + 6, labelColor, false);
            y += gap;
        }

        if (providerBtn.getValue() == ApiConfigStorage.Provider.VOLCENGINE) {
            gfx.drawString(font, "Volc AppId:", xLabel, y + 6, labelColor, false);
            y += gap;
            gfx.drawString(font, "Volc Cluster:", xLabel, y + 6, labelColor, false);
            y += gap;
            gfx.drawString(font, "Volc Workflow:", xLabel, y + 6, labelColor, false);
            y += gap;
            gfx.drawString(font, "Volc Result Type:", xLabel, y + 6, labelColor, false);
            y += gap;
            gfx.drawString(font, "Volc Show Utterances:", xLabel, y + 6, labelColor, false);
            y += gap;
            gfx.drawString(font, "Volc Recv Timeout:", xLabel, y + 6, labelColor, false);
        }

        if (!loaded) {
            gfx.drawString(font, "[Waiting server snapshot...]", xLabel, this.height - 60, 0xFFFFAA44, false);
        } else if (!configEditable) {
            gfx.drawString(font, "[只读：你没有权限修改配置]", xLabel, this.height - 60, 0xFFFF6666, false);
        } else {
            gfx.drawString(font, "[输入新密钥或 __CLEAR__ 以清空；<unchanged> 保持不变]", xLabel, this.height - 60, 0xFFAAAAAA, false);
        }
    }
}