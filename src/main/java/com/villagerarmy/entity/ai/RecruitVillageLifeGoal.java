package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Daily life for recruits for hire, so they act like the village's own soldiers rather than standing
 * around the bell. Each outing is one of:
 * <ul>
 *   <li>a stroll round the village, or round their squad leader if they have one;</li>
 *   <li>a visit to a house, a workplace or the bell, where they hang around a while;</li>
 *   <li>a patrol round the edge of the village, keeping watch at each stop;</li>
 *   <li>a chat with a villager or another soldier;</li>
 *   <li>at night, standing guard near the bell, or turning in at one of the houses.</li>
 * </ul>
 * Fighting comes first: any threat to the village, or to its villagers, interrupts all of this.
 */
public class RecruitVillageLifeGoal extends Goal {
    private enum Activity { STROLL, VISIT, PATROL, CHAT, GUARD, TURN_IN }

    private static final int VILLAGE_RANGE = 32;
    private static final int PATROL_RADIUS = 18;
    private static final double SQUAD_RANGE_SQR = 32.0D * 32.0D;

    private final RecruitEntity recruit;
    private Activity activity = Activity.STROLL;
    @Nullable private Vec3 destination;
    @Nullable private LivingEntity partner;
    /** Ticks left to linger once there. Negative while still on the way. */
    private int lingerTicks;
    private int travelTicks;
    private int patrolStops;
    private double patrolAngle;
    private boolean spoke;

    /** Daily life for a recruit for hire in its village. */
    public RecruitVillageLifeGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    private boolean isVillageSoldier() {
        return !recruit.isHired() && recruit.getMode() == MovementMode.WANDER && recruit.getOrders().anchor() != null
                && recruit.getTarget() == null && !recruit.isPassenger() && !recruit.isSleeping();
    }

    @Override
    public boolean canUse() {
        return isVillageSoldier() && recruit.getRandom().nextInt(40) == 0 && plan();
    }

    @Override
    public boolean canContinueToUse() {
        return isVillageSoldier() && (lingerTicks != 0 || destination != null || partner != null);
    }

    @Override
    public void stop() {
        recruit.getNavigation().stop();
        recruit.setRunning(false);
        destination = null;
        partner = null;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    // ---------------------------------------------------------------- choosing what to do

    /** Picks the next outing and its destination. False if there was nowhere to go. */
    private boolean plan() {
        BlockPos home = recruit.getOrders().anchor();
        if (home == null) return false;
        destination = null;
        partner = null;
        spoke = false;
        lingerTicks = -1;
        travelTicks = 0;
        int roll = recruit.getRandom().nextInt(100);

        if (recruit.level().isNight()) {
            activity = roll < 55 ? Activity.GUARD : Activity.TURN_IN;
        } else if (roll < 30) {
            activity = Activity.STROLL;
        } else if (roll < 55) {
            activity = Activity.VISIT;
        } else if (roll < 75) {
            activity = Activity.PATROL;
        } else {
            activity = Activity.CHAT;
        }

        switch (activity) {
            case STROLL -> destination = MovementHelper.randomSpotNear(recruit, strollCenter(home), 10);
            case VISIT -> destination = randomPoi(home, type -> type.is(PoiTypes.HOME) || type.is(PoiTypes.MEETING)
                    || type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE));
            case TURN_IN -> destination = randomPoi(home, type -> type.is(PoiTypes.HOME));
            case GUARD -> destination = MovementHelper.randomSpotNear(recruit, Vec3.atBottomCenterOf(home), 8);
            case PATROL -> {
                patrolStops = 3 + recruit.getRandom().nextInt(3);
                patrolAngle = recruit.getRandom().nextDouble() * Math.PI * 2.0D;
                destination = nextPatrolStop(home);
            }
            case CHAT -> partner = findChatPartner();
        }
        if (destination == null && partner == null) return false;
        if (destination != null && !walkTo(destination, activity == Activity.PATROL)) return false;
        return true;
    }

    /** Squad members keep near their leader; everyone else strolls round the village. */
    private Vec3 strollCenter(BlockPos home) {
        if (recruit.getSquadLeader() != null && recruit.level() instanceof ServerLevel server) {
            Entity leader = server.getEntity(recruit.getSquadLeader());
            if (leader instanceof RecruitEntity squadLeader && squadLeader.isAlive() && !squadLeader.isHired()
                    && leader.distanceToSqr(recruit) < SQUAD_RANGE_SQR) {
                return leader.position();
            }
        }
        return Vec3.atBottomCenterOf(home);
    }

    @Nullable
    private Vec3 randomPoi(BlockPos home, Predicate<Holder<PoiType>> type) {
        if (!(recruit.level() instanceof ServerLevel server)) return null;
        List<BlockPos> spots = server.getPoiManager()
                .getInRange(type, home, VILLAGE_RANGE, PoiManager.Occupancy.ANY)
                .map(PoiRecord::getPos)
                .collect(Collectors.toList());
        if (spots.isEmpty()) return null;
        BlockPos poi = spots.get(recruit.getRandom().nextInt(spots.size()));
        return Vec3.atBottomCenterOf(poi);
    }

