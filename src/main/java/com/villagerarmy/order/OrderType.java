package com.villagerarmy.order;

import com.villagerarmy.entity.order.Formation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Every order a commander can give. The wheel shows them by {@link OrderCategory}; slash commands
 * use the lowercase name. New orders only need an entry here and a case in {@link OrderService}.
 */
public enum OrderType {
    // Movement
    MOVE(OrderCategory.MOVEMENT, Items.COMPASS, Aim.BLOCK),
    FOLLOW(OrderCategory.MOVEMENT, Items.LEAD, Aim.NONE),
    WANDER(OrderCategory.MOVEMENT, Items.OAK_SAPLING, Aim.NONE),
    HOLD(OrderCategory.MOVEMENT, Items.ARMOR_STAND, Aim.NONE),
    PATROL(OrderCategory.MOVEMENT, Items.SPYGLASS, Aim.NONE),
    ROUTE(OrderCategory.MOVEMENT, Items.MAP, Aim.NONE),
    FORWARD(OrderCategory.MOVEMENT, Items.FEATHER, Aim.NONE),
    BACKWARD(OrderCategory.MOVEMENT, Items.LEATHER_BOOTS, Aim.NONE),
    BACK_TO_POSITION(OrderCategory.MOVEMENT, Items.RECOVERY_COMPASS, Aim.NONE),
    TOGGLE_ROAM(OrderCategory.MOVEMENT, Items.CAMPFIRE, Aim.NONE),

    // Stance
    PASSIVE(OrderCategory.STANCE, Items.WHITE_BANNER, Aim.NONE),
    DEFENSIVE(OrderCategory.STANCE, Items.SHIELD, Aim.NONE),
    AGGRESSIVE(OrderCategory.STANCE, Items.IRON_SWORD, Aim.NONE),
    RAID(OrderCategory.STANCE, Items.IRON_AXE, Aim.NONE),

    // Combat
    ATTACK(OrderCategory.COMBAT, Items.DIAMOND_SWORD, Aim.ENTITY_OR_BLOCK),
    FORGET_TARGETS(OrderCategory.COMBAT, Items.MILK_BUCKET, Aim.NONE),
    PROTECT(OrderCategory.COMBAT, Items.TOTEM_OF_UNDYING, Aim.ENTITY),
    FIRE_AT_WILL(OrderCategory.COMBAT, Items.BOW, Aim.NONE),
    HOLD_FIRE(OrderCategory.COMBAT, Items.STRING, Aim.NONE),
    SHIELDS_UP(OrderCategory.COMBAT, Items.SHIELD, Aim.NONE),
    SHIELDS_DOWN(OrderCategory.COMBAT, Items.OAK_TRAPDOOR, Aim.NONE),
    STRATEGIC_FIRE(OrderCategory.COMBAT, Items.TARGET, Aim.BLOCK),
    CEASE_STRATEGIC_FIRE(OrderCategory.COMBAT, Items.BARRIER, Aim.NONE),

    // Formation
    FORMATION_LOOSE(OrderCategory.FORMATION, Items.SNOWBALL, Aim.NONE),
    FORMATION_LINE(OrderCategory.FORMATION, Items.RAIL, Aim.NONE),
    FORMATION_COLUMN(OrderCategory.FORMATION, Items.CHAIN, Aim.NONE),
    FORMATION_SQUARE(OrderCategory.FORMATION, Items.CRAFTING_TABLE, Aim.NONE),
    FORMATION_WEDGE(OrderCategory.FORMATION, Items.ARROW, Aim.NONE),
    FORMATION_CIRCLE(OrderCategory.FORMATION, Items.CLOCK, Aim.NONE),

    // Logistics
    UPKEEP(OrderCategory.LOGISTICS, Items.CHEST, Aim.BLOCK),
    CLEAR_UPKEEP(OrderCategory.LOGISTICS, Items.BARREL, Aim.BLOCK),
    ASSIGN_CHEST(OrderCategory.LOGISTICS, Items.TRIPWIRE_HOOK, Aim.BLOCK),
    MAIN_SUPPLY(OrderCategory.LOGISTICS, Items.ENDER_CHEST, Aim.BLOCK),
    SUPPLY_DUTY(OrderCategory.LOGISTICS, Items.CHEST_MINECART, Aim.NONE),
    REST(OrderCategory.LOGISTICS, Items.RED_BED, Aim.BLOCK),
    CLEAR_REST(OrderCategory.LOGISTICS, Items.WHITE_BED, Aim.NONE),
    MOUNT(OrderCategory.LOGISTICS, Items.SADDLE, Aim.ENTITY),
    DISMOUNT(OrderCategory.LOGISTICS, Items.LEATHER, Aim.NONE),
    BACK_TO_MOUNT(OrderCategory.LOGISTICS, Items.GOLDEN_CARROT, Aim.NONE);

    /** What the order needs the commander to be looking at. */
    public enum Aim { NONE, BLOCK, ENTITY, ENTITY_OR_BLOCK }

    private final OrderCategory category;
    private final Item icon;
    private final Aim aim;

    OrderType(OrderCategory category, Item icon, Aim aim) {
        this.category = category;
        this.icon = icon;
        this.aim = aim;
    }

    /** The wheel page this order is on. */
    public OrderCategory category() {
        return category;
    }

    /** The item shown for this order on the wheel. */
    public Item icon() {
        return icon;
    }

    /** What the order needs the player to look at, if anything. */
    public Aim aim() {
        return aim;
    }

    /** The formation this order sets, or null if it isn't a formation order. */
    @Nullable
    public Formation formation() {
        return switch (this) {
            case FORMATION_LOOSE -> Formation.NONE;
            case FORMATION_LINE -> Formation.LINE;
            case FORMATION_COLUMN -> Formation.COLUMN;
            case FORMATION_SQUARE -> Formation.SQUARE;
            case FORMATION_WEDGE -> Formation.WEDGE;
            case FORMATION_CIRCLE -> Formation.CIRCLE;
            default -> null;
        };
    }

    /** The name used in {@code /recruits <order>}. */
    public String commandName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Lang key for the order's name. */
    public String translationKey() {
        return "order.villagerarmy." + commandName();
    }

    /** Lang key for the order's description on the wheel. */
    public String descriptionKey() {
        return translationKey() + ".desc";
    }

    /** The order with this id, or Follow me if the id is unknown. */
    public static OrderType byId(int id) {
        OrderType[] values = values();
        return id >= 0 && id < values.length ? values[id] : FOLLOW;
    }
}
