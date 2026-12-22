package com.villagerarmy.entity.skill;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Skills that act on other creatures: Quiet Step on enemies looking for a target, Steady Horse on mounts. */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class SkillEvents {
    private SkillEvents() {}

    /** Quiet Step: enemies notice the soldier from closer. */
    @SubscribeEvent
    public static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof RecruitEntity recruit) {
            double visibility = recruit.getSkills().visibility();
            if (visibility < 1.0D) event.modifyVisibility(visibility);
        }
    }

    /** Steady Horse: a mount ridden by a soldier with the skill takes less damage. */
    @SubscribeEvent
    public static void onMountHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide) return;
        for (Entity passenger : event.getEntity().getPassengers()) {
            if (passenger instanceof RecruitEntity recruit) {
                float factor = recruit.getSkills().mountDamageFactor();
                if (factor < 1.0F) event.setAmount(event.getAmount() * factor);
                return;
            }
        }
    }
}
