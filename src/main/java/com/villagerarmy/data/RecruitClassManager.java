package com.villagerarmy.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.logging.LogUtils;
import com.villagerarmy.VillagerArmy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Loads recruit classes from datapacks on world load and on {@code /reload}. */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class RecruitClassManager extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().create();
    private static final RecruitClassManager INSTANCE = new RecruitClassManager();

    private Map<ResourceLocation, RecruitClass> classes = Map.of();

    private RecruitClassManager() {
        super(GSON, "recruit_classes");
    }

    /** Loads recruit classes with the data packs, and again on {@code /reload}. */
    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(INSTANCE);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, RecruitClass> loaded = new LinkedHashMap<>();
        files.forEach((id, json) -> {
            try {
                loaded.put(id, RecruitClass.fromJson(id, GsonHelper.convertToJsonObject(json, "recruit class")));
            } catch (RuntimeException e) {
                LOGGER.error("Skipping recruit class {}: {}", id, e.getMessage());
            }
        });
        classes = Collections.unmodifiableMap(loaded);
        LOGGER.info("Loaded {} recruit classes", classes.size());
    }

    /** Every recruit class currently loaded. */
    public static Collection<RecruitClass> all() {
        return INSTANCE.classes.values();
    }

    /** The recruit class with this id, if one is loaded. */
    public static Optional<RecruitClass> get(@Nullable ResourceLocation id) {
        return id == null ? Optional.empty() : Optional.ofNullable(INSTANCE.classes.get(id));
    }

    /** The class with this id, or the fallback if it was removed by a datapack. */
    public static RecruitClass getOrFallback(@Nullable ResourceLocation id) {
        return get(id).orElseGet(() -> get(RecruitClass.FALLBACK_ID).orElseGet(RecruitClass::fallback));
    }

    /** A random class weighted by spawn weight, or the fallback if none can spawn. */
    public static RecruitClass random(RandomSource random) {
        int total = 0;
        for (RecruitClass c : all()) total += c.weight();
        if (total <= 0) return getOrFallback(RecruitClass.FALLBACK_ID);
        int roll = random.nextInt(total);
        for (RecruitClass c : all()) {
            roll -= c.weight();
            if (roll < 0) return c;
        }
        return getOrFallback(RecruitClass.FALLBACK_ID);
    }
}
