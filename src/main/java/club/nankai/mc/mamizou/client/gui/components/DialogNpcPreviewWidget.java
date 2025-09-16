package club.nankai.mc.mamizou.client.gui.components;

import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.registry.ModEntities;
import club.nankai.mc.mamizou.storage.NPCStorage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/**
 * NPC 预览小部件。
 * 垂直方向视线已在 RenderEntityPreview 修复（此文件仅保持调用）。
 */
public class DialogNpcPreviewWidget implements Renderable {

    private final String npcId;
    private int x, y, w, h;
    private NPCEntity entity;

    public DialogNpcPreviewWidget(String npcId, int x, int y, int w, int h) {
        this.npcId = npcId;
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    private NPCEntity createEntity() {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) return null;
        NPCEntity e = new NPCEntity(ModEntities.NPC.get(), level);
        e.setNpcId(npcId);
        var def = NPCStorage.get(npcId);
        if (def != null && def.name != null && !def.name.isBlank()) {
            e.setCustomName(Component.literal(def.name));
        }
        return e;
    }

    private NPCEntity getOrCreate() {
        if (entity == null) entity = createEntity();
        return entity;
    }

    public NPCEntity getEntity() {
        return getOrCreate();
    }

    public String getDisplayName() {
        var def = NPCStorage.get(npcId);
        if (def != null && def.name != null && !def.name.isBlank()) return def.name;
        return npcId;
    }

    public void setBounds(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    @Override
    public void render(GuiGraphics gfx, int mouseX, int mouseY, float partialTick) {
        var e = getOrCreate();
        if (e == null) {
            gfx.fill(x, y, x + w, y + h, 0x40000000);
            return;
        }

        gfx.fill(x, y, x + w, y + h, 0x30000000);

        int centerX = x + w / 2;
        int bottomY = y + h - 4;

        int raw = (int) (Math.min(w, h) * 0.7f);
        if (raw < 20) raw = 20;
        if (raw > 60) raw = 60;

        int rawOffsetX = centerX - mouseX;
        int rawOffsetY = (y + h / 2) - mouseY;

        RenderEntityPreview.render(gfx,
                centerX,
                bottomY,
                raw,
                rawOffsetX,
                rawOffsetY,
                0f,
                0f,
                e);
    }
}