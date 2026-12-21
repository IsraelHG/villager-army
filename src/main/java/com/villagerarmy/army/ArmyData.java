package com.villagerarmy.army;

import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.order.Formation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Per-player army data saved with the world: the chosen formation, the commander's own groups, and
 * the roster of who serves at which rank. The roster counts soldiers out in unloaded chunks too, so rank limits hold for the whole
 * army. Everything else about a recruit is saved on the recruit itself.
 */
public class ArmyData extends SavedData {
    private static final String FILE = "villagerarmy_armies";

    private final Map<UUID, Formation> formations = new HashMap<>();
    private final Map<UUID, Map<UUID, Rank>> rosters = new HashMap<>();
    /** Each commander's own groups, by id. Ids are never reused, so a soldier left in a deleted group is in none. */
    private final Map<UUID, TreeMap<Integer, String>> groups = new HashMap<>();
    private final Map<UUID, Integer> nextGroupId = new HashMap<>();

    public static final int MAX_GROUPS = 64;
    public static final int GROUP_NAME_LENGTH = 24;

    /** The army data for this server, stored with the overworld. */
    public static ArmyData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(ArmyData::load, ArmyData::new, FILE);
    }

    /** The formation this player last ordered. */
    public Formation getFormation(UUID player) {
        return formations.getOrDefault(player, Formation.NONE);
    }

    /** Remembers the formation this player ordered. */
    public void setFormation(UUID player, Formation formation) {
        formations.put(player, formation);
        setDirty();
    }

    // ---------------------------------------------------------------- groups

    /** A commander's groups, id to name, in the order they were made. */
    public Map<Integer, String> groups(UUID player) {
        TreeMap<Integer, String> mine = groups.get(player);
        return mine == null ? Map.of() : Collections.unmodifiableMap(mine);
    }

    /** The id of the group with this name (any case), or null. */
    @Nullable
    public Integer groupByName(UUID player, String name) {
        for (Map.Entry<Integer, String> entry : groups(player).entrySet()) {
            if (entry.getValue().equalsIgnoreCase(name.trim())) return entry.getKey();
        }
        return null;
    }

    /** Makes a group and returns its id, or -1 if the name is empty or taken, or there are too many. */
    public int createGroup(UUID player, String name) {
        if (name.isEmpty() || groupByName(player, name) != null || groups(player).size() >= MAX_GROUPS) return -1;
        int id = nextGroupId.getOrDefault(player, 1);
        nextGroupId.put(player, id + 1);
        groups.computeIfAbsent(player, p -> new TreeMap<>()).put(id, name);
        setDirty();
        return id;
    }

    /**
     * Renames one of a player's groups. Returns false if the group doesn't exist or the name is
     * taken.
     */
    public boolean renameGroup(UUID player, int id, String name) {
        TreeMap<Integer, String> mine = groups.get(player);
        if (mine == null || !mine.containsKey(id) || name.isEmpty()) return false;
        Integer taken = groupByName(player, name);
        if (taken != null && taken != id) return false;
        mine.put(id, name);
        setDirty();
        return true;
    }

    /** Deletes one of a player's groups. Returns false if it didn't exist. */
    public boolean deleteGroup(UUID player, int id) {
        TreeMap<Integer, String> mine = groups.get(player);
        if (mine == null || mine.remove(id) == null) return false;
        setDirty();
        return true;
    }

    // ---------------------------------------------------------------- the roster

    /** Adds a soldier to its commander's roster, or updates its rank there. */
    public void enlist(UUID player, UUID recruit, Rank rank) {
        Rank old = rosters.computeIfAbsent(player, p -> new HashMap<>()).put(recruit, rank);
        if (old != rank) setDirty();
    }

    /** Takes a soldier off the roster: it died or was dismissed. */
    public void discharge(UUID player, UUID recruit) {
        Map<UUID, Rank> roster = rosters.get(player);
        if (roster != null && roster.remove(recruit) != null) setDirty();
    }

    /** How many soldiers this player has hired, wherever they are. */
    public int armySize(UUID player) {
        Map<UUID, Rank> roster = rosters.get(player);
        return roster == null ? 0 : roster.size();
    }

    /** How many of the player's soldiers hold this rank. */
    public int count(UUID player, Rank rank) {
        Map<UUID, Rank> roster = rosters.get(player);
        if (roster == null) return 0;
        int count = 0;
        for (Rank held : roster.values()) {
            if (held == rank) count++;
        }
        return count;
    }

    /** Whether the army has a free slot at this rank. */
    public boolean hasSlot(UUID player, Rank rank) {
        return !rank.isLimited() || count(player, rank) < rank.slots(armySize(player));
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        formations.forEach((id, formation) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", id);
            entry.putInt("Formation", formation.ordinal());
            list.add(entry);
        });
        tag.put("Armies", list);

        ListTag rosterList = new ListTag();
        rosters.forEach((player, roster) -> roster.forEach((recruit, rank) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", player);
            entry.putUUID("Recruit", recruit);
            entry.putInt("Rank", rank.ordinal());
            rosterList.add(entry);
        }));
        tag.put("Roster", rosterList);

        ListTag groupList = new ListTag();
        groups.forEach((player, mine) -> mine.forEach((id, name) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", player);
            entry.putInt("Id", id);
            entry.putString("Name", name);
            groupList.add(entry);
        }));
        tag.put("Groups", groupList);
        ListTag nextList = new ListTag();
        nextGroupId.forEach((player, next) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", player);
            entry.putInt("Next", next);
            nextList.add(entry);
        });
        tag.put("NextGroup", nextList);
        return tag;
    }

    private static ArmyData load(CompoundTag tag) {
        ArmyData data = new ArmyData();
        ListTag list = tag.getList("Armies", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            data.formations.put(entry.getUUID("Player"), Formation.byId(entry.getInt("Formation")));
        }
        ListTag rosterList = tag.getList("Roster", Tag.TAG_COMPOUND);
        for (int i = 0; i < rosterList.size(); i++) {
            CompoundTag entry = rosterList.getCompound(i);
            data.rosters.computeIfAbsent(entry.getUUID("Player"), p -> new HashMap<>())
                    .put(entry.getUUID("Recruit"), Rank.byId(entry.getInt("Rank")));
        }
        ListTag groupList = tag.getList("Groups", Tag.TAG_COMPOUND);
        for (int i = 0; i < groupList.size(); i++) {
            CompoundTag entry = groupList.getCompound(i);
            data.groups.computeIfAbsent(entry.getUUID("Player"), p -> new TreeMap<>())
                    .put(entry.getInt("Id"), entry.getString("Name"));
        }
        ListTag nextList = tag.getList("NextGroup", Tag.TAG_COMPOUND);
        for (int i = 0; i < nextList.size(); i++) {
            CompoundTag entry = nextList.getCompound(i);
            data.nextGroupId.put(entry.getUUID("Player"), entry.getInt("Next"));
        }
        return data;
    }
}
