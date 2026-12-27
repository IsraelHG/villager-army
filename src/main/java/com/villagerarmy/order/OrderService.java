package com.villagerarmy.order;

import com.villagerarmy.Config;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.RankAbilities;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.entity.order.Formation;
import com.villagerarmy.entity.trait.Stat;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.item.PatrolOrdersItem;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotService;
import com.villagerarmy.supply.DepotType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Carries out orders for a player's recruits. Used by both the command wheel and {@code /recruits},
 * so the two always behave the same. Everything is decided server-side, including what the player
 * is looking at, so clients can't order recruits they don't own or aim at things they can't see.
 */
public final class OrderService {
    private static final double LOOK_RANGE = 64.0D;
    private static final double STEP_DISTANCE = 10.0D;
    /** Radius of the area an Attack order on a block covers; the wheel draws it on the ground. */
    public static final double ATTACK_AREA_RADIUS = 6.0D;
    /** How long an area attack order stands before recruits give up on it. */
    private static final long ATTACK_AREA_TICKS = 1200L;

    private OrderService() {}

    /** The player's recruits within command range that a {@link Selector} picks out. */
    public static List<RecruitEntity> recruitsInRange(ServerPlayer player, int unit) {
        return recruitsInRange(player, unit, Config.COMMAND_RADIUS.get());
    }

    /** How far an order carries: Follow me reaches further, to call in soldiers left behind. */
    public static double rangeOf(OrderType order) {
        int command = Config.COMMAND_RADIUS.get();
        return order == OrderType.FOLLOW ? Math.max(command, Config.FOLLOW_RADIUS.get()) : command;
    }

    /** The player's recruits within {@code r} blocks that answer to the selector {@code unit}. */
    public static List<RecruitEntity> recruitsInRange(ServerPlayer player, int unit, double r) {
        List<RecruitEntity> heard = player.level().getEntitiesOfClass(RecruitEntity.class, player.getBoundingBox().inflate(r),
                recruit -> recruit.isAlive() && recruit.isOwnedBy(player));
        // Leaders pass the order on to their soldiers further out.
        if (Config.ORDER_RELAY.get()) heard = ChainOfCommand.relay(player, heard);
        return heard.stream().filter(recruit -> Selector.matches(recruit, unit)).toList();
    }

    /**
     * Gives an order to the unit led by {@code leader}: the leader and everyone under it within Follow
     * me range of the commander.
     */
    public static Component executeForUnit(ServerPlayer player, OrderType order, RecruitEntity leader) {
        if (DepotService.handles(order)) return DepotService.execute(player, order);
        if (!leader.isOwnedBy(player) || !leader.isAlive()) return Component.translatable("order.villagerarmy.result.none_in_range");
        double reach = Math.max(Config.COMMAND_RADIUS.get(), Config.FOLLOW_RADIUS.get());
        List<RecruitEntity> unit = ChainOfCommand.subtree(leader).stream()
                .filter(r -> r.level() == player.level() && r.distanceToSqr(player) <= reach * reach).toList();
        return execute(player, order, unit);
    }

    /** Gives an order to the player's recruits in range (one unit type, or all) and returns the message to show. */
    public static Component execute(ServerPlayer player, OrderType order, int unit) {
        // For everyone there's the Upkeep order. This would only lock out whoever is out of range.
        if (order == OrderType.ASSIGN_CHEST && unit == Selector.ALL) {
            return Component.translatable("order.villagerarmy.result.depot.pick_who");
        }
        List<RecruitEntity> recruits = recruitsInRange(player, unit, rangeOf(order));
        Component result = execute(player, order, recruits);
        if (order == OrderType.FOLLOW && unit != Selector.ALL && !recruits.isEmpty()) answerCall(player, unit, recruits);
        return result;
    }

