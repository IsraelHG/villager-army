package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.Set;

/**
 * Vanilla movement with a few changes. Sprinting is only for looks: its 30% is taken back off, so the
 * pace a goal asks for is the pace it gets. The route just ahead can hold the pace down (see
 * {@link RecruitNavigation#paceCap()}). Plus strafing at a chosen speed rather than the slow shuffle skeletons use, and
 * standing still (path kept) while the soldier waits its turn at a narrow spot.
 */
public class RecruitMoveControl extends MoveControl {
    /** What sprinting multiplies movement speed by. */
    private static final double SPRINT_BOOST = 1.3D;
    /** How far ahead a strafing soldier looks, and how many blocks down it's willing to step. */
    private static final double STEP = 0.7D;
    private static final int SAFE_DROP = 2;
    /** How far a soldier slides on after it stops walking, as a multiple of its speed: each tick keeps a bit over half of it. */
    private static final double SLIDE = 2.3D;
    private static final Set<BlockPathTypes> HARMFUL = EnumSet.of(BlockPathTypes.LAVA, BlockPathTypes.DAMAGE_FIRE,
            BlockPathTypes.DAMAGE_OTHER, BlockPathTypes.DAMAGE_CAUTIOUS, BlockPathTypes.POWDER_SNOW);

    /** Creates the move control for a recruit. */
    public RecruitMoveControl(Mob mob) {
        super(mob);
    }

    @Override
    public void tick() {
        if (operation == Operation.MOVE_TO && mob instanceof RecruitEntity recruit && recruit.getFileDiscipline().isYielding()) {
            mob.setSpeed(0.0F);
            mob.setZza(0.0F);
            mob.setXxa(0.0F);
            return;
        }
        if (operation == Operation.MOVE_TO && mob instanceof RecruitEntity recruit && !recruit.isMovementBusy()) {
            double asked = speedModifier;
            double pace = recruit.isSprinting() ? asked / SPRINT_BOOST : asked;
            if (recruit.getNavigation() instanceof RecruitNavigation navigation) pace = Math.min(pace, navigation.paceCap());
            speedModifier = pace;
            super.tick();
            speedModifier = asked;
            return;
        }
        if (operation == Operation.STRAFE) {
            strafeStep();
            return;
        }
        super.tick();
    }

    /**
     * One tick of strafing. The game's own version looks for walls and ledges on the wrong side, and walks
     * forward when it thinks it found one: no way to back off from anything. This one looks where the
     * soldier is going, and drops whichever half of the step isn't safe.
     */
    private void strafeStep() {
        operation = Operation.WAIT;
        float forward = strafeForwards;
        float side = strafeRight;
        if (!canStep(forward, side)) {
            if (side != 0.0F && canStep(0.0F, side)) {
                forward = 0.0F;
            } else if (forward != 0.0F && canStep(forward, 0.0F)) {
                side = 0.0F;
            } else {
                forward = 0.0F;
                side = 0.0F;
            }
        }
        mob.setSpeed((float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED)));
        mob.setZza(forward);
        mob.setXxa(side);
    }

    /** Whether a strafe is safe, both where the step ends and where the soldier would slide to after it. */
    private boolean canStep(float forward, float side) {
        Vec3 step = toWorld(forward, side);
        double slide = Math.max(0.0D, mob.getDeltaMovement().dot(step) / STEP) * SLIDE;
        return isSafe(step) && isSafe(step.scale(1.0D + slide / STEP));
    }

    /** Where a strafe goes in the world, about a step long. */
    private Vec3 toWorld(float forward, float side) {
        float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        return new Vec3(side * cos - forward * sin, 0.0D, forward * cos + side * sin).normalize().scale(STEP);
    }

    /** Whether a soldier can take this step without falling far or walking into something that hurts. Walls are fine: they only stop it. */
    boolean isSafe(Vec3 step) {
        int x = Mth.floor(mob.getX() + step.x);
        int z = Mth.floor(mob.getZ() + step.z);
        int y = Mth.floor(mob.getY() + 0.2D);
        for (int drop = 0; drop <= SAFE_DROP; drop++) {
            BlockPathTypes type = mob.getNavigation().getNodeEvaluator().getBlockPathType(mob.level(), x, y - drop, z);
            if (type != BlockPathTypes.OPEN) return !HARMFUL.contains(type);
        }
        return false;
    }

    /** Walks in a direction in the world, whichever way the soldier faces. Lasts one tick, like {@link #strafe}. */
    public void walk(Vec3 direction, double speed) {
        float yaw = mob.getYRot() * Mth.DEG_TO_RAD;
        float sin = Mth.sin(yaw);
        float cos = Mth.cos(yaw);
        Vec3 way = direction.multiply(1.0D, 0.0D, 1.0D).normalize();
        strafe((float) (way.z * cos - way.x * sin), (float) (way.x * cos + way.z * sin), speed);
    }

    /**
     * Walks relative to where the recruit faces: {@code forward} below zero walks backwards,
     * {@code right} sidesteps. Lasts one tick, so call it every tick to keep going. It won't step off a
     * ledge or into anything that hurts.
     */
    public void strafe(float forward, float right, double speed) {
        super.strafe(forward, right);
        this.speedModifier = speed;
    }
}
