package com.villagerarmy.client.screen;

import com.villagerarmy.army.SoldierInfo;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.entity.trait.Stat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/** A column of the army list: how to draw it, and what clicking its header sorts by. */
enum ArmyColumn {
    LEVEL(22, s -> s.vitals().level() + s.vitals().xp(),
            (g, font, s, x, y, w) -> number(g, font, s.vitals().level(), x, y, w, ArmyListScreen.XP)),
    HEALTH(48, s -> s.vitals().health() / Math.max(1.0F, s.vitals().maxHealth()), ArmyColumn::drawHealth),
    FOOD(26, s -> s.vitals().food(),
            (g, font, s, x, y, w) -> number(g, font, s.vitals().food(), x, y, w, s.vitals().food() <= 6 ? ArmyListScreen.RED : ArmyListScreen.WHITE)),
    DOING(52, s -> s.state().ordinal() * 100 + s.service().mode().ordinal(),
            (g, font, s, x, y, w) -> centered(g, font, doing(s), x, y, w, doingColor(s))),

    ARMOR(32, s -> s.vitals().armor(), (g, font, s, x, y, w) -> number(g, font, s.vitals().armor(), x, y, w, ArmyListScreen.WHITE)),
    DAMAGE(40, s -> s.vitals().damage(), (g, font, s, x, y, w) -> number(g, font, s.vitals().damage(), x, y, w, ArmyListScreen.WHITE)),
    MAX_HEALTH(38, s -> s.vitals().maxHealth(),
            (g, font, s, x, y, w) -> number(g, font, Math.round(s.vitals().maxHealth()), x, y, w, ArmyListScreen.WHITE)),
    KILLS(28, s -> s.career().kills(), (g, font, s, x, y, w) -> number(g, font, s.career().kills(), x, y, w, ArmyListScreen.WHITE)),
    BATTLES(38, s -> s.career().battles(), (g, font, s, x, y, w) -> number(g, font, s.career().battles(), x, y, w, ArmyListScreen.WHITE)),

    GEAR(100, SoldierInfo::worstDurability, ArmyColumn::drawGear) {
        @Override
        List<Component> tooltip(SoldierInfo soldier, int offset, int width) {
            int slot = (offset - (width - 6 * GEAR_STEP) / 2) / GEAR_STEP;
            if (slot < 0 || slot >= soldier.gear().size() || soldier.gear().get(slot).item() == Items.AIR) return List.of();
            SoldierInfo.Gear piece = soldier.gear().get(slot);
            return List.of(new ItemStack(piece.item()).getHoverName(), Component.translatable("screen.villagerarmy.army.durability",
                    piece.durability()).withStyle(piece.durability() < 15 ? ChatFormatting.RED : ChatFormatting.GRAY));
        }
    },

    MEALS(34, s -> s.supplies().meals(),
            (g, font, s, x, y, w) -> number(g, font, s.supplies().meals(), x, y, w, s.supplies().meals() == 0 ? ArmyListScreen.RED : ArmyListScreen.WHITE)),
    ARROWS(38, s -> s.supplies().arrows(), (g, font, s, x, y, w) -> stock(g, font, s.supplies().arrows(), x, y, w)),
    BANDAGES(30, s -> s.supplies().bandages(), (g, font, s, x, y, w) -> stock(g, font, s.supplies().bandages(), x, y, w)),
    SPACE(30, s -> s.supplies().freeSlots(), (g, font, s, x, y, w) -> number(g, font, s.supplies().freeSlots(), x, y, w,
            s.supplies().freeSlots() == 0 ? ArmyListScreen.GOLD : ArmyListScreen.WHITE)),

    SPECIALTY(36, s -> s.skills().primary() == null ? -1 : s.skills().primary().ordinal(), ArmyColumn::drawSpecialty) {
        @Override
        List<Component> tooltip(SoldierInfo soldier, int offset, int width) {
            return trainingTooltip(soldier);
        }
    },
    SKILLS(30, s -> s.skills().skillCount(), (g, font, s, x, y, w) -> centered(g, font, Component.literal(s.skills().skillCount() + "/"
            + Training.slots(s.rank())), x, y, w, s.skills().canLearnMore(s.rank()) ? ArmyListScreen.GREEN : ArmyListScreen.WHITE)) {
        @Override
        List<Component> tooltip(SoldierInfo soldier, int offset, int width) {
            return trainingTooltip(soldier);
        }
    },
    VITALITY(20, s -> s.grades().potential(Stat.VITALITY), grade(Stat.VITALITY)),
    STRENGTH(20, s -> s.grades().potential(Stat.STRENGTH), grade(Stat.STRENGTH)),
    AGILITY(20, s -> s.grades().potential(Stat.AGILITY), grade(Stat.AGILITY)),
    AIM(20, s -> s.grades().potential(Stat.AIM), grade(Stat.AIM)),

