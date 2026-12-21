package com.villagerarmy.entity;

import net.minecraft.util.RandomSource;

/** First names given to new recruits, picked at random. */
public final class RecruitNames {
    private static final String[] NAMES = {
            "Aldric", "Bram", "Cedric", "Dorian", "Edmund", "Finn", "Gareth", "Harold", "Ivo", "Jasper",
            "Konrad", "Leofric", "Merrick", "Nolan", "Osric", "Percival", "Quinn", "Roland", "Silas", "Tobias",
            "Ulric", "Victor", "Wendel", "Yorick", "Alys", "Beatrix", "Cora", "Della", "Edith", "Freya",
            "Greta", "Hilda", "Isolde", "Joan", "Kira", "Lena", "Maude", "Nell", "Odette", "Rowena"
    };

    private RecruitNames() {}

    /** A random name for a new recruit. */
    public static String random(RandomSource random) {
        return NAMES[random.nextInt(NAMES.length)];
    }
}
