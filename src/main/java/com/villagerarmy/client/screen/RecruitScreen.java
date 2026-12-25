package com.villagerarmy.client.screen;

import com.villagerarmy.army.PromotionRequirements;
import com.villagerarmy.client.ClientArmyCache;
import com.villagerarmy.client.RankInsignia;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.client.UnitInfo;
import com.villagerarmy.army.Achievement;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.entity.skill.Skill;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.menu.RecruitMenu;
import com.villagerarmy.network.IssueOrderPacket;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RecruitManagePacket;
import com.villagerarmy.order.OrderType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Locale;

/**
 * A hired recruit's screen, opened with crouch + right-click: armor beside the recruit, hearts,
 * armor, food, trait and potential on the right, order buttons, the XP bar, then the backpack
 * and your inventory.
 */
public class RecruitScreen extends AbstractContainerScreen<RecruitMenu> {
    private static final int WIDTH = 230;
    private static final int HEIGHT = 269;
    private static final int PREVIEW_X = 27;
    private static final int PREVIEW_W = 62;
    private static final int PREVIEW_H = 86;
    private static final int STATS_X = 112;
    private static final int STATS_W = WIDTH - STATS_X - 8;
    private static final int BUTTONS_Y = 110;
    private static final int HEARTS_Y = RecruitMenu.TOP_Y + 11;
    private static final int XP_X = (WIDTH - GuiDraw.XP_BAR_WIDTH) / 2;
    private static final int XP_Y = 137;

    private Button modeButton;
    private Button stanceButton;
    private Button trainingButton;
    private static final int UNIT_X = 140;
    private static final int UNIT_W = 36;
    private Stance tooltipStance;
    private Component tooltipWard;
    /** Room at the end of the rank line for the promote and demote buttons. */
    private static final int RANK_BUTTONS_W = 26;
    /** Width of the merit label, for its hover area. */
    private int meritWidth;
    /** Where the text stats start, under the hearts, armor and food rows (they vary in height). */
    private int statsTop = HEARTS_Y + 32;

