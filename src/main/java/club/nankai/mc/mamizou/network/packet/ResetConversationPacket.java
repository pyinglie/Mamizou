package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server:
 * Reset the conversation history associated with the specified NPC (server will clear memory and delete on-disk session file).
 * <p>
 * Server-side handling is implemented in NetworkHandler:
 * registrar.playToServer(ResetConversationPacket.TYPE, ResetConversationPacket.STREAM_CODEC, (packet, ctx) -> {
 * var p = ctx.player();
 * if (!(p instanceof ServerPlayer sp)) return;
 * ctx.enqueueWork(() -> DialogueEngines.get().reset(packet.npcId(), sp.getUUID()));
 * });
 * <p>
 * Therefore this class does not provide a static handle method.
 */
public record ResetConversationPacket(String npcId) implements CustomPacketPayload {

    public static final Type<ResetConversationPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "reset_conversation"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ResetConversationPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> buf.writeUtf(pkt.npcId(), 256),
                    buf -> new ResetConversationPacket(buf.readUtf(256)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}