package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server -> Client: Return the full conversation history for the specified NPC (formatted lines).
 */
public record ConversationHistoryPacket(String npcId, List<String> lines) implements CustomPacketPayload {

    public static final Type<ConversationHistoryPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "conversation_history"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConversationHistoryPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, ConversationHistoryPacket::npcId,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), ConversationHistoryPacket::lines,
                    ConversationHistoryPacket::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}