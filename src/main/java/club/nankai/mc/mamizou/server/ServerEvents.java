package club.nankai.mc.mamizou.server;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.server.network.ServerNetworkHandler;
import club.nankai.mc.mamizou.task.runtime.TaskManager;
import club.nankai.mc.mamizou.util.Log;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.ItemCraftedEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Global server-side events for task progression & initial NPC sync on login.
 * <p>
 * Additions:
 * - onPlayerLogin: send all NPC definitions to the player immediately after login to
 * fix clients missing skins/prompts after a server restart.
 */
@EventBusSubscriber(modid = MamizouMod.MOD_ID)
public final class ServerEvents {
    private static final Map<UUID, Long> LAST_INVENTORY_SCAN_TICK = new HashMap<>();
    private static final long INVENTORY_SCAN_DEBOUNCE = 5L;
    private ServerEvents() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        Log.info("Mamizou mod server starting - initializing server-side components");
        try {
            TaskManager.get().reload();
            Log.info("Mamizou mod server startup completed successfully");
        } catch (Exception e) {
            Log.error("Error during Mamizou mod server startup: {}", e.toString());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        Log.info("Mamizou mod server stopping - cleaning up server-side components");
    }

    /**
     * Send all NPC definitions to the player after they log in (name / skin / prompt / associated tasks).
     * Placed on the login event to ensure the client UI has full data whenever opened.
     */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            try {
                ServerNetworkHandler.sendAllNpcDefs(sp);
            } catch (Exception e) {
                Log.error("Failed to send NPC definitions to {}: {}", sp.getGameProfile().getName(), e.toString());
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        try {
            if (event.getSource() == null) return;
            var killer = event.getSource().getEntity();
            if (killer instanceof ServerPlayer sp && !event.getEntity().level().isClientSide()) {
                TaskManager.get().onEntityKilled(sp, event.getEntity().getType());
            }
        } catch (Exception e) {
            Log.error("Error in onLivingDeath event: {}", e.toString());
        }
    }

    @SubscribeEvent
    public static void onItemCrafted(ItemCraftedEvent event) {
        try {
            if (event.getEntity() instanceof ServerPlayer sp && !sp.level().isClientSide()) {
                TaskManager.get().onInventoryChange(sp);
            }
        } catch (Exception e) {
            Log.error("Error in onItemCrafted event: {}", e.toString());
        }
    }

    /**
     * Use the post-pickup event to ensure the item has entered the player's inventory.
     * If you need to be able to cancel the pickup, switch to the Pre event and handle event.setCanceled(true).
     */
    @SubscribeEvent
    public static void onItemPickup(ItemEntityPickupEvent.Post event) {
        try {
            if (!(event.getPlayer() instanceof ServerPlayer sp)) return;
            if (sp.level().isClientSide()) return;

            long now = sp.level().getGameTime();
            UUID id = sp.getUUID();
            long last = LAST_INVENTORY_SCAN_TICK.getOrDefault(id, -INVENTORY_SCAN_DEBOUNCE - 1);
            if (now - last < INVENTORY_SCAN_DEBOUNCE) {
                return;
            }
            LAST_INVENTORY_SCAN_TICK.put(id, now);
            TaskManager.get().onInventoryChange(sp);
        } catch (Exception e) {
            Log.error("Error in onItemPickup event: {}", e.toString());
        }
    }
}