package com.villagerarmy.entity;

import com.villagerarmy.Config;
import com.villagerarmy.entity.ai.RecruitMeleeAttackGoal;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How a soldier uses its shield.
 * <ul>
 *   <li>It watches for arrows, fireballs and the like that are about to hit it. It turns to face one,
 *       raises its shield, and lowers it again once the shot has been blocked or has missed.</li>
 *   <li>It catches some melee hits from the front ({@code shieldBlockChance} in the config), and the odd
 *       shot fired from too close to see coming.</li>
 *   <li>Under Shields up, or next to a creeper about to blow, it keeps the shield raised.</li>
 * </ul>
 * It never sees what comes from behind, can't catch a melee hit just after a swing, and always gets a
 * swing in between blocks, so archers can't pin it behind its shield. The blocking itself is the game's own.
 */
public final class ShieldGuard {
    /** How far ahead it sees a shot coming, in ticks and in blocks. */
    private static final int FORESIGHT = 10;
    private static final double WATCH_RANGE = 16.0D;
    /** How much of a near miss it still braces for, since it's on the move itself. */
    private static final double MARGIN = 0.5D;
    /** Ticks the shield stays down after a swing, and how many of those it can skip for a shot it sees coming. */
    private static final int SWING_COOLDOWN = 6;
    private static final int HURRY = 5;
    /** Ticks the shield stays up after the last sign of danger, and after a block. */
    private static final int LINGER = 3;
    private static final int LOWER_AFTER_BLOCK = 5;
    /** Ticks it has to get a swing in after a block, whatever else is in the air. */
    private static final int COUNTER_TICKS = 12;

    private final RecruitEntity recruit;
    private int swingCooldown;
    private int bracing;
    private int counter;
    private boolean guarding;

