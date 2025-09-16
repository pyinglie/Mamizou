package club.nankai.mc.mamizou.registry;

import club.nankai.mc.mamizou.MamizouMod;
import club.nankai.mc.mamizou.item.MamizousLeafItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, MamizouMod.MOD_ID);
    // New registration name
    public static final DeferredHolder<Item, Item> MAMIZOUS_LEAF = ITEMS.register("mamizous_leaf",
            () -> new MamizousLeafItem(new Item.Properties().stacksTo(1)));

    private ModItems() {
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }
}