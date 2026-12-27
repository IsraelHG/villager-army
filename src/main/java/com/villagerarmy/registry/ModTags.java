package com.villagerarmy.registry;

import com.villagerarmy.VillagerArmy;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;

/** The mod's data tags. Datapacks can add to any of them. */
public final class ModTags {
    /** Worthless items a recruit throws away when it needs room in its pack. */
    public static final TagKey<Item> JUNK = item("junk");
    /** Counts as bread, which every soldier carries besides one other kind of food. */
    public static final TagKey<Item> BREAD = item("bread");
    /** Items that go in a recruit's quiver slot and hold arrows (see Quivers). */
    public static final TagKey<Item> QUIVERS = item("quivers");
    /**
     * Enemies that count as dangerous for promotions. Anything hostile with
     * {@link #DANGEROUS_HEALTH} or more max health counts too, so bosses from other mods need no entry.
     */
    public static final TagKey<EntityType<?>> DANGEROUS_ENEMIES =
            TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(VillagerArmy.MODID, "dangerous_enemies"));
    /** Max health from which any hostile mob counts as dangerous. */
    public static final float DANGEROUS_HEALTH = 80.0F;

    private ModTags() {}

    /** Whether killing this counts as killing a dangerous enemy. */
    public static boolean isDangerous(LivingEntity entity) {
        return entity.getType().is(DANGEROUS_ENEMIES)
                || entity instanceof Enemy && entity.getMaxHealth() >= DANGEROUS_HEALTH;
    }

    private static TagKey<Item> item(String name) {
        return TagKey.create(Registries.ITEM, new ResourceLocation(VillagerArmy.MODID, name));
    }
}