    ShieldGuard(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    /** Keeps the shield raised until told otherwise, for the melee goal's own reasons. */
    public void setGuarding(boolean guarding) {
        this.guarding = guarding;
    }

    /** True while it's behind its shield for a hit, and shouldn't swing. */
    public boolean isBracing() {
        return bracing > 0 && isRaised();
    }

    private boolean isRaised() {
        return recruit.isUsingItem() && recruit.getUsedItemHand() == InteractionHand.OFF_HAND && recruit.hasShield();
    }

    /** Archers need both hands for the bow, and nobody blocks while eating or asleep. */
    private boolean handsFree() {
        return recruit.hasShield() && !recruit.isEatingFood() && !recruit.isSleeping() && !recruit.isDown()
                && !(recruit.isUsingItem() && recruit.getUsedItemHand() == InteractionHand.MAIN_HAND)
                && !(recruit.isHoldingRangedWeapon() && recruit.getTarget() != null);
    }

    private void raise() {
        if (!isRaised()) recruit.startUsingItem(InteractionHand.OFF_HAND);
    }

    private void lower() {
        if (isRaised()) recruit.stopUsingItem();
    }

    /** Looks out for danger and moves the shield. Every tick, on the server. */
    void tick() {
        if (swingCooldown > 0) swingCooldown--;
        if (bracing > 0) bracing--;
        if (counter > 0) counter--;
        if (!handsFree()) {
            bracing = 0;
            lower();
            return;
        }
        // Every other tick is plenty until something is on its way.
        if (counter == 0 && (bracing > 0 || (recruit.tickCount + recruit.getId()) % 2 == 0)) {
            Projectile shot = incomingShot();
            if (shot != null) {
                bracing = Math.max(bracing, LINGER);
                face(shot);
            }
        }
        boolean hurry = bracing > 0 && swingCooldown <= HURRY;
        if (hurry || swingCooldown == 0 && (guarding || recruit.getOrders().shieldsUp())) raise();
        else lower();
    }

    /** The shield comes down for a swing, and stays down for a moment. */
    void onSwing() {
        if (recruit.isUsingItem() && recruit.getUsedItemHand() == InteractionHand.OFF_HAND) recruit.stopUsingItem();
        bracing = 0;
        counter = 0;
        swingCooldown = SWING_COOLDOWN;
    }

    /** A hit is about to land that the shield isn't up for: sometimes it's quick enough anyway. */
    void beforeHit(DamageSource source, float amount) {
        if (amount <= 0.0F || recruit.isBlocking() || swingCooldown > 0 || recruit.invulnerableTime > 10 || !handsFree()) return;
        if (!isBlow(source) || recruit.getRandom().nextInt(100) >= Config.SHIELD_BLOCK_CHANCE.get()) return;
        raise();
        bracing = LINGER;
        if (!recruit.isDamageSourceBlocked(source)) {
            // It came from behind, or goes through shields.
            bracing = 0;
            lower();
        }
    }

    /** Something someone swings or shoots, not thorns, fire or an explosion. */
    private static boolean isBlow(DamageSource source) {
        if (source.is(DamageTypeTags.IS_PROJECTILE)) return true;
        return source.getDirectEntity() instanceof LivingEntity && source.getDirectEntity() == source.getEntity()
                && !source.is(DamageTypes.THORNS) && !source.is(DamageTypeTags.IS_EXPLOSION);
    }

    /** The shield took a hit: lower it in a moment, and hit back if there's someone in reach. */
    void onBlock() {
        bracing = LOWER_AFTER_BLOCK;
        LivingEntity target = recruit.getTarget();
        if (target != null && target.isAlive() && RecruitMeleeAttackGoal.inSwingReach(recruit, target)) {
            counter = LOWER_AFTER_BLOCK + COUNTER_TICKS;
        }
    }

    // ---------------------------------------------------------------- shots on their way

    /** The first shot found that is about to hit the soldier and that it can see coming, or null. */
    private Projectile incomingShot() {
        for (Projectile shot : recruit.level().getEntitiesOfClass(Projectile.class,
                recruit.getBoundingBox().inflate(WATCH_RANGE), this::isDangerous)) {
            if (canNotice(shot) && willHit(shot)) return shot;
        }
        return null;
    }

    private boolean isDangerous(Projectile shot) {
        if (!shot.isAlive() || shot instanceof ThrownPotion) return false;
        Entity shooter = shot.getOwner();
        if (shooter == recruit || shooter instanceof RecruitEntity) return false;
        if (shooter instanceof Player player && recruit.isOwnedBy(player)) return false;
        if (!(shot instanceof AbstractArrow || shot instanceof AbstractHurtingProjectile || shooter instanceof Enemy)) return false;
        // Arrows stuck in the ground keep their speed but don't move.
        return shot.tickCount == 0 || shot.xo != shot.getX() || shot.yo != shot.getY() || shot.zo != shot.getZ();
    }

    /** Not from behind: a little past either shoulder at most. */
    private boolean canNotice(Projectile shot) {
        Vec3 view = Vec3.directionFromRotation(0.0F, recruit.getYHeadRot());
        Vec3 way = shot.position().subtract(recruit.position()).multiply(1.0D, 0.0D, 1.0D).normalize();
        return bracing > 0 || view.dot(way) > -0.2D;
    }

    /** Follows the shot's flight a few ticks ahead. */
    private boolean willHit(Projectile shot) {
        Vec3 at = shot.position();
        Vec3 speed = shot.getDeltaMovement();
        double fall = shot.isNoGravity() || shot instanceof AbstractHurtingProjectile ? 0.0D : 0.05D;
        AABB body = recruit.getBoundingBox().inflate(MARGIN);
        Vec3 walk = recruit.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D);
        for (int tick = 0; tick < FORESIGHT; tick++) {
            Vec3 next = at.add(speed);
            if (body.contains(at) || body.clip(at, next).isPresent()) return isPathClear(shot);
            at = next;
            speed = speed.scale(0.99D).add(0.0D, -fall, 0.0D);
            body = body.move(walk);
        }
        return false;
    }

    /** False if there's a wall between the shot and the soldier. */
    private boolean isPathClear(Projectile shot) {
        return recruit.level().clip(new ClipContext(shot.position(), recruit.getEyePosition(), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, shot)).getType() == HitResult.Type.MISS;
    }

    /** Turns the shield toward the shot. */
    private void face(Projectile shot) {
        Vec3 way = shot.position().subtract(recruit.position());
        if (way.horizontalDistanceSqr() < 0.25D) return;
        float yaw = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90.0F;
        recruit.setYHeadRot(yaw);
        // On the run its legs keep going where they were.
        if (recruit.getNavigation().isDone()) recruit.setYBodyRot(yaw);
    }
}
