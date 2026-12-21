package com.villagerarmy.world;

import com.villagerarmy.VillagerArmy;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Remembers which blocks players have placed in each dimension, so recruits never dig into
 * something you built, even when it's made of dirt or sand. A block is forgotten once it's broken.
 * Saved with the world as {@code data/villagerarmy_placed_blocks.dat}.
 *
 * <p>Only blocks placed while the mod is installed are known; structures (villages and the like)
 * are protected separately.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class PlacedBlocks extends SavedData {
    private static final String NAME = VillagerArmy.MODID + "_placed_blocks";

    private final LongOpenHashSet positions = new LongOpenHashSet();

    /** The placed-block record for this level. */
    public static PlacedBlocks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(PlacedBlocks::load, PlacedBlocks::new, NAME);
    }

    /** Whether a player placed the block at this spot. */
    public boolean isPlaced(BlockPos pos) {
        return positions.contains(pos.asLong());
    }

    /** Records a block a player placed. */
    public void add(BlockPos pos) {
        if (positions.add(pos.asLong())) setDirty();
    }

    /** Forgets a block that was broken. */
    public void remove(BlockPos pos) {
        if (positions.remove(pos.asLong())) setDirty();
    }

    /** Records blocks placed by players. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof Player)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        PlacedBlocks placed = get(level);
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (BlockSnapshot snapshot : multi.getReplacedBlockSnapshots()) placed.add(snapshot.getPos());
        } else {
            placed.add(event.getPos());
        }
    }

    /** Forgets blocks that are broken. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        get(level).remove(event.getPos());
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLongArray("Positions", positions.toLongArray());
        return tag;
    }

    private static PlacedBlocks load(CompoundTag tag) {
        PlacedBlocks data = new PlacedBlocks();
        for (long pos : tag.getLongArray("Positions")) data.positions.add(pos);
        return data;
    }
}
