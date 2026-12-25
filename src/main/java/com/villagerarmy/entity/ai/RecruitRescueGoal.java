package com.villagerarmy.entity.ai;

import com.villagerarmy.Config;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.item.BandageItem;
import com.villagerarmy.medical.Wounds;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.UUID;

/**
 * Goes to a comrade that's down, drags it clear if there are enemies about, and patches it up.
 *
 * <p>A Medic does this in the middle of a fight, unless something is right on top of it. Everyone
 * else finishes the fight first, and leaves it to a Medic if one is already on the way. With nobody
 * down and no fight on, a Medic with bandages also sees to anyone who's badly hurt, its commander
 * included.
 */
public class RecruitRescueGoal extends Goal {
    /** How far a Medic goes for a comrade that's down, and how far anyone else does. */
    private static final double MEDIC_RANGE = 24.0D;
    private static final double SOLDIER_RANGE = 16.0D;
    /** How far a Medic walks to bandage someone who's still on their feet. */
    private static final double TENDING_RANGE = 10.0D;
    /** Whoever has less than this share of their health left gets a bandage. */
    private static final float TENDING_HEALTH = 0.5F;
    private static final int TENDING_TICKS = 40;
    /** Close enough to work on someone. */
    private static final double REACH = 1.9D;
    /** An enemy this close to a Medic has to be dealt with first. */
    private static final double PRESSED_RANGE = 3.5D;
    /** With enemies this close to the wounded soldier, it's dragged away first. */
    private static final double DANGER_RANGE = 9.0D;
    private static final double DRAG_AWAY = 14.0D;
    private static final double DRAG_PACE = MovementHelper.modifierFor(3.4D);
    private static final int DRAG_TICKS = 160;
    /** A drag that's over sooner than this never got going, so it may try again. */
    private static final int DRAG_STARTED = 10;
    /** Times it looks for a safer spot, a second apart, before it makes do with where it is. */
    private static final int DRAG_TRIES = 3;
    /** Spots worth finding a way to, and how many it looks at to get them. */
    private static final int SPOTS = 12;
    private static final int LOOKS = 96;
    /** A spot has to be this much further from the enemy to be worth the trouble. */
    private static final double WORTH_DRAGGING = 4.0D;
    /** Spots further up or down than this are on top of a cliff or in a cave, not a few steps away. */
    private static final double MAX_CLIMB = 6.0D;
    /** Checks between looks (one check every other tick). */
    private static final int CHECK_INTERVAL = 5;
    /** Ticks without getting closer before it gives up on someone, and how long it leaves them be. */
    private static final int GIVE_UP_TICKS = 100;
    private static final int SKIP_TICKS = 200;
    /** Medics with none left mention it, but not more often than this. */
    private static final int BANDAGE_REMINDER = 6000;

    private final RecruitEntity recruit;
    private int cooldown;
    @Nullable private LivingEntity patient;
    private double bestDistance;
    private int stuckTicks;
    private int repathTicks;
    private int workTicks;
    private int dragTicks;
    /** Tries left at getting the wounded soldier away; once it's been moved it's treated where it lies. */
    private int dragTries;
    /** On the job for someone who's down, rather than just bandaging. */
    private boolean rescuing;
    @Nullable private UUID skip;
    private int skipUntil;
    private int remindAt;

    public RecruitRescueGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.cooldown = recruit.getRandom().nextInt(CHECK_INTERVAL);
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    // ---------------------------------------------------------------- choosing someone

    @Override
    public boolean canUse() {
        // Counted in calls: goals are only asked every other tick, so tickCount can't be used here.
        if (--cooldown > 0) return false;
        cooldown = CHECK_INTERVAL;
        if (!recruit.isHired() || recruit.isPassenger() || recruit.isSleeping() || recruit.isMovementBusy()) return false;
        boolean medic = recruit.isMedic();
        boolean fighting = recruit.getTarget() != null;
        if (medic ? isPressed() : fighting || !Config.FIRST_AID.get()) return false;
        patient = nearestDown(medic ? MEDIC_RANGE : SOLDIER_RANGE);
        if (patient == null && medic && !fighting && bandageSlot() >= 0) patient = worstHurt();
        return patient != null;
    }

    /** Whether an enemy is close enough that turning its back on it would be foolish. */
    private boolean isPressed() {
        LivingEntity target = recruit.getTarget();
        if (target != null && target.isAlive() && target.distanceToSqr(recruit) < PRESSED_RANGE * PRESSED_RANGE) return true;
        LivingEntity attacker = recruit.getLastHurtByMob();
        return attacker instanceof Mob mob && mob.isAlive() && mob.getTarget() == recruit
                && mob.distanceToSqr(recruit) < PRESSED_RANGE * PRESSED_RANGE;
    }

