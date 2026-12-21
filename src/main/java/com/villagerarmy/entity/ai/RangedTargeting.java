package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/** Decides what a bow or crossbow recruit aims at: its target, or a "strategic fire" point. */
final class RangedTargeting {
    private static final double STRATEGIC_RANGE_SQR = 48.0D * 48.0D;

    private RangedTargeting() {}

    /** Allowed to fight with the bow or crossbow at all: fire at will, not passive, awake. Ammo is checked per shot. */
    static boolean mayShoot(RecruitEntity recruit) {
        return recruit.getOrders().fireAtWill() && recruit.getStance() != Stance.PASSIVE && !recruit.isSleeping();
    }

    @Nullable
    static LivingEntity target(RecruitEntity recruit) {
        LivingEntity target = recruit.getTarget();
        return target != null && target.isAlive() ? target : null;
    }

    /** Where to aim: the target's body, or the strategic fire point when there is no target. */
    @Nullable
    static Vec3 aimPoint(RecruitEntity recruit) {
        LivingEntity target = target(recruit);
        if (target != null) return new Vec3(target.getX(), target.getY(0.3333333333333333D), target.getZ());
        BlockPos point = recruit.getOrders().strategicFirePos();
        if (point == null) return null;
        Vec3 center = Vec3.atCenterOf(point);
        return recruit.position().distanceToSqr(center) <= STRATEGIC_RANGE_SQR ? center : null;
    }

    /**
     * True if an arrow from {@code eye} would reach the target: no block in the way of its body, and
     * no friend (another recruit, the owner, a villager, a horse) standing in the line of fire.
     */
    static boolean hasClearShot(RecruitEntity recruit, Vec3 eye, LivingEntity target) {
        Vec3 body = new Vec3(target.getX(), target.getY(0.5D), target.getZ());
        if (!clearOfBlocks(recruit, eye, body)) {
            // The body is behind cover; the head might still be a fair shot.
            Vec3 head = target.getEyePosition();
            if (!clearOfBlocks(recruit, eye, head)) return false;
            body = head;
        }
        AABB lane = new AABB(eye, body).inflate(0.5D);
        final Vec3 end = body;
        for (Entity e : recruit.level().getEntities(recruit, lane, e -> e != target && e.isAlive() && e.isPickable())) {
            boolean friend = recruit.isAlliedTo(e) || e instanceof AbstractVillager || e instanceof AbstractHorse
                    || recruit.getVehicle() == e;
            if (friend && e.getBoundingBox().inflate(0.3D).clip(eye, end).isPresent()) return false;
        }
        return true;
    }

    private static boolean clearOfBlocks(RecruitEntity recruit, Vec3 from, Vec3 to) {
        return recruit.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, recruit))
                .getType() == HitResult.Type.MISS;
    }
}
