package com.villagerarmy.client;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.client.screen.RecruitScreen;
import com.villagerarmy.registry.ModEntities;
import com.villagerarmy.registry.ModMenus;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Client registration: screens, renderers, model layers and key bindings. */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    /** Registers the recruit inventory screen. */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ModMenus.RECRUIT.get(), RecruitScreen::new));
    }

    /** Registers the command wheel key (X by default) and the army list key (; by default). */
    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(ModKeyMappings.COMMAND_WHEEL);
        event.register(ModKeyMappings.ARMY_LIST);
    }

    /** Registers the recruit model layers. */
    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(RecruitModel.LAYER, RecruitModel::createBodyLayer);
        event.registerLayerDefinition(RecruitModel.INNER_ARMOR, () -> RecruitModel.createArmorLayer(true));
        event.registerLayerDefinition(RecruitModel.OUTER_ARMOR, () -> RecruitModel.createArmorLayer(false));
    }

    /** Registers the recruit renderer. */
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.RECRUIT.get(), RecruitRenderer::new);
    }
}
