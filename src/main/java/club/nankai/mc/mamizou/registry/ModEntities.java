package club.nankai.mc.mamizou.registry;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.entity.NPCEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, MamizouMod.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<NPCEntity>> NPC = ENTITIES.register("npc",
            () -> EntityType.Builder.<NPCEntity>of(NPCEntity::new, MobCategory.CREATURE)
                    .sized(0.6f, 1.8f)
                    .clientTrackingRange(512)
                    .build(MamizouMod.MOD_ID + ":npc"));

    private ModEntities() {
    }

    public static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(ModEntities::registerAttributes);
    }

    public static void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(NPC.get(), NPCEntity.createAttributes().build());
    }
}
