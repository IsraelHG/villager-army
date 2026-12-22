package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.EnumSet;

/**
 * Opens wooden doors and fence gates the way a person would: a step before reaching them, not by
 * walking into them first. Once it has stepped through and moved on, on whichever side, the soldier
 * shuts what it opened, but not in the face of a comrade or player close behind, and never one that
 * was already standing open.
 *
 * <p>Takes no movement or look control, so it runs alongside whatever the soldier is doing.
 */
public class RecruitDoorGoal extends Goal {
    /** How close, in blocks, a doorway on the route gets opened. */
    private static final double OPEN_DISTANCE = 2.2D;
    /** Anyone this close to the doorway keeps it open. */
    private static final double KEEP_OPEN_DISTANCE = 2.0D;
    /** Moved on this far from the doorway, it counts as gone through and away. */
    private static final double AWAY_DISTANCE = 1.6D;
    /** Longest it looks after one doorway. */
    private static final int MAX_TICKS = 600;

    private final RecruitEntity recruit;
    @Nullable private BlockPos doorway;
    private boolean openedIt;
    private boolean reached;
    private int ticks;

    /** Creates the goal for one soldier. */
    public RecruitDoorGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        setFlags(EnumSet.noneOf(Goal.Flag.class));
    }

    @Override
    public boolean canUse() {
        doorway = closedDoorwayAhead();
        return doorway != null;
    }

    @Override
    public boolean canContinueToUse() {
        return doorway != null && ticks < MAX_TICKS;
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        ticks = 0;
        reached = false;
        openedIt = setOpen(recruit.level(), doorway, true, recruit);
    }

    @Override
    public void tick() {
        // Goals are only checked every other tick, so this can run once more after it let the doorway go.
        if (doorway == null) return;
        ticks++;
        Level level = recruit.level();
        BlockState state = level.getBlockState(doorway);
        if (!RecruitNodeEvaluator.isDoorway(state)) {
            doorway = null;
            return;
        }
        double distance = distanceTo(doorway);
        if (distance < 1.0D) reached = true;
        if (!reached) {
            // Someone shut it again before we got there: open it once more.
            if (RecruitNodeEvaluator.isClosedOpenable(state) && distance < OPEN_DISTANCE + 0.5D) {
                openedIt |= setOpen(level, doorway, true, recruit);
            }
            if (distance > OPEN_DISTANCE + 3.0D) leave(); // went another way
            return;
        }
        if (distance > AWAY_DISTANCE) leave();
    }

    /** Done with the doorway: shut it if this soldier opened it and nobody else is about to use it. */
    private void leave() {
        if (openedIt) {
            if (someoneNear(Vec3.atBottomCenterOf(doorway))) return; // hold it for them
            setOpen(recruit.level(), doorway, false, recruit);
        }
        doorway = null;
    }

    private double distanceTo(BlockPos pos) {
        return Math.sqrt(recruit.position().subtract(Vec3.atBottomCenterOf(pos)).horizontalDistanceSqr());
    }

    @Override
    public void stop() {
        if (doorway != null && openedIt && distanceTo(doorway) > AWAY_DISTANCE && !someoneNear(Vec3.atBottomCenterOf(doorway))) {
            setOpen(recruit.level(), doorway, false, recruit);
        }
        doorway = null;
        openedIt = false;
    }

    /** A comrade or player close by, or a comrade whose route goes through this doorway. */
    private boolean someoneNear(Vec3 centre) {
        double reach = KEEP_OPEN_DISTANCE;
        for (LivingEntity other : recruit.level().getEntitiesOfClass(LivingEntity.class,
                recruit.getBoundingBox().inflate(8.0D), e -> e != recruit && e.isAlive())) {
            boolean friend = other instanceof Player || other instanceof RecruitEntity;
            if (!friend) continue;
            if (Math.sqrt(other.position().subtract(centre).horizontalDistanceSqr()) < reach) return true;
            if (other instanceof RecruitEntity comrade && routeGoesThrough(comrade, doorway)) return true;
        }
        return false;
    }

    private static boolean routeGoesThrough(RecruitEntity soldier, BlockPos doorway) {
        Path path = soldier.getNavigation().getPath();
        if (path == null || path.isDone()) return false;
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount() && i <= path.getNextNodeIndex() + 6; i++) {
            if (path.getNode(i).asBlockPos().equals(doorway)) return true;
        }
        return false;
    }

    /** The first closed door or gate on the route within reach, or null. */
    @Nullable
    private BlockPos closedDoorwayAhead() {
        if (recruit.isPassenger() || !(recruit.getNavigation() instanceof RecruitNavigation nav) || !nav.canOpenDoors()) return null;
        Path path = nav.getPath();
        if (path == null || path.isDone()) return null;
        int first = Math.max(0, path.getNextNodeIndex() - 1);
        for (int i = first; i < path.getNodeCount() && i <= path.getNextNodeIndex() + 3; i++) {
            Node node = path.getNode(i);
            BlockPos pos = node.asBlockPos();
            if (Vec3.atBottomCenterOf(pos).distanceToSqr(recruit.getX(), node.y, recruit.getZ()) > OPEN_DISTANCE * OPEN_DISTANCE) continue;
            if (RecruitNodeEvaluator.isClosedOpenable(recruit.level().getBlockState(pos))) return pos;
        }
        return null;
    }

    /**
     * Opens or shuts a wooden door or fence gate, with its sound. A gate swings away from whoever opens
     * it, as it does for a player. Returns true if it changed.
     */
    public static boolean setOpen(Level level, BlockPos pos, boolean open, LivingEntity by) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock door) {
            if (!DoorBlock.isWoodenDoor(state) || state.getValue(DoorBlock.OPEN) == open) return false;
            door.setOpen(by, level, state, pos, open);
            return true;
        }
        if (state.getBlock() instanceof FenceGateBlock) {
            if (state.getValue(FenceGateBlock.OPEN) == open) return false;
            BlockState next = state.setValue(FenceGateBlock.OPEN, open);
            if (open) {
                Direction facing = Direction.fromYRot(by.getYRot());
                if (state.getValue(FenceGateBlock.FACING) == facing.getOpposite()) next = next.setValue(FenceGateBlock.FACING, facing);
            }
            level.setBlock(pos, next, 10);
            level.playSound(null, pos, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS,
                    1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
            level.gameEvent(by, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
            return true;
        }
        return false;
    }
}
