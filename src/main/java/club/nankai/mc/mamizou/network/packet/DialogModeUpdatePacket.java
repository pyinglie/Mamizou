package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: update dialog mode (task vs free) and which button groups to show.
 */
public record DialogModeUpdatePacket(String npcId, boolean taskMode, boolean showTaskButtons,
                                     boolean showQuestionSuggestions)
        implements CustomPacketPayload {
    public static final Type<DialogModeUpdatePacket> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "dialog_mode"));

    public static final StreamCodec<RegistryFriendlyByteBuf, DialogModeUpdatePacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.npcId());
                        buf.writeBoolean(pkt.taskMode());
                        buf.writeBoolean(pkt.showTaskButtons());
                        buf.writeBoolean(pkt.showQuestionSuggestions());
                    },
                    buf -> new DialogModeUpdatePacket(buf.readUtf(), buf.readBoolean(), buf.readBoolean(), buf.readBoolean())
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

