package com.villagerarmy.hiring;

import com.villagerarmy.Config;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.OpenHireScreenPacket;
import com.villagerarmy.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.PacketDistributor;

/** Hiring recruits that appear in villages: pricing, the hire screen and the hire itself. */
public final class HiringService {
    public static final double MAX_DISTANCE_SQR = 8.0D * 8.0D;

    public enum HireResult { HIRED, ALREADY_HIRED, TOO_FAR, NOT_ENOUGH_EMERALDS, TOO_MANY_RECRUITS }

    private HiringService() {}

    /** How many recruits this player owns in the level. */
    public static int recruitsOwnedBy(Player player, ServerLevel level) {
        return level.getEntities(ModEntities.RECRUIT.get(), recruit -> recruit.isOwnedBy(player)).size();
    }

    /**
     * The class price, two emeralds more for each pay grade above E-1 (a sergeant knows their worth),
     * plus a surcharge for every 4 recruits the player already leads.
     */
    public static int priceFor(RecruitEntity recruit, int owned) {
        int classCost = RecruitClassManager.getOrFallback(recruit.getRecruitClassId()).cost();
        int rankCost = (recruit.getRank().payGrade() - 1) * 2;
        return classCost + rankCost + (owned / 4) * Config.HIRE_COST_PER_FOUR.get();
    }

    /** Sends the player the hire screen for a recruit for hire. */
    public static void openHireScreen(ServerPlayer player, RecruitEntity recruit) {
        int owned = recruitsOwnedBy(player, player.serverLevel());
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenHireScreenPacket(
                recruit.getId(), priceFor(recruit, owned), owned, Config.MAX_RECRUITS.get(),
                (float) recruit.getAttributeValue(Attributes.ATTACK_DAMAGE), recruit.getArmorValue(),
                Config.CLASS_BONUSES.get() ? ClassBonus.describeAll(RecruitClassManager.getOrFallback(recruit.getRecruitClassId()).rankBonuses())
                        : Component.empty()));
    }

    /** Hires the recruit if the player can pay and has room in the army, and takes the emeralds. */
    public static HireResult tryHire(Player player, RecruitEntity recruit) {
        if (!(recruit.level() instanceof ServerLevel level) || recruit.isHired() || !recruit.isAlive()) {
            return HireResult.ALREADY_HIRED;
        }
        if (player.distanceToSqr(recruit) > MAX_DISTANCE_SQR) return HireResult.TOO_FAR;

        int owned = recruitsOwnedBy(player, level);
        if (owned >= Config.MAX_RECRUITS.get()) {
            player.displayClientMessage(Component.translatable("message.villagerarmy.too_many", Config.MAX_RECRUITS.get()), true);
            return HireResult.TOO_MANY_RECRUITS;
        }
        int price = priceFor(recruit, owned);
        boolean free = player.getAbilities().instabuild;
        if (!free && player.getInventory().countItem(Items.EMERALD) < price) {
            player.displayClientMessage(Component.translatable("message.villagerarmy.price", price), true);
            return HireResult.NOT_ENOUGH_EMERALDS;
        }
        if (!free) {
            ContainerHelper.clearOrCountMatchingItems(player.getInventory(), stack -> stack.is(Items.EMERALD), price, false);
        }

        recruit.hire(player);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, recruit.getX(), recruit.getY() + 1.0D, recruit.getZ(),
                12, 0.4D, 0.6D, 0.4D, 0.0D);
        level.playSound(null, recruit.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 1.0F);
        player.displayClientMessage(Component.translatable("message.villagerarmy.hired", recruit.getDisplayName(),
                free ? 0 : price), true);
        return HireResult.HIRED;
    }
}
