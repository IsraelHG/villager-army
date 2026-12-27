package com.villagerarmy.entity.skill;

import com.villagerarmy.army.RankAbilities;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.entity.Rank;
import com.villagerarmy.entity.RecruitChatter;
import com.villagerarmy.entity.RecruitEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * What a soldier's skills do. Each soldier has one of these; the soldier calls into it when it hits,
 * gets hit, shoots, and once a second. Numbers scale with {@link Training#power}, so a warrant
 * officer's skills are stronger.
 *
 * <ul>
 *   <li><b>Infantry.</b> Shield Wall: 20% less damage while it and a comrade beside it both carry
 *       shields. Cleave: hits splash 30% of the damage onto other enemies next to the target.
 *       Charge: the first hit on each new enemy does half again as much.</li>
 *   <li><b>Marksman.</b> Long Shot: arrows fly faster and truer. Headshot: one shot in five is a
 *       critical hit for half again as much. Thrifty: about a third of shots cost no arrow.</li>
 *   <li><b>Medic.</b> Field Dressing: patches up the most hurt comrade nearby every few seconds.
 *       Splash Healing: when a comrade is badly hurt, everyone around it gets Regeneration. Triage:
 *       reaches further and heals the badly hurt twice as much.</li>
 *   <li><b>Scout.</b> Keen Eyes: enemies nearby glow. Quiet Step: enemies notice it from half as
 *       far. Pathfinder: moves 15% faster.</li>
 *   <li><b>Quartermaster.</b> Rationing: comrades nearby get hungry a quarter slower. Supply Run:
 *       shares food and arrows from twice as far, twice as often. Field Repair: mends comrades'
 *       armor between fights.</li>
 *   <li><b>Signal.</b> Relay: passes orders to every comrade within 48 blocks. Horn Call: blows a
 *       horn when a fight starts, and comrades nearby get Speed. Long Line: passes orders to the
 *       whole army in its world.</li>
 *   <li><b>Cavalry.</b> Mounted Charge: hits 40% harder on horseback. Steady Horse: its mount takes
 *       40% less damage. Rider: its mount runs 20% faster.</li>
 *   <li><b>Engineer.</b> Sapper: half damage from explosions, and half again as much damage to
 *       creepers. Lamplighter: puts torches from its pack down in the dark. Armorer: mends
 *       comrades' weapons and shields between fights.</li>
 * </ul>
 */
public final class SkillEffects {
    private static final UUID PATHFINDER_ID = UUID.fromString("2c6f9b1e-7a43-4d85-b0e2-91d7c4a85f36");
    private static final UUID RIDER_ID = UUID.fromString("8e15a3d7-c26b-4f90-9a4e-3b7d0c1f5e82");
    static final double COMRADE_RANGE = 6.0D;
    static final double TRIAGE_RANGE = 10.0D;
    static final double SHIELD_WALL_RANGE = 3.0D;
    static final double CLEAVE_RANGE = 2.5D;
    static final double KEEN_EYES_RANGE = 24.0D;
    static final double HORN_RANGE = 24.0D;
    public static final double RATIONING_RANGE = 8.0D;
    public static final double PATHFINDER_SPEED = 0.15D;
    static final double AURA_RANGE = 16.0D;
    static final int DRESSING_SECONDS = 3;
    static final int SPLASH_COOLDOWN = 30;
    static final int EYES_SECONDS = 5;
    static final int REPAIR_SECONDS = 10;
    static final int LAMP_SECONDS = 4;
    static final int HORN_COOLDOWN = 60;
    static final int REMIND_SECONDS = 90;

    private final RecruitEntity recruit;
    private int dressingTimer;
    private int splashCooldown;
    private int eyesTimer;
    private int repairTimer;
    private int lampTimer;
    private int hornCooldown;
    private int remindTimer = REMIND_SECONDS;
    private int remindedState = -1;
    private boolean wasFighting;
    @Nullable private LivingEntity charged;
    @Nullable private LivingEntity boostedMount;

    /** Creates the skill helper for a soldier. */
    public SkillEffects(RecruitEntity recruit) {
        this.recruit = recruit;
    }

    private Training training() {
        return recruit.getTraining();
    }

    private float power() {
        return Training.power(recruit.getRank());
    }

    // ---------------------------------------------------------------- hitting and getting hit

    /** How much harder the soldier hits this target thanks to its skills: 1 is no change. */
    public float meleeMultiplier(LivingEntity target) {
        Training training = training();
        float bonus = 0.0F;
        if (training.has(Skill.CHARGE) && target != charged) {
            charged = target;
            bonus += 0.5F * power();
        }
        if (training.has(Skill.MOUNTED_CHARGE) && recruit.isPassenger()) bonus += 0.4F * power();
        if (training.has(Skill.SAPPER) && target instanceof Creeper) bonus += 0.5F * power();
        return 1.0F + bonus;
    }

    /** After a hit lands: Cleave splashes some of it onto enemies next to the target. */
    public void afterMeleeHit(LivingEntity target, float damage) {
        if (!training().has(Skill.CLEAVE) || damage <= 0.0F) return;
        float splash = damage * 0.3F * power();
        for (LivingEntity other : recruit.level().getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(CLEAVE_RANGE), e -> e != target && e != recruit && e.isAlive()
                        && e instanceof Enemy && recruit.canAttack(e))) {
            other.hurt(recruit.damageSources().mobAttack(recruit), splash);
        }
    }

    /**
     * How much quicker a Medic patches up the wounded: more with Triage, in a warrant officer's hands,
     * and for the Medic class with every rank.
     */
    public float medicPower() {
        return power() * healingBonus() * (training().has(Skill.TRIAGE) ? 1.5F : 1.0F);
    }

    /** How much more the soldier's bandages and dressings do because of its class: 1 is no change. */
    public float healingBonus() {
        return 1.0F + (float) recruit.classBonus(ClassBonus.HEALING);
    }

    /** How much of a hit the soldier takes after its skills: 1 is all of it. */
    public float incomingMultiplier(DamageSource source) {
        Training training = training();
        float factor = 1.0F;
        if (training.has(Skill.SAPPER) && source.is(DamageTypeTags.IS_EXPLOSION)) factor *= Math.max(0.2F, 1.0F - 0.5F * power());
        return factor * shieldWall();
    }

    /** How much of a hit the soldier takes behind its Shield Wall: 1 without one. */
    public float shieldWall() {
        return training().has(Skill.SHIELD_WALL) && recruit.hasShield() && shieldBeside() ? Math.max(0.5F, 1.0F - 0.2F * power()) : 1.0F;
    }

    /** How fast soldiers near a Quartermaster with Rationing get hungry: 1 is normal. */
    public static float rationing(RecruitEntity quartermaster) {
        return Math.max(0.4F, 1.0F - 0.25F * Training.power(quartermaster.getRank()));
    }

    private boolean shieldBeside() {
        UUID owner = recruit.getOwnerUUID();
        if (owner == null) return false;
        return !recruit.level().getEntitiesOfClass(RecruitEntity.class, recruit.getBoundingBox().inflate(SHIELD_WALL_RANGE),
                r -> r != recruit && r.isFit() && owner.equals(r.getOwnerUUID()) && r.hasShield()).isEmpty();
    }

    // ---------------------------------------------------------------- shooting

    /** How much faster arrows leave the bow: Long Shot. */
    public float arrowVelocity() {
        return training().has(Skill.LONG_SHOT) ? 1.0F + 0.25F * power() : 1.0F;
    }

    /** How much of the usual spread a shot has: Long Shot. */
    public float spreadFactor() {
        return training().has(Skill.LONG_SHOT) ? Math.max(0.2F, 1.0F - 0.4F * power()) : 1.0F;
    }

    /** Headshot: now and then an arrow is a critical hit for half again as much. */
    public void onArrow(AbstractArrow arrow) {
        if (training().has(Skill.HEADSHOT) && recruit.getRandom().nextFloat() < 0.2F * power()) {
            arrow.setCritArrow(true);
            arrow.setBaseDamage(arrow.getBaseDamage() * 1.5D);
        }
    }

    /** Thrifty: whether this shot costs no arrow. A free arrow can't be picked back up. */
    public boolean saveArrow() {
        return training().has(Skill.THRIFTY) && recruit.getRandom().nextFloat() < Math.min(0.6F, 0.35F * power());
    }

    // ---------------------------------------------------------------- supplies and mounts

    /** How far the soldier reaches to share supplies: Supply Run doubles it. */
    public double supplyRange(double base) {
        return training().has(Skill.SUPPLY_RUN) ? base * 2.0D : base;
    }

    /** Whether the soldier checks for comrades to share with twice as often: Supply Run. */
    public boolean quickSupplies() {
        return training().has(Skill.SUPPLY_RUN);
    }

    /** Steady Horse: how much of a hit the soldier's mount takes. */
    public float mountDamageFactor() {
        return training().has(Skill.STEADY_HORSE) ? Math.max(0.3F, 1.0F - 0.4F * power()) : 1.0F;
    }

    /** Quiet Step: how far away enemies notice the soldier, as a share of usual. */
    public double visibility() {
        return training().has(Skill.QUIET_STEP) ? Math.max(0.25D, 0.5D / power()) : 1.0D;
    }

    // ---------------------------------------------------------------- once a second

    /** Runs once a second on the server. */
    public void tickSecond() {
        Training training = training();
        updateSpeed(training);
        updateMount(training);
        if (!recruit.isHired()) return;
        updateHunger();
        remind(training);
        boolean fighting = recruit.getTarget() != null;
        if (hornCooldown > 0) hornCooldown--;
        if (fighting && !wasFighting && training.has(Skill.HORN_CALL) && hornCooldown == 0) hornCall();
        wasFighting = fighting;
        if (training.has(Skill.FIELD_DRESSING) && ++dressingTimer >= DRESSING_SECONDS) {
            dressingTimer = 0;
            fieldDressing(training.has(Skill.TRIAGE));
        }
        if (splashCooldown > 0) splashCooldown--;
        else if (training.has(Skill.SPLASH_HEALING)) splashHealing();
        if (training.has(Skill.KEEN_EYES) && ++eyesTimer >= EYES_SECONDS) {
            eyesTimer = 0;
            keenEyes();
        }
        if ((training.has(Skill.FIELD_REPAIR) || training.has(Skill.ARMORER)) && !fighting && ++repairTimer >= REPAIR_SECONDS) {
            repairTimer = 0;
            repair(training.has(Skill.FIELD_REPAIR), training.has(Skill.ARMORER));
        }
        if (training.has(Skill.LAMPLIGHTER) && !fighting && ++lampTimer >= LAMP_SECONDS) {
            lampTimer = 0;
            lightTheWay();
        }
        RankAbilities.tickSecond(recruit);
    }

    private List<RecruitEntity> comrades(double range) {
        UUID owner = recruit.getOwnerUUID();
        return recruit.level().getEntitiesOfClass(RecruitEntity.class, recruit.getBoundingBox().inflate(range),
                r -> r.isAlive() && owner != null && owner.equals(r.getOwnerUUID()) && r.distanceToSqr(recruit) <= range * range);
    }

    private void updateSpeed(Training training) {
        AttributeInstance speed = recruit.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean wanted = training.has(Skill.PATHFINDER);
        AttributeModifier current = speed.getModifier(PATHFINDER_ID);
        double amount = PATHFINDER_SPEED * power();
        if (current != null && (!wanted || current.getAmount() != amount)) speed.removeModifier(PATHFINDER_ID);
        if (wanted && speed.getModifier(PATHFINDER_ID) == null) {
            speed.addTransientModifier(new AttributeModifier(PATHFINDER_ID, "Pathfinder", amount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }

    private void updateMount(Training training) {
        Entity vehicle = recruit.getVehicle();
        LivingEntity mount = training.has(Skill.RIDER) && vehicle instanceof LivingEntity living ? living : null;
        if (boostedMount != null && boostedMount != mount) {
            AttributeInstance old = boostedMount.getAttribute(Attributes.MOVEMENT_SPEED);
            if (old != null) old.removeModifier(RIDER_ID);
            boostedMount = null;
        }
        if (mount != null && boostedMount == null) {
            AttributeInstance speed = mount.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null && speed.getModifier(RIDER_ID) == null) {
                speed.addTransientModifier(new AttributeModifier(RIDER_ID, "Rider", 0.2D * power(),
                        AttributeModifier.Operation.MULTIPLY_BASE));
            }
            boostedMount = mount;
        }
    }

    /** Rationing Quartermasters, Master Sergeants and First Sergeants nearby change hunger and healing. */
    private void updateHunger() {
        float hunger = 1.0F;
        float healing = 1.0F;
        for (RecruitEntity comrade : comrades(AURA_RANGE)) {
            if (comrade.getTraining().has(Skill.RATIONING) && comrade.distanceToSqr(recruit) <= RATIONING_RANGE * RATIONING_RANGE) {
                hunger = Math.min(hunger, rationing(comrade));
            }
            hunger = Math.min(hunger, RankAbilities.hungerFactor(comrade.getRank()));
            healing = Math.max(healing, RankAbilities.healingFactor(comrade.getRank()));
        }
        recruit.getFoodData().setFactors(hunger, healing);
    }

    /** A word to the commander when the soldier has a slot to fill, once each time that changes. */
    private void remind(Training training) {
        if (--remindTimer > 0) return;
        remindTimer = REMIND_SECONDS;
        Rank rank = recruit.getRank();
        int state = rank.ordinal() * 1000 + training.skillCount() * 10 + (training.primary() == null ? 0 : 1);
        if (state == remindedState || !training.canLearnMore(rank) || recruit.getTarget() != null) return;
        remindedState = state;
        recruit.getChatter().sayNow(training.primary() == null ? RecruitChatter.Topic.SPECIALTY_READY : RecruitChatter.Topic.SKILL_READY);
    }

    private void hornCall() {
        hornCooldown = HORN_COOLDOWN;
        int ticks = Math.round(160 * power());
        for (RecruitEntity comrade : comrades(HORN_RANGE)) {
            comrade.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
        }
        recruit.level().playSound(null, recruit.getX(), recruit.getY(), recruit.getZ(),
                SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(), SoundSource.NEUTRAL, 3.0F, 1.0F);
        recruit.getChatter().sayNow(RecruitChatter.Topic.HORN_CALL);
    }

    private void fieldDressing(boolean triage) {
        double range = triage ? TRIAGE_RANGE : COMRADE_RANGE;
        RecruitEntity patient = comrades(range).stream()
                .filter(r -> r.getHealth() < r.getMaxHealth())
                .min(Comparator.comparingDouble(r -> r.getHealth() / r.getMaxHealth()))
                .orElse(null);
        if (patient == null) return;
        float amount = 2.0F * power() * healingBonus();
        if (triage && patient.getHealth() < patient.getMaxHealth() * 0.5F) amount *= 2.0F;
        patient.heal(amount);
        if (recruit.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HEART, patient.getX(), patient.getY() + patient.getBbHeight() + 0.3D, patient.getZ(),
                    2, 0.3D, 0.2D, 0.3D, 0.0D);
        }
        if (patient != recruit) {
            recruit.getLookControl().setLookAt(patient);
            if (recruit.getRandom().nextInt(4) == 0) recruit.getChatter().event(RecruitChatter.Topic.HEAL);
        }
    }

    private void splashHealing() {
        RecruitEntity hurt = comrades(COMRADE_RANGE).stream()
                .filter(r -> r.getHealth() < r.getMaxHealth() * 0.4F).findFirst().orElse(null);
        if (hurt == null) return;
        splashCooldown = SPLASH_COOLDOWN;
        int ticks = Math.round(100 * power());
        UUID owner = recruit.getOwnerUUID();
        for (RecruitEntity comrade : recruit.level().getEntitiesOfClass(RecruitEntity.class, hurt.getBoundingBox().inflate(4.0D),
                r -> r.isAlive() && owner.equals(r.getOwnerUUID()))) {
            comrade.addEffect(new MobEffectInstance(MobEffects.REGENERATION, ticks, 0));
        }
        if (recruit.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, hurt.getX(), hurt.getY() + 1.0D, hurt.getZ(), 16, 1.5D, 0.5D, 1.5D, 0.0D);
            level.playSound(null, hurt.getX(), hurt.getY(), hurt.getZ(), SoundEvents.SPLASH_POTION_BREAK, SoundSource.NEUTRAL, 1.0F, 1.0F);
        }
        recruit.getChatter().event(RecruitChatter.Topic.HEAL);
    }

    private void keenEyes() {
        double range = KEEN_EYES_RANGE * power();
        for (LivingEntity enemy : recruit.level().getEntitiesOfClass(LivingEntity.class, recruit.getBoundingBox().inflate(range),
                e -> e.isAlive() && e instanceof Enemy && recruit.canAttack(e) && e.distanceToSqr(recruit) <= range * range)) {
            enemy.addEffect(new MobEffectInstance(MobEffects.GLOWING, EYES_SECONDS * 20 + 20, 0, false, false));
        }
    }

    /** Field Repair mends armor; Armorer mends weapons and shields. One piece per comrade, each time. */
    private void repair(boolean armor, boolean weapons) {
        boolean mended = false;
        for (RecruitEntity comrade : comrades(COMRADE_RANGE)) {
            if (comrade.getTarget() != null) continue;
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                boolean isArmor = slot.getType() == EquipmentSlot.Type.ARMOR;
                if (isArmor ? !armor : !weapons) continue;
                ItemStack stack = comrade.getItemBySlot(slot);
                if (!stack.isDamaged()) continue;
                float share = (isArmor ? 0.04F : 0.06F) * power();
                int amount = Math.max(1, Math.round(stack.getMaxDamage() * share));
                stack.setDamageValue(Math.max(0, stack.getDamageValue() - amount));
                mended = true;
                break;
            }
        }
        if (mended && recruit.level() instanceof ServerLevel level) {
            level.playSound(null, recruit.getX(), recruit.getY(), recruit.getZ(), SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.3F, 1.4F);
            if (recruit.getRandom().nextInt(5) == 0) recruit.getChatter().event(RecruitChatter.Topic.REPAIR);
        }
    }

    /** Puts a torch down where it's dark, if the soldier carries one and mobs may change blocks. */
    private void lightTheWay() {
        if (!(recruit.level() instanceof ServerLevel level) || recruit.isPassenger()) return;
        BlockPos pos = recruit.blockPosition();
        if (level.getMaxLocalRawBrightness(pos) >= 8) return;
        if (!net.minecraftforge.event.ForgeEventFactory.getMobGriefingEvent(level, recruit)) return;
        BlockState here = level.getBlockState(pos);
        BlockState torch = Blocks.TORCH.defaultBlockState();
        if (!here.isAir() || !torch.canSurvive(level, pos)) return;
        int slot = -1;
        for (int i = 0; i < recruit.getBackpack().getContainerSize(); i++) {
            if (recruit.getBackpack().getItem(i).is(Items.TORCH)) {
                slot = i;
                break;
            }
        }
        if (slot < 0) return;
        level.setBlockAndUpdate(pos, torch);
        recruit.getBackpack().getItem(slot).shrink(1);
        level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        if (recruit.getRandom().nextInt(6) == 0) recruit.getChatter().event(RecruitChatter.Topic.LAMP);
    }

    /** Takes the Rider boost off the mount (on death or unloading). */
    public void release() {
        if (boostedMount != null) {
            AttributeInstance speed = boostedMount.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.removeModifier(RIDER_ID);
            boostedMount = null;
        }
    }
}
