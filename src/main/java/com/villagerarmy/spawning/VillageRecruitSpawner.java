package com.villagerarmy.spawning;

import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Spawns recruits for hire in villages, alone, in small groups, or as a squad under a ranked leader. A "village" is any place with enough villagers within the
 * village radius, so player-built villages count too. Its center is the nearest bell if there is
 * one, otherwise the middle of the villagers. Each village holds a limited number of recruits for
 * hire, based on how many villagers live there.
 */
@Mod.EventBusSubscriber(modid = VillagerArmy.MODID)
public final class VillageRecruitSpawner {
    private static final int SPAWN_SPREAD = 10;
    private static final int VERTICAL_SCAN = 6;
    private static final double SAME_VILLAGE_SQR = 32.0D * 32.0D;

    private VillageRecruitSpawner() {}

    /** Every spawn interval, tops up the recruits for hire in villages near each player. */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        if (!Config.SPAWN_ENABLED.get() || level.getGameTime() % Config.SPAWN_INTERVAL.get() != 0) return;

        List<BlockPos> villagesHandled = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) trySpawn(level, player.blockPosition(), villagesHandled, false);
        }
    }

    /**
     * Tries to spawn one recruit for hire in the village around {@code near}.
     *
     * @param handled     village centers already processed this round (updated)
     * @param ignoreChance skip the random roll (used by tests and commands)
     */
    public static Optional<RecruitEntity> trySpawn(ServerLevel level, BlockPos near, List<BlockPos> handled,
                                                   boolean ignoreChance) {
        int radius = Config.VILLAGE_RADIUS.get();
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class, new AABB(near).inflate(radius), Villager::isAlive);
        if (villagers.size() < Config.SPAWN_MIN_VILLAGERS.get()) return Optional.empty();

        BlockPos center = findCenter(level, near, radius, villagers);
        for (BlockPos done : handled) {
            if (done.distSqr(center) < SAME_VILLAGE_SQR) return Optional.empty();
        }
        handled.add(center);

        int forHire = level.getEntitiesOfClass(RecruitEntity.class, new AABB(center).inflate(radius),
                r -> r.isAlive() && !r.isHired()).size();
        int limit = Math.min(Config.SPAWN_MAX_PER_VILLAGE.get(), villagers.size() / Config.SPAWN_VILLAGERS_PER_RECRUIT.get());
        if (forHire >= limit) return Optional.empty();
        if (!ignoreChance && level.getRandom().nextDouble() >= Config.SPAWN_CHANCE.get()) return Optional.empty();

        return findSpawnSpot(level, center).map(spot -> spawnSquad(level, spot, center, limit - forHire));
    }

    /**
     * Spawns a lone soldier, a few soldiers together, or a few soldiers under a leader who holds a
     * higher rank. The higher the rank, the rarer it is. Returns the first one spawned (the leader,
     * if there is one).
     *
     * @param room how many more recruits for hire the village has room for
     */
    public static RecruitEntity spawnSquad(ServerLevel level, BlockPos spot, BlockPos home, int room) {
        RandomSource random = level.getRandom();
        int roll = random.nextInt(100);
        boolean led = roll < 20 && room >= 2;
        int soldiers = led ? 1 + random.nextInt(3) : roll < 55 && room >= 2 ? 2 + random.nextInt(2) : 1;
        soldiers = Math.min(soldiers, room - (led ? 1 : 0));

        RecruitEntity first = null;
        RecruitEntity leader = null;
        if (led) {
            leader = spawnAt(level, spot, home);
            leader.setRank(rollLeaderRank(random));
            leader.setExperienceLevel(leader.getRank().levelRequired());
            leader.getServiceRecord().setMerit(leader.getRank().meritRequired());
            first = leader;
        }
        for (int i = 0; i < soldiers; i++) {
            BlockPos pos = i == 0 && leader == null ? spot : findNear(level, spot).orElse(spot);
            RecruitEntity soldier = spawnAt(level, pos, home);
            soldier.setRank(rollSoldierRank(random));
            soldier.setExperienceLevel(soldier.getRank().levelRequired());
            soldier.getServiceRecord().setMerit(soldier.getRank().meritRequired());
            if (leader != null) soldier.setSquadLeader(leader.getUUID());
            if (first == null) first = soldier;
        }
        return first;
    }

    /** Mostly privates; now and then a PFC or specialist who has seen some fighting. */
    public static Rank rollSoldierRank(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll < 60) return Rank.PRIVATE_E1;
        if (roll < 82) return Rank.PRIVATE_E2;
        if (roll < 94) return Rank.PRIVATE_FIRST_CLASS;
        return Rank.SPECIALIST;
    }

    /**
     * Squad leaders are NCOs. Corporals are common, a Sergeant First Class is a rare find, and the top
     * ranks (E-8 and E-9) are never for hire: those are only earned in your service.
     */
    public static Rank rollLeaderRank(RandomSource random) {
        int roll = random.nextInt(100);
        if (roll < 52) return Rank.CORPORAL;
        if (roll < 82) return Rank.SERGEANT;
        if (roll < 95) return Rank.STAFF_SERGEANT;
        return Rank.SERGEANT_FIRST_CLASS;
    }

    /** A free spot a few blocks from {@code pos}, so a squad doesn't spawn inside itself. */
    private static Optional<BlockPos> findNear(ServerLevel level, BlockPos pos) {
        for (int i = 0; i < 10; i++) {
            BlockPos candidate = pos.offset(level.getRandom().nextInt(5) - 2, 0, level.getRandom().nextInt(5) - 2);
            for (int dy : new int[] {0, 1, -1}) {
                if (isValidSpot(level, candidate.above(dy))) return Optional.of(candidate.above(dy));
            }
        }
        return Optional.empty();
    }

    private static BlockPos findCenter(ServerLevel level, BlockPos near, int radius, List<Villager> villagers) {
        Optional<BlockPos> bell = level.getPoiManager()
                .findClosest(type -> type.is(PoiTypes.MEETING), near, radius, PoiManager.Occupancy.ANY);
        if (bell.isPresent()) return bell.get();
        Vec3 sum = Vec3.ZERO;
        for (Villager villager : villagers) sum = sum.add(villager.position());
        return BlockPos.containing(sum.scale(1.0D / villagers.size()));
    }

    /**
     * A free standing spot near the center. Early tries stay close and later ones spread out, so
     * recruits gather around the bell. Scans up and down near the center's height rather than
     * dropping from the sky, so recruits don't land on rooftops and covered villages still work.
     */
    private static Optional<BlockPos> findSpawnSpot(ServerLevel level, BlockPos center) {
        for (int i = 0; i < 16; i++) {
            int spread = Math.min(SPAWN_SPREAD, 2 + i);
            int x = center.getX() + level.getRandom().nextInt(spread * 2 + 1) - spread;
            int z = center.getZ() + level.getRandom().nextInt(spread * 2 + 1) - spread;
            for (int dy = 0; dy <= VERTICAL_SCAN; dy++) {
                for (int sign : dy == 0 ? new int[]{1} : new int[]{1, -1}) {
                    BlockPos pos = new BlockPos(x, center.getY() + dy * sign, z);
                    if (isValidSpot(level, pos)) return Optional.of(pos);
                }
            }
        }
        return Optional.empty();
    }

    private static boolean isValidSpot(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.getFluidState(pos).isEmpty()
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
    }

    /** Creates one recruit for hire with a random class, belonging to the village at {@code home}. */
    public static RecruitEntity spawnAt(ServerLevel level, BlockPos pos, BlockPos home) {
        return spawnAt(level, pos, home, null);
    }

    /**
     * Creates one recruit for hire, with a random class if {@code recruitClass} is null. It gets its gear
     * before it enters the world: players nearby aren't told about gear taken away in its first tick.
     */
    public static RecruitEntity spawnAt(ServerLevel level, BlockPos pos, BlockPos home, @Nullable RecruitClass recruitClass) {
        RecruitEntity recruit = ModEntities.RECRUIT.get().create(level);
        if (recruit == null) throw new IllegalStateException("Recruit entity type failed to create an entity");
        recruit.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.getRandom().nextFloat() * 360.0F, 0.0F);
        if (recruitClass != null) recruit.applyClass(recruitClass);
        recruit.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.EVENT, null, null);
        recruit.getOrders().setAnchor(home);
        level.addFreshEntity(recruit);
        return recruit;
    }
}
