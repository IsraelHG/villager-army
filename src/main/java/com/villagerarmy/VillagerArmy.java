package com.villagerarmy;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.registry.ModBlocks;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.registry.ModItems;
import com.villagerarmy.registry.ModMenus;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Villager Army: hire soldiers in villages and lead them as a ranked army.
 * Registers content and wires mod-bus listeners; game logic lives in the feature packages.
 */
@Mod(VillagerArmy.MODID)
public class VillagerArmy {
    public static final String MODID = "villagerarmy";

    /** Registers the mod's content, config, network channel and event handlers. */
    public VillagerArmy() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModEntities.ENTITY_TYPES.register(modBus);
        ModBlocks.BLOCKS.register(modBus);
        ModBlocks.BLOCK_ENTITIES.register(modBus);
        ModItems.ITEMS.register(modBus);
        ModMenus.MENUS.register(modBus);
        modBus.addListener(this::commonSetup);
        modBus.addListener(this::registerAttributes);
        modBus.addListener(ModItems::addToCreativeTabs);
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(ModNetwork::register);
    }

    private void registerAttributes(EntityAttributeCreationEvent event) {
        event.put(ModEntities.RECRUIT.get(), RecruitEntity.createAttributes().build());
    }
}
