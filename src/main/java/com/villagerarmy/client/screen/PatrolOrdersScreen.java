package com.villagerarmy.client.screen;

import com.villagerarmy.item.PatrolOrdersItem;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.PatrolOrdersPacket;
import com.villagerarmy.patrol.PatrolRoute;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * The route screen of the Patrol Orders in hand: name the route, choose what soldiers do at its end
 * and when they are on duty, set how long they stop at guard posts, and undo or clear points. Every
 * change goes to the server, which writes it on the orders.
 */
public class PatrolOrdersScreen extends Screen {
    private static final int W = 220;
    private static final int H = 176;

    private final InteractionHand hand;
    private int left;
    private int top;
    private EditBox name;
    private String sentName;
    /** The route the buttons were built for; they are rebuilt when the server sends a change. */
    private PatrolRoute built;
    private boolean confirmClear;

    public PatrolOrdersScreen(InteractionHand hand) {
        super(Component.translatable("screen.villagerarmy.route"));
        this.hand = hand;
    }

    private ItemStack orders() {
        return minecraft == null || minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getItemInHand(hand);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        PatrolRoute route = PatrolOrdersItem.getRoute(orders());
        built = route;
        if (sentName == null) sentName = route.name();

        String typed = name == null ? route.name() : name.getValue();
        name = addRenderableWidget(new EditBox(font, left + 8, top + 30, W - 16, 16, Component.translatable("screen.villagerarmy.route.name")));
        name.setMaxLength(PatrolRoute.MAX_NAME);
        name.setValue(typed);
        name.setHint(Component.translatable("route.villagerarmy.unnamed"));

        addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.route.mode",
                        Component.translatable(route.mode().translationKey())), b -> send(PatrolOrdersPacket.Action.NEXT_MODE, 0))
                .bounds(left + 8, top + 66, W - 16, 18)
                .tooltip(Tooltip.create(Component.translatable(route.mode().translationKey() + ".desc"))).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.route.shift",
                        Component.translatable(route.shift().translationKey())), b -> send(PatrolOrdersPacket.Action.NEXT_SHIFT, 0))
                .bounds(left + 8, top + 88, W - 16, 18)
                .tooltip(Tooltip.create(Component.translatable(route.shift().translationKey() + ".desc"))).build());

        addRenderableWidget(Button.builder(Component.literal("-"),
                b -> send(PatrolOrdersPacket.Action.STOP_SECONDS, route.stopSeconds() - (hasShiftDown() ? 10 : 1)))
                .bounds(left + 8, top + 110, 20, 18).build());
        addRenderableWidget(Button.builder(Component.literal("+"),
                b -> send(PatrolOrdersPacket.Action.STOP_SECONDS, route.stopSeconds() + (hasShiftDown() ? 10 : 1)))
                .bounds(left + W - 28, top + 110, 20, 18).build());

        Button undo = addRenderableWidget(Button.builder(Component.translatable("screen.villagerarmy.route.undo"),
                b -> send(PatrolOrdersPacket.Action.UNDO, 0)).bounds(left + 8, top + 132, (W - 20) / 2, 18).build());
        undo.active = !route.isEmpty() && !PatrolOrdersItem.isRecording(orders());
        Button clear = addRenderableWidget(Button.builder(Component.translatable(confirmClear
                        ? "screen.villagerarmy.route.clear.confirm" : "screen.villagerarmy.route.clear"), b -> clear())
                .bounds(left + W / 2 + 2, top + 132, (W - 20) / 2, 18).build());
        clear.active = undo.active;

        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(left + W / 2 - 40, top + H - 22, 80, 18).build());
    }

    private void clear() {
        if (!confirmClear) {
            confirmClear = true;
            rebuildWidgets();
            return;
        }
        confirmClear = false;
        send(PatrolOrdersPacket.Action.CLEAR, 0);
    }

    private void send(PatrolOrdersPacket.Action action, int value) {
        ModNetwork.CHANNEL.sendToServer(new PatrolOrdersPacket(hand, action, value, ""));
    }

    @Override
    public void tick() {
        name.tick();
        if (!(orders().getItem() instanceof PatrolOrdersItem)) {
            onClose();
            return;
        }
        PatrolRoute route = PatrolOrdersItem.getRoute(orders());
        if (!route.save().equals(built.save())) rebuildWidgets();
    }

    @Override
    public void onClose() {
        String typed = name.getValue().strip();
        if (!typed.equals(sentName) && orders().getItem() instanceof PatrolOrdersItem) {
            ModNetwork.CHANNEL.sendToServer(new PatrolOrdersPacket(hand, PatrolOrdersPacket.Action.RENAME, 0, typed));
            sentName = typed;
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        GuiDraw.panel(g, left, top, W, H);
        PatrolRoute route = built;
        g.drawString(font, title, left + 8, top + 8, GuiDraw.TEXT, false);
        g.drawString(font, Component.translatable("screen.villagerarmy.route.name"), left + 8, top + 20, GuiDraw.LABEL, false);
        Component info = route.isEmpty() ? Component.translatable("item.villagerarmy.patrol_orders.empty")
                : Component.translatable("item.villagerarmy.patrol_orders.points", route.size(), Math.round(route.length()), route.stops());
        GuiDraw.fitted(g, font, info, left + 8, top + 52, W - 16, GuiDraw.SERVICE_BLUE);
        Component stop = Component.translatable("screen.villagerarmy.route.stop", route.stopSeconds());
        g.drawString(font, stop, left + (W - font.width(stop)) / 2, top + 115, GuiDraw.TEXT, false);
        if (PatrolOrdersItem.isRecording(orders())) {
            Component recording = Component.translatable("item.villagerarmy.patrol_orders.recording");
            g.drawString(font, recording, left + W - 8 - font.width(recording), top + 8, GuiDraw.RED, false);
        }
        GuiDraw.fitted(g, font, Component.translatable("screen.villagerarmy.route.hint"), left + 8, top + 154, W - 16, GuiDraw.LABEL);
        super.render(g, mouseX, mouseY, partialTick);
    }
}
