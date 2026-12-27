package com.villagerarmy.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.villagerarmy.client.AttackAreaRenderer;
import com.villagerarmy.client.ClientArmyCache;
import com.villagerarmy.client.ModKeyMappings;
import com.villagerarmy.client.UnitInfo;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.network.IssueOrderPacket;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RequestArmySummaryPacket;
import com.villagerarmy.order.OrderCategory;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import com.villagerarmy.order.Selector;
import com.villagerarmy.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The radial command wheel.
 * <ul>
 *   <li>Hold the wheel key (X by default), point at an order and let go to give it.</li>
 *   <li>Let go anywhere else and the wheel stays open: click an order, a page tab or a unit type.</li>
 *   <li>Scroll or press A/D to change page, press 0-5 to pick who listens, Esc or right-click to close.</li>
 * </ul>
 * Orders that need a target (Move here, Attack, Protect...) use whatever your crosshair was on when
 * the wheel opened; the wheel shows that target under the order's name. The page and unit type
 * are remembered between uses.
 */
public class CommandWheelScreen extends Screen {
    /** How long other mods' screens are kept from replacing the wheel after it opens. */
    private static final long GUARD_MILLIS = 400L;
    private static final double LOOK_RANGE = 64.0D;
    private static final int DEAD_ZONE = 20;
    private static final float GAP = 0.025F;
    private static final int TAB_W = 24;
    private static final int TAB_H = 20;
    private static final int UNIT_W = 26;
    private static final int UNIT_H = 18;

    private static final int SLICE = 0xB0202020;
    private static final int SLICE_HOVER = 0xE0C8A040;
    private static final int CENTER = 0xC0101010;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFAAAAAA;
    private static final int DIM = 0xFF666666;
    private static final int GOLD = 0xFFFFD45A;
    private static final int GREEN = 0xFF7EE07E;
    private static final int RED = 0xFFFF6B6B;

    private static final Map<OrderType, ItemStack> ICONS = new EnumMap<>(OrderType.class);
    private static final Map<OrderCategory, ItemStack> TAB_ICONS = new EnumMap<>(OrderCategory.class);
    private static final Map<UnitType, ItemStack> UNIT_ICONS = new EnumMap<>(UnitType.class);

    private static int page;
    /** Who listens: a {@link Selector} (everyone, a unit type, melee, ranged or one of the commander's groups). */
    private static int unit = Selector.ALL;
    /** The "new group" button at the end of the group bar. */
    private static final int NEW_GROUP = -2;
    /** The soldier whose unit {@link Selector#LEADER_UNIT} stands for, by entity id. */
    private static int leaderId = -1;
    private static final ItemStack MELEE_ICON = new ItemStack(Items.IRON_AXE);
    private static final ItemStack RANGED_ICON = new ItemStack(Items.ARROW);
    private static final ItemStack ARMY_LIST_ICON = new ItemStack(Items.WRITABLE_BOOK);
    private static final ItemStack MEDICS_ICON = new ItemStack(ModItems.BANDAGE.get());

    private final long openedAt = Util.getMillis();
    private int outerRadius;
    private int innerRadius;
    private int hovered = -1;
    private boolean finished;
    private boolean requestedSummary;
    /** True once the key was let go without choosing anything: the wheel then waits for clicks. */
    private boolean sticky;
    /**
     * Where the mouse was when the wheel opened, and whether it has moved since. The game puts the
     * cursor in the middle of the window, which may already sit on a slice; nothing counts as pointed
     * at until the player moves the mouse, so tapping the key never gives an order by accident.
     */
    private double startMouseX = Double.NaN;
    private double startMouseY = Double.NaN;
    private boolean pointerMoved;
    private static final double MOVE_THRESHOLD_SQR = 6.0D * 6.0D;

    /** What the crosshair is on, for orders that need a target. Refreshed a few times a second. */
    @Nullable private Entity lookedEntity;
    @Nullable private BlockPos lookedBlock;

