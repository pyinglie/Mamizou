package club.nankai.mc.mamizou.network;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.util.Log;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * Central network registration entry (protocol v5).
 * <p>
 * Fix: avoid registering the same S->C payloads twice on Dist.CLIENT (previous code called
 * ClientNetworkHandler.registerAllChannels and ServerNetworkHandler.registerServerToClientDeclarations,
 * which caused duplicate registration crashes).
 * <p>
 * Strategy:
 * - Dist.CLIENT:
 * * Only call ClientNetworkHandler.registerAllChannels (register all S->C handlers; this also
 * declares these payloads for an integrated server)
 * * Then call ServerNetworkHandler.registerServerInboundHandlers (register only C->S handlers,
 * for the integrated server logic side)
 * * Do not call registerServerToClientDeclarations again to avoid a second playToClient.
 * - Dist.DEDICATED_SERVER:
 * * Call ServerNetworkHandler.registerAllChannels (declare S->C + register C->S)
 * <p>
 * Note:
 * NeoForge's custom payload registration is global and one-time; in the same process (integrated
 * server) the client's playToClient registration is sufficient for server sends and must not be repeated.
 */
public final class NetworkHandler {
    public static final String PROTOCOL_VERSION = "5";

    private NetworkHandler() {
    }

    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar =
                event.registrar(MamizouMod.MOD_ID).versioned(PROTOCOL_VERSION);

        boolean isClient = FMLEnvironment.dist.isClient();
        boolean isDedicated = FMLEnvironment.dist.isDedicatedServer();

        Log.info("Registering network (protocol v{}) dist={} dedicated={}",
                PROTOCOL_VERSION, FMLEnvironment.dist, isDedicated);

        if (isClient) {
            // Only register S->C once (client side provides the real handlers)
            club.nankai.mc.mamizou.client.network.ClientNetworkHandler.registerAllChannels(registrar);
            // Register only C->S handlers (for integrated server logic side)
            club.nankai.mc.mamizou.server.network.ServerNetworkHandler.registerServerInboundHandlers(registrar);
        } else {
            // Dedicated server: declare S->C and register C->S
            club.nankai.mc.mamizou.server.network.ServerNetworkHandler.registerAllChannels(registrar);
        }

        Log.info("Network registration complete (v{})", PROTOCOL_VERSION);
    }
}