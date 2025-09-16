package club.nankai.mc.mamizou.network.packet;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.skin.SkinData;
import club.nankai.mc.mamizou.storage.NPCStorage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record SaveNpcDataPacket(
        String id,
        String name,
        String skinSourceType, // LOCAL_FILE, URL, PLAYER_NAME
        String skinValue,
        String modelType,      // STEVE, ALEX
        String systemPrompt,
        List<String> associatedTasks
) implements CustomPacketPayload {
    public static final Type<SaveNpcDataPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MamizouMod.MOD_ID, "save_npc_data"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SaveNpcDataPacket> STREAM_CODEC =
            StreamCodec.of((buf, pkt) -> {
                        buf.writeUtf(pkt.id);
                        buf.writeUtf(pkt.name);
                        buf.writeUtf(pkt.skinSourceType);
                        buf.writeUtf(pkt.skinValue);
                        buf.writeUtf(pkt.modelType);
                        buf.writeUtf(pkt.systemPrompt);
                        buf.writeVarInt(pkt.associatedTasks == null ? 0 : pkt.associatedTasks.size());
                        if (pkt.associatedTasks != null) for (String s : pkt.associatedTasks) buf.writeUtf(s);
                    },
                    buf -> {
                        String id = buf.readUtf();
                        String name = buf.readUtf();
                        String srcType = buf.readUtf();
                        String value = buf.readUtf();
                        String model = buf.readUtf();
                        String prompt = buf.readUtf();
                        int n = buf.readVarInt();
                        List<String> tasks = new ArrayList<>(n);
                        for (int i = 0; i < n; i++) tasks.add(buf.readUtf());
                        return new SaveNpcDataPacket(id, name, srcType, value, model, prompt, tasks);
                    }
            );

    public NPCStorage.NPCDef toDef() {
        NPCStorage.NPCDef def = new NPCStorage.NPCDef();
        def.id = id;
        def.name = name;
        SkinData.SourceType st = SkinData.SourceType.valueOf(skinSourceType);
        SkinData.ModelType mt = SkinData.ModelType.valueOf(modelType);
        def.skin = new SkinData(st, skinValue, mt);
        def.systemPrompt = systemPrompt;
        def.associatedTasks.clear();
        if (associatedTasks != null) def.associatedTasks.addAll(associatedTasks);
        return def;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

