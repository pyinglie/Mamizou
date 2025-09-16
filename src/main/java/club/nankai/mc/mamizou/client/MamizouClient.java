package club.nankai.mc.mamizou.client;

import club.nankai.mc.mamizou.client.render.NPCEntityRenderer;
import club.nankai.mc.mamizou.registry.ModEntities;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

public final class MamizouClient {
    private MamizouClient() {
    }

    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.NPC.get(), NPCEntityRenderer::new);
    }
}
