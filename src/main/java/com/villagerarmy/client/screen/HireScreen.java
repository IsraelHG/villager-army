package com.villagerarmy.client.screen;

import com.villagerarmy.client.RankInsignia;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.hiring.HiringService;
import com.villagerarmy.network.HireRequestPacket;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.OpenHireScreenPacket;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Locale;

/**
 * Shown when you right-click a recruit for hire: the soldier on the left; name, class, hearts,
 * attack, trait, potential and gear on the right; the price in emeralds and a Hire button below.
 */
public class HireScreen extends Screen {
    private static final int WIDTH = 230;
    private static final int HEIGHT = 176;
    private static final ItemStack EMERALD = new ItemStack(Items.EMERALD);
    private static final EquipmentSlot[] GEAR_ORDER = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private final RecruitEntity recruit;
    private final OpenHireScreenPacket info;
    private int left;
    private int top;
    private HireButton hireButton;

    /** Shows a recruit for hire with the stats and price the server sent. */
    public HireScreen(RecruitEntity recruit, OpenHireScreenPacket info) {
        super(Component.translatable("screen.villagerarmy.hire.title"));
        this.recruit = recruit;
        this.info = info;
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        hireButton = addRenderableWidget(new HireButton(left + 8, top + HEIGHT - 28, 136, 20, b -> {
            ModNetwork.CHANNEL.sendToServer(new HireRequestPacket(recruit.getId()));
            onClose();
        }));
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .bounds(left + 150, top + HEIGHT - 28, 72, 20).build());
        updateButton();
    }

    private Player player() {
        return minecraft.player;
    }

    private boolean isFree() {
        return player() != null && player().getAbilities().instabuild;
    }

    private int emeraldsHeld() {
        return player() == null ? 0 : player().getInventory().countItem(Items.EMERALD);
    }

    private boolean armyFull() {
        return info.owned() >= info.max();
    }

    private boolean canAfford() {
        return isFree() || emeraldsHeld() >= info.price();
    }

    private String priceText() {
        return isFree() ? Component.translatable("screen.villagerarmy.hire.free").getString() : Integer.toString(info.price());
    }

    private void updateButton() {
        if (hireButton == null) return;
        hireButton.active = !armyFull() && canAfford();
        Component tip = null;
        if (armyFull()) tip = Component.translatable("message.villagerarmy.too_many", info.max());
        else if (!canAfford()) tip = Component.translatable("screen.villagerarmy.hire.need", info.price() - emeraldsHeld());
        hireButton.setTooltip(tip == null ? null : Tooltip.create(tip));
    }

    @Override
    public void tick() {
        super.tick();
        // Close if the recruit walked away, died or was hired by someone else.
        if (recruit.isRemoved() || recruit.isHired() || player() == null
                || player().distanceToSqr(recruit) > HiringService.MAX_DISTANCE_SQR) {
            onClose();
            return;
        }
        updateButton();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GuiDraw.panel(g, left, top, WIDTH, HEIGHT);
        GuiDraw.entityPreview(g, left + 8, top + 20, 62, 88, 32, recruit, mouseX, mouseY);
        // Rank insignia in the corner of the preview, as on the recruit screen.
        ResourceLocation insignia = RankInsignia.texture(recruit.getRank());
        if (insignia != null) {
            g.blit(insignia, left + 8 + 62 - RankInsignia.WIDTH - 2, top + 22, 0.0F, 0.0F,
                    RankInsignia.WIDTH, RankInsignia.HEIGHT, RankInsignia.WIDTH, RankInsignia.HEIGHT);
        }
        g.drawString(font, title, left + 8, top + 7, GuiDraw.TEXT, false);
        Component army = Component.translatable("screen.villagerarmy.hire.army", info.owned(), info.max());
        g.drawString(font, army, left + WIDTH - 8 - font.width(army), top + 7, armyFull() ? GuiDraw.RED : GuiDraw.LABEL, false);

        int x = left + 78;
        int width = WIDTH - 86;
        int y = top + 20;
        // Rank and name, e.g. "SGT Della"; the full rank is in the tooltip over the insignia.
        Rank rank = recruit.getRank();
        GuiDraw.fitted(g, font, Component.literal(rank.abbreviation() + " " + recruit.getBaseName()), x, y, width, GuiDraw.TEXT);
        y += 10;
        GuiDraw.fitted(g, font, Component.translatable("screen.villagerarmy.hire.class_level", recruit.getRecruitClassName(),
                recruit.getExperienceLevel()), x, y, width, GuiDraw.LABEL);
        boolean overClass = GuiDraw.isOver(mouseX, mouseY, x, y - 1, width, 10);

        y += 12;
        int heartsY = y;
        GuiDraw.healthBar(g, font, x, y, recruit.getHealth(), recruit.getMaxHealth());
        y += 10;
        int armorPoints = Math.round(info.armor());
        if (armorPoints > 0) {
            GuiDraw.armor(g, x, y, armorPoints);
            y += 10;
        }
        boolean overHearts = GuiDraw.isOver(mouseX, mouseY, x, heartsY, 80, y - heartsY);

        y += 2;
        GuiDraw.stat(g, font, x, y, Component.translatable("screen.villagerarmy.stat.attack"),
                Component.literal(String.format(Locale.ROOT, "%.1f  (%.1f/s)", info.attack(),
                        recruit.getAttributeValue(Attributes.ATTACK_SPEED))), GuiDraw.TEXT);

        // Born traits: what makes this one different from the next recruit of the same class.
        RecruitStats stats = recruit.getStats();
        y += 12;
        int statsY = y;
        GuiDraw.traitLine(g, font, x, y, stats);
        y += 11;
        GuiDraw.potentialRow(g, font, x, y, stats, 4);
        boolean overStats = GuiDraw.isOver(mouseX, mouseY, x, statsY - 1, width, 21);

        // The gear this soldier brings along.
        y += 13;
        ItemStack hoveredGear = ItemStack.EMPTY;
        int gx = x + 1;
        for (EquipmentSlot slot : GEAR_ORDER) {
            ItemStack stack = recruit.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            GuiDraw.slot(g, gx, y);
            g.renderItem(stack, gx, y);
            if (GuiDraw.isOver(mouseX, mouseY, gx, y, 16, 16)) hoveredGear = stack;
            gx += 18;
        }

        // Price row: emerald icon and cost, and how many emeralds you have.
        int priceY = top + HEIGHT - 48;
        GuiDraw.divider(g, left + 7, priceY - 5, WIDTH - 14);
        Component costLabel = Component.translatable("screen.villagerarmy.hire.cost");
        g.drawString(font, costLabel, left + 8, priceY + 4, GuiDraw.TEXT, false);
        int costX = left + 8 + font.width(costLabel) + 4;
        g.renderItem(EMERALD, costX, priceY);
        g.drawString(font, priceText(), costX + 18, priceY + 4, GuiDraw.GREEN, false);
        Component have = Component.translatable("screen.villagerarmy.hire.have", emeraldsHeld());
        g.drawString(font, have, left + WIDTH - 8 - font.width(have), priceY + 4,
                canAfford() ? GuiDraw.LABEL : GuiDraw.RED, false);

        super.render(g, mouseX, mouseY, partialTick);
        if (!hoveredGear.isEmpty()) {
            g.renderTooltip(font, hoveredGear, mouseX, mouseY);
        } else if (overStats) {
            g.renderComponentTooltip(font, GuiDraw.statsTooltip(recruit), mouseX, mouseY);
        } else if (overClass && !info.perRank().getString().isEmpty()) {
            g.renderComponentTooltip(font, java.util.List.of(recruit.getRecruitClassName(),
                    Component.translatable("screen.villagerarmy.hire.per_rank", info.perRank()).withStyle(net.minecraft.ChatFormatting.AQUA)),
                    mouseX, mouseY);
        } else if (overHearts) {
            java.util.List<Component> lines = GuiDraw.healthTooltip(recruit);
            lines.add(Component.translatable("screen.villagerarmy.stat.armor.value", String.format(Locale.ROOT, "%.0f", info.armor())));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (GuiDraw.isOver(mouseX, mouseY, left + 8 + 62 - RankInsignia.WIDTH - 2, top + 22, RankInsignia.WIDTH, RankInsignia.HEIGHT)) {
            g.renderTooltip(font, Component.translatable(rank.translationKey()).append(" (" + rank.payGradeLabel() + ")"), mouseX, mouseY);
        }
    }

    /** "Hire" followed by the emerald icon and the price, drawn on the button. */
    private class HireButton extends Button {
        HireButton(int x, int y, int w, int h, OnPress onPress) {
            super(x, y, w, h, Component.translatable("screen.villagerarmy.hire.button"), onPress, DEFAULT_NARRATION);
        }

        @Override
        public void renderString(GuiGraphics g, Font font, int color) {
            Component label = getMessage();
            String cost = priceText();
            int total = font.width(label) + 8 + 16 + 2 + font.width(cost);
            int x = getX() + (getWidth() - total) / 2;
            int textY = getY() + (getHeight() - 8) / 2;
            g.drawString(font, label, x, textY, color);
            int iconX = x + font.width(label) + 8;
            g.renderItem(EMERALD, iconX, getY() + (getHeight() - 16) / 2);
            g.drawString(font, cost, iconX + 18, textY, color);
        }
    }
}
