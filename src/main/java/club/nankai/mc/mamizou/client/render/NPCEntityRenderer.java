package club.nankai.mc.mamizou.client.render;

import club.nankai.mc.mamizou.client.skin.ClientSkinTextures;
import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.skin.SkinData;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * Defensive behavior: when npcId is empty, always use the STEVE model with fallback textures.
 */
public class NPCEntityRenderer extends MobRenderer<NPCEntity, PlayerModel<NPCEntity>> {

    private final PlayerModel<NPCEntity> steveModel;
    private final PlayerModel<NPCEntity> alexModel;

    public NPCEntityRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false), 0.0f);
        this.steveModel = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER), false);
        this.alexModel = new PlayerModel<>(ctx.bakeLayer(ModelLayers.PLAYER_SLIM), true);
    }

    @Override
    public ResourceLocation getTextureLocation(NPCEntity entity) {
        return ClientSkinTextures.getTextureFor(entity);
    }

    @Override
    public void render(NPCEntity entity, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffer, int packedLight) {

        String id = entity.getNpcId();
        SkinData.ModelType modelType = ClientSkinTextures.getEffectiveModelType(id);
        this.model = (modelType == SkinData.ModelType.ALEX) ? alexModel : steveModel;
        this.model.setAllVisible(true);

        super.render(entity, entityYaw, partialTick, pose, buffer, packedLight);
    }
}