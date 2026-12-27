package com.villagerarmy.supply;

import com.villagerarmy.block.ArmoryBlockEntity;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import com.villagerarmy.registry.ModTags;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.List;

/** Orders about the army's stores rather than its soldiers: marking chests, and choosing the main ones. */
public final class DepotService {
    private DepotService() {}

    /** Whether an order is about a chest, so it works with no soldiers around to hear it. */
    public static boolean handles(OrderType order) {
        return order == OrderType.UPKEEP || order == OrderType.CLEAR_UPKEEP || order == OrderType.MAIN_SUPPLY;
    }

    /** Whether soldiers would eat this: what counts as food in an upkeep chest. */
    public static boolean isFood(ItemStack stack) {
        FoodProperties food = stack.getFoodProperties(null);
        return food != null && !stack.is(ModTags.JUNK) && food.getEffects().stream().allMatch(e -> e.getFirst().getEffect().isBeneficial());
    }

    /** Carries out a depot order on the chest the player looks at, and returns the message to show. */
    public static Component execute(ServerPlayer player, OrderType order) {
        return execute(player, order, OrderService.lookedAtBlockRaw(player));
    }

    /**
     * Assign chest: from now on only these soldiers use the chest, and it's the first they go to. Marks it
     * as an upkeep chest if it wasn't one. The Upkeep order opens it to everyone again.
     */
    public static Component assign(ServerPlayer player, @Nullable BlockPos pos, List<RecruitEntity> soldiers) {
        ServerLevel level = player.serverLevel();
        if (pos == null || SupplyNetwork.itemsAt(level, pos) == null) {
            return Component.translatable("order.villagerarmy.result.no_container");
        }
        DepotData data = DepotData.get(level);
        Depot depot = data.at(level, pos);
        if (depot != null && !depot.owner().equals(player.getUUID())) {
            return Component.translatable("order.villagerarmy.result.depot.taken");
        }
        if (level.getBlockEntity(pos) instanceof ArmoryBlockEntity) {
            return Component.translatable("order.villagerarmy.result.depot.armory_for_all");
        }
        if (depot != null && depot.main()) return Component.translatable("order.villagerarmy.result.depot.main_for_all");
        if (depot == null) data.mark(level, pos, player.getUUID(), DepotType.UPKEEP);
        data.reserve(level, data.at(level, pos), soldiers.stream().map(RecruitEntity::getUUID).toList());
        return Component.translatable("order.villagerarmy.result.depot.assigned", soldiers.size());
    }

    /** {@link #execute(ServerPlayer, OrderType)} on a given block. */
    public static Component execute(ServerPlayer player, OrderType order, BlockPos pos) {
        ServerLevel level = player.serverLevel();
        if (pos == null || SupplyNetwork.itemsAt(level, pos) == null) {
            return Component.translatable("order.villagerarmy.result.no_container");
        }
        DepotData data = DepotData.get(level);
        Depot depot = data.at(level, pos);
        if (depot != null && !depot.owner().equals(player.getUUID())) {
            return Component.translatable("order.villagerarmy.result.depot.taken");
        }
        if (level.getBlockEntity(pos) instanceof ArmoryBlockEntity armory) {
            if (!armory.belongsTo(player)) return Component.translatable("order.villagerarmy.result.depot.taken");
            if (order != OrderType.MAIN_SUPPLY) return Component.translatable("order.villagerarmy.result.depot.is_armory");
            // Placed by a machine or a command, so it has no owner on record yet.
            if (depot == null) data.mark(level, pos, player.getUUID(), DepotType.ARMORY);
        }
        return switch (order) {
            case UPKEEP -> {
                if (depot != null && depot.isReserved()) {
                    data.reserve(level, depot, List.of());
                    yield Component.translatable("order.villagerarmy.result.depot.opened");
                }
                if (depot != null) yield Component.translatable("order.villagerarmy.result.depot.already");
                data.mark(level, pos, player.getUUID(), DepotType.UPKEEP);
                yield Component.translatable("order.villagerarmy.result.depot.marked",
                        data.of(player.getUUID(), DepotType.UPKEEP).size());
            }
            case CLEAR_UPKEEP -> {
                if (depot == null) yield Component.translatable("order.villagerarmy.result.depot.not_marked");
                data.unmark(level, depot);
                yield Component.translatable("order.villagerarmy.result.depot.cleared");
            }
            default -> {
                // Marks the chest as well, if it wasn't yet.
                if (data.at(level, pos) == null) data.mark(level, pos, player.getUUID(), DepotType.UPKEEP);
                Depot chosen = data.at(level, pos);
                data.setMain(level, chosen, !chosen.main());
                yield Component.translatable("order.villagerarmy.result.depot." + (chosen.main() ? "not_main" : "main"),
                        Component.translatable(chosen.type().translationKey(true)));
            }
        };
    }
}
