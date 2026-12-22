package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Close combat, fought the way a good player fights.
 * <ul>
 *   <li>Runs in, then fights from arm's length instead of standing on top of the enemy. It can hit
 *       anything a player could: within three blocks of its eyes, so also a spider on a ledge above
 *       or a mob down a step.</li>
 *   <li>Swings only when the weapon is fully charged, so each weapon keeps its trade-off between damage and speed.</li>
 *   <li>While the weapon charges back up it circles the enemy, steps back out of reach now and then,
 *       and holds its shield up if it has one.</li>
 *   <li>Now and then it jumps before a swing and hits on the way down for a critical hit.</li>
 *   <li>Backs off from a creeper that is about to blow, shield raised.</li>
 * </ul>
 * It won't chase beyond the recruit's leash. A recruit holding a position goes after threats within
 * range of its post and walks back once the fight is over.
 */
public class RecruitMeleeAttackGoal extends Goal {
    /** Gap between hitboxes across the ground that the recruit closes to before fighting. */
    private static final double REACH = 2.0D;
    /** How far a swing reaches, from the eyes to the nearest point of the target: a player's reach. */
    public static final double PLAYER_REACH = 3.0D;
    /** Closer than this and the recruit gives itself some room while it waits to swing. */
    private static final double TOO_CLOSE = 0.8D;
    /** Where it likes to stand while the weapon charges: just inside reach. */
    private static final double COMFORT = 1.5D;
    private static final double CIRCLE_SPEED = 0.55D;
    private static final double STEP_SPEED = 0.7D;
    private static final float CRIT_CHANCE = 0.4F;

    private final RecruitEntity recruit;
    private final double chaseSpeed;
    private int repathTimer;
    private int circleTimer;
    private boolean circleRight;
    private int stepBackTicks;
    private boolean jumpingForCrit;
    private int jumpTicks;

    /** Chases the target at {@code chaseSpeed} and fights it hand to hand. */
    public RecruitMeleeAttackGoal(RecruitEntity recruit, double chaseSpeed) {
        this.recruit = recruit;
        this.chaseSpeed = chaseSpeed;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        LivingEntity target = recruit.getTarget();
        return target != null && target.isAlive() && recruit.getStance() != Stance.PASSIVE && !recruit.isSleeping()
                && recruit.isWithinLeash(target.position());
    }

    @Override
    public boolean canContinueToUse() {
        return canUse() && recruit.canAttack(recruit.getTarget());
    }

    @Override
    public void start() {
        repathTimer = 0;
        stepBackTicks = 0;
        jumpingForCrit = false;
        recruit.setAggressive(true);
    }

