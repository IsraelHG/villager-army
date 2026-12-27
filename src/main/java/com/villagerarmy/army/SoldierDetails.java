package com.villagerarmy.army;

import com.villagerarmy.entity.Rank;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What the army list shows about the one soldier picked in it, on top of its {@link SoldierInfo}: its actual
 * items, and its whole service record.
 *
 * @param equipment    what it holds and wears, in {@link ArmyRoster#GEAR_SLOTS} order, then its quiver
 * @param backpack     every backpack slot
 * @param achievements lifetime totals, in {@link Achievement} order
 * @param checks       what the next rank asks for
 * @param freeSlots    free slots at that rank, or -1 if there's no limit
 */
public record SoldierDetails(UUID id, List<ItemStack> equipment, List<ItemStack> backpack, int form, int[] achievements,
                             @Nullable Rank next, boolean needsApproval, List<PromotionRequirements.Check> checks,
                             int freeSlots, int armySize) {
    /** Writes the details for a packet. */
    public void write(FriendlyByteBuf buf) {
        buf.writeUUID(id);
        buf.writeCollection(equipment, FriendlyByteBuf::writeItem);
        buf.writeCollection(backpack, FriendlyByteBuf::writeItem);
        buf.writeVarInt(form);
        buf.writeVarIntArray(achievements);
        buf.writeVarInt(next == null ? 0 : next.ordinal() + 1);
        buf.writeBoolean(needsApproval);
        buf.writeCollection(checks, (out, check) -> {
            out.writeEnum(check.kind());
            out.writeVarInt(check.have());
            out.writeVarInt(check.need());
        });
        buf.writeVarInt(freeSlots + 1);
        buf.writeVarInt(armySize);
    }

    /** Reads what {@link #write} wrote. */
    public static SoldierDetails read(FriendlyByteBuf buf) {
        UUID id = buf.readUUID();
        List<ItemStack> equipment = buf.readCollection(ArrayList::new, FriendlyByteBuf::readItem);
        List<ItemStack> backpack = buf.readCollection(ArrayList::new, FriendlyByteBuf::readItem);
        int form = buf.readVarInt();
        int[] achievements = buf.readVarIntArray();
        int next = buf.readVarInt();
        return new SoldierDetails(id, equipment, backpack, form, achievements, next == 0 ? null : Rank.byId(next - 1), buf.readBoolean(),
                buf.readCollection(ArrayList::new, in -> new PromotionRequirements.Check(in.readEnum(PromotionRequirements.Kind.class),
                        in.readVarInt(), in.readVarInt())), buf.readVarInt() - 1, buf.readVarInt());
    }

    /** Lifetime total of an achievement. */
    public int total(Achievement achievement) {
        return achievement.ordinal() < achievements.length ? achievements[achievement.ordinal()] : 0;
    }
}
