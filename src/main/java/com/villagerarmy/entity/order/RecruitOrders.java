package com.villagerarmy.entity.order;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Standing orders a recruit remembers between ticks and saves: positions, toggles and targets set
 * by its commander. Movement mode, stance and group are synced to clients by the entity itself.
 */
public class RecruitOrders {
    @Nullable private BlockPos holdPos;
    @Nullable private BlockPos lastHoldPos;
    @Nullable private BlockPos anchor;
    @Nullable private BlockPos patrolCenter;
    @Nullable private UUID protectTarget;
    @Nullable private BlockPos strategicFirePos;
    @Nullable private BlockPos upkeepPos;
    @Nullable private BlockPos restPos;
    @Nullable private UUID lastMount;
    private float holdYaw;
    private boolean fireAtWill = true;
    private boolean shieldsUp;
    private boolean roamWhenIdle = true;
    private boolean mountOrdered;
    /** An Attack order on an area: cleared first, until it's empty or the order runs out. Not saved. */
    @Nullable private BlockPos attackArea;
    private long attackAreaUntil;

    /** The area to clear, if the order is still standing at {@code gameTime}. */
    @Nullable
    public BlockPos attackArea(long gameTime) {
        if (attackArea != null && gameTime > attackAreaUntil) attackArea = null;
        return attackArea;
    }

    /** Sets the center of an area attack and the game time it lasts until; null clears it. */
    public void setAttackArea(@Nullable BlockPos pos, long until) {
        attackArea = pos == null ? null : pos.immutable();
        attackAreaUntil = until;
    }

    /** Whether the recruit was ordered to mount. */
    public boolean mountOrdered() { return mountOrdered; }
    /** Sets whether the recruit should mount. */
    public void setMountOrdered(boolean value) { mountOrdered = value; }

    @Nullable public BlockPos holdPos() { return holdPos; }

    /** Sets the post to hold and the way to face there; null clears it. */
    public void setHoldPos(@Nullable BlockPos pos, float yaw) {
        if (holdPos != null && pos != null && !holdPos.equals(pos)) lastHoldPos = holdPos;
        holdPos = pos == null ? null : pos.immutable();
        holdYaw = yaw;
    }

    /** Moves the post to where the recruit actually ended up, when the ordered spot can't be reached. */
    public void settleHoldPos(BlockPos pos) {
        holdPos = pos.immutable();
    }

    /** The way the recruit faces at its post. */
    @Nullable public BlockPos lastHoldPos() { return lastHoldPos; }
    public float holdYaw() { return holdYaw; }

    /** Sets the spot the recruit stays near when told to wander; null clears it. */
    @Nullable public BlockPos anchor() { return anchor; }
    public void setAnchor(@Nullable BlockPos pos) { anchor = pos == null ? null : pos.immutable(); }

    /** Sets the center of the patrol loop; null clears it. */
    @Nullable public BlockPos patrolCenter() { return patrolCenter; }
    public void setPatrolCenter(@Nullable BlockPos pos) { patrolCenter = pos == null ? null : pos.immutable(); }

    /** Sets the entity to protect; null clears it. */
    @Nullable public UUID protectTarget() { return protectTarget; }
    public void setProtectTarget(@Nullable UUID id) { protectTarget = id; }

    /** Sets the spot archers fire at on Strategic fire; null clears it. */
    @Nullable public BlockPos strategicFirePos() { return strategicFirePos; }
    public void setStrategicFirePos(@Nullable BlockPos pos) { strategicFirePos = pos == null ? null : pos.immutable(); }

    /** Sets the upkeep chest; null clears it. */
    @Nullable public BlockPos upkeepPos() { return upkeepPos; }
    public void setUpkeepPos(@Nullable BlockPos pos) { upkeepPos = pos == null ? null : pos.immutable(); }

    /** Sets the rest area; null clears it. */
    @Nullable public BlockPos restPos() { return restPos; }
    public void setRestPos(@Nullable BlockPos pos) { restPos = pos == null ? null : pos.immutable(); }

    /** Remembers the horse last ridden, for Back to mount. */
    @Nullable public UUID lastMount() { return lastMount; }
    public void setLastMount(@Nullable UUID id) { lastMount = id; }

    /** Whether archers may shoot on their own (false after Hold fire). */
    public boolean fireAtWill() { return fireAtWill; }
    /** Sets Fire at will or Hold fire. */
    public void setFireAtWill(boolean value) { fireAtWill = value; }

    /** Whether the recruit keeps its shield raised. */
    public boolean shieldsUp() { return shieldsUp; }
    /** Sets Shields up or Shields down. */
    public void setShieldsUp(boolean value) { shieldsUp = value; }

    /** Whether the recruit wanders near the owner when it stands still. */
    public boolean roamWhenIdle() { return roamWhenIdle; }
    /** Turns Roam when idle on or off. */
    public void setRoamWhenIdle(boolean value) { roamWhenIdle = value; }

    /** Writes every order to a tag, for saving with the recruit. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        putPos(tag, "HoldPos", holdPos);
        putPos(tag, "LastHoldPos", lastHoldPos);
        putPos(tag, "Anchor", anchor);
        putPos(tag, "PatrolCenter", patrolCenter);
        putPos(tag, "StrategicFire", strategicFirePos);
        putPos(tag, "Upkeep", upkeepPos);
        putPos(tag, "Rest", restPos);
        if (protectTarget != null) tag.putUUID("Protect", protectTarget);
        if (lastMount != null) tag.putUUID("LastMount", lastMount);
        tag.putFloat("HoldYaw", holdYaw);
        tag.putBoolean("FireAtWill", fireAtWill);
        tag.putBoolean("ShieldsUp", shieldsUp);
        tag.putBoolean("RoamWhenIdle", roamWhenIdle);
        tag.putBoolean("MountOrdered", mountOrdered);
        return tag;
    }

    /** Reads orders written by {@link #save()}. */
    public void load(CompoundTag tag) {
        holdPos = getPos(tag, "HoldPos");
        lastHoldPos = getPos(tag, "LastHoldPos");
        anchor = getPos(tag, "Anchor");
        patrolCenter = getPos(tag, "PatrolCenter");
        strategicFirePos = getPos(tag, "StrategicFire");
        upkeepPos = getPos(tag, "Upkeep");
        restPos = getPos(tag, "Rest");
        protectTarget = tag.hasUUID("Protect") ? tag.getUUID("Protect") : null;
        lastMount = tag.hasUUID("LastMount") ? tag.getUUID("LastMount") : null;
        holdYaw = tag.getFloat("HoldYaw");
        fireAtWill = !tag.contains("FireAtWill") || tag.getBoolean("FireAtWill");
        shieldsUp = tag.getBoolean("ShieldsUp");
        roamWhenIdle = !tag.contains("RoamWhenIdle") || tag.getBoolean("RoamWhenIdle");
        mountOrdered = tag.getBoolean("MountOrdered");
    }

    private static void putPos(CompoundTag tag, String key, @Nullable BlockPos pos) {
        if (pos != null) tag.put(key, NbtUtils.writeBlockPos(pos));
    }

    @Nullable
    private static BlockPos getPos(CompoundTag tag, String key) {
        return tag.contains(key) ? NbtUtils.readBlockPos(tag.getCompound(key)) : null;
    }
}
