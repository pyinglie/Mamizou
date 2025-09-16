package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> Client: AI response to a request (Phase 1).
 * <p>
 * Fields:
 * - npcId
 * - reply
 * - suggestions (List<String>)
 * - requestId
 * - canceled
 * - errorType    (NONE / NETWORK / TIMEOUT / HTTP / PARSE / UNKNOWN)
 * - errorMessage (short error message shown to the user; empty when normal)
 * <p>
 * Note:
 * - Because the current NeoForge-provided StreamCodec.composite overloads support a limited
 * number of parameters, manual serialization/deserialization is implemented here.
 */
public record AIResponsePacket(String npcId,
                               String reply,
                               List<String> suggestions,
                               int requestId,
                               boolean canceled,
                               String errorType,
                               String errorMessage) implements CustomPacketPayload {

    public static final Type<AIResponsePacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "ai_response"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AIResponsePacket> STREAM_CODEC =
            StreamCodec.of(AIResponsePacket::write, AIResponsePacket::read);

    private static void write(RegistryFriendlyByteBuf buf, AIResponsePacket p) {
        buf.writeUtf(p.npcId());
        buf.writeUtf(p.reply() == null ? "" : p.reply());
        List<String> list = p.suggestions() == null ? List.of() : p.suggestions();
        buf.writeVarInt(list.size());
        for (String s : list) buf.writeUtf(s == null ? "" : s);
        buf.writeVarInt(p.requestId());
        buf.writeBoolean(p.canceled());
        buf.writeUtf(p.errorType() == null ? "UNKNOWN" : p.errorType());
        buf.writeUtf(p.errorMessage() == null ? "" : p.errorMessage());
    }

    private static AIResponsePacket read(RegistryFriendlyByteBuf buf) {
        String npcId = buf.readUtf();
        String reply = buf.readUtf();
        int sz = buf.readVarInt();
        List<String> suggestions = new ArrayList<>(sz);
        for (int i = 0; i < sz; i++) suggestions.add(buf.readUtf());
        int requestId = buf.readVarInt();
        boolean canceled = buf.readBoolean();
        String errorType = buf.readUtf();
        String errorMessage = buf.readUtf();
        return new AIResponsePacket(npcId, reply, suggestions, requestId, canceled, errorType, errorMessage);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}