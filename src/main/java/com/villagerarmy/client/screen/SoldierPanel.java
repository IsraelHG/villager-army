package com.villagerarmy.client.screen;

import com.villagerarmy.army.SoldierDetails;
import com.villagerarmy.army.SoldierInfo;
import com.villagerarmy.army.SoldierNeed;
import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.client.ClientArmyCache;
import com.villagerarmy.client.RankInsignia;
import com.villagerarmy.client.UnitInfo;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.network.ArmyListActionPacket;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RecruitManagePacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The right side of the army list: one soldier close up, with its actual items, and buttons that lead to its
 * other screens. Hovering any part of it says more.
 */
final class SoldierPanel {
    static final int WIDTH = 150;
    private static final int PREVIEW_W = 34;
    private static final int PREVIEW_H = 42;
    private static final int RIGHT_X = 86;
    private static final int STEP = 16;
    private static final int STATS_Y = 45;
    private static final int GRADES_Y = 65;
    private static final int SKILLS_Y = 86;
    private static final int GEAR_Y = 96;
    private static final int PACK_Y = 114;
    private static final int LINES_Y = 135;
    private static final int BUTTON_W = 20;
    private static final int BUTTON_H = 16;

    private final ArmyListScreen screen;
    private final Font font = Minecraft.getInstance().font;
    private final List<IconButton> buttons = new ArrayList<>();
    private int x;
    private int y;
    private int height;
    @Nullable private SoldierInfo soldier;
    @Nullable private SoldierDetails details;

    /** A button with an item on it, and a tooltip that can change. */
    private static final class IconButton extends Button {
        private final ItemStack icon;
        private List<Component> tip = List.of();
        private boolean marked;

        IconButton(int x, int y, @Nullable ItemStack icon, String label, OnPress onPress) {
            super(x, y, BUTTON_W, BUTTON_H, Component.literal(label), onPress, DEFAULT_NARRATION);
            this.icon = icon;
        }

        void update(boolean active, boolean marked, Component name, Component description) {
            this.active = active;
            this.marked = marked;
            this.tip = List.of(name.copy().withStyle(ChatFormatting.GOLD), description.copy().withStyle(active ? ChatFormatting.GRAY : ChatFormatting.RED));
        }
    }

    SoldierPanel(ArmyListScreen screen) {
        this.screen = screen;
    }

    void layout(int x, int y, int height, Consumer<Button> add) {
        this.x = x;
        this.y = y;
        this.height = height;
        buttons.clear();
        button(add, new ItemStack(Items.CHEST), "", b -> screen.open());
        button(add, new ItemStack(Items.BOOK), "", b -> show(live -> new TrainingScreen(screen, live)));
        button(add, new ItemStack(Items.NETHER_STAR), "", b -> show(live -> new BuffScreen(screen, live)));
        button(add, new ItemStack(Items.IRON_HELMET), "", b -> show(live -> new UnitScreen(screen, live)));
        button(add, null, "+", b -> promote());
        button(add, new ItemStack(Items.SPYGLASS), "", b -> find());
        update();
    }

    private void button(Consumer<Button> add, @Nullable ItemStack icon, String label, Button.OnPress onPress) {
        IconButton button = new IconButton(x + 4 + buttons.size() * (BUTTON_W + 4), y + height - BUTTON_H, icon, label, onPress);
        buttons.add(button);
        add.accept(button);
    }

    void show(@Nullable SoldierInfo soldier, @Nullable SoldierDetails details) {
        this.soldier = soldier;
        this.details = soldier != null && details != null && details.id().equals(soldier.id()) ? details : null;
        update();
    }

    /** The soldier itself, if it's near enough for this client to know it. */
    @Nullable
    private RecruitEntity live() {
        Minecraft mc = Minecraft.getInstance();
        return soldier != null && soldier.entityId() >= 0 && mc.level != null
                && mc.level.getEntity(soldier.entityId()) instanceof RecruitEntity recruit && recruit.isAlive() ? recruit : null;
    }

