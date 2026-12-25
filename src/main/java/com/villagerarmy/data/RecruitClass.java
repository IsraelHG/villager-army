package com.villagerarmy.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.villagerarmy.entity.skill.Specialty;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * A kind of soldier: its price, how often it appears and the gear it starts with.
 * Loaded from {@code data/<namespace>/recruit_classes/<name>.json}, so datapacks and other mods can
 * add or change classes without code.
 *
 * <pre>{@code
 * {
 *   "weight": 10,                     // relative spawn chance in villages (0 = never spawns naturally)
 *   "cost": 6,                        // emeralds, before the per-army surcharge
 *   "health_bonus": 4,                // extra max health
 *   "specialty": "medic",             // what it's already trained in (optional)
 *   "rank_bonus": { "accuracy": 1.5 }, // what it gets better at with every rank (optional, see ClassBonus)
 *   "equipment": {                    // slot -> item id, or a list to pick one at random
 *     "mainhand": ["minecraft:iron_sword", "minecraft:stone_sword"],
 *     "chest": "minecraft:chainmail_chestplate"
 *   },
 *   "backpack": [ { "item": "minecraft:bread", "count": 4 } ]
 * }
 * }</pre>
 */
public record RecruitClass(ResourceLocation id, int weight, int cost, float healthBonus, @Nullable Specialty specialty,
                           Map<ClassBonus, Double> rankBonuses, Map<EquipmentSlot, List<Item>> equipment, List<ItemStack> backpack) {

    public static final ResourceLocation FALLBACK_ID = new ResourceLocation("villagerarmy", "soldier");

    /** Used if no datapack defines any class, so the mod never ends up with gearless recruits by accident. */
    public static RecruitClass fallback() {
        Map<EquipmentSlot, List<Item>> gear = new EnumMap<>(EquipmentSlot.class);
        gear.put(EquipmentSlot.MAINHAND, List.of(Items.WOODEN_SWORD));
        return new RecruitClass(FALLBACK_ID, 10, 4, 0.0F, null, Map.of(), gear, List.of(new ItemStack(Items.BREAD, 4)));
    }

    /** Lang key for the class name: {@code recruit_class.<namespace>.<path>}. */
    public String translationKey() {
        return "recruit_class." + id.getNamespace() + "." + id.getPath();
    }

    /** Picks one item per slot and returns fresh stacks, ready to equip. */
    public Map<EquipmentSlot, ItemStack> rollEquipment(RandomSource random) {
        Map<EquipmentSlot, ItemStack> result = new EnumMap<>(EquipmentSlot.class);
        equipment.forEach((slot, options) -> {
            if (!options.isEmpty()) {
                result.put(slot, new ItemStack(options.get(random.nextInt(options.size()))));
            }
        });
        return result;
    }

    /** Reads a class from its data pack JSON. */
    public static RecruitClass fromJson(ResourceLocation id, JsonObject json) {
        int weight = GsonHelper.getAsInt(json, "weight", 10);
        int cost = GsonHelper.getAsInt(json, "cost", 5);
        float healthBonus = GsonHelper.getAsFloat(json, "health_bonus", 0.0F);
        if (weight < 0 || cost < 0) throw new JsonParseException("weight and cost must not be negative");

        Map<EquipmentSlot, List<Item>> gear = new EnumMap<>(EquipmentSlot.class);
        JsonObject equipment = GsonHelper.getAsJsonObject(json, "equipment", new JsonObject());
        for (Map.Entry<String, JsonElement> entry : equipment.entrySet()) {
            EquipmentSlot slot;
            try {
                slot = EquipmentSlot.byName(entry.getKey());
            } catch (IllegalArgumentException e) {
                throw new JsonParseException("Unknown equipment slot '" + entry.getKey() + "'");
            }
            List<Item> options = new ArrayList<>();
            if (entry.getValue().isJsonArray()) {
                for (JsonElement option : entry.getValue().getAsJsonArray()) options.add(item(option.getAsString()));
            } else {
                options.add(item(entry.getValue().getAsString()));
            }
            gear.put(slot, List.copyOf(options));
        }

        List<ItemStack> backpack = new ArrayList<>();
        JsonArray items = GsonHelper.getAsJsonArray(json, "backpack", new JsonArray());
        for (JsonElement element : items) {
            JsonObject entry = element.getAsJsonObject();
            Item item = item(GsonHelper.getAsString(entry, "item"));
            backpack.add(new ItemStack(item, Math.max(1, Math.min(item.getMaxStackSize(), GsonHelper.getAsInt(entry, "count", 1)))));
        }
        return new RecruitClass(id, weight, cost, healthBonus, specialty(json), rankBonuses(json), gear, List.copyOf(backpack));
    }

    @Nullable
    private static Specialty specialty(JsonObject json) {
        if (!json.has("specialty")) return null;
        String name = GsonHelper.getAsString(json, "specialty");
        for (Specialty specialty : Specialty.values()) {
            if (specialty.name().equalsIgnoreCase(name)) return specialty;
        }
        throw new JsonParseException("Unknown specialty '" + name + "'");
    }

    private static Map<ClassBonus, Double> rankBonuses(JsonObject json) {
        Map<ClassBonus, Double> bonuses = new EnumMap<>(ClassBonus.class);
        for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(json, "rank_bonus", new JsonObject()).entrySet()) {
            ClassBonus bonus = ClassBonus.byJsonName(entry.getKey());
            if (bonus == null) throw new JsonParseException("Unknown rank bonus '" + entry.getKey() + "'");
            double amount = GsonHelper.convertToDouble(entry.getValue(), entry.getKey());
            if (amount < 0.0D) throw new JsonParseException("rank_bonus amounts must not be negative");
            bonuses.put(bonus, amount);
        }
        return Map.copyOf(bonuses);
    }

    private static Item item(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) {
            throw new JsonParseException("Unknown item '" + id + "'");
        }
        return BuiltInRegistries.ITEM.get(key);
    }
}
