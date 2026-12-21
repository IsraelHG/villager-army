package com.villagerarmy.registry;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.menu.RecruitMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Registers the recruit inventory menu. */
public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, VillagerArmy.MODID);

    public static final RegistryObject<MenuType<RecruitMenu>> RECRUIT =
            MENUS.register("recruit", () -> IForgeMenuType.create(RecruitMenu::fromNetwork));

    private ModMenus() {}
}
