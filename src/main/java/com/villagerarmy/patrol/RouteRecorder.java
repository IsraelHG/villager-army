package com.villagerarmy.patrol;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.item.PatrolOrdersItem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Records a commander's walk onto Patrol Orders. While recording it notes, tick by tick:
 * <ul>
 *   <li>a point about every block walked, and wherever the gait changes;</li>
 *   <li>running, sneaking and swimming, and every jump, at the spot it was taken from;</li>
 *   <li>stops: standing still for a second or more makes a stop as long as the wait, facing the way
 *       the commander faced.</li>
 * </ul>
 * Using the orders again stops the recording and adds it to the route; straight stretches are thinned
 * out so the route stays small. Dying, logging out or changing dimension also stops it.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class RouteRecorder {
    /** Distance between recorded points on a straight walk. */
    public static final double SPACING = 1.0D;
    /** Ticks standing still before it counts as a stop. */
    public static final int STOP_TICKS = 20;
    /** Movement per tick below which the commander counts as standing still. */
    private static final double STILL = 0.02D;

    private static final Map<UUID, Recording> RECORDINGS = new HashMap<>();

    private RouteRecorder() {}

    /** A recording in progress. Public so tests can feed it a moving player. */
    public static final class Recording {
        final UUID id;
        final PatrolRoute route = new PatrolRoute();
        final int existing;
        int ticks;
        int stillTicks;
        @Nullable Vec3 lastTick;
        boolean wasOnGround = true;

        public Recording(UUID id, int existing) {
            this.id = id;
            this.existing = existing;
        }

        /** What has been recorded so far. */
        public PatrolRoute route() {
            return route;
        }

        int total() {
            return existing + route.size();
        }
    }

    public static boolean isRecording(Player player) {
        return RECORDINGS.containsKey(player.getUUID());
    }

    /** Starts recording onto these orders, or stops if a recording is already running. */
    public static void toggle(ServerPlayer player, ItemStack orders) {
        if (isRecording(player)) {
            stop(player);
            return;
        }
        PatrolRoute route = PatrolOrdersItem.getRoute(orders);
        if (!route.isEmpty() && !route.isIn(player.level())) {
            player.displayClientMessage(Component.translatable("message.villagerarmy.route.other_dimension")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (route.isFull()) {
            player.displayClientMessage(Component.translatable("message.villagerarmy.route.full", PatrolRoute.MAX_POINTS)
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        UUID id = UUID.randomUUID();
        PatrolOrdersItem.markRecording(orders, id);
        RECORDINGS.put(player.getUUID(), new Recording(id, route.size()));
        player.sendSystemMessage(Component.translatable("message.villagerarmy.route.recording").withStyle(ChatFormatting.GOLD));
    }

    /**
     * Stops recording and adds what was recorded to the orders it started on, wherever they are in
     * the commander's inventory.
     */
    public static void stop(ServerPlayer player) {
        Recording recording = RECORDINGS.remove(player.getUUID());
        if (recording == null) return;
        ItemStack orders = PatrolOrdersItem.findRecording(player, recording.id);
        if (orders.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.villagerarmy.route.lost").withStyle(ChatFormatting.RED));
            return;
        }
        PatrolRoute route = PatrolOrdersItem.getRoute(orders);
        int from = route.size();
        for (RoutePoint point : recording.route.points()) {
            if (!route.add(player.level(), point)) break;
        }
        route.simplify(Math.max(1, from));
        PatrolOrdersItem.setRoute(orders, route);
        PatrolOrdersItem.markRecording(orders, null);
        player.sendSystemMessage(Component.translatable("message.villagerarmy.route.saved", route.size(),
                Math.round(route.length()), route.stops()).withStyle(ChatFormatting.GOLD));
    }

    /**
     * Marks a stop at the latest recorded point, facing the way the commander faces: using the orders
     * on a block while recording. Returns whether a recording was running.
     */
    public static boolean markStop(ServerPlayer player, int seconds) {
        Recording recording = RECORDINGS.get(player.getUUID());
        if (recording == null) return false;
        if (recording.route.isEmpty()) recording.route.add(player.level(), RoutePoint.at(player.position(), gaitOf(player)));
        RoutePoint last = recording.route.get(recording.route.size() - 1);
        recording.route.setLast(last.withPause(Math.max(last.pause(), seconds * 20), player.getYRot()));
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Recording recording = RECORDINGS.get(player.getUUID());
        if (recording == null) return;
        if (!recording.route.isEmpty() && !recording.route.isIn(player.level())) {
            stop(player);
            return;
        }
        sample(recording, player);
        if (recording.total() >= PatrolRoute.MAX_POINTS) {
            player.sendSystemMessage(Component.translatable("message.villagerarmy.route.full", PatrolRoute.MAX_POINTS)
                    .withStyle(ChatFormatting.RED));
            stop(player);
            return;
        }
        if (recording.ticks % 20 == 0) {
            int seconds = recording.ticks / 20;
            player.displayClientMessage(Component.translatable("message.villagerarmy.route.status", recording.total(),
                    String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)).withStyle(ChatFormatting.RED), true);
        }
    }

    /** One tick of recording. */
    public static void sample(Recording recording, Player player) {
        recording.ticks++;
        Vec3 pos = player.position();
        int gait = gaitOf(player);
        PatrolRoute route = recording.route;
        Vec3 lastTick = recording.lastTick == null ? pos : recording.lastTick;
        boolean onGround = player.onGround();
        boolean jumped = recording.wasOnGround && !onGround && pos.y - lastTick.y > 0.05D
                && !player.isInWater() && !player.isPassenger() && !player.getAbilities().flying;
        recording.wasOnGround = onGround;
        recording.lastTick = pos;

        if (route.isEmpty()) {
            route.add(player.level(), RoutePoint.at(pos, gait));
            return;
        }
        RoutePoint last = route.get(route.size() - 1);
        if (jumped) {
            // The jump belongs at the spot it was taken from.
            if (last.distanceToSqr(lastTick.x, lastTick.y, lastTick.z) < 0.25D) {
                route.setLast(last.withFlags(last.flags() | RoutePoint.JUMP));
            } else {
                route.add(player.level(), RoutePoint.at(lastTick, gait | RoutePoint.JUMP));
            }
            recording.stillTicks = 0;
            return;
        }
        double moved = Math.sqrt(sqrHorizontal(pos, lastTick));
        if (moved < STILL && onGround) {
            recording.stillTicks++;
            if (recording.stillTicks >= STOP_TICKS) {
                if (last.distanceToSqr(pos.x, pos.y, pos.z) > 0.09D) {
                    route.add(player.level(), RoutePoint.at(pos, gait));
                    last = route.get(route.size() - 1);
                }
                route.setLast(last.withPause(Math.max(last.pause(), recording.stillTicks), player.getYRot()));
            }
            return;
        }
        recording.stillTicks = 0;
        if (last.distanceToSqr(pos.x, pos.y, pos.z) >= SPACING * SPACING || gait != last.gait()) {
            route.add(player.level(), RoutePoint.at(pos, gait));
        }
    }

    private static double sqrHorizontal(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    /** How the commander is moving: running, sneaking, swimming or walking. */
    static int gaitOf(Player player) {
        int gait = 0;
        if (player.isSprinting()) gait |= RoutePoint.RUN;
        if (player.isShiftKeyDown()) gait |= RoutePoint.SNEAK;
        if (player.isSwimming() || player.isInWater()) gait |= RoutePoint.SWIM;
        return gait;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) stop(player);
    }

    /** Forgets every recording, when a server stops. */
    public static void reset() {
        RECORDINGS.clear();
    }
}