    /** A group called to follow: its highest rank answers for it, and someone else chimes in. */
    private static void answerCall(ServerPlayer player, int unit, List<RecruitEntity> recruits) {
        RecruitEntity leader = com.villagerarmy.army.ArmyGathering.senior(recruits);
        if (leader == null || leader.getTarget() != null || leader.getChatter().isBusy()) return;
        List<RecruitEntity> rest = recruits.stream().filter(r -> r != leader && !r.getChatter().isBusy()).toList();
        RecruitEntity other = rest.isEmpty() || leader.getRandom().nextInt(3) == 0 ? null
                : rest.get(leader.getRandom().nextInt(rest.size()));
        leader.getChatter().answerGroupCall(Selector.name(unit, com.villagerarmy.army.ArmyData.get(player.server),
                player.getUUID()), other);
    }

    /** Ticks between soldiers setting off when they walk a route in file. */
    static final int ROUTE_FILE_GAP_TICKS = 40;

    /**
     * Walk route: the route on the Patrol Orders in the commander's hand goes to every soldier chosen.
     * On a loop they spread out evenly along it, so the whole round is covered; otherwise they walk
     * it in file, a couple of seconds apart, starting from the point nearest them.
     */
    public static Component assignRoute(ServerPlayer player, List<RecruitEntity> recruits) {
        ItemStack orders = PatrolOrdersItem.held(player);
        PatrolRoute route = orders.isEmpty() ? null : PatrolOrdersItem.getRoute(orders);
        if (route == null || route.isEmpty()) return Component.translatable("order.villagerarmy.result.no_route");
        if (!route.isIn(player.level())) return Component.translatable("message.villagerarmy.route.other_dimension");
        List<RecruitEntity> soldiers = new ArrayList<>(recruits);
        if (route.mode() == PatrolRoute.Mode.LOOP && soldiers.size() > 1) {
            int[] starts = spreadAlong(route, soldiers.size());
            for (int i = 0; i < soldiers.size(); i++) soldiers.get(i).walkRoute(route.copy(), starts[i], 0);
        } else {
            int start = route.nearestIndex(centroid(soldiers));
            Vec3 first = route.get(start).position();
            soldiers.sort(Comparator.comparingDouble(r -> r.position().distanceToSqr(first)));
            for (int i = 0; i < soldiers.size(); i++) {
                soldiers.get(i).walkRoute(route.copy(), start, i * ROUTE_FILE_GAP_TICKS);
            }
        }
        return Component.translatable("order.villagerarmy.result.route", PatrolOrdersItem.displayName(route), soldiers.size());
    }

    /** Points that split a route into {@code count} stretches of about the same length. */
    public static int[] spreadAlong(PatrolRoute route, int count) {
        double total = route.length() + route.get(route.size() - 1).distanceTo(route.get(0));
        int[] starts = new int[count];
        double walked = 0.0D;
        int index = 0;
        for (int i = 0; i < count; i++) {
            double wanted = total * i / count;
            while (index < route.size() - 1 && walked < wanted) {
                walked += route.get(index).distanceTo(route.get(index + 1));
                index++;
            }
            starts[i] = index;
        }
        return starts;
    }

    /** Gives an order to specific recruits, which the caller has checked belong to the player. */
    public static Component execute(ServerPlayer player, OrderType order, List<RecruitEntity> recruits) {
        if (DepotService.handles(order)) return DepotService.execute(player, order);
        if (recruits.isEmpty()) {
            return Component.translatable("order.villagerarmy.result.none_in_range");
        }
        Component done = Component.translatable("order.villagerarmy.result.done",
                Component.translatable(order.translationKey()), recruits.size());

        switch (order) {
            case MOVE -> {
                BlockPos target = lookedAtBlock(player);
                if (target == null) return Component.translatable("order.villagerarmy.result.no_block");
                arrange(player, recruits, Vec3.atBottomCenterOf(target));
            }
            case FOLLOW -> recruits.forEach(r -> r.setMode(MovementMode.FOLLOW));
            case WANDER -> recruits.forEach(r -> {
                r.getOrders().setAnchor(r.blockPosition());
                r.setMode(MovementMode.WANDER);
            });
            case HOLD -> recruits.forEach(r -> r.holdAt(r.blockPosition(), player.getYRot()));
            case PATROL -> recruits.forEach(r -> r.patrolAround(player.blockPosition()));
            case ROUTE -> {
                return assignRoute(player, recruits);
            }
            case FORWARD, BACKWARD -> {
                Vec3 facing = Vec3.directionFromRotation(0.0F, player.getYRot()).normalize();
                Vec3 shift = facing.scale(order == OrderType.FORWARD ? STEP_DISTANCE : -STEP_DISTANCE);
                arrange(player, recruits, centroid(recruits).add(shift));
            }
            case BACK_TO_POSITION -> recruits.forEach(r -> {
                BlockPos last = r.getOrders().lastHoldPos();
                if (last != null) r.holdAt(last, r.getOrders().holdYaw());
            });
            case TOGGLE_ROAM -> {
                boolean roam = !recruits.get(0).getOrders().roamWhenIdle();
                recruits.forEach(r -> r.getOrders().setRoamWhenIdle(roam));
                return Component.translatable(roam ? "order.villagerarmy.result.roam_on" : "order.villagerarmy.result.roam_off",
                        recruits.size());
            }

            case PASSIVE -> recruits.forEach(r -> r.setStance(Stance.PASSIVE));
            case DEFENSIVE -> recruits.forEach(r -> r.setStance(Stance.DEFENSIVE));
            case AGGRESSIVE -> recruits.forEach(r -> r.setStance(Stance.AGGRESSIVE));
            case RAID -> recruits.forEach(r -> r.setStance(Stance.RAID));

            case ATTACK -> {
                return attack(player, recruits, order);
            }
            case FORGET_TARGETS -> recruits.forEach(RecruitEntity::forgetTargets);
            case PROTECT -> {
                Entity entity = lookedAtEntity(player);
                if (!(entity instanceof LivingEntity charge)) return Component.translatable("order.villagerarmy.result.no_entity");
                List<RecruitEntity> guards = recruits.stream().filter(r -> r != charge).toList();
                if (guards.isEmpty()) return Component.translatable("order.villagerarmy.result.none_in_range");
                guards.forEach(r -> r.protect(charge));
                guards.get(player.getRandom().nextInt(guards.size())).getChatter().sayNow(RecruitChatter.Topic.PROTECT);
                return Component.translatable("order.villagerarmy.result.protect", guards.size(), charge.getDisplayName());
            }
            case FIRE_AT_WILL -> recruits.forEach(r -> r.getOrders().setFireAtWill(true));
            case HOLD_FIRE -> recruits.forEach(r -> {
                r.getOrders().setFireAtWill(false);
                r.getOrders().setStrategicFirePos(null);
            });
            case SHIELDS_UP -> recruits.forEach(r -> r.getOrders().setShieldsUp(true));
            case SHIELDS_DOWN -> recruits.forEach(r -> r.getOrders().setShieldsUp(false));
            case STRATEGIC_FIRE -> {
                BlockPos target = lookedAtBlock(player);
                if (target == null) return Component.translatable("order.villagerarmy.result.no_block");
                recruits.forEach(r -> {
                    r.getOrders().setFireAtWill(true);
                    r.getOrders().setStrategicFirePos(target);
                });
            }
            case CEASE_STRATEGIC_FIRE -> recruits.forEach(r -> r.getOrders().setStrategicFirePos(null));

            case FORMATION_LOOSE, FORMATION_LINE, FORMATION_COLUMN, FORMATION_SQUARE, FORMATION_WEDGE, FORMATION_CIRCLE -> {
                Formation formation = order.formation();
                ArmyData.get(player.server).setFormation(player.getUUID(), formation);
                List<RecruitEntity> holding = recruits.stream().filter(r -> r.getMode() == MovementMode.HOLD).toList();
                if (!holding.isEmpty()) arrange(player, holding, centroid(holding));
            }

            case SUPPLY_DUTY -> {
                recruits.forEach(r -> {
                    r.setMode(MovementMode.SUPPLY);
                    r.getChatter().event(RecruitChatter.Topic.SUPPLY_START);
                });
                DepotData depots = DepotData.get(player.serverLevel());
                if (depots.of(player.getUUID(), DepotType.UPKEEP).size() < 2 && depots.of(player.getUUID(), DepotType.ARMORY).size() < 2) {
                    return Component.translatable("order.villagerarmy.result.depot.too_few");
                }
            }
            case ASSIGN_CHEST -> {
                return DepotService.assign(player, lookedAtBlockRaw(player), recruits);
            }
            case REST -> {
                BlockPos target = lookedAtBlock(player);
                if (target == null) return Component.translatable("order.villagerarmy.result.no_block");
                recruits.forEach(r -> r.getOrders().setRestPos(target));
            }
            case CLEAR_REST -> recruits.forEach(r -> r.getOrders().setRestPos(null));
            case MOUNT -> {
                Entity mount = lookedAtEntity(player);
                if (mount == null || mount instanceof RecruitEntity || mount instanceof ServerPlayer) {
                    return Component.translatable("order.villagerarmy.result.no_entity");
                }
                recruits.forEach(r -> {
                    r.getOrders().setLastMount(mount.getUUID());
                    r.getOrders().setMountOrdered(true);
                });
            }
            case DISMOUNT -> recruits.forEach(r -> {
                r.getOrders().setMountOrdered(false);
                if (r.getVehicle() != null) r.getOrders().setLastMount(r.getVehicle().getUUID());
                r.stopRiding();
            });
            case BACK_TO_MOUNT -> recruits.forEach(r -> r.getOrders().setMountOrdered(r.getOrders().lastMount() != null));

            default -> { }
        }
        return done;
    }

    private static Component attack(ServerPlayer player, List<RecruitEntity> recruits, OrderType order) {
        Entity entity = lookedAtEntity(player);
        if (entity instanceof LivingEntity target) {
            int count = 0;
            for (RecruitEntity recruit : recruits) {
                if (recruit.canAttack(target)) {
                    recruit.setTarget(target);
                    count++;
                }
            }
            return Component.translatable("order.villagerarmy.result.done", Component.translatable(order.translationKey()), count);
        }
        // No creature in the crosshair: clear the hostiles out of the area around the block first,
        // then carry on fighting as usual.
        BlockPos pos = lookedAtBlock(player);
        if (pos == null) return Component.translatable("order.villagerarmy.result.no_target");
        // With a Major or above along, the order covers twice the ground.
        double radius = RankAbilities.attackAreaRadius(recruits, ATTACK_AREA_RADIUS);
        if (enemiesInArea(player.level(), Vec3.atBottomCenterOf(pos), radius).isEmpty()) {
            return Component.translatable("order.villagerarmy.result.area_clear");
        }
        long until = player.level().getGameTime() + ATTACK_AREA_TICKS;
        for (RecruitEntity recruit : recruits) {
            recruit.getOrders().setAttackArea(pos, until, radius);
            enemiesInArea(player.level(), Vec3.atBottomCenterOf(pos), radius).stream().filter(recruit::canAttack)
                    .min(Comparator.comparingDouble(recruit::distanceToSqr))
                    .ifPresent(recruit::setTarget);
        }
        recruits.get(player.getRandom().nextInt(recruits.size())).getChatter().sayNow(RecruitChatter.Topic.AREA_ATTACK);
        return Component.translatable("order.villagerarmy.result.area", recruits.size());
    }

    /** Hostile mobs inside an attack area. */
    public static List<LivingEntity> enemiesInArea(Level level, Vec3 center) {
        return enemiesInArea(level, center, ATTACK_AREA_RADIUS);
    }

