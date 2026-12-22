package com.villagerarmy.supply;

import net.minecraft.core.BlockPos;

import java.util.UUID;

/**
 * One place the army keeps supplies.
 *
 * @param main whether it's the source a soldier on supply duty fills the others from; at most one of
 *             each type per commander and dimension
 */
public record Depot(BlockPos pos, UUID owner, DepotType type, boolean main) {
    /** Slots in the top row of an armory. They're the commander's: soldiers never take from them or add to them. */
    public static final int RESERVED_SLOTS = 9;

    /** The first slot soldiers may use. */
    public int firstSlot() {
        return type == DepotType.ARMORY ? RESERVED_SLOTS : 0;
    }

    Depot withMain(boolean main) {
        return new Depot(pos, owner, type, main);
    }
}
