package com.villagerarmy.client.screen;

import com.villagerarmy.army.SoldierDetails;
import com.villagerarmy.army.SoldierInfo;
import com.villagerarmy.army.SoldierNeed;
import com.villagerarmy.client.ModKeyMappings;
import com.villagerarmy.client.RankInsignia;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.network.ArmyListActionPacket;
import com.villagerarmy.network.ArmyListPacket;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RequestArmySummaryPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The whole army on one screen. Ranks to filter by on the left, the soldiers in the middle with one page of
 * numbers at a time, and the one that's picked close up on the right (see {@link SoldierPanel}). The server
 * sends fresh numbers twice a second. What's filtered, sorted and picked is remembered until the game closes.
 */
public class ArmyListScreen extends Screen {
    static final int WHITE = 0xFFFFFFFF;
    static final int GREY = 0xFF9A9A9A;
    static final int RED = 0xFFFF6B6B;
    static final int GOLD = 0xFFFFC850;
    static final int GREEN = 0xFF7BE07F;
    static final int XP = 0xFF80FF20;

    private static final int REFRESH_TICKS = 10;
    private static final int ROW_H = 18;
    private static final int RANK_H = 16;
    private static final int RANKS_W = 50;
    private static final int GAP = 4;
    private static final int HEADER_Y = 39;
    private static final int LIST_Y = 50;
    private static final int TAB_W = 20;
    private static final int TAB_H = 16;
    private static final int SEARCH_W = 86;
    /** Room for the insignia before a name, for the mark after it, and the least a name gets. */
    private static final int INSIGNIA_W = 11;
    private static final int MARK_W = 8;
    private static final int NAME_W = 62;
    /** Below this width the list and the soldier take turns. */
    private static final int BOTH_FIT = 400;

    private static ArmyColumn.Page page = ArmyColumn.Page.OVERVIEW;
    /** What the list is sorted by; null for rank. */
    @Nullable private static ArmyColumn sort;
    private static boolean reversed;
    private static boolean onlyNeedy;
    private static final Set<Rank> RANKS = EnumSet.noneOf(Rank.class);
    @Nullable private static UUID picked;
    /** Whether the soldier screen that's about to open should lead back here. */
    private static boolean comeBack;

    private int left;
    private int top;
    private int w;
    private int h;
    private int listX;
    private int listW;
    private boolean narrow;
    private EditBox search;
    private String searchText = "";
    private ScrollBar scroll = new ScrollBar(1, 1);
    private ScrollBar rankScroll = new ScrollBar(1, 1);
    private int rows = 1;
    private int rankRows = 1;
    private int age;
    private long lastClick;
    private final boolean returning;

    @Nullable private List<SoldierInfo> army;
    private List<SoldierInfo> shown = List.of();
    /** The ranks in the army, senior first, and how many hold each. */
    private Map<Rank, Integer> counts = Map.of();
    private List<Rank> ranks = List.of();
    private int needy;
    @Nullable private SoldierDetails details;
    private final SoldierPanel panel = new SoldierPanel(this);

    /** The army list. */
    public ArmyListScreen() {
        this(false);
    }

    private ArmyListScreen(boolean returning) {
        super(Component.translatable("screen.villagerarmy.army"));
        this.returning = returning;
    }

    /** Takes in the server's list, if the screen is open. */
    public static void receive(ArmyListPacket packet) {
        if (Minecraft.getInstance().screen instanceof ArmyListScreen screen) screen.setArmy(packet);
    }

    /** Goes back to the list after a look through a soldier's things, if that's where the player came from. */
    static void returnFrom(@Nullable RecruitEntity soldier) {
        if (!comeBack) return;
        comeBack = false;
        if (soldier != null) picked = soldier.getUUID();
        Minecraft.getInstance().setScreen(new ArmyListScreen(true));
    }

