package com.villagerarmy.supply;

import com.villagerarmy.VillagerArmy;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Every depot in one dimension. Saved with the world as {@code data/villagerarmy_depots.dat}, so a
 * commander marks a chest once and the whole army knows it, soldiers hired later included.
 *
 * <p>A double chest counts as one depot, whichever half was marked.
 */
public final class DepotData extends SavedData {
    private static final String NAME = VillagerArmy.MODID + "_depots";

    private final Map<BlockPos, Depot> depots = new LinkedHashMap<>();

    /** The depots of this dimension. */
    public static DepotData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DepotData::load, DepotData::new, NAME);
    }

    /** The other half of a double chest, or null. */
    @Nullable
    public static BlockPos otherHalf(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        return pos.relative(ChestBlock.getConnectedDirection(state)).immutable();
    }

    /** The depot at a block, or null. Either half of a double chest will do. */
    @Nullable
    public Depot at(BlockGetter level, BlockPos pos) {
        Depot depot = depots.get(pos);
        if (depot != null) return depot;
        BlockPos other = otherHalf(level, pos);
        return other == null ? null : depots.get(other);
    }

    /** The depot marked at exactly this block, or null. */
    @Nullable
    Depot exactlyAt(BlockPos pos) {
        return depots.get(pos);
    }

    /** A commander's depots of one type, in the order they were marked. */
    public List<Depot> of(UUID owner, DepotType type) {
        return depots.values().stream().filter(d -> d.type() == type && d.owner().equals(owner)).toList();
    }

    /** All of a commander's depots here. */
    public List<Depot> of(UUID owner) {
        return depots.values().stream().filter(d -> d.owner().equals(owner)).toList();
    }

    /** Marks a block as a depot. Marking one again changes nothing. */
    public void mark(ServerLevel level, BlockPos pos, UUID owner, DepotType type) {
        Depot old = at(level, pos);
        if (old != null) {
            if (old.type() == type && old.owner().equals(owner)) return;
            unmark(level, old);
        }
        depots.put(pos.immutable(), new Depot(pos.immutable(), owner, type, false, Set.of()));
        changed(level, owner);
    }

    /** Forgets a depot. */
    public void unmark(ServerLevel level, Depot depot) {
        if (depots.remove(depot.pos()) != null) changed(level, depot.owner());
    }

    /** Moves a depot's mark to another block, the main one staying the main one. */
    void move(ServerLevel level, Depot depot, BlockPos to) {
        if (depots.remove(depot.pos()) == null) return;
        depots.put(to.immutable(), new Depot(to.immutable(), depot.owner(), depot.type(), depot.main(), depot.reservedFor()));
        changed(level, depot.owner());
    }

    /** Makes a depot the main one of its type, in place of any other, or an ordinary one again. */
    public void setMain(ServerLevel level, Depot depot, boolean main) {
        if (!depots.containsKey(depot.pos())) return;
        if (main) {
            for (Depot other : of(depot.owner(), depot.type())) {
                if (other.main()) depots.put(other.pos(), other.withMain(false));
            }
        }
        depots.put(depot.pos(), depot.withMain(main));
        changed(level, depot.owner());
    }

    /**
     * Keeps a depot for certain soldiers, in place of whoever had it before, or opens it to everyone if
     * there are none. They give up any chest assigned to them somewhere else.
     */
    public void reserve(ServerLevel level, Depot depot, Collection<UUID> soldiers) {
        if (!depots.containsKey(depot.pos())) return;
        for (Depot other : of(depot.owner())) {
            if (!other.pos().equals(depot.pos()) && !UpkeepChests.isSameStore(other, depot)) release(other, soldiers);
        }
        depots.put(depot.pos(), depot.withReservedFor(new HashSet<>(soldiers)));
        changed(level, depot.owner());
    }

    /** Takes soldiers off a depot's list. With nobody left on it, it's open to everyone again. */
    private boolean release(Depot depot, Collection<UUID> soldiers) {
        Set<UUID> left = new HashSet<>(depot.reservedFor());
        if (!left.removeAll(soldiers)) return false;
        depots.put(depot.pos(), depot.withReservedFor(left));
        return true;
    }

    /** Takes a soldier who died or was let go off every chest assigned to it. */
    public static void forget(MinecraftServer server, UUID owner, UUID soldier) {
        for (ServerLevel level : server.getAllLevels()) {
            DepotData data = get(level);
            boolean any = false;
            for (Depot depot : data.of(owner)) any |= data.release(depot, List.of(soldier));
            if (any) data.changed(level, owner);
        }
    }

    private void changed(ServerLevel level, UUID owner) {
        setDirty();
        DepotSync.send(level, owner);
    }

    /** Reads depots written by {@link #save}. */
    public static DepotData load(CompoundTag tag) {
        DepotData data = new DepotData();
        ListTag list = tag.getList("Depots", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("Owner")) continue;
            DepotType type;
            try {
                type = DepotType.valueOf(entry.getString("Type"));
            } catch (IllegalArgumentException e) {
                continue; // from a newer version
            }
            BlockPos pos = BlockPos.of(entry.getLong("Pos"));
            Set<UUID> reservedFor = new HashSet<>();
            for (Tag soldier : entry.getList("ReservedFor", Tag.TAG_INT_ARRAY)) reservedFor.add(NbtUtils.loadUUID(soldier));
            data.depots.put(pos, new Depot(pos, entry.getUUID("Owner"), type, entry.getBoolean("Main"), Set.copyOf(reservedFor)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Depot depot : depots.values()) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", depot.pos().asLong());
            entry.putUUID("Owner", depot.owner());
            entry.putString("Type", depot.type().name());
            entry.putBoolean("Main", depot.main());
            if (depot.isReserved()) {
                ListTag soldiers = new ListTag();
                depot.reservedFor().forEach(id -> soldiers.add(NbtUtils.createUUID(id)));
                entry.put("ReservedFor", soldiers);
            }
            list.add(entry);
        }
        tag.put("Depots", list);
        return tag;
    }
}