    private void show(java.util.function.Function<RecruitEntity, net.minecraft.client.gui.screens.Screen> next) {
        RecruitEntity live = live();
        if (live != null) Minecraft.getInstance().setScreen(next.apply(live));
    }

    private void promote() {
        if (soldier != null && soldier.entityId() >= 0) {
            ModNetwork.CHANNEL.sendToServer(new RecruitManagePacket(soldier.entityId(), RecruitManagePacket.Action.PROMOTE, 0));
        }
    }

    private void find() {
        if (soldier == null) return;
        ModNetwork.CHANNEL.sendToServer(new ArmyListActionPacket(ArmyListActionPacket.Action.FIND, soldier.id()));
        screen.onClose();
    }

    boolean canOpen() {
        return soldier != null && soldier.entityId() >= 0 && soldier.state() != SoldierInfo.State.WOUNDED
                && soldier.place().distance() >= 0 && soldier.place().distance() <= ArmyListActionPacket.REACH;
    }

    private void update() {
        if (buttons.isEmpty()) return;
        for (IconButton button : buttons) button.visible = soldier != null;
        if (soldier == null) return;
        boolean near = live() != null;
        boolean here = soldier.entityId() >= 0;
        Component far = text("too_far");
        buttons.get(0).update(canOpen(), false, text("open"), text(canOpen() ? "open.tip" : "open.far"));
        buttons.get(1).update(near, near && (soldier.needs() & SoldierNeed.SKILL.bit()) != 0, Component.translatable("screen.villagerarmy.training"),
                near ? Component.translatable("screen.villagerarmy.training.tip") : far);
        buttons.get(2).update(near, false, Component.translatable("screen.villagerarmy.buffs"),
                near ? Component.translatable("screen.villagerarmy.buffs.tip") : far);
        buttons.get(3).visible = UnitPicks.limit(soldier.rank()) > 0;
        buttons.get(3).update(near, false, Component.translatable("screen.villagerarmy.unit"),
                near ? Component.translatable("screen.villagerarmy.unit.tip") : far);
        buttons.get(4).update(here && soldier.career().next() != null, (soldier.needs() & SoldierNeed.PROMOTION.bit()) != 0, text("promote"),
                !here ? far : Component.translatable("screen.villagerarmy.recruit.promote.tip"));
        buttons.get(5).update(here, false, text("find"), here ? text("find.tip") : far);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.villagerarmy.army." + key, args);
    }

    // ---------------------------------------------------------------- drawing