    /** Whether a soldier's side screen has to close: from its own screen you stay close to it, from the list you needn't. */
    static boolean isTooFar(Screen parent, RecruitEntity soldier) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null || !(parent instanceof ArmyListScreen) && mc.player.distanceToSqr(soldier) > 64.0D;
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        comeBack = false;
        w = Mth.clamp(width - 16, 280, 560);
        h = Mth.clamp(height - 8, 200, 320);
        left = (width - w) / 2;
        top = (height - h) / 2;
        narrow = w < BOTH_FIT;
        // A small window starts with the list, unless the player is coming back from someone.
        if (narrow && army == null && !returning) picked = null;
        int right = left + w - 8;
        listX = left + 8 + RANKS_W + GAP;
        listW = (narrow ? right : right - SoldierPanel.WIDTH - GAP - 2) - listX;
        int listH = h - LIST_Y - 9;
        rows = Math.max(1, listH / ROW_H);
        rankRows = Math.max(1, (h - HEADER_Y - 10) / RANK_H);
        scroll = new ScrollBar(rows, rows * ROW_H);
        scroll.moveTo(listX + listW - ScrollBar.WIDTH, top + LIST_Y);
        rankScroll = new ScrollBar(rankRows, rankRows * RANK_H);
        rankScroll.moveTo(left + 8 + RANKS_W - ScrollBar.WIDTH, top + HEADER_Y);

