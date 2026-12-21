package com.villagerarmy.order;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** A page of the command wheel. Pages appear in this order when scrolling. */
public enum OrderCategory {
    MOVEMENT(Items.COMPASS),
    STANCE(Items.SHIELD),
    COMBAT(Items.IRON_SWORD),
    FORMATION(Items.ARMOR_STAND),
    LOGISTICS(Items.CHEST);

    private final Item icon;

    OrderCategory(Item icon) {
        this.icon = icon;
    }

    /** The item shown on this page's tab. */
    public Item icon() {
        return icon;
    }

    /** The orders on this page of the wheel, in order. */
    public List<OrderType> orders() {
        return Arrays.stream(OrderType.values()).filter(o -> o.category() == this).toList();
    }

    /** Lang key for the page's name. */
    public String translationKey() {
        return "order_category.villagerarmy." + name().toLowerCase(Locale.ROOT);
    }
}