    SERVICE(52, ArmyColumn::progress, ArmyColumn::drawService),
    DAYS(28, s -> s.career().days(), (g, font, s, x, y, w) -> number(g, font, s.career().days(), x, y, w, ArmyListScreen.WHITE));

    /** A page of the list: the columns shown together, those that matter most first. */
    enum Page {
        OVERVIEW(Items.WRITABLE_BOOK, LEVEL, HEALTH, FOOD, DOING),
        COMBAT(Items.IRON_SWORD, DAMAGE, ARMOR, KILLS, MAX_HEALTH, BATTLES),
        GEAR(Items.IRON_CHESTPLATE, ArmyColumn.GEAR),
        SUPPLIES(Items.BREAD, MEALS, ARROWS, SPACE, BANDAGES),
        SKILLS(Items.BOOK, SPECIALTY, ArmyColumn.SKILLS, VITALITY, STRENGTH, AGILITY, AIM),
        CAREER(Items.CLOCK, SERVICE, DAYS, BATTLES, KILLS);

        final Item icon;
        final List<ArmyColumn> columns;

        Page(Item icon, ArmyColumn... columns) {
            this.icon = icon;
            this.columns = List.of(columns);
        }

        Component title() {
            return Component.translatable("screen.villagerarmy.army.page." + name().toLowerCase(Locale.ROOT));
        }
    }

    interface Drawer {
        void draw(GuiGraphics g, Font font, SoldierInfo soldier, int x, int y, int width);
    }

    static final int GEAR_STEP = 16;

    private final int minWidth;
    final ToDoubleFunction<SoldierInfo> value;
    private final Drawer drawer;

    ArmyColumn(int minWidth, ToDoubleFunction<SoldierInfo> value, Drawer drawer) {
        this.minWidth = minWidth;
        this.value = value;
        this.drawer = drawer;
    }

    Component title() {
        return Component.translatable("screen.villagerarmy.army.column." + name().toLowerCase(Locale.ROOT));
    }

    Component description() {
        return Component.translatable("screen.villagerarmy.army.column." + name().toLowerCase(Locale.ROOT) + ".desc");
    }

    /** The least room it needs: its contents, or its title in this language. */
    int width(Font font) {
        return Math.max(minWidth, font.width(title()) + 4);
    }

    void draw(GuiGraphics g, Font font, SoldierInfo soldier, int x, int y, int width) {
        drawer.draw(g, font, soldier, x, y, width);
    }

    /** More about the cell the mouse is over, {@code offset} pixels into it. */
    List<Component> tooltip(SoldierInfo soldier, int offset, int width) {
        return List.of();
    }

    // ---------------------------------------------------------------- cells

    private static void centered(GuiGraphics g, Font font, Component text, int x, int y, int width, int color) {
        String s = text.getString();
        if (font.width(s) > width) s = font.plainSubstrByWidth(s, width - 4) + "..";
        g.drawString(font, s, x + (width - font.width(s)) / 2, y + 5, color, false);
    }

    private static void number(GuiGraphics g, Font font, double value, int x, int y, int width, int color) {
        String text = value == Math.rint(value) ? Long.toString((long) value) : String.format(Locale.ROOT, "%.1f", value);
        centered(g, font, Component.literal(text), x, y, width, color);
    }

    /** A number that's nothing to worry about when it's zero. */
    private static void stock(GuiGraphics g, Font font, int count, int x, int y, int width) {
        centered(g, font, Component.literal(count == 0 ? "-" : Integer.toString(count)), x, y, width, count == 0 ? ArmyListScreen.GREY : ArmyListScreen.WHITE);
    }

    private static void drawHealth(GuiGraphics g, Font font, SoldierInfo soldier, int x, int y, int width) {
        SoldierInfo.Vitals vitals = soldier.vitals();
        String text = Integer.toString(vitals.health() > 0.0F ? Math.max(1, Math.round(vitals.health())) : 0);
        bar(g, font, x + 2, y + 4, width - 4, vitals.health() / Math.max(1.0F, vitals.maxHealth()), 0xFFD02828, 0xFF3A0E0E, text);
    }

    private static void drawService(GuiGraphics g, Font font, SoldierInfo soldier, int x, int y, int width) {
        boolean top = soldier.career().next() == null;
        bar(g, font, x + 2, y + 4, width - 4, top ? 1.0F : progress(soldier), 0xFF2A5DA8, 0xFF10203A,
                top ? "-" : soldier.career().next().abbreviation() + " " + (int) (progress(soldier) * 100.0F) + "%");
    }

