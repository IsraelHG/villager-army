package com.villagerarmy.registry;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.item.BandageItem;
import com.villagerarmy.item.PatrolOrdersItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registers the mod's items: the recruit spawn egg, Patrol Orders, the Armory and bandages. */
public final class ModItems {
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, VillagerArmy.MODID);

    /** Spawns a recruit for hire with a random class. Brown (leather) and iron grey. */
    public static final RegistryObject<ForgeSpawnEggItem> RECRUIT_SPAWN_EGG = ITEMS.register("recruit_spawn_egg",
            () -> new ForgeSpawnEggItem(ModEntities.RECRUIT, 0x6B4A2E, 0x9DA3A6, new Item.Properties()));

    /** A written patrol route, recorded or marked out by the commander and handed to soldiers. */
    public static final RegistryObject<PatrolOrdersItem> PATROL_ORDERS = ITEMS.register("patrol_orders",
            () -> new PatrolOrdersItem(new Item.Properties().stacksTo(1)));

    /** The Armory block, as an item. */
    public static final RegistryObject<BlockItem> ARMORY = ITEMS.register("armory",
            () -> new BlockItem(ModBlocks.ARMORY.get(), new Item.Properties()));

    /** For soldiers that are down or hurt; Medics carry them. */
    public static final RegistryObject<BandageItem> BANDAGE = ITEMS.register("bandage",
            () -> new BandageItem(new Item.Properties().stacksTo(16)));

    private ModItems() {}

    /** Adds the recruit spawn egg to the Spawn Eggs tab, Patrol Orders and bandages to Tools and Utilities, and the Armory to Functional Blocks. */
    public static void addToCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(RECRUIT_SPAWN_EGG);
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(PATROL_ORDERS);
            event.accept(BANDAGE);
        }
        if (event.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) {
            event.accept(ARMORY);
        }
    }
}
