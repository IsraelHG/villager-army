package com.villagerarmy.supply;

import net.minecraft.core.BlockPos;

import java.util.Set;
import java.util.UUID;

/**
 * One place the army keeps supplies.
 *
 * @param main whether it's the source a soldier on supply duty fills the others from; at most one of
 *             each type per commander and dimension
 * @param reservedFor the only soldiers who may take from it, or none if it's open to the whole army
 */
public record Depot(BlockPos pos, UUID owner, DepotType type, boolean main, Set<UUID> reservedFor) {
    /** Slots in the top row of an armory. They're the commander's: soldiers never take from them or add to them. */
    public static final int RESERVED_SLOTS = 9;

    /** The first slot soldiers may use. */
    public int firstSlot() {
        return type == DepotType.ARMORY ? RESERVED_SLOTS : 0;
    }

    /** Whether it was assigned to certain soldiers, so nobody else uses it. */
    public boolean isReserved() {
        return !reservedFor.isEmpty();
    }

    /** The main one is for everybody, so choosing it opens it up again. */
    Depot withMain(boolean main) {
        return new Depot(pos, owner, type, main, main ? Set.of() : reservedFor);
    }

    Depot withReservedFor(Set<UUID> soldiers) {
        return new Depot(pos, owner, type, main, Set.copyOf(soldiers));
    }
}
