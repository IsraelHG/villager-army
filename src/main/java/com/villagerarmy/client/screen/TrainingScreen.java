package com.villagerarmy.client.screen;

import com.villagerarmy.army.PromotionBoard;
import com.villagerarmy.client.UnitInfo;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RecruitManagePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A soldier's training: pick its specialty (and a second one from Specialist up), then learn and
 * forget skills as it earns slots. Opened from the soldier's screen, and goes back to it when closed.
 * Every change is checked again by the server (see {@code TrainingService}).
 */
public class TrainingScreen extends Screen {
    private static final int W = 256;
    private static final int H = 256;
    private static final int ICON_STEP = 24;
    private static final int ROW_H = 16;

    private final Screen parent;
    private final RecruitEntity recruit;
    private int left;
    private int top;
    /** What the buttons were built for; they are rebuilt when either changes. */
    private int builtTraining = -1;
    private Rank builtRank;
    private final List<SkillRow> rows = new ArrayList<>();

    private record SkillRow(Skill skill, int y) {}

    /** The training screen for one of the player's soldiers, returning to {@code parent}. */
    public TrainingScreen(Screen parent, RecruitEntity recruit) {
        super(Component.translatable("screen.villagerarmy.training"));
        this.parent = parent;
        this.recruit = recruit;
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        rows.clear();
        Training training = recruit.getTraining();
        Rank rank = recruit.getRank();
        builtTraining = training.packed();
        builtRank = rank;

        // First specialty.
        Specialty[] specialties = Specialty.values();
        for (int i = 0; i < specialties.length; i++) {
            Specialty specialty = specialties[i];
            Training.Refusal refusal = training.whyNotPrimary(specialty, rank);
            IconButton button = addRenderableWidget(new IconButton(left + 8 + i * ICON_STEP, top + 42, specialty,
                    specialty == training.primary(), b -> send(RecruitManagePacket.Action.SET_SPECIALTY, specialty.ordinal())));
            button.active = refusal == Training.Refusal.NONE;
            button.setTooltip(Tooltip.create(specialtyTooltip(specialty, refusal == Training.Refusal.WARRANT_LOCKED)));
        }

        // Second specialty.
        boolean secondAllowed = training.primary() != null && Training.allowsSecond(rank);
        for (int i = 0; i < specialties.length; i++) {
            Specialty specialty = specialties[i];
            IconButton button = addRenderableWidget(new IconButton(left + 8 + i * ICON_STEP, top + 84, specialty,
                    specialty == training.second(), b -> send(RecruitManagePacket.Action.SET_SECOND_SPECIALTY, specialty.ordinal())));
            button.active = secondAllowed && training.whyNotSecond(specialty, rank) == Training.Refusal.NONE;
            button.setTooltip(Tooltip.create(secondAllowed ? specialtyTooltip(specialty, false)
                    : Component.translatable(training.primary() == null ? "screen.villagerarmy.training.second.first"
                    : "screen.villagerarmy.training.second.rank")));
        }
        if (training.second() != null) {
            addRenderableWidget(Button.builder(Component.literal("\u2716"), b -> send(RecruitManagePacket.Action.SET_SECOND_SPECIALTY, -1))
                    .bounds(left + 8 + specialties.length * ICON_STEP, top + 86, 16, 16)
                    .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.training.second.clear"))).build());
        }

        // Skills: the first specialty's, then the second's.
        int y = top + 124;
        for (Specialty specialty : new Specialty[]{training.primary(), training.second()}) {
            if (specialty == null) continue;
            for (Skill skill : specialty.skills()) {
                rows.add(new SkillRow(skill, y));
                boolean known = training.has(skill);
                Training.Refusal refusal = training.whyNotLearn(skill, rank);
                Button button = addRenderableWidget(Button.builder(
                        Component.translatable(known ? "screen.villagerarmy.training.forget" : "screen.villagerarmy.training.learn"),
                        b -> send(known ? RecruitManagePacket.Action.FORGET_SKILL : RecruitManagePacket.Action.LEARN_SKILL, skill.ordinal()))
                        .bounds(left + W - 8 - 54, y - 3, 54, 14).build());
                button.active = known || refusal == Training.Refusal.NONE;
                MutableComponent tip = Component.translatable(skill.translationKey() + ".desc").copy();
                if (!button.active) {
                    tip.append("\n").append(Component.translatable("screen.villagerarmy.training.why."
                            + refusal.name().toLowerCase(Locale.ROOT), Training.slots(rank)).withStyle(ChatFormatting.RED));
                }
                button.setTooltip(Tooltip.create(tip));
                y += ROW_H;
            }
        }

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + W / 2 - 40, top + H - 24, 80, 18).build());
    }

    private static Component specialtyTooltip(Specialty specialty, boolean locked) {
        MutableComponent tip = Component.translatable(specialty.translationKey()).withStyle(ChatFormatting.GOLD).copy();
        tip.append("\n").append(Component.translatable(specialty.translationKey() + ".desc").withStyle(ChatFormatting.GRAY));
        for (Skill skill : specialty.skills()) {
            tip.append("\n").append(Component.literal("\u2022 ").append(Component.translatable(skill.translationKey()))
                    .withStyle(ChatFormatting.YELLOW));
        }
        if (locked) tip.append("\n").append(Component.translatable("screen.villagerarmy.training.warrant_locked").withStyle(ChatFormatting.RED));
        return tip;
    }

    private void send(RecruitManagePacket.Action action, int value) {
        ModNetwork.CHANNEL.sendToServer(new RecruitManagePacket(recruit.getId(), action, value));
    }

    @Override
    public void tick() {
        super.tick();
        if (!recruit.isAlive() || recruit.isRemoved() || minecraft.player == null || minecraft.player.distanceToSqr(recruit) > 64.0D) {
            onClose();
            return;
        }
        if (recruit.getTraining().packed() != builtTraining || recruit.getRank() != builtRank) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GuiDraw.panel(g, left, top, W, H);
        Training training = recruit.getTraining();
        Rank rank = recruit.getRank();

        Component title = Component.translatable("screen.villagerarmy.training.title", rank.abbreviation(), recruit.getBaseName());
        GuiDraw.fitted(g, font, title, left + 8, top + 7, W - 90, GuiDraw.TEXT);
        Component slots = Component.translatable("screen.villagerarmy.training.slots", training.skillCount(), Training.slots(rank));
        g.drawString(font, slots, left + W - 8 - font.width(slots), top + 7, GuiDraw.SERVICE_BLUE, false);
        GuiDraw.fitted(g, font, UnitInfo.describe(recruit), left + 8, top + 18, W - 16, GuiDraw.LABEL);

        g.drawString(font, Component.translatable("screen.villagerarmy.training.first"), left + 8, top + 31, GuiDraw.TEXT, false);
        if (training.primary() != null) {
            Component name = Component.translatable(training.primary().translationKey());
            g.drawString(font, name, left + W - 8 - font.width(name), top + 31, GuiDraw.GREEN, false);
        }
        g.drawString(font, Component.translatable("screen.villagerarmy.training.second"), left + 8, top + 73, GuiDraw.TEXT, false);
        if (training.second() != null) {
            Component name = Component.translatable(training.second().translationKey());
            g.drawString(font, name, left + W - 8 - font.width(name), top + 73, GuiDraw.GREEN, false);
        }

        g.drawString(font, Component.translatable("screen.villagerarmy.training.skills"), left + 8, top + 110, GuiDraw.TEXT, false);
        if (rows.isEmpty()) {
            GuiDraw.fitted(g, font, Component.translatable("screen.villagerarmy.training.pick_first"), left + 8, top + 124, W - 16, GuiDraw.LABEL);
        }
        for (SkillRow row : rows) {
            boolean known = training.has(row.skill);
            Component name = Component.literal(known ? "\u2714 " : "  ").append(Component.translatable(row.skill.translationKey()));
            GuiDraw.fitted(g, font, name, left + 10, row.y, W - 80, known ? GuiDraw.GREEN : GuiDraw.TEXT);
        }
        Component warrant = warrantLine(training, rank);
        if (warrant != null) GuiDraw.fitted(g, font, warrant, left + 8, top + H - 38, W - 16, GuiDraw.LABEL);
        super.render(g, mouseX, mouseY, partialTick);
    }

    /** A note on the warrant officer appointment, for a soldier who could be on its way to one. */
    @Nullable
    private static Component warrantLine(Training training, Rank rank) {
        if (rank.isWarrant()) {
            return Component.translatable("screen.villagerarmy.training.warrant_power",
                    Math.round((Training.power(rank) - 1.0F) * 100.0F));
        }
        if (rank.isOfficer()) return null;
        if (training.skillsIn(training.primary()) >= PromotionBoard.WARRANT_SKILLS) {
            return Component.translatable(rank.canBeAppointedWarrant() ? "screen.villagerarmy.training.warrant_ready"
                    : "screen.villagerarmy.training.warrant_rank");
        }
        return Component.translatable("screen.villagerarmy.training.warrant_hint", PromotionBoard.WARRANT_SKILLS);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** A square button showing a specialty's item, gold-framed when it's the one picked. */
    private static final class IconButton extends Button {
        private final ItemStack icon;
        private final boolean selected;

        IconButton(int x, int y, Specialty specialty, boolean selected, OnPress onPress) {
            super(x, y, 20, 20, Component.translatable(specialty.translationKey()), onPress, DEFAULT_NARRATION);
            this.icon = new ItemStack(specialty.icon());
            this.selected = selected;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            if (selected) g.fill(getX() - 1, getY() - 1, getX() + width + 1, getY() + height + 1, 0xFFE0B040);
            int color = !active ? 0xFF555555 : isHoveredOrFocused() ? 0xFF8A8A8A : 0xFF6B6B6B;
            g.fill(getX(), getY(), getX() + width, getY() + height, color);
            g.renderItem(icon, getX() + 2, getY() + 2);
            if (!active && !selected) {
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 250.0F);
                g.fill(getX(), getY(), getX() + width, getY() + height, 0x90202020);
                g.pose().popPose();
            }
        }
    }
}