    void draw(GuiGraphics g, int mouseX, int mouseY) {
        if (soldier == null) {
            Component hint = text("pick");
            g.drawWordWrap(font, hint, x + 10, y + height / 2 - 10, WIDTH - 20, GuiDraw.LABEL);
            return;
        }
        SoldierInfo s = soldier;
        RecruitEntity live = live();
        if (live != null) {
            GuiDraw.entityPreview(g, x, y, PREVIEW_W, PREVIEW_H, 16, live, mouseX, mouseY);
        } else {
            GuiDraw.sunken(g, x, y, PREVIEW_W, PREVIEW_H);
            ResourceLocation insignia = RankInsignia.texture(s.rank());
            if (insignia != null) {
                g.blit(insignia, x + (PREVIEW_W - RankInsignia.WIDTH) / 2, y + (PREVIEW_H - RankInsignia.HEIGHT) / 2, 0.0F, 0.0F,
                        RankInsignia.WIDTH, RankInsignia.HEIGHT, RankInsignia.WIDTH, RankInsignia.HEIGHT);
            }
        }
        int tx = x + PREVIEW_W + 4;
        int tw = WIDTH - PREVIEW_W - 4;
        GuiDraw.fitted(g, font, Component.literal(s.name().isEmpty() ? s.title() : s.name()), tx, y + 1, tw, GuiDraw.TEXT);
        GuiDraw.fitted(g, font, Component.translatable(s.rank().translationKey()).append(" (" + s.rank().payGradeLabel() + ")"), tx, y + 12, tw, GuiDraw.LABEL);
        if (!s.isAway() || s.place().isKnown()) {
            GuiDraw.fitted(g, font, s.className(), tx, y + 23, tw, GuiDraw.LABEL);
            GuiDraw.fitted(g, font, text("level", s.vitals().level(), Math.round(s.vitals().xp() * 100.0F)), tx, y + 34, tw, GuiDraw.GREEN);
        }
        if (s.isAway() && !s.place().isKnown()) {
            g.drawWordWrap(font, text("unknown"), x + 2, y + STATS_Y + 6, WIDTH - 4, GuiDraw.LABEL);
            return;
        }

        // Health and food as on your own screen, and how it fights.
        GuiDraw.healthBar(g, font, x, y + STATS_Y, s.vitals().health(), s.vitals().maxHealth());
        GuiDraw.food(g, x, y + STATS_Y + 10, s.vitals().food());
        pair(g, "armor", number(s.vitals().armor()), STATS_Y);
        pair(g, "damage", number(s.vitals().damage()), STATS_Y + 10);
        pair(g, "rate", number(s.vitals().attackSpeed()), GRADES_Y);
        GuiDraw.potentialRow(g, font, x, y + GRADES_Y + 1, s.grades(), 2);
        GuiDraw.fitted(g, font, s.grades().trait().displayName(), x + RIGHT_X, y + GRADES_Y + 10, WIDTH - RIGHT_X, GuiDraw.TEXT);

        Training training = s.skills();
        Component trade = training.primary() == null ? text("no_specialty") : training.second() == null
                ? Component.translatable(training.primary().translationKey()) : Component.translatable(training.primary().translationKey())
                .append(", ").append(Component.translatable(training.second().translationKey()));
        String slots = training.skillCount() + "/" + Training.slots(s.rank());
        GuiDraw.fitted(g, font, trade, x, y + SKILLS_Y, WIDTH - font.width(slots) - 6, training.primary() == null ? GuiDraw.LABEL : GuiDraw.TEXT);
        g.drawString(font, slots, x + WIDTH - font.width(slots), y + SKILLS_Y, training.canLearnMore(s.rank()) ? GuiDraw.GREEN : GuiDraw.LABEL, false);

        if (s.isAway()) {
            drawLastSeen(g, s);
        } else {
            strip(g, GEAR_Y, 7);
            strip(g, PACK_Y, 9);
            if (details != null) {
                items(g, details.equipment(), GEAR_Y);
                items(g, details.backpack(), PACK_Y);
            }
            String meals = Integer.toString(s.supplies().meals());
            g.renderItem(new ItemStack(Items.BREAD), x + 7 * STEP + 6, y + GEAR_Y + 1);
            g.drawString(font, meals, x + WIDTH - font.width(meals), y + GEAR_Y + 5, s.supplies().meals() == 0 ? GuiDraw.RED : GuiDraw.TEXT, false);
            int bottom = y + height - BUTTON_H - 15;
            List<Component> lines = List.of(orders(s), live != null ? UnitInfo.describe(live) : leader(s), whereabouts(s));
            for (int i = 0; i < lines.size() && y + LINES_Y + i * 10 + 8 <= bottom; i++) {
                GuiDraw.fitted(g, font, lines.get(i), x, y + LINES_Y + i * 10, WIDTH, GuiDraw.LABEL);
            }
        }
        boolean top = s.career().next() == null;
        ArmyColumn.bar(g, font, x, y + height - BUTTON_H - 13, WIDTH, top ? 1.0F : ArmyColumn.progress(s), 0xFF2A5DA8, 0xFF10203A,
                (top ? Component.translatable("screen.villagerarmy.stat.merit.short", s.career().merit())
                        : text("next", s.career().next().abbreviation(), s.career().merit(), s.career().next().meritRequired())).getString());
    }

    private void drawLastSeen(GuiGraphics g, SoldierInfo s) {
        g.drawString(font, text("last_seen"), x, y + GEAR_Y + 6, GuiDraw.TEXT, false);
        GuiDraw.fitted(g, font, Component.literal(dimension(s.place().dimension())), x, y + GEAR_Y + 17, WIDTH, GuiDraw.LABEL);
        GuiDraw.fitted(g, font, Component.literal(s.place().pos().toShortString()), x, y + GEAR_Y + 28, WIDTH, GuiDraw.SERVICE_BLUE);
        GuiDraw.fitted(g, font, ago(s), x, y + GEAR_Y + 39, WIDTH, GuiDraw.LABEL);
    }

    private static Component ago(SoldierInfo s) {
        Minecraft mc = Minecraft.getInstance();
        long minutes = mc.level == null ? 0L : Math.max(0L, mc.level.getGameTime() - s.place().seen()) / 1200L;
        return minutes < 1L ? text("ago.now") : minutes < 60L ? text("ago.minutes", minutes) : text("ago.hours", minutes / 60L);
    }

    private void pair(GuiGraphics g, String key, String value, int dy) {
        GuiDraw.fitted(g, font, text("column." + key), x + RIGHT_X, y + dy, WIDTH - RIGHT_X - font.width(value) - 2, GuiDraw.LABEL);
        g.drawString(font, value, x + WIDTH - font.width(value), y + dy, GuiDraw.TEXT, false);
    }

    private static String number(float value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : String.format(Locale.ROOT, "%.1f", value);
    }

    private void strip(GuiGraphics g, int dy, int slots) {
        g.fill(x, y + dy, x + slots * STEP + 2, y + dy + STEP + 2, 0xFF373737);
        for (int i = 0; i < slots; i++) g.fill(x + 1 + i * STEP, y + dy + 1, x + i * STEP + STEP, y + dy + STEP + 1, 0xFF8B8B8B);
    }

    private void items(GuiGraphics g, List<ItemStack> stacks, int dy) {
        for (int i = 0; i < stacks.size() && i < 9; i++) {
            g.renderItem(stacks.get(i), x + 1 + i * STEP, y + dy + 1);
            g.renderItemDecorations(font, stacks.get(i), x + 1 + i * STEP, y + dy + 1);
        }
    }

    private static Component orders(SoldierInfo s) {
        Component doing = ArmyColumn.doing(s);
        return s.state() == SoldierInfo.State.READY ? text("orders", doing, Component.translatable(s.service().stance().translationKey())) : doing;
    }

    private static Component leader(SoldierInfo s) {
        return s.service().under() > 0 ? text("leads", s.service().under())
                : s.service().leader().isEmpty() ? Component.translatable("screen.villagerarmy.unit.none") : text("under", s.service().leader());
    }

    private static Component whereabouts(SoldierInfo s) {
        return s.place().distance() < 0 ? Component.literal(dimension(s.place().dimension()) + " " + s.place().pos().toShortString())
                : Component.translatable("screen.villagerarmy.unit.tip.distance", s.place().distance());
    }

