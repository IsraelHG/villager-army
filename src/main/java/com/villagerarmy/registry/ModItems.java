package com.villagerarmy.registry;

import com.villagerarmy.VillagerArmy;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registers the mod's items: the recruit spawn egg. */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, VillagerArmy.MODID);

    /** Spawns a recruit for hire with a random class. Brown (leather) and iron grey. */
    public static final RegistryObject<ForgeSpawnEggItem> RECRUIT_SPAWN_EGG = ITEMS.register("recruit_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.RECRUIT, 0x6B4A2E, 0x9DA3A6, new Item.Properties()));

    private ModItems() {}

    /** Adds the recruit spawn egg to the Spawn Eggs tab. */
    public static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(RECRUIT_SPAWN_EGG);
        }
    }
}