    /** Creates the command wheel screen. */
    public CommandWheelScreen() {
        super(Component.translatable("screen.villagerarmy.wheel"));
    }

    /** True for a moment after opening, while a mod sharing the key might try to cover the wheel. */
    public boolean isJustOpened() {
        return Util.getMillis() - openedAt < GUARD_MILLIS;
    }

    private static ItemStack icon(OrderType order) {
        return ICONS.computeIfAbsent(order, o -> new ItemStack(o.icon()));
    }

    private static OrderCategory category() {
        return OrderCategory.values()[page];
    }

    private static List<OrderType> orders() {
        return category().orders();
    }

    @Override
    protected void init() {
        // Size the wheel to the window, leaving room for the tabs above and the unit types below.
        outerRadius = Mth.clamp((height - 140) / 2, 56, 104);
        innerRadius = Math.max(30, Math.round(outerRadius * 0.36F));
        if (!requestedSummary) {
            requestedSummary = true;
            ModNetwork.CHANNEL.sendToServer(new RequestArmySummaryPacket());
        }
        if (Double.isNaN(startMouseX)) centreCursor();
        updateLookTarget();
    }

    /**
     * Puts the mouse pointer in the middle of the wheel, so pointing at an order is a flick in its
     * direction and a quick tap of the key lands in the empty centre.
     */
    private void centreCursor() {
        var window = minecraft.getWindow();
        double scale = window.getGuiScale();
        GLFW.glfwSetCursorPos(window.getWindow(), cx() * scale, cy() * scale);
        startMouseX = cx();
        startMouseY = cy();
    }

    /** The pointer's position right now, in screen units, read straight from the window. */
    private double[] liveMouse() {
        var window = minecraft.getWindow();
        double[] x = new double[1];
        double[] y = new double[1];
        GLFW.glfwGetCursorPos(window.getWindow(), x, y);
        return new double[] {x[0] * width / window.getScreenWidth(), y[0] * height / window.getScreenHeight()};
    }