    @Nullable
    private Vec3 nextPatrolStop(BlockPos home) {
        patrolAngle += Math.PI * 2.0D / 6.0D;
        Vec3 point = Vec3.atBottomCenterOf(home).add(Math.cos(patrolAngle) * PATROL_RADIUS, 0.0D,
                Math.sin(patrolAngle) * PATROL_RADIUS);
        Vec3 spot = MovementHelper.randomSpotNear(recruit, point, 3);
        return spot != null ? spot : point;
    }

    @Nullable
    private LivingEntity findChatPartner() {
        List<LivingEntity> nearby = recruit.level().getEntitiesOfClass(LivingEntity.class,
                recruit.getBoundingBox().inflate(12.0D), e -> e != recruit && e.isAlive()
                        && (e instanceof AbstractVillager && !e.isBaby()
                        || e instanceof RecruitEntity other && !other.isHired() && other.getTarget() == null));
        return nearby.isEmpty() ? null : nearby.get(recruit.getRandom().nextInt(nearby.size()));
    }

    private boolean walkTo(Vec3 spot, boolean mixedPace) {
        double speed = mixedPace ? MovementHelper.patrolPace(recruit) : MovementHelper.STROLL;
        if (!mixedPace) recruit.setRunning(false);
        Path path = recruit.getNavigation().createPath(BlockPos.containing(spot), 1);
        return path != null && recruit.getNavigation().moveTo(path, speed);
    }

    // ---------------------------------------------------------------- doing it

    @Override
    public void tick() {
        if (activity == Activity.CHAT) {
            tickChat();
            return;
        }
        if (lingerTicks > 0) {
            lingerTicks--;
            if (lingerTicks % 40 == 0) lookAround();
            if (lingerTicks == 0) arrivedAndDone();
            return;
        }
        if (destination == null) return;
        travelTicks++;
        boolean arrived = recruit.position().distanceToSqr(destination) < 4.0D;
        if (arrived || recruit.getNavigation().isDone() || travelTicks > 400) {
            recruit.getNavigation().stop();
            recruit.setRunning(false);
            lingerTicks = switch (activity) {
                case GUARD -> 300 + recruit.getRandom().nextInt(300);
                case TURN_IN -> 400 + recruit.getRandom().nextInt(400);
                case VISIT -> 80 + recruit.getRandom().nextInt(160);
                case PATROL -> 30 + recruit.getRandom().nextInt(40);
                default -> 40 + recruit.getRandom().nextInt(80);
            };
            if (activity == Activity.GUARD || activity == Activity.PATROL && recruit.getRandom().nextInt(4) == 0) {
                recruit.getChatter().sayNow(RecruitChatter.Topic.GUARD);
            }
        }
    }

    /** End of a linger: patrols carry on to the next stop, everything else is over. */
    private void arrivedAndDone() {
        BlockPos home = recruit.getOrders().anchor();
        if (activity == Activity.PATROL && --patrolStops > 0 && home != null) {
            destination = nextPatrolStop(home);
            travelTicks = 0;
            lingerTicks = -1;
            if (destination != null && walkTo(destination, true)) return;
        }
        destination = null;
        lingerTicks = 0;
    }

    private void lookAround() {
        double angle = recruit.getRandom().nextDouble() * Math.PI * 2.0D;
        recruit.getLookControl().setLookAt(recruit.getX() + Math.cos(angle) * 8.0D, recruit.getEyeY(),
                recruit.getZ() + Math.sin(angle) * 8.0D);
    }

    /** Walk up to the partner, face each other, and trade a line or two. */
    private void tickChat() {
        if (partner == null || !partner.isAlive() || partner.distanceToSqr(recruit) > 400.0D) {
            partner = null;
            lingerTicks = 0;
            return;
        }
        recruit.getLookControl().setLookAt(partner, 30.0F, 30.0F);
        if (lingerTicks < 0) {
            if (recruit.distanceToSqr(partner) > 6.25D) {
                if (++travelTicks % 10 == 1) recruit.getNavigation().moveTo(partner, MovementHelper.STROLL);
                if (travelTicks > 300) partner = null;
                return;
            }
            recruit.getNavigation().stop();
            lingerTicks = 100 + recruit.getRandom().nextInt(60);
        }
        if (partner instanceof net.minecraft.world.entity.Mob mob) mob.getLookControl().setLookAt(recruit, 30.0F, 30.0F);
        if (!spoke) {
            spoke = true;
            recruit.getChatter().sayNow(recruit.level().isNight() ? RecruitChatter.Topic.VILLAGE_NIGHT : RecruitChatter.Topic.VILLAGE);
        }
        if (lingerTicks == 50) {
            // The other side answers.
            if (partner instanceof RecruitEntity other) {
                other.getChatter().sayNow(RecruitChatter.Topic.VILLAGE);
            } else {
                partner.playSound(recruit.getRandom().nextBoolean() ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_AMBIENT,
                        1.0F, 0.9F + recruit.getRandom().nextFloat() * 0.2F);
            }
        }
        if (--lingerTicks <= 0) {
            partner = null;
            lingerTicks = 0;
        }
    }
}
