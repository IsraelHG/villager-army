package com.villagerarmy.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;

/** A recruit's hunger bar. Follows the same rules as the player's food bar. */
public class RecruitFoodData {
    public static final int MAX_FOOD = 20;

    private int foodLevel = MAX_FOOD;
    private float saturation = 5.0F;
    private float exhaustion;
    private int tickTimer;
    /** Scales hunger: under 1 near a Quartermaster who rations, or a Master Sergeant. */
    private float exhaustionFactor = 1.0F;
    /** Scales healing from a full stomach: over 1 near a First Sergeant. */
    private float healFactor = 1.0F;

    /**
     * Heals from saturation and hunger, or hurts the recruit when starving, like a player's food
     * bar.
     */
    public void tick(RecruitEntity recruit) {
        Difficulty difficulty = recruit.level().getDifficulty();

        if (exhaustion > 4.0F) {
            exhaustion -= 4.0F;
            if (saturation > 0.0F) {
                saturation = Math.max(saturation - 1.0F, 0.0F);
            } else if (difficulty != Difficulty.PEACEFUL) {
                foodLevel = Math.max(foodLevel - 1, 0);
            }
        }

        boolean naturalRegen = recruit.level().getGameRules().getBoolean(GameRules.RULE_NATURAL_REGENERATION);
        boolean hurt = recruit.getHealth() < recruit.getMaxHealth();

        if (naturalRegen && saturation > 0.0F && hurt && foodLevel >= MAX_FOOD) {
            if (++tickTimer >= 10) {
                float amount = Math.min(saturation, 6.0F);
                recruit.heal(amount / 6.0F * healFactor);
                addExhaustion(amount);
                tickTimer = 0;
            }
        } else if (naturalRegen && foodLevel >= 18 && hurt) {
            if (++tickTimer >= 80) {
                recruit.heal(healFactor);
                addExhaustion(6.0F);
                tickTimer = 0;
            }
        } else if (foodLevel <= 0) {
            if (++tickTimer >= 80) {
                float health = recruit.getHealth();
                if (health > 10.0F || difficulty == Difficulty.HARD || health > 1.0F && difficulty == Difficulty.NORMAL) {
                    recruit.hurt(recruit.damageSources().starve(), 1.0F);
                }
                tickTimer = 0;
            }
        } else {
            tickTimer = 0;
        }
    }

    /** Sets how fast the recruit gets hungry (1 is normal) and how well a full stomach heals it. */
    public void setFactors(float exhaustionFactor, float healFactor) {
        this.exhaustionFactor = exhaustionFactor;
        this.healFactor = healFactor;
    }

    /** Adds food and saturation from something eaten. */
    public void eat(int nutrition, float saturationModifier) {
        foodLevel = Math.min(foodLevel + nutrition, MAX_FOOD);
        saturation = Math.min(saturation + nutrition * saturationModifier * 2.0F, foodLevel);
    }

    /** Adds exhaustion from running, swimming, jumping or fighting. */
    public void addExhaustion(float amount) {
        exhaustion = Math.min(exhaustion + amount * exhaustionFactor, 40.0F);
    }

    /** The food level, from 0 to 20. */
    public int getFoodLevel() {
        return foodLevel;
    }

    /** Sets the food level. */
    public void setFoodLevel(int foodLevel) {
        this.foodLevel = Math.max(0, Math.min(foodLevel, MAX_FOOD));
    }

    /** The saturation level. */
    public float getSaturation() {
        return saturation;
    }

    /** Sets the saturation level. */
    public void setSaturation(float saturation) {
        this.saturation = Math.max(0.0F, saturation);
    }

    /** Writes the food data to a tag. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Food", foodLevel);
        tag.putFloat("Saturation", saturation);
        tag.putFloat("Exhaustion", exhaustion);
        tag.putInt("Timer", tickTimer);
        return tag;
    }

    /** Reads food data written by {@link #save()}. */
    public void load(CompoundTag tag) {
        if (tag.contains("Food")) {
            foodLevel = tag.getInt("Food");
            saturation = tag.getFloat("Saturation");
            exhaustion = tag.getFloat("Exhaustion");
            tickTimer = tag.getInt("Timer");
        }
    }
}
