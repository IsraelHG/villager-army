package com.villagerarmy.client.screen;

import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.client.RankInsignia;
import com.villagerarmy.client.UnitInfo;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.UnitListPacket;
import com.villagerarmy.network.UnitPickPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Picks the soldiers a leader commands. Lists everyone the leader could have; clicking a soldier puts
 * it in the unit or takes it out. Opened from the leader's screen, and goes back to it when closed.
 * The server keeps the list and checks every change (see {@link UnitPicks}).
 */
public class UnitScreen extends Screen {
    private static final int W = 256;
    private static final int H = 232;
    private static final int LIST_Y = 50;
    private static final int ROW_H = 18;
    private static final int ROWS = 8;
    private static final int LIST_W = W - 16;
    private static final int BAR_W = ScrollBar.WIDTH;
    private static final int NAME_X = 36;
    private static final int TYPE_X = 134;
    private static final int STATUS_X = 154;
    private static final int REFRESH_TICKS = 40;

    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A0;
    private static final int PICKED = 0xFF7BE07F;
    private static final int GOLD = 0xFFE0B040;

    private final Screen parent;
    private final RecruitEntity leader;
    private int left;
    private int top;
    private EditBox search;
    private String searchText = "";
    private Button keepButton;
    private Button automaticButton;

    @Nullable private UnitListPacket list;
    /** Where each soldier stood when it was first listed, so rows don't jump around as they're clicked. */
    private final Map<UUID, Integer> order = new HashMap<>();
    private List<UnitListPacket.Entry> shown = List.of();
    private final ScrollBar scroll = new ScrollBar(ROWS, ROWS * ROW_H);
    private int age;

    /** The unit screen for one of the player's leaders, returning to {@code parent}. */
    public UnitScreen(Screen parent, RecruitEntity leader) {
        super(Component.translatable("screen.villagerarmy.unit"));
        this.parent = parent;
        this.leader = leader;
    }

