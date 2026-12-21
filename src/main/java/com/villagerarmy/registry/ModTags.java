package com.villagerarmy.registry;

import com.villagerarmy.VillagerArmy;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** The mod's data tags. Datapacks can add to any of them. */
public final class ModTags {
    /** Worthless items a recruit throws away when it needs room in its pack. */
    public static final TagKey<Item> JUNK = item("junk");
    /** Items that go in a recruit's quiver slot and hold arrows (see Quivers). */
    public static final TagKey<Item> QUIVERS = item("quivers");

    private ModTags() {}

    private static TagKey<Item> item(String name) {
        return TagKey.create(Registries.ITEM, new ResourceLocation(VillagerArmy.MODID, name));
    }
}
