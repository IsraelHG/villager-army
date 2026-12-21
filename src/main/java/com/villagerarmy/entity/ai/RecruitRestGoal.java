package com.villagerarmy.entity.ai;

import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.entity.order.MovementMode;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.Optional;

/**
 * At night, walks to a free bed inside the rest area set by the "Rest" order and sleeps until
 * morning. Recruits following an owner who is awake keep following instead.
 */
public class RecruitRestGoal extends Goal {
    private static final int REST_RADIUS = 16;

    private final RecruitEntity recruit;
    private BlockPos bed;
    private int repathTimer;
    private int timeout;

    /** Goes to the rest area at night and sleeps in a free bed. */
    public RecruitRestGoal(RecruitEntity recruit) {
        this.recruit = recruit;
        this.setFlags(EnumSet.of(Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        if (recruit.tickCount % 60 != 0 || recruit.isSleeping() || recruit.isPassenger()) return false;
        BlockPos area = recruit.getOrders().restPos();
        if (area == null || !recruit.level().isNight() || recruit.getTarget() != null) return false;
        if (recruit.getMode() == MovementMode.FOLLOW) {
            Player owner = recruit.getOwner();
            if (owner != null && !owner.isSleeping()) return false;
        }
        Optional<BlockPos> found = findFreeBed(area);
        if (found.isEmpty()) return false;
        bed = found.get();
        return true;
    }

    private Optional<BlockPos> findFreeBed(BlockPos area) {
        if (!(recruit.level() instanceof ServerLevel level)) return Optional.empty();
        return level.getPoiManager()
                .findAll(type -> type.is(PoiTypes.HOME), this::isFreeBed, area, REST_RADIUS, PoiManager.Occupancy.ANY)
                .min(Comparator.comparingDouble(pos -> pos.distSqr(recruit.blockPosition())));
    }

    private boolean isFreeBed(BlockPos pos) {
        BlockState state = recruit.level().getBlockState(pos);
        return state.is(BlockTags.BEDS) && state.getValue(BedBlock.PART) == BedPart.HEAD && !state.getValue(BedBlock.OCCUPIED);
    }

    @Override
    public boolean canContinueToUse() {
        return bed != null && timeout > 0 && !recruit.isSleeping() && recruit.level().isNight()
                && recruit.getTarget() == null && isFreeBed(bed);
    }

    @Override
    public void start() {
        repathTimer = 0;
        timeout = 900;
    }

    @Override
    public void stop() {
        bed = null;
        recruit.getNavigation().stop();
        recruit.setRunning(false);
    }

    @Override
    public void tick() {
        timeout--;
        Vec3 center = Vec3.atBottomCenterOf(bed);
        if (recruit.position().distanceToSqr(center) <= 3.0D) {
            recruit.getNavigation().stop();
            recruit.startSleeping(bed);
            return;
        }
        if (--repathTimer <= 0) {
            repathTimer = 20;
            MovementHelper.moveTowards(recruit, center, MovementHelper.WALK);
        }
    }
}