    /** Takes in the server's list, if the screen for that leader is open. */
    public static void receive(UnitListPacket packet) {
        if (Minecraft.getInstance().screen instanceof UnitScreen screen && screen.leader.getId() == packet.leaderId()) {
            screen.setList(packet);
        }
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        scroll.moveTo(left + 8 + LIST_W - BAR_W, top + LIST_Y);
        search = new EditBox(font, left + 9, top + 31, 130, 14, Component.translatable("screen.villagerarmy.unit.search"));
        search.setHint(Component.translatable("screen.villagerarmy.unit.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(32);
        search.setValue(searchText);
        search.setResponder(text -> {
            searchText = text;
            scroll.toTop();
            filter();
        });
        addRenderableWidget(search);

        int y = top + H - 26;
        keepButton = addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.unit.keep"),
                        b -> send(UnitPickPacket.Action.KEEP_CURRENT)).bounds(left + 8, y, 118, 18)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.unit.keep.tip"))).build());
        automaticButton = addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.unit.automatic"),
                        b -> send(UnitPickPacket.Action.RELEASE_ALL)).bounds(left + 8, y, 118, 18)
                .tooltip(Tooltip.create(Component.translatable("screen.villagerarmy.unit.automatic.tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + W - 8 - 80, y, 80, 18).build());
        updateButtons();
        send(UnitPickPacket.Action.LIST);
    }

    private void send(UnitPickPacket.Action action) {
        ModNetwork.CHANNEL.sendToServer(UnitPickPacket.of(leader.getId(), action));
    }

    // ---------------------------------------------------------------- the list

    private void setList(UnitListPacket packet) {
        list = packet;
        for (UnitListPacket.Entry entry : packet.entries()) order.putIfAbsent(entry.id(), order.size());
        filter();
        updateButtons();
    }

    private void filter() {
        if (list == null) return;
        String wanted = searchText.trim().toLowerCase(Locale.ROOT);
        List<UnitListPacket.Entry> matching = new ArrayList<>();
        for (UnitListPacket.Entry entry : list.entries()) {
            if (wanted.isEmpty() || searchable(entry).contains(wanted)) matching.add(entry);
        }
        matching.sort(Comparator.comparingInt(entry -> order.getOrDefault(entry.id(), Integer.MAX_VALUE)));
        shown = matching;
        scroll.setRows(shown.size());
    }

    /** What the search box looks through: name, rank, kind of soldier, and who it's with. */
    private static String searchable(UnitListPacket.Entry entry) {
        return (entry.rank().abbreviation() + " " + entry.name() + " " + Component.translatable(entry.rank().translationKey()).getString()
                + " " + Component.translatable(UnitListPacket.typeOf(entry).translationKey()).getString() + " " + status(entry).getString())
                .toLowerCase(Locale.ROOT);
    }

    private boolean isFull() {
        return list != null && list.picked() >= UnitPicks.limit(leader.getRank());
    }

    private boolean isHandPicked() {
        return list != null && list.picked() > 0;
    }

    private void updateButtons() {
        boolean some = list != null && list.entries().stream().anyMatch(e -> e.standing() == UnitPicks.Standing.AUTOMATIC);
        automaticButton.visible = isHandPicked();
        keepButton.visible = !isHandPicked();
        keepButton.active = some;
    }

    /** The soldier whose row the mouse is over, or null. */
    @Nullable
    private UnitListPacket.Entry rowAt(double mouseX, double mouseY) {
        if (!GuiDraw.isOver((int) mouseX, (int) mouseY, left + 8, top + LIST_Y, LIST_W - BAR_W, ROWS * ROW_H)) return null;
        int index = scroll.offset() + ((int) mouseY - top - LIST_Y) / ROW_H;
        return index >= 0 && index < shown.size() ? shown.get(index) : null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        setFocused(null);
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (scroll.click(mouseX, mouseY)) return true;
        UnitListPacket.Entry entry = rowAt(mouseX, mouseY);
        if (entry == null) return false;
        boolean picked = entry.standing() == UnitPicks.Standing.PICKED;
        if (!picked && isFull()) return true;
        ModNetwork.CHANNEL.sendToServer(new UnitPickPacket(leader.getId(),
                picked ? UnitPickPacket.Action.RELEASE : UnitPickPacket.Action.PICK, entry.id()));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return true;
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
        scroll.scroll(delta, 1);
        return true;
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void tick() {
        super.tick();
        search.tick();
        if (!leader.isAlive() || leader.isRemoved() || UnitPicks.limit(leader.getRank()) == 0
                || ArmyListScreen.isTooFar(parent, leader)) {
            onClose();
            return;
        }
        if (++age % REFRESH_TICKS == 0) send(UnitPickPacket.Action.LIST);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GuiDraw.panel(g, left, top, W, H);
        Component unit = Component.translatable(ChainOfCommand.echelonOf(leader.getRank()).translationKey());
        GuiDraw.fitted(g, font, Component.translatable("screen.villagerarmy.unit.title", leader.getRank().abbreviation(),
                leader.getBaseName(), unit), left + 8, top + 7, W - 16, GuiDraw.TEXT);
        GuiDraw.fitted(g, font, Component.translatable(isHandPicked() ? "screen.villagerarmy.unit.hint.picked"
                : "screen.villagerarmy.unit.hint.automatic"), left + 8, top + 18, W - 16, GuiDraw.LABEL);
        if (list != null) {
            Component count = countLine(list);
            g.drawString(font, count, left + W - 8 - font.width(count), top + 34, isFull() ? 0xFFB02020 : GuiDraw.SERVICE_BLUE, false);
        }

        GuiDraw.sunken(g, left + 7, top + LIST_Y - 1, LIST_W + 2, ROWS * ROW_H + 2);
        UnitListPacket.Entry hovered = rowAt(mouseX, mouseY);
        for (int i = 0; i < ROWS && scroll.offset() + i < shown.size(); i++) {
            UnitListPacket.Entry entry = shown.get(scroll.offset() + i);
            drawRow(g, entry, top + LIST_Y + i * ROW_H, entry == hovered);
        }
        if (list != null && shown.isEmpty()) {
            Component empty = Component.translatable(list.entries().isEmpty() ? "screen.villagerarmy.unit.empty" : "screen.villagerarmy.unit.no_match");
            g.drawCenteredString(font, empty, left + W / 2, top + LIST_Y + ROWS * ROW_H / 2 - 4, GREY);
        }
        scroll.draw(g);
        super.render(g, mouseX, mouseY, partialTick);
        if (hovered != null && !scroll.isDragging()) g.renderComponentTooltip(font, tooltip(hovered), mouseX, mouseY);
    }

    /** "Picked 4/10", with how many of them are far away. */
    private Component countLine(UnitListPacket packet) {
        int limit = UnitPicks.limit(leader.getRank());
        Component count = limit == Integer.MAX_VALUE ? Component.translatable("screen.villagerarmy.unit.count", packet.picked())
                : Component.translatable("screen.villagerarmy.unit.count_of", packet.picked(), limit);
        return packet.away() == 0 ? count : Component.translatable("screen.villagerarmy.unit.count_away", count, packet.away());
    }

    private void drawRow(GuiGraphics g, UnitListPacket.Entry entry, int y, boolean hovered) {
        int x = left + 8;
        boolean picked = entry.standing() == UnitPicks.Standing.PICKED;
        boolean usable = picked || !isFull();
        if (picked || hovered) g.fill(x, y, x + LIST_W - BAR_W, y + ROW_H, hovered ? 0xFF3A3A3A : 0xFF1E2A1E);
        // Check box.
        g.fill(x + 4, y + 4, x + 14, y + 14, usable ? 0xFFA0A0A0 : 0xFF505050);
        g.fill(x + 5, y + 5, x + 13, y + 13, 0xFF101010);
        if (picked) g.drawString(font, "\u2714", x + 5, y + 5, PICKED, false);

        ResourceLocation insignia = RankInsignia.texture(entry.rank());
        if (insignia != null) {
            int w = RankInsignia.WIDTH / 2;
            int h = RankInsignia.HEIGHT / 2;
            g.blit(insignia, x + 22, y + 1, w, h, 0.0F, 0.0F, RankInsignia.WIDTH, RankInsignia.HEIGHT, RankInsignia.WIDTH, RankInsignia.HEIGHT);
        }
        GuiDraw.fitted(g, font, Component.literal(entry.rank().abbreviation() + " " + entry.name()), x + NAME_X, y + 5,
                TYPE_X - NAME_X - 4, usable ? WHITE : GREY);
        g.renderItem(new ItemStack(UnitListPacket.typeOf(entry).icon()), x + TYPE_X, y + 1);
        int color = switch (entry.standing()) {
            case PICKED -> PICKED;
            case PICKED_ELSEWHERE -> GOLD;
            default -> GREY;
        };
        GuiDraw.fitted(g, font, status(entry), x + STATUS_X, y + 5, LIST_W - BAR_W - STATUS_X - 2, color);
    }

    /** The right-hand column: whether it's in this unit, or who it's with. */
    private static Component status(UnitListPacket.Entry entry) {
        return switch (entry.standing()) {
            case PICKED -> Component.translatable("screen.villagerarmy.unit.status.picked");
            case AUTOMATIC -> Component.translatable("screen.villagerarmy.unit.status.here");
            case FREE -> Component.translatable("screen.villagerarmy.unit.status.free");
            case PICKED_ELSEWHERE, ELSEWHERE -> entry.leader().isEmpty()
                    ? Component.translatable("screen.villagerarmy.unit.status.other") : Component.literal(entry.leader());
        };
    }

    private List<Component> tooltip(UnitListPacket.Entry entry) {
        List<Component> lines = new ArrayList<>();
        Rank rank = entry.rank();
        lines.add(Component.literal(entry.name()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable(rank.translationKey()).append(" (" + rank.payGradeLabel() + ")").withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable("screen.villagerarmy.unit.tip.type",
                Component.translatable(UnitListPacket.typeOf(entry).translationKey()), entry.level()).withStyle(ChatFormatting.GRAY));
        lines.add((entry.distance() < 0 ? Component.translatable("screen.villagerarmy.unit.tip.dimension")
                : Component.translatable("screen.villagerarmy.unit.tip.distance", entry.distance())).withStyle(ChatFormatting.GRAY));
        if (entry.under() > 0) {
            lines.add(Component.translatable("screen.villagerarmy.unit.tip.brings", entry.under()).withStyle(ChatFormatting.AQUA));
        }
        if (entry.days() > 0) {
            lines.add(Component.translatable("screen.villagerarmy.unit.tip.days", entry.days()).withStyle(ChatFormatting.GREEN));
        }
        boolean picked = entry.standing() == UnitPicks.Standing.PICKED;
        if (entry.standing() == UnitPicks.Standing.PICKED_ELSEWHERE) {
            lines.add(Component.translatable("screen.villagerarmy.unit.tip.elsewhere", status(entry)).withStyle(ChatFormatting.GOLD));
        }
        if (!picked && isFull()) {
            lines.add(Component.translatable("screen.villagerarmy.unit.tip.full", UnitPicks.limit(leader.getRank())).withStyle(ChatFormatting.RED));
        } else {
            lines.add(Component.translatable(picked ? "screen.villagerarmy.unit.tip.release" : "screen.villagerarmy.unit.tip.pick")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    /** What the button on a leader's screen says when hovered. */
    static List<Component> buttonTooltip(RecruitEntity leader) {
        UnitInfo info = UnitInfo.of(leader);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("screen.villagerarmy.unit").withStyle(ChatFormatting.GOLD));
        lines.add(UnitInfo.describe(leader).copy().withStyle(ChatFormatting.AQUA));
        if (info != null && info.leads()) {
            lines.add(Component.translatable(info.isHandPicked() ? "screen.villagerarmy.unit.is_picked"
                    : "screen.villagerarmy.unit.is_automatic").withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("screen.villagerarmy.unit.tip").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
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