    private void refreshHover(double mouseX, double mouseY) {
        if (Double.isNaN(startMouseX)) {
            startMouseX = mouseX;
            startMouseY = mouseY;
        }
        if (!pointerMoved) {
            double dx = mouseX - startMouseX;
            double dy = mouseY - startMouseY;
            pointerMoved = dx * dx + dy * dy > MOVE_THRESHOLD_SQR;
        }
        hovered = pointerMoved ? sliceAt(mouseX, mouseY, false) : -1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        // The key's release can arrive while another window has focus; check it every tick too.
        if (!sticky && !ModKeyMappings.isWheelKeyHeld()) onWheelKeyReleased();
        if (minecraft != null && minecraft.player != null && minecraft.player.tickCount % 5 == 0) updateLookTarget();
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (ModKeyMappings.COMMAND_WHEEL.matches(keyCode, scanCode)) {
            if (!sticky) onWheelKeyReleased();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    /** Letting go on an order gives it; letting go anywhere else leaves the wheel open for the mouse. */
    private void onWheelKeyReleased() {
        if (finished || sticky) return;
        // Use where the pointer is right now, not where it was when the last frame was drawn.
        double[] mouse = liveMouse();
        refreshHover(mouse[0], mouse[1]);
        if (pointerMoved && overArmyList(mouse[0], mouse[1])) {
            openArmyList();
            return;
        }
        if (hoveredOrder() != null) {
            confirm();
        } else {
            sticky = true;
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (ModKeyMappings.COMMAND_WHEEL.matches(keyCode, scanCode)) {
            // Pressing the key again while the wheel is held open gives the order under the mouse, or closes it.
            if (sticky) confirm();
            return true;
        }
        int digit = digitFor(keyCode);
        List<Integer> selectors = ClientArmyCache.selectors();
        if (digit >= 0 && digit < selectors.size()) {
            unit = selectors.get(digit);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
            turnPage(1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
            turnPage(-1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private static int digitFor(int keyCode) {
        if (keyCode >= GLFW.GLFW_KEY_0 && keyCode <= GLFW.GLFW_KEY_9) return keyCode - GLFW.GLFW_KEY_0;
        if (keyCode >= GLFW.GLFW_KEY_KP_0 && keyCode <= GLFW.GLFW_KEY_KP_9) return keyCode - GLFW.GLFW_KEY_KP_0;
        return -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta != 0) turnPage(delta < 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            // Right-click one of your groups to rename or delete it.
            int clicked = unitAt(mouseX, mouseY);
            if (clicked != -1 && Selector.isCustom(clicked)) {
                int id = Selector.groupOf(clicked);
                finished = true;
                minecraft.setScreen(GroupEditScreen.edit(id, ClientArmyCache.groupName(id)));
                return true;
            }
            finished = true;
            onClose();
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(mouseX, mouseY, button);

        if (overArmyList(mouseX, mouseY)) {
            openArmyList();
            return true;
        }
        int tab = tabAt(mouseX, mouseY);
        if (tab >= 0) {
            if (tab != page) playClick();
            page = tab;
            hovered = -1;
            sticky = true;
            return true;
        }
        int clickedUnit = unitAt(mouseX, mouseY);
        if (clickedUnit == Selector.LEADER_UNIT) {
            RecruitEntity leader = candidateLeader();
            if (leader != null) leaderId = leader.getId();
        }
        if (clickedUnit == NEW_GROUP) {
            playClick();
            finished = true;
            minecraft.setScreen(GroupEditScreen.create(unit, ClientArmyCache.count(unit), ClientArmyCache.unitName(unit)));
            return true;
        }
        if (clickedUnit >= 0) {
            if (clickedUnit != unit) playClick();
            unit = clickedUnit;
            sticky = true;
            return true;
        }
        // Work out the slice from the click itself rather than the last frame drawn.
        int slice = sliceAt(mouseX, mouseY, true);
        if (slice >= 0) {
            hovered = slice;
            confirm();
        }
        return true;
    }

    private void turnPage(int step) {
        page = Math.floorMod(page + step, OrderCategory.values().length);
        hovered = -1;
    }

    private void playClick() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    /** Gives the hovered order (if any) and closes the wheel. */
    private void confirm() {
        if (finished) return;
        finished = true;
        OrderType order = hoveredOrder();
        onClose();
        if (order == null) return;
        playClick();
        if (order == OrderType.ATTACK && areaCenter != null) AttackAreaRenderer.linger(areaCenter, areaRadius);
        ModNetwork.CHANNEL.sendToServer(new IssueOrderPacket(order, unit, unit == Selector.LEADER_UNIT ? leaderId : IssueOrderPacket.ALL_IN_RANGE));
    }

    @Nullable
    private OrderType hoveredOrder() {
        List<OrderType> orders = orders();
        return hovered >= 0 && hovered < orders.size() ? orders.get(hovered) : null;
    }

    // ---------------------------------------------------------------- layout

    private int cx() { return width / 2; }
    private int cy() { return height / 2 - 20; }

    private int tabsLeft() {
        int count = OrderCategory.values().length;
        return cx() - (count * (TAB_W + 2) - 2) / 2;
    }

    private int tabsTop() { return cy() - outerRadius - TAB_H - 14; }

    private int unitsTop() { return cy() + outerRadius + 46; }

    /** One button along the bottom: a selector, or {@link #NEW_GROUP}. */
    private record UnitButton(int selector, int x, int y) {}

    /**
     * The buttons along the bottom: everyone, the unit types, melee, ranged and medics on the first row, then
     * the commander's own groups and a "+" for a new one, as many rows as they need.
     */
    private List<UnitButton> unitButtons() {
        List<UnitButton> buttons = new ArrayList<>();
        int top = unitsTop();
        int step = UNIT_W + 2;
        int builtIn = Selector.BUILT_IN;
        int left = cx() - (builtIn * step - 2) / 2;
        for (int s = 0; s < builtIn; s++) buttons.add(new UnitButton(s, left + s * step, top));
        List<Integer> rest = new ArrayList<>();
        if (candidateLeader() != null) rest.add(Selector.LEADER_UNIT);
        for (var group : ClientArmyCache.groups()) rest.add(Selector.custom(group.id()));
        rest.add(NEW_GROUP);
        int perRow = Math.max(builtIn, (width - 16) / step);
        for (int i = 0; i < rest.size(); i += perRow) {
            int inRow = Math.min(perRow, rest.size() - i);
            int rowLeft = cx() - (inRow * step - 2) / 2;
            int y = top + (UNIT_H + 2) * (1 + i / perRow);
            for (int j = 0; j < inRow; j++) buttons.add(new UnitButton(rest.get(i + j), rowLeft + j * step, y));
        }
        return buttons;
    }

    private Component armyListLabel() {
        return Component.translatable("screen.villagerarmy.army");
    }

    /** The button in the top right corner that opens the army list. */
    private boolean overArmyList(double mouseX, double mouseY) {
        int w = font.width(armyListLabel()) + 28;
        return mouseX >= width - w - 6 && mouseX < width - 6 && mouseY >= 6 && mouseY < 6 + TAB_H;
    }

    private void openArmyList() {
        playClick();
        finished = true;
        minecraft.setScreen(new ArmyListScreen());
    }

    private void drawArmyList(GuiGraphics g, int mouseX, int mouseY) {
        int w = font.width(armyListLabel()) + 28;
        int x = width - w - 6;
        boolean over = overArmyList(mouseX, mouseY);
        g.fill(x, 6, x + w, 6 + TAB_H, over ? 0xE0C8A040 : 0xB0202020);
        g.renderItem(ARMY_LIST_ICON, x + 3, 8);
        g.drawString(font, armyListLabel(), x + 22, 12, over ? 0xFF202020 : WHITE, false);
        if (over && !ModKeyMappings.ARMY_LIST.isUnbound()) {
            g.renderTooltip(font, Component.translatable("screen.villagerarmy.wheel.army_list",
                    ModKeyMappings.ARMY_LIST.getTranslatedKeyMessage()), mouseX, 6 + TAB_H + 18);
        }
    }

    private int tabAt(double mouseX, double mouseY) {
        int top = tabsTop();
        if (mouseY < top || mouseY >= top + TAB_H) return -1;
        int i = (int) Math.floor((mouseX - tabsLeft()) / (TAB_W + 2));
        return i >= 0 && i < OrderCategory.values().length && mouseX - tabsLeft() - i * (TAB_W + 2) < TAB_W ? i : -1;
    }

    /** The selector (or {@link #NEW_GROUP}) of the button under the mouse, or -1. */
    private int unitAt(double mouseX, double mouseY) {
        for (UnitButton button : unitButtons()) {
            if (mouseX >= button.x && mouseX < button.x + UNIT_W && mouseY >= button.y && mouseY < button.y + UNIT_H) {
                return button.selector;
            }
        }
        return -1;
    }

    /**
     * Slice under the mouse: 0 at the top, counting clockwise. While holding the key, pointing past
     * the ring still counts (a flick of the mouse is enough); clicks have to land on the ring.
     */
    private int sliceAt(double mouseX, double mouseY, boolean click) {
        if (overArmyList(mouseX, mouseY) || tabAt(mouseX, mouseY) >= 0 || unitAt(mouseX, mouseY) != -1) return -1;
        double dx = mouseX - cx();
        double dy = mouseY - cy();
        double distSqr = dx * dx + dy * dy;
        if (distSqr < DEAD_ZONE * DEAD_ZONE) return -1;
        if (click || sticky) {
            double reach = outerRadius + 12;
            if (distSqr > reach * reach) return -1;
        }
        int count = orders().size();
        double angle = Math.atan2(dx, -dy);
        if (angle < 0) angle += Math.PI * 2;
        double slice = Math.PI * 2 / count;
        return (int) Math.floor((angle + slice / 2) / slice) % count;
    }

    // ---------------------------------------------------------------- crosshair target

    @Nullable private Vec3 areaCenter;
    private double areaRadius;

    /**
     * Shows on the ground what Attack will go for: a ring around the creature in the crosshair, or
     * the area around the block, where any hostile mobs get attacked first.
     */
    private void previewAttackArea() {
        areaCenter = null;
        if (lookedEntity instanceof LivingEntity living) {
            areaCenter = living.position();
            areaRadius = Math.max(0.7D, living.getBbWidth() * 0.75D + 0.3D);
        } else if (lookedBlock != null) {
            areaCenter = Vec3.atBottomCenterOf(lookedBlock.above());
            areaRadius = OrderService.ATTACK_AREA_RADIUS;
        }
        if (areaCenter != null) AttackAreaRenderer.preview(areaCenter, areaRadius);
    }

    private void updateLookTarget() {
        lookedEntity = null;
        lookedBlock = null;
        if (minecraft == null) return;
        Entity camera = minecraft.getCameraEntity();
        if (camera == null) return;
        Vec3 eye = camera.getEyePosition(1.0F);
        Vec3 view = camera.getViewVector(1.0F);
        HitResult blockHit = camera.pick(LOOK_RANGE, 1.0F, false);
        double reach = blockHit.getType() == HitResult.Type.MISS ? LOOK_RANGE : blockHit.getLocation().distanceTo(eye);
        AABB box = camera.getBoundingBox().expandTowards(view.scale(reach)).inflate(1.0D);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(camera, eye, eye.add(view.scale(reach)), box,
                e -> e.isAlive() && !e.isSpectator() && e.isPickable(), reach * reach);
        if (entityHit != null) lookedEntity = entityHit.getEntity();
        if (blockHit instanceof BlockHitResult block && blockHit.getType() == HitResult.Type.BLOCK) {
            lookedBlock = block.getBlockPos();
        }
    }

    /** "Target: Zombie" or "Target: block at 12, 64, -30", or a red reminder to aim first. */
    @Nullable
    private Component targetLine(OrderType order) {
        Component entity = lookedEntity == null ? null : lookedEntity.getDisplayName();
        Component block = lookedBlock == null ? null : Component.translatable("screen.villagerarmy.wheel.target.block",
                lookedBlock.getX(), lookedBlock.getY(), lookedBlock.getZ());
        return switch (order.aim()) {
            case NONE -> null;
            case BLOCK -> block != null ? Component.translatable("screen.villagerarmy.wheel.target", block)
                    : Component.translatable("screen.villagerarmy.wheel.aim.block");
            case ENTITY -> entity != null ? Component.translatable("screen.villagerarmy.wheel.target", entity)
                    : Component.translatable("screen.villagerarmy.wheel.aim.entity");
            case ENTITY_OR_BLOCK -> entity != null ? Component.translatable("screen.villagerarmy.wheel.target", entity)
                    : block != null ? Component.translatable("screen.villagerarmy.wheel.target.near", block)
                    : Component.translatable("screen.villagerarmy.wheel.aim.any");
        };
    }

    private boolean hasTarget(OrderType order) {
        return switch (order.aim()) {
            case NONE -> true;
            case BLOCK -> lookedBlock != null;
            case ENTITY -> lookedEntity != null;
            case ENTITY_OR_BLOCK -> lookedEntity != null || lookedBlock != null;
        };
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(0, 0, width, height, 0x60000000);
        int cx = cx();
        int cy = cy();
        List<OrderType> orders = orders();
        int count = orders.size();
        refreshHover(mouseX, mouseY);

        drawRing(g, cx, cy, count);
        double slice = Math.PI * 2 / count;
        int iconRadius = (innerRadius + outerRadius) / 2;
        for (int i = 0; i < count; i++) {
            double angle = i * slice;
            int ix = cx + (int) Math.round(Math.sin(angle) * iconRadius);
            int iy = cy - (int) Math.round(Math.cos(angle) * iconRadius);
            g.renderItem(icon(orders.get(i)), ix - 8, iy - 8);
        }

        drawTabs(g, mouseX, mouseY);
        drawArmyList(g, mouseX, mouseY);
        g.drawCenteredString(font, Component.translatable(category().translationKey()), cx, cy - outerRadius - 11, GOLD);

        // Who is listening, in the middle. A group deleted since falls back to everyone.
        if (!ClientArmyCache.exists(unit) || unit == Selector.LEADER_UNIT && chosenLeader() == null) unit = Selector.ALL;
        int total = unitCount(unit);
        String name = unitName(unit).getString();
        if (font.width(name) > innerRadius * 2 - 8) name = font.plainSubstrByWidth(name, innerRadius * 2 - 14) + "..";
        g.drawCenteredString(font, name, cx, cy - 9, WHITE);
        g.drawCenteredString(font, total == 0 ? Component.translatable("screen.villagerarmy.wheel.none")
                : Component.translatable("screen.villagerarmy.wheel.count", total), cx, cy + 2, total == 0 ? RED : GREY);

        // The hovered order: its name, what it does, and what it would aim at.
        OrderType order = hoveredOrder();
        if (order == OrderType.ATTACK) previewAttackArea();
        int textY = cy + outerRadius + 6;
        if (order != null) {
            g.drawCenteredString(font, Component.translatable(order.translationKey()), cx, textY, WHITE);
            g.drawCenteredString(font, Component.translatable(order.descriptionKey()), cx, textY + 11, GREY);
            Component target = targetLine(order);
            if (target != null) g.drawCenteredString(font, target, cx, textY + 22, hasTarget(order) ? GREEN : RED);
        } else {
            g.drawCenteredString(font, Component.translatable("screen.villagerarmy.wheel.pick"), cx, textY + 11, GREY);
        }

        drawUnits(g, mouseX, mouseY);

        Component hint = sticky
                ? Component.translatable("screen.villagerarmy.wheel.hint_click")
                : Component.translatable("screen.villagerarmy.wheel.hint");
        // Trimmed rather than cut off at the edges in a small window.
        String hintText = hint.getString();
        if (font.width(hintText) > width - 8) hintText = font.plainSubstrByWidth(hintText, width - 16) + "..";
        g.drawCenteredString(font, hintText, cx, height - 11, GREY);
    }

    /** One tab per page along the top, with the page's icon. */
    private void drawTabs(GuiGraphics g, int mouseX, int mouseY) {
        OrderCategory[] categories = OrderCategory.values();
        int top = tabsTop();
        int hoveredTab = tabAt(mouseX, mouseY);
        for (int i = 0; i < categories.length; i++) {
            int x = tabsLeft() + i * (TAB_W + 2);
            boolean current = i == page;
            g.fill(x, top, x + TAB_W, top + TAB_H, current ? 0xE0C8A040 : i == hoveredTab ? 0xC0505050 : 0xB0202020);
            g.renderItem(TAB_ICONS.computeIfAbsent(categories[i], c -> new ItemStack(c.icon())), x + (TAB_W - 16) / 2, top + 2);
        }
        if (hoveredTab >= 0 && hoveredTab != page) {
            g.renderTooltip(font, Component.translatable(categories[hoveredTab].translationKey()), mouseX, mouseY);
        }
    }

    /**
     * The group buttons along the bottom: everyone, each unit type, melee, ranged, medics, then the
     * commander's own groups and "+". The chosen one is gold, empty ones are dimmed.
     */
    private void drawUnits(GuiGraphics g, int mouseX, int mouseY) {
        int top = unitsTop();
        int hoveredUnit = unitAt(mouseX, mouseY);
        for (UnitButton button : unitButtons()) {
            int i = button.selector;
            int x = button.x;
            int y = button.y;
            boolean current = i == unit && (i != Selector.LEADER_UNIT || candidateLeader() == chosenLeader());
            boolean empty = i != NEW_GROUP && unitCount(i) == 0;
            g.fill(x, y, x + UNIT_W, y + UNIT_H, current ? 0xE0C8A040 : i == hoveredUnit ? 0xC0505050 : 0xB0202020);
            UnitType type = i > 0 && i <= UnitType.COUNT ? UnitType.byId(i) : null;
            ItemStack icon = type != null ? UNIT_ICONS.computeIfAbsent(type, t -> new ItemStack(t.icon()))
                    : i == Selector.MELEE ? MELEE_ICON : i == Selector.RANGED ? RANGED_ICON
                    : i == Selector.MEDICS ? MEDICS_ICON : null;
            if (icon == null) {
                String label = i == NEW_GROUP ? "+" : i == Selector.ALL
                        ? Component.translatable("screen.villagerarmy.wheel.all").getString()
                        : i == Selector.LEADER_UNIT ? shortName(candidateLeader().getRank().abbreviation())
                        : shortName(ClientArmyCache.unitName(i).getString());
                int color = current ? 0xFF202020 : empty ? DIM : i == NEW_GROUP ? GREEN : WHITE;
                g.drawString(font, label, x + (UNIT_W - font.width(label)) / 2, y + (UNIT_H - 8) / 2, color, false);
            } else {
                int top2 = y;
                g.renderItem(icon, x + (UNIT_W - 16) / 2, top2 + 1);
                // Dim the units nobody is in. Items draw well above the GUI, so the shade goes higher still.
                if (empty && !current) {
                    g.pose().pushPose();
                    g.pose().translate(0.0F, 0.0F, 250.0F);
                    g.fill(x, top2, x + UNIT_W, top2 + UNIT_H, 0x90202020);
                    g.pose().popPose();
                }
            }
        }
        g.drawCenteredString(font, Component.translatable("screen.villagerarmy.wheel.group"), cx(), top - 10, GREY);
        if (hoveredUnit == NEW_GROUP) {
            g.renderComponentTooltip(font, List.of(Component.translatable("screen.villagerarmy.wheel.new_group"),
                    Component.translatable("screen.villagerarmy.wheel.new_group.tip").withStyle(ChatFormatting.GRAY)), mouseX, mouseY);
        } else if (hoveredUnit >= 0) {
            RecruitEntity leader = hoveredUnit == Selector.LEADER_UNIT ? candidateLeader() : null;
            List<Component> lines = new ArrayList<>(List.of(leader != null ? UnitInfo.leaderUnitName(leader) : unitName(hoveredUnit),
                    Component.translatable("screen.villagerarmy.wheel.count", leader != null ? leaderUnitSize(leader) : unitCount(hoveredUnit))));
            if (leader != null) lines.add(Component.translatable("screen.villagerarmy.wheel.leader_unit.tip").withStyle(ChatFormatting.GRAY));
            if (Selector.isCustom(hoveredUnit)) {
                lines.add(Component.translatable("screen.villagerarmy.wheel.group.tip").withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    /** The leader the crosshair is on, if it is one of the player's soldiers leading a unit. */
    @Nullable
    private RecruitEntity lookedLeader() {
        return lookedEntity instanceof RecruitEntity recruit && isLeaderOfMine(recruit) ? recruit : null;
    }

    /** The leader whose unit is chosen now, if it is still around and still leads one. */
    @Nullable
    private RecruitEntity chosenLeader() {
        if (minecraft == null || minecraft.level == null) return null;
        return minecraft.level.getEntity(leaderId) instanceof RecruitEntity recruit && isLeaderOfMine(recruit) ? recruit : null;
    }

    /** The leader the unit button stands for: the one looked at, or else the one already chosen. */
    @Nullable
    private RecruitEntity candidateLeader() {
        RecruitEntity looked = lookedLeader();
        return looked != null ? looked : unit == Selector.LEADER_UNIT ? chosenLeader() : null;
    }

    private boolean isLeaderOfMine(RecruitEntity recruit) {
        UnitInfo info = UnitInfo.of(recruit);
        return recruit.isAlive() && minecraft.player != null && recruit.isOwnedBy(minecraft.player) && info != null && info.leads();
    }

    private static int leaderUnitSize(RecruitEntity leader) {
        UnitInfo info = UnitInfo.of(leader);
        return info == null ? 1 : info.size();
    }

    /** A selector's name, including a leader's unit. */
    private Component unitName(int selector) {
        RecruitEntity leader = selector == Selector.LEADER_UNIT ? chosenLeader() : null;
        return leader != null ? UnitInfo.leaderUnitName(leader) : ClientArmyCache.unitName(selector);
    }

    /** How many soldiers a selector reaches, including a leader's unit. */
    private int unitCount(int selector) {
        if (selector != Selector.LEADER_UNIT) return ClientArmyCache.count(selector);
        RecruitEntity leader = candidateLeader();
        return leader == null ? 0 : leaderUnitSize(leader);
    }

    /** A group's name cut down to fit its button. */
    private String shortName(String name) {
        if (font.width(name) <= UNIT_W - 4) return name;
        return font.plainSubstrByWidth(name, UNIT_W - 4);
    }

    /** Draws the ring of slices as triangles; the hovered slice is highlighted. */
    private void drawRing(GuiGraphics g, int cx, int cy, int count) {
        g.flush();
        Matrix4f matrix = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        double slice = Math.PI * 2 / count;
        for (int i = 0; i < count; i++) {
            int color = i == hovered ? SLICE_HOVER : SLICE;
            int outer = i == hovered ? outerRadius + 4 : outerRadius;
            double start = (i - 0.5D) * slice + GAP;
            double end = (i + 0.5D) * slice - GAP;
            annulus(buffer, matrix, cx, cy, innerRadius, outer, start, end, color);
        }
        annulus(buffer, matrix, cx, cy, 0, innerRadius - 4, 0, Math.PI * 2, CENTER);

        BufferUploader.drawWithShader(buffer.end());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void annulus(BufferBuilder buffer, Matrix4f matrix, int cx, int cy, float inner, float outer,
                                double start, double end, int argb) {
        int a = argb >>> 24;
        int r = (argb >> 16) & 0xFF;
        int gr = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        int steps = Math.max(4, (int) Math.ceil((end - start) / (Math.PI / 36)));
        for (int s = 0; s < steps; s++) {
            double a0 = Mth.lerp((double) s / steps, start, end);
            double a1 = Mth.lerp((double) (s + 1) / steps, start, end);
            float sin0 = (float) Math.sin(a0);
            float cos0 = (float) Math.cos(a0);
            float sin1 = (float) Math.sin(a1);
            float cos1 = (float) Math.cos(a1);
            float ix0 = cx + sin0 * inner, iy0 = cy - cos0 * inner;
            float ox0 = cx + sin0 * outer, oy0 = cy - cos0 * outer;
            float ix1 = cx + sin1 * inner, iy1 = cy - cos1 * inner;
            float ox1 = cx + sin1 * outer, oy1 = cy - cos1 * outer;
            buffer.vertex(matrix, ix0, iy0, 0).color(r, gr, b, a).endVertex();
            buffer.vertex(matrix, ox0, oy0, 0).color(r, gr, b, a).endVertex();
            buffer.vertex(matrix, ox1, oy1, 0).color(r, gr, b, a).endVertex();
            buffer.vertex(matrix, ix0, iy0, 0).color(r, gr, b, a).endVertex();
            buffer.vertex(matrix, ox1, oy1, 0).color(r, gr, b, a).endVertex();
            buffer.vertex(matrix, ix1, iy1, 0).color(r, gr, b, a).endVertex();
        }
    }
}
