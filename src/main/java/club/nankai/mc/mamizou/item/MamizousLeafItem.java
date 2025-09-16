package club.nankai.mc.mamizou.item;

import club.nankai.mc.mamizou.entity.NPCEntity;
import club.nankai.mc.mamizou.network.packet.OpenNpcEditorPacket;
import club.nankai.mc.mamizou.registry.ModEntities;
import club.nankai.mc.mamizou.storage.NPCStorage;
import club.nankai.mc.mamizou.storage.NPCStorage.NPCDef;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Mamizou's Leaf
 * Behavior matches the old NPCCreatorItem; only the display and registration names were changed.
 */
public class MamizousLeafItem extends Item {
    public MamizousLeafItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var player = context.getPlayer();
        BlockPos pos = context.getClickedPos().above();

        if (!level.isClientSide) {
            EntityType<NPCEntity> type = ModEntities.NPC.get();
            NPCEntity npc = type.create(level);
            if (npc != null) {
                npc.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                        player != null ? player.getYRot() : 0f, 0f);
                String id = npc.getUUID().toString();
                npc.setNpcId(id);
                var def = NPCStorage.get(id);
                if (def == null) {
                    def = new NPCDef();
                    def.id = id;
                    def.name = "Mamizou NPC";
                    NPCStorage.putAndSave(def);
                }
                npc.setCustomName(Component.literal(def.name));
                npc.setCustomNameVisible(true);
                level.addFreshEntity(npc);
                if (player instanceof ServerPlayer sp) {
                    PacketDistributor.sendToPlayer(sp, new OpenNpcEditorPacket(id));
                }
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity, InteractionHand hand) {
        if (!player.level().isClientSide && entity instanceof NPCEntity npc && player instanceof ServerPlayer sp) {
            String id = npc.getNpcId();
            if (id == null || id.isBlank()) {
                id = npc.getUUID().toString();
                npc.setNpcId(id);
            }
            PacketDistributor.sendToPlayer(sp, new OpenNpcEditorPacket(id));
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }
}