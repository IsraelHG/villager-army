package com.villagerarmy.client.screen;

import com.villagerarmy.client.RecruitRenderer;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Stat;
import com.villagerarmy.entity.trait.Trait;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared drawing for the mod's screens. Panels, slots, health, armor, food and the XP bar are all
 * drawn from the game's own GUI textures, so the screens look like vanilla ones and follow
 * whatever resource pack the player uses.
 */
public final class GuiDraw {
    private static final ResourceLocation PANEL_TEXTURE = new ResourceLocation("textures/gui/demo_background.png");
    private static final ResourceLocation INVENTORY_TEXTURE = new ResourceLocation("textures/gui/container/inventory.png");
    private static final ResourceLocation ICONS = new ResourceLocation("textures/gui/icons.png");

    public static final int TEXT = 0xFF404040;
    public static final int LABEL = 0xFF707070;
    public static final int RED = 0xFFAA0000;
    public static final int GREEN = 0xFF2E7D32;
    public static final int SERVICE_BLUE = 0xFF2A5DA8;
    public static final int DIVIDER = 0xFF8B8B8B;
    private static final int XP_TEXT = 0xFF80FF20;
    private static final int FRAME_DARK = 0xFF373737;
    private static final int FRAME_LIGHT = 0xFFFFFFFF;

    /** Horizontal offset from a stat label to its value. */
    public static final int VALUE_OFFSET = 44;
    /** Width of the vanilla XP bar. */
    public static final int XP_BAR_WIDTH = 182;
    private static final int ICON = 9;
    private static final int ICON_STEP = 8;
    /** Width of a row of ten armor or food icons; the health bar matches it. */
    private static final int STATUS_WIDTH = 9 * ICON_STEP + ICON;

    private GuiDraw() {}

    /** The standard grey window with rounded, bevelled edges. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.blitNineSliced(PANEL_TEXTURE, x, y, w, h, 4, 248, 166, 0, 0);
    }

    /** An item slot frame; (x, y) is where the item itself is drawn. */
    public static void slot(GuiGraphics g, int x, int y) {
        g.blit(INVENTORY_TEXTURE, x - 1, y - 1, 7, 83, 18, 18);
    }

