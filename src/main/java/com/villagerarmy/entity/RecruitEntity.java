package com.villagerarmy.entity;

import com.mojang.datafixers.util.Pair;
import com.villagerarmy.Config;
import com.villagerarmy.data.ClassBonus;
import com.villagerarmy.data.RecruitClass;
import com.villagerarmy.data.RecruitClassManager;
import com.villagerarmy.army.ArmyData;
import com.villagerarmy.army.ArmyRoster;
import com.villagerarmy.army.BattleTracker;
import com.villagerarmy.army.ChainOfCommand;
import com.villagerarmy.army.UnitPicks;
import com.villagerarmy.army.RankAbilities;
import com.villagerarmy.compat.ActivationRange;
import com.villagerarmy.entity.skill.SkillEffects;
import com.villagerarmy.entity.skill.Specialty;
import com.villagerarmy.entity.skill.Training;
import com.villagerarmy.entity.ai.GapLeaper;
import com.villagerarmy.entity.ai.RecruitArmoryGoal;
import com.villagerarmy.entity.ai.RecruitAttackAreaGoal;
import com.villagerarmy.entity.ai.LadderClimber;
import com.villagerarmy.entity.ai.RecruitLootChestGoal;
import com.villagerarmy.entity.ai.MovementHelper;
import com.villagerarmy.entity.ai.RecruitAssistOwnerGoal;
import com.villagerarmy.entity.ai.RecruitAvoidBlastGoal;
import com.villagerarmy.entity.ai.RecruitBowAttackGoal;
import com.villagerarmy.entity.ai.RecruitCrossbowAttackGoal;
import com.villagerarmy.entity.ai.RecruitDefendOwnerGoal;
import com.villagerarmy.entity.ai.RecruitDefendVillageGoal;
import com.villagerarmy.entity.ai.RecruitFollowOwnerGoal;
import com.villagerarmy.entity.ai.RecruitHoldPositionGoal;
import com.villagerarmy.entity.ai.RecruitMeleeAttackGoal;
import com.villagerarmy.entity.ai.RecruitMountGoal;
import com.villagerarmy.entity.ai.RecruitMoveControl;
import com.villagerarmy.entity.ai.RecruitNavigation;
import com.villagerarmy.entity.ai.RecruitDoorGoal;
import com.villagerarmy.entity.ai.RecruitProtectGoal;
import com.villagerarmy.entity.ai.RecruitProtectTargetGoal;
import com.villagerarmy.entity.ai.RecruitRescueGoal;
import com.villagerarmy.entity.ai.RecruitRestGoal;
import com.villagerarmy.entity.ai.RecruitPatrolGoal;
import com.villagerarmy.entity.ai.RecruitRoamGoal;
import com.villagerarmy.entity.ai.RecruitRouteGoal;
import com.villagerarmy.entity.ai.RecruitSupplyGoal;
import com.villagerarmy.entity.ai.RecruitUpkeepGoal;
import com.villagerarmy.entity.ai.RecruitVillageLifeGoal;
import com.villagerarmy.entity.ai.FileDiscipline;
import com.villagerarmy.entity.ai.StuckWatch;
import com.villagerarmy.entity.order.MovementMode;
import com.villagerarmy.entity.order.RecruitOrders;
import com.villagerarmy.entity.order.Stance;
import com.villagerarmy.entity.trait.RecruitStats;
import com.villagerarmy.hiring.HiringService;
import com.villagerarmy.item.BandageItem;
import com.villagerarmy.item.PatrolOrdersItem;
import com.villagerarmy.medical.Wounds;
import com.villagerarmy.patrol.PatrolRoute;
import com.villagerarmy.supply.DepotType;
import com.villagerarmy.supply.GearKind;
import com.villagerarmy.supply.SupplyNetwork;
import com.villagerarmy.menu.RecruitMenu;
import com.villagerarmy.network.ModNetwork;
import com.villagerarmy.network.RecruitSpeechPacket;
import com.villagerarmy.registry.ModTags;
import com.villagerarmy.supply.DepotData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * A soldier. Recruits appear in villages for hire and, once hired, follow orders from their owner.
 * They wear armor, use swords, bows, crossbows and shields, carry a backpack, pick up XP orbs,
 * repair Mending gear and get hungry, the way a player does.
 */
