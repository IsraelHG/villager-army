package com.villagerarmy.supply;

import com.villagerarmy.block.ArmoryBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Opens and closes chests, barrels and armories for soldiers, lid and sound included. */
public final class Lids {
    private Lids() {}

    /** Opens or closes whatever is at {@code pos}; does nothing for blocks without a lid. */
    public static void setOpen(ServerLevel level, BlockPos pos, boolean open) {
        BlockState state = level.getBlockState(pos);
        SoundEvent sound;
        if (state.getBlock() instanceof ChestBlock) {
            level.blockEvent(pos, state.getBlock(), 1, open ? 1 : 0);
            sound = open ? SoundEvents.CHEST_OPEN : SoundEvents.CHEST_CLOSE;
        } else if (state.getBlock() instanceof BarrelBlock && state.hasProperty(BarrelBlock.OPEN)) {
            level.setBlock(pos, state.setValue(BarrelBlock.OPEN, open), 3);
            sound = open ? SoundEvents.BARREL_OPEN : SoundEvents.BARREL_CLOSE;
        } else if (state.getBlock() instanceof ArmoryBlock) {
            sound = open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE;
        } else {
            return;
        }
        Vec3 c = Vec3.atCenterOf(pos);
        level.playSound(null, c.x, c.y, c.z, sound, SoundSource.BLOCKS, 0.5F, 0.9F + level.random.nextFloat() * 0.1F);
    }
}
