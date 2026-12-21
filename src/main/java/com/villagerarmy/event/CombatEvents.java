package com.villagerarmy.event;

import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** World events that involve recruits. */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class CombatEvents {
    private CombatEvents() {}

    /**
     * Credits a hired recruit's hit to a player. Vanilla only drops XP orbs and "killed by player"
     * loot when a player recently hurt the mob; this makes recruit kills count too.
     */
    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof RecruitEntity recruit && !(event.getEntity() instanceof Player)) {
            Player credit = recruit.getKillCreditPlayer();
            if (credit != null) event.getEntity().setLastHurtByPlayer(credit);
        }
    }

    /** XP for the kill (tougher enemies give more), and a remark now and then. Merit for kills is handed out at the end of the battle (see BattleTracker). */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof RecruitEntity recruit && recruit.isHired()) {
            recruit.getChatter().onKill();
            recruit.giveExperiencePoints(RecruitEntity.killXp(event.getEntity()));
        }
    }

    /** Hostile mobs see recruits as enemies, the same way they see players. */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) return;
        if (event.getEntity() instanceof Monster monster && !(monster instanceof NeutralMob)) {
            monster.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(monster, RecruitEntity.class, true));
        }
    }

    /**
     * Arrows pass through friends: a soldier's shots never hit another soldier, yours never hit your
     * own soldiers, and theirs don't hit you unless friendly fire is turned on.
     */
    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit)) return;
        Entity shooter = event.getProjectile().getOwner();
        Entity victim = hit.getEntity();
        boolean friendly = (shooter instanceof RecruitEntity && victim instanceof RecruitEntity)
                || (shooter instanceof Player player && victim instanceof RecruitEntity target && target.isHired() && target.isOwnedBy(player))
                || (!Config.FRIENDLY_FIRE.get() && shooter instanceof RecruitEntity recruit && recruit.isAlliedTo(victim));
        if (friendly) event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
    }

    /** You can't hit your own soldiers: the swing is called off before it lands. Once dismissed, they're fair game. */
    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getTarget() instanceof RecruitEntity recruit && recruit.isHired() && recruit.isOwnedBy(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /**
     * Crouch + right-click on a hired recruit. The owner gets the recruit's inventory; anyone else
     * gets nothing. This runs before other mods see the click, so pick-up mods (such as Carry On)
     * can't grab hired recruits. Both interaction events are handled because the game fires the
     * "at a spot" one first and skips the plain one when the first is consumed.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractAt(PlayerInteractEvent.EntityInteractSpecific event) {
        handleCrouchClick(event, event.getTarget(), event.getHand());
    }

    /** Handles crouch + right-click on a recruit early, before other mods can take the click. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        handleCrouchClick(event, event.getTarget(), event.getHand());
    }

    private static void handleCrouchClick(PlayerInteractEvent event, Entity target, InteractionHand hand) {
        Player player = event.getEntity();
        if (!(target instanceof RecruitEntity recruit) || !recruit.isHired() || !player.isShiftKeyDown()) return;
        event.setCanceled(true);
        if (!recruit.isOwnedBy(player)) {
            event.setCancellationResult(InteractionResult.FAIL);
            return;
        }
        if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer) {
            recruit.openInventory(serverPlayer);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide));
    }
}
