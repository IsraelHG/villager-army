package com.villagerarmy.entity;

import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Looks after whoever a soldier was ordered to protect: any living thing, whichever mod it's from.
 *
 * <ul>
 *   <li>A threat is anything that hurt the ward, is after it, or is hostile and getting close, so
 *       guards act before the first hit.</li>
 *   <li>When the ward is out of reach (in unloaded chunks, another dimension, logged off), they wait
 *       where they last saw it.</li>
 *   <li>When it's dead or gone for good, they go back to following their commander. A player comes
 *       back, so they wait for one.</li>
 * </ul>
 */
public final class WardGuard {
    /** Something hostile this close to the ward is dealt with, whatever it's doing. */
    private static final double DANGER_RANGE = 12.0D;
    /** Something that's after the ward is dealt with from further off. */
    private static final double HUNTER_RANGE = 24.0D;
    /** How long a hit on the ward counts. */
    private static final int RECENT_TICKS = 100;
    /** Ticks without a sign of the ward before the commander hears about it. */
    private static final int MISSING_TICKS = 200;
    /** The ward counts as standing still after this long within a few blocks. */
    private static final int IDLE_TICKS = 60;
    private static final double IDLE_RANGE = 3.0D;
    /** Ticks between calls to {@link #tick()}. */
    static final int INTERVAL = 10;

    private final RecruitEntity soldier;
    @Nullable private LivingEntity ward;
    @Nullable private Vec3 lastSeen;
    @Nullable private Vec3 idleAt;
    private int idleTicks;
    private int missingTicks;

    WardGuard(RecruitEntity soldier) {
        this.soldier = soldier;
    }

    /** Starts over with a new ward. */
    void start(LivingEntity newWard) {
        ward = newWard;
        lastSeen = newWard.position();
        idleAt = null;
        idleTicks = 0;
        missingTicks = 0;
        soldier.setWardName(newWard.getDisplayName());
        keep();
    }

    /** Whoever the soldier is protecting, if it's around and alive. */
    @Nullable
    public LivingEntity ward() {
        return soldier.getMode() == MovementMode.PROTECT ? soldier.getProtectTarget() : null;
    }

    /** Where the ward is, or was last seen. */
    @Nullable
    public Vec3 position() {
        LivingEntity current = ward();
        return current != null ? current.position() : lastSeen;
    }

    /** True once the ward has stayed about where it is for a few seconds. */
    public boolean isWardIdle() {
        return idleTicks >= IDLE_TICKS;
    }

    /** Called every {@link #INTERVAL} ticks on the server. */
    public void tick() {
        if (soldier.getMode() != MovementMode.PROTECT) {
            ward = null;
            lastSeen = null;
            soldier.setWardName(null);
            return;
        }
        LivingEntity current = soldier.getProtectTarget();
        if (current != null) {
            ward = current;
            lastSeen = current.position();
            missingTicks = 0;
            soldier.setWardName(current.getDisplayName());
            if (idleAt == null || idleAt.distanceToSqr(lastSeen) > IDLE_RANGE * IDLE_RANGE) {
                idleAt = lastSeen;
                idleTicks = 0;
            } else {
                idleTicks += INTERVAL;
            }
            keep();
            return;
        }
        if (soldier.getOrders().protectTarget() == null || isGone()) {
            tellOwner("message.villagerarmy.ward.gone");
            soldier.setMode(MovementMode.FOLLOW);
            return;
        }
        keep();
        missingTicks += INTERVAL;
        if (missingTicks == MISSING_TICKS) tellOwner("message.villagerarmy.ward.missing");
    }

    private boolean isGone() {
        if (ward == null || ward instanceof Player) return false;
        return ward.isDeadOrDying() || ward.getRemovalReason() != null && ward.getRemovalReason().shouldDestroy();
    }

    private void keep() {
        UUID owner = soldier.getOwnerUUID();
        UUID id = soldier.getOrders().protectTarget();
        if (owner != null && id != null) Wards.keep(owner, id, soldier.level().getGameTime());
    }

    private void tellOwner(String key) {
        Player owner = soldier.getOwner();
        UUID id = soldier.getOrders().protectTarget();
        Component name = soldier.getWardName();
        if (owner == null || id == null || name == null) return;
        if (!Wards.mayTell(owner.getUUID(), id, soldier.level().getGameTime())) return;
        owner.sendSystemMessage(Component.translatable(key, name,
                lastSeen == null ? "?" : BlockPos.containing(lastSeen).toShortString()).withStyle(ChatFormatting.YELLOW));
    }

    // ---------------------------------------------------------------- danger

    /** What the ward most needs protecting from right now, or null. */
    @Nullable
    public LivingEntity threat() {
        LivingEntity current = ward();
        if (current == null) return null;
        LivingEntity attacker = current.getLastHurtByMob();
        if (attacker != null && isRecent(current, current.getLastHurtByMobTimestamp()) && mayFight(attacker)) return attacker;

        Mob worst = null;
        boolean worstHunts = false;
        double nearest = Double.MAX_VALUE;
        for (Mob mob : current.level().getEntitiesOfClass(Mob.class, current.getBoundingBox().inflate(HUNTER_RANGE), this::mayFight)) {
            boolean hunts = mob.getTarget() == current;
            double distance = mob.distanceToSqr(current);
            if (!hunts && !isDangerous(mob, current, distance)) continue;
            if (worst != null && (worstHunts && !hunts || worstHunts == hunts && distance >= nearest)) continue;
            worst = mob;
            worstHunts = hunts;
            nearest = distance;
        }
        if (worst != null) return worst;

        // Lend a hand in a fight the ward picked itself, but not with its livestock.
        LivingEntity victim = current.getLastHurtMob();
        if (victim == null || !isRecent(current, current.getLastHurtMobTimestamp()) || !mayFight(victim)) return null;
        return victim instanceof Enemy || victim instanceof Player && soldier.getStance().atLeast(Stance.AGGRESSIVE) ? victim : null;
    }

    /** Hostile and close to the ward, without a wall or a cave roof in between. */
    private boolean isDangerous(Mob mob, LivingEntity current, double distanceSqr) {
        if (distanceSqr > DANGER_RANGE * DANGER_RANGE || !soldier.isThreat(mob)) return false;
        // A creeper that isn't after the ward is best left to archers.
        if (mob instanceof Creeper && !soldier.isHoldingRangedWeapon()) return false;
        return current.hasLineOfSight(mob);
    }

    private boolean mayFight(LivingEntity other) {
        return other.isAlive() && other != soldier && soldier.canAttack(other) && soldier.isWithinLeash(other.position());
    }

    private static boolean isRecent(LivingEntity current, int timestamp) {
        return current.tickCount - timestamp < RECENT_TICKS;
    }

    // ---------------------------------------------------------------- saving

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (lastSeen != null) {
            tag.putDouble("X", lastSeen.x);
            tag.putDouble("Y", lastSeen.y);
            tag.putDouble("Z", lastSeen.z);
        }
        Component name = soldier.getWardName();
        if (name != null) tag.putString("Name", Component.Serializer.toJson(name));
        return tag;
    }

    void load(CompoundTag tag) {
        lastSeen = tag.contains("X") ? new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")) : null;
        soldier.setWardName(tag.contains("Name") ? Component.Serializer.fromJson(tag.getString("Name")) : null);
    }
}