        search = new EditBox(font, left + 9, top + 20, SEARCH_W, 14, Component.translatable("screen.villagerarmy.unit.search"));
        search.setHint(Component.translatable("screen.villagerarmy.unit.search").withStyle(ChatFormatting.DARK_GRAY));
        search.setMaxLength(32);
        search.setValue(searchText);
        search.setResponder(text -> {
            searchText = text;
            scroll.toTop();
            filter();
        });
        addRenderableWidget(search);
        panel.layout(narrow ? listX + (listW - SoldierPanel.WIDTH) / 2 : right - SoldierPanel.WIDTH, top + HEADER_Y, h - HEADER_Y - 9,
                this::addRenderableWidget);
        ModNetwork.CHANNEL.sendToServer(new RequestArmySummaryPacket());
        filter();
        request();
    }

    private void request() {
        ModNetwork.CHANNEL.sendToServer(new ArmyListActionPacket(ArmyListActionPacket.Action.LIST, picked));
    }

    // ---------------------------------------------------------------- the list

    private void setArmy(ArmyListPacket packet) {
        army = packet.soldiers();
        details = packet.details();
        counts = new EnumMap<>(Rank.class);
        needy = 0;
        for (SoldierInfo soldier : army) {
            counts.merge(soldier.rank(), 1, Integer::sum);
            if (soldier.needs() != 0) needy++;
        }
        ranks = new ArrayList<>(counts.keySet());
        ranks.sort(Comparator.comparingInt(Rank::seniority).reversed());
        // Nobody left at a rank that was filtered on: they were all promoted, or worse.
        RANKS.retainAll(counts.keySet());
        rankScroll.setRows(ranks.size() + 1);
        filter();
        if (selected() == null) picked = null;
        if (picked == null && !narrow && !shown.isEmpty()) pick(shown.get(0));
    }

    private void filter() {
        if (army == null) return;
        String wanted = searchText.trim().toLowerCase(Locale.ROOT);
        List<SoldierInfo> matching = new ArrayList<>();
        for (SoldierInfo soldier : army) {
            if (!RANKS.isEmpty() && !RANKS.contains(soldier.rank())) continue;
            if (onlyNeedy && soldier.needs() == 0) continue;
            if (wanted.isEmpty() || searchable(soldier).contains(wanted)) matching.add(soldier);
        }
        matching.sort(order());
        shown = matching;
        scroll.setRows(shown.size());
        panel.show(selected(), details);
    }

    /** By rank, then level, or by the chosen column with the highest first. Those who are away come last. */
    private static Comparator<SoldierInfo> order() {
        Comparator<SoldierInfo> byRank = Comparator.<SoldierInfo>comparingInt(s -> s.rank().seniority()).thenComparingInt(s -> s.vitals().level()).reversed();
        Comparator<SoldierInfo> order = sort == null ? byRank : Comparator.comparingDouble(sort.value).reversed();
        if (reversed) order = order.reversed();
        return Comparator.comparing(SoldierInfo::isAway).thenComparing(order).thenComparing(byRank).thenComparing(SoldierInfo::name).thenComparing(SoldierInfo::id);
    }

    /** What the search box looks through: name, rank, class, weapons, trade, leader, and what it's doing. */
    private static String searchable(SoldierInfo soldier) {
        StringBuilder text = new StringBuilder(soldier.title()).append(' ').append(Component.translatable(soldier.rank().translationKey()).getString())
                .append(' ').append(soldier.className().getString()).append(' ').append(Component.translatable(soldier.type().translationKey()).getString())
                .append(' ').append(soldier.service().leader()).append(' ').append(ArmyColumn.doing(soldier).getString());
        if (soldier.skills().primary() != null) text.append(' ').append(Component.translatable(soldier.skills().primary().translationKey()).getString());
        if (soldier.skills().second() != null) text.append(' ').append(Component.translatable(soldier.skills().second().translationKey()).getString());
        return text.toString().toLowerCase(Locale.ROOT);
    }

    @Nullable
    private SoldierInfo selected() {
        if (army == null || picked == null) return null;
        for (SoldierInfo soldier : army) {
            if (soldier.id().equals(picked)) return soldier;
        }
        return null;
    }

    private void pick(@Nullable SoldierInfo soldier) {
        picked = soldier == null ? null : soldier.id();
        panel.show(soldier, details);
        if (soldier != null) request();
    }

    /** Opens the picked soldier's own screen, if it's close enough. */
    void open() {
        if (picked == null || !panel.canOpen()) return;
        comeBack = true;
        ModNetwork.CHANNEL.sendToServer(new ArmyListActionPacket(ArmyListActionPacket.Action.OPEN, picked));
    }

    /** In a small window, whether the soldier is shown instead of the list. */
    private boolean panelOnly() {
        return narrow && picked != null;
    }

    // ---------------------------------------------------------------- where things are

    /** A column as it's laid out right now. */
    private record Cell(ArmyColumn column, int x, int width) {}

    /** The page's columns that fit, sharing out the room that's left. */
    private List<Cell> cells() {
        int room = listW - ScrollBar.WIDTH - INSIGNIA_W - NAME_W - MARK_W;
        List<ArmyColumn> fitting = new ArrayList<>();
        int used = 0;
        for (ArmyColumn column : page.columns) {
            int width = column.width(font);
            if (used + width > room && !fitting.isEmpty()) break;
            fitting.add(column);
            used += width;
        }
        // Names get some of the spare room too, up to what a long one needs.
        int spare = Math.max(0, room - used);
        int forNames = Math.min(48, spare / 2);
        int each = (spare - forNames) / fitting.size();
        List<Cell> cells = new ArrayList<>();
        int x = listX + INSIGNIA_W + NAME_W + forNames + MARK_W;
        for (ArmyColumn column : fitting) {
            int width = column.width(font) + each;
            cells.add(new Cell(column, x, width));
            x += width;
        }
        return cells;
    }

    private int tabX(int i) {
        return left + 9 + SEARCH_W + 6 + i * (TAB_W + 2);
    }

    private int tabAt(double mouseX, double mouseY) {
        for (int i = 0; i < ArmyColumn.Page.values().length; i++) {
            if (GuiDraw.isOver((int) mouseX, (int) mouseY, tabX(i), top + 19, TAB_W, TAB_H)) return i;
        }
        return -1;
    }

    private Component needyLabel() {
        return Component.translatable("screen.villagerarmy.army.needy", needy);
    }

    private int needyW() {
        return font.width(needyLabel()) + 10;
    }

    private boolean overNeedy(double mouseX, double mouseY) {
        return GuiDraw.isOver((int) mouseX, (int) mouseY, left + w - 8 - needyW(), top + 19, needyW(), TAB_H);
    }

    /** The rank row under the mouse: 0 for everyone, then the ranks, or -1. */
    private int rankAt(double mouseX, double mouseY) {
        if (!GuiDraw.isOver((int) mouseX, (int) mouseY, left + 8, top + HEADER_Y, RANKS_W - ScrollBar.WIDTH, rankRows * RANK_H)) return -1;
        int index = rankScroll.offset() + ((int) mouseY - top - HEADER_Y) / RANK_H;
        return index <= ranks.size() ? index : -1;
    }

    private int rowAt(double mouseX, double mouseY) {
        if (panelOnly() || !GuiDraw.isOver((int) mouseX, (int) mouseY, listX, top + LIST_Y, listW - ScrollBar.WIDTH, rows * ROW_H)) return -1;
        int index = scroll.offset() + ((int) mouseY - top - LIST_Y) / ROW_H;
        return index < shown.size() ? index : -1;
    }

    // ---------------------------------------------------------------- mouse and keys

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        setFocused(null);
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rankScroll.click(mouseX, mouseY) || !panelOnly() && scroll.click(mouseX, mouseY)) return true;
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0) {
            page = ArmyColumn.Page.values()[tab];
            if (narrow) pick(null);
            // Sorted by something that's no longer on screen would look like no order at all.
            if (sort != null && !page.columns.contains(sort)) sortBy(null, false);
            return click();
        }
        if (overNeedy(mouseX, mouseY)) {
            onlyNeedy = !onlyNeedy;
            filterAnew();
            return click();
        }
        int rank = rankAt(mouseX, mouseY);
        if (rank >= 0) {
            chooseRank(rank == 0 ? null : ranks.get(rank - 1));
            return click();
        }
        if (!panelOnly() && GuiDraw.isOver((int) mouseX, (int) mouseY, listX, top + HEADER_Y, listW, LIST_Y - HEADER_Y - 1)) {
            ArmyColumn column = null;
            for (Cell cell : cells()) if (mouseX >= cell.x && mouseX < cell.x + cell.width) column = cell.column;
            sortBy(column, sort == column && !reversed);
            return click();
        }
        int row = rowAt(mouseX, mouseY);
        if (row < 0) return false;
        SoldierInfo soldier = shown.get(row);
        long now = net.minecraft.Util.getMillis();
        boolean twice = soldier.id().equals(picked) && now - lastClick < 300L;
        lastClick = now;
        pick(soldier);
        if (twice) open();
        return click();
    }

    private void sortBy(@Nullable ArmyColumn column, boolean backwards) {
        sort = column;
        reversed = backwards;
        filter();
    }

    /** One rank, or none for everyone. With Shift held it's added to the ones already shown, or taken out again. */
    private void chooseRank(@Nullable Rank rank) {
        boolean only = RANKS.size() == 1 && RANKS.contains(rank);
        if (rank == null) {
            RANKS.clear();
        } else if (hasShiftDown()) {
            if (!RANKS.remove(rank)) RANKS.add(rank);
        } else {
            RANKS.clear();
            if (!only) RANKS.add(rank);
        }
        filterAnew();
    }

    /** After a new choice of who to see: from the top, with one of them picked. */
    private void filterAnew() {
        scroll.toTop();
        filter();
        if (narrow) pick(null);
        else if (!shown.isEmpty() && shown.stream().noneMatch(soldier -> soldier.id().equals(picked))) pick(shown.get(0));
    }

    private boolean click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return scroll.drag(mouseY) || rankScroll.drag(mouseY) || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        scroll.release();
        rankScroll.release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (mouseX < listX) rankScroll.scroll(delta, 1);
        else scroll.scroll(delta, 1);
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_DOWN || keyCode == GLFW.GLFW_KEY_UP) {
            step(keyCode == GLFW.GLFW_KEY_DOWN ? 1 : -1);
            return true;
        }
        if (!search.isFocused()) {
            if (ModKeyMappings.ARMY_LIST.matches(keyCode, scanCode)) {
                onClose();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                open();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && panelOnly()) {
            pick(null);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Picks the soldier above or below, and scrolls along. */
    private void step(int by) {
        if (shown.isEmpty()) return;
        int at = -1;
        for (int i = 0; i < shown.size(); i++) if (shown.get(i).id().equals(picked)) at = i;
        int next = Mth.clamp(at + by, 0, shown.size() - 1);
        pick(shown.get(next));
        while (next < scroll.offset()) scroll.scroll(1.0D, 1);
        while (next >= scroll.offset() + rows) scroll.scroll(-1.0D, 1);
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void tick() {
        super.tick();
        search.tick();
        if (++age % REFRESH_TICKS == 0) request();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GuiDraw.panel(g, left, top, w, h);
        g.drawString(font, title, left + 9, top + 7, GuiDraw.TEXT, false);
        if (army != null) {
            long away = army.stream().filter(SoldierInfo::isAway).count();
            Component total = away == 0 ? Component.translatable("screen.villagerarmy.army.total", army.size())
                    : Component.translatable("screen.villagerarmy.army.total_away", army.size(), away);
            g.drawString(font, total, left + w - 9 - font.width(total), top + 7, GuiDraw.LABEL, false);
        }
        drawTabs(g, mouseX, mouseY);
        drawRanks(g, mouseX, mouseY);
        boolean details = !narrow || panelOnly();
        if (!panelOnly()) drawList(g, mouseX, mouseY);
        if (details) panel.draw(g, mouseX, mouseY);
        super.render(g, mouseX, mouseY, partialTick);
        if (details) panel.drawOver(g, mouseX, mouseY);
        if (!scroll.isDragging() && !rankScroll.isDragging()) drawTooltip(g, mouseX, mouseY);
    }

    private void drawTabs(GuiGraphics g, int mouseX, int mouseY) {
        ArmyColumn.Page[] pages = ArmyColumn.Page.values();
        int hovered = tabAt(mouseX, mouseY);
        for (int i = 0; i < pages.length; i++) {
            int x = tabX(i);
            g.fill(x, top + 19, x + TAB_W, top + 19 + TAB_H, pages[i] == page ? 0xFFC8A040 : i == hovered ? 0xFF9A9A9A : 0xFF7A7A7A);
            g.renderItem(new ItemStack(pages[i].icon), x + 2, top + 19);
        }
        int x = left + w - 8 - needyW();
        g.fill(x, top + 19, x + needyW(), top + 19 + TAB_H, onlyNeedy ? 0xFFC8A040 : overNeedy(mouseX, mouseY) ? 0xFF6A6A6A : 0xFF505050);
        g.drawString(font, needyLabel(), x + 5, top + 23, onlyNeedy ? 0xFF202020 : needy == 0 ? GREY : GOLD, false);
    }

    private void drawRanks(GuiGraphics g, int mouseX, int mouseY) {
        int x = left + 8;
        GuiDraw.sunken(g, x - 1, top + HEADER_Y - 1, RANKS_W + 2, rankRows * RANK_H + 2);
        int hovered = rankAt(mouseX, mouseY);
        for (int i = 0; i < rankRows && rankScroll.offset() + i <= ranks.size() && army != null; i++) {
            int index = rankScroll.offset() + i;
            int y = top + HEADER_Y + i * RANK_H;
            Rank rank = index == 0 ? null : ranks.get(index - 1);
            boolean on = rank == null ? RANKS.isEmpty() : RANKS.contains(rank);
            if (on || index == hovered) g.fill(x, y, x + RANKS_W - ScrollBar.WIDTH, y + RANK_H, on ? 0xFF6A5520 : 0xFF3A3A3A);
            if (rank != null) insignia(g, rank, x + 1, y);
            String name = rank == null ? Component.translatable("screen.villagerarmy.wheel.all").getString() : rank.abbreviation();
            g.drawString(font, name, x + (rank == null ? 3 : 10), y + 4, on ? GOLD : WHITE, false);
            String count = Integer.toString(rank == null ? army.size() : counts.getOrDefault(rank, 0));
            g.drawString(font, count, x + RANKS_W - ScrollBar.WIDTH - 1 - font.width(count), y + 4, GREY, false);
        }
        rankScroll.draw(g);
    }

    private static void insignia(GuiGraphics g, Rank rank, int x, int y) {
        ResourceLocation insignia = RankInsignia.texture(rank);
        if (insignia == null) return;
        g.blit(insignia, x, y, RankInsignia.WIDTH / 2, RankInsignia.HEIGHT / 2, 0.0F, 0.0F, RankInsignia.WIDTH, RankInsignia.HEIGHT,
                RankInsignia.WIDTH, RankInsignia.HEIGHT);
    }

    private void drawList(GuiGraphics g, int mouseX, int mouseY) {
        List<Cell> cells = cells();
        int nameW = cells.get(0).x - listX - INSIGNIA_W - MARK_W;
        header(g, Component.translatable("screen.villagerarmy.army.soldier"), listX, cells.get(0).x - listX - MARK_W, sort == null, false);
        for (Cell cell : cells) header(g, cell.column.title(), cell.x, cell.width, sort == cell.column, true);

        GuiDraw.sunken(g, listX - 1, top + LIST_Y - 1, listW + 2, rows * ROW_H + 2);
        int hovered = rowAt(mouseX, mouseY);
        for (int i = 0; i < rows && scroll.offset() + i < shown.size(); i++) {
            SoldierInfo soldier = shown.get(scroll.offset() + i);
            int y = top + LIST_Y + i * ROW_H;
            boolean current = soldier.id().equals(picked);
            int back = current ? 0xFF4A3F1C : scroll.offset() + i == hovered ? 0xFF3A3A3A : i % 2 == 1 ? 0xFF161616 : 0;
            if (back != 0) g.fill(listX, y, listX + listW - ScrollBar.WIDTH, y + ROW_H, back);
            insignia(g, soldier.rank(), listX + 1, y + 1);
            GuiDraw.fitted(g, font, Component.literal(soldier.title()), listX + INSIGNIA_W, y + 5, nameW - 2,
                    soldier.isAway() ? GREY : soldier.state() == SoldierInfo.State.WOUNDED ? RED : WHITE);
            List<SoldierNeed> needs = SoldierNeed.in(soldier.needs());
            if (!needs.isEmpty()) {
                Integer color = needs.get(0).color().getColor();
                g.drawString(font, "!", cells.get(0).x - MARK_W + 2, y + 5, 0xFF000000 | (color == null ? 0xFFFFFF : color), false);
            }
            if (soldier.isAway()) {
                Component where = Component.translatable("screen.villagerarmy.army.state.away");
                int room = listX + listW - ScrollBar.WIDTH - cells.get(0).x;
                if (soldier.place().isKnown()) {
                    where = where.copy().append(": ").append(soldier.place().pos().toShortString());
                }
                GuiDraw.fitted(g, font, where, cells.get(0).x + 2, y + 5, room - 4, GREY);
                continue;
            }
            for (Cell cell : cells) cell.column.draw(g, font, soldier, cell.x, y, cell.width);
        }
        if (army != null && shown.isEmpty()) {
            Component empty = Component.translatable(army.isEmpty() ? "screen.villagerarmy.army.empty" : "screen.villagerarmy.unit.no_match");
            int y = top + LIST_Y + rows * ROW_H / 2 - 9;
            for (var line : font.split(empty, listW - 24)) {
                g.drawCenteredString(font, line, listX + listW / 2, y, GREY);
                y += 10;
            }
        }
        scroll.draw(g);
    }

    private void header(GuiGraphics g, Component text, int x, int width, boolean sorted, boolean centered) {
        String s = text.getString();
        int color = sorted ? GuiDraw.SERVICE_BLUE : GuiDraw.TEXT;
        if (font.width(s) > width) s = font.plainSubstrByWidth(s, width);
        int tx = centered ? x + (width - font.width(s)) / 2 : x + 1;
        g.drawString(font, s, tx, top + HEADER_Y + 1, color, false);
        if (sorted) g.fill(tx, top + HEADER_Y + 9, tx + font.width(s), top + HEADER_Y + 10, color);
    }

    private void drawTooltip(GuiGraphics g, int mouseX, int mouseY) {
        List<Component> lines = tooltip(mouseX, mouseY);
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private List<Component> tooltip(int mouseX, int mouseY) {
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0) return List.of(ArmyColumn.Page.values()[tab].title());
        if (overNeedy(mouseX, mouseY)) {
            return List.of(Component.translatable("screen.villagerarmy.army.needy.tip"),
                    Component.translatable("screen.villagerarmy.army.needy.tip2").withStyle(ChatFormatting.GRAY));
        }
        int rank = rankAt(mouseX, mouseY);
        if (rank >= 0 && army != null) {
            Rank shownRank = rank == 0 ? null : ranks.get(rank - 1);
            return List.of(shownRank == null ? Component.translatable("screen.villagerarmy.army.everyone")
                            : Component.translatable(shownRank.translationKey()).append(" (" + shownRank.payGradeLabel() + ")"),
                    Component.translatable("screen.villagerarmy.army.ranks.tip").withStyle(ChatFormatting.GRAY));
        }
        if (panelOnly()) return List.of();
        List<Cell> cells = cells();
        boolean header = GuiDraw.isOver(mouseX, mouseY, listX, top + HEADER_Y, listW, LIST_Y - HEADER_Y - 1);
        int row = rowAt(mouseX, mouseY);
        if (header && mouseX < cells.get(0).x) {
            return List.of(Component.translatable("screen.villagerarmy.army.soldier.desc"),
                    Component.translatable("screen.villagerarmy.army.sort.tip").withStyle(ChatFormatting.GRAY));
        }
        for (Cell cell : cells) {
            if (mouseX < cell.x || mouseX >= cell.x + cell.width) continue;
            if (header) return List.of(cell.column.description(), Component.translatable("screen.villagerarmy.army.sort.tip").withStyle(ChatFormatting.GRAY));
            if (row >= 0 && !shown.get(row).isAway()) return cell.column.tooltip(shown.get(row), mouseX - cell.x, cell.width);
        }
        // Over the mark after a name: what it's about.
        return row >= 0 && mouseX >= cells.get(0).x - MARK_W - 2 && mouseX < cells.get(0).x ? SoldierPanel.needs(shown.get(row)) : List.of();
    }

    @Override
    public void onClose() {
        comeBack = false;
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
