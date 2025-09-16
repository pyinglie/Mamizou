package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> Client: send/update full NPC definition (used to sync skin / name / prompt etc.).
 */
public record NpcDataUpdatedPacket(
        String npcId,
        String name,
        String skinSourceType,
        String skinValue,
        String modelType,
        String systemPrompt,
        List<String> associatedTasks
) implements CustomPacketPayload {

    public static final Type<NpcDataUpdatedPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "npc_data_updated"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NpcDataUpdatedPacket> STREAM_CODEC =
            StreamCodec.of(NpcDataUpdatedPacket::write, NpcDataUpdatedPacket::read);

    private static void write(RegistryFriendlyByteBuf buf, NpcDataUpdatedPacket p) {
        buf.writeUtf(p.npcId);
        buf.writeUtf(p.name);
        buf.writeUtf(p.skinSourceType);
        buf.writeUtf(p.skinValue);
        buf.writeUtf(p.modelType);
        buf.writeUtf(p.systemPrompt);
        List<String> tasks = p.associatedTasks == null ? List.of() : p.associatedTasks;
        buf.writeVarInt(tasks.size());
        for (String s : tasks) buf.writeUtf(s);
    }

    private static NpcDataUpdatedPacket read(RegistryFriendlyByteBuf buf) {
        String id = buf.readUtf();
        String name = buf.readUtf();
        String src = buf.readUtf();
        String val = buf.readUtf();
        String model = buf.readUtf();
        String prompt = buf.readUtf();
        int n = buf.readVarInt();
        List<String> tasks = new ArrayList<>(n);
        for (int i = 0; i < n; i++) tasks.add(buf.readUtf());
        return new NpcDataUpdatedPacket(id, name, src, val, model, prompt, tasks);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}