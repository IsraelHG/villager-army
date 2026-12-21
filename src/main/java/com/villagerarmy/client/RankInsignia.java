package com.villagerarmy.client;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.entity.Rank;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * Sleeve insignia for each rank, drawn above recruits' heads, on their screen and on the hire screen.
 * A Private (E-1) has no stripe yet, so it gets a faded chevron: the one it is working toward.
 */
public final class RankInsignia {
    public static final int WIDTH = 16;
    public static final int HEIGHT = 32;
    private static final Map<Rank, ResourceLocation> TEXTURES = new EnumMap<>(Rank.class);

    static {
        for (Rank rank : Rank.values()) {
            TEXTURES.put(rank, new ResourceLocation(VillagerArmy.MODID,
                    "textures/gui/insignia/" + rank.name().toLowerCase(Locale.ROOT) + ".png"));
        }
    }

    private RankInsignia() {}

    /** The insignia texture for a rank. */
    @Nullable
    public static ResourceLocation texture(Rank rank) {
        return TEXTURES.get(rank);
    }
}
