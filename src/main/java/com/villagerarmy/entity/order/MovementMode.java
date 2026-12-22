package com.villagerarmy.entity.order;

import java.util.Locale;

/** What a recruit does when it is not fighting. New modes go at the end, since saves store the index. */
public enum MovementMode {
    /** Stays near its owner, and patrols around them while they stand still. */
    FOLLOW,
    /** Stands at a position (also used for "move here" and formations). */
    HOLD,
    /** Strolls around an anchor point. Recruits for hire use this around their village. */
    WANDER,
    /** Follows and guards another creature. */
    PROTECT,
    /** Walks a loop around a point, stopping now and then to keep watch. */
    PATROL,
    /** Walks a patrol route from Patrol Orders: recorded or marked out by its commander. */
    ROUTE,
    /** Keeps upkeep chests and armories stocked, working from where it was posted. */
    SUPPLY;

    /** The mode with this id, or Follow if the id is unknown. */
    public static MovementMode byId(int id) {
        MovementMode[] values = values();
        return id >= 0 && id < values.length ? values[id] : FOLLOW;
    }

    /** Lang key for the mode's name. */
    public String translationKey() {
        return "mode.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }
}