    /** A sunken black box, like the one around the player in the inventory. */
    public static void sunken(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, FRAME_DARK);
        g.fill(x + 1, y + 1, x + w, y + h, FRAME_LIGHT);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF000000);
    }

    /** The recruit in a sunken box, turning to follow the mouse. */
    public static void entityPreview(GuiGraphics g, int x, int y, int w, int h, int scale, LivingEntity entity,
                                     int mouseX, int mouseY) {
        sunken(g, x, y, w, h);
        int cx = x + w / 2;
        int feet = y + h - 6;
        // Health bars and the like that other mods hang over a creature stay inside the box.
        g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        RecruitRenderer.withoutName(() -> InventoryScreen.renderEntityInInventoryFollowsMouse(g, cx, feet, scale,
                (float) (cx - mouseX), (float) (feet - scale * 1.5F - mouseY), entity));
        g.disableScissor();
    }

    /** A thin engraved line across a panel. */
    public static void divider(GuiGraphics g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, DIVIDER);
        g.fill(x, y + 1, x + w, y + 2, FRAME_LIGHT);
    }

    // ---------------------------------------------------------------- status icons

    /**
     * A heart and a bar with the numbers on it. Rows of hearts would run off the screen for a soldier
     * with a few hundred health.
     */
    public static void healthBar(GuiGraphics g, Font font, int x, int y, float health, float maxHealth) {
        g.blit(ICONS, x, y, 16, 0, ICON, ICON);
        g.blit(ICONS, x, y, 52, 0, ICON, ICON);
        int left = x + ICON + 2;
        int width = STATUS_WIDTH - ICON - 2;
        g.fill(left, y, left + width, y + ICON, FRAME_DARK);
        g.fill(left + 1, y + 1, left + width - 1, y + ICON - 1, 0xFF3A0E0E);
        int filled = Math.round((width - 2) * Mth.clamp(health / maxHealth, 0.0F, 1.0F));
        if (filled > 0) g.fillGradient(left + 1, y + 1, left + 1 + filled, y + ICON - 1, 0xFFE03030, 0xFFA01414);
        String text = (health > 0.0F ? Math.max(1, Math.round(health)) : 0) + " / " + Math.round(maxHealth);
        g.drawString(font, text, left + (width - font.width(text)) / 2, y + 1, 0xFFFFFFFF, true);
    }

    /** Hover text for the health bar: how much of it comes from levels and from rank. */
    public static List<Component> healthTooltip(RecruitEntity recruit) {
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("screen.villagerarmy.stat.health.value",
                String.format(Locale.ROOT, "%.1f", recruit.getHealth()), String.format(Locale.ROOT, "%.1f", recruit.getMaxHealth())));
        int level = recruit.getExperienceLevel();
        lines.add(Component.translatable("screen.villagerarmy.stat.health.level", level,
                number((level - 1) * recruit.getHealthPerLevel()), number(recruit.getHealthPerLevel())).withStyle(ChatFormatting.GRAY));
        if (recruit.getRankHealth() > 0.0D) {
            lines.add(Component.translatable("screen.villagerarmy.stat.health.rank", number(recruit.getRankHealth() * 100.0D))
                    .withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    /** Up to two decimals, and no more than it needs: 1.25, 2.5, 20. */
    public static String number(double value) {
        return new java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
    }

    /** Armor chestplate icons, ten of them, like the HUD. Draws nothing for 0 armor. */
    public static void armor(GuiGraphics g, int x, int y, int armor) {
        if (armor <= 0) return;
        for (int i = 0; i < 10; i++) {
            int u = i * 2 + 1 < armor ? 34 : i * 2 + 1 == armor ? 25 : 16;
            g.blit(ICONS, x + i * ICON_STEP, y, u, 9, ICON, ICON);
        }
    }

    /** Drumstick food icons, ten of them, like the HUD. */
    public static void food(GuiGraphics g, int x, int y, int food) {
        for (int i = 0; i < 10; i++) {
            int fx = x + i * ICON_STEP;
            g.blit(ICONS, fx, y, 16, 27, ICON, ICON);
            if (i * 2 + 1 < food) g.blit(ICONS, fx, y, 52, 27, ICON, ICON);
            else if (i * 2 + 1 == food) g.blit(ICONS, fx, y, 61, 27, ICON, ICON);
        }
    }

    /** The vanilla experience bar with the level number above it in green. */
    public static void xpBar(GuiGraphics g, Font font, int x, int y, float progress, int level) {
        g.blit(ICONS, x, y, 0, 64, XP_BAR_WIDTH, 5);
        int filled = (int) (Mth.clamp(progress, 0.0F, 1.0F) * (XP_BAR_WIDTH + 1));
        if (filled > 0) g.blit(ICONS, x, y, 0, 69, filled, 5);
        if (level > 0) {
            String text = Integer.toString(level);
            int tx = x + (XP_BAR_WIDTH - font.width(text)) / 2;
            int ty = y - 7;
            g.drawString(font, text, tx + 1, ty, 0xFF000000, false);
            g.drawString(font, text, tx - 1, ty, 0xFF000000, false);
            g.drawString(font, text, tx, ty + 1, 0xFF000000, false);
            g.drawString(font, text, tx, ty - 1, 0xFF000000, false);
            g.drawString(font, text, tx, ty, XP_TEXT, false);
        }
    }

    // ---------------------------------------------------------------- text

    /** "Label   value" in a stat column. */
    public static void stat(GuiGraphics g, Font font, int x, int y, Component label, Component value, int valueColor) {
        g.drawString(font, label, x, y, LABEL, false);
        g.drawString(font, value, x + VALUE_OFFSET, y, valueColor, false);
    }

    /** Draws text cut to fit {@code maxWidth}, with an ellipsis when it doesn't. */
    public static void fitted(GuiGraphics g, Font font, Component text, int x, int y, int maxWidth, int color) {
        String s = text.getString();
        if (font.width(s) > maxWidth) s = font.plainSubstrByWidth(s, maxWidth - font.width("...")) + "...";
        g.drawString(font, s, x, y, color, false);
    }

    /** Whether the mouse is inside the given rectangle. */
    public static boolean isOver(int mouseX, int mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // ---------------------------------------------------------------- traits and potential

    /** "Trait: Brave" with the trait name coloured; returns the width drawn. */
    public static int traitLine(GuiGraphics g, Font font, int x, int y, RecruitStats stats) {
        Component label = Component.translatable("screen.villagerarmy.stat.trait");
        g.drawString(font, label, x, y, LABEL, false);
        g.drawString(font, stats.trait().displayName(), x + VALUE_OFFSET, y, TEXT, false);
        return VALUE_OFFSET + font.width(stats.trait().displayName());
    }

    /**
     * The four grades, e.g. "VIT A+  STR B-  AGI S  AIM C", in one row or two. The stat the trait
     * raises is shown green, the one it lowers red. Grades line up in columns when split.
     *
     * @param perRow stats per row: 4 for one row, 2 for two
     * @return the height drawn
     */
    public static int potentialRow(GuiGraphics g, Font font, int x, int y, RecruitStats stats, int perRow) {
        // Room for the widest name and grade ("STR", "S+"), so the columns line up.
        int column = font.width("STR") + 2 + font.width("S+") + 5;
        Stat[] stats4 = Stat.values();
        for (int i = 0; i < stats4.length; i++) {
            Stat stat = stats4[i];
            int cx = x + (i % perRow) * column;
            int cy = y + (i / perRow) * 10;
            Component name = shortName(stat);
            int nameColor = stat == stats.trait().raised() ? GREEN : stat == stats.trait().lowered() ? RED : LABEL;
            g.drawString(font, name, cx, cy, nameColor, false);
            cx += font.width("STR") + 2;
            int potential = stats.potential(stat);
            Integer color = RecruitStats.gradeColor(potential).getColor();
            g.drawString(font, RecruitStats.grade(potential), cx, cy, 0xFF000000 | (color == null ? 0x404040 : color), false);
        }
        return ((stats4.length + perRow - 1) / perRow) * 10;
    }

    private static Component shortName(Stat stat) {
        return Component.translatable("stat.villagerarmy." + stat.name().toLowerCase(Locale.ROOT) + ".short");
    }

    /** Tooltip for the trait and potential rows: what each stat is and what it gives this recruit. */
    public static List<Component> statsTooltip(RecruitEntity recruit) {
        RecruitStats stats = recruit.getStats();
        List<Component> lines = new ArrayList<>();
        Trait trait = stats.trait();
        lines.add(trait.displayName().copy().withStyle(ChatFormatting.YELLOW));
        if (trait.raised() != null && trait.lowered() != null) {
            lines.add(Component.literal("+").append(trait.raised().displayName()).withStyle(ChatFormatting.GREEN)
                    .append(Component.literal("  -").append(trait.lowered().displayName()).withStyle(ChatFormatting.RED)));
        } else {
            lines.add(Component.translatable("screen.villagerarmy.trait.balanced").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.empty());
        lines.add(Component.translatable("screen.villagerarmy.potential").withStyle(ChatFormatting.GRAY));
        for (Stat stat : Stat.values()) {
            int potential = stats.potential(stat);
            MutableComponent line = stat.displayName().copy().append(": ")
                    .append(Component.literal(RecruitStats.grade(potential)).withStyle(RecruitStats.gradeColor(potential)))
                    .append(Component.literal(" (" + potential + "/" + RecruitStats.MAX_POTENTIAL + ")  ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(effect(recruit, stats, stat).withStyle(ChatFormatting.GRAY));
            lines.add(line);
        }
        return lines;
    }

    private static MutableComponent effect(RecruitEntity recruit, RecruitStats stats, Stat stat) {
        return switch (stat) {
            case VITALITY -> Component.translatable("screen.villagerarmy.potential.health", signed(stats.healthBonus(), 1),
                    number(recruit.getHealthPerLevel()));
            case STRENGTH -> Component.translatable("screen.villagerarmy.potential.attack", signed(stats.attackBonus(), 1));
            case AGILITY -> Component.translatable("screen.villagerarmy.potential.speed", signed(stats.speedBonus() * 100.0F, 0));
            case AIM -> Component.translatable("screen.villagerarmy.potential.aim",
                    signed((1.0F - stats.spreadMultiplier()) * 100.0F, 0));
        };
    }

    private static String signed(float value, int decimals) {
        String number = String.format(Locale.ROOT, "%." + decimals + "f", Math.abs(value));
        return (value < 0 ? "-" : "+") + number;
    }
}
