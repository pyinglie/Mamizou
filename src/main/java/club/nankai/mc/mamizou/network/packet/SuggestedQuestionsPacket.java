package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/**
 * Server -> Client: push asynchronously generated suggested follow-up questions.
 * <p>
 * Phase 0: Added a requestId field to correlate suggestions with the question request that generated them.
 * The client only updates suggestions when requestId == the currently pending / most recently completed requestId to avoid out-of-order overwrites.
 */
public record SuggestedQuestionsPacket(String npcId, List<String> questions,
                                       int requestId) implements CustomPacketPayload {
    public static final Type<SuggestedQuestionsPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "suggested_questions"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SuggestedQuestionsPacket> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8, SuggestedQuestionsPacket::npcId,
                    ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), SuggestedQuestionsPacket::questions,
                    ByteBufCodecs.VAR_INT, SuggestedQuestionsPacket::requestId,
                    SuggestedQuestionsPacket::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}