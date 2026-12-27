package com.villagerarmy.client.screen;

import com.villagerarmy.army.Achievement;
import com.villagerarmy.army.PromotionRequirements;
import com.villagerarmy.entity.Rank;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/** Hover text with a soldier's whole service record, and what the next rank still needs (green when met). */
final class RecordTooltip {
    private RecordTooltip() {}

    /** @param free free slots at the next rank, or -1 if there's no limit */
    static List<Component> of(int merit, int form, ToIntFunction<Achievement> totals, @Nullable Rank next,
                              List<PromotionRequirements.Check> checks, int free, int armySize, boolean needsApproval) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("screen.villagerarmy.record.title").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("screen.villagerarmy.record.merit", merit, form));
        // Every achievement it has, deeds first, then awards.
        for (Achievement achievement : Achievement.values()) {
            int total = totals.applyAsInt(achievement);
            if (total <= 0 || achievement.kind() == Achievement.Kind.SERVICE) continue;
            lines.add(Component.translatable("screen.villagerarmy.record.deed", Component.translatable(achievement.translationKey()), total)
                    .withStyle(achievement.kind() == Achievement.Kind.AWARD ? ChatFormatting.AQUA : ChatFormatting.GRAY));
        }
        if (next == null) {
            lines.add(Component.translatable("screen.villagerarmy.record.top").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        lines.add(Component.translatable("screen.villagerarmy.record.next", Component.translatable(next.translationKey()),
                next.payGradeLabel()).withStyle(ChatFormatting.YELLOW));
        for (PromotionRequirements.Check check : checks) {
            lines.add(need(check.kind().translationKey(), check.met(), check.have(), check.need()));
        }
        if (free < 0) {
            lines.add(need("screen.villagerarmy.record.slots_any", true));
        } else {
            lines.add(need("screen.villagerarmy.record.slots", free > 0, free, next.slots(armySize), armySize));
        }
        if (needsApproval) {
            lines.add(Component.translatable("screen.villagerarmy.record.approval").withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.translatable("screen.villagerarmy.record.hint").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private static Component need(String key, boolean met, Object... args) {
        return Component.literal(met ? "  \u2714 " : "  \u2716 ").append(Component.translatable(key, args))
                .withStyle(met ? ChatFormatting.GREEN : ChatFormatting.RED);
    }
}
