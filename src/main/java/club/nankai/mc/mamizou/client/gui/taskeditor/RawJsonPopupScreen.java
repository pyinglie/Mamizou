package club.nankai.mc.mamizou.client.gui.taskeditor;

import club.nankai.mc.mamizou.storage.JsonUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Raw JSON 弹窗（移除 setEditable 调用，避免版本不兼容）
 */
public class RawJsonPopupScreen extends Screen {

    private final Screen parent;
    private final Supplier<Map<String, Object>> jsonSupplier;
    private MultiLineEditBox textBox;

    public RawJsonPopupScreen(Screen parent, String title, Supplier<Map<String, Object>> jsonSupplier) {
        super(Component.literal(title));
        this.parent = parent;
        this.jsonSupplier = jsonSupplier;
    }

    @Override
    protected void init() {
        int w = Math.min(500, this.width - 40);
        int h = Math.min(280, this.height - 60);
        int x = (this.width - w) / 2;
        int y = (this.height - h) / 2;

        textBox = new MultiLineEditBox(font, x, y, w, h - 30, Component.literal("Raw JSON"), Component.literal(""));
        textBox.setValue(buildJson());
        // 某些版本无 setEditable 方法，直接允许编辑或者只读显示（不写回）
        addRenderableWidget(textBox);

        addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
                .pos(x + w - 80, y + h - 24).size(70, 20).build());
    }

    private String buildJson() {
        try {
            Map<String, Object> map = jsonSupplier.get();
            return map == null || map.isEmpty() ? "{}" : JsonUtils.GSON.toJson(map);
        } catch (Exception e) {
            return "{/* error building JSON */}";
        }
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        renderBackground(gfx, mouseX, mouseY, partialTick);
        super.render(gfx, mouseX, mouseY, partialTick);
        gfx.drawString(font, this.getTitle().getString(), textBox.getX(), textBox.getY() - 12, 0xFFFFFF, false);
    }
}