    /** The inventory screen for one of the player's own recruits. */
    public RecruitScreen(RecruitMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.inventoryLabelX = RecruitMenu.GRID_X;
        this.inventoryLabelY = RecruitMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        int y = topPos + BUTTONS_Y;
        modeButton = addRenderableWidget(Button.builder(Component.empty(), b -> cycleMode())
                .bounds(leftPos + 8, y, 64, 16)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.recruit.mode.tip"))).build());
        stanceButton = addRenderableWidget(Button.builder(Component.empty(), b -> cycleStance())
                .bounds(leftPos + 74, y, 64, 16)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.recruit.stance.tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.recruit.dismiss"), b -> dismiss())
                .bounds(leftPos + 178, y, 44, 16)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.recruit.dismiss.tip"))).build());
        // Promote and demote, at the end of the rank line: the commander's own decisions.
        int rankButtonsX = leftPos + WIDTH - 8 - RANK_BUTTONS_W + 2;
        addRenderableWidget(Button.builder(Component.literal("+"), b -> promote())
                .bounds(rankButtonsX, topPos + RecruitMenu.TOP_Y - 2, 11, 11)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.recruit.promote.tip"))).build());
        addRenderableWidget(Button.builder(Component.literal("-"), b -> demote())
                .bounds(rankButtonsX + 12, topPos + RecruitMenu.TOP_Y - 2, 11, 11)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.recruit.demote.tip"))).build());
        // Training, at the left end of the XP bar.
        trainingButton = addRenderableWidget(Button.builder(Component.empty(), b -> openTraining())
                .bounds(leftPos + 6, topPos + XP_Y - 9, 16, 16).build());
        tooltipStance = null;
        tooltipWard = null;
        updateButtons();
        // Fresh group names for the group box.
        ModNetwork.CHANNEL.sendToServer(new com.villagerarmy.network.RequestArmySummaryPacket());
    }

    /** Clicking the unit box moves the soldier to the next of your groups (or back out of them); right-click goes back. */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null && GuiDraw.isOver((int) mouseX, (int) mouseY, leftPos + UNIT_X, topPos + BUTTONS_Y, UNIT_W, 16)
                && (button == 0 || button == 1)) {
            List<Integer> ids = new java.util.ArrayList<>();
            ids.add(0);
            for (var group : ClientArmyCache.groups()) ids.add(group.id());
            int at = Math.max(0, ids.indexOf(recruit.getCustomGroup()));
            int next = ids.get(Math.floorMod(at + (button == 0 ? 1 : -1), ids.size()));
            ModNetwork.CHANNEL.sendToServer(new RecruitManagePacket(recruit.getId(), RecruitManagePacket.Action.SET_GROUP, next));
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void openTraining() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null) minecraft.setScreen(new TrainingScreen(this, recruit));
    }

    private void order(OrderType order) {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null) ModNetwork.CHANNEL.sendToServer(new IssueOrderPacket(order, 0, recruit.getId()));
    }

    private void cycleMode() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit == null) return;
        order(switch (recruit.getMode()) {
            case FOLLOW -> OrderType.HOLD;
            case HOLD -> OrderType.PATROL;
            case PATROL -> OrderType.WANDER;
            case WANDER, PROTECT, ROUTE, SUPPLY -> OrderType.FOLLOW;
        });
    }

    private void cycleStance() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit == null) return;
        order(switch (recruit.getStance()) {
            case PASSIVE -> OrderType.DEFENSIVE;
            case DEFENSIVE -> OrderType.AGGRESSIVE;
            case AGGRESSIVE -> OrderType.RAID;
            case RAID -> OrderType.PASSIVE;
        });
    }

    /** Needs Shift held, so a stray click can't throw away a soldier. */
    private void dismiss() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit == null || !hasShiftDown()) return;
        ModNetwork.CHANNEL.sendToServer(new RecruitManagePacket(recruit.getId(), RecruitManagePacket.Action.DISMISS, 0));
        onClose();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateButtons();
    }

    private void updateButtons() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit == null || modeButton == null) return;
        MovementMode mode = recruit.getMode();
        Stance stance = recruit.getStance();
        modeButton.setMessage(Component.translatable(mode.translationKey()));
        Component ward = mode == MovementMode.PROTECT ? recruit.getWardName() : null;
        if (!java.util.Objects.equals(ward, tooltipWard)) {
            tooltipWard = ward;
            Component tip = Component.translatable("screen.villagerarmy.recruit.mode.tip");
            modeButton.setTooltip(Tooltip.create(ward == null ? tip
                    : Component.translatable("screen.villagerarmy.recruit.mode.protect", ward).append("\n").append(tip)));
        }
        stanceButton.setMessage(Component.translatable(stance.translationKey()));
        if (stance != tooltipStance) {
            tooltipStance = stance;
            stanceButton.setTooltip(Tooltip.create(Component.translatable("order.villagerarmy." + stance.name().toLowerCase(Locale.ROOT) + ".desc")
                .append("\n").append(Component.translatable("screen.villagerarmy.recruit.stance.tip"))));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        Slot quiver = menu.slots.get(RecruitMenu.QUIVER_SLOT);
        if (quiver.isActive() && !quiver.hasItem() && menu.getCarried().isEmpty() && isHovering(quiver.x, quiver.y, 16, 16, mouseX, mouseY)) {
            g.renderComponentTooltip(font, List.of(Component.translatable("screen.villagerarmy.recruit.quiver"),
                    Component.translatable("screen.villagerarmy.recruit.quiver.tip").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        }
        renderStatTooltips(g, mouseX, mouseY);
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null && trainingButton != null) drawTrainingButton(g, recruit, mouseX, mouseY);
        if (recruit != null && GuiDraw.isOver(mouseX, mouseY, leftPos + UNIT_X, topPos + BUTTONS_Y, UNIT_W, 16)) {
            String group = recruit.getCustomGroup() == 0 ? null : ClientArmyCache.groupName(recruit.getCustomGroup());
            g.renderComponentTooltip(font, List.of(
                    Component.translatable("screen.villagerarmy.recruit.unit", Component.translatable(recruit.getUnitType().translationKey())),
                    group == null ? Component.translatable("screen.villagerarmy.recruit.group.none").withStyle(ChatFormatting.YELLOW)
                            : Component.translatable("screen.villagerarmy.recruit.group", group).withStyle(ChatFormatting.YELLOW),
                    Component.translatable("screen.villagerarmy.recruit.unit.tip").withStyle(ChatFormatting.GRAY),
                    Component.translatable("screen.villagerarmy.recruit.group.tip").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        GuiDraw.panel(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (!slot.isActive()) continue;
            GuiDraw.slot(g, leftPos + slot.x, topPos + slot.y);
        }
        RecruitEntity recruit = menu.getRecruit();
        if (recruit == null) return;
        GuiDraw.entityPreview(g, leftPos + PREVIEW_X, topPos + RecruitMenu.TOP_Y - 1, PREVIEW_W, PREVIEW_H, 32,
                recruit, mouseX, mouseY);
        // Rank insignia in the top corner of the preview, as on a uniform sleeve.
        ResourceLocation insignia = RankInsignia.texture(recruit.getRank());
        if (insignia != null) {
            g.blit(insignia, leftPos + PREVIEW_X + PREVIEW_W - RankInsignia.WIDTH - 2, topPos + RecruitMenu.TOP_Y + 1,
                    0.0F, 0.0F, RankInsignia.WIDTH, RankInsignia.HEIGHT, RankInsignia.WIDTH, RankInsignia.HEIGHT);
        }

        // Unit type, next to the order buttons. It follows the recruit's gear.
        GuiDraw.sunken(g, leftPos + UNIT_X, topPos + BUTTONS_Y, UNIT_W, 16);
        g.renderItem(new ItemStack(recruit.getUnitType().icon()), leftPos + UNIT_X + (UNIT_W - 16) / 2, topPos + BUTTONS_Y);
        // The first letter of its group, if it's in one of yours.
        String group = recruit.getCustomGroup() == 0 ? null : ClientArmyCache.groupName(recruit.getCustomGroup());
        if (group != null && !group.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 200.0F);
            g.drawString(font, group.substring(0, 1).toUpperCase(java.util.Locale.ROOT), leftPos + UNIT_X + UNIT_W - 7,
                    topPos + BUTTONS_Y + 8, 0xFFFFD45A, true);
            g.pose().popPose();
        }

        // Status column: health, then armor and food the way the HUD shows your own.
        int x = leftPos + STATS_X;
        int y = topPos + HEARTS_Y;
        GuiDraw.healthBar(g, font, x, y, recruit.getHealth(), recruit.getMaxHealth());
        y += 10;
        int armor = Math.round(menu.getData(RecruitMenu.DATA_ARMOR_TENTHS) / 10.0F);
        if (armor > 0) {
            GuiDraw.armor(g, x, y, armor);
            y += 10;
        }
        GuiDraw.food(g, x, y, menu.getData(RecruitMenu.DATA_FOOD));
        statsTop = y - topPos + 12;

        GuiDraw.xpBar(g, font, leftPos + XP_X, topPos + XP_Y, menu.getData(RecruitMenu.DATA_XP_PROGRESS) / 1000.0F,
                menu.getData(RecruitMenu.DATA_XP_LEVEL));
    }

    /**
     * The training button shows the soldier's specialty (a book before it has one) and a gold mark
     * when it has a skill slot to fill; hovering lists its training and its unit.
     */
    private void drawTrainingButton(GuiGraphics g, RecruitEntity recruit, int mouseX, int mouseY) {
        Training training = recruit.getTraining();
        ItemStack icon = new ItemStack(training.primary() == null ? Items.BOOK : training.primary().icon());
        g.renderItem(icon, trainingButton.getX(), trainingButton.getY());
        if (training.canLearnMore(recruit.getRank())) {
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 300.0F);
            g.drawString(font, "!", trainingButton.getX() + 12, trainingButton.getY() - 1, 0xFFFFD040, true);
            g.pose().popPose();
        }
        if (!trainingButton.isHovered() || !menu.getCarried().isEmpty()) return;
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("screen.villagerarmy.training").withStyle(ChatFormatting.GOLD));
        lines.add(training.primary() == null ? Component.translatable("screen.villagerarmy.training.none").withStyle(ChatFormatting.GRAY)
                : Component.translatable(training.primary().translationKey()).withStyle(ChatFormatting.YELLOW));
        if (training.second() != null) {
            lines.add(Component.translatable(training.second().translationKey()).withStyle(ChatFormatting.YELLOW));
        }
        for (Skill skill : training.skills()) {
            lines.add(Component.literal("  \u2022 ").append(Component.translatable(skill.translationKey())).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("screen.villagerarmy.training.slots", training.skillCount(), Training.slots(recruit.getRank()))
                .withStyle(ChatFormatting.BLUE));
        lines.add(UnitInfo.describe(recruit).copy().withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("screen.villagerarmy.training.tip").withStyle(ChatFormatting.DARK_GRAY));
        g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    /** Hover text for the hearts, the trait and potential rows, and the XP bar. */
    private void renderStatTooltips(GuiGraphics g, int mouseX, int mouseY) {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit == null || !menu.getCarried().isEmpty()) return;
        int x = leftPos + STATS_X;
        if (GuiDraw.isOver(mouseX, mouseY, x, topPos + HEARTS_Y, STATS_W, statsTop - HEARTS_Y - 2)) {
            List<Component> lines = GuiDraw.healthTooltip(recruit);
            lines.add(Component.translatable("screen.villagerarmy.stat.armor.value",
                    String.format(Locale.ROOT, "%.0f", menu.getData(RecruitMenu.DATA_ARMOR_TENTHS) / 10.0F)));
            lines.add(Component.translatable("screen.villagerarmy.stat.food.value", menu.getData(RecruitMenu.DATA_FOOD)));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (GuiDraw.isOver(mouseX, mouseY, x, topPos + RecruitMenu.TOP_Y - 1, STATS_W - RANK_BUTTONS_W, 10)) {
            g.renderComponentTooltip(font, rankTooltip(recruit), mouseX, mouseY);
        } else if (GuiDraw.isOver(mouseX, mouseY, x, topPos + statsTop + 11, STATS_W, 31)) {
            g.renderComponentTooltip(font, GuiDraw.statsTooltip(recruit), mouseX, mouseY);
        } else if (GuiDraw.isOver(mouseX, mouseY, leftPos + WIDTH - 8 - meritWidth, topPos + RecruitMenu.BACKPACK_Y - 12, meritWidth, 10)) {
            g.renderComponentTooltip(font, serviceRecordTooltip(recruit), mouseX, mouseY);
        } else if (GuiDraw.isOver(mouseX, mouseY, leftPos + XP_X, topPos + XP_Y - 8, GuiDraw.XP_BAR_WIDTH, 13)) {
            g.renderComponentTooltip(font, List.of(
                    Component.translatable("screen.villagerarmy.stat.level.value", menu.getData(RecruitMenu.DATA_XP_LEVEL),
                            menu.getData(RecruitMenu.DATA_XP_PROGRESS) / 10),
                    Component.translatable("screen.villagerarmy.stat.level.gives", GuiDraw.number(recruit.getHealthPerLevel()))
                            .withStyle(ChatFormatting.GRAY),
                    Component.translatable("screen.villagerarmy.stat.merit.value", menu.merit())
                            .withStyle(ChatFormatting.BLUE)),
                    mouseX, mouseY);
        }
    }

    /** The soldier's rank, and what it adds. */
    private List<Component> rankTooltip(RecruitEntity recruit) {
        Rank rank = recruit.getRank();
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable(rank.translationKey()).append(" (" + rank.payGradeLabel() + ")").withStyle(ChatFormatting.GOLD));
        if (rank.steps() > 0) {
            lines.add(Component.translatable("screen.villagerarmy.rank.gives", GuiDraw.number(menu.getData(RecruitMenu.DATA_RANK_DAMAGE) / 100.0D),
                    GuiDraw.number(recruit.getRankArmor() * 100.0D), GuiDraw.number(recruit.getRankHealth() * 100.0D)).withStyle(ChatFormatting.GRAY));
            lines.add(ClassBonus.KNOCKBACK_RESISTANCE.describe(menu.getData(RecruitMenu.DATA_RANK_KNOCKBACK) / 10.0D).withStyle(ChatFormatting.GRAY));
            Component trade = ClassBonus.describeAll(menu.classBonuses());
            if (!trade.getString().isEmpty()) {
                lines.add(Component.translatable("screen.villagerarmy.rank.class", recruit.getRecruitClassName(), trade).withStyle(ChatFormatting.AQUA));
            }
        }
        return lines;
    }

    /** The whole service record, and what the next rank still needs (green when met). */
    private List<Component> serviceRecordTooltip(RecruitEntity recruit) {
        List<Component> lines = new java.util.ArrayList<>();
        lines.add(Component.translatable("screen.villagerarmy.record.title").withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("screen.villagerarmy.record.merit", menu.merit(),
                menu.getData(RecruitMenu.DATA_FORM)));
        // Every achievement it has, deeds first, then awards.
        for (Achievement achievement : Achievement.values()) {
            int total = menu.achievementTotal(achievement);
            if (total <= 0 || achievement.kind() == Achievement.Kind.SERVICE) continue;
            lines.add(Component.translatable("screen.villagerarmy.record.deed", Component.translatable(achievement.translationKey()), total)
                    .withStyle(achievement.kind() == Achievement.Kind.AWARD ? ChatFormatting.AQUA : ChatFormatting.GRAY));
        }
        Rank next = menu.target();
        if (next == null) {
            lines.add(Component.translatable("screen.villagerarmy.record.top").withStyle(ChatFormatting.GRAY));
            return lines;
        }
        lines.add(Component.translatable("screen.villagerarmy.record.next", Component.translatable(next.translationKey()),
                next.payGradeLabel()).withStyle(ChatFormatting.YELLOW));
        int free = menu.getData(RecruitMenu.DATA_SLOTS_FREE);
        for (PromotionRequirements.Check check : menu.checks()) {
            lines.add(need(check.kind().translationKey(), check.met(), check.have(), check.need()));
        }
        if (free == RecruitMenu.SLOTS_UNLIMITED) {
            lines.add(need("screen.villagerarmy.record.slots_any", true));
        } else {
            int army = menu.getData(RecruitMenu.DATA_ARMY_SIZE);
            lines.add(need("screen.villagerarmy.record.slots", free > 0, free, next.slots(army), army));
        }
        if (menu.targetNeedsApproval()) {
            lines.add(Component.translatable("screen.villagerarmy.record.approval").withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.translatable("screen.villagerarmy.record.hint").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    private static Component need(String key, boolean met, Object... args) {
        return Component.literal(met ? "  \u2714 " : "  \u2716 ").append(Component.translatable(key, args))
                .withStyle(met ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private void promote() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null) {
            ModNetwork.CHANNEL.sendToServer(new RecruitManagePacket(recruit.getId(), RecruitManagePacket.Action.PROMOTE, 0));
        }
    }

    /** Needs Shift held, like dismissing. */
    private void demote() {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null && hasShiftDown()) {
            ModNetwork.CHANNEL.sendToServer(new RecruitManagePacket(recruit.getId(), RecruitManagePacket.Action.DEMOTE, 0));
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        RecruitEntity recruit = menu.getRecruit();
        if (recruit != null) {
            GuiDraw.fitted(g, font, recruit.getDisplayName(), 8, 7, 130, GuiDraw.TEXT);
            Component className = recruit.getRecruitClassName();
            int classWidth = Math.min(font.width(className), 80);
            GuiDraw.fitted(g, font, className, WIDTH - 8 - classWidth, 7, 80, GuiDraw.LABEL);

            // Full rank and pay grade, e.g. "Specialist (E-4)"; the abbreviation when the name is too long.
            Rank rankInfo = recruit.getRank();
            Component rank = Component.translatable(rankInfo.translationKey()).append(" (" + rankInfo.payGradeLabel() + ")");
            if (font.width(rank) > STATS_W - RANK_BUTTONS_W) {
                rank = Component.literal(rankInfo.abbreviation() + " (" + rankInfo.payGradeLabel() + ")");
            }
            GuiDraw.fitted(g, font, rank, STATS_X, RecruitMenu.TOP_Y, STATS_W - RANK_BUTTONS_W, GuiDraw.TEXT);

            int y = statsTop;
            GuiDraw.stat(g, font, STATS_X, y, Component.translatable("screen.villagerarmy.stat.attack"), Component.literal(
                    String.format(Locale.ROOT, "%.1f  (%.1f/s)", menu.getData(RecruitMenu.DATA_ATTACK_TENTHS) / 10.0F,
                    recruit.getAttributeValue(Attributes.ATTACK_SPEED))), GuiDraw.TEXT);
            y += 11;
            GuiDraw.traitLine(g, font, STATS_X, y, recruit.getStats());
            y += 11;
            // Two rows here: four grades like "S+" don't fit across this column.
            GuiDraw.potentialRow(g, font, STATS_X, y, recruit.getStats(), 2);

            // Service XP toward the next rank, e.g. "Service 32/50".
            Rank nextRank = menu.target() != null ? menu.target() : rankInfo.displayNext();
            int merit = menu.merit();
            Component service = nextRank == null
                    ? Component.translatable("screen.villagerarmy.stat.merit.short", merit)
                    : Component.translatable("screen.villagerarmy.stat.merit.next", merit, nextRank.meritRequired());
            meritWidth = font.width(service);
            g.drawString(font, service, WIDTH - 8 - font.width(service), RecruitMenu.BACKPACK_Y - 11, GuiDraw.SERVICE_BLUE, false);
        }
        g.drawString(font, Component.translatable("screen.villagerarmy.recruit.backpack"),
                RecruitMenu.GRID_X, RecruitMenu.BACKPACK_Y - 11, GuiDraw.TEXT, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, GuiDraw.TEXT, false);
    }
}
