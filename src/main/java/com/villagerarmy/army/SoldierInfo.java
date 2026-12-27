package com.villagerarmy.army;

import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.entity.trait.RecruitStats;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * One line of the army list: everything worth comparing between soldiers, small enough to send for a whole
 * army a few times a second. A soldier who isn't loaded has the state {@link State#AWAY} and what was true
 * when it was last seen (see {@link ArmyRoster}).
 *
 * @param entityId  the soldier's entity id if it's in the player's dimension, otherwise -1
 * @param classId   its class, or empty
 * @param needs     {@link SoldierNeed} bits
 * @param stats     packed {@link RecruitStats}
 * @param training  packed {@link Training}
 * @param gear      what it holds and wears, in {@link ArmyRoster#GEAR_SLOTS} order; empty when it's away
 */
public record SoldierInfo(UUID id, int entityId, Rank rank, String name, String classId, int unitType, State state, int needs,
                          Vitals vitals, Supplies supplies, Career career, Service service, Place place, int stats, int training,
                          List<Gear> gear) {
    private static final int TEXT_LENGTH = 128;
    private static final int MAX_GEAR = 8;

    /** What it's doing, before its orders come into it. */
    public enum State { READY, FIGHTING, WOUNDED, RESTING, AWAY }

    /** Health, food and how hard it hits. */
    public record Vitals(int level, float xp, float health, float maxHealth, int food, float armor, float damage,
                         float attackSpeed, float knockbackResistance) {}

    /** What's in its pack. */
    public record Supplies(int meals, int arrows, int bandages, int freeSlots) {}

    /** Its record so far, and the rank it's working toward (null at the top). */
    public record Career(int merit, @Nullable Rank next, int days, int battles, int kills) {}

    /** Its orders, group and unit. {@code under} is how many soldiers it leads. */
    public record Service(MovementMode mode, Stance stance, int group, String leader, int under) {}

    /** Where it is, or was. {@code distance} is -1 in another dimension; {@code seen} is the game time it was last seen. */
    public record Place(String dimension, BlockPos pos, int distance, long seen) {
        /** Whether anyone knows. */
        public boolean isKnown() {
            return !dimension.isEmpty();
        }
    }

    /** One item, without its data: enough for an icon and a durability bar. {@code durability} is a percentage. */
    public record Gear(Item item, int durability) {}

    public boolean isAway() {
        return state == State.AWAY;
    }

    /** The kind of soldier it is by its weapons. */
    public UnitType type() {
        UnitType type = UnitType.byId(unitType);
        return type == null ? UnitType.INFANTRY : type;
    }

    /** Its trait and grades. */
    public RecruitStats grades() {
        return RecruitStats.unpack(stats);
    }

    /** Its specialties and skills. */
    public Training skills() {
        return new Training(training);
    }

    /** "SGT Harold". */
    public String title() {
        return name.isEmpty() ? rank.abbreviation() : rank.abbreviation() + " " + name;
    }

    /** The name of its class. */
    public Component className() {
        ResourceLocation id = classId.isEmpty() ? null : ResourceLocation.tryParse(classId);
        return id == null ? Component.translatable("entity.villagerarmy.recruit")
                : Component.translatable("recruit_class." + id.getNamespace() + "." + id.getPath());
    }

    /** The gear with the least durability left, as a percentage. */
    public int worstDurability() {
        int worst = 100;
        for (Gear piece : gear) worst = Math.min(worst, piece.durability);
        return worst;
    }

    // ---------------------------------------------------------------- network

    /** Writes the line for a packet. */
    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeVarInt(entityId + 1);
        buf.writeEnum(rank);
        buf.writeUtf(clip(name), TEXT_LENGTH);
        buf.writeUtf(clip(classId), TEXT_LENGTH);
        buf.writeVarInt(unitType);
        buf.writeEnum(state);
        buf.writeVarInt(needs);
        buf.writeVarInt(vitals.level);
        buf.writeFloat(vitals.xp);
        buf.writeFloat(vitals.health);
        buf.writeFloat(vitals.maxHealth);
        buf.writeVarInt(vitals.food);
        buf.writeFloat(vitals.armor);
        buf.writeFloat(vitals.damage);
        buf.writeFloat(vitals.attackSpeed);
        buf.writeFloat(vitals.knockbackResistance);
        buf.writeVarInt(supplies.meals);
        buf.writeVarInt(supplies.arrows);
        buf.writeVarInt(supplies.bandages);
        buf.writeVarInt(supplies.freeSlots);
        buf.writeVarInt(career.merit);
        buf.writeVarInt(career.next == null ? 0 : career.next.ordinal() + 1);
        buf.writeVarInt(career.days);
        buf.writeVarInt(career.battles);
        buf.writeVarInt(career.kills);
        buf.writeEnum(service.mode);
        buf.writeEnum(service.stance);
        buf.writeVarInt(service.group);
        buf.writeUtf(clip(service.leader), TEXT_LENGTH);
        buf.writeVarInt(service.under);
        buf.writeUtf(clip(place.dimension), TEXT_LENGTH);
        buf.writeBlockPos(place.pos);
        buf.writeVarInt(place.distance + 1);
        buf.writeVarLong(Math.max(0L, place.seen));
        buf.writeInt(stats);
        buf.writeInt(training);
        buf.writeVarInt(gear.size());
        for (Gear piece : gear) {
            buf.writeVarInt(Item.getId(piece.item));
            buf.writeByte(piece.durability);
        }
    }

    /** Reads what {@link #write} wrote. */
    public static SoldierInfo read(FriendlyByteBuf buf) {
        // Arguments are read in the order they're written.
        return new SoldierInfo(buf.readUUID(), buf.readVarInt() - 1, buf.readEnum(Rank.class), buf.readUtf(TEXT_LENGTH),
                buf.readUtf(TEXT_LENGTH), buf.readVarInt(), buf.readEnum(State.class), buf.readVarInt(),
                new Vitals(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readVarInt(), buf.readFloat(),
                        buf.readFloat(), buf.readFloat(), buf.readFloat()),
                new Supplies(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()),
                new Career(buf.readVarInt(), rankOrNull(buf.readVarInt()), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()),
                new Service(buf.readEnum(MovementMode.class), buf.readEnum(Stance.class), buf.readVarInt(),
                        buf.readUtf(TEXT_LENGTH), buf.readVarInt()),
                new Place(buf.readUtf(TEXT_LENGTH), buf.readBlockPos(), buf.readVarInt() - 1, buf.readVarLong()),
                buf.readInt(), buf.readInt(), readGear(buf));
    }

    private static List<Gear> readGear(FriendlyByteBuf buf) {
        Gear[] gear = new Gear[Math.min(buf.readVarInt(), MAX_GEAR)];
        for (int i = 0; i < gear.length; i++) gear[i] = new Gear(Item.byId(buf.readVarInt()), buf.readByte());
        return List.of(gear);
    }

    @Nullable
    private static Rank rankOrNull(int id) {
        return id <= 0 ? null : Rank.byId(id - 1);
    }

    /** A name tag can be long; the screen has no room for that anyway. */
    private static String clip(String text) {
        return text.length() > TEXT_LENGTH ? text.substring(0, TEXT_LENGTH) : text;
    }

    // ---------------------------------------------------------------- saving

    /** What to remember about a soldier while it's away. Its gear and orders are looked at again when it's back. */
    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("Recruit", id);
        tag.putInt("Rank", rank.ordinal());
        tag.putString("Name", name);
        tag.putString("Class", classId);
        tag.putInt("Type", unitType);
        tag.putInt("Level", vitals.level);
        tag.putFloat("Xp", vitals.xp);
        tag.putFloat("Health", vitals.health);
        tag.putFloat("MaxHealth", vitals.maxHealth);
        tag.putInt("Food", vitals.food);
        tag.putFloat("Armor", vitals.armor);
        tag.putFloat("Damage", vitals.damage);
        tag.putFloat("AttackSpeed", vitals.attackSpeed);
        tag.putFloat("Knockback", vitals.knockbackResistance);
        tag.putInt("Meals", supplies.meals);
        tag.putInt("Arrows", supplies.arrows);
        tag.putInt("Bandages", supplies.bandages);
        tag.putInt("FreeSlots", supplies.freeSlots);
        tag.putInt("Merit", career.merit);
        tag.putInt("Next", career.next == null ? -1 : career.next.ordinal());
        tag.putInt("Days", career.days);
        tag.putInt("Battles", career.battles);
        tag.putInt("Kills", career.kills);
        tag.putInt("Mode", service.mode.ordinal());
        tag.putInt("Stance", service.stance.ordinal());
        tag.putInt("Group", service.group);
        tag.putString("Dimension", place.dimension);
        tag.put("Pos", NbtUtils.writeBlockPos(place.pos));
        tag.putLong("Seen", place.seen);
        tag.putInt("Stats", stats);
        tag.putInt("Training", training);
        return tag;
    }

    static SoldierInfo load(CompoundTag tag) {
        MovementMode[] modes = MovementMode.values();
        int mode = tag.getInt("Mode");
        return new SoldierInfo(tag.getUUID("Recruit"), -1, Rank.byId(tag.getInt("Rank")), tag.getString("Name"), tag.getString("Class"),
                tag.getInt("Type"), State.AWAY, 0,
                new Vitals(tag.getInt("Level"), tag.getFloat("Xp"), tag.getFloat("Health"), tag.getFloat("MaxHealth"), tag.getInt("Food"),
                        tag.getFloat("Armor"), tag.getFloat("Damage"), tag.getFloat("AttackSpeed"), tag.getFloat("Knockback")),
                new Supplies(tag.getInt("Meals"), tag.getInt("Arrows"), tag.getInt("Bandages"), tag.getInt("FreeSlots")),
                new Career(tag.getInt("Merit"), rankOrNull(tag.getInt("Next") + 1), tag.getInt("Days"), tag.getInt("Battles"), tag.getInt("Kills")),
                new Service(modes[mode >= 0 && mode < modes.length ? mode : 0], Stance.byId(tag.getInt("Stance")), tag.getInt("Group"), "", 0),
                new Place(tag.getString("Dimension"), NbtUtils.readBlockPos(tag.getCompound("Pos")), -1, tag.getLong("Seen")),
                tag.getInt("Stats"), tag.getInt("Training"), List.of());
    }

    /** The same soldier once it's out of sight: nothing it needs can be helped from here. */
    SoldierInfo away(Rank currentRank) {
        return new SoldierInfo(id, -1, currentRank, name, classId, unitType, State.AWAY, 0, vitals, supplies, career, service,
                new Place(place.dimension, place.pos, -1, place.seen), stats, training, List.of());
    }

    /** A soldier nobody has seen since the list was added: only its rank is on the books. */
    static SoldierInfo unknown(UUID id, Rank rank) {
        return new SoldierInfo(id, -1, rank, "", "", 0, State.AWAY, 0, new Vitals(0, 0.0F, 0.0F, 0.0F, 0, 0.0F, 0.0F, 0.0F, 0.0F),
                new Supplies(0, 0, 0, 0), new Career(0, null, 0, 0, 0), new Service(MovementMode.FOLLOW, Stance.DEFENSIVE, 0, "", 0),
                new Place("", BlockPos.ZERO, -1, 0L), 0, 0, List.of());
    }
}
