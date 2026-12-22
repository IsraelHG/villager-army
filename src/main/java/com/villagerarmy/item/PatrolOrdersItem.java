package com.villagerarmy.item;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.patrol.RoutePoint;
import com.villagerarmy.patrol.RouteRecorder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * Patrol Orders: a written patrol route. How to use them:
 * <ul>
 *   <li><b>Right-click</b>: start recording your walk; right-click again to stop. Running, sneaking,
 *       jumping and standing still are all recorded.</li>
 *   <li><b>Right-click a block</b>: add a waypoint there. While recording, it marks a stop at your
 *       position instead.</li>
 *   <li><b>Sneak + right-click a block</b>: add a guard post, a waypoint where soldiers stop for a
 *       while and watch the way you are facing.</li>
 *   <li><b>Sneak + right-click the air</b>: open the route screen to name it, set what happens at the
 *       end, choose day or night shift, undo the last point or clear it.</li>
 *   <li><b>Right-click one of your soldiers</b>: give it the route. The command wheel's Walk route
 *       order gives it to every soldier you choose, spaced out along the way.</li>
 * </ul>
 */
public class PatrolOrdersItem extends Item {
    private static final String ROUTE = "Route";
    private static final String RECORDING = "RecordingId";

    public PatrolOrdersItem(Properties properties) {
        super(properties);
    }

    // ---------------------------------------------------------------- the route on the item

    /** The route written on these orders; an empty route if there is none yet. */
    public static PatrolRoute getRoute(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        PatrolRoute route = tag == null ? null : PatrolRoute.from(tag.getCompound(ROUTE));
        return route == null ? new PatrolRoute() : route;
    }

    public static void setRoute(ItemStack stack, PatrolRoute route) {
        stack.getOrCreateTag().put(ROUTE, route.save());
    }

    /** Ties a recording to these orders, or unties it with null. */
    public static void markRecording(ItemStack stack, @Nullable UUID id) {
        if (id == null) {
            if (stack.getTag() != null) stack.getTag().remove(RECORDING);
        } else {
            stack.getOrCreateTag().putUUID(RECORDING, id);
        }
    }

    public static boolean isRecording(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().hasUUID(RECORDING);
    }

    /** The orders a recording started on, wherever the player has put them, or an empty stack. */
    public static ItemStack findRecording(Player player, UUID id) {
        for (ItemStack stack : player.getInventory().items) if (matches(stack, id)) return stack;
        for (ItemStack stack : player.getInventory().offhand) if (matches(stack, id)) return stack;
        return ItemStack.EMPTY;
    }

    private static boolean matches(ItemStack stack, UUID id) {
        return stack.getItem() instanceof PatrolOrdersItem && stack.getTag() != null
                && stack.getTag().hasUUID(RECORDING) && id.equals(stack.getTag().getUUID(RECORDING));
    }

    /** Patrol orders with a route in either of the player's hands, or an empty stack. */
    public static ItemStack held(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.getItem() instanceof PatrolOrdersItem) return stack;
        }
        return ItemStack.EMPTY;
    }

    // ---------------------------------------------------------------- using it

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (level.isClientSide) {
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> com.villagerarmy.client.ClientPackets.openPatrolOrders(hand));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            RouteRecorder.toggle(serverPlayer, stack);
            level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, player.getSoundSource(), 1.0F, 1.0F);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        Level level = context.getLevel();
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        ItemStack stack = context.getItemInHand();
        PatrolRoute route = getRoute(stack);
        if (RouteRecorder.markStop(serverPlayer, route.stopSeconds())) {
            serverPlayer.displayClientMessage(Component.translatable("message.villagerarmy.route.stop_marked",
                    route.stopSeconds()).withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.SUCCESS;
        }
        BlockPos spot = standingSpot(level, context.getClickedPos(), context.getClickedFace());
        RoutePoint point = RoutePoint.at(Vec3.atBottomCenterOf(spot), 0);
        boolean post = player.isShiftKeyDown();
        if (post) point = point.withPause(route.stopSeconds() * 20, player.getYRot());
        if (!route.add(level, point)) {
            String key = route.isFull() ? "message.villagerarmy.route.full" : "message.villagerarmy.route.other_dimension";
            serverPlayer.displayClientMessage(Component.translatable(key, PatrolRoute.MAX_POINTS).withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        setRoute(stack, route);
        level.playSound(null, spot, SoundEvents.VILLAGER_WORK_CARTOGRAPHER, player.getSoundSource(), 0.6F, 1.2F);
        serverPlayer.displayClientMessage(Component.translatable(post ? "message.villagerarmy.route.post_added"
                : "message.villagerarmy.route.waypoint_added", route.size(), route.stopSeconds()).withStyle(ChatFormatting.GOLD), true);
        return InteractionResult.SUCCESS;
    }

    /**
     * Where a soldier stands for a waypoint on a clicked block: inside it if it has nothing to stand
     * against (grass, a carpet), else on top, or in front of a wall and down to the ground.
     */
    static BlockPos standingSpot(Level level, BlockPos clicked, Direction face) {
        if (level.getBlockState(clicked).getCollisionShape(level, clicked).isEmpty()) return clicked;
        BlockPos spot = face == Direction.UP ? clicked.above() : clicked.relative(face);
        for (int i = 0; i < 4 && level.getBlockState(spot.below()).getCollisionShape(level, spot.below()).isEmpty(); i++) {
            spot = spot.below();
        }
        return spot;
    }

    /** Gives the route to one soldier. Called from the soldier's right-click, which comes first. */
    public static InteractionResult giveTo(ServerPlayer player, RecruitEntity soldier, ItemStack stack) {
        PatrolRoute route = getRoute(stack);
        if (route.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.villagerarmy.route.empty").withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (!route.isIn(soldier.level())) {
            player.displayClientMessage(Component.translatable("message.villagerarmy.route.other_dimension")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        soldier.walkRoute(route.copy(), route.nearestIndex(soldier.position()), 0);
        player.displayClientMessage(Component.translatable("message.villagerarmy.route.given", soldier.getBaseName(),
                displayName(route), route.size()).withStyle(ChatFormatting.GOLD), true);
        return InteractionResult.SUCCESS;
    }

    /** The route's name, or "Unnamed route". */
    public static Component displayName(PatrolRoute route) {
        return route.name().isEmpty() ? Component.translatable("route.villagerarmy.unnamed") : Component.literal(route.name());
    }

    @Override
    public Component getName(ItemStack stack) {
        PatrolRoute route = getRoute(stack);
        if (route.name().isEmpty()) return super.getName(stack);
        return Component.translatable("item.villagerarmy.patrol_orders.named", route.name());
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return isRecording(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        PatrolRoute route = getRoute(stack);
        if (isRecording(stack)) {
            lines.add(Component.translatable("item.villagerarmy.patrol_orders.recording").withStyle(ChatFormatting.RED));
        }
        if (route.isEmpty()) {
            lines.add(Component.translatable("item.villagerarmy.patrol_orders.empty").withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(Component.translatable("item.villagerarmy.patrol_orders.points", route.size(),
                    Math.round(route.length()), route.stops()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.villagerarmy.patrol_orders.mode", Component.translatable(route.mode().translationKey()),
                    Component.translatable(route.shift().translationKey())).withStyle(ChatFormatting.GRAY));
        }
        for (int i = 1; i <= 5; i++) {
            lines.add(Component.translatable("item.villagerarmy.patrol_orders.hint." + i).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