public class RecruitEntity extends PathfinderMob implements RangedAttackMob {
    /** Half again as much damage on a critical hit, as for players. */
    private static final AttributeModifier CRIT_BONUS = new AttributeModifier(
            UUID.fromString("7d3c9a52-4f1e-4b8a-9c61-2e5f8d0b7a14"), "Critical hit", 0.5D, AttributeModifier.Operation.MULTIPLY_TOTAL);
    private static final EntityDataAccessor<Optional<UUID>> OWNER =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> MODE =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STANCE =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> RANK =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> UNIT =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    /** The commander's own group this soldier is in (see ArmyData), or 0 for none. */
    private static final EntityDataAccessor<Integer> GROUP =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> VILLAGER_TYPE =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> STATS =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> CLASS_ID =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.STRING);
    /** Specialties and skills, packed (see {@link Training}). */
    private static final EntityDataAccessor<Integer> TRAINING =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    /** The soldier's unit, for its screen and the command wheel (see {@link ChainOfCommand#describe}). */
    private static final EntityDataAccessor<String> UNIT_INFO =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.STRING);
    /** Carrying supplies between depots: shown as a barrel on its back. */
    private static final EntityDataAccessor<Boolean> CARRYING_LOAD =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.BOOLEAN);
    /** Seconds until a soldier that is down bleeds out, or 0 while it is on its feet. */
    private static final EntityDataAccessor<Integer> BLEEDING =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    /** How far along its first aid is, in percent. */
    private static final EntityDataAccessor<Integer> CARE =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<Component>> WARD_NAME =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.OPTIONAL_COMPONENT);
    private static final EntityDataAccessor<Integer> LEVEL =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.INT);
    /** Health each level adds. Synced because it depends on the server's settings. */
    private static final EntityDataAccessor<Float> HEALTH_PER_LEVEL =
            SynchedEntityData.defineId(RecruitEntity.class, EntityDataSerializers.FLOAT);
    /** Skill and rank bonuses on a single swing. */
    private static final UUID SKILL_BONUS_ID = UUID.fromString("f3a87c21-5d6e-4b19-8c04-7e2b9d1a6f58");

    public static final int BACKPACK_SIZE = 9;
    /** How far behind a soldier the comrade it drags lies. */
    private static final double DRAG_DISTANCE = 1.3D;
    private static final double ORB_PICKUP_RANGE = 1.5D;
    private static final int SPEECH_VARIANTS = 3;
    private static final double SPEECH_CHAT_RANGE_SQR = 48.0D * 48.0D;
    private static final UUID CLASS_HEALTH_ID = UUID.fromString("5d7c9a3e-6b1f-4c52-9e0a-2f6d8b4a1c73");
    private static final UUID STAT_HEALTH_ID = UUID.fromString("b3f1e2a7-4c8d-4e19-a6b2-7d5c9e0f1a84");
    private static final UUID RANK_HEALTH_ID = UUID.fromString("e41a7c2d-93b5-4f08-b6d1-5a2c8e7f0b39");
    private static final UUID STAT_ATTACK_ID = UUID.fromString("e8a24c6b-1d3f-4b7a-9c52-3f6e8d1b0a27");
    private static final UUID LEVEL_HEALTH_ID = UUID.fromString("7c3e91a4-58d2-4f6b-a0e7-2b9d4c6f1e85");
    /** Levels used to add damage. Only here to take that off soldiers saved before 1.4.0. */
    private static final UUID LEVEL_ATTACK_ID = UUID.fromString("b5f0d8e2-3a7c-4e19-8d64-1c2a9e7b5f03");
    private static final UUID RANK_ATTACK_ID = UUID.fromString("2f7b6d90-c41e-4a35-9b8f-6e0d3a5c7142");
    /** How far away a soldier's name can be read, and the ticks between checks if it's in view. */
    private static final double NAME_RANGE = 64.0D;
    private static final int NAME_CHECK_TICKS = 4;
    private static final UUID RANK_KNOCKBACK_ID = UUID.fromString("0d4b8e17-59f2-4a6c-b371-8c2e6f5a9d04");
    private static final UUID CLASS_KNOCKBACK_ID = UUID.fromString("c8e15a72-3b9d-4f04-9a68-71d0b6e4f25c");
    private static final UUID CLASS_ARMOR_ID = UUID.fromString("e31c7f50-46ad-4b92-8f1e-2d95a08b6c73");
    private static final UUID CLASS_TOUGHNESS_ID = UUID.fromString("5a90d3c6-e17f-4b28-8d45-f36b1c7e0a92");
    private static final UUID CLASS_ATTACK_SPEED_ID = UUID.fromString("b72f4c01-8a6e-4d93-95ce-0e4a7d1f3b68");
    private static final UUID RANK_ARMOR_ID = UUID.fromString("96c0e3f8-7a1d-4c62-8e5b-b04f2d9a6137");
    private static final UUID STAT_SPEED_ID = UUID.fromString("4a9d7f1c-6e2b-4d85-b3a1-9c0e5f7d2b46");

    private final SimpleContainer backpack = new SimpleContainer(BACKPACK_SIZE);
    /** A quiver from another mod (see {@link Quivers}): arrows come out of it first. */
    private final SimpleContainer quiverSlot = new SimpleContainer(1) {
        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return Quivers.isQuiver(stack);
        }
    };
    private final SupplyShare supplies = new SupplyShare(this);
    private final SupplyLoad supplyLoad = new SupplyLoad(this);
    /** Where a soldier on supply duty was when a fight interrupted it, so it isn't drawn far off. */
    @Nullable private Vec3 supplySpot;
    private final RecruitFoodData foodData = new RecruitFoodData();
    private final RecruitOrders orders = new RecruitOrders();
    private final RecruitChatter chatter = new RecruitChatter(this);
    private final RecruitMeleeAttackGoal meleeGoal = new RecruitMeleeAttackGoal(this, MovementHelper.RUN);
    private final RecruitBowAttackGoal bowGoal = new RecruitBowAttackGoal(this, MovementHelper.JOG, 4, 18.0F);
    private final RecruitCrossbowAttackGoal crossbowGoal = new RecruitCrossbowAttackGoal(this, MovementHelper.JOG, 20.0F);

    private String baseName = "";
    /** Client side: whether the player has a clear view of the soldier, so its name shows. */
    private boolean nameInView;
    private int nameCheckedAt = -NAME_CHECK_TICKS;
    /** All the XP it has ever earned. Its level follows from this. */
    private long totalExperience;
    private final ServiceRecord service = new ServiceRecord();
    private final LeaderBonds leaderBonds = new LeaderBonds();

    private int orbPickupDelay;
    private int consumeCooldown;
    /** Backpack slot holding the weapon while the recruit eats, or -1. */
    private int eatingSlot = -1;
    /** When the recruit last swung, for the weapon charge-up timer. */
    private int lastAttackTick = -100;
    private final ShieldGuard shieldGuard = new ShieldGuard(this);
    @Nullable private Vec3 lastExhaustionPos;
    @Nullable private UUID squadLeader;
    private Vec3 lastOwnerPos = Vec3.ZERO;
    private int ownerIdleTicks;
    /** Where the recruit is trying to get to, for jumping gaps and climbing out of holes. */
    @Nullable private Vec3 travelGoal;
    private int travelGoalSetAt;
    private final GapLeaper leaper = new GapLeaper(this);
    private final LadderClimber ladder = new LadderClimber(this);
    private final WeaponCare weaponCare = new WeaponCare(this);
    private final StuckWatch stuckWatch = new StuckWatch(this);
    private final FileDiscipline fileDiscipline = new FileDiscipline(this);
    private final SkillEffects skills = new SkillEffects(this);
    private final Wounds wounds = new Wounds(this);
    private final WardGuard guard = new WardGuard(this);

    /** Creates a recruit with its own move control, backpack and helpers. */
    public RecruitEntity(EntityType<? extends RecruitEntity> type, Level level) {
        super(type, level);
        this.setPersistenceRequired();
        this.setCanPickUpLoot(true);
        this.moveControl = new RecruitMoveControl(this);
        // Prefer land but don't refuse to swim; keep well clear of fire and powder snow.
        this.setPathfindingMalus(BlockPathTypes.WATER, 4.0F);
        this.setPathfindingMalus(BlockPathTypes.DANGER_FIRE, 16.0F);
        this.setPathfindingMalus(BlockPathTypes.DAMAGE_FIRE, -1.0F);
        this.setPathfindingMalus(BlockPathTypes.DANGER_POWDER_SNOW, -1.0F);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            // Above 1.0 means "always drop, undamaged" when the recruit dies.
            this.setDropChance(slot, 2.0F);
        }
        if (!level.isClientSide) {
            reassessWeaponGoal();
            // Every recruit is born with its own trait and potential. A saved recruit's are loaded over these.
            setStats(RecruitStats.roll(getRandom()));
            setHealth(getMaxHealth());
        }
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new RecruitNavigation(this, level);
    }

    /** Base attributes for every recruit; classes, ranks, levels and stats add to them. */
    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.ATTACK_DAMAGE, 1.0D)
                // Same as a player, so each weapon keeps its own charge-up time (swords 1.6, axes about 0.9).
                .add(Attributes.ATTACK_SPEED, 4.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 0.0D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(OWNER, Optional.empty());
        this.entityData.define(MODE, MovementMode.WANDER.ordinal());
        this.entityData.define(STANCE, Stance.AGGRESSIVE.ordinal());
        this.entityData.define(RANK, Rank.PRIVATE_E1.ordinal());
        this.entityData.define(UNIT, UnitType.INFANTRY.ordinal());
        this.entityData.define(GROUP, 0);
        this.entityData.define(VILLAGER_TYPE, "minecraft:plains");
        this.entityData.define(CLASS_ID, "");
        this.entityData.define(STATS, 0);
        this.entityData.define(TRAINING, 0);
        this.entityData.define(UNIT_INFO, "");
        this.entityData.define(CARRYING_LOAD, false);
        this.entityData.define(BLEEDING, 0);
        this.entityData.define(CARE, 0);
        this.entityData.define(LEVEL, 1);
        this.entityData.define(WARD_NAME, Optional.empty());
        this.entityData.define(HEALTH_PER_LEVEL, 1.0F);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new RecruitDoorGoal(this));
        this.goalSelector.addGoal(2, new RecruitRescueGoal(this));
        this.goalSelector.addGoal(2, new RecruitAvoidBlastGoal(this));
        this.goalSelector.addGoal(2, new RecruitRestGoal(this));
        // Priority 3 is the attack goal, swapped between melee, bow and crossbow by reassessWeaponGoal().
        this.goalSelector.addGoal(4, new RecruitMountGoal(this));
        this.goalSelector.addGoal(4, new RecruitUpkeepGoal(this));
        this.goalSelector.addGoal(4, new RecruitArmoryGoal(this));
        this.goalSelector.addGoal(4, new RecruitSupplyGoal(this, true));
        this.goalSelector.addGoal(4, new RecruitLootChestGoal(this));
        this.goalSelector.addGoal(5, new RecruitHoldPositionGoal(this));
        this.goalSelector.addGoal(5, new RecruitFollowOwnerGoal(this));
        this.goalSelector.addGoal(5, new RecruitProtectGoal(this));
        this.goalSelector.addGoal(5, new RecruitRouteGoal(this));
        this.goalSelector.addGoal(5, new RecruitSupplyGoal(this, false));
        this.goalSelector.addGoal(6, new RecruitPatrolGoal(this));
        this.goalSelector.addGoal(6, new RecruitRoamGoal(this));
        this.goalSelector.addGoal(6, new RecruitVillageLifeGoal(this));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new RecruitDefendOwnerGoal(this));
        this.targetSelector.addGoal(1, new RecruitAttackAreaGoal(this));
        this.targetSelector.addGoal(2, new RecruitAssistOwnerGoal(this));
        this.targetSelector.addGoal(2, new RecruitProtectTargetGoal(this));
        this.targetSelector.addGoal(2, new RecruitDefendVillageGoal(this));
        this.targetSelector.addGoal(3, new HurtByTargetGoal(this, RecruitEntity.class) {
            @Override
            public boolean canUse() {
                return getStance() != Stance.PASSIVE && super.canUse();
            }
        });
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10, true, false,
                this::wantsToAttackOnSight) {
            @Override
            public boolean canUse() {
                return getStance().atLeast(Stance.AGGRESSIVE) && !isSleeping() && super.canUse();
            }
        });
        // Waiting for a creeper to strike first is one hit too late.
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Creeper.class, 10, true, false,
                this::isAfterUs) {
            @Override
            public boolean canUse() {
                return getStance() == Stance.DEFENSIVE && !isSleeping() && super.canUse();
            }
        });
    }

    /**
     * Targets picked up without being provoked. Aggressive recruits go after threats; raiding recruits
     * go after every living thing that isn't on their side.
     */
    private boolean wantsToAttackOnSight(LivingEntity entity) {
        if (!canAttack(entity) || !isWithinLeash(entity.position())) return false;
        if (isThreat(entity)) return true;
        if (getStance() != Stance.RAID) return false;
        if (entity instanceof Player player) return !player.isCreative() && !player.isSpectator();
        if (!(entity instanceof Mob)) return false; // armor stands and the like
        if (entity instanceof TamableAnimal pet && pet.isTame() && getOwnerUUID() != null
                && getOwnerUUID().equals(pet.getOwnerUUID())) {
            return false;
        }
        // Not the horse under a fellow soldier, or our own.
        return entity != getVehicle() && entity.getPassengers().stream().noneMatch(this::isAlliedTo);
    }

    /** Hostile mobs (except neutral ones that haven't been angered), and anything out to hurt us or ours. */
    boolean isThreat(LivingEntity entity) {
        if (entity instanceof Enemy) {
            return !(entity instanceof NeutralMob neutral) || neutral.getRemainingPersistentAngerTime() > 0;
        }
        return entity instanceof Mob mob && isHunting(mob);
    }

    /** Whether a mob is out to get this soldier, its commander, a comrade or someone it's protecting. */
    private boolean isHunting(Mob mob) {
        LivingEntity victim = mob.getTarget();
        return victim != null && victim.isAlive() && (victim == this || isAlliedTo(victim));
    }

    private boolean isAfterUs(LivingEntity entity) {
        return entity instanceof Mob mob && isHunting(mob) && canAttack(entity) && isWithinLeash(entity.position());
    }

    // ---------------------------------------------------------------- class and spawning

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        SpawnGroupData result = super.finalizeSpawn(level, difficulty, reason, data, tag);
        this.entityData.set(VILLAGER_TYPE,
                BuiltInRegistries.VILLAGER_TYPE.getKey(VillagerType.byBiome(level.getBiome(blockPosition()))).toString());
        if (getRecruitClassId() == null) {
            applyClass(RecruitClassManager.random(getRandom()));
        }
        if (baseName.isEmpty()) {
            setBaseName(RecruitNames.random(getRandom()));
        }
        if (!isHired()) {
            orders.setAnchor(blockPosition());
        }
        return result;
    }

    /** Gives the recruit a class: its gear, backpack and health bonus. Replaces what it was carrying. */
    public void applyClass(RecruitClass recruitClass) {
        this.entityData.set(CLASS_ID, recruitClass.id().toString());
        for (EquipmentSlot slot : EquipmentSlot.values()) setItemSlot(slot, ItemStack.EMPTY);
        recruitClass.rollEquipment(getRandom()).forEach(this::setItemSlot);
        backpack.clearContent();
        for (ItemStack stack : recruitClass.backpack()) backpack.addItem(stack.copy());

        AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.removeModifier(CLASS_HEALTH_ID);
            if (recruitClass.healthBonus() != 0.0F) {
                health.addPermanentModifier(new AttributeModifier(CLASS_HEALTH_ID, "Recruit class health",
                        recruitClass.healthBonus(), AttributeModifier.Operation.ADDITION));
            }
        }
        setTraining(Training.of(recruitClass.specialty(), null, 0));
        applyGrowth();
        setHealth(getMaxHealth());
        reassessWeaponGoal();
    }

    /** The recruit's trait and potential. Synced, so screens can show them. */
    public RecruitStats getStats() {
        return RecruitStats.unpack(this.entityData.get(STATS));
    }

    /** Sets the recruit's trait and potentials and applies their bonuses. */
    public void setStats(RecruitStats stats) {
        this.entityData.set(STATS, stats.pack());
        applyStatModifier(Attributes.MAX_HEALTH, STAT_HEALTH_ID, "Recruit vitality",
                stats.healthBonus(), AttributeModifier.Operation.ADDITION);
        applyStatModifier(Attributes.ATTACK_DAMAGE, STAT_ATTACK_ID, "Recruit strength",
                stats.attackBonus(), AttributeModifier.Operation.ADDITION);
        applyStatModifier(Attributes.MOVEMENT_SPEED, STAT_SPEED_ID, "Recruit agility",
                // A mob's ground speed grows with the square of its speed attribute, so the square root
                // makes the shown "+10% speed" really mean 10% faster.
                Math.sqrt(1.0D + stats.speedBonus()) - 1.0D, AttributeModifier.Operation.MULTIPLY_BASE);
        applyGrowth();
    }

    /** Works out what the soldier's level and rank add to it (see {@link Growth}). */
    private void applyGrowth() {
        double perLevel = Growth.healthPerLevel(getStats());
        this.entityData.set(HEALTH_PER_LEVEL, (float) perLevel);
        Rank rank = getRank();
        float before = getMaxHealth();
        boolean full = getHealth() >= before;
        applyStatModifier(Attributes.MAX_HEALTH, LEVEL_HEALTH_ID, "Recruit level", (getExperienceLevel() - 1) * perLevel,
                AttributeModifier.Operation.ADDITION);
        // Multiplies everything above: class, Vitality and levels.
        applyStatModifier(Attributes.MAX_HEALTH, RANK_HEALTH_ID, "Recruit rank", Growth.rankHealth(rank),
                AttributeModifier.Operation.MULTIPLY_BASE);
        applyStatModifier(Attributes.ATTACK_DAMAGE, RANK_ATTACK_ID, "Recruit rank", Growth.rankDamage(rank),
                AttributeModifier.Operation.ADDITION);
        applyStatModifier(Attributes.ARMOR, RANK_ARMOR_ID, "Recruit rank", Growth.rankArmor(rank),
                AttributeModifier.Operation.MULTIPLY_BASE);
        applyStatModifier(Attributes.KNOCKBACK_RESISTANCE, RANK_KNOCKBACK_ID, "Recruit rank", Growth.rankKnockbackResistance(rank),
                AttributeModifier.Operation.ADDITION);
        applyStatModifier(Attributes.KNOCKBACK_RESISTANCE, CLASS_KNOCKBACK_ID, "Recruit class",
                classBonus(ClassBonus.KNOCKBACK_RESISTANCE), AttributeModifier.Operation.ADDITION);
        applyStatModifier(Attributes.ARMOR, CLASS_ARMOR_ID, "Recruit class",
                classBonus(ClassBonus.ARMOR), AttributeModifier.Operation.MULTIPLY_BASE);
        applyStatModifier(Attributes.ARMOR_TOUGHNESS, CLASS_TOUGHNESS_ID, "Recruit class",
                classBonus(ClassBonus.TOUGHNESS), AttributeModifier.Operation.ADDITION);
        applyStatModifier(Attributes.ATTACK_SPEED, CLASS_ATTACK_SPEED_ID, "Recruit class",
                classBonus(ClassBonus.ATTACK_SPEED), AttributeModifier.Operation.MULTIPLY_BASE);
        applyStatModifier(Attributes.ATTACK_DAMAGE, LEVEL_ATTACK_ID, "Recruit level", 0.0D, AttributeModifier.Operation.MULTIPLY_BASE);
        // New health comes filled in; lost health takes what was in it along.
        float after = getMaxHealth();
        if (after > before && isFit()) setHealth(full ? after : getHealth() + after - before);
        else if (getHealth() > after) setHealth(after);
    }

    /** What one of its class's bonuses comes to at its rank, ready to use: 0.05 for 5%. Server side. */
    public double classBonus(ClassBonus bonus) {
        return bonus.scaled(Growth.classBonus(RecruitClassManager.getOrFallback(getRecruitClassId()), bonus, getRank()));
    }

    private void applyStatModifier(Attribute attribute, UUID id, String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(id);
        if (amount != 0.0D) instance.addPermanentModifier(new AttributeModifier(id, name, amount, op));
    }

    /** The id of the recruit's class, or null if it has none. */
    @Nullable
    public ResourceLocation getRecruitClassId() {
        String id = this.entityData.get(CLASS_ID);
        return id.isEmpty() ? null : ResourceLocation.tryParse(id);
    }

    /** The display name of the recruit's class. */
    public Component getRecruitClassName() {
        ResourceLocation id = getRecruitClassId();
        return id == null ? Component.translatable("entity.villagerarmy.recruit")
                : Component.translatable("recruit_class." + id.getNamespace() + "." + id.getPath());
    }

    // ---------------------------------------------------------------- ownership

    /** The UUID of the player who hired this recruit, or null if it is for hire. */
    @Nullable
    public UUID getOwnerUUID() {
        return this.entityData.get(OWNER).orElse(null);
    }

    /** Sets or clears the recruit's owner. */
    public void setOwnerUUID(@Nullable UUID uuid) {
        this.entityData.set(OWNER, Optional.ofNullable(uuid));
        ActivationRange.update(this);
        refreshName();
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force) {
        if (!super.startRiding(vehicle, force)) return false;
        ActivationRange.onMounted(this, vehicle);
        return true;
    }

    @Override
    public void removeVehicle() {
        Entity vehicle = getVehicle();
        super.removeVehicle();
        if (vehicle != null && getVehicle() == null) ActivationRange.onDismounted(this, vehicle);
    }

    /** Whether the recruit has an owner. */
    public boolean isHired() {
        return getOwnerUUID() != null;
    }

    /** Whether this player hired the recruit. */
    public boolean isOwnedBy(Player player) {
        UUID owner = getOwnerUUID();
        return owner != null && owner.equals(player.getUUID());
    }

    /** The owner, if they are online in the same dimension; otherwise null. */
    @Nullable
    public Player getOwner() {
        UUID owner = getOwnerUUID();
        return owner == null ? null : this.level().getPlayerByUUID(owner);
    }

    /** Joins a player's army: follows them and defends them. */
    public void hire(Player player) {
        setOwnerUUID(player.getUUID());
        setStance(Stance.DEFENSIVE);
        squadLeader = null;
        service.onHired(ServiceRecord.clock(this.level()));
        if (this.level() instanceof ServerLevel server) ArmyData.get(server.getServer()).enlist(player.getUUID(), getUUID(), getRank());
        orders.setAnchor(null);
        setMode(MovementMode.FOLLOW);
        setTarget(null);
        chatter.event(RecruitChatter.Topic.HIRED);
    }

    /** The player a kill is credited to, so victims drop XP and player-only loot. Null for recruits for hire. */
    @Nullable
    public Player getKillCreditPlayer() {
        if (!isHired() || !Config.CREDIT_KILLS.get() || !(this.level() instanceof ServerLevel serverLevel)) return null;
        Player owner = getOwner();
        return owner != null ? owner : FakePlayerFactory.getMinecraft(serverLevel);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        // Soldiers never fight soldiers, hired or not, whoever they serve.
        if (other instanceof RecruitEntity) return true;
        UUID owner = getOwnerUUID();
        if (owner == null) {
            // Recruits for hire side with the village.
            if (other instanceof AbstractVillager || other instanceof IronGolem) return true;
        } else if (other instanceof Player player && isOwnedBy(player)) {
            return true;
        }
        // Nor does anyone in the army turn on someone it's protecting.
        if (Wards.isWardOf(owner, other)) return true;
        return super.isAlliedTo(other);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        if (isAlliedTo(target)) return false;
        // Villagers and recruits for hire are left alone, unless the army is out raiding.
        boolean raiding = isHired() && getStance() == Stance.RAID;
        if (target instanceof AbstractVillager && !raiding) return false;
        if (target instanceof RecruitEntity other && !other.isHired() && !raiding) return false;
        if (target instanceof Player player && !isHired()) return player.isCreative() ? false : super.canAttack(target);
        return super.canAttack(target);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    // ---------------------------------------------------------------- orders

    /** Every order the recruit is following. */
    public RecruitOrders getOrders() {
        return orders;
    }

    /** How the recruit moves: follow, hold, wander or patrol. */
    public MovementMode getMode() {
        return MovementMode.byId(this.entityData.get(MODE));
    }

    /** Sets how the recruit moves. */
    public void setMode(MovementMode mode) {
        this.entityData.set(MODE, mode.ordinal());
        switch (mode) {
            case HOLD -> {
                if (orders.holdPos() == null) orders.setHoldPos(blockPosition(), getYRot());
            }
            case WANDER -> {
                if (orders.anchor() == null || isHired()) orders.setAnchor(blockPosition());
            }
            case PATROL -> {
                if (orders.patrolCenter() == null) orders.setPatrolCenter(blockPosition());
            }
            case SUPPLY -> {
                orders.setAnchor(blockPosition());
                supplySpot = null;
            }
            default -> { }
        }
        getNavigation().stop();
    }

    /** Walks a loop around {@code center}. */
    public void patrolAround(BlockPos center) {
        orders.setPatrolCenter(center);
        this.entityData.set(MODE, MovementMode.PATROL.ordinal());
        getNavigation().stop();
    }

    /**
     * Orders the recruit to walk a patrol route, heading first for point {@code start}, and setting
     * off after {@code delay} ticks.
     */
    public void walkRoute(PatrolRoute route, int start, int delay) {
        orders.setRoute(route, start, delay);
        this.entityData.set(MODE, MovementMode.ROUTE.ordinal());
        getNavigation().stop();
        getChatter().event(RecruitChatter.Topic.ROUTE_START);
    }

    /** Crouches or stands up, the way the commander did on a recorded route. */
    public void setCrouching(boolean crouching) {
        Pose pose = getPose();
        if (crouching && pose == Pose.STANDING) setPose(Pose.CROUCHING);
        else if (!crouching && pose == Pose.CROUCHING) setPose(Pose.STANDING);
        setShiftKeyDown(crouching);
    }

    /** Orders the recruit to hold a post, facing {@code yaw}. */
    public void holdAt(BlockPos pos, float yaw) {
        orders.setHoldPos(pos, yaw);
        this.entityData.set(MODE, MovementMode.HOLD.ordinal());
        getNavigation().stop();
    }

    /**
     * Orders the recruit to stay with someone and keep them safe: a player, an animal, any living thing
     * from any mod. A passive recruit turns defensive, since it couldn't protect anyone otherwise. Other
     * mods are welcome to call this on the server, for a worker that hires its own guards, say.
     */
    public void protect(LivingEntity target) {
        if (target == this) return;
        orders.setProtectTarget(target.getUUID());
        this.entityData.set(MODE, MovementMode.PROTECT.ordinal());
        if (getStance() == Stance.PASSIVE) setStance(Stance.DEFENSIVE);
        if (getTarget() == target) setTarget(null);
        getNavigation().stop();
        guard.start(target);
    }

    /** Looks after whoever the recruit was ordered to protect. */
    public WardGuard getGuard() {
        return guard;
    }

    /** The name of whoever the recruit protects, or null. Works on the client too. */
    @Nullable
    public Component getWardName() {
        return this.entityData.get(WARD_NAME).orElse(null);
    }

    void setWardName(@Nullable Component name) {
        this.entityData.set(WARD_NAME, Optional.ofNullable(name));
    }

    /** The entity the recruit protects, if it is loaded and alive; otherwise null. */
    @Nullable
    public LivingEntity getProtectTarget() {
        UUID id = orders.protectTarget();
        if (id == null || !(this.level() instanceof ServerLevel level)) return null;
        return level.getEntity(id) instanceof LivingEntity living && living.isAlive() ? living : null;
    }

    /** The recruit's stance. */
    public Stance getStance() {
        return Stance.byId(this.entityData.get(STANCE));
    }

    /** Sets the recruit's stance. */
    public void setStance(Stance stance) {
        this.entityData.set(STANCE, stance.ordinal());
        if (stance == Stance.PASSIVE) setTarget(null);
    }

    /** Infantry, shieldmen, bowmen, crossbowmen or cavalry, from the recruit's gear. Synced to clients. */
    public UnitType getUnitType() {
        int index = this.entityData.get(UNIT);
        return index >= 0 && index < UnitType.COUNT ? UnitType.values()[index] : UnitType.INFANTRY;
    }

    /** Armor slots the commander filled by hand, one bit per slot: that armor stays on. */
    private int issuedArmor;

    /** Whether the commander put this slot's armor on the soldier, so it isn't traded away. */
    public boolean isArmorIssued(EquipmentSlot slot) {
        return (issuedArmor & (1 << slot.getIndex())) != 0 && !getItemBySlot(slot).isEmpty();
    }

    /** Marks an armor slot as filled by the owner, so the piece in it is never passed on. */
    public void setArmorIssued(EquipmentSlot slot, boolean issued) {
        if (slot.getType() != EquipmentSlot.Type.ARMOR) return;
        if (issued) issuedArmor |= 1 << slot.getIndex();
        else issuedArmor &= ~(1 << slot.getIndex());
    }

    /** The commander's own group this soldier is in, or 0. */
    public int getCustomGroup() {
        return this.entityData.get(GROUP);
    }

    /** Puts the recruit in one of its owner's groups; 0 takes it out. */
    public void setCustomGroup(int group) {
        this.entityData.set(GROUP, Math.max(0, group));
    }

    private void updateUnitType() {
        UnitType type = UnitType.of(this);
        if (type != getUnitType()) this.entityData.set(UNIT, type.ordinal());
        // A soldier that no longer shoots puts its quiver, arrows and all, in its pack.
        if (!usesQuiver() && !getQuiver().isEmpty() && !isEatingFood()) {
            ItemStack quiver = quiverSlot.removeItemNoUpdate(0);
            ItemStack rest = backpack.addItem(quiver);
            if (!rest.isEmpty()) spawnAtLocation(rest);
        }
    }

    /** Bowmen and crossbowmen carry a quiver; other soldiers don't have the slot. */
    public boolean usesQuiver() {
        UnitType type = getUnitType();
        return type == UnitType.BOWMEN || type == UnitType.CROSSBOWMEN
                || getMainHandItem().getItem() instanceof net.minecraft.world.item.ProjectileWeaponItem;
    }

    /** The recruit's weapon, even while it is put away in the backpack for a meal. */
    public ItemStack getWeapon() {
        if (isEatingFood() && eatingSlot < backpack.getContainerSize()) return backpack.getItem(eatingSlot);
        return getMainHandItem();
    }

    /** Clears current targets and grudges. */
    public void forgetTargets() {
        setTarget(null);
        setLastHurtByMob(null);
        getNavigation().stop();
    }

    /**
     * The point a recruit stays tied to: its owner while following, its post while holding, its
     * anchor while wandering, its charge while protecting. Fights are not chased far from here.
     */
    @Nullable
    public Vec3 getLeashCenter() {
        return switch (getMode()) {
            case FOLLOW -> {
                Player owner = getOwner();
                yield owner == null ? null : owner.position();
            }
            case HOLD -> orders.holdPos() == null ? null : Vec3.atBottomCenterOf(orders.holdPos());
            case WANDER -> orders.anchor() == null ? null : Vec3.atBottomCenterOf(orders.anchor());
            case PROTECT -> guard.position();
            case PATROL -> orders.patrolCenter() == null ? null : Vec3.atBottomCenterOf(orders.patrolCenter());
            case ROUTE -> orders.route() == null || orders.route().isEmpty() ? null
                    : orders.route().get(orders.routeIndex()).position();
            case SUPPLY -> supplySpot != null ? supplySpot : orders.anchor() == null ? null : Vec3.atBottomCenterOf(orders.anchor());
        };
    }

    /** Whether a spot is close enough to where the recruit was told to stay. */
    public boolean isWithinLeash(Vec3 pos) {
        // An attack order on an area lets recruits go and fight there, wherever their post is.
        BlockPos area = orders.attackArea(this.level().getGameTime());
        if (area != null) {
            double reach = orders.attackAreaRadius() + 6.0D;
            if (Vec3.atBottomCenterOf(area).distanceToSqr(pos) <= reach * reach) return true;
        }
        Vec3 center = getLeashCenter();
        if (center == null) return true;
        double leash = Config.LEASH_DISTANCE.get();
        // A soldier holding a position only leaves it for threats close to its post.
        if (getMode() == MovementMode.HOLD) leash = com.villagerarmy.army.RankAbilities.holdRange(this);
        return center.distanceToSqr(pos) <= leash * leash;
    }

    /** How long the owner has to stand still before recruits start patrolling around them. */
    private static final int OWNER_IDLE_TICKS = 60;

    /**
     * True once the owner has stood still for a few seconds (3 to 5, different for each recruit, so
     * they don't all set off at once). Starts the patrol around them.
     */
    public boolean isOwnerIdle() {
        return ownerIdleTicks >= OWNER_IDLE_TICKS + Math.floorMod(getId(), 3) * 20;
    }

    private void trackOwnerMovement() {
        Player owner = getOwner();
        if (owner == null) {
            ownerIdleTicks = 0;
            return;
        }
        if (owner.position().distanceToSqr(lastOwnerPos) < 0.25D) {
            ownerIdleTicks = Math.min(ownerIdleTicks + 10, 100000);
        } else {
            ownerIdleTicks = 0;
            lastOwnerPos = owner.position();
        }
    }

    /** Records where the recruit is headed. Movement goals call this every time they re-plan. */
    public void setTravelGoal(Vec3 goal) {
        travelGoal = goal;
        travelGoalSetAt = tickCount;
    }

    /** Where the recruit is headed, if a goal has said so in the last two seconds. */
    @Nullable
    public Vec3 getTravelGoal() {
        return travelGoal != null && tickCount - travelGoalSetAt <= 40 ? travelGoal : null;
    }

    /** Jumping a gap or climbing out of a hole: goals should leave the navigation alone. */
    public boolean isMovementBusy() {
        return leaper.isBusy() || ladder.isBusy();
    }

    /** The helper that climbs ladders and vines. */
    public LadderClimber getLadder() {
        return ladder;
    }

    /** The helper that tracks the recruit's weapon and spares. */
    public WeaponCare getWeaponCare() {
        return weaponCare;
    }

    /** The helper that keeps single file through narrow spots. */
    public FileDiscipline getFileDiscipline() {
        return fileDiscipline;
    }

    /** The helper that notices when the recruit is trapped. */
    public StuckWatch getStuckWatch() {
        return stuckWatch;
    }

    /** Sleeping recruits stay put, and so do wounded ones: no goals run until they wake or get up. */
    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || isSleeping() || isDown();
    }

    /** Sprinting is how recruits run: it adds the same 30% speed boost a player gets. */
    public void setRunning(boolean running) {
        if (isSprinting() != running) setSprinting(running);
    }

    // ---------------------------------------------------------------- names and ranks

    /** The recruit's rank. */
    public Rank getRank() {
        return Rank.byId(this.entityData.get(RANK));
    }

    /** Sets the rank, and with it the damage, armor and health that come with it. The soldier keeps its level. */
    public void setRank(Rank rank) {
        boolean changed = rank != getRank();
        this.entityData.set(RANK, rank.ordinal());
        if (this.level() instanceof ServerLevel server) {
            if (changed) {
                service.onRankChanged(ServiceRecord.clock(server));
                setTraining(getTraining().fitTo(rank));
            }
            UUID owner = getOwnerUUID();
            if (owner != null) ArmyData.get(server.getServer()).enlist(owner, getUUID(), rank);
            applyGrowth();
        }
        refreshName();
    }

    /** The soldier's specialties and skills. */
    public Training getTraining() {
        return new Training(this.entityData.get(TRAINING));
    }

    /** Replaces the soldier's specialties and skills; the caller has checked the rules. */
    public void setTraining(Training training) {
        this.entityData.set(TRAINING, training.packed());
    }

    /** Whether the soldier is a Medic, by its first specialty or its second. */
    public boolean isMedic() {
        Training training = getTraining();
        return training.primary() == Specialty.MEDIC || training.second() == Specialty.MEDIC;
    }

    /** What its skills do; see {@link SkillEffects}. */
    public SkillEffects getSkills() {
        return skills;
    }

    /** The soldier's unit, packed as text by {@link ChainOfCommand}; empty if it has none. */
    public String getUnitInfo() {
        return this.entityData.get(UNIT_INFO);
    }

    /** Sets the unit description; called by {@link ChainOfCommand}. */
    public void setUnitInfo(String info) {
        if (!info.equals(getUnitInfo())) this.entityData.set(UNIT_INFO, info);
    }

    /** The leader of the squad this recruit for hire belongs to, or null. Cleared on hiring. */
    @Nullable
    public UUID getSquadLeader() {
        return squadLeader;
    }

    /** Sets the leader of the village squad this recruit belongs to. */
    public void setSquadLeader(@Nullable UUID leader) {
        this.squadLeader = leader;
    }

    /** The recruit's name without its rank. */
    public String getBaseName() {
        if (!baseName.isEmpty() || !this.level().isClientSide || getCustomName() == null) return baseName;
        // Players only receive the name tag, which may have the rank in front.
        String shown = getCustomName().getString();
        String rank = getRank().abbreviation() + " ";
        return shown.startsWith(rank) ? shown.substring(rank.length()) : shown;
    }

    /** Sets the recruit's name; the rank is added in front when shown. */
    public void setBaseName(String name) {
        this.baseName = name;
        refreshName();
    }

    private void refreshName() {
        if (baseName.isEmpty()) return;
        boolean showRank = isHired() || getRank() != Rank.PRIVATE_E1;
        this.setCustomName(Component.literal(showRank ? getRank().abbreviation() + " " + baseName : baseName));
    }

    /** The villager biome type, used for the recruit's skin. */
    public String getVillagerTypeId() {
        return this.entityData.get(VILLAGER_TYPE);
    }

    /** Sets the villager biome type, used for the recruit's skin. */
    public void setVillagerType(VillagerType type) {
        this.entityData.set(VILLAGER_TYPE, BuiltInRegistries.VILLAGER_TYPE.getKey(type).toString());
    }

    // ---------------------------------------------------------------- interaction

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        // Anyone may help a soldier that is down, not just its commander.
        if (isDown()) {
            if (!this.level().isClientSide) wounds.treatedBy(player, hand);
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (!this.level().isClientSide && wounds.isJustUp()) return InteractionResult.CONSUME;
        if (!isHired()) {
            if (player instanceof ServerPlayer serverPlayer) HiringService.openHireScreen(serverPlayer, this);
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (!isOwnedBy(player)) {
            Player owner = getOwner();
            if (!this.level().isClientSide) {
                player.displayClientMessage(Component.translatable("message.villagerarmy.serves",
                        owner != null ? owner.getDisplayName() : Component.translatable("message.villagerarmy.someone")), true);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        if (player.getItemInHand(hand).getItem() instanceof BandageItem && getHealth() < getMaxHealth()) {
            if (!this.level().isClientSide) bandagedBy(player, player.getItemInHand(hand));
            return InteractionResult.sidedSuccess(this.level().isClientSide);
        }
        // Patrol Orders in hand: give it the route.
        if (player.getItemInHand(hand).getItem() instanceof PatrolOrdersItem) {
            if (player instanceof ServerPlayer serverPlayer) return PatrolOrdersItem.giveTo(serverPlayer, this, player.getItemInHand(hand));
            return InteractionResult.SUCCESS;
        }
        // Crouching opens the inventory (see CombatEvents); a plain right-click changes the order.
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer serverPlayer) openInventory(serverPlayer);
        } else if (!this.level().isClientSide) {
            cycleOrder(player);
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide);
    }

    private void bandagedBy(Player player, ItemStack bandage) {
        if (player.getCooldowns().isOnCooldown(bandage.getItem())) return;
        player.getCooldowns().addCooldown(bandage.getItem(), 20);
        if (!player.getAbilities().instabuild) bandage.shrink(1);
        heal(BandageItem.HEALING);
        this.playSound(SoundEvents.WOOL_PLACE, 0.8F, 1.2F);
        if (this.level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.HEART, getX(), getY() + getBbHeight() + 0.2D, getZ(), 3, 0.3D, 0.2D, 0.3D, 0.0D);
        }
        chatter.event(RecruitChatter.Topic.THANKS_BANDAGE);
    }

    /** Opens the recruit's gear, backpack and stats screen for its owner. */
    public void openInventory(ServerPlayer player) {
        NetworkHooks.openScreen(player,
                new SimpleMenuProvider((id, inventory, p) -> new RecruitMenu(id, inventory, this), getDisplayName()),
                buf -> buf.writeVarInt(getId()));
    }

    /** Right-click order cycle: Follow, then Hold, then Patrol, then back to Follow. The recruit answers out loud. */
    public void cycleOrder(Player commander) {
        MovementMode next = switch (getMode()) {
            case FOLLOW -> MovementMode.HOLD;
            case HOLD -> MovementMode.PATROL;
            default -> MovementMode.FOLLOW;
        };
        switch (next) {
            case HOLD -> holdAt(blockPosition(), commander.getYRot());
            case PATROL -> patrolAround(blockPosition());
            default -> setMode(MovementMode.FOLLOW);
        }
        setTarget(null);
        speak(commander, next.name().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Answers an order given with a right-click, as "&lt;PV1 John&gt; I will follow you, Commander!".
     * The commander reads it above the hotbar, so it doesn't push anything out of the chat. Each topic has a
     * few variants in the language file ({@code speech.villagerarmy.<topic>.1} to {@code .3}).
     */
    public void speak(Player listener, String topic) {
        int variant = 1 + getRandom().nextInt(SPEECH_VARIANTS);
        Component line = Component.translatable("speech.villagerarmy." + topic + "." + variant, Config.OWNER_TITLE.get());
        showBubble(line);
        listener.displayClientMessage(asChat(line), true);
        this.playSound(SoundEvents.VILLAGER_YES, 1.0F, 0.9F + getRandom().nextFloat() * 0.2F);
    }

    /**
     * Says something: a bubble over the recruit's head for everyone nearby. It stays out of the chat, whatever the
     * rank, unless the config lets NCOs' and officers' small talk in; see {@link #alert} for what matters.
     */
    public void say(Component line) {
        Player owner = getOwner();
        say(line, owner != null && Config.SMALL_TALK_IN_CHAT.get() && getRank().isLeader()
                && owner.distanceToSqr(this) < SPEECH_CHAT_RANGE_SQR);
    }

    /**
     * Something the owner needs to hear, whatever the soldier's rank or where the owner is: low health,
     * stuck, no weapon, no food, no arrows. Shown as a bubble and always sent to the owner's chat.
     */
    public void alert(Component line) {
        say(line, true);
    }

    private void say(Component line, boolean toChat) {
        if (!(this.level() instanceof ServerLevel)) return;
        showBubble(line);
        this.playSound(SoundEvents.VILLAGER_AMBIENT, 0.6F, 0.9F + getRandom().nextFloat() * 0.2F);
        Player owner = getOwner();
        if (toChat && owner != null) owner.sendSystemMessage(asChat(line));
    }

    private void showBubble(Component line) {
        if (this.level().isClientSide || !Config.SPEECH_BUBBLES.get()) return;
        ModNetwork.CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> this), new RecruitSpeechPacket(getId(), line));
    }

    /** "&lt;SGT Harold&gt; On my way." */
    private Component asChat(Component line) {
        return Component.translatable("chat.type.text", getDisplayName(), line);
    }

    /** The recruit's dialogue. */
    public RecruitChatter getChatter() {
        return chatter;
    }

    /** Ends service: the recruit hands back everything it carries and leaves. */
    public void dismiss() {
        if (!(this.level() instanceof ServerLevel level)) return;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = getItemBySlot(slot);
            if (!stack.isEmpty()) {
                spawnAtLocation(stack.copy());
                setItemSlot(slot, ItemStack.EMPTY);
            }
        }
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.removeItemNoUpdate(i);
            if (!stack.isEmpty()) spawnAtLocation(stack);
        }
        ItemStack quiver = quiverSlot.removeItemNoUpdate(0);
        if (!quiver.isEmpty()) spawnAtLocation(quiver);
        supplyLoad.takeAll().forEach(this::spawnAtLocation);
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.0D, getZ(), 12, 0.3D, 0.5D, 0.3D, 0.02D);
        this.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
        UUID owner = getOwnerUUID();
        if (owner != null) {
            UnitPicks.handOver(this);
            ArmyData.get(level.getServer()).discharge(owner, getUUID());
            DepotData.forget(level.getServer(), owner, getUUID());
        }
        this.discard();
    }

    // ---------------------------------------------------------------- equipment and weapons

    /** The recruit's backpack. */
    public SimpleContainer getBackpack() {
        return backpack;
    }

    /** Whether the item is a bow or crossbow. */
    public static boolean isRangedWeapon(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
    }

    /** Whether the recruit holds a bow. */
    public boolean isHoldingBow() {
        return getMainHandItem().getItem() instanceof BowItem;
    }

    /** Whether the recruit holds a crossbow. */
    public boolean isHoldingCrossbow() {
        return getMainHandItem().getItem() instanceof CrossbowItem;
    }

    /** Whether the recruit holds a bow or crossbow. */
    public boolean isHoldingRangedWeapon() {
        return isRangedWeapon(getMainHandItem());
    }

    /** Whether the recruit carries a shield in its offhand. */
    public boolean hasShield() {
        return getOffhandItem().getItem() instanceof ShieldItem;
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        super.setItemSlot(slot, stack);
        if (slot == EquipmentSlot.MAINHAND && !this.level().isClientSide) {
            // Like a player, a freshly drawn weapon has to charge up before it hits at full strength.
            lastAttackTick = this.tickCount;
            if (weaponCare != null) weaponCare.onMainHandChanged(stack);
            reassessWeaponGoal();
        }
    }

    /** The weapon in hand is about to break: draw a spare, or tell the commander. */
    @Override
    public void broadcastBreakEvent(EquipmentSlot slot) {
        super.broadcastBreakEvent(slot);
        if (slot == EquipmentSlot.MAINHAND && !this.level().isClientSide && WeaponCare.Kind.of(getMainHandItem()) != null) {
            weaponCare.onBroken();
        }
    }

    /** True while the AI runs: its list of goals can't be changed from inside one of them. */
    private boolean thinking;
    private boolean weaponGoalOutdated;

    /**
     * Switches between the melee, bow and crossbow attack goals to match the weapon held.
     * From inside a goal (one that swaps weapons, say) it waits until all of them have had their turn.
     */
    public void reassessWeaponGoal() {
        if (meleeGoal == null || bowGoal == null || crossbowGoal == null) return; // during construction
        if (thinking) {
            weaponGoalOutdated = true;
            return;
        }
        weaponGoalOutdated = false;
        this.goalSelector.removeGoal(meleeGoal);
        this.goalSelector.removeGoal(bowGoal);
        this.goalSelector.removeGoal(crossbowGoal);
        this.goalSelector.addGoal(3, isHoldingCrossbow() ? crossbowGoal : isHoldingBow() ? bowGoal : meleeGoal);
    }

    private static boolean hasInfinity(ItemStack weapon) {
        return EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, weapon) > 0;
    }

    /** True when the held bow or crossbow can fire: Infinity (bows), or arrows in the offhand or backpack. */
    public boolean hasAmmo() {
        ItemStack weapon = getMainHandItem();
        if (weapon.getItem() instanceof BowItem && hasInfinity(weapon)) return true;
        if (getOffhandItem().getItem() instanceof ArrowItem) return true;
        IItemHandler quiver = Quivers.handlerOf(getQuiver());
        if (quiver != null && Quivers.arrows(quiver) > 0) return true;
        return findBackpackSlot(s -> s.getItem() instanceof ArrowItem) >= 0;
    }

    /** The first backpack slot whose item passes the test, or -1. */
    public int findBackpackSlot(Predicate<ItemStack> test) {
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (!stack.isEmpty() && test.test(stack)) return i;
        }
        return -1;
    }

    private void swapMainHandWithBackpack(int slot) {
        ItemStack held = getMainHandItem();
        setItemSlot(EquipmentSlot.MAINHAND, backpack.getItem(slot));
        backpack.setItem(slot, held);
    }

    /**
     * Ticks the held weapon takes to charge to full strength, worked out the way the game does for
     * players: 20 divided by attack speed. About 13 ticks for a sword, 20 to 25 for an axe, 5 bare-handed.
     */
    public int getAttackInterval() {
        double speed = getAttributeValue(Attributes.ATTACK_SPEED);
        return Mth.clamp(Mth.ceil(20.0D / Math.max(0.2D, speed)), 4, 100);
    }

    /** True once the weapon is fully charged again since the last swing. Recruits only swing at full charge. */
    public boolean isAttackCharged() {
        return this.tickCount - lastAttackTick >= getAttackInterval();
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        // No swinging a loaf of bread at the enemy: finish the meal first.
        if (isEatingFood()) return false;
        lastAttackTick = this.tickCount;
        shieldGuard.onSwing();
        // Hitting on the way down from a jump is a critical hit, as it is for players.
        boolean crit = this.fallDistance > 0.0F && !onGround() && !onClimbable() && !isInWater() && !isPassenger()
                && target instanceof LivingEntity;
        AttributeInstance damage = getAttribute(Attributes.ATTACK_DAMAGE);
        if (crit && damage != null) damage.addTransientModifier(CRIT_BONUS);
        // Skills and the soldier's leaders can make the swing hit harder.
        float bonus = target instanceof LivingEntity living && !this.level().isClientSide
                ? skills.meleeMultiplier(living) * RankAbilities.damageDealt(this) : 1.0F;
        if (bonus != 1.0F && damage != null) {
            damage.addTransientModifier(new AttributeModifier(SKILL_BONUS_ID, "Skills and leaders", bonus - 1.0F,
                    AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        float dealt = damage == null ? 0.0F : (float) damage.getValue();
        boolean hit;
        try {
            hit = super.doHurtTarget(target);
        } finally {
            if (crit && damage != null) damage.removeModifier(CRIT_BONUS);
            if (damage != null) damage.removeModifier(SKILL_BONUS_ID);
        }
        if (hit && target instanceof LivingEntity living) skills.afterMeleeHit(living, dealt);
        if (hit && crit && this.level() instanceof ServerLevel server) {
            BattleTracker.recordCrit(this);
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.PLAYER_ATTACK_CRIT, getSoundSource(), 1.0F, 1.0F);
            server.getChunkSource().broadcastAndSend(this, new ClientboundAnimatePacket(target, ClientboundAnimatePacket.CRITICAL_HIT));
        }
        if (hit) {
            ItemStack weapon = getMainHandItem();
            if (!weapon.isEmpty() && target instanceof LivingEntity living) {
                // Damages the weapon the way a player's attack does (vanilla skips this for mobs).
                weapon.getItem().hurtEnemy(weapon, living, this);
            }
            foodData.addExhaustion(0.1F);
        }
        return hit;
    }

    /** The helper that shares food, arrows and gear with comrades. */
    public SupplyShare getSupplies() {
        return supplies;
    }

    /** What the recruit carries between depots on supply duty. */
    public SupplyLoad getSupplyLoad() {
        return supplyLoad;
    }

    /** Whether the recruit has supplies on its back. Synced, for the renderer. */
    public boolean isCarryingLoad() {
        return this.entityData.get(CARRYING_LOAD);
    }

    void setCarryingLoad(boolean carrying) {
        this.entityData.set(CARRYING_LOAD, carrying);
    }

    /** Records where the recruit is on its supply run, as the point its fights stay close to. */
    public void setSupplySpot(Vec3 spot) {
        supplySpot = spot;
    }

    /** The one-slot container holding the recruit's quiver. */
    public SimpleContainer getQuiverSlot() {
        return quiverSlot;
    }

    /** The quiver the recruit wears, or an empty stack. */
    public ItemStack getQuiver() {
        return quiverSlot.getItem(0);
    }

    /**
     * Stows arrows: plain ones in the quiver and then the pack, special ones in the pack and then the
     * quiver. Returns what didn't fit.
     */
    public ItemStack storeArrows(ItemStack arrows) {
        ItemStack rest = arrows;
        if (!Quivers.isPlain(arrows)) {
            rest = backpack.addItem(rest);
            if (rest.isEmpty()) return rest;
        }
        IItemHandler quiver = Quivers.handlerOf(getQuiver());
        if (quiver != null) {
            rest = Quivers.store(quiver, rest);
            for (ItemStack spill : Quivers.sort(quiver)) backpack.addItem(spill);
        }
        if (!rest.isEmpty()) rest = backpack.addItem(rest);
        return rest;
    }

    /**
     * Tops the quiver up with plain arrows from the pack. Out of a fight, or mid-fight
     * once the quiver runs dry. Returns how many arrows went in.
     */
    public int refillQuiver() {
        IItemHandler quiver = Quivers.handlerOf(getQuiver());
        if (quiver == null || getTarget() != null && Quivers.arrows(quiver) > 0) return 0;
        int moved = Quivers.refill(quiver, backpack);
        if (moved > 0 && getRandom().nextInt(2) == 0) chatter.event(RecruitChatter.Topic.QUIVER_RELOAD);
        return moved;
    }

    /** Takes one arrow for a shot, or null if there is none. Infinity bows fire a free arrow. */
    @Nullable
    private ItemStack takeAmmo(boolean infinite) {
        ItemStack ammo = ItemStack.EMPTY;
        IItemHandler quiver = Quivers.handlerOf(getQuiver());
        if (getOffhandItem().getItem() instanceof ArrowItem) {
            ammo = getOffhandItem();
        } else if (quiver != null && Quivers.arrows(quiver) > 0
                && (Quivers.hasPlain(quiver) || findBackpackSlot(Quivers::isPlain) < 0)) {
            // Out of the quiver: the arrow is taken out here, so using it up afterwards costs nothing more.
            ItemStack arrow = Quivers.takeArrow(quiver, infinite);
            if (arrow != null) return arrow;
        } else {
            // Plain arrows first, special ones once those are gone.
            int slot = findBackpackSlot(Quivers::isPlain);
            if (slot < 0) slot = findBackpackSlot(s -> s.getItem() instanceof ArrowItem);
            if (slot >= 0) ammo = backpack.getItem(slot);
        }
        if (ammo.isEmpty()) return infinite ? new ItemStack(Items.ARROW) : null;
        return ammo;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        shootBowAt(new Vec3(target.getX(), target.getY(0.3333333333333333D), target.getZ()), power);
    }

    /** Fires the held bow at a point. Power, Punch, Flame and Infinity apply. */
    public void shootBowAt(Vec3 aim, float power) {
        ItemStack bow = getMainHandItem();
        boolean infinite = hasInfinity(bow);
        ItemStack ammo = takeAmmo(infinite);
        if (ammo == null) return;

        // getMobArrow applies Power, Punch and Flame from the bow.
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, ammo, power);
        if (bow.getItem() instanceof BowItem bowItem) arrow = bowItem.customArrow(arrow);
        aimAndShoot(arrow, aim, 1.6F * skills.arrowVelocity(), 0.2D, 0.0F);
        skills.onArrow(arrow);

        if (infinite && ammo.is(Items.ARROW) || skills.saveArrow()) {
            arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        } else {
            arrow.pickup = AbstractArrow.Pickup.ALLOWED;
            ammo.shrink(1);
        }
        this.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
        this.level().addFreshEntity(arrow);
        bow.hurtAndBreak(1, this, e -> e.broadcastBreakEvent(InteractionHand.MAIN_HAND));
        foodData.addExhaustion(0.1F);
    }

    /** Fires the held, loaded crossbow at a point. Multishot, Piercing and Quick Charge apply. */
    public void shootCrossbowAt(Vec3 aim) {
        ItemStack crossbow = getMainHandItem();
        ItemStack ammo = takeAmmo(false);
        if (ammo == null || !(ammo.getItem() instanceof ArrowItem arrowItem)) return;
        int pierce = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.PIERCING, crossbow);
        boolean multishot = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.MULTISHOT, crossbow) > 0;

        float[] angles = multishot ? new float[]{0.0F, -10.0F, 10.0F} : new float[]{0.0F};
        // A Thrifty shot costs no bolt, and that bolt can't be picked back up.
        boolean free = skills.saveArrow();
        for (int i = 0; i < angles.length; i++) {
            AbstractArrow arrow = arrowItem.createArrow(this.level(), ammo, this);
            arrow.setCritArrow(true);
            arrow.setSoundEvent(SoundEvents.CROSSBOW_HIT);
            arrow.setShotFromCrossbow(true);
            if (pierce > 0) arrow.setPierceLevel((byte) pierce);
            arrow.pickup = i == 0 && !free ? AbstractArrow.Pickup.ALLOWED : AbstractArrow.Pickup.CREATIVE_ONLY;
            aimAndShoot(arrow, aim, 2.4F * skills.arrowVelocity(), 0.12D, angles[i]);
            skills.onArrow(arrow);
            this.level().addFreshEntity(arrow);
        }
        if (!free) ammo.shrink(1);
        CrossbowItem.setCharged(crossbow, false);
        this.playSound(SoundEvents.CROSSBOW_SHOOT, 1.0F, 1.0F / (getRandom().nextFloat() * 0.4F + 0.8F));
        crossbow.hurtAndBreak(multishot ? 3 : 1, this, e -> e.broadcastBreakEvent(InteractionHand.MAIN_HAND));
        foodData.addExhaustion(0.1F);
    }

    private void aimAndShoot(AbstractArrow arrow, Vec3 aim, float velocity, double arc, float yawOffset) {
        double dx = aim.x - getX();
        double dy = aim.y - arrow.getY();
        double dz = aim.z - getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        Vec3 dir = new Vec3(dx, dy + horizontal * arc, dz);
        if (yawOffset != 0.0F) dir = dir.yRot((float) Math.toRadians(yawOffset));
        float inaccuracy = (14 - this.level().getDifficulty().getId() * 4) * getStats().spreadMultiplier() * skills.spreadFactor()
                * (float) Math.max(0.0D, 1.0D - classBonus(ClassBonus.ACCURACY));
        arrow.shoot(dir.x, dir.y, dir.z, velocity, Math.max(0.5F, inaccuracy));
        // An arrow does its base damage times its speed, so this comes out as the same bonus a sword gets.
        // Leaders help archers as much as anyone else.
        arrow.setBaseDamage((arrow.getBaseDamage() + Growth.rankDamage(getRank()) / velocity) * RankAbilities.damageDealt(this));
    }

    // ---------------------------------------------------------------- wounded

    /**
     * Checks if someone has a clear view of the soldier's name, a few times a second. Without the check,
     * names would show through walls.
     */
    public void updateNameInView(@Nullable Player viewer) {
        if (Math.abs(tickCount - nameCheckedAt) < NAME_CHECK_TICKS) return;
        nameCheckedAt = tickCount;
        nameInView = viewer != null && Config.ALWAYS_SHOW_NAMES.get()
                && distanceToSqr(viewer) < NAME_RANGE * NAME_RANGE && viewer.hasLineOfSight(this);
    }

    @Override
    public boolean shouldShowName() {
        return nameInView || super.shouldShowName();
    }

    /** Whether the soldier is down: badly wounded and bleeding out (see {@link Wounds}). */
    public boolean isDown() {
        return this.entityData.get(BLEEDING) > 0;
    }

    /** Alive and on its feet. */
    public boolean isFit() {
        return isAlive() && !isDown();
    }

    /** Whether the two serve the same commander. */
    public boolean isComradeOf(RecruitEntity other) {
        UUID owner = getOwnerUUID();
        return other != this && owner != null && owner.equals(other.getOwnerUUID());
    }

    /** Seconds until it bleeds out, or 0 if it is on its feet. Synced, for the renderer. */
    public int getBleedingSeconds() {
        return this.entityData.get(BLEEDING);
    }

    /** How far along its first aid is, from 0 to 100. Synced, for the renderer. */
    public int getCarePercent() {
        return this.entityData.get(CARE);
    }

    /** Shows how it is doing; only {@link Wounds} calls this. */
    public void setWoundState(int bleedingSeconds, int carePercent) {
        this.entityData.set(BLEEDING, bleedingSeconds);
        this.entityData.set(CARE, carePercent);
    }

    /** What happens when it takes a killing blow, and the first aid it gets. */
    public Wounds getWounds() {
        return wounds;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BLEEDING.equals(key)) refreshDimensions();
    }

    /** Lying on the ground it is low, but still easy to reach. */
    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return pose == Pose.SLEEPING && isDown() ? EntityDimensions.scalable(0.6F, 0.5F) : super.getDimensions(pose);
    }

    /** A bigger target for the crosshair while it is down, so first aid does not take good aim. */
    @Override
    public float getPickRadius() {
        return isDown() ? 0.35F : super.getPickRadius();
    }

    /** A soldier that is down has other things to worry about than who to fight. */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        super.setTarget(isDown() ? null : target);
    }

    @Override
    public boolean isPushable() {
        return !isDown() && super.isPushable();
    }

    /** Nobody goes after a soldier that is already down. */
    @Override
    public boolean canBeSeenAsEnemy() {
        return !isDown() && super.canBeSeenAsEnemy();
    }

    @Override
    public void setHealth(float health) {
        // The game sets health for the first time before this soldier is fully made.
        if (wounds != null) wounds.noteHealth(health);
        super.setHealth(health);
    }

    @Override
    public void heal(float amount) {
        if (!isDown()) super.heal(amount * Growth.healingFactor(getMaxHealth()));
        else if (!this.level().isClientSide) wounds.healed(amount);
    }

    /** A wounded comrade is dragged along the ground, just behind, head first. */
    @Override
    protected void positionRider(Entity rider, Entity.MoveFunction move) {
        if (!(rider instanceof RecruitEntity wounded) || !wounded.isDown()) {
            super.positionRider(rider, move);
            return;
        }
        Vec3 behind = Vec3.directionFromRotation(0.0F, this.yBodyRot).scale(-DRAG_DISTANCE);
        move.accept(wounded, getX() + behind.x, getY(), getZ() + behind.z);
        float yaw = this.yBodyRot + 180.0F;
        wounded.setYRot(yaw);
        wounded.setYBodyRot(yaw);
        wounded.setYHeadRot(yaw);
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    /** Dragging someone does not put them in charge. */
    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return null;
    }

    /** Whoever was dragged stays where they are, unless that is inside a wall. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return this.level().noCollision(rider) ? rider.position() : position();
    }

    /** Armor worn by recruits wears down like a player's (vanilla skips this for mobs). */
    @Override
    protected void hurtArmor(DamageSource source, float amount) {
        if (amount <= 0.0F) return;
        int damage = Math.max(1, (int) (amount / 4.0F));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.ARMOR) continue;
            ItemStack stack = getItemBySlot(slot);
            if (!(stack.getItem() instanceof ArmorItem)) continue;
            if (source.is(DamageTypeTags.IS_FIRE) && stack.getItem().isFireResistant()) continue;
            stack.hurtAndBreak(damage, this, e -> e.broadcastBreakEvent(slot));
        }
    }

    /** Blocking wears the shield down, as it does for players. */
    @Override
    protected void hurtCurrentlyUsedShield(float damage) {
        shieldGuard.onBlock();
        ItemStack shield = getUseItem();
        if (damage < 3.0F || !(shield.getItem() instanceof ShieldItem)) return;
        InteractionHand hand = getUsedItemHand();
        shield.hurtAndBreak(1 + Mth.floor(damage), this, e -> e.broadcastBreakEvent(hand));
        if (shield.isEmpty()) {
            setItemSlot(hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND, ItemStack.EMPTY);
            stopUsingItem();
            this.playSound(SoundEvents.SHIELD_BREAK, 0.8F, 0.8F + getRandom().nextFloat() * 0.4F);
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && isFriendlyFire(source)) return false;
        if (!this.level().isClientSide && isDown() && isAlive() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return wounds.hurt(source, amount);
        }
        if (isSleeping() && !this.level().isClientSide) stopSleeping();
        if (!this.level().isClientSide) {
            shieldGuard.beforeHit(source, amount);
            amount *= skills.incomingMultiplier(source) * RankAbilities.damageTaken(this);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && isFit()) {
            foodData.addExhaustion(0.1F);
            if (!this.level().isClientSide) chatter.onHurt();
        }
        return hurt;
    }

    /**
     * Hits a soldier never takes: from another soldier (hired or not, swords or arrows), or from its own
     * commander, so a stray swing or a sweep doesn't hurt your own troops.
     */
    public boolean isFriendlyFire(DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker instanceof RecruitEntity) return true;
        return attacker instanceof Player player && isHired() && isOwnedBy(player);
    }

    /** How it uses its shield. */
    public ShieldGuard getShieldGuard() {
        return shieldGuard;
    }

    /** A shield raised for a hit it saw coming works straight away, not after the usual moment. */
    @Override
    public boolean isBlocking() {
        return super.isBlocking() || shieldGuard.isBracing();
    }

    // ---------------------------------------------------------------- experience

    /** The recruit's level, from 1 upward with no end. It keeps it through promotions and demotions. */
    public int getExperienceLevel() {
        return this.entityData.get(LEVEL);
    }

    /** Progress toward the next level, from 0 to 1. */
    public float getExperienceProgress() {
        int level = getExperienceLevel();
        return (float) ((double) (totalExperience - Growth.xpFor(level)) / Growth.xpNeeded(level));
    }

    /** All the experience the recruit has earned. */
    public long getTotalExperience() {
        return totalExperience;
    }

    /** The share of its health that comes with its rank, 0.2 for 20%. Works on the client too. */
    public double getRankHealth() {
        return modifierAmount(Attributes.MAX_HEALTH, RANK_HEALTH_ID);
    }

    /** The share of its armor that comes with its rank, 0.2 for 20%. Works on the client too. */
    public double getRankArmor() {
        return modifierAmount(Attributes.ARMOR, RANK_ARMOR_ID);
    }

    private double modifierAmount(Attribute attribute, UUID id) {
        AttributeInstance instance = getAttribute(attribute);
        AttributeModifier modifier = instance == null ? null : instance.getModifier(id);
        return modifier == null ? 0.0D : modifier.getAmount();
    }

    /** Health each level adds, which depends on its Vitality. */
    public float getHealthPerLevel() {
        return this.entityData.get(HEALTH_PER_LEVEL);
    }

    /** How long it has served under each of its leaders. */
    public LeaderBonds getLeaderBonds() {
        return leaderBonds;
    }

    /** Merit, form, dates and battle record; see {@link com.villagerarmy.army.PromotionBoard}. */
    public ServiceRecord getServiceRecord() {
        return service;
    }

    /** Adds XP. There is no top level, but each one takes more XP than the last. */
    public void giveExperiencePoints(int points) {
        if (points <= 0 || this.level().isClientSide) return;
        totalExperience += Math.max(1, Math.round(points * RankAbilities.xpFactor(this) * Config.XP_MULTIPLIER.get()));
        int before = getExperienceLevel();
        int level = Growth.levelFor(totalExperience, before);
        if (level == before) return;
        this.entityData.set(LEVEL, level);
        applyGrowth();
        chatter.onLevelUp();
    }

    /**
     * XP for killing something: tougher enemies are worth more. Health, armor and how hard it hits all
     * count, so a zombie is worth about 9, an enderman 17, a ravager 37 and a warden over 150.
     * Anything that isn't hostile is worth 1.
     */
    public static int killXp(LivingEntity victim) {
        if (!(victim instanceof net.minecraft.world.entity.monster.Enemy)) return 1;
        double attack = victim.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)
                ? victim.getAttributeValue(Attributes.ATTACK_DAMAGE) : 2.0D;
        return Math.max(1, (int) Math.round(victim.getMaxHealth() / 4.0D + victim.getArmorValue() / 2.0D + attack));
    }

    /** Puts the soldier at the start of a level: village veterans don't begin at level 1. */
    public void setExperienceLevel(int level) {
        int reached = Math.max(1, level);
        totalExperience = Growth.xpFor(reached);
        this.entityData.set(LEVEL, reached);
        applyGrowth();
    }

    private void absorbNearbyOrbs() {
        if (orbPickupDelay > 0) {
            orbPickupDelay--;
            return;
        }
        List<ExperienceOrb> orbs = this.level().getEntitiesOfClass(ExperienceOrb.class,
                getBoundingBox().inflate(ORB_PICKUP_RANGE), Entity::isAlive);
        if (orbs.isEmpty()) return;
        // Orbs only mend gear now; levels come from fighting. Leave them for the commander otherwise.
        if (EnchantmentHelper.getRandomItemWith(Enchantments.MENDING, this, ItemStack::isDamaged) == null) return;

        ExperienceOrb orb = orbs.get(0);
        CompoundTag orbTag = new CompoundTag();
        orb.saveWithoutId(orbTag);
        int count = Math.max(1, orbTag.getInt("Count"));
        for (int i = 0; i < count; i++) {
            repairWithExperience(orb.getValue());
        }
        orb.discard();
        this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL,
                0.1F, 0.5F * ((getRandom().nextFloat() - getRandom().nextFloat()) * 0.7F + 1.8F));
        orbPickupDelay = 2;
    }

    /** Mending: spends XP repairing worn gear, returning what is left. Mirrors the player's rule. */
    private int repairWithExperience(int value) {
        Map.Entry<EquipmentSlot, ItemStack> entry =
                EnchantmentHelper.getRandomItemWith(Enchantments.MENDING, this, ItemStack::isDamaged);
        if (entry == null) return value;
        ItemStack stack = entry.getValue();
        int repair = Math.min((int) (value * stack.getXpRepairRatio()), stack.getDamageValue());
        if (repair <= 0) return value;
        stack.setDamageValue(stack.getDamageValue() - repair);
        int left = value - repair / 2;
        return left > 0 ? repairWithExperience(left) : 0;
    }

    @Override
    protected boolean isAlwaysExperienceDropper() {
        return true;
    }

    @Override
    public int getExperienceReward() {
        return Math.min(5 + getExperienceLevel() * 7, 100);
    }

    // ---------------------------------------------------------------- food and consumables

    /** Whether this soldier comes before another: a higher rank, or the same rank and a higher level. */
    public boolean outranks(RecruitEntity other) {
        if (getRank() != other.getRank()) return getRank().seniority() > other.getRank().seniority();
        return getExperienceLevel() > other.getExperienceLevel();
    }

    /** The recruit's hunger and saturation. */
    public RecruitFoodData getFoodData() {
        return foodData;
    }

    /** Whether the backpack holds anything the recruit would eat. */
    public boolean hasFoodInBackpack() {
        return findBackpackSlot(s -> isSafeFood(s, false)) >= 0;
    }

    /** True while the recruit has food in hand and its weapon put away. */
    public boolean isEatingFood() {
        return eatingSlot >= 0;
    }

    private void useConsumables() {
        if (isEatingFood()) {
            if (!isUsingItem()) finishEating();
            return;
        }
        if (consumeCooldown > 0) {
            consumeCooldown--;
            return;
        }
        float healthRatio = getHealth() / getMaxHealth();

        if (healthRatio < 0.4F) {
            int potion = findBackpackSlot(RecruitEntity::isHealingPotion);
            if (potion >= 0) {
                drinkPotion(potion);
                consumeCooldown = 40;
                return;
            }
        }

        // Eat like a player: never mid-fight, and never on a full stomach, since a full hunger bar
        // already heals by itself. Otherwise a missing bit of health is reason enough for a bite,
        // because health only regenerates while the bar is nearly full.
        int food = foodData.getFoodLevel();
        if (food >= RecruitFoodData.MAX_FOOD || isInFight()) return;
        boolean hurt = getHealth() < getMaxHealth();
        boolean hungry = food <= 14;
        if (hurt || hungry) {
            boolean starving = food <= 6;
            int slot = pickFood(RecruitFoodData.MAX_FOOD - food, hurt, starving);
            if (slot >= 0) {
                chatter.onFoundFood();
                startEating(slot);
            } else if (starving) {
                chatter.onNoFood();
            }
        }
    }

    /** Busy fighting: has a live target. Meals wait until the fight is over. */
    public boolean isInFight() {
        LivingEntity target = getTarget();
        return target != null && target.isAlive();
    }

    /**
     * The backpack slot of the food to eat next, or -1. Hurt recruits take the most filling food, which
     * heals fastest, as cooked beef does over a carrot. Otherwise they pick what best fills the gap
     * without wasting much.
     */
    private int pickFood(int missing, boolean hurt, boolean starving) {
        int best = -1;
        float bestScore = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (stack.isEmpty() || !isSafeFood(stack, starving)) continue;
            FoodProperties props = stack.getFoodProperties(this);
            if (props == null) continue;
            int nutrition = props.getNutrition();
            float saturation = nutrition * props.getSaturationModifier() * 2.0F;
            float score = hurt ? nutrition + saturation : -Math.abs(missing - nutrition) + saturation * 0.1F;
            // A third kind of food only takes up space, so it goes first.
            if (!hurt && FoodShare.isSpare(this, stack)) score += 100.0F;
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    /** Whether the recruit would eat this item; some foods are only eaten when starving. */
    public boolean isSafeFood(ItemStack stack, boolean starving) {
        FoodProperties food = stack.getFoodProperties(this);
        if (food == null || !stack.isEdible()) return false;
        if (starving) return true;
        for (Pair<MobEffectInstance, Float> effect : food.getEffects()) {
            if (!effect.getFirst().getEffect().isBeneficial()) return false;
        }
        return true;
    }

    /**
     * Puts the weapon away in the food's backpack slot, takes the food in hand and starts eating it,
     * like a player would: it takes the normal eating time, with sound and crumbs.
     */
    private void startEating(int slot) {
        if (isUsingItem()) stopUsingItem();
        swapMainHandWithBackpack(slot);
        eatingSlot = slot;
        chatter.onStartEating();
        startUsingItem(InteractionHand.MAIN_HAND);
    }

    /** Puts what is left of the food back and draws the weapon again. */
    private void finishEating() {
        int slot = eatingSlot;
        eatingSlot = -1;
        if (slot < backpack.getContainerSize()) swapMainHandWithBackpack(slot);
        consumeCooldown = 40;
    }

    /** Called when the recruit finishes eating anything; this is where the food actually fills it up. */
    @Override
    public ItemStack eat(Level level, ItemStack stack) {
        FoodProperties food = stack.getFoodProperties(this);
        if (food != null) foodData.eat(food.getNutrition(), food.getSaturationModifier());
        return super.eat(level, stack);
    }

    private static boolean isHealingPotion(ItemStack stack) {
        if (!stack.is(Items.POTION)) return false;
        for (MobEffectInstance effect : PotionUtils.getMobEffects(stack)) {
            if (effect.getEffect() == MobEffects.HEAL || effect.getEffect() == MobEffects.REGENERATION) return true;
        }
        return false;
    }

    private void drinkPotion(int slot) {
        ItemStack stack = backpack.getItem(slot);
        for (MobEffectInstance effect : PotionUtils.getMobEffects(stack)) {
            if (effect.getEffect().isInstantenous()) {
                effect.getEffect().applyInstantenousEffect(this, this, this, effect.getAmplifier(), 1.0D);
            } else {
                this.addEffect(new MobEffectInstance(effect));
            }
        }
        this.playSound(SoundEvents.GENERIC_DRINK, 0.5F, 1.0F);
        stack.shrink(1);
        ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
        if (stack.isEmpty()) {
            backpack.setItem(slot, bottle);
        } else {
            ItemStack rest = backpack.addItem(bottle);
            if (!rest.isEmpty()) spawnAtLocation(rest);
        }
    }

    /**
     * Running and swimming make a recruit hungry the way they make a player hungry (0.1 per block
     * sprinted, 0.01 per block swum), so its food and saturation drop over a day's march and it eats,
     * and heals fast on the saturation, like a player does.
     */
    private void addMovementExhaustion() {
        Vec3 pos = position();
        if (lastExhaustionPos != null && !isPassenger()) {
            double dx = pos.x - lastExhaustionPos.x;
            double dz = pos.z - lastExhaustionPos.z;
            double moved = Math.sqrt(dx * dx + dz * dz);
            if (moved < 2.0D) {
                if (isInWater()) foodData.addExhaustion(0.01F * (float) moved);
                else if (isSprinting() && onGround()) foodData.addExhaustion(0.1F * (float) moved);
            }
        }
        lastExhaustionPos = pos;
    }

    /** Jumping costs food, more so at a sprint, as for players. */
    @Override
    protected void jumpFromGround() {
        super.jumpFromGround();
        if (!this.level().isClientSide) foodData.addExhaustion(isSprinting() ? 0.2F : 0.05F);
    }

    // ---------------------------------------------------------------- ticking

    @Override
    public void aiStep() {
        // The game only does this for players and monsters; without it an arm never moves in a swing.
        updateSwingTime();
        thinking = true;
        try {
            super.aiStep();
        } finally {
            thinking = false;
        }
        if (weaponGoalOutdated) reassessWeaponGoal();
        if (this.level().isClientSide || !isAlive()) return;
        if (isDown()) {
            wounds.tick();
            return;
        }
        pickUpNearbyItems();
        absorbNearbyOrbs();
        addMovementExhaustion();
        leaper.tick();
        stuckWatch.tick();
        fileDiscipline.tick();
        ladder.tick();
        foodData.tick(this);
        useConsumables();
        shieldGuard.tick();
        if (this.tickCount % 10 == 0) {
            trackOwnerMovement();
            guard.tick();
            if (getTarget() != null && isHoldingRangedWeapon() && !hasAmmo()) chatter.onNoAmmo();
            else if (hasAmmo()) chatter.onHasAmmo();
            updateUnitType();
            dropTargetOutsideLeash();
        }
        if (this.tickCount % 20 == 0) {
            chatter.tickSecond();
            supplies.tickSecond();
            if (this.tickCount % 60 == 0) refillQuiver();
            weaponCare.tickSecond();
            skills.tickSecond();
        }
        if (getTarget() != null && getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D) {
            foodData.addExhaustion(0.005F);
        }
        if (isSleeping() && (this.level().isDay() || getTarget() != null)) {
            stopSleeping();
        }
    }

    private void dropTargetOutsideLeash() {
        LivingEntity target = getTarget();
        if (target != null && !isWithinLeash(target.position())) {
            setTarget(null);
        }
    }


    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        if (!isHired()) return false;
        if (stack.getItem() instanceof ArrowItem) return true;
        if (stack.getItem() instanceof BandageItem) return isMedic() && backpack.canAddItem(stack);
        if (WeaponCare.Kind.of(stack) != null) return backpack.canAddItem(stack) || weakestPackWeapon() >= 0
                && WeaponShare.rate(backpack.getItem(weakestPackWeapon())) < WeaponShare.rate(stack);
        if (ArmorShare.slotOf(stack) != null) return ArmorShare.wanted(this, stack) || isWorthStoring(stack);
        if (!isWantedFood(stack) || Surplus.mealsToSpare(this) <= 0 || !backpack.canAddItem(stack)) return false;
        return !FoodShare.isRation(this, stack) || FoodShare.worthTaking(this, stack) || FoodShare.canStore(this, stack);
    }

    /** Armor nobody here needs is still worth taking home if there's an armory around to put it in. */
    private boolean isWorthStoring(ItemStack stack) {
        return GearKind.isUsable(stack) && backpack.canAddItem(stack)
                && !SupplyNetwork.near(this, DepotType.ARMORY, Config.UPKEEP_RANGE.get()).isEmpty();
    }

    /** The pack slot of the weakest weapon in it, or -1 if it holds none. */
    private int weakestPackWeapon() {
        int slot = -1;
        double worst = Double.MAX_VALUE;
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (WeaponCare.Kind.of(stack) == null) continue;
            double score = WeaponShare.rate(stack);
            if (score < worst) {
                worst = score;
                slot = i;
            }
        }
        return slot;
    }

    /**
     * Puts a weapon in the pack. If the pack is full, junk goes first, then the weakest weapon in it
     * (worn-out ones rate lowest), as long as it's worse than this one. Returns false if the weapon
     * didn't make the cut. Whatever doesn't fit is handed to the commander (see {@link #handOff}).
     */
    public boolean stowWeapon(ItemStack weapon) {
        if (backpack.canAddItem(weapon) || tossJunk() && backpack.canAddItem(weapon)) {
            backpack.addItem(weapon);
            return true;
        }
        int weakest = weakestPackWeapon();
        if (weakest >= 0 && WeaponShare.rate(backpack.getItem(weakest)) < WeaponShare.rate(weapon)) {
            handOff(backpack.getItem(weakest));
            backpack.setItem(weakest, weapon);
            return true;
        }
        handOff(weapon);
        return false;
    }

    /** Puts gear (a piece of armor taken off, say) in the pack, or hands it off if there's no room. */
    public void stowGear(ItemStack gear) {
        if (WeaponCare.Kind.of(gear) != null) {
            stowWeapon(gear);
            return;
        }
        if (backpack.canAddItem(gear) || tossJunk() && backpack.canAddItem(gear)) {
            backpack.addItem(gear);
            return;
        }
        handOff(gear);
    }

    /** How close the commander has to be for a soldier to hand over gear it has no room for. */
    public static final double HAND_OFF_RANGE = 24.0D;
    /** Marks an item a soldier threw away: no soldier picks it up again. */
    public static final String DISCARDED = "villagerarmy_discarded";

    /**
     * Gear with no room left in the pack goes to the commander, if they're close and have room;
     * otherwise it's thrown on the ground, where no soldier will pick it up again.
     */
    public void handOff(ItemStack gear) {
        handOffTo(gear, getOwner());
    }

    /** {@link #handOff} to a given commander (null for none nearby). Returns whether they got it. */
    public boolean handOffTo(ItemStack gear, @Nullable Player owner) {
        if (gear.isEmpty()) return false;
        if (owner != null && owner.isAlive() && owner.level() == this.level() && owner.distanceTo(this) <= HAND_OFF_RANGE) {
            ItemStack copy = gear.copy();
            if (owner.getInventory().add(copy) && copy.isEmpty()) {
                getLookControl().setLookAt(owner);
                swing(InteractionHand.MAIN_HAND);
                this.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(), SoundEvents.ITEM_PICKUP,
                        SoundSource.PLAYERS, 0.2F, 1.4F + getRandom().nextFloat() * 0.4F);
                chatter.sayNow(RecruitChatter.Topic.TO_COMMANDER);
                return true;
            }
            if (!copy.isEmpty() && copy.getCount() < gear.getCount()) gear = copy;
        }
        throwAway(gear);
        chatter.event(RecruitChatter.Topic.DISCARD_GEAR);
        return false;
    }

    /** Throws out the first junk in the pack (rotten flesh, string, bones...) to make room. Returns whether there was any. */
    public boolean tossJunk() {
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (stack.isEmpty() || !stack.is(ModTags.JUNK)) continue;
            backpack.setItem(i, ItemStack.EMPTY);
            throwAway(stack);
            return true;
        }
        return false;
    }

    /** Tosses an item out in front, so it isn't picked straight back up. */
    public void throwAway(ItemStack stack) {
        if (stack.isEmpty() || !(this.level() instanceof ServerLevel)) return;
        ItemEntity item = new ItemEntity(this.level(), getX(), getEyeY() - 0.3D, getZ(), stack.copy());
        Vec3 look = getLookAngle();
        item.setDeltaMovement(look.x * 0.3D, 0.2D, look.z * 0.3D);
        item.setPickUpDelay(200);
        item.setThrower(getUUID());
        item.getPersistentData().putBoolean(DISCARDED, true);
        this.level().addFreshEntity(item);
        swing(InteractionHand.MAIN_HAND);
        if (WeaponCare.Kind.of(stack) != null && getRandom().nextInt(2) == 0) chatter.event(RecruitChatter.Topic.DROP_WEAPON);
    }

    /** Food worth carrying: nothing that makes you sick, like rotten flesh or spider eyes. */
    public boolean isWantedFood(ItemStack stack) {
        return isSafeFood(stack, false) && !stack.is(ModTags.JUNK);
    }

    /**
     * The game stops every mob from picking things up when {@code mobGriefing} is off. Servers turn it
     * off to keep creepers from blowing up builds, not to starve soldiers, so soldiers carry on.
     */
    private void pickUpNearbyItems() {
        if (this.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !canPickUpLoot()) return;
        Vec3i reach = getPickupReach();
        for (ItemEntity item : this.level().getEntitiesOfClass(ItemEntity.class,
                getBoundingBox().inflate(reach.getX(), reach.getY(), reach.getZ()))) {
            if (!item.isRemoved() && !item.getItem().isEmpty() && !item.hasPickUpDelay() && wantsToPickUp(item.getItem())) {
                pickUpItem(item);
            }
        }
    }

    @Override
    protected void pickUpItem(ItemEntity itemEntity) {
        ItemStack stack = itemEntity.getItem();
        if (itemEntity.getPersistentData().getBoolean(DISCARDED) || !wantsToPickUp(stack)) return;
        int before = stack.getCount();
        ItemStack rest;
        if (stack.getItem() instanceof ArrowItem) rest = storeArrows(stack.copy());
        else if (WeaponCare.Kind.of(stack) != null) {
            // Either it goes in the pack or it's thrown back out as a new item: the original is used up.
            stowWeapon(stack.copy());
            rest = ItemStack.EMPTY;
        }
        else if (ArmorShare.slotOf(stack) != null) {
            EquipmentSlot slot = ArmorShare.slotOf(stack);
            if (ArmorShare.canChange(this, slot) && ArmorShare.better(stack, getItemBySlot(slot), slot)) {
                ArmorShare.wear(this, stack.copy());
                if (getRandom().nextInt(2) == 0) chatter.event(RecruitChatter.Topic.NEW_ARMOR);
                rest = ItemStack.EMPTY;
            } else {
                rest = backpack.addItem(stack.copy());
            }
        }
        else if (isWantedFood(stack)) {
            // Only up to what it may carry; the rest stays where it is for someone else.
            int amount = Math.min(before, Surplus.mealsToSpare(this));
            rest = stack.copyWithCount(before - amount + backpack.addItem(stack.copyWithCount(amount)).getCount());
        }
        else rest = backpack.addItem(stack.copy());
        if (rest.getCount() == before) return;
        this.onItemPickup(itemEntity);
        this.take(itemEntity, before - rest.getCount());
        if (rest.isEmpty()) {
            itemEntity.discard();
        } else {
            stack.setCount(rest.getCount());
        }
    }

    /** Out of sight, but not off the army list. */
    @Override
    public void onRemovedFromWorld() {
        if (!this.level().isClientSide && (getRemovalReason() == null || getRemovalReason().shouldSave()
                || getRemovalReason() == RemovalReason.CHANGED_DIMENSION)) ArmyRoster.remember(this);
        super.onRemovedFromWorld();
    }

    /** A hired soldier that would die goes down wounded instead, if it can (see {@link Wounds}). */
    @Override
    public void die(DamageSource source) {
        if (wounds.goDown(source)) return;
        if (!this.level().isClientSide && getOwner() instanceof ServerPlayer owner) {
            owner.sendSystemMessage(getCombatTracker().getDeathMessage());
        }
        skills.release();
        if (this.level() instanceof ServerLevel server && getOwnerUUID() != null) {
            UnitPicks.handOver(this);
            ArmyData.get(server.getServer()).discharge(getOwnerUUID(), getUUID());
            DepotData.forget(server.getServer(), getOwnerUUID(), getUUID());
            ChainOfCommand.onDeath(this);
        }
        super.die(source);
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.removeItemNoUpdate(i);
            if (!stack.isEmpty()) spawnAtLocation(stack);
        }
        ItemStack quiver = quiverSlot.removeItemNoUpdate(0);
        if (!quiver.isEmpty()) spawnAtLocation(quiver);
        supplyLoad.takeAll().forEach(this::spawnAtLocation);
    }

    // ---------------------------------------------------------------- saving

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID owner = getOwnerUUID();
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putInt("Mode", getMode().ordinal());
        tag.putInt("Stance", getStance().ordinal());
        tag.putInt("Rank", getRank().ordinal());
        tag.putInt("Group", getCustomGroup());
        tag.putInt("IssuedArmor", issuedArmor);
        tag.putString("VillagerType", getVillagerTypeId());
        tag.putString("Class", this.entityData.get(CLASS_ID));
        tag.putString("BaseName", baseName);
        tag.put("Orders", orders.save());
        tag.putLong("XpTotal", totalExperience);
        tag.putFloat("HealthShare", getHealth() / getMaxHealth());
        tag.put("Service", service.save());
        tag.put("LeaderBonds", leaderBonds.save());
        tag.put("Weapon", weaponCare.save());
        if (squadLeader != null) tag.putUUID("SquadLeader", squadLeader);
        tag.put("FoodData", foodData.save());
        if (eatingSlot >= 0) tag.putInt("EatingSlot", eatingSlot);
        tag.put("Stats", getStats().save());
        tag.putInt("Training", getTraining().packed());
        tag.put("Wounds", wounds.save());
        tag.put("Guard", guard.save());

        ListTag items = new ListTag();
        for (int i = 0; i < backpack.getContainerSize(); i++) {
            ItemStack stack = backpack.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag itemTag = new CompoundTag();
                itemTag.putByte("Slot", (byte) i);
                stack.save(itemTag);
                items.add(itemTag);
            }
        }
        tag.put("Backpack", items);
        if (!getQuiver().isEmpty()) tag.put("Quiver", getQuiver().save(new CompoundTag()));
        if (!supplyLoad.isEmpty()) tag.put("SupplyLoad", supplyLoad.save());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // Everything that adds health is worked out again below, so its share of it is what counts. Soldiers
        // from before 1.4.0 have none saved: they come back rested, unless they were down.
        float healthShare = tag.contains("HealthShare") ? tag.getFloat("HealthShare")
                : getHealth() > 1.0F ? 1.0F : getHealth() / getMaxHealth();
        this.entityData.set(OWNER, Optional.ofNullable(tag.hasUUID("Owner") ? tag.getUUID("Owner") : null));
        ActivationRange.update(this);
        this.entityData.set(MODE, tag.contains("Mode") ? tag.getInt("Mode") : MovementMode.WANDER.ordinal());
        this.entityData.set(STANCE, tag.contains("Stance") ? tag.getInt("Stance") : Stance.DEFENSIVE.ordinal());
        this.entityData.set(RANK, tag.getInt("Rank"));
        setCustomGroup(tag.getInt("Group"));
        issuedArmor = tag.getInt("IssuedArmor");
        if (tag.contains("VillagerType")) this.entityData.set(VILLAGER_TYPE, tag.getString("VillagerType"));
        this.entityData.set(CLASS_ID, tag.getString("Class"));
        this.baseName = tag.getString("BaseName");
        this.orders.load(tag.getCompound("Orders"));
        if (tag.contains("Weapon")) weaponCare.load(tag.getCompound("Weapon"));
        this.totalExperience = Math.max(0L, tag.getLong("XpTotal"));
        // Before 1.4.0 levels started again with every rank. Those soldiers get the level their XP is
        // worth, or the one their rank asks for if that's higher.
        if (tag.contains("GradeLevel")) totalExperience = Math.max(totalExperience, Growth.xpFor(getRank().levelRequired()));
        this.entityData.set(LEVEL, Growth.levelFor(totalExperience, 1));
        service.load(tag.getCompound("Service"));
        leaderBonds.load(tag, "LeaderBonds");
        this.squadLeader = tag.hasUUID("SquadLeader") ? tag.getUUID("SquadLeader") : null;
        this.foodData.load(tag.getCompound("FoodData"));
        // Saved mid-meal: the weapon is still in the backpack, and gets drawn again on the next tick.
        this.eatingSlot = tag.contains("EatingSlot") ? tag.getInt("EatingSlot") : -1;
        setStats(tag.contains("Stats") ? RecruitStats.load(tag.getCompound("Stats")) : getStats());
        // The settings may have changed since it was saved: as healthy as it was, whatever that is now.
        if (healthShare > 0.0F) setHealth(getMaxHealth() * healthShare);
        this.entityData.set(TRAINING, tag.getInt("Training"));
        wounds.load(tag.getCompound("Wounds"));
        guard.load(tag.getCompound("Guard"));

        ListTag items = tag.getList("Backpack", Tag.TAG_COMPOUND);
        for (int i = 0; i < items.size(); i++) {
            CompoundTag itemTag = items.getCompound(i);
            int slot = itemTag.getByte("Slot") & 255;
            if (slot < backpack.getContainerSize()) {
                backpack.setItem(slot, ItemStack.of(itemTag));
            }
        }
        quiverSlot.setItem(0, tag.contains("Quiver") ? ItemStack.of(tag.getCompound("Quiver")) : ItemStack.EMPTY);
        supplyLoad.load(tag, "SupplyLoad");
        refreshName();
        reassessWeaponGoal();
    }
}
