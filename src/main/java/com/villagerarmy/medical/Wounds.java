package com.villagerarmy.medical;

import com.villagerarmy.Config;
import com.villagerarmy.VillagerArmy;
import com.villagerarmy.army.Achievement;
import com.villagerarmy.army.BattleTracker;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import com.villagerarmy.item.BandageItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * What happens to a hired soldier that takes a killing blow. Instead of dying it goes down: it lies
 * where it fell, can't do anything, and bleeds out unless someone gives it first aid in time.
 *
 * <ul>
 *   <li>Enemies leave a soldier alone once it's down, but anything that still hits it (fire, a stray
 *       arrow, an explosion) costs it time.</li>
 *   <li>Each time it goes down again within a few minutes, it has half as long.</li>
 *   <li>A blow far beyond what it had left, the void and {@code /kill} still kill outright.</li>
 *   <li>First aid adds up to 1. A Medic is quicker than other soldiers, a bandage doubles the pace,
 *       and any healing (a splash potion, a Medic's Field Dressing) counts as well.</li>
 * </ul>
 */
public final class Wounds {
    /** The damage type a soldier dies of when nobody comes. */
    public static final ResourceKey<DamageType> BLED_OUT =
            ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(VillagerArmy.MODID, "bled_out"));

    /** First aid each tick: about 5 seconds for a Medic, 6 for the commander, 12 for anyone else. */
    public static final float MEDIC_CARE = 1.0F / 100.0F;
    public static final float COMMANDER_CARE = 1.0F / 120.0F;
    public static final float SOLDIER_CARE = 1.0F / 240.0F;
    /** How much faster it goes with a bandage. */
    public static final float BANDAGE_FACTOR = 2.0F;
    /** First aid each point of healing is worth: a splash potion of Healing II does the whole job. */
    private static final float CARE_PER_HEALTH = 0.125F;

    /** Share of its health a soldier gets up with, and what a Medic and a bandage each add. */
    static final float HEALTH_UP = 0.25F;
    static final float HEALTH_MEDIC = 0.25F;
    static final float HEALTH_BANDAGE = 0.25F;
    /** How long a soldier patched up by anyone but a Medic is weak on its feet. */
    private static final int WEAK_TICKS = 1200;

    /** Time lost for each point of damage while down. */
    private static final int TICKS_PER_DAMAGE = 80;
    /** Going down again this soon halves the time it has. */
    private static final long REOPEN_TICKS = 12000L;
    private static final int LEAST_TICKS = 300;
    /** The bleeding stays stopped this long after someone last pressed on the wound. */
    private static final int PRESSURE_TICKS = 12;
    private static final int CALL_TICKS = 200;
    /** Clicks this soon after it gets up are from someone still holding the button down. */
    private static final int UP_GRACE_TICKS = 15;
    private static final int LOSE_INTEREST_RANGE = 32;

    private final RecruitEntity soldier;
    private int ticksLeft;
    private float care;
    private int pressure;
    private int hitCooldown;
    private int callTimer;
    /** How often it went down lately, and when the last time was (total game time). */
    private int recent;
    private long lastDown = -REOPEN_TICKS;
    /** Health below zero after the last hit: how far beyond a killing blow it was. */
    private float overkill;
    /** The soldier on its way to help, or helping. */
    @Nullable private RecruitEntity rescuer;
    private int rescuerSeen;
    /** When it last got up, by its own tick count. */
    private int upSince = -UP_GRACE_TICKS;

    public Wounds(RecruitEntity soldier) {
        this.soldier = soldier;
    }

    // ---------------------------------------------------------------- going down

    /** Notes health a hit would have left it with, before it's cut off at zero. */
    public void noteHealth(float health) {
        overkill = Math.max(0.0F, -health);
    }

    /**
     * Called when the soldier would die. Returns true if it goes down instead, false if it really is
     * dead: it isn't hired, it was already down, or nobody could have survived that.
     */
    public boolean goDown(DamageSource source) {
        if (!(soldier.level() instanceof ServerLevel level) || !soldier.isHired() || soldier.isDown()) return false;
        if (!Config.WOUNDED.get() || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
        if (overkill >= soldier.getMaxHealth()) return false;

        long now = level.getServer().overworld().getGameTime();
        recent = now - lastDown < REOPEN_TICKS && now >= lastDown ? recent + 1 : 0;
        lastDown = now;
        ticksLeft = Math.max(LEAST_TICKS, Config.BLEED_OUT_SECONDS.get() * 20 >> Math.min(recent, 8));
        care = 0.0F;
        pressure = 0;
        callTimer = CALL_TICKS;
        rescuer = null;

        if (soldier.isSleeping()) soldier.stopSleeping();
        soldier.ejectPassengers();
        soldier.stopRiding();
        soldier.stopUsingItem();
        soldier.setTarget(null);
        soldier.setCrouching(false);
        soldier.setRunning(false);
        soldier.getNavigation().stop();
        soldier.clearFire();
        soldier.setHealth(1.0F);
        sync();
        soldier.setPose(Pose.SLEEPING);

        for (Mob mob : level.getEntitiesOfClass(Mob.class, soldier.getBoundingBox().inflate(LOSE_INTEREST_RANGE),
                m -> m.getTarget() == soldier)) {
            mob.setTarget(null);
        }
        BattleTracker.recordWounded(soldier);
        soldier.getChatter().shout(RecruitChatter.Topic.DOWN, null);
        tellOwner("message.villagerarmy.down", ChatFormatting.RED, clock(ticksLeft));
        return true;
    }

    /** A line to the commander with the soldier's name, where it is and how far away that is. */
    private void tellOwner(String key, ChatFormatting color, Object extra) {
        Player owner = soldier.getOwner();
        if (owner == null) return;
        owner.sendSystemMessage(Component.translatable(key, soldier.getDisplayName(), soldier.blockPosition().toShortString(),
                Math.round(owner.distanceTo(soldier)), extra).withStyle(color));
    }

    /** Minutes and seconds, as 1:05. */
    public static String clock(int ticks) {
        int seconds = (ticks + 19) / 20;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** Something hit it while it was down. That costs it time instead of health. */
    public boolean hurt(DamageSource source, float amount) {
        if (amount <= 0.0F || soldier.isInvulnerableTo(source)) return false;
        // Being dragged past a corner isn't being buried alive.
        if (source.is(DamageTypes.IN_WALL) && soldier.isPassenger()) return false;
        if (source.is(DamageTypeTags.IS_FIRE) && soldier.hasEffect(MobEffects.FIRE_RESISTANCE)) return false;
        if (hitCooldown > 0) return false;
        hitCooldown = 10;
        ticksLeft -= Math.round(amount * TICKS_PER_DAMAGE);
        soldier.level().broadcastDamageEvent(soldier, source);
        if (ticksLeft <= 0) perish(source, amount);
        else soldier.playSound(SoundEvents.VILLAGER_HURT, 0.7F, 0.8F);
        return true;
    }

    private void perish(DamageSource source, float amount) {
        soldier.stopRiding();
        soldier.getCombatTracker().recordDamage(source, amount);
        soldier.setHealth(0.0F);
        soldier.playSound(SoundEvents.VILLAGER_DEATH, 1.0F, 0.9F);
        RecruitEntity witness = nearestComrade();
        soldier.die(source);
        if (witness != null) witness.getChatter().shout(RecruitChatter.Topic.LOST, soldier);
    }

    @Nullable
    private RecruitEntity nearestComrade() {
        RecruitEntity best = null;
        for (RecruitEntity other : soldier.level().getEntitiesOfClass(RecruitEntity.class, soldier.getBoundingBox().inflate(16.0D),
                r -> r.isFit() && r.isComradeOf(soldier))) {
            if (best == null || other.distanceToSqr(soldier) < best.distanceToSqr(soldier)) best = other;
        }
        return best;
    }

    // ---------------------------------------------------------------- lying there

    /** Runs every tick on the server while the soldier is down. */
    public void tick() {
        if (!(soldier.level() instanceof ServerLevel level)) return;
        // Getting picked up (or loaded from a save) puts it on its feet for a moment.
        if (soldier.getPose() != Pose.SLEEPING) soldier.setPose(Pose.SLEEPING);
        if (soldier.getVehicle() != null && soldier.getVehicle() != rescuer()) soldier.stopRiding();
        floatUp();
        if (hitCooldown > 0) hitCooldown--;
        if (pressure > 0) pressure--;
        else if (!soldier.isPassenger()) ticksLeft--;
        if (ticksLeft <= 0) {
            perish(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(BLED_OUT)), 1.0F);
            return;
        }
        if (--callTimer <= 0) {
            callTimer = CALL_TICKS;
            if (pressure == 0 && rescuer() == null) soldier.getChatter().shout(RecruitChatter.Topic.CALL_MEDIC, null);
        }
        sync();
    }

    /** Keeps its head above water. */
    private void floatUp() {
        if (!soldier.isInWater() || soldier.isPassenger()) return;
        Vec3 drift = soldier.getDeltaMovement();
        boolean under = soldier.getFluidHeight(FluidTags.WATER) > 0.3D;
        soldier.setDeltaMovement(drift.x * 0.9D, under ? Math.min(0.12D, drift.y + 0.06D) : drift.y, drift.z * 0.9D);
    }

    private void sync() {
        // Never 0 while it's down: 0 means it's up.
        soldier.setWoundState(Math.max(1, (ticksLeft + 19) / 20), Math.round(care * 100.0F));
    }

    // ---------------------------------------------------------------- first aid

    /**
     * One tick's worth of first aid. {@code medic} and {@code bandage} say who's giving it and with
     * what. Returns true once the soldier is back on its feet.
     */
    public boolean treat(float amount, boolean medic, boolean bandage) {
        if (!soldier.isDown()) return false;
        pressure = PRESSURE_TICKS;
        care += bandage ? amount * BANDAGE_FACTOR : amount;
        if (care < 1.0F) {
            sync();
            return false;
        }
        getUp(HEALTH_UP + (medic ? HEALTH_MEDIC : 0.0F) + (bandage ? HEALTH_BANDAGE : 0.0F), !medic);
        return true;
    }

    /** Healing from anywhere else (a potion, a skill, regeneration) helps too. */
    public void healed(float amount) {
        if (amount > 0.0F) treat(amount * CARE_PER_HEALTH, false, false);
    }

    private void getUp(float health, boolean weak) {
        rescuer = null;
        upSince = soldier.tickCount;
        ticksLeft = 0;
        care = 0.0F;
        soldier.stopRiding();
        soldier.setWoundState(0, 0);
        soldier.setPose(Pose.STANDING);
        soldier.setHealth(Math.max(1.0F, soldier.getMaxHealth() * health));
        soldier.resetFallDistance();
        if (weak) soldier.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, WEAK_TICKS, 0));
        if (soldier.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, soldier.getX(), soldier.getY() + 1.0D, soldier.getZ(), 10, 0.4D, 0.5D, 0.4D, 0.0D);
        }
        soldier.playSound(SoundEvents.VILLAGER_YES, 1.0F, 1.0F);
    }

    /** The commander, or a friend of theirs, presses on the wound: one right-click, held or not. */
    public void treatedBy(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        boolean bandage = held.getItem() instanceof BandageItem;
        // Holding the button down clicks every 4 ticks.
        boolean up = treat(COMMANDER_CARE * 4.0F, false, bandage);
        if (player.tickCount % 3 == 0 || up) soldier.playSound(SoundEvents.WOOL_PLACE, 0.6F, 1.2F);
        if (!up) return;
        if (bandage && !player.getAbilities().instabuild) held.shrink(1);
        BattleTracker.recordSaved(soldier);
        soldier.getChatter().shout(RecruitChatter.Topic.THANKS_COMMANDER, null);
    }

    /** A comrade finished the job: credit for it, and a word of thanks. */
    public void savedBy(RecruitEntity comrade) {
        BattleTracker.record(comrade, Achievement.SAVED_COMRADE, 1.0F);
        BattleTracker.recordSaved(soldier);
        comrade.giveExperiencePoints(10);
        soldier.getChatter().shout(RecruitChatter.Topic.PATCHED_UP, comrade);
        tellOwner("message.villagerarmy.patched_up", ChatFormatting.GREEN, comrade.getDisplayName());
    }

    // ---------------------------------------------------------------- who's helping

    /** The soldier on its way to help or helping right now, or null. */
    @Nullable
    public RecruitEntity rescuer() {
        if (rescuer != null && (!rescuer.isFit() || soldier.tickCount - rescuerSeen > 20)) rescuer = null;
        return rescuer;
    }

    /** Whether {@code helper} should go: nobody is on the way yet, or it's a Medic and only others are. */
    public boolean needs(RecruitEntity helper) {
        RecruitEntity current = rescuer();
        return current == null || current == helper || helper.isMedic() && !current.isMedic() && pressure == 0;
    }

    /** Tells everyone else {@code helper} has got this. Has to be repeated while it's on the job. */
    public void claim(RecruitEntity helper) {
        rescuer = helper;
        rescuerSeen = soldier.tickCount;
    }

    /** {@code helper} is off the job. */
    public void release(RecruitEntity helper) {
        if (rescuer == helper) rescuer = null;
    }

    /** Whether it got up a moment ago. */
    public boolean isJustUp() {
        return soldier.tickCount - upSince < UP_GRACE_TICKS;
    }

    /** Ticks until it bleeds out. */
    public int ticksLeft() {
        return ticksLeft;
    }

    /** First aid given so far, from 0 to 1. */
    public float care() {
        return care;
    }

    /** Changes the time it has left (tests). */
    public void setTicksLeft(int ticks) {
        ticksLeft = ticks;
    }

    // ---------------------------------------------------------------- saving

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (soldier.isDown()) {
            tag.putInt("Left", ticksLeft);
            tag.putFloat("Care", care);
        }
        tag.putInt("Recent", recent);
        tag.putLong("LastDown", lastDown);
        return tag;
    }

    public void load(CompoundTag tag) {
        recent = tag.getInt("Recent");
        if (tag.contains("LastDown")) lastDown = tag.getLong("LastDown");
        ticksLeft = tag.getInt("Left");
        care = tag.getFloat("Care");
        if (ticksLeft > 0) {
            sync();
            soldier.setPose(Pose.SLEEPING);
        } else {
            soldier.setWoundState(0, 0);
        }
    }

    /** Whether something is close enough to a spot, and angry enough, to make first aid a bad idea there. */
    public static boolean isDangerous(RecruitEntity soldier, Vec3 spot, double range) {
        return threatNear(soldier, spot, range) != null;
    }

    /** The middle of the enemies near a spot that are out for blood, or null if there are none. */
    @Nullable
    public static Vec3 threatNear(RecruitEntity soldier, Vec3 spot, double range) {
        Vec3 sum = Vec3.ZERO;
        int count = 0;
        for (LivingEntity enemy : soldier.level().getEntitiesOfClass(LivingEntity.class,
                new AABB(spot, spot).inflate(range, 5.0D, range),
                e -> e.isAlive() && e instanceof Mob mob && soldier.canAttack(e)
                        && (e instanceof Enemy && mob.getTarget() != null
                        || mob.getTarget() != null && soldier.isAlliedTo(mob.getTarget())))) {
            sum = sum.add(enemy.position());
            count++;
        }
        return count == 0 ? null : sum.scale(1.0D / count);
    }
}