    @Override
    public void stop() {
        recruit.getNavigation().stop();
        recruit.setRunning(false);
        recruit.setGuarding(false);
        recruit.setAggressive(false);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void tick() {
        LivingEntity target = recruit.getTarget();
        if (target == null) return;
        recruit.getLookControl().setLookAt(target, 30.0F, 30.0F);

        double gap = gapTo(target);
        double rise = target.getY() - recruit.getY();
        boolean canSee = recruit.getSensing().hasLineOfSight(target);

        // A creeper about to go off: get clear with the shield up, and come back once it fizzles or blows.
        if (target instanceof Creeper creeper && creeper.getSwellDir() > 0 && gap < 5.0D) {
            recruit.getNavigation().stop();
            recruit.setGuarding(true);
            strafe(target, -1.0F, 0.0F, STEP_SPEED + 0.2D);
            return;
        }

        boolean inReach = canSee && inSwingReach(recruit, target);

        // Out of reach, out of sight, or up on a ledge: run to it.
        if (!inReach && (gap > REACH + 0.6D || !canSee || Math.abs(rise) > 2.0D)) {
            jumpingForCrit = false;
            recruit.setGuarding(true);
            double pace = Math.min(chaseSpeed, MovementHelper.chasePace(recruit, gap));
            if (--repathTimer <= 0) {
                repathTimer = 6 + recruit.getRandom().nextInt(5);
                recruit.setTravelGoal(target.position());
                if (!recruit.isMovementBusy()) recruit.getNavigation().moveTo(target, pace);
            }
            return;
        }

        recruit.getNavigation().stop();
        recruit.setRunning(false);
        repathTimer = 0;

        if (jumpingForCrit) {
            // Swing on the way down; give up if the jump never left the ground.
            jumpTicks++;
            if (!recruit.onGround() && recruit.getDeltaMovement().y < 0.0D) {
                attack(target);
            } else if (jumpTicks > 14 || (jumpTicks > 3 && recruit.onGround())) {
                jumpingForCrit = false;
            }
            return;
        }

        boolean charged = recruit.isAttackCharged() && !recruit.isEatingFood();
        if (charged) {
            recruit.setGuarding(false);
            if (!inReach) {
                strafe(target, 1.0F, 0.0F, STEP_SPEED);
                return;
            }
            if (canJumpForCrit(target)) {
                jumpingForCrit = true;
                jumpTicks = 0;
                recruit.getJumpControl().jump();
                return;
            }
            attack(target);
            return;
        }

        // Waiting for the weapon to charge: shield up, keep some room, and keep moving.
        recruit.setGuarding(true);
        if (gap < TOO_CLOSE && stepBackTicks <= 0) stepBackTicks = 6 + recruit.getRandom().nextInt(6);
        if (--circleTimer <= 0) {
            circleTimer = 15 + recruit.getRandom().nextInt(30);
            circleRight = recruit.getRandom().nextBoolean();
        }
        float side = circleRight ? 0.7F : -0.7F;
        if (stepBackTicks > 0) {
            stepBackTicks--;
            strafe(target, -0.9F, side * 0.5F, STEP_SPEED);
        } else {
            // Drift back toward a comfortable distance while circling.
            float forward = gap > COMFORT + 0.4D ? 0.5F : gap < COMFORT - 0.4D ? -0.5F : 0.0F;
            strafe(target, forward, side, CIRCLE_SPEED);
        }
    }

    private void attack(LivingEntity target) {
        jumpingForCrit = false;
        recruit.swing(InteractionHand.MAIN_HAND);
        recruit.doHurtTarget(target);
        // After a hit, half the time take a step back out of the enemy's reach.
        if (recruit.getRandom().nextBoolean()) stepBackTicks = 5 + recruit.getRandom().nextInt(6);
    }

    private boolean canJumpForCrit(LivingEntity target) {
        if (!recruit.onGround() || recruit.isInWater() || recruit.isPassenger() || recruit.onClimbable()) return false;
        if (gapTo(target) > REACH - 0.5D || Math.abs(target.getY() - recruit.getY()) > 1.0D
                || recruit.getRandom().nextFloat() > CRIT_CHANCE) return false;
        // Room overhead for the jump.
        return recruit.level().noCollision(recruit, recruit.getBoundingBox().move(0.0D, 1.25D, 0.0D));
    }

    /**
     * Whether a swing would land: the target's hitbox is within a player's reach of the recruit's
     * eyes, in any direction, up and down included.
     */
    public static boolean inSwingReach(RecruitEntity recruit, LivingEntity target) {
        Vec3 eye = recruit.getEyePosition();
        AABB box = target.getBoundingBox();
        double x = Mth.clamp(eye.x, box.minX, box.maxX);
        double y = Mth.clamp(eye.y, box.minY, box.maxY);
        double z = Mth.clamp(eye.z, box.minZ, box.maxZ);
        return eye.distanceToSqr(x, y, z) <= PLAYER_REACH * PLAYER_REACH;
    }

    /** Space between the two hitboxes, across the ground. */
    private double gapTo(LivingEntity target) {
        double dx = target.getX() - recruit.getX();
        double dz = target.getZ() - recruit.getZ();
        return Math.sqrt(dx * dx + dz * dz) - (recruit.getBbWidth() + target.getBbWidth()) / 2.0D;
    }

    /** Moves relative to the target for this tick: forward is toward it, right circles it. */
    private void strafe(LivingEntity target, float forward, float right, double speed) {
        if (forward < 0.0F && !canBackOffFrom(target)) forward = 0.0F;
        // Face the target so the directions line up.
        recruit.lookAt(target, 30.0F, 30.0F);
        recruit.setYBodyRot(recruit.getYRot());
        if (recruit.getMoveControl() instanceof RecruitMoveControl move) {
            move.strafe(Mth.clamp(forward, -1.0F, 1.0F), Mth.clamp(right, -1.0F, 1.0F), speed);
        }
    }

    /** True if a couple of steps away from the target stays inside the recruit's leash. */
    private boolean canBackOffFrom(LivingEntity target) {
        Vec3 away = recruit.position().subtract(target.position()).multiply(1.0D, 0.0D, 1.0D);
        if (away.lengthSqr() < 1.0E-4D) return true;
        return recruit.isWithinLeash(recruit.position().add(away.normalize().scale(2.0D)));
    }
}
