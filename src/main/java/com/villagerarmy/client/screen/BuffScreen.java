package com.villagerarmy.client.screen;

import com.villagerarmy.army.SoldierBuffs;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.BuffsPacket;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RequestBuffsPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything that makes a soldier stronger: what it adds up to at the top, then every source with what it
 * gives. Lines that aren't working right now, usually because someone is too far away, are greyed out and
 * say why. Opened from the soldier's screen and kept up to date by the server (see {@link SoldierBuffs}).
 */
public class BuffScreen extends Screen {
    private static final int W = 256;
    private static final int H = 232;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 32;
    private static final int LIST_W = W - 16;
    private static final int LINE_H = 10;
    private static final int LINES = 17;
    private static final int LIST_H = LINES * LINE_H + 2;
    private static final int REFRESH_TICKS = 20;
    private static final int SCROLL_LINES = 3;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A0;
    private static final int OFF = 0xFF707070;
    private static final int GOLD = 0xFFFFC850;

    /** One line of text, wrapped to fit. */
    private record Line(FormattedCharSequence text, int indent, int color) {}

    private final Screen parent;
    private final RecruitEntity soldier;
    private final ScrollBar scroll = new ScrollBar(LINES, LIST_H);
    private List<Line> lines = List.of();
    private int left;
    private int top;
    private int age;

    /** The buff screen for one of the player's soldiers, returning to {@code parent}. */
    public BuffScreen(Screen parent, RecruitEntity soldier) {
        super(Component.translatable("screen.villagerarmy.buffs"));
        this.parent = parent;
        this.soldier = soldier;
    }

    /** Takes in the server's list, if the screen for that soldier is open. */
    public static void receive(BuffsPacket packet) {
        if (Minecraft.getInstance().screen instanceof BuffScreen screen && screen.soldier.getId() == packet.soldierId()) {
            screen.show(packet.report());
        }
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        scroll.moveTo(left + LIST_X + LIST_W - ScrollBar.WIDTH, top + LIST_Y);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + W / 2 - 40, top + H - 25, 80, 18).build());
        request();
    }

    private void request() {
        ModNetwork.CHANNEL.sendToServer(new RequestBuffsPacket(soldier.getId()));
    }

    // ---------------------------------------------------------------- the text

    private void show(SoldierBuffs.Report report) {
        List<Line> text = new ArrayList<>();
        wrap(text, Component.translatable("screen.villagerarmy.buffs.total"), 0, GOLD);
        if (report.totals().isEmpty()) wrap(text, Component.translatable("screen.villagerarmy.buffs.none"), 8, GREY);
        report.totals().forEach(total -> wrap(text, total, 8, WHITE));

        SoldierBuffs.Section section = null;
        for (SoldierBuffs.Entry entry : report.entries()) {
            if (entry.section() != section) {
                section = entry.section();
                text.add(new Line(FormattedCharSequence.EMPTY, 0, WHITE));
                wrap(text, Component.translatable(section.translationKey()), 0, GOLD);
            }
            wrap(text, entry.source(), 8, entry.active() ? WHITE : OFF);
            // Without its colors, so a buff that's off doesn't look like it's on.
            wrap(text, entry.active() ? entry.effect() : Component.literal(entry.effect().getString()), 16, entry.active() ? WHITE : OFF);
            if (!entry.note().getString().isEmpty()) {
                wrap(text, entry.note().copy().withStyle(ChatFormatting.ITALIC), 16, entry.active() ? GREY : OFF);
            }
        }
        lines = text;
        scroll.setRows(lines.size());
    }

    private void wrap(List<Line> text, Component line, int indent, int color) {
        for (FormattedCharSequence part : font.split(line, LIST_W - ScrollBar.WIDTH - 8 - indent)) {
            text.add(new Line(part, indent, color));
        }
    }

    // ---------------------------------------------------------------- mouse

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return super.mouseClicked(mouseX, mouseY, button) || scroll.click(mouseX, mouseY);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return scroll.drag(mouseY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scroll.release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll.scroll(delta, SCROLL_LINES);
        return true;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void tick() {
        super.tick();
        if (!soldier.isAlive() || soldier.isRemoved() || ArmyListScreen.isTooFar(parent, soldier)) {
            onClose();
            return;
        }
        if (++age % REFRESH_TICKS == 0) request();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GuiDraw.panel(g, left, top, W, H);
        GuiDraw.fitted(g, font, Component.translatable("screen.villagerarmy.buffs.title", soldier.getRank().abbreviation(),
                soldier.getBaseName()), left + 8, top + 7, W - 16, GuiDraw.TEXT);
        GuiDraw.fitted(g, font, Component.translatable("screen.villagerarmy.buffs.hint"), left + 8, top + 18, W - 16, GuiDraw.LABEL);
        GuiDraw.sunken(g, left + LIST_X - 1, top + LIST_Y - 1, LIST_W + 2, LIST_H + 2);
        for (int i = 0; i < LINES && scroll.offset() + i < lines.size(); i++) {
            Line line = lines.get(scroll.offset() + i);
            g.drawString(font, line.text, left + LIST_X + 4 + line.indent, top + LIST_Y + 2 + i * LINE_H, line.color, false);
        }
        scroll.draw(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
