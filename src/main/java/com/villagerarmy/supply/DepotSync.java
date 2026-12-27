package com.villagerarmy.supply;

import com.villagerarmy.VillagerArmy;
import com.villagerarmy.network.DepotsPacket;
import com.villagerarmy.network.ModNetwork;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tells commanders where their depots are, who uses them and what's in them, so their game can label them. */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class DepotSync {
    /** Ticks between looks at whether something changed. */
    private static final int INTERVAL = 40;
    /** How far away labels can be read. */
    public static final double LABEL_RANGE = 96.0D;
    /** What each commander was told last, so nothing is sent twice. */
    private static final Map<UUID, List<DepotView>> SENT = new HashMap<>();

    private DepotSync() {}

    /** Sends an owner their depots in this dimension, if they're in it. */
    static void send(ServerLevel level, UUID owner) {
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player != null && player.level() == level) send(player);
    }

    private static void send(ServerPlayer player) {
        send(player, DepotView.of(player.serverLevel(), player.getUUID()));
    }

    private static void send(ServerPlayer player, List<DepotView> views) {
        SENT.put(player.getUUID(), views);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new DepotsPacket(views));
    }

    /** Keeps the numbers on the labels up to date for commanders close enough to read them. */
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)
                || (player.tickCount + player.getId()) % INTERVAL != 0) return;
        if (DepotData.get(player.serverLevel()).of(player.getUUID()).stream()
                .noneMatch(d -> Vec3.atCenterOf(d.pos()).closerThan(player.position(), LABEL_RANGE))) return;
        List<DepotView> views = DepotView.of(player.serverLevel(), player.getUUID());
        if (!views.equals(SENT.get(player.getUUID()))) send(player, views);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SENT.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }

    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }
}