    /** "minecraft:the_nether" as "The Nether". */
    private static String dimension(String id) {
        StringBuilder name = new StringBuilder();
        for (String word : id.substring(id.indexOf(':') + 1).split("[_/]")) {
            if (word.isEmpty()) continue;
            if (!name.isEmpty()) name.append(' ');
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    /** What goes on top of everything: button icons, then hover text. */
    void drawOver(GuiGraphics g, int mouseX, int mouseY) {
        IconButton hovered = null;
        for (IconButton button : buttons) {
            if (!button.visible) continue;
            if (button.icon != null) g.renderItem(button.icon, button.getX() + 2, button.getY());
            if (button.marked || !button.active) {
                g.pose().pushPose();
                g.pose().translate(0.0F, 0.0F, 250.0F);
                if (!button.active) g.fill(button.getX(), button.getY(), button.getX() + BUTTON_W, button.getY() + BUTTON_H, 0x90404040);
                else g.drawString(font, "!", button.getX() + 16, button.getY() - 1, 0xFFFFD040, true);
                g.pose().popPose();
            }
            if (GuiDraw.isOver(mouseX, mouseY, button.getX(), button.getY(), BUTTON_W, BUTTON_H)) hovered = button;
        }
        if (soldier == null) return;
        if (hovered != null) {
            g.renderComponentTooltip(font, hovered.tip, mouseX, mouseY);
            return;
        }
        ItemStack item = itemAt(mouseX, mouseY);
        if (!item.isEmpty()) {
            g.renderTooltip(font, item, mouseX, mouseY);
            return;
        }
        List<Component> lines = tooltip(mouseX, mouseY);
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private ItemStack itemAt(int mouseX, int mouseY) {
        if (details == null || soldier.isAway()) return ItemStack.EMPTY;
        int slot = (mouseX - x - 1) / STEP;
        if (GuiDraw.isOver(mouseX, mouseY, x + 1, y + GEAR_Y, 7 * STEP, 18) && slot < details.equipment().size()) return details.equipment().get(slot);
        if (GuiDraw.isOver(mouseX, mouseY, x + 1, y + PACK_Y, 9 * STEP, 18) && slot < details.backpack().size()) return details.backpack().get(slot);
        return ItemStack.EMPTY;
    }

    private List<Component> tooltip(int mouseX, int mouseY) {
        SoldierInfo s = soldier;
        if (s.isAway() && !s.place().isKnown()) return List.of();
        RecruitEntity live = live();
        if (over(mouseX, mouseY, 0, 0, WIDTH, PREVIEW_H)) return needs(s);
        if (over(mouseX, mouseY, 0, STATS_Y, RIGHT_X - 4, 20)) {
            List<Component> lines = live != null ? GuiDraw.healthTooltip(live) : new ArrayList<>();
            lines.add(Component.translatable("screen.villagerarmy.stat.food.value", s.vitals().food()));
            return lines;
        }
        if (over(mouseX, mouseY, RIGHT_X, STATS_Y, WIDTH - RIGHT_X, 30)) {
            return List.of(text("tip.damage", number(s.vitals().damage()), number(s.vitals().attackSpeed())),
                    Component.translatable("screen.villagerarmy.stat.armor.value", number(s.vitals().armor())),
                    text("tip.knockback", Math.round(s.vitals().knockbackResistance() * 100.0F)));
        }
        if (live != null && over(mouseX, mouseY, 0, GRADES_Y, WIDTH, 20)) return GuiDraw.statsTooltip(live);
        if (over(mouseX, mouseY, 0, SKILLS_Y - 1, WIDTH, 10)) return ArmyColumn.trainingTooltip(s);
        if (details != null && over(mouseX, mouseY, 0, height - BUTTON_H - 13, WIDTH, 10)) {
            return RecordTooltip.of(s.career().merit(), details.form(), details::total, details.next(), details.checks(), details.freeSlots(),
                    details.armySize(), details.needsApproval());
        }
        if (!s.isAway() && over(mouseX, mouseY, 0, LINES_Y - 1, WIDTH, height - BUTTON_H - 15 - LINES_Y)) {
            List<Component> lines = new ArrayList<>(List.of(orders(s), live != null ? UnitInfo.describe(live) : leader(s)));
            String group = s.service().group() == 0 ? null : ClientArmyCache.groupName(s.service().group());
            if (group != null) lines.add(Component.translatable("screen.villagerarmy.recruit.group", group));
            lines.add(whereabouts(s));
            lines.add(Component.literal(dimension(s.place().dimension()) + " " + s.place().pos().toShortString()).withStyle(ChatFormatting.GRAY));
            return lines;
        }
        return List.of();
    }

    /** What the soldier needs, one line each; nothing if it's fine. */
    static List<Component> needs(SoldierInfo soldier) {
        List<Component> lines = new ArrayList<>();
        for (SoldierNeed need : SoldierNeed.in(soldier.needs())) {
            lines.add(Component.translatable(need.translationKey()).withStyle(need.color()));
        }
        return lines;
    }

    private boolean over(int mouseX, int mouseY, int dx, int dy, int w, int h) {
        return GuiDraw.isOver(mouseX, mouseY, x + dx, y + dy, w, h);
    }
}
