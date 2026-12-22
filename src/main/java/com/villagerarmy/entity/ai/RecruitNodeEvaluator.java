package com.villagerarmy.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Plans routes the way a soldier sees the ground: like any villager, plus a closed wooden fence gate is
 * a way through (it gets opened, like a door) instead of a wall.
 */
public class RecruitNodeEvaluator extends WalkNodeEvaluator {
    @Override
    public BlockPathTypes getBlockPathType(BlockGetter level, int x, int y, int z) {
        BlockPathTypes type = super.getBlockPathType(level, x, y, z);
        if (type == BlockPathTypes.FENCE && canOpenDoors() && isClosedGate(level.getBlockState(new BlockPos(x, y, z)))) {
            return BlockPathTypes.DOOR_WOOD_CLOSED;
        }
        return type;
    }

    /** A closed gate a soldier can open by hand. */
    public static boolean isClosedGate(BlockState state) {
        return state.getBlock() instanceof FenceGateBlock && state.is(BlockTags.FENCE_GATES) && !state.getValue(FenceGateBlock.OPEN);
    }

    /** A wooden door or fence gate, open or shut: somewhere to slow down and go through one at a time. */
    public static boolean isDoorway(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock;
    }

    /** A closed door or gate a soldier can open. */
    public static boolean isClosedOpenable(BlockState state) {
        if (state.getBlock() instanceof DoorBlock) return DoorBlock.isWoodenDoor(state) && !state.getValue(DoorBlock.OPEN);
        return isClosedGate(state);
    }
}
