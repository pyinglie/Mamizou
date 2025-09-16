package club.nankai.mc.mamizou.client.gui.components;

import club.nankai.mc.mamizou.util.Log;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

import java.lang.reflect.Method;

/**
 * 实体预览渲染。
 * <p>
 * 修正：
 * 1. Reset：垂直方向跟随与玩家感知相反 => 去掉之前对 rawOffsetY 的取反，恢复 vanilla 行为。
 * 2. 保留严格复刻 vanilla InventoryScreen.renderEntityInInventoryFollowsMouse 的矩阵与角度设置。
 */
public final class RenderEntityPreview {

    /* 反射回退方法缓存 */
    private static Method M10;        // renderEntityInInventoryFollowsMouse 10 参数
    private static Method M7;         // renderEntityInInventoryFollowsMouse 7 参数
    private static Method M7_ALT;     // renderEntityInInventory 7 参数
    private static boolean attempted = false;
    private static boolean loggedFail = false;

    private RenderEntityPreview() {
    }

    public static void render(GuiGraphics gfx,
                              int centerX, int bottomY, int scale,
                              int rawOffsetX, int rawOffsetY,
                              float yawOffsetDeg, float pitchOffsetDeg,
                              LivingEntity entity) {
        if (entity == null) return;
        if (manualRender(gfx, centerX, bottomY, scale, rawOffsetX, rawOffsetY, yawOffsetDeg, pitchOffsetDeg, entity))
            return;
        reflectiveRender(gfx, centerX, bottomY, scale, rawOffsetX, rawOffsetY, yawOffsetDeg, pitchOffsetDeg, entity);
    }

    /* ================= 手写渲染（严格复刻 vanilla） ================= */
    private static boolean manualRender(GuiGraphics gfx,
                                        int centerX, int bottomY, int scale,
                                        int rawOffsetX, int rawOffsetY,
                                        float extraYawDeg, float extraPitchDeg,
                                        LivingEntity entity) {
        try {
            Minecraft mc = Minecraft.getInstance();
            EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();

            // f = atan(mouseX/40), f1 = atan(mouseY/40)
            // 我们传入 rawOffset = center - mouse，与 vanilla 相同语义
            float f = (float) Math.atan(rawOffsetX / 40.0F);
            float f1 = (float) Math.atan(rawOffsetY / 40.0F); // 移除上一版的取反，确保“鼠标上移 -> 模型抬头”
            // 备份
            float prevBodyYaw = entity.yBodyRot;
            float prevBodyYawO = entity.yBodyRotO;
            float prevYaw = entity.getYRot();
            float prevYawO = entity.yRotO;
            float prevHeadYaw = entity.yHeadRot;
            float prevHeadYawO = entity.yHeadRotO;
            float prevPitch = entity.getXRot();
            float prevPitchO = entity.xRotO;

            entity.yBodyRot = 180.0F + f * 20.0F + extraYawDeg;
            entity.yBodyRotO = entity.yBodyRot;
            entity.setYRot(180.0F + f * 40.0F + extraYawDeg);
            entity.yRotO = entity.getYRot();
            entity.yHeadRot = entity.getYRot();
            entity.yHeadRotO = entity.getYRot();
            entity.setXRot(-f1 * 20.0F + extraPitchDeg);
            entity.xRotO = entity.getXRot();

            PoseStack pose = gfx.pose();
            pose.pushPose();
            pose.translate(centerX, bottomY, 50.0F);
            pose.scale((float) scale, (float) scale, (float) (-scale));

            Quaternionf qZ = new Quaternionf().rotateZ((float) Math.PI);
            Quaternionf qX = new Quaternionf().rotateX(f1 * 20.0F * ((float) Math.PI / 180.0F));
            qZ.mul(qX);
            pose.mulPose(qZ);

            RenderSystem.enableDepthTest();
            RenderSystem.setShader(GameRenderer::getPositionColorTexLightmapShader);

            MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
            dispatcher.setRenderShadow(false);
            dispatcher.overrideCameraOrientation(new Quaternionf(qX).conjugate());

            dispatcher.render(entity, 0.0D, 0.0D, 0.0D, 0.0F, 1.0F, pose, buffer, LightTexture.FULL_BRIGHT);
            buffer.endBatch();
            dispatcher.setRenderShadow(true);
            pose.popPose();

            // 还原
            entity.yBodyRot = prevBodyYaw;
            entity.yBodyRotO = prevBodyYawO;
            entity.setYRot(prevYaw);
            entity.yRotO = prevYawO;
            entity.yHeadRot = prevHeadYaw;
            entity.yHeadRotO = prevHeadYawO;
            entity.setXRot(prevPitch);
            entity.xRotO = prevPitchO;

            return true;
        } catch (Throwable t) {
            if (!loggedFail) {
                loggedFail = true;
                Log.warn("RenderEntityPreview manual render failed: {}", t.toString());
            }
            return false;
        }
    }

    /* ================= 旧反射回退 ================= */
    private static void reflectiveRender(GuiGraphics gfx,
                                         int centerX, int bottomY, int scale,
                                         int rawOffsetX, int rawOffsetY,
                                         float yawOffsetDeg, float pitchOffsetDeg,
                                         LivingEntity entity) {
        ensureResolved();
        try {
            if (M10 != null) {
                M10.invoke(null, gfx, centerX, bottomY, scale,
                        rawOffsetX, rawOffsetY,
                        yawOffsetDeg, pitchOffsetDeg, 0f, entity);
                return;
            }
            if (M7 != null) {
                M7.invoke(null, gfx, centerX, bottomY, scale,
                        yawOffsetDeg, pitchOffsetDeg, entity);
                return;
            }
            if (M7_ALT != null) {
                M7_ALT.invoke(null, gfx, centerX, bottomY, scale,
                        yawOffsetDeg, pitchOffsetDeg, entity);
            }
        } catch (Throwable t) {
            if (!loggedFail) {
                loggedFail = true;
                Log.warn("RenderEntityPreview reflective render failed {}", t.toString());
            }
        }
    }

    private static void ensureResolved() {
        if (attempted) return;
        attempted = true;
        Class<InventoryScreen> cls = InventoryScreen.class;
        Method m10 = null, m7 = null, m7alt = null;
        for (Method m : cls.getDeclaredMethods()) {
            Class<?>[] p = m.getParameterTypes();
            if (p.length == 10
                    && p[0] == net.minecraft.client.gui.GuiGraphics.class
                    && p[1] == int.class && p[2] == int.class && p[3] == int.class
                    && p[4] == int.class && p[5] == int.class
                    && p[6] == float.class && p[7] == float.class && p[8] == float.class
                    && LivingEntity.class.isAssignableFrom(p[9])) {
                m.setAccessible(true);
                m10 = m;
            } else if (p.length == 7
                    && p[0] == net.minecraft.client.gui.GuiGraphics.class
                    && p[1] == int.class && p[2] == int.class && p[3] == int.class
                    && p[4] == float.class && p[5] == float.class
                    && LivingEntity.class.isAssignableFrom(p[6])) {
                m.setAccessible(true);
                if (m7 == null) m7 = m;
                else m7alt = m;
            }
        }
        M10 = m10;
        M7 = m7;
        M7_ALT = m7alt;
        if (M10 == null && M7 == null && M7_ALT == null) {
            Log.warn("RenderEntityPreview: reflective methods not found (manual renderer in use).");
        }
    }
}