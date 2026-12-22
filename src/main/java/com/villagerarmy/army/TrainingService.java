package com.villagerarmy.army;

import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Changes a soldier's training on its commander's say-so, from the training screen or a command.
 * Every change is checked against the rules in {@link Training}; a refusal is explained.
 */
public final class TrainingService {
    private TrainingService() {}

    /** Picks the first specialty. Returns the message for the commander. */
    public static Component setPrimary(ServerPlayer player, RecruitEntity soldier, Specialty specialty) {
        Training training = soldier.getTraining();
        Rank rank = soldier.getRank();
        Training.Refusal refusal = training.whyNotPrimary(specialty, rank);
        if (refusal != Training.Refusal.NONE) return refused(refusal, soldier);
        soldier.setTraining(training.withPrimary(specialty, rank));
        soldier.getChatter().sayNow(RecruitChatter.Topic.SPECIALTY_CHOSEN);
        return Component.translatable("message.villagerarmy.training.specialty", soldier.getBaseName(),
                Component.translatable(specialty.translationKey()));
    }

    /** Picks or clears the second specialty. */
    public static Component setSecond(ServerPlayer player, RecruitEntity soldier, @Nullable Specialty specialty) {
        Training training = soldier.getTraining();
        Rank rank = soldier.getRank();
        Training.Refusal refusal = training.whyNotSecond(specialty, rank);
        if (refusal != Training.Refusal.NONE) return refused(refusal, soldier);
        soldier.setTraining(training.withSecond(specialty, rank));
        if (specialty == null) return Component.translatable("message.villagerarmy.training.second_cleared", soldier.getBaseName());
        return Component.translatable("message.villagerarmy.training.second", soldier.getBaseName(),
                Component.translatable(specialty.translationKey()));
    }

    /** Learns a skill. */
    public static Component learn(ServerPlayer player, RecruitEntity soldier, Skill skill) {
        Training training = soldier.getTraining();
        Rank rank = soldier.getRank();
        Training.Refusal refusal = training.whyNotLearn(skill, rank);
        if (refusal != Training.Refusal.NONE) return refused(refusal, soldier);
        soldier.setTraining(training.learn(skill, rank));
        soldier.getChatter().sayNow(RecruitChatter.Topic.LEARNED);
        return Component.translatable("message.villagerarmy.training.learned", soldier.getBaseName(),
                Component.translatable(skill.translationKey()));
    }

    /** Forgets a skill, freeing its slot. */
    public static Component forget(ServerPlayer player, RecruitEntity soldier, Skill skill) {
        Training training = soldier.getTraining();
        if (!training.has(skill)) return refused(Training.Refusal.NOT_KNOWN, soldier);
        soldier.setTraining(training.forget(skill));
        return Component.translatable("message.villagerarmy.training.forgot", soldier.getBaseName(),
                Component.translatable(skill.translationKey()));
    }

    /** The explanation for a refused change, in red. */
    public static Component refused(Training.Refusal refusal, RecruitEntity soldier) {
        return Component.translatable("message.villagerarmy.training.refused." + refusal.name().toLowerCase(Locale.ROOT),
                soldier.getBaseName(), Training.slots(soldier.getRank())).withStyle(ChatFormatting.RED);
    }
}
