package club.nankai.mc.mamizou;

import club.nankai.mc.mamizou.client.MamizouClient;
import club.nankai.mc.mamizou.network.NetworkHandler;
import club.nankai.mc.mamizou.registry.ModEntities;
import club.nankai.mc.mamizou.registry.ModItems;
import club.nankai.mc.mamizou.task.runtime.TaskManager;
import club.nankai.mc.mamizou.util.Log;
import club.nankai.mc.mamizou.util.SideUtil;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(MamizouMod.MOD_ID)
public final class MamizouMod {
    public static final String MOD_ID = "mamizou";

    public MamizouMod(IEventBus modBus) {
        Log.info("Initializing Mamizou mod on side: {}", SideUtil.getSideDescription());

        // Register items and entities (both sides)
        ModItems.register(modBus);
        ModEntities.register(modBus);

        // Register network handlers (both sides, but internally checks side)
        modBus.addListener(NetworkHandler::registerPayloads);

        // Client-side only registration
        SideUtil.runOnClient(() -> {
            Log.info("Registering client-side components");
            modBus.addListener(MamizouClient::onRegisterRenderers);
        });

        // Initialize task manager (both sides - server handles storage, client gets updates)
        try {
            TaskManager.get().reload();
            Log.info("Task manager initialized successfully");
        } catch (Exception e) {
            Log.error("Failed to initialize task manager: {}", e.toString());
        }

        Log.info("Mamizou mod initialization completed on {}", SideUtil.getSideDescription());
    }
}