    /** Share of the merit the next rank asks for. */
    static float progress(SoldierInfo soldier) {
        return soldier.career().next() == null ? 1.0F
                : Mth.clamp((float) soldier.career().merit() / Math.max(1, soldier.career().next().meritRequired()), 0.0F, 1.0F);
    }

    /** A bar ten pixels tall with text on it. */
    static void bar(GuiGraphics g, Font font, int x, int y, int width, float share, int color, int back, String text) {
        g.fill(x, y, x + width, y + 10, 0xFF606060);
        g.fill(x + 1, y + 1, x + width - 1, y + 9, back);
        g.fill(x + 1, y + 1, x + 1 + Math.round((width - 2) * Mth.clamp(share, 0.0F, 1.0F)), y + 9, color);
        g.drawString(font, text, x + (width - font.width(text)) / 2, y + 1, 0xFFFFFFFF, true);
    }

    private static void drawGear(GuiGraphics g, Font font, SoldierInfo soldier, int x, int y, int width) {
        int left = x + (width - 6 * GEAR_STEP) / 2;
        for (int i = 0; i < soldier.gear().size(); i++) {
            SoldierInfo.Gear piece = soldier.gear().get(i);
            int ix = left + i * GEAR_STEP;
            if (piece.item() == Items.AIR) {
                g.fill(ix + 6, y + 8, ix + 10, y + 9, 0xFF505050);
                continue;
            }
            g.renderItem(new ItemStack(piece.item()), ix, y);
            if (piece.durability() >= 100) continue;
            // Like the game's own bar, but over the bottom edge of the row.
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.fill(ix + 2, y + 15, ix + 14, y + 17, 0xFF000000);
            g.fill(ix + 2, y + 15, ix + 2 + Math.max(1, Math.round(piece.durability() * 0.12F)), y + 16,
                    0xFF000000 | Mth.hsvToRgb(piece.durability() / 300.0F, 1.0F, 1.0F));
            g.pose().popPose();
        }
    }

    private static void drawSpecialty(GuiGraphics g, Font font, SoldierInfo soldier, int x, int y, int width) {
        Specialty first = soldier.skills().primary();
        Specialty second = soldier.skills().second();
        if (first == null) {
            centered(g, font, Component.literal("-"), x, y, width, ArmyListScreen.GREY);
            return;
        }
        int left = x + (width - (second == null ? 16 : 34)) / 2;
        g.renderItem(new ItemStack(first.icon()), left, y + 1);
        if (second != null) g.renderItem(new ItemStack(second.icon()), left + 18, y + 1);
    }

    private static Drawer grade(Stat stat) {
        return (g, font, soldier, x, y, width) -> {
            int potential = soldier.grades().potential(stat);
            Integer color = RecruitStats.gradeColor(potential).getColor();
            centered(g, font, Component.literal(RecruitStats.grade(potential)), x, y, width, 0xFF000000 | (color == null ? 0xFFFFFF : color));
        };
    }

    // ---------------------------------------------------------------- shared with the details

    /** What it's up to: fighting, wounded, or its movement order. */
    static Component doing(SoldierInfo soldier) {
        return soldier.state() == SoldierInfo.State.READY ? Component.translatable(soldier.service().mode().translationKey())
                : Component.translatable("screen.villagerarmy.army.state." + soldier.state().name().toLowerCase(Locale.ROOT));
    }

    static int doingColor(SoldierInfo soldier) {
        return switch (soldier.state()) {
            case WOUNDED -> ArmyListScreen.RED;
            case FIGHTING -> ArmyListScreen.GOLD;
            case AWAY, RESTING -> ArmyListScreen.GREY;
            case READY -> ArmyListScreen.WHITE;
        };
    }

    /** Specialties, skills and free slots. */
    static List<Component> trainingTooltip(SoldierInfo soldier) {
        Training training = soldier.skills();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("screen.villagerarmy.training").withStyle(ChatFormatting.GOLD));
        if (training.primary() == null) lines.add(Component.translatable("screen.villagerarmy.training.none").withStyle(ChatFormatting.GRAY));
        else lines.add(Component.translatable(training.primary().translationKey()).withStyle(ChatFormatting.YELLOW));
        if (training.second() != null) lines.add(Component.translatable(training.second().translationKey()).withStyle(ChatFormatting.YELLOW));
        for (Skill skill : training.skills()) {
            lines.add(Component.literal("  \u2022 ").append(Component.translatable(skill.translationKey())).withStyle(ChatFormatting.WHITE));
            lines.add(Component.literal("     ").append(Component.translatable(skill.translationKey() + ".desc")).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("screen.villagerarmy.training.slots", training.skillCount(), Training.slots(soldier.rank()))
                .withStyle(ChatFormatting.BLUE));
        return lines;
    }
}
