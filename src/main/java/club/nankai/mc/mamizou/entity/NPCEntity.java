package club.nankai.mc.mamizou.entity;

import club.nankai.mc.mamizou.network.packet.NpcDataUpdatedPacket;
import club.nankai.mc.mamizou.network.packet.OpenDialogPacket;
import club.nankai.mc.mamizou.network.packet.OpenNpcEditorPacket;
import club.nankai.mc.mamizou.registry.ModItems;
import club.nankai.mc.mamizou.storage.NPCStorage;
import club.nankai.mc.mamizou.task.runtime.TaskManager;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Stationary / invulnerable NPC with synced npcId.
 * <p>
 * Added:
 * - Before opening the dialog/editor UI on interaction, send the latest NPC definition (NpcDataUpdatedPacket) to that player
 * to ensure the client has the correct skin and system prompt after a server restart (avoids client cache fallback).
 */
public class NPCEntity extends PathfinderMob {

    private static final EntityDataAccessor<String> DATA_NPC_ID =
            SynchedEntityData.defineId(NPCEntity.class, EntityDataSerializers.STRING);

    private boolean nameApplied;
    private ResourceLocation previewTexture;

    public NPCEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.xpReward = 0;
        this.setInvulnerable(true);
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 2048.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D)
                .add(Attributes.ATTACK_DAMAGE, 0.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_NPC_ID, "");
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(2, new RandomLookAroundGoal(this));
    }

    public String getNpcId() {
        String v = this.entityData.get(DATA_NPC_ID);
        return v == null ? "" : v;
    }

    public void setNpcId(String id) {
        if (id == null) id = "";
        this.entityData.set(DATA_NPC_ID, id);
    }

    public ResourceLocation getPreviewTexture() {
        return previewTexture;
    }

    public void setPreviewTexture(ResourceLocation loc) {
        this.previewTexture = loc;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        String id = getNpcId();
        if (!id.isEmpty()) tag.putString("MamizouNpcId", id);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("MamizouNpcId")) setNpcId(tag.getString("MamizouNpcId"));
        tryApplyNameFromStorage();
    }

    @Override
    public void tick() {
        if (!this.getDeltaMovement().equals(Vec3.ZERO)) this.setDeltaMovement(Vec3.ZERO);
        super.tick();
        if (!nameApplied && !level().isClientSide) tryApplyNameFromStorage();
    }

    private void tryApplyNameFromStorage() {
        if (level().isClientSide || nameApplied) return;
        String id = getNpcId();
        if (id.isEmpty()) return;
        var def = NPCStorage.get(id);
        if (def != null && def.name != null && !def.name.isBlank()) {
            this.setCustomName(Component.literal(def.name));
            this.setCustomNameVisible(true);
            nameApplied = true;
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!level().isClientSide && player instanceof ServerPlayer sp) {
            String id = getNpcId();
            if (id.isEmpty()) {
                id = this.getUUID().toString();
                setNpcId(id);
            }
            boolean creator = player.getItemInHand(InteractionHand.MAIN_HAND).is(ModItems.MAMIZOUS_LEAF.get())
                    || player.getItemInHand(InteractionHand.OFF_HAND).is(ModItems.MAMIZOUS_LEAF.get());

            // Before interaction, resend the NPC definition so the client has correct skin/system prompt
            var def = NPCStorage.get(id);
            if (def != null) {
                var pkt = new NpcDataUpdatedPacket(
                        def.id,
                        def.name == null ? "" : def.name,
                        def.skin == null || def.skin.getSourceType() == null ? "PLAYER_NAME" : def.skin.getSourceType().name(),
                        def.skin == null || def.skin.getValue() == null ? "Steve" : def.skin.getValue(),
                        def.skin == null || def.skin.getModelType() == null ? "STEVE" : def.skin.getModelType().name(),
                        def.systemPrompt == null ? "" : def.systemPrompt,
                        def.associatedTasks == null ? List.of() : List.copyOf(def.associatedTasks)
                );
                PacketDistributor.sendToPlayer(sp, pkt);
            }

            if (creator) {
                PacketDistributor.sendToPlayer(sp, new OpenNpcEditorPacket(id));
            } else {
                var tasks = TaskManager.get().getAvailableTasks(sp, this).stream()
                        .map(t -> t.id + ":" + (t.title == null ? t.id : t.title))
                        .collect(Collectors.toList());
                PacketDistributor.sendToPlayer(sp, new OpenDialogPacket(id, tasks));
            }
            return InteractionResult.CONSUME;
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public void knockback(double strength, double x, double z) {
    }

    @Override
    public void push(double x, double y, double z) {
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void pushEntities() {
    }

    @Override
    public void travel(Vec3 travelVector) {
    }
}