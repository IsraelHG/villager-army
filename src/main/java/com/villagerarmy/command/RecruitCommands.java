package com.villagerarmy.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.UnitType;
import com.villagerarmy.medical.Wounds;
import com.villagerarmy.order.GroupService;
import com.villagerarmy.order.OrderService;
import com.villagerarmy.order.OrderType;
import com.villagerarmy.order.Selector;
import com.villagerarmy.spawning.VillageRecruitSpawner;
import com.villagerarmy.supply.Depot;
import com.villagerarmy.supply.DepotData;
import com.villagerarmy.supply.DepotService;
import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.DepotView;
import com.villagerarmy.supply.GearKind;
import com.villagerarmy.supply.Stock;
import com.villagerarmy.supply.SupplyNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code /recruits <order> [unit]} gives any command-wheel order to your recruits in range
 * (one unit type, like {@code bowmen}, or everyone when left out). Also:
 * <ul>
 *   <li>{@code /recruits list} - your recruits in range with health, food and orders</li>
 *   <li>{@code /recruits supplies} - your upkeep chests and armories in this dimension, and what's in them</li>
 *   <li>{@code /recruits group create|delete|rename|list|add|remove} - your own groups; {@code add} and
 *       {@code remove} work on the soldier in your crosshair</li>
 *   <li>{@code /recruits spawn <class> [count] [hired]} - (operators) spawns recruits at your feet;
 *       {@code hired} makes them yours straight away</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class RecruitCommands {
    private static final int MAX_SPAWN = 32;
    private static final DynamicCommandExceptionType UNKNOWN_CLASS =
            new DynamicCommandExceptionType(id -> Component.translatable("command.villagerarmy.unknown_class", id));

    private RecruitCommands() {}

    /** Registers {@code /recruits} and all of its subcommands. */
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("recruits");

        for (OrderType order : OrderType.values()) {
            root.then(Commands.literal(order.commandName())
                    .executes(ctx -> order(ctx, order, Selector.ALL))
                    .then(Commands.argument("unit", StringArgumentType.string())
                            .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(selectorNames(ctx.getSource()), builder))
                            .executes(ctx -> orderUnit(ctx, order))));
        }

        root.then(Commands.literal("list").executes(RecruitCommands::list));
        root.then(Commands.literal("units").executes(RecruitCommands::units));
        root.then(Commands.literal("supplies").executes(RecruitCommands::supplies));

        root.then(Commands.literal("group")
                .then(Commands.literal("list").executes(RecruitCommands::listGroups))
                .then(Commands.literal("create").then(Commands.argument("name", StringArgumentType.greedyString())
                        .executes(ctx -> reply(ctx, GroupService.create(ctx.getSource().getPlayerOrException(),
                                StringArgumentType.getString(ctx, "name"), -1)))))
                .then(Commands.literal("delete").then(Commands.argument("group", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(groupNames(ctx.getSource(), false), builder))
                        .executes(ctx -> withGroup(ctx, StringArgumentType.getString(ctx, "group"),
                                id -> GroupService.delete(ctx.getSource().getPlayerOrException(), id)))))
                .then(Commands.literal("rename").then(Commands.argument("group", StringArgumentType.string())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(groupNames(ctx.getSource(), true), builder))
                        .then(Commands.argument("name", StringArgumentType.greedyString())
                                .executes(ctx -> withGroup(ctx, StringArgumentType.getString(ctx, "group"),
                                        id -> GroupService.rename(ctx.getSource().getPlayerOrException(), id,
                                                StringArgumentType.getString(ctx, "name")))))))
                .then(Commands.literal("add").then(Commands.argument("group", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(groupNames(ctx.getSource(), false), builder))
                        .executes(ctx -> withGroup(ctx, StringArgumentType.getString(ctx, "group"), id -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            if (!(OrderService.lookedAtEntity(player) instanceof RecruitEntity recruit) || !recruit.isOwnedBy(player)) {
                                return Component.translatable("order.villagerarmy.result.no_recruit");
                            }
                            return GroupService.assign(player, recruit, id);
                        }))))
                .then(Commands.literal("remove").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    if (!(OrderService.lookedAtEntity(player) instanceof RecruitEntity recruit) || !recruit.isOwnedBy(player)) {
                        ctx.getSource().sendFailure(Component.translatable("order.villagerarmy.result.no_recruit"));
                        return 0;
                    }
                    return reply(ctx, GroupService.assign(player, recruit, 0));
                })));

        root.then(Commands.literal("spawn")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("class", ResourceLocationArgument.id())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggestResource(
                                RecruitClassManager.all().stream().map(RecruitClass::id), builder))
                        .executes(ctx -> spawn(ctx, 1, false))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, MAX_SPAWN))
                                .executes(ctx -> spawn(ctx, IntegerArgumentType.getInteger(ctx, "count"), false))
                                .then(Commands.argument("hired", BoolArgumentType.bool())
                                        .executes(ctx -> spawn(ctx, IntegerArgumentType.getInteger(ctx, "count"),
                                                BoolArgumentType.getBool(ctx, "hired")))))));

        // For testing promotions and insignia: sets the rank of the recruit in your crosshair.
        root.then(Commands.literal("rank")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("rank", StringArgumentType.word())
                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                Arrays.stream(Rank.values()).map(r -> r.name().toLowerCase(Locale.ROOT)), builder))
                        .executes(RecruitCommands::setRank)));

        dispatcher.register(root);
    }

    private static int setRank(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(ctx, "rank");
        Rank rank = Arrays.stream(Rank.values()).filter(r -> r.name().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (rank == null) {
            ctx.getSource().sendFailure(Component.translatable("command.villagerarmy.unknown_rank", name));
            return 0;
        }
        if (!(OrderService.lookedAtEntity(player) instanceof RecruitEntity recruit)) {
            ctx.getSource().sendFailure(Component.translatable("order.villagerarmy.result.no_recruit"));
            return 0;
        }
        recruit.setRank(rank);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.villagerarmy.rank_set",
                recruit.getBaseName(), Component.translatable(rank.translationKey())), true);
        return 1;
    }

    private static int orderUnit(CommandContext<CommandSourceStack> ctx, OrderType order) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String name = StringArgumentType.getString(ctx, "unit");
        Integer unit = Selector.byName(name, ArmyData.get(player.server), player.getUUID());
        if (unit == null) {
            ctx.getSource().sendFailure(Component.translatable("command.villagerarmy.unknown_unit", name));
            return 0;
        }
        return order(ctx, order, unit);
    }

    /** "all", the unit types, "melee", "ranged", "medics" and the player's own groups, quoted where needed. */
    private static List<String> selectorNames(CommandSourceStack source) {
        List<String> names = new java.util.ArrayList<>();
        for (int s = 0; s < Selector.BUILT_IN; s++) names.add(Selector.commandName(s));
        names.addAll(groupNames(source, true));
        return names;
    }

    private static List<String> groupNames(CommandSourceStack source, boolean quoted) {
        ServerPlayer player = source.getPlayer();
        if (player == null) return List.of();
        return ArmyData.get(player.server).groups(player.getUUID()).values().stream()
                .map(n -> quoted && n.contains(" ") ? '"' + n + '"' : n).toList();
    }

    private interface GroupAction {
        Component apply(int id) throws CommandSyntaxException;
    }

    private static int withGroup(CommandContext<CommandSourceStack> ctx, String name, GroupAction action) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Integer id = ArmyData.get(player.server).groupByName(player.getUUID(), name);
        if (id == null) {
            ctx.getSource().sendFailure(Component.translatable("group.villagerarmy.result.unknown_named", name));
            return 0;
        }
        return reply(ctx, action.apply(id));
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, Component message) {
        ctx.getSource().sendSuccess(() -> message, false);
        return 1;
    }

    private static int listGroups(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        var groups = ArmyData.get(player.server).groups(player.getUUID());
        if (groups.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("group.villagerarmy.result.no_groups"), false);
            return 0;
        }
        groups.forEach((id, name) -> {
            int inRange = OrderService.recruitsInRange(player, Selector.custom(id)).size();
            ctx.getSource().sendSuccess(() -> Component.translatable("group.villagerarmy.result.list_entry", name, inRange), false);
        });
        return groups.size();
    }

    private static int order(CommandContext<CommandSourceStack> ctx, OrderType order, int unit) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        Component result = OrderService.execute(player, order, unit);
        ctx.getSource().sendSuccess(() -> result, false);
        return OrderService.recruitsInRange(player, unit).size();
    }

    /** Most lines {@code /recruits units} prints before it stops. */
    private static final int MAX_UNIT_LINES = 60;

    /** Shows the chain of command: each leader with its unit, and the soldiers under it. */
    private static int units(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ChainOfCommand.refresh(player.server, player.getUUID());
        List<ChainOfCommand.Node> roots = ChainOfCommand.roots(player.getUUID());
        if (roots.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("command.villagerarmy.units.none"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.villagerarmy.units.title").withStyle(ChatFormatting.GOLD), false);
        int[] lines = {0};
        List<ChainOfCommand.Node> loose = new java.util.ArrayList<>();
        for (ChainOfCommand.Node root : roots) {
            if (root.children().isEmpty() && root.role() != ChainOfCommand.Role.LEADER) loose.add(root);
            else printUnit(ctx.getSource(), root, 0, lines);
        }
        if (!loose.isEmpty()) {
            ctx.getSource().sendSuccess(() -> Component.translatable("command.villagerarmy.units.loose", names(loose))
                    .withStyle(ChatFormatting.GRAY), false);
        }
        return roots.size();
    }

    private static void printUnit(CommandSourceStack source, ChainOfCommand.Node node, int depth, int[] lines) {
        if (lines[0]++ >= MAX_UNIT_LINES) {
            if (lines[0] == MAX_UNIT_LINES + 1) source.sendSuccess(() -> Component.literal("  ..."), false);
            return;
        }
        RecruitEntity soldier = node.soldier();
        String indent = "  ".repeat(depth);
        Component who = Component.literal(indent + soldier.getRank().abbreviation() + " " + soldier.getBaseName());
        Component line = node.role() == ChainOfCommand.Role.STAFF
                ? Component.translatable("command.villagerarmy.units.staff", who)
                : Component.translatable("command.villagerarmy.units.leader", who,
                        Component.translatable(node.echelon().translationKey()), node.size());
        source.sendSuccess(() -> line.copy().withStyle(node.role() == ChainOfCommand.Role.STAFF ? ChatFormatting.AQUA : ChatFormatting.YELLOW), false);
        List<ChainOfCommand.Node> members = new java.util.ArrayList<>();
        for (ChainOfCommand.Node child : node.children()) {
            if (child.role() == ChainOfCommand.Role.MEMBER && child.children().isEmpty()) members.add(child);
            else printUnit(source, child, depth + 1, lines);
        }
        if (!members.isEmpty() && lines[0]++ < MAX_UNIT_LINES) {
            Component list = Component.literal("  ".repeat(depth + 1)).append(names(members));
            source.sendSuccess(() -> list.copy().withStyle(ChatFormatting.GRAY), false);
        }
    }

    private static Component names(List<ChainOfCommand.Node> nodes) {
        StringBuilder text = new StringBuilder();
        for (ChainOfCommand.Node node : nodes) {
            if (!text.isEmpty()) text.append(", ");
            text.append(node.soldier().getRank().abbreviation()).append(' ').append(node.soldier().getBaseName());
        }
        return Component.literal(text.toString());
    }

    /** Lists the player's depots in this dimension with where they are and how full. */
    private static int supplies(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = player.serverLevel();
        List<Depot> depots = DepotData.get(level).of(player.getUUID());
        if (depots.isEmpty()) {
            ctx.getSource().sendFailure(Component.translatable("command.villagerarmy.supplies.none"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("command.villagerarmy.supplies.title").withStyle(ChatFormatting.GOLD), false);
        List<DepotView> views = DepotView.of(level, player.getUUID());
        for (Depot depot : depots) {
            Stock stock = SupplyNetwork.stock(level, depot);
            Component held;
            if (stock == null) {
                held = Component.translatable("command.villagerarmy.supplies.away");
            } else if (depot.type() == DepotType.UPKEEP) {
                held = Component.translatable("command.villagerarmy.supplies.upkeep", stock.count(DepotService::isFood), stock.count(Stock.ARROWS),
                        views.stream().filter(v -> v.pos().equals(depot.pos())).mapToInt(DepotView::soldiers).findFirst().orElse(0));
            } else {
                int weapons = stock.count(GearKind.MELEE) + stock.count(GearKind.BOW) + stock.count(GearKind.CROSSBOW);
                int armor = stock.count(GearKind.HELMET) + stock.count(GearKind.CHESTPLATE) + stock.count(GearKind.LEGGINGS) + stock.count(GearKind.BOOTS);
                held = Component.translatable("command.villagerarmy.supplies.armory", weapons, stock.count(GearKind.SHIELD), armor);
            }
            Component line = Component.translatable("command.villagerarmy.supplies.entry", Component.translatable(
                    depot.isReserved() ? "depot.villagerarmy.reserved_upkeep" : depot.type().translationKey(depot.main())),
                    depot.pos().getX(), depot.pos().getY(), depot.pos().getZ(), held);
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return depots.size();
    }

    private static int list(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<RecruitEntity> recruits = OrderService.recruitsInRange(ctx.getSource().getPlayerOrException(), UnitType.ALL);
        ctx.getSource().sendSuccess(() -> Component.translatable("command.villagerarmy.list", recruits.size()), false);
        for (RecruitEntity r : recruits) {
            MutableComponent line = Component.literal(" - ").append(r.getDisplayName())
                    .append(Component.literal(" (")).append(Component.translatable(r.getUnitType().translationKey()))
                    .append(Component.literal(String.format(Locale.ROOT, ")  HP %.0f/%.0f  Food %d  Lvl %d  ",
                            r.getHealth(), r.getMaxHealth(), r.getFoodData().getFoodLevel(), r.getExperienceLevel())))
                    .append(Component.translatable(r.getMode().translationKey()))
                    .append(Component.literal(", "))
                    .append(Component.translatable(r.getStance().translationKey()));
            if (r.isDown()) {
                line.append(Component.literal(", ")).append(Component.translatable("command.villagerarmy.list.down",
                        Wounds.clock(r.getBleedingSeconds() * 20)).withStyle(ChatFormatting.RED));
            }
            ctx.getSource().sendSuccess(() -> line, false);
        }
        return recruits.size();
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, int count, boolean hired) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(ctx, "class");
        RecruitClass recruitClass = RecruitClassManager.get(id).orElseThrow(() -> UNKNOWN_CLASS.create(id));
        ServerPlayer player = hired ? source.getPlayerOrException() : source.getPlayer();
        ServerLevel level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition());

        for (int i = 0; i < count; i++) {
            RecruitEntity recruit = VillageRecruitSpawner.spawnAt(level, pos, pos, recruitClass);
            if (hired && player != null) recruit.hire(player);
        }
        source.sendSuccess(() -> Component.translatable(hired ? "command.villagerarmy.spawned_hired" : "command.villagerarmy.spawned",
                count, Component.translatable(recruitClass.translationKey())), true);
        return count;
    }
}