    @Nullable
    private RecruitEntity nearestDown(double range) {
        RecruitEntity best = null;
        for (RecruitEntity other : recruit.level().getEntitiesOfClass(RecruitEntity.class,
                recruit.getBoundingBox().inflate(range), r -> r.isDown() && r.isAlive() && r.isComradeOf(recruit))) {
            double distance = other.distanceToSqr(recruit);
            if (distance > range * range || isSkipped(other) || !other.getWounds().needs(recruit)) continue;
            if (distance > TENDING_RANGE * TENDING_RANGE && !recruit.isWithinLeash(other.position())) continue;
            if (best == null || distance < best.distanceToSqr(recruit)) best = other;
        }
        return best;
    }

    /** Whoever around is in the worst shape: a comrade, the commander, someone it protects, or itself. */
    @Nullable
    private LivingEntity worstHurt() {
        LivingEntity best = null;
        float worst = TENDING_HEALTH;
        for (LivingEntity other : recruit.level().getEntitiesOfClass(LivingEntity.class,
                recruit.getBoundingBox().inflate(TENDING_RANGE), this::isOurs)) {
            float health = other.getHealth() / other.getMaxHealth();
            if (health >= worst || isSkipped(other)) continue;
            worst = health;
            best = other;
        }
        return best;
    }

    private boolean isOurs(LivingEntity other) {
        if (other instanceof Player player) return player.isAlive() && !player.isSpectator() && recruit.isOwnedBy(player);
        if (other == recruit.getGuard().ward()) return true;
        return other == recruit || other instanceof RecruitEntity comrade && comrade.isFit() && comrade.getTarget() == null
                && comrade.isComradeOf(recruit);
    }

    private boolean isSkipped(LivingEntity other) {
        return other.getUUID().equals(skip) && recruit.tickCount < skipUntil;
    }

    private int bandageSlot() {
        return recruit.findBackpackSlot(stack -> stack.getItem() instanceof BandageItem);
    }

    // ---------------------------------------------------------------- the job

    /** The soldier that's down, or null when it's only bandaging someone. */
    @Nullable
    private RecruitEntity wounded() {
        return patient instanceof RecruitEntity other && other.isDown() ? other : null;
    }

    @Override
    public boolean canContinueToUse() {
        if (patient == null || !patient.isAlive() || patient.level() != recruit.level()) return false;
        RecruitEntity wounded = wounded();
        if (wounded == null) return recruit.getTarget() == null && workTicks < TENDING_TICKS && !rescuing;
        if (!wounded.getWounds().needs(recruit)) return false;
        if (isDragging()) return true;
        if (!recruit.isMedic()) return recruit.getTarget() == null;
        // Nearly done is worth finishing, whatever is coming.
        return !isPressed() || wounded.getWounds().care() > 0.7F;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        bestDistance = Double.MAX_VALUE;
        stuckTicks = 0;
        repathTicks = 0;
        workTicks = 0;
        dragTicks = 0;
        dragTries = DRAG_TRIES;
        rescuing = wounded() != null;
        if (rescuing) {
            wounded().getWounds().claim(recruit);
            recruit.getChatter().shout(recruit.isMedic() ? RecruitChatter.Topic.MEDIC_COMING : RecruitChatter.Topic.RESCUE_COMING, wounded());
        }
    }

    @Override
    public void stop() {
        RecruitEntity wounded = wounded();
        if (wounded != null) {
            if (isDragging()) wounded.stopRiding();
            wounded.getWounds().release(recruit);
        }
        patient = null;
        recruit.setCrouching(false);
        recruit.setRunning(false);
        recruit.getNavigation().stop();
    }

    private boolean isDragging() {
        return patient != null && patient.getVehicle() == recruit;
    }

    @Override
    public void tick() {
        if (patient == null) return;
        RecruitEntity wounded = wounded();
        // Up already, thanks to someone else.
        if (wounded == null && rescuing) return;
        if (wounded != null) wounded.getWounds().claim(recruit);
        if (isDragging()) {
            drag(wounded);
            return;
        }
        if (patient != recruit) recruit.getLookControl().setLookAt(patient, 30.0F, 40.0F);
        double distance = patient.distanceTo(recruit);
        if (distance > REACH) {
            approach(distance, wounded != null);
            return;
        }
        recruit.getNavigation().stop();
        recruit.setRunning(false);
        stuckTicks = 0;
        if (wounded == null) {
            tend();
        } else if (dragTries == 0 || workTicks % 20 != 0 || !startDragging(wounded)) {
            treat(wounded);
        }
    }

    private void approach(double distance, boolean urgent) {
        recruit.setCrouching(false);
        if (distance < bestDistance - 0.5D) {
            bestDistance = distance;
            stuckTicks = 0;
        } else if (++stuckTicks > GIVE_UP_TICKS) {
            skip = patient.getUUID();
            skipUntil = recruit.tickCount + SKIP_TICKS;
            stop();
            return;
        }
        if (--repathTicks > 0) return;
        repathTicks = 10;
        double pace = urgent ? MovementHelper.chasePace(recruit, distance) : MovementHelper.errandPace(recruit, false);
        MovementHelper.moveTowards(recruit, patient.position(), pace);
    }

    // ---------------------------------------------------------------- getting it out of there