    /** Hostile mobs within {@code r} blocks of an attack area's center. */
    public static List<LivingEntity> enemiesInArea(Level level, Vec3 center, double r) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r, 4.0D, r),
                e -> e.isAlive() && e instanceof Enemy && e.position().distanceToSqr(center.x, e.getY(), center.z) <= r * r);
    }

    /** Places recruits in the player's chosen formation around a point, facing where the player faces. */
    public static void arrange(ServerPlayer player, List<RecruitEntity> recruits, Vec3 center) {
        Formation formation = ArmyData.get(player.server).getFormation(player.getUUID());
        float yaw = player.getYRot();
        List<RecruitEntity> ordered = frontLineOrder(recruits);
        List<Vec3> offsets = formation.offsets(ordered.size(), yaw);
        List<Integer> slots = formation.frontToBack(ordered.size());
        Level level = player.level();
        for (int i = 0; i < ordered.size(); i++) {
            Vec3 spot = center.add(offsets.get(slots.get(i)));
            BlockPos ground = findGround(level, BlockPos.containing(spot), BlockPos.containing(center).getY());
            ordered.get(i).holdAt(ground, yaw);
        }
    }

    /**
     * Who stands where, front to back. Fighters take the front: the highest rank first, then the most
     * health, then the best Vitality. Archers and crossbowmen fill in right behind them, ordered the
     * same way, so the better shots stand nearer the front.
     */
    public static List<RecruitEntity> frontLineOrder(List<RecruitEntity> recruits) {
        Comparator<RecruitEntity> order = Comparator
                .comparing((RecruitEntity r) -> r.isHoldingRangedWeapon())
                .thenComparing(Comparator.comparingInt((RecruitEntity r) -> r.getRank().seniority()).reversed())
                .thenComparing(Comparator.comparingDouble((RecruitEntity r) -> r.getHealth()).reversed())
                .thenComparing(Comparator.comparingDouble((RecruitEntity r) -> r.getStats().score(Stat.VITALITY)).reversed())
                .thenComparingInt(Entity::getId);
        return recruits.stream().sorted(order).toList();
    }

    /** The nearest standable block to {@code pos}, searching a few blocks up and down from {@code baseY}. */
    static BlockPos findGround(Level level, BlockPos pos, int baseY) {
        for (int dy = 0; dy <= 4; dy++) {
            for (int sign : new int[]{1, -1}) {
                BlockPos candidate = new BlockPos(pos.getX(), baseY + dy * sign, pos.getZ());
                if (isStandable(level, candidate)) return candidate;
                if (dy == 0) break;
            }
        }
        return new BlockPos(pos.getX(), baseY, pos.getZ());
    }

    private static boolean isStandable(Level level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return below.isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    private static Vec3 centroid(List<RecruitEntity> recruits) {
        Vec3 sum = Vec3.ZERO;
        for (RecruitEntity r : recruits) sum = sum.add(r.position());
        return sum.scale(1.0D / recruits.size());
    }

    /** The block the player looks at (within 64 blocks). */
    @Nullable
    public static BlockPos lookedAtBlockRaw(ServerPlayer player) {
        HitResult hit = player.pick(LOOK_RANGE, 1.0F, false);
        return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
    }

    /** The space in front of the face the player looks at: where a recruit would stand. */
    @Nullable
    public static BlockPos lookedAtBlock(ServerPlayer player) {
        HitResult hit = player.pick(LOOK_RANGE, 1.0F, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return null;
        return block.getBlockPos().relative(block.getDirection());
    }

    /** The entity in the player's crosshair (within 64 blocks and not behind a wall), if any. */
    @Nullable
    public static Entity lookedAtEntity(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 view = player.getViewVector(1.0F);
        HitResult blockHit = player.pick(LOOK_RANGE, 1.0F, false);
        double reach = blockHit.getType() == HitResult.Type.MISS ? LOOK_RANGE : blockHit.getLocation().distanceTo(eye);
        Vec3 end = eye.add(view.scale(reach));
        AABB box = player.getBoundingBox().expandTowards(view.scale(reach)).inflate(1.0D);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eye, end, box,
                e -> e.isAlive() && !e.isSpectator() && e.isPickable(), reach * reach);
        return hit == null ? null : hit.getEntity();
    }
}
