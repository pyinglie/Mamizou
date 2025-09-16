package club.nankai.mc.mamizou.client.gui.components;

import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.registry.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

/**
 * Simple 3D skin preview widget supporting yaw drag rotation.
 */
public class SkinPreviewWidget implements Renderable {
    private final String npcId;
    private int x, y, w, h;
    private float yaw = 180f; // facing front
    private boolean dragging;
    private int lastMouseX;
    private NPCEntity entity; // temp entity

    public SkinPreviewWidget(int x, int y, int w, int h, String npcId) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.npcId = npcId;
    }

    public void setPosition(int x, int y) {
        this.x = x;
        this.y = y;
    }

    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
    }

    public NPCEntity getOrCreateEntity() {
        if (entity == null) {
            Minecraft mc = Minecraft.getInstance();
            Level level = mc.level;
            if (level != null) {
                entity = new NPCEntity(ModEntities.NPC.get(), level);
                entity.setNpcId(npcId);
            }
        }
        return entity;
    }

    public void updateSkin(ResourceLocation tex, boolean slim) {
        var e = getOrCreateEntity();
        if (e != null) {
            e.setPreviewTexture(tex); // entity has preview field
        }
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        var e = getOrCreateEntity();
        if (e == null) return;
        // background
        int bg = 0x40000000;
        gfx.fill(x, y, x + w, y + h, bg);
        int centerX = x + w / 2;
        int centerY = y + h - 10;
        int scale = Math.min(w, h) / 2;
        // Render entity with custom yaw based on drag
        float bodyYaw = yaw;
        try {
            net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventoryFollowsMouse(
                    gfx, centerX, centerY, scale, 0, 0, bodyYaw, 0f, 0f, e);
        } catch (Throwable ignored) {
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h) {
            dragging = true;
            lastMouseX = (int) mouseX;
            return true;
        }
        return false;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        return false;
    }

    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging) {
            int dx = (int) mouseX - lastMouseX;
            lastMouseX = (int) mouseX;
            yaw += dx * 2f;
            yaw = Mth.wrapDegrees(yaw);
            return true;
        }
        return false;
    }
}