    /** Takes hold of the wounded soldier if this is no place to stay. Returns false if it's fine here. */
    private boolean startDragging(RecruitEntity wounded) {
        Vec3 threat = Wounds.threatNear(recruit, wounded.position(), DANGER_RANGE);
        boolean hazard = wounded.isInWater() || wounded.isInLava() || wounded.isOnFire();
        // It can't find its way anywhere mid-jump. That doesn't count as a try.
        if (threat == null && !hazard || !recruit.onGround() && !recruit.isInWater()) return false;
        dragTries--;
        Path path = wayOut(wounded, threat);
        if (path == null || !wounded.startRiding(recruit, true)) return false;
        recruit.getNavigation().moveTo(path, DRAG_PACE);
        dragTicks = 0;
        recruit.setCrouching(false);
        recruit.getChatter().shout(RecruitChatter.Topic.DRAGGING, wounded);
        return true;
    }

    /** A way to somewhere further from the enemy: to the commander if that's away from it, or just away. */
    @Nullable
    private Path wayOut(RecruitEntity wounded, @Nullable Vec3 threat) {
        if (threat == null) {
            Vec3 dry = LandRandomPos.getPos(recruit, 8, 5);
            return dry == null ? null : pathTo(dry);
        }
        double now = wounded.position().distanceTo(threat);
        Player owner = recruit.getOwner();
        if (owner != null && owner.distanceToSqr(wounded) < DRAG_AWAY * DRAG_AWAY * 2.0D
                && owner.position().distanceTo(threat) > now + 6.0D && !Wounds.isDangerous(recruit, owner.position(), DANGER_RANGE)) {
            Path path = pathTo(owner.position());
            if (path != null) return path;
        }
        Path best = null;
        double furthest = now + WORTH_DRAGGING;
        int spots = 0;
        for (int i = 0; i < LOOKS && spots < SPOTS; i++) {
            Vec3 spot = LandRandomPos.getPosAway(recruit, (int) DRAG_AWAY, 5, threat);
            if (spot == null || Math.abs(spot.y - recruit.getY()) > MAX_CLIMB || spot.distanceTo(threat) <= furthest) continue;
            spots++;
            Path path = pathTo(spot);
            if (path == null) continue;
            furthest = spot.distanceTo(threat);
            best = path;
        }
        return best;
    }

    /** The way to a spot, or null if it can't get there. */
    @Nullable
    private Path pathTo(Vec3 spot) {
        Path path = recruit.getNavigation().createPath(spot.x, spot.y, spot.z, 1);
        return path != null && path.canReach() ? path : null;
    }

    private void drag(@Nullable RecruitEntity wounded) {
        if (wounded == null) return;
        boolean arrived = recruit.getNavigation().isDone();
        // Well clear already: no need to go all the way.
        boolean clear = dragTicks > 20 && dragTicks % 10 == 0 && !wounded.isInWater()
                && !Wounds.isDangerous(recruit, wounded.position(), DANGER_RANGE + 3.0D);
        if (++dragTicks < DRAG_TICKS && !arrived && !clear) return;
        if (dragTicks > DRAG_STARTED) dragTries = 0;
        recruit.getNavigation().stop();
        wounded.stopRiding();
    }

    // ---------------------------------------------------------------- patching it up

    private void treat(RecruitEntity wounded) {
        recruit.setCrouching(true);
        boolean medic = recruit.isMedic();
        int slot = bandageSlot();
        if (workTicks == 0) recruit.getChatter().shout(RecruitChatter.Topic.PATCHING, wounded);
        work();
        float pace = medic ? Wounds.MEDIC_CARE * recruit.getSkills().medicPower() : Wounds.SOLDIER_CARE;
        if (!wounded.getWounds().treat(pace, medic, slot >= 0)) return;
        if (slot >= 0) recruit.getBackpack().removeItem(slot, 1);
        if (medic && bandageSlot() < 0 && recruit.tickCount >= remindAt) {
            remindAt = recruit.tickCount + BANDAGE_REMINDER;
            recruit.getChatter().queueReport(RecruitChatter.line(RecruitChatter.Topic.NO_BANDAGES, recruit.getRandom()), 4, null);
        }
        wounded.getWounds().savedBy(recruit);
        cooldown = 0;
        stop();
    }

    private void tend() {
        recruit.setCrouching(patient != recruit);
        work();
        if (workTicks < TENDING_TICKS) return;
        int slot = bandageSlot();
        if (slot < 0) return;
        recruit.getBackpack().removeItem(slot, 1);
        patient.heal(BandageItem.HEALING * recruit.getSkills().healingBonus());
        if (recruit.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + patient.getBbHeight() + 0.2D, patient.getZ(),
                    3, 0.3D, 0.2D, 0.3D, 0.0D);
        }
        if (patient != recruit) recruit.getChatter().event(RecruitChatter.Topic.HEAL);
        stop();
    }

    /** Busy hands, and the sound of cloth. */
    private void work() {
        if (workTicks % 12 == 0) recruit.swing(InteractionHand.MAIN_HAND);
        if (workTicks % 24 == 0) recruit.playSound(SoundEvents.WOOL_PLACE, 0.6F, 1.2F);
        workTicks++;
    }
}
