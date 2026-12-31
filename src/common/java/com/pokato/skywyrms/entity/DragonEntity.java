package com.pokato.skywyrms.entity;

import com.pokato.skywyrms.anim.AnimSource;
import com.pokato.skywyrms.config.ModConfig;

import com.pokato.skywyrms.ability.DragonAbilities;
//#if MC < 12106
import com.pokato.skywyrms.compat.Nbt;
//#endif
import com.pokato.skywyrms.entity.ai.AbilityAttackGoal;
import com.pokato.skywyrms.entity.ai.DragonBreedGoal;
import com.pokato.skywyrms.entity.ai.DragonFollowGoal;
import com.pokato.skywyrms.entity.ai.WanderFlightGoal;
import com.pokato.skywyrms.registry.ModEntities;
import com.pokato.skywyrms.registry.ModParticles;
import com.pokato.skywyrms.registry.ModSounds;
//#if MC < 12102
import java.util.HashMap;
import java.util.Map;
//#endif
import java.util.UUID;
import net.minecraft.core.BlockPos;
//#if MC < 12100
import net.minecraft.core.Direction;
//#endif
//#if MC >= 12005
import net.minecraft.core.Holder;
//#endif
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
//#if MC < 12106
import net.minecraft.nbt.CompoundTag;
//#endif
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
//#if MC >= 12105
import net.minecraft.world.entity.EntityReference;
//#endif
//#if MC >= 12102
import net.minecraft.world.entity.EntitySpawnReason;
//#elif MC < 12005
import net.minecraft.world.entity.EntityDimensions;
//#endif
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
//#if MC < 12102
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
//#endif
import net.minecraft.world.entity.MoverType;
//#if MC < 12005
import net.minecraft.world.entity.Pose;
//#endif
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.Entity.MoveFunction;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
//#if MC < 12005
import net.minecraft.world.food.FoodProperties;
//#endif
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
//#if MC >= 260400
import net.minecraft.world.level.block.sounds.BlockSoundSet;
//#else
import net.minecraft.world.level.block.SoundType;
//#endif
import net.minecraft.world.level.block.state.BlockState;
//#if MC >= 12106
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
//#endif
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
//#if MC >= 12002 && MC < 12005
import org.joml.Vector3f;
//#endif

public class DragonEntity extends TamableAnimal {
   public static final int MAX_ENERGY = 100;
   private static final float BREATH_COST = 1.25F;
   /** the energy a breath needs to begin (once it is on, it goes on until there is none left) */
   public static final float BREATH_MIN_START = 15.0F;
   private static final float ENERGY_REGEN = 0.55F;
   public static final byte EVENT_ROAR = 70;
   public static final byte EVENT_ABILITY_FLASH = 71;
   public static final byte EVENT_BITE = 72;
   public static final byte EVENT_SNEEZE = 73;
   public static final byte EVENT_TAKEOFF = 74;
   /** 2.1.0, only to the rider: the server knows the bite and has it switched on (see offersBite) */
   public static final byte EVENT_BITE_READY = 75;
   /** 2.1.0: it shakes itself (and a scale falls off, see tickShed) */
   public static final byte EVENT_SHED = 76;
   public static final float PURE_POWER = 1.15F;
   public static final float PURE_REGEN = 1.25F;
   private static final EntityDataAccessor<Boolean> DATA_FLYING = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> DATA_SADDLED = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> DATA_BREATHING = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> DATA_ENERGY = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> DATA_BLOOD = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> DATA_GROWTH = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.FLOAT);
   /** 2.0: bits 0-2 = armor tier (0 none, 1 iron, 2 golden, 3 diamond, 4 netherite), bit 3 = saddlebags */
   private static final EntityDataAccessor<Integer> DATA_GEAR = SynchedEntityData.defineId(DragonEntity.class, EntityDataSerializers.INT);
   private final net.minecraft.world.SimpleContainer bags = new net.minecraft.world.SimpleContainer(27) {
      public boolean stillValid(Player player) {
         return DragonEntity.this.isAlive() && DragonEntity.this.hasBags() && player.distanceToSqr(DragonEntity.this) < 144.0;
      }
   };
   public static volatile boolean descendKeyDown;
   public static volatile boolean sprintKeyDown;
   public static volatile boolean ascendKeyDown;
   public static final float SPRINT_BOOST = 1.3F;
   public static final float DIVE_MAX = 2.4F;
   private static final float DIVE_GAIN = 0.016F;
   private static final float DIVE_DRAIN_LEVEL = 0.012F;
   private static final float DIVE_DRAIN_CLIMB = 0.03F;
   private static final float DIVE_PITCH = 25.0F;
   private static final float DIVE_FULL_PITCH = 70.0F;
   private final DragonKind kind;
   public final DragonAnim anim = new DragonAnim();
   /** what DragonAnim asks about this dragon (it does not know the game) */
   public final AnimSource animSource = new EntityAnimSource(this);
   private DragonRig rig;
   private float energy = 100.0F;
   private int regenDelay;
   private boolean abilityHeld;
   private int abilityCooldown;
   /** 2.1.0, server: ticks until the rider's next bite, whether he asked for one shortly before that, the tick of the bite going on */
   private int biteRest;
   private boolean biteWanted;
   private int biteTick;
   /** server: where the ridden dragon was a tick ago (its speed is only known to the rider's own game) */
   private Vec3 biteWas;
   /** client: when the server said last that the rider may bite (tickCount), 0: never */
   private int biteOffered;
   /** 2.1.0, server: ticks until a tamed, grown dragon sheds its next scale; 0: not settled yet */
   private int shedTicks;
   /** where it was a second ago, once a scale is due */
   private Vec3 shedAt;
   /** 2.1.0, server: that many ticks more it is on its way to the horn and hits nobody back (comeAway) */
   private int comingAway;
   //#if MC < 12100
   /** it was saved on a lead (isTied) */
   private boolean leadSaved;
   //#endif
   private int breathTicks;
   private int aiBreathTicks;
   private int aiAbilityCooldown = 60;
   private boolean aiFlying;
   private int airTicks;
   private int flyTicks;
   private boolean hostile; // 1.2.9: some natural spawns attack players (config hostileChance)
   /** 2.0: the spot this dragon is about to land on while following - the others pick a different one. */
   public Vec3 landingClaim;
   private int spaceTicks;
   private java.util.List<DragonEntity> spaceNear = java.util.Collections.emptyList();
   private boolean wandering; // 1.3.0: third sneak-click mode, roams around wanderHome instead of following
   private BlockPos wanderHome = BlockPos.ZERO;
   /** 2.0.6: the dimension the roam home is in ("" in a save of 2.0.5 or older: the one the dragon is in) */
   private String wanderDim = "";
   /** 2.0.6: where it last stood on safe ground and in which dimension (not saved), to glide back to */
   private Vec3 lastSafe;
   private String lastSafeDim = "";
   private boolean safeUnder = true;
   //#if MC < 12102
   /** 2.1.0: when each rider last held the sneak key in the air: the note of it is taken back every tick (config sneakFliesDown), the horn asks */
   private final Map<UUID, Integer> sneakKey = new HashMap<>();
   //#endif
   /** 2.0.6: ticks a ridden dragon the server takes for walking has been in the air, and how high it was at first */
   private int riddenAir;
   private double riddenAirY;
   private final java.util.List<double[]> venomPools = new java.util.ArrayList<>();
   private final java.util.List<Runnable> delayedActions = new java.util.ArrayList<>();
   private final java.util.List<Integer> delayedTicks = new java.util.ArrayList<>();
   private int takeoffTimer;
   private double takeoffImpulse;
   private float diveBoost = 1.0F;
   private DragonGenes genes;
   private int growTicksTotal;
   private int sneezeTimer = 200;
   public boolean flightRequested;
   //#if MC < 12102
   private boolean riderJump;
   private boolean riderSprint;
   //#endif

   public DragonEntity(EntityType<? extends DragonEntity> type, Level level) {
      super(type, level);
      this.kind = ModEntities.kindOf(type);
      this.xpReward = 40;
      this.moveControl = new com.pokato.skywyrms.entity.ai.DragonMoveControl(this);
      //#if MC < 12005
      this.setMaxUpStep(1.25F);
   }

   protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
      return dimensions.height * 0.85F;
      //#endif
   }

   /** 2.0: the game's paths on the ground, begun where the dragon stands (see DragonNavigation) */
   @Override
   protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
      return new com.pokato.skywyrms.entity.ai.DragonNavigation(this, level);
   }

   private com.pokato.skywyrms.rig3.Rig3Points rig3Points;
   private final com.pokato.skywyrms.anim.AnimState rig3State = new com.pokato.skywyrms.anim.AnimState();

   /**
    * 2.0 rig 3: the seat (which = 0) or the mouth (1) of the dragon as it is drawn, in the world; null for a dragon of
    * the old rig. A client takes them from the frame drawn last (Rig3Points.DRAWN), everybody else from the clips.
    */
   private Vec3 rig3Point(int which) {
      com.pokato.skywyrms.rig3.Rig3Data data = com.pokato.skywyrms.rig3.Rig3Data.get(this.kind.id());
      if (data == null) {
         return null;
      }
      if (this.level().isClientSide()) {
         float[] drawn = com.pokato.skywyrms.rig3.Rig3Points.DRAWN.get(this.getId());
         if (drawn != null && Math.abs(this.tickCount - drawn[6]) < 3.0F) {
            return new Vec3(this.getX() + drawn[which * 3], this.getY() + drawn[which * 3 + 1], this.getZ() + drawn[which * 3 + 2]);
         }
      }
      if (this.rig3Points == null) {
         this.rig3Points = new com.pokato.skywyrms.rig3.Rig3Points(data);
      }
      this.anim.fill(this.rig3State, this.animSource, 1.0F);
      this.rig3Points.pose(this.rig3State);
      //#if MC >= 12005
      float age = this.getAgeScale();
      //#else
      float age = this.getScale();
      //#endif
      org.joml.Vector3f p = this.rig3Points.world(which, this.yBodyRot, data.scale * age / 16.0F);
      return new Vec3(this.getX() + p.x, this.getY() + p.y, this.getZ() + p.z);
   }

   /** where on a rider, from its feet, the seat of what it rides is: its hips (the game has had a name for it since 1.20.5) */
   public static Vec3 hips(Entity rider, Entity vehicle) {
      //#if MC >= 12005
      return rider.getVehicleAttachmentPoint(vehicle);
      //#elif MC >= 12002
      return new Vec3(0.0, -rider.getMyRidingOffset(vehicle), 0.0);
      //#else
      return new Vec3(0.0, -rider.getMyRidingOffset(), 0.0);
      //#endif
   }

   protected void positionRider(Entity passenger, MoveFunction move) {
      Vec3 seat = this.rig3Point(0);
      if (seat != null) {
         // the rider's hips go where the seat of the model is in this pose (the old rig only knew a height and a dip)
         Vec3 hips = hips(passenger, this);
         move.accept(passenger, seat.x - hips.x, seat.y - hips.y, seat.z - hips.z);
         return;
      }
      super.positionRider(passenger, move);
      double dip = this.anim.seatDip(1.0F) / 16.0F * this.kind.geo().scale * this.getScale();
      //#if MC >= 12002
      if (dip != 0.0) {
         move.accept(passenger, passenger.getX(), passenger.getY() - dip, passenger.getZ());
      }
      //#else
      double back = -this.kind.geo().seatZ / 16.0F * this.kind.geo().scale * this.getScale();
      float yaw = this.yBodyRot * (float) (Math.PI / 180.0);
      move.accept(passenger, passenger.getX() - Mth.sin(yaw) * back, passenger.getY() - dip, passenger.getZ() + Mth.cos(yaw) * back);
      //#endif
   }

   //#if MC >= 12002 && MC < 12005
   protected Vector3f getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
      return new Vector3f(0.0F, this.kind.geo().seatHeight() * scale, -this.kind.geo().seatZ / 16.0F * this.kind.geo().scale * scale);
   //#elif MC < 12002
   public double getPassengersRidingOffset() {
      return this.kind.geo().seatHeight() * this.getScale();
   //#endif
   //#if MC < 12005
   }

   //#endif
   public DragonKind getKind() {
      return this.kind;
   }

   public static Builder createAttributes(DragonKind kind) {
      //#if MC >= 12102
      return TamableAnimal.createAnimalAttributes()
      //#else
      return Mob.createMobAttributes()
      //#endif
         .add(Attributes.MAX_HEALTH, kind.maxHealth())
         .add(Attributes.MOVEMENT_SPEED, kind.walkSpeed())
         .add(Attributes.FLYING_SPEED, kind.flyingSpeed())
         .add(Attributes.ATTACK_DAMAGE, kind.attackDamage())
         .add(Attributes.FOLLOW_RANGE, 40.0)
         .add(Attributes.ARMOR, kind.armor())
         //#if MC >= 12005
         .add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
         //#endif
         //#if MC >= 12106
         .add(Attributes.STEP_HEIGHT, 1.25)
         .add(Attributes.CAMERA_DISTANCE, CAMERA_DISTANCE);
         //#elif MC >= 12005 && MC < 12106
         .add(Attributes.STEP_HEIGHT, 1.25);
         //#else
         .add(Attributes.KNOCKBACK_RESISTANCE, 0.85);
         //#endif
   }

   //#if MC >= 12005
   protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
      super.defineSynchedData(builder);
      builder.define(DATA_FLYING, false);
      builder.define(DATA_SADDLED, false);
      builder.define(DATA_BREATHING, false);
      builder.define(DATA_ENERGY, 100);
      builder.define(DATA_BLOOD, this.kindForData().ordinal());
      builder.define(DATA_GROWTH, 1.0F);
      builder.define(DATA_GEAR, 0);
   //#else
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DATA_FLYING, false);
      this.entityData.define(DATA_SADDLED, false);
      this.entityData.define(DATA_BREATHING, false);
      this.entityData.define(DATA_ENERGY, 100);
      this.entityData.define(DATA_BLOOD, this.kindForData().ordinal());
      this.entityData.define(DATA_GROWTH, 1.0F);
      this.entityData.define(DATA_GEAR, 0);
   //#endif
   }

   private DragonKind kindForData() {
      return this.kind != null ? this.kind : ModEntities.kindOf(this.getType());
   }

   public DragonGenes genes() {
      if (this.genes == null) {
         this.setGenes(DragonGenes.pure(this.kind), false);
      }

      return this.genes;
   }

   public void setGenes(DragonGenes genes, boolean heal) {
      this.genes = genes.body() == this.kind ? genes : genes.withBody(this.kind);
      this.entityData.set(DATA_BLOOD, this.genes.blood().ordinal());
      this.applyGeneStats(heal);
   }

   private void applyGeneStats(boolean heal) {
      DragonGenes g = this.genes;
      ModConfig c = ModConfig.get();
      setBase(this, Attributes.MAX_HEALTH, g.mix(DragonKind::maxHealth) * g.healthFactor() * c.healthMultiplier);
      setBase(this, Attributes.ATTACK_DAMAGE, g.mix(DragonKind::attackDamage) * g.powerFactor() * c.attackDamageMultiplier);
      int tier = this.armorTier();
      setBase(this, Attributes.ARMOR, Math.min(30.0, g.mix(DragonKind::armor) * c.armorMultiplier + com.pokato.skywyrms.item.DragonArmorItem.armorBonus(tier)));
      setBase(this, Attributes.ARMOR_TOUGHNESS, com.pokato.skywyrms.item.DragonArmorItem.toughness(tier));
      setBase(this, Attributes.FLYING_SPEED, g.mix(DragonKind::flyingSpeed) * g.speedFactor() * c.flySpeedMultiplier);
      setBase(this, Attributes.MOVEMENT_SPEED, g.mix(DragonKind::walkSpeed) * g.speedFactor() * c.walkSpeedMultiplier);
      if (heal) {
         this.setHealth(this.getMaxHealth());
      } else if (this.getHealth() > this.getMaxHealth()) {
         this.setHealth(this.getMaxHealth());
      }
   }

   //#if MC >= 12005
   private static void setBase(LivingEntity entity, Holder<Attribute> attribute, double value) {
   //#else
   private static void setBase(LivingEntity entity, Attribute attribute, double value) {
   //#endif
      AttributeInstance instance = entity.getAttribute(attribute);
      if (instance != null) {
         instance.setBaseValue(value);
      }
   }

   public DragonKind blood() {
      return DragonKind.byOrdinal((Integer)this.entityData.get(DATA_BLOOD));
   }

   public boolean isPurebred() {
      return this.blood() == this.kind;
   }

   public boolean hasElement(DragonKind element) {
      return this.kind == element || this.blood() == element;
   }

   public float abilityPower() {
      float power = this.genes().powerFactor() * ModConfig.get().abilityDamageMultiplier;
      return this.isPurebred() ? power * 1.15F : power;
   }

   /** false when this dragon's ability is switched off in the config */
   public boolean abilityAllowed() {
      return ModConfig.get().abilityEnabled(this.kind.ability().id());
   }

   protected Component getTypeName() {
      Component base = super.getTypeName();
      return (Component)(this.isPurebred()
         ? base
         : Component.translatable(
            "entity.skywyrms.hybrid", new Object[]{Component.translatable("element.skywyrms." + this.blood().element() + ".adjective"), base}
         ));
   }

   /**
    * How far behind its rider the third person camera stands, in blocks (the game's own: 4 - inside a dragon's back).
    * From 1.21.6 the game has an attribute for it; before that the ride camera's mixin puts the same number in.
    */
   public static final double CAMERA_DISTANCE = 12.5;

   public float growth() {
      return this.isBaby() ? Mth.clamp((Float)this.entityData.get(DATA_GROWTH), 0.0F, 1.0F) : 1.0F;
   }

   //#if MC >= 12005
   public float getAgeScale() {
   //#else
   public float getScale() {
   //#endif
      return this.isBaby() ? 0.32F + 0.68F * this.growth() : 1.0F;
   }

   public void makeHatchling(int ticks) {
      this.growTicksTotal = Math.max(1, ticks);
      this.setAge(-this.growTicksTotal);
      this.entityData.set(DATA_GROWTH, 0.0F);
      this.refreshDimensions();
   }

   private void updateGrowth() {
      if (!this.isBaby()) {
         if ((Float)this.entityData.get(DATA_GROWTH) < 1.0F) {
            this.entityData.set(DATA_GROWTH, 1.0F);
         }
      } else {
         if (this.growTicksTotal <= 0) {
            this.growTicksTotal = Math.max(-this.getAge(), 1);
         }

         float growth = Mth.clamp(1.0F - (float)(-this.getAge()) / this.growTicksTotal, 0.0F, 1.0F);
         if (Math.abs(growth - (Float)this.entityData.get(DATA_GROWTH)) >= 0.004F) {
            this.entityData.set(DATA_GROWTH, growth);
         }
      }
   }

   public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
      super.onSyncedDataUpdated(accessor);
      if (DATA_GROWTH.equals(accessor)) {
         this.refreshDimensions();
      }
   }

   protected void ageBoundaryReached() {
      super.ageBoundaryReached();
      if (!this.isBaby()) {
         this.entityData.set(DATA_GROWTH, 1.0F);
         this.refreshDimensions();
         if (!this.level().isClientSide() && this.growTicksTotal > 0) {
            this.growTicksTotal = 0;
            this.roar();
            if (this.getOwner() instanceof Player owner) {
               message(owner, Component.translatable("message.skywyrms.grown_up", new Object[]{this.getDisplayName()}));
            }
         }
      }
   }

   public static boolean isLoveFood(ItemStack stack) {
      ModConfig c = ModConfig.get();
      if (!c.breedItems.isEmpty()) {
         return configMatch(c.breedItems, stack);
      }
      return stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE);
   }

   /** item id or one of its tags listed in a config item list */
   private static boolean configMatch(java.util.List<String> list, ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      }
      String id = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
      return ModConfig.matches(list, id, stack.getItem().builtInRegistryHolder().tags().map(tag -> String.valueOf(tag.location())));
   }

   /** items that tame a wild adult dragon */
   public boolean isTameItem(ItemStack stack) {
      ModConfig c = ModConfig.get();
      return !c.tameItems.isEmpty() ? configMatch(c.tameItems, stack) : this.isDefaultFood(stack);
   }

   public boolean canMate(Animal other) {
      return other != this
         && other instanceof DragonEntity mate
         && this.isTame()
         && mate.isTame()
         && this.isInLove()
         && mate.isInLove()
         && !this.isBaby()
         && !mate.isBaby();
   }

   public void spawnChildFromBreeding(ServerLevel level, Animal partner) {
      if (partner instanceof DragonEntity mate) {
         DragonGenes child = DragonGenes.cross(this.genes(), mate.genes(), this.random);
         ServerPlayer cause = this.getLoveCause() != null ? this.getLoveCause() : mate.getLoveCause();
         UUID owner = cause != null ? cause.getUUID() : ownerUuid(this);
         Vec3 between = this.position().add(mate.position()).scale(0.5);
         Vec3 line = mate.position().subtract(this.position());
         Vec3 side = new Vec3(-line.z, 0.0, line.x);
         side = side.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
         double out = Math.max(this.getBbWidth(), mate.getBbWidth()) * 0.5 + 1.2;
         DragonEggEntity egg = DragonEggEntity.create(level, child, owner, 0);
         if (egg != null) {
            // 1.2.6: when two players' dragons bred, the other player may claim the egg as well
            UUID co = null;
            ServerPlayer mateCause = mate.getLoveCause();
            ServerPlayer thisCause = this.getLoveCause();
            for (UUID candidate : new UUID[]{mateCause != null ? mateCause.getUUID() : null, ownerUuid(mate),
                  thisCause != null ? thisCause.getUUID() : null, ownerUuid(this)}) {
               if (candidate != null && !candidate.equals(owner)) {
                  co = candidate;
                  break;
               }
            }
            egg.setCoOwner(co);
            egg.placeNear(level, between.add(side.scale(this.random.nextBoolean() ? out : -out)));
            if (!level.addFreshEntity(egg)) {
               return; // (another mod said no: the two stay in love and try again, 2.0.9)
            }

            if (cause != null) {
               message(cause, Component.translatable("message.skywyrms.egg_laid", new Object[]{egg.getDisplayName()}));
            }
            ServerPlayer coPlayer = co == null ? null : level.getServer().getPlayerList().getPlayer(co);
            if (coPlayer != null) {
               message(coPlayer, Component.translatable("message.skywyrms.egg_laid", new Object[]{egg.getDisplayName()}));
            }
         }

         this.finalizeSpawnChildFromBreeding(level, partner, null);
         this.roar();
      }
   }

   private static UUID ownerOf(net.minecraft.world.entity.OwnableEntity pet) {
      //#if MC >= 12105
      EntityReference<LivingEntity> reference = pet.getOwnerReference();
      return reference == null ? null : reference.getUUID();
      //#else
      return pet.getOwnerUUID();
      //#endif
   }

   /**
    * 2.0.6: is what lies under a flying dragon fit to come down on - the first block or liquid under it within 64
    * blocks: ground or water, not lava (unless fire does not hurt it), and not nothing at all (the void)
    */
   private boolean safeBelow() {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      int x = Mth.floor(this.getX());
      int z = Mth.floor(this.getZ());
      int top = Mth.floor(this.getY());

      for (int y = top; y > top - 64; y--) {
         pos.set(x, y, z);
         //#if MC >= 12102
         if (y < this.level().getMinY()) {
         //#else
         if (y < this.level().getMinBuildHeight()) {
         //#endif
            return false;
         }

         BlockState state = this.level().getBlockState(pos);
         if (!state.getFluidState().isEmpty()) {
            return this.fireImmune() || !state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA);
         }

         if (!state.isAir() && !state.getCollisionShape(this.level(), pos).isEmpty()) {
            return true;
         }
      }

      return true; // (ground too far down to see: it sinks on and looks again)
   }

   public static UUID ownerUuid(TamableAnimal animal) {
      //#if MC >= 12105
      EntityReference<LivingEntity> reference = animal.getOwnerReference();
      return reference == null ? null : reference.getUUID();
      //#else
      return animal.getOwnerUUID();
      //#endif
   }

   public void tameTo(UUID uuid) {
      this.hostile = false;
      //#if MC >= 12005
      this.setTame(true, true);
      //#else
      this.setTame(true);
      //#endif
      if (uuid != null) {
         //#if MC >= 12109
         this.setOwnerReference(EntityReference.of(uuid));
         //#elif MC >= 12105 && MC < 12109
         this.setOwnerReference(new EntityReference(uuid));
         //#else
         this.setOwnerUUID(uuid);
         //#endif
      }
   }

   /**
    * 2.1.0: would it be hurt where it is about to be put down or to land - in fire (unless fire does not hurt it), powder
    * snow, thorns - or taken away again, by a portal? None of these is in the way of a creature: "no collision" is not enough.
    */
   public boolean wouldHarm(Level level, AABB there) {
      for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(there.minX), Mth.floor(there.minY), Mth.floor(there.minZ), Mth.floor(there.maxX), Mth.floor(there.maxY), Mth.floor(there.maxZ))) {
         net.minecraft.world.level.block.Block block = level.getBlockState(pos).getBlock();
         if (block instanceof BaseFireBlock && !this.fireImmune() || block == Blocks.POWDER_SNOW || block == Blocks.SWEET_BERRY_BUSH || block == Blocks.WITHER_ROSE
            || block == Blocks.NETHER_PORTAL || block == Blocks.END_PORTAL || block == Blocks.END_GATEWAY) {
            return true;
         }
      }

      return false;
   }

   //#if MC >= 12102
   public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, SpawnGroupData data) {
   //#elif MC < 12100
   public boolean unableToMoveToOwner() {
      LivingEntity owner = this.getOwner();
      return this.isOrderedToSit() || this.isPassenger() || this.isLeashed() || owner != null && owner.isSpectator();
   }

   public void tryToTeleportToOwner() {
      LivingEntity owner = this.getOwner();
      if (owner != null) {
         BlockPos center = owner.blockPosition();

         for (int i = 0; i < 10; i++) {
            int dx = this.random.nextIntBetweenInclusive(-3, 3);
            int dz = this.random.nextIntBetweenInclusive(-3, 3);
            if (Math.abs(dx) >= 2 || Math.abs(dz) >= 2) {
               BlockPos pos = center.offset(dx, this.random.nextIntBetweenInclusive(-1, 1), dz);
               if (this.level().getBlockState(pos.below()).isFaceSturdy(this.level(), pos.below(), Direction.UP)) {
                  // 2.0.5: never into water. Before 1.21 the game left that to the mob; a dragon whose owner swam at the
                  // bottom of the sea was put on the bottom beside the owner, with all the sea above its head (from 1.21
                  // the game itself only takes a spot a mob can stand on, out of water).
                  // (2.0.9: looked at where it will stand, in the middle of the block - not with the fraction it has now)
                  AABB there = this.getBoundingBox().move(pos.getX() + 0.5 - this.getX(), pos.getY() - this.getY(), pos.getZ() + 0.5 - this.getZ());
                  if (this.level().noCollision(this, there) && !this.level().containsAnyLiquid(there) && !this.wouldHarm(this.level(), there)) {
                     this.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, this.getYRot(), this.getXRot());
                     this.navigation.stop();
                     return;
                  }
               }
            }
         }
      }
   }

   //#endif
   //#if MC >= 12005 && MC < 12102
   public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data) {
   //#elif MC < 12005
   public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData data, CompoundTag tag) {
   //#endif
      if (this.genes == null) {
         this.setGenes(DragonGenes.wild(this.kind, this.kind, this.random), true);
      }

      //#if MC >= 12005
      return super.finalizeSpawn(level, difficulty, reason, data);
      //#else
      return super.finalizeSpawn(level, difficulty, reason, data, tag);
      //#endif
   }

   public boolean isFlying() {
      return (Boolean)this.entityData.get(DATA_FLYING);
   }

   /**
    * With the config option sneakFliesDown: while the dragon is in the air the rider's sneak key means "fly down" and
    * not "dismount". On the ground and in water sneaking dismounts as always.
    */
   public boolean sneakFliesDown() {
      return ModConfig.get().sneakFliesDown && this.isFlying() && !this.onGround() && !this.isInWater();
   }

   //#if MC < 12102
   /** 2.1.0: does this rider hold the sneak key? (the player's own note of it is taken back while he flies; from 1.21.2 the game knows his keys) */
   public boolean holdsSneakKey(Player rider) {
      Integer last = this.sneakKey.get(rider.getUUID());
      return last != null && this.tickCount - last <= 3;
   }

   //#endif
   public void setFlying(boolean flying) {
      if (!flying) {
         this.takeoffTimer = 0;
      }

      this.entityData.set(DATA_FLYING, flying);
   }

   /** 2.0: 0 = no armor, 1 iron, 2 golden, 3 diamond, 4 netherite */
   public int armorTier() {
      return this.entityData.get(DATA_GEAR) & 7;
   }

   public boolean hasBags() {
      return (this.entityData.get(DATA_GEAR) & 8) != 0;
   }

   public void setGear(int armorTier, boolean bags) {
      this.entityData.set(DATA_GEAR, armorTier & 7 | (bags ? 8 : 0));
      if (this.genes != null && !this.level().isClientSide()) {
         this.applyGeneStats(false);
      }
   }

   public net.minecraft.world.SimpleContainer bags() {
      return this.bags;
   }

   /** Opens the saddlebags (a chest of 27 slots) for the owner. */
   public boolean openBags(Player player) {
      if (!this.hasBags() || !this.isAlive() || !this.isOwnedBy(player)) {
         return false;
      }

      player.openMenu(
         new net.minecraft.world.SimpleMenuProvider(
            (id, inventory, opener) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inventory, this.bags),
            Component.translatable("container.skywyrms.saddlebags", new Object[]{this.getDisplayName()})
         )
      );
      return true;
   }

   /** The saddlebag key: the bags of the dragon the player rides, else of the own dragon the player looks at. */
   public static void openBagsFor(ServerPlayer player) {
      DragonEntity found = null;
      if (player.getVehicle() instanceof DragonEntity ridden) {
         found = ridden;
      } else {
         Vec3 eye = player.getEyePosition();
         Vec3 end = eye.add(player.getLookAngle().scale(7.0));
         double best = Double.MAX_VALUE;

         for (DragonEntity dragon : player.level().getEntitiesOfClass(DragonEntity.class, player.getBoundingBox().inflate(8.0), d -> d.isOwnedBy(player) && d.hasBags())) {
            java.util.Optional<Vec3> hit = dragon.getBoundingBox().inflate(0.4).clip(eye, end);
            double distance = dragon.getBoundingBox().contains(eye) ? 0.0 : hit.map(eye::distanceToSqr).orElse(Double.MAX_VALUE);
            if (distance < best) {
               best = distance;
               found = dragon;
            }
         }
      }

      if (found == null || !found.openBags(player)) {
         message(player, Component.translatable("message.skywyrms.no_bags"));
      }
   }

   private static final int WORN_SADDLE = 0;
   private static final int WORN_ARMOR = 1;
   private static final int WORN_BAGS = 2;
   /** 2.0.9: the very things that were put on, one of each - so a name from the anvil comes back with them */
   private final net.minecraft.core.NonNullList<ItemStack> worn = net.minecraft.core.NonNullList.withSize(3, ItemStack.EMPTY);

   /** the thing as it was put on, or a new one (a dragon saddled before 2.0.9 or by a command) */
   private ItemStack takeOff(int slot, net.minecraft.world.item.Item item) {
      ItemStack kept = this.worn.get(slot);
      this.worn.set(slot, ItemStack.EMPTY);
      return kept.is(item) ? kept : new ItemStack(item);
   }

   private void dropGear(ServerLevel level, boolean armor, boolean bags) {
      int tier = this.armorTier();
      boolean hadBags = this.hasBags();
      if (armor && tier > 0) {
         //#if MC >= 12102
         this.spawnAtLocation(level, this.takeOff(WORN_ARMOR, com.pokato.skywyrms.registry.ModItems.armor(tier)));
         //#else
         this.spawnAtLocation(this.takeOff(WORN_ARMOR, com.pokato.skywyrms.registry.ModItems.armor(tier)));
         //#endif
         tier = 0;
      }

      if (bags && hadBags) {
         //#if MC >= 12102
         this.spawnAtLocation(level, this.takeOff(WORN_BAGS, com.pokato.skywyrms.registry.ModItems.saddlebags()));
         //#else
         this.spawnAtLocation(this.takeOff(WORN_BAGS, com.pokato.skywyrms.registry.ModItems.saddlebags()));
         //#endif
         net.minecraft.world.Containers.dropContents(level, this, this.bags);
         hadBags = false;
      }

      this.setGear(tier, hadBags);
   }

   public boolean isSaddled() {
      return (Boolean)this.entityData.get(DATA_SADDLED);
   }

   public void setSaddled(boolean saddled) {
      this.entityData.set(DATA_SADDLED, saddled);
   }

   public boolean isBreathing() {
      return (Boolean)this.entityData.get(DATA_BREATHING);
   }

   public int getEnergy() {
      return (Integer)this.entityData.get(DATA_ENERGY);
   }

   public boolean isAiFlying() {
      return this.aiFlying;
   }

   public void setAiFlying(boolean aiFlying) {
      this.aiFlying = aiFlying;
   }

   //#if MC >= 12106
   public void addAdditionalSaveData(ValueOutput output) {
      super.addAdditionalSaveData(output);
      output.putBoolean("Saddled", this.isSaddled());
      if (this.isFlying() && this.isVehicle()) {
         output.putBoolean("Flying", true); // 2.0.6: a rider who logs out in the air comes back in the air, not falling
      }
      output.putFloat("Energy", this.energy);
      output.putInt("Shed", this.shedTicks);
      if (this.isHostile()) {
         output.putBoolean("Hostile", true);
      }
      if (this.wandering) {
         output.putBoolean("Wandering", true);
         output.putInt("WanderX", this.wanderHome.getX());
         output.putInt("WanderY", this.wanderHome.getY());
         output.putInt("WanderZ", this.wanderHome.getZ());
         output.putString("WanderDim", this.wanderDim);
      }
      int gear = this.entityData.get(DATA_GEAR);
      if (gear != 0) {
         output.putInt("Gear", gear);
         if (this.hasBags()) {
            net.minecraft.world.ContainerHelper.saveAllItems(output.child("Bags"), this.bags.getItems());
         }
      }
      if (this.worn.stream().anyMatch(stack -> !stack.isEmpty())) {
         net.minecraft.world.ContainerHelper.saveAllItems(output.child("Worn"), this.worn);
      }
      this.genes().save(output);
   //#else
   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putBoolean("Saddled", this.isSaddled());
      if (this.isFlying() && this.isVehicle()) {
         tag.putBoolean("Flying", true); // 2.0.6: a rider who logs out in the air comes back in the air, not falling
      }
      tag.putFloat("Energy", this.energy);
      tag.putInt("Shed", this.shedTicks);
      if (this.isHostile()) {
         tag.putBoolean("Hostile", true);
      }
      if (this.wandering) {
         tag.putBoolean("Wandering", true);
         tag.putInt("WanderX", this.wanderHome.getX());
         tag.putInt("WanderY", this.wanderHome.getY());
         tag.putInt("WanderZ", this.wanderHome.getZ());
         tag.putString("WanderDim", this.wanderDim);
      }
      int gear = this.entityData.get(DATA_GEAR);
      if (gear != 0) {
         tag.putInt("Gear", gear);
         if (this.hasBags()) {
            CompoundTag bagTag = new CompoundTag();
            //#if MC >= 12005
            net.minecraft.world.ContainerHelper.saveAllItems(bagTag, this.bags.getItems(), this.registryAccess());
            //#else
            // (before 1.20.2 a container does not hand out its list)
            net.minecraft.core.NonNullList<ItemStack> held = net.minecraft.core.NonNullList.withSize(this.bags.getContainerSize(), ItemStack.EMPTY);
            for (int i = 0; i < held.size(); i++) {
               held.set(i, this.bags.getItem(i));
            }
            net.minecraft.world.ContainerHelper.saveAllItems(bagTag, held);
            //#endif
            tag.put("Bags", bagTag);
         }
      }
      if (this.worn.stream().anyMatch(stack -> !stack.isEmpty())) {
         CompoundTag wornTag = new CompoundTag();
         //#if MC >= 12005
         net.minecraft.world.ContainerHelper.saveAllItems(wornTag, this.worn, this.registryAccess());
         //#else
         net.minecraft.world.ContainerHelper.saveAllItems(wornTag, this.worn);
         //#endif
         tag.put("Worn", wornTag);
      }
      tag.put("Genes", this.genes().toTag());
   //#endif
      if (this.isBaby() && this.growTicksTotal > 0) {
         //#if MC >= 12106
         output.putInt("GrowTicks", this.growTicksTotal);
         //#else
         tag.putInt("GrowTicks", this.growTicksTotal);
         //#endif
      }
   }

   //#if MC >= 12106
   public void readAdditionalSaveData(ValueInput input) {
      super.readAdditionalSaveData(input);
      this.setSaddled(input.getBooleanOr("Saddled", false));
      this.hostile = input.getBooleanOr("Hostile", false);
      this.wandering = input.getBooleanOr("Wandering", false);
      this.wanderHome = new BlockPos(input.getIntOr("WanderX", 0), input.getIntOr("WanderY", 0), input.getIntOr("WanderZ", 0));
      this.wanderDim = input.getStringOr("WanderDim", "");
      if (input.getBooleanOr("Flying", false)) {
         this.setFlying(true);
      }
      this.energy = Mth.clamp(input.getFloatOr("Energy", 100.0F), 0.0F, 100.0F);
      this.shedTicks = input.getIntOr("Shed", 0);
      int gear = input.getIntOr("Gear", 0);
      this.bags.clearContent();
      if ((gear & 8) != 0) {
         net.minecraft.world.ContainerHelper.loadAllItems(input.childOrEmpty("Bags"), this.bags.getItems());
      }
      this.worn.clear();
      net.minecraft.world.ContainerHelper.loadAllItems(input.childOrEmpty("Worn"), this.worn);
      this.entityData.set(DATA_GEAR, gear);
   //#else
   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      //#if MC < 12100
      this.leadSaved = tag.contains("Leash") || tag.contains("leash"); // (the second one since 1.20.5)
      //#endif
      this.setSaddled(Nbt.getBoolean(tag, "Saddled", false));
      this.hostile = Nbt.getBoolean(tag, "Hostile", false);
      this.wandering = Nbt.getBoolean(tag, "Wandering", false);
      this.wanderHome = new BlockPos(Nbt.getInt(tag, "WanderX", 0), Nbt.getInt(tag, "WanderY", 0), Nbt.getInt(tag, "WanderZ", 0));
      this.wanderDim = Nbt.getString(tag, "WanderDim", "");
      if (Nbt.getBoolean(tag, "Flying", false)) {
         this.setFlying(true);
      }
      this.energy = Mth.clamp(Nbt.getFloat(tag, "Energy", 100.0F), 0.0F, 100.0F);
      this.shedTicks = Nbt.getInt(tag, "Shed", 0);
      int gear = Nbt.getInt(tag, "Gear", 0);
      this.bags.clearContent();
      if ((gear & 8) != 0 && tag.contains("Bags")) {
         //#if MC >= 12105
         net.minecraft.world.ContainerHelper.loadAllItems(tag.getCompoundOrEmpty("Bags"), this.bags.getItems(), this.registryAccess());
         //#elif MC >= 12005
         net.minecraft.world.ContainerHelper.loadAllItems(tag.getCompound("Bags"), this.bags.getItems(), this.registryAccess());
         //#else
         net.minecraft.core.NonNullList<ItemStack> held = net.minecraft.core.NonNullList.withSize(this.bags.getContainerSize(), ItemStack.EMPTY);
         net.minecraft.world.ContainerHelper.loadAllItems(tag.getCompound("Bags"), held);
         for (int i = 0; i < held.size(); i++) {
            this.bags.setItem(i, held.get(i));
         }
         //#endif
      }
      this.worn.clear();
      if (tag.contains("Worn")) {
         //#if MC >= 12105
         net.minecraft.world.ContainerHelper.loadAllItems(tag.getCompoundOrEmpty("Worn"), this.worn, this.registryAccess());
         //#elif MC >= 12005
         net.minecraft.world.ContainerHelper.loadAllItems(tag.getCompound("Worn"), this.worn, this.registryAccess());
         //#else
         net.minecraft.world.ContainerHelper.loadAllItems(tag.getCompound("Worn"), this.worn);
         //#endif
      }
      this.entityData.set(DATA_GEAR, gear);
   //#endif
      this.entityData.set(DATA_ENERGY, Math.round(this.energy));
      //#if MC >= 12106
      DragonGenes loaded = DragonGenes.load(input, this.kind);
      //#else
      DragonGenes loaded = DragonGenes.loadTag(tag, this.kind);
      //#endif
      if (loaded != null) {
         this.setGenes(loaded, false);
      } else if (this.genes != null) {
         this.applyGeneStats(false);
      }

      //#if MC >= 12106
      this.growTicksTotal = input.getIntOr("GrowTicks", 0);
      //#else
      this.growTicksTotal = Nbt.getInt(tag, "GrowTicks", 0);
      //#endif
      if (this.isBaby()) {
         this.updateGrowth();
      }
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(0, new FloatGoal(this));
      this.goalSelector.addGoal(1, new com.pokato.skywyrms.entity.ai.DragonSitGoal(this)); // steps aside while in love (1.2.5)
      this.goalSelector.addGoal(2, new DragonBreedGoal(this));
      this.goalSelector.addGoal(2, new AbilityAttackGoal(this));
      this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.25, true));
      this.goalSelector.addGoal(4, new DragonFollowGoal(this));
      this.goalSelector.addGoal(5, new WanderFlightGoal(this));
      this.goalSelector.addGoal(6, new com.pokato.skywyrms.entity.ai.DragonStrollGoal(this, 0.8));
      this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 12.0F));
      this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
      this.targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
      this.targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
      this.targetSelector.addGoal(3, new HurtByTargetGoal(this, new Class[0]) {
         public boolean canUse() {
            return DragonEntity.this.comingAway <= 0 && super.canUse();
         }
      });
      this.targetSelector.addGoal(4, new com.pokato.skywyrms.entity.ai.HostileTargetGoal(this));
   }

   public boolean isFood(ItemStack stack) {
      ModConfig c = ModConfig.get();
      return !c.foodItems.isEmpty() ? configMatch(c.foodItems, stack) : this.isDefaultFood(stack);
   }

   /** meat (and fish for the Tide Wyrm): the built-in food, taming and healing item */
   private boolean isDefaultFood(ItemStack stack) {
      //#if MC >= 12005
      return stack.is(ItemTags.MEAT) || this.kind == DragonKind.TIDE && stack.is(ItemTags.FISHES);
      //#else
      FoodProperties food = stack.getItem().getFoodProperties();
      return food != null && food.isMeat() || this.kind == DragonKind.TIDE && stack.is(ItemTags.FISHES);
      //#endif
   }

   public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob otherParent) {
      return null;
   }

   public boolean fireImmune() {
      return this.kind == null ? super.fireImmune() : this.hasElement(DragonKind.EMBER);
   }

   public boolean canFreeze() {
      return !this.hasElement(DragonKind.FROST) && super.canFreeze();
   }

   //#if MC >= 12106
   public boolean canBreatheUnderwater() {
      return this.hasElement(DragonKind.TIDE);
   //#else
   protected int decreaseAirSupply(int air) {
      return this.hasElement(DragonKind.TIDE) ? air : super.decreaseAirSupply(air);
   //#endif
   }

   //#if MC >= 260400
   // 26.4: canBeAffected is final, the game's immunities are tags of the entity type - and a hybrid's elements are its
   // own, not its type's. So what the dragon cannot have is turned away where an effect comes in.
   public boolean addEffect(MobEffectInstance effect, net.minecraft.world.entity.Entity source) {
      return !this.immuneTo(effect) && super.addEffect(effect, source);
   }

   public void forceAddEffect(MobEffectInstance effect, net.minecraft.world.entity.Entity source) {
      if (!this.immuneTo(effect)) {
         super.forceAddEffect(effect, source);
      }
   }

   private boolean immuneTo(MobEffectInstance effect) {
      return this.hasElement(DragonKind.GALE) && (effect.is(MobEffects.SLOWNESS) || effect.is(MobEffects.LEVITATION))
         || this.hasElement(DragonKind.THORN) && effect.is(MobEffects.POISON)
         || this.hasElement(DragonKind.VOID) && (effect.is(MobEffects.LEVITATION) || effect.is(MobEffects.WEAKNESS));
   }
   //#else
   public boolean canBeAffected(MobEffectInstance effect) {
      //#if MC >= 12105
      if (this.hasElement(DragonKind.GALE) && (effect.is(MobEffects.SLOWNESS) || effect.is(MobEffects.LEVITATION))) {
         return false;
      }
      //#elif MC >= 12005
      if (this.hasElement(DragonKind.GALE) && (effect.is(MobEffects.MOVEMENT_SLOWDOWN) || effect.is(MobEffects.LEVITATION))) {
         return false;
      }
      //#else
      if (this.hasElement(DragonKind.GALE) && (effect.getEffect() == MobEffects.MOVEMENT_SLOWDOWN || effect.getEffect() == MobEffects.LEVITATION)) {
         return false;
      }
      //#endif
      //#if MC >= 12005
      if (this.hasElement(DragonKind.THORN) && effect.is(MobEffects.POISON)) {
      //#else
      if (this.hasElement(DragonKind.THORN) && effect.getEffect() == MobEffects.POISON) {
      //#endif
         return false;
      } else {
         //#if MC >= 12005
         return !this.hasElement(DragonKind.VOID) || !effect.is(MobEffects.LEVITATION) && !effect.is(MobEffects.WEAKNESS) ? super.canBeAffected(effect) : false;
         //#else
         return !this.hasElement(DragonKind.VOID) || effect.getEffect() != MobEffects.LEVITATION && effect.getEffect() != MobEffects.WEAKNESS
            ? super.canBeAffected(effect)
            : false;
         //#endif
      }
   }
   //#endif

   //#if MC >= 12102
   public boolean isInvulnerableTo(ServerLevel level, DamageSource source) {
   //#else
   public boolean isInvulnerableTo(DamageSource source) {
   //#endif
      if (this.hasElement(DragonKind.STORM) && source.is(DamageTypes.LIGHTNING_BOLT)) {
         return true;
      } else if (this.hasElement(DragonKind.STONE) && source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION)) {
         return true;
      } else {
         //#if MC >= 12102
         return this.hasElement(DragonKind.VOID) && source.is(DamageTypes.DRAGON_BREATH) ? true : super.isInvulnerableTo(level, source);
         //#else
         return this.hasElement(DragonKind.VOID) && source.is(DamageTypes.DRAGON_BREATH) ? true : super.isInvulnerableTo(source);
         //#endif
      }
   }

   public boolean canAttack(LivingEntity target) {
      return !this.isBaby() && super.canAttack(target);
   }

   //#if MC < 12004
   /**
    * 2.0.7: Forge 1.20 to 1.20.3 puts a player who rides at the place of what they ride - at the dragon's feet - with
    * every move of it, until the rider's next tick sets them on the seat again. Whatever was aimed between the two went
    * out from there: every shot and every breath of a ridden dragon three to four blocks too low. So the riders are put
    * on their seat before the dragon does anything.
    */
   private void seatRiders() {
      if (!this.level().isClientSide()) {
         for (Entity passenger : this.getPassengers()) {
            this.positionRider(passenger);
         }
      }
   }

   //#endif
   public void tick() {
      //#if MC < 12004
      this.seatRiders();
      //#endif
      super.tick();
      if (!this.isFlying() && this.getControllingPassenger() == null && com.pokato.skywyrms.rig3.Rig3Data.get(this.kind.id()) != null) {
         // 2.0: one heading for the whole dragon. The game lets the body of a standing mob follow its head while the
         // heading stays behind, and snaps the body back the moment it walks - on a client by tens of degrees a tick.
         if (this.level().isClientSide()) {
            this.yBodyRot = this.getYRot();
         } else {
            this.setYRot(this.yBodyRot);
         }
      }

      // the recorder keeps the last minute of every rig 3 dragon near a player (a key saves it, see ClientHooks)
      boolean record = this.level().isClientSide() && com.pokato.skywyrms.rig3.Rig3Data.get(this.kind.id()) != null
         && (com.pokato.skywyrms.anim.AnimRecord.on() || this.level().getNearestPlayer(this, 48.0) != null);
      int recRoar = this.anim.roarTicks;
      int recBite = this.anim.biteTicks;
      int recFlash = this.anim.flashTicks;
      boolean wingBeat = this.anim.tick(this.animSource);
      if (record) {
         com.pokato.skywyrms.anim.AnimRecord.write(this.animSource, recRoar, recBite, recFlash, this.anim.windupAsked, this.anim.idleAsked, this.anim.fly, this.anim.flare, this.anim.pitch,
            this.anim.gait, this.anim.crouch);
      }
      this.anim.windupAsked = false;
      this.anim.idleAsked = 0;
      this.tickTakeoff();
      if (this.level().isClientSide()) {
         if (wingBeat && !this.isSilent()) {
            //#if MC >= 12005
            float size = this.getAgeScale();
            //#else
            float size = this.getScale();
            //#endif
            this.level()
               .playLocalSound(
                  this.getX(),
                  this.getY(),
                  this.getZ(),
                  ModSounds.get("dragon.flap"),
                  this.getSoundSource(),
                  1.3F * size * ModConfig.get().wingSoundVolume,
                  this.flapPitch() * ModConfig.get().wingSoundPitch / Mth.sqrt(size) * (0.92F + this.random.nextFloat() * 0.16F),
                  false
               );
         }

         this.footfallSounds();
         this.groundEffects(wingBeat);
         if (this.isBreathing() && this.isAlive()) {
            DragonAbilities.breathParticles(this);
         }

         if (this.anim.stoop > 0.35F) {
            this.diveTrail();
         }
      } else if (this.level() instanceof ServerLevel level) {
         this.serverTick(level);
      }
   }

   private void serverTick(ServerLevel level) {
      if (this.genes == null) {
         this.setGenes(DragonGenes.pure(this.kind), false);
      }

      if (this.isHostile() && this.tickCount % 40 == 0) {
         level.sendParticles(
            ParticleTypes.ANGRY_VILLAGER, this.getX(), this.getY() + this.getBbHeight() * 0.9, this.getZ(), 2, this.getBbWidth() * 0.3, 0.2, this.getBbWidth() * 0.3, 0.0
         );
      }

      // config allowRiding off: a rider who was already on (e.g. saved riding before the change) gets off once landed.
      // "Landed" is the dragon's own flight state too: while a player steers, onGround on the server comes from the
      // player's client and can stay false on a dragon standing still (seen on Forge 1.21.11 and NeoForge 26.3).
      if (!ModConfig.get().allowRiding && (!this.isFlying() || this.onGround() || this.isInWater()) && this.getFirstPassenger() instanceof Player) {
         this.ejectPassengers();
      }

      if (this.tickCount % 10 == 0) {
         this.updateGrowth();
      }

      if ((this.tickCount + this.getId()) % 20 == 0) {
         this.noteWhereItIs();
      }

      if (this.isBaby() && this.isAlive() && --this.sneezeTimer <= 0) {
         this.sneezeTimer = 300 + this.random.nextInt(500);
         this.broadcastAnim((byte)73);
         this.playSound(ModSounds.voice(this.kind, ModSounds.Voice.BABY), 0.8F, this.getVoicePitch());
      }

      if (this.abilityCooldown > 0) {
         this.abilityCooldown--;
      }

      if (!this.venomPools.isEmpty()) {
         DragonAbilities.tickVenomPools(this, level, this.venomPools);
      }

      for (int i = this.delayedActions.size() - 1; i >= 0; i--) {
         int left = this.delayedTicks.get(i) - 1;
         if (left > 0) {
            this.delayedTicks.set(i, left);
         } else {
            Runnable action = this.delayedActions.remove(i);
            this.delayedTicks.remove(i);
            action.run();
         }
      }

      this.tickBite(level);
      this.tickShed(level);
      LivingEntity rider = this.getControllingPassenger();
      if (this.sneakFliesDown()) {
         // 1.2.8, config sneakFliesDown: high in the air the sneak key does not throw the rider off. A passenger's rideTick() runs right after
         // this tick and dismounts when the player's sneak flag is set, so the flag is taken back here; the rider's own
         // client flies the dragon down instead (ClientHooks).
         for (Entity passenger : this.getPassengers()) {
            if (passenger instanceof Player player && player.isShiftKeyDown()) {
               player.setShiftKeyDown(false);
               //#if MC < 12102
               this.sneakKey.put(player.getUUID(), this.tickCount);
               //#endif
            }
         }
      }

      if (rider == null) {
         this.abilityHeld = false;
         if (!this.aiFlying) {
            boolean airborne = !this.isGrounded() && !this.isInWater() && !this.isPassenger();
            this.airTicks = airborne ? this.airTicks + 1 : 0;
            boolean shouldFly = this.airTicks > 6;
            if (this.isFlying() != shouldFly) {
               this.setFlying(shouldFly);
            }
         }
      } else {
         this.airTicks = 0;
         // 2.0.6: the rider's client and the server each decide "it flies" from the jump key. A tap the server never
         // saw (it reads the key once a tick; a lag spike) left the server with a walking dragon in the air: a walking
         // pose for everybody else, and before 1.21.6 a kick for flying on a server without allow-flight. A ridden
         // dragon that has been off the ground for half a second without falling does fly. (One that walked off a
         // ledge falls three blocks and more in that time, and goes on falling, as before.)
         if (!this.isFlying() && this.takeoffTimer == 0 && !this.onGround() && !this.isInWater()) {
            if (this.riddenAir++ == 0) {
               this.riddenAirY = this.getY();
            }

            if (this.riddenAir >= 10 && this.getY() > this.riddenAirY - 0.5) {
               this.setFlying(true);
               this.riddenAir = 0;
            }
         } else {
            this.riddenAir = 0;
         }
      }

      // 2.0.6: where it last stood safely, and what is under it now (looked at twice a second)
      if (this.tickCount % 10 == 0) {
         if (this.onGround() && !this.isInLava()) {
            this.lastSafe = this.position();
            this.lastSafeDim = this.level().dimension().toString();
         }

         this.safeUnder = !this.isFlying() || this.safeBelow();
      }

      if (this.isBreathing()) {
         boolean wanted = rider != null && this.abilityHeld || this.aiBreathTicks > 0;
         if (this.aiBreathTicks > 0) {
            this.aiBreathTicks--;
         }

         this.energy--;
         this.regenDelay = 25;
         if (wanted && !(this.energy <= 0.0F) && this.isAlive() && !this.isInSittingPose()) {
            DragonAbilities.breathTick(this, level, this.breathTicks++);
         } else {
            this.energy = Math.max(0.0F, this.energy);
            this.stopBreath();
         }
      } else if (this.regenDelay > 0) {
         this.regenDelay--;
      } else if (this.energy < 100.0F) {
         this.energy = Math.min(100.0F, this.energy + (this.isPurebred() ? 0.6875F : 0.55F));
      }

      int shown = Math.round(this.energy);
      if (shown != this.getEnergy()) {
         this.entityData.set(DATA_ENERGY, shown);
      }

      if (this.tickCount % 20 == 0) {
         for (Entity passenger : this.getPassengers()) {
            if (passenger instanceof LivingEntity living) {
               this.applyRiderBoons(living);
            }
         }
      }
   }

   /** 2.1.0: writes down where it is, so the horn finds it wherever that is (DragonRoster): once a second, and just below */
   private void noteWhereItIs() {
      if (this.isTame() && !this.isRemoved() && this.level() instanceof ServerLevel level && level.getServer().isSameThread()) {
         com.pokato.skywyrms.server.DragonRoster.note(level.getServer(), this);
      }
   }

   /**
    * 2.1.0: the game calls this when a creature comes into the loaded part of the world and when it goes out of it - also
    * one a command puts where nobody is: from then on it has no more ticks to say where it is.
    */
   public void updateDynamicGameEventListener(java.util.function.BiConsumer<net.minecraft.world.level.gameevent.DynamicGameEventListener<?>, ServerLevel> change) {
      super.updateDynamicGameEventListener(change);
      this.noteWhereItIs();
   }

   private boolean isGrounded() {
      return this.onGround() ? true : this.isNoAi() && !this.level().noCollision(this, this.getBoundingBox().move(0.0, -0.2, 0.0));
   }

   private void applyRiderBoons(LivingEntity rider) {
      if (this.hasElement(DragonKind.EMBER)) {
         rider.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 70, 0, true, false, true));
      }

      if (this.hasElement(DragonKind.TIDE)) {
         rider.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 70, 0, true, false, true));
      }

      if (this.hasElement(DragonKind.FROST)) {
         rider.setTicksFrozen(0);
      }

      if (this.hasElement(DragonKind.GALE)) {
         rider.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 70, 0, true, false, true));
      }

      if (this.hasElement(DragonKind.STONE)) {
         //#if MC >= 12105
         rider.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 70, 0, true, false, true));
         //#else
         rider.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 70, 0, true, false, true));
         //#endif
      }
   }

   //#if MC >= 12102
   protected void customServerAiStep(ServerLevel level) {
      super.customServerAiStep(level);
   //#else
   protected void customServerAiStep() {
      super.customServerAiStep();
      ServerLevel level = (ServerLevel)this.level();
   //#endif
      if (this.aiAbilityCooldown > 0) {
         this.aiAbilityCooldown--;
      }

      if (this.comingAway > 0 && --this.comingAway == 0) {
         this.setLastHurtByMob(null); // (who hit it on the way is left behind)
      }

      if (this.isVehicle() && this.getControllingPassenger() != null) {
         this.getNavigation().stop();
      }

      this.keepPersonalSpace();
   }

   /** 2.0: true for a tamed dragon that currently comes along with this owner (not sitting, not roaming, not ridden). */
   public boolean isFollower(LivingEntity owner) {
      return owner != null && this.isAlive() && this.isTame() && !this.isOrderedToSit() && !this.isWandering() && !this.isVehicle() && this.getOwner() == owner;
   }

   /** 2.0: how far apart two dragons keep their bodies (centre to centre). */
   public static double personalSpace(DragonEntity a, DragonEntity b) {
      return 0.9 * (a.getBbWidth() + b.getBbWidth()) + 2.5;
   }

   /**
    * 2.0: dragons standing or walking on the ground drift apart instead of standing inside each other (their bodies are
    * far longer than the hitbox, so the vanilla push never separated them). Sitting, ridden, flying and courting dragons stay put.
    */
   private void keepPersonalSpace() {
      if (this.isFlying() || this.isVehicle() || this.isPassenger() || this.isInSittingPose() || this.isInLove() || this.isLeashed() || !this.onGround()) {
         return;
      }

      if (--this.spaceTicks <= 0) {
         this.spaceTicks = 6 + this.getRandom().nextInt(4);
         this.spaceNear = this.level().getEntitiesOfClass(DragonEntity.class, this.getBoundingBox().inflate(8.0, 3.0, 8.0), o -> o != this && !o.isFlying() && !o.isInLove());
      }

      double pushX = 0.0;
      double pushZ = 0.0;

      for (DragonEntity other : this.spaceNear) {
         if (other.isAlive() && !other.isFlying()) {
            double dx = this.getX() - other.getX();
            double dz = this.getZ() - other.getZ();
            double keep = personalSpace(this, other);
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist < keep && Math.abs(this.getY() - other.getY()) < 4.0) {
               if (dist < 0.05) {
                  double angle = (this.getId() * 2.399963) % (Math.PI * 2.0);
                  dx = Math.cos(angle);
                  dz = Math.sin(angle);
                  dist = 1.0;
               }

               double force = 0.02 + 0.08 * (1.0 - dist / keep);
               pushX += dx / dist * force;
               pushZ += dz / dist * force;
            }
         }
      }

      if (pushX != 0.0 || pushZ != 0.0) {
         Vec3 motion = this.getDeltaMovement();
         this.setDeltaMovement(motion.x + pushX, motion.y, motion.z + pushZ);
      }
   }

   public void onAbilityKey(ServerPlayer player, boolean pressed) {
      if (this.getControllingPassenger() == player && this.isAlive()) {
         if (this.kind.ability().held()) {
            this.abilityHeld = pressed;
            if (pressed) {
               this.startBreath();
            } else {
               this.stopBreath();
            }
         } else if (pressed) {
            this.castAbility();
         }
      }
   }

   public boolean startBreath() {
      if (!this.abilityAllowed()) {
         return false;
      } else if (this.isBreathing()) {
         return true;
      } else if (!(this.energy < BREATH_MIN_START) && !this.isInSittingPose()) {
         this.breathTicks = 0;
         this.entityData.set(DATA_BREATHING, true);
         return true;
      } else {
         return false;
      }
   }

   public void stopBreath() {
      if (this.isBreathing()) {
         this.entityData.set(DATA_BREATHING, false);
      }

      this.aiBreathTicks = 0;
   }

   public boolean aiBreath(int ticks) {
      if (this.startBreath()) {
         this.aiBreathTicks = ticks;
         return true;
      } else {
         return false;
      }
   }

   public boolean castAbility() {
      //#if MC < 12004
      this.seatRiders();
      //#endif
      if (!this.abilityAllowed()) {
         return false;
      } else if (this.abilityCooldown <= 0 && this.level() instanceof ServerLevel level) {
         int var3 = DragonAbilities.cost(this.kind.ability());
         if (this.energy < var3) {
            return false;
         } else if (!DragonAbilities.cast(this, level)) {
            return false;
         } else {
            this.energy -= var3;
            this.regenDelay = 25;
            this.abilityCooldown = DragonAbilities.cooldown(this.kind.ability());
            this.broadcastAnim((byte)71);
            return true;
         }
      } else {
         return false;
      }
   }

   public float energy() {
      return this.energy;
   }

   public void setEnergy(float energy) {
      this.energy = Mth.clamp(energy, 0.0F, 100.0F);
      this.regenDelay = 200;
      this.entityData.set(DATA_ENERGY, Math.round(this.energy));
   }

   /** 2.0: runs on the server that many ticks from now (a thrown boulder lands); dropped if the dragon is gone by then. */
   public void runLater(int ticks, Runnable action) {
      this.delayedTicks.add(Math.max(1, ticks));
      this.delayedActions.add(action);
   }

   /** Venom Spit leaves a pool of venom there for a few seconds (DragonAbilities.tickVenomPools). */
   public void addVenomPool(Vec3 at) {
      this.venomPools.add(new double[]{at.x, at.y, at.z, 0.0});
   }

   public boolean abilityReady() {
      return this.abilityCooldown <= 0 && !this.isBreathing();
   }

   public int aiAbilityCooldown() {
      return this.aiAbilityCooldown;
   }

   public void setAiAbilityCooldown(int ticks) {
      this.aiAbilityCooldown = ticks;
   }

   public LivingEntity abilityUser() {
      LivingEntity rider = this.getControllingPassenger();
      return (LivingEntity)(rider != null ? rider : this);
   }

   public DamageSource abilityDamage(ResourceKey<DamageType> type) {
      return new DamageSource(this.level().registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), this, this.abilityUser());
   }

   public boolean canAbilityHit(Entity target) {
      if (target instanceof ArmorStand) {
         // 2.0.6: an armor stand is no creature. A breath over a display of armor set the stands on fire (six hits of
         // fire take a stand apart - the armor on the floor, the stand gone), whatever the config said about blocks.
         return false;
      }

      if (target != this && target.isAlive() && !target.isSpectator() && !this.hasPassenger(target) && !(target instanceof DragonEggEntity)) {
         // 2.0.6: by the owner's id, not by the owner standing there - with the owner offline (or, before 1.21.9, in
         // another dimension) there is no owner to compare with, and a pool of venom or a boulder hit the owner's animals
         UUID mine = ownerUuid(this);
         if (mine != null && (mine.equals(target.getUUID()) || target instanceof net.minecraft.world.entity.OwnableEntity owned && mine.equals(ownerOf(owned)))) {
            return false;
         }

         LivingEntity owner = this.getOwner();
         if (target instanceof Player other) {
            // 2.0.9: the rider answers for it, else the owner. With the owner away nobody does: then a tamed dragon's
            // ability hits no player - a pool of venom left behind poisoned players with PvP off, and team mates
            Player by = this.getControllingPassenger() instanceof Player rider ? rider : owner instanceof Player p ? p : null;
            if (by == null ? mine != null : !by.canHarmPlayer(other)) {
               return false;
            }
         }

         if (owner != null) {
            if (target == owner) {
               return false;
            }

            // 1.2.8: every animal of the owner, also a horse (OwnableEntity), not only wolves, cats and dragons
            if (target instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwner() == owner) {
               return false;
            }

            if (owner instanceof Player ownerPlayer && target instanceof Player other && !ownerPlayer.canHarmPlayer(other)) {
               return false;
            }

            for (Entity passenger : target.getPassengers()) {
               if (passenger == owner) {
                  return false;
               }
            }
         }

         return !this.isAlliedTo(target);
      } else {
         return false;
      }
   }

   public Vec3 mouthPosition() {
      Vec3 mouth = this.rig3Point(1);
      if (mouth != null) {
         return mouth;
      }
      if (this.rig == null) {
         this.rig = new DragonRig(this.kind.geo());
      }

      return this.rig.mouth(this);
   }

   public static Vec3 viewVector(float xRot, float yRot) {
      float pitch = xRot * (float) (Math.PI / 180.0);
      float yaw = -yRot * (float) (Math.PI / 180.0);
      float cosYaw = Mth.cos(yaw);
      float sinYaw = Mth.sin(yaw);
      float cosPitch = Mth.cos(pitch);
      float sinPitch = Mth.sin(pitch);
      return new Vec3(sinYaw * cosPitch, -sinPitch, cosYaw * cosPitch);
   }

   public Vec3 aimPoint(double range) {
      LivingEntity rider = this.getControllingPassenger();
      if (rider != null) {
         Vec3 eye = rider.getEyePosition();
         Vec3 end = eye.add(rider.getLookAngle().scale(range + 6.0));
         BlockHitResult hit = this.level().clip(new ClipContext(eye, end, Block.COLLIDER, Fluid.NONE, rider));
         return hit.getType() == Type.MISS ? end : hit.getLocation();
      } else {
         if (!this.level().isClientSide()) {
            LivingEntity target = this.getTarget();
            if (target != null) {
               return target.getBoundingBox().getCenter();
            }
         }

         Vec3 from = this.position().add(0.0, this.getEyeHeight(), 0.0);
         return from.add(viewVector(this.getXRot(), this.yHeadRot).scale(range + 6.0));
      }
   }

   /**
    * For the game test: the dragon stops turning its head to players and about. Its pictures want it looking ahead; the
    * test used to force the head straight on the client every tick instead, and the recorder (AnimRecord) wrote down a
    * head that jumped between the two. Nor does it stroll off any more: in the first hundred ticks of its life (later
    * the game lets no mob stroll with only a spectator about) a stroll now and then took the path of a walk the test had
    * sent it on.
    */
   public void stopLookingAbout() {
      this.goalSelector.removeAllGoals(goal -> goal instanceof LookAtPlayerGoal || goal instanceof RandomLookAroundGoal
         || goal instanceof com.pokato.skywyrms.entity.ai.DragonStrollGoal);
   }

   public double heightAboveGround(double max) {
      Vec3 from = this.position().add(0.0, 0.1, 0.0);
      BlockHitResult hit = this.level().clip(new ClipContext(from, from.add(0.0, -max - 0.1, 0.0), Block.COLLIDER, Fluid.ANY, this));
      return hit.getType() == Type.MISS ? max : Math.max(0.0, from.y - hit.getLocation().y - 0.1);
   }

   public void teleportWithRider(Vec3 to) {
      this.teleportTo(to.x, to.y, to.z);
      if (this.getControllingPassenger() instanceof ServerPlayer rider) {
         //#if MC >= 12104
         rider.connection.send(ClientboundMoveVehiclePacket.fromEntity(this));
         //#else
         rider.connection.send(new ClientboundMoveVehiclePacket(this));
         //#endif
         rider.connection.teleport(rider.getX(), rider.getY(), rider.getZ(), rider.getYRot(), rider.getXRot());
      }
   }

   public void broadcastAnim(byte event) {
      this.applyAnimEvent(event);
      this.level().broadcastEntityEvent(this, event);
   }

   public void roar() {
      this.broadcastAnim((byte)70);
      if (this.isBaby()) {
         this.playSound(ModSounds.voice(this.kind, ModSounds.Voice.BABY), 1.0F, this.getVoicePitch());
      } else {
         this.playSound(ModSounds.voice(this.kind, ModSounds.Voice.ROAR), 2.5F, this.getVoicePitch());
      }
   }

   /**
    * 2.1.0: the horn put it into the sky: it flies, and its follow goal steers it from here
    * @param ground where it can come down if nobody steers it (not where it last stood: that is far away now), or null
    */
   public void flyIn(Vec3 motion, Vec3 ground) {
      this.lastSafe = ground;
      this.lastSafeDim = this.level().dimension().toString();
      this.setAiFlying(true);
      this.setFlying(true);
      this.setDeltaMovement(motion);
      markMoved(this);
      this.runLater(30, () -> {
         // (its owner was gone before the goal took over: nobody steers it, so it comes down by itself)
         if (this.aiFlying && this.goalSelector.getAvailableGoals().stream().noneMatch(goal -> goal.isRunning() && goal.getGoal() instanceof DragonFollowGoal)) {
            this.setAiFlying(false);
         }
      });
   }

   /** 2.1.0: the horn called it from far away - a roar that is heard from there */
   public void answer() {
      this.broadcastAnim((byte)70);
      this.playSound(ModSounds.voice(this.kind, ModSounds.Voice.ROAR), 6.0F, this.getVoicePitch());
   }

   /** 2.1.0: one bite of the rider a second; it costs no energy (the ability does) */
   public static final int BITE_EVERY = 20;
   /** how far in front of its mouth the jaws still reach, and how far to the side (blocks) */
   private static final double BITE_AHEAD = 2.5;
   private static final double BITE_ASIDE = 1.5;

   /** client: the server lets the rider bite. An older server does not know the key and would take it for the ability's. */
   public boolean offersBite() {
      return this.biteOffered > 0 && this.tickCount - this.biteOffered < 70;
   }

   /** 2.1.0: the rider's attack key (ServerHooks): the dragon bites what is in front of it */
   public void onBiteKey(ServerPlayer player) {
      if (this.getControllingPassenger() != player || !this.isAlive() || !ModConfig.get().dragonBite) {
         return;
      }

      if (this.biteRest > 0) {
         this.biteWanted = this.biteRest <= 6; // (a little early: it follows as soon as it can)
      } else {
         this.startBite();
      }
   }

   private void startBite() {
      this.biteWanted = false;
      if (!this.isBreathing()) { // (with fire in its mouth it does not)
         this.biteRest = BITE_EVERY;
         this.biteTick = 1;
         this.broadcastAnim(EVENT_BITE);
      }
   }

   private void tickBite(ServerLevel level) {
      Vec3 went = Vec3.ZERO;
      if (this.getControllingPassenger() instanceof ServerPlayer rider) {
         Vec3 here = this.position();
         if (this.biteWas != null && this.biteWas.distanceToSqr(here) < 9.0) { // (further than that it did not fly but blink)
            went = here.subtract(this.biteWas);
         }

         this.biteWas = here;
         if (ModConfig.get().dragonBite && (this.tickCount + this.getId()) % 20 == 0) {
            rider.connection.send(new net.minecraft.network.protocol.game.ClientboundEntityEventPacket(this, EVENT_BITE_READY));
         }
      } else {
         this.biteWas = null;
         this.biteWanted = false;
         this.biteTick = 0;
      }

      if (this.biteTick > 0 && ++this.biteTick > com.pokato.skywyrms.rig3.Rig3Animator.BITE_SHUT) {
         int shut = com.pokato.skywyrms.rig3.Rig3Animator.BITE_SHUT;
         if (this.biteTick == shut + 1) {
            Vec3 mouth = this.mouthPosition();
            level.playSound(null, mouth.x, mouth.y, mouth.z, ModSounds.get(ModSounds.BITE), this.getSoundSource(), 1.2F, this.getVoicePitch());
         }

         // (as the jaws shut and two ticks more: something may fly into them)
         LivingEntity prey = this.bitten(level, went);
         if (prey != null) {
            this.biteHurts(level, prey);
         }

         if (prey != null || this.biteTick >= shut + 3) {
            this.biteTick = 0;
         }
      }

      if (this.biteRest > 0 && --this.biteRest == 0 && this.biteWanted) {
         this.startBite();
      }
   }

   /**
    * What the jaws get hold of: what stands in front of the dragon, between its chest and a little past its mouth, on
    * the side the rider looks to (as far as the head can turn), from the ground it stands on up to its mouth and as high
    * as the rider aims. Of several the one under the rider's eyes, else the one nearest to the mouth. `went`: how far it
    * went in the last tick (the rider sees it that much further on).
    */
   private LivingEntity bitten(ServerLevel level, Vec3 went) {
      LivingEntity rider = this.abilityUser();
      float yaw = this.yBodyRot + Mth.clamp(Mth.wrapDegrees(rider.getYRot() - this.yBodyRot), -75.0F, 75.0F);
      Vec3 look = viewVector(Mth.clamp(rider.getXRot(), -60.0F, 60.0F), yaw);
      Vec3 ahead = viewVector(0.0F, yaw);
      Vec3 mouth = this.mouthPosition();
      Vec3 end = mouth.add(look.scale(BITE_AHEAD)).add(went);
      double far = Math.max(mouth.subtract(this.position()).dot(ahead), 0.0) + BITE_AHEAD * Math.max(0.3, look.dot(ahead)) + Math.max(0.0, went.dot(ahead));
      double low = Math.min(this.getY(), Math.min(mouth.y, end.y)) - 0.7;
      double high = Math.max(mouth.y, end.y) + 1.0;
      Vec3 eye = rider.getEyePosition();
      Vec3 sight = eye.add(rider.getLookAngle().scale(far + 8.0));
      Vec3 chest = this.position().add(0.0, this.getBbHeight() * 0.6, 0.0);
      boolean free = level.clip(new ClipContext(chest, mouth, Block.COLLIDER, Fluid.NONE, this)).getType() != Type.BLOCK; // (else its head is in a wall)
      LivingEntity best = null;
      double bestAt = Double.MAX_VALUE;
      for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(far, 4.0, far).minmax(new AABB(mouth, end).inflate(2.0)), this::canAbilityHit)) {
         AABB box = target.getBoundingBox();
         double half = target.getBbWidth() * 0.5;
         double x = target.getX() - this.getX(), z = target.getZ() - this.getZ();
         double along = x * ahead.x + z * ahead.z;
         double aside = Math.abs(x * ahead.z - z * ahead.x);
         if (along - half > far || along + half < this.getBbWidth() * 0.5 - 0.5 || aside - half > BITE_ASIDE || box.minY > high || box.maxY < low) {
            continue;
         }

         Vec3 near = new Vec3(Mth.clamp(mouth.x, box.minX, box.maxX), Mth.clamp(mouth.y, box.minY, box.maxY), Mth.clamp(mouth.z, box.minZ, box.maxZ));
         if ((!free || level.clip(new ClipContext(mouth, near, Block.COLLIDER, Fluid.NONE, this)).getType() == Type.BLOCK)
            && level.clip(new ClipContext(eye, box.getCenter(), Block.COLLIDER, Fluid.NONE, this)).getType() == Type.BLOCK) {
            continue; // (not through a wall)
         }

         double at = near.distanceToSqr(mouth) - (box.inflate(0.3).clip(eye, sight).isPresent() ? 1000.0 : 0.0);
         if (at < bestAt) {
            bestAt = at;
            best = target;
         }
      }

      return best;
   }

   private void biteHurts(ServerLevel level, LivingEntity prey) {
      float amount = (float)this.getAttributeValue(Attributes.ATTACK_DAMAGE);
      //#if MC >= 12102
      boolean hurt = prey.hurtServer(level, this.abilityDamage(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK), amount);
      //#else
      boolean hurt = prey.hurt(this.abilityDamage(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK), amount);
      //#endif
      if (hurt) {
         Vec3 off = new Vec3(prey.getX() - this.getX(), 0.0, prey.getZ() - this.getZ());
         double give = 1.0 - Math.min(1.0, prey.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
         if (off.lengthSqr() > 1.0E-4 && give > 0.0) {
            off = off.normalize().scale(0.12 * give); // (on top of the game's own: far enough to feel it, near enough for the next bite)
            prey.push(off.x, 0.05 * give, off.z);
            markMoved(prey);
         }

         Vec3 at = prey.getBoundingBox().getCenter();
         level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 10, prey.getBbWidth() * 0.3, prey.getBbHeight() * 0.25, prey.getBbWidth() * 0.3, 0.3);
      }
   }

   /**
    * 2.1.0: a tamed, grown dragon sheds a scale now and then (config scaleShedMinutes), so that nobody has to kill one for
    * armor, saddlebags or a horn. It keeps it until it rests on the ground without a rider and somebody is near to find it.
    */
   private void tickShed(ServerLevel level) {
      int every = ModConfig.get().scaleShedTicks();
      if (every <= 0 || !this.isTame() || this.isBaby() || !this.isAlive()) {
         return;
      }

      if (this.shedTicks <= 0 || this.shedTicks > every * 4 / 3 + 1) { // (just tamed or grown, or the config has a shorter time now)
         this.shedTicks = this.nextShed(every);
      }

      if (this.shedTicks > 1) {
         this.shedTicks--;
         this.shedAt = null;
      } else if ((this.tickCount + this.getId()) % 20 == 0) {
         // (it has stood for a second: a dragon that walks, or has only just stopped, does not shake itself)
         boolean stands = this.shedAt != null && this.shedAt.distanceToSqr(this.position()) < 0.01;
         this.shedAt = this.position();
         if (stands && !this.isVehicle() && !this.isFlying() && this.onGround() && !this.isInWater() && !this.isBreathing() && level.getNearestPlayer(this, 24.0) != null) {
            this.shedTicks = this.nextShed(every);
            level.broadcastEntityEvent(this, EVENT_SHED);
            this.runLater(9, () -> this.shed(level));
         }
      }
   }

   private int nextShed(int every) {
      return Math.max(2, every * 2 / 3 + this.random.nextInt(every * 2 / 3 + 1));
   }

   private void shed(ServerLevel level) {
      if (!this.isAlive()) {
         return;
      }

      Vec3 side = viewVector(0.0F, this.yBodyRot + (this.random.nextBoolean() ? 90.0F : -90.0F));
      Vec3 at = this.position().add(side.scale(this.getBbWidth() * 0.5 + 0.3)).add(0.0, this.getBbHeight() * 0.5, 0.0);
      net.minecraft.world.entity.item.ItemEntity scale = new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, new ItemStack(com.pokato.skywyrms.registry.ModItems.scale()));
      if (!level.noCollision(scale)) { // (it stands beside a wall)
         scale.setPos(this.getX(), this.getY() + 0.3, this.getZ());
      }

      scale.setDeltaMovement(side.x * 0.12, 0.16, side.z * 0.12);
      scale.setDefaultPickUpDelay();
      level.addFreshEntity(scale);
      level.playSound(null, at.x, at.y, at.z, ModSounds.get(ModSounds.SHED), this.getSoundSource(), 0.9F, 0.95F + this.random.nextFloat() * 0.2F);
   }

   private boolean applyAnimEvent(byte event) {
      switch (event) {
         case 70:
            this.anim.roarTicks = 32;
            break;
         case 71:
            this.anim.flashTicks = 9;
            break;
         case 72:
            this.anim.biteTicks = DragonAnim.BITE_DURATION;
            break;
         case 73:
            this.anim.roarTicks = 12;
            if (this.level().isClientSide()) {
               this.sneezeParticles();
            }
            break;
         case 74:
            this.anim.startWindup();
            break;
         default:
            return false;
      }

      return true;
   }

   public void handleEntityEvent(byte event) {
      if (event == EVENT_BITE_READY) {
         this.biteOffered = Math.max(1, this.tickCount);
      } else if (event == EVENT_SHED) {
         if (!this.isInSittingPose()) {
            this.anim.playIdle(com.pokato.skywyrms.anim.AnimState.IDLE_SHAKE);
         }
      } else if (!this.applyAnimEvent(event)) {
         super.handleEntityEvent(event);
      }
   }

   public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
      if (target instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwner() == owner) {
         return false;
      } else {
         return target instanceof Player other && owner instanceof Player ownerPlayer && !ownerPlayer.canHarmPlayer(other)
            ? false
            : !(target instanceof ArmorStand);
      }
   }

   /** 1.2.8: a saddled dragon that dies drops its saddle (it was lost before). */
   public void die(DamageSource source) {
      if (this.isSaddled() && this.level() instanceof ServerLevel level) {
         this.setSaddled(false);
         //#if MC >= 12102
         this.spawnAtLocation(level, this.takeOff(WORN_SADDLE, Items.SADDLE));
         //#else
         this.spawnAtLocation(this.takeOff(WORN_SADDLE, Items.SADDLE));
         //#endif
      }

      if (this.level() instanceof ServerLevel gearLevel) {
         this.dropGear(gearLevel, true, true);
      }

      super.die(source);
   }

   /** 2.1.0: a dragon that is dead or taken away is no longer on the list the horn calls from */
   public void remove(Entity.RemovalReason reason) {
      if (reason.shouldDestroy() && this.isTame() && this.level() instanceof ServerLevel level) {
         com.pokato.skywyrms.server.DragonRoster.of(level.getServer()).forget(this.getUUID());
      }

      super.remove(reason);
   }

   //#if MC >= 12102
   public boolean doHurtTarget(ServerLevel level, Entity target) {
   //#else
   public boolean doHurtTarget(Entity target) {
   //#endif
      this.broadcastAnim((byte)72);
      //#if MC >= 12102
      return super.doHurtTarget(level, target);
      //#else
      return super.doHurtTarget(target);
      //#endif
   }

   //#if MC >= 12102
   public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
      Entity attacker = source.getEntity();
      if (attacker != null && this.hasPassenger(attacker)) {
         return false;
      } else {
         boolean hurt = super.hurtServer(level, source, amount);
         if (hurt) {
            if (this.isOrderedToSit() && attacker != null) {
               this.setOrderedToSit(false);
   //#else
   public boolean hurt(DamageSource source, float amount) {
      if (this.level() instanceof ServerLevel level) {
         Entity attacker = source.getEntity();
         if (attacker != null && this.hasPassenger(attacker)) {
            return false;
         } else {
            boolean hurt = super.hurt(source, amount);
            if (hurt) {
               if (this.isOrderedToSit() && attacker != null) {
                  this.setOrderedToSit(false);
               }

               if (!this.isTame() && attacker instanceof LivingEntity && this.random.nextInt(4) == 0 && this.anim.roarTicks == 0) {
                  this.roar();
               }
   //#endif
            }

            //#if MC >= 12102
            if (!this.isTame() && attacker instanceof LivingEntity && this.random.nextInt(4) == 0 && this.anim.roarTicks == 0) {
               this.roar();
            }
            //#else
            return hurt;
            //#endif
         }
         //#if MC >= 12102

         return hurt;
         //#else
      } else {
         return super.hurt(source, amount);
         //#endif
      }
   }

   public float basePitch() {
      return switch (this.kind) {
         case EMBER -> 0.85F;
         case FROST -> 1.2F;
         case STORM -> 1.05F;
         case THORN -> 0.72F;
         case VOID -> 0.62F;
         case TIDE -> 0.98F;
         case STONE -> 0.58F;
         case GALE -> 1.28F;
      };
   }

   private float flapPitch() {
      return switch (this.kind) {
         case EMBER, THORN -> 0.85F;
         case FROST, STORM -> 1.1F;
         case VOID -> 0.8F;
         case TIDE -> 1.0F;
         case STONE -> 0.7F;
         case GALE -> 1.2F;
      };
   }

   public float getVoicePitch() {
      float pitch = 1.0F + (this.random.nextFloat() - 0.5F) * 0.1F;
      return this.isBaby() ? pitch * (1.15F - 0.25F * this.growth()) : pitch;
   }

   protected float getSoundVolume() {
      return this.isBaby() ? 0.7F : 1.3F;
   }

   protected SoundEvent getAmbientSound() {
      return this.isInSittingPose() && !this.isBaby() ? null : ModSounds.voice(this.kind, this.isBaby() ? ModSounds.Voice.BABY : ModSounds.Voice.AMBIENT);
   }

   public int getAmbientSoundInterval() {
      return this.isBaby() ? 220 : 340;
   }

   protected SoundEvent getHurtSound(DamageSource source) {
      return ModSounds.voice(this.kind, this.isBaby() ? ModSounds.Voice.BABY : ModSounds.Voice.HURT);
   }

   protected SoundEvent getDeathSound() {
      return ModSounds.voice(this.kind, this.isBaby() ? ModSounds.Voice.BABY : ModSounds.Voice.DEATH);
   }

   /**
    * 2.0.6: the sound of the paws, heard when they are seen to land (DragonAnim.footfalls; on the clients, where the
    * dragon is animated): a walk is four soft steps to a cycle, a trot two beats, a gallop two heavy beats of its own
    * sound (dragon.gallop) - the front pair, then the hind pair. Paws that land within two ticks of one another are
    * one beat.
    */
   private void footfallSounds() {
      int falls = this.anim.footfalls;
      if (falls == 0 || this.isSilent() || this.isInWater() || this.tickCount - this.lastFootfall < 3) {
         return;
      }

      this.lastFootfall = this.tickCount;
      //#if MC >= 12005
      float size = this.getAgeScale();
      //#else
      float size = this.getScale();
      //#endif
      int gait = this.anim.footfallGait;
      boolean hind = (falls & 12) != 0;
      float pitch = (gait == 2 ? (hind ? 0.86F : 0.96F) : gait == 1 ? 0.94F : 1.02F) * (0.95F + this.random.nextFloat() * 0.1F) / Mth.sqrt(size);
      float volume = (gait == 2 ? 0.85F : gait == 1 ? 0.58F : 0.42F) * size * size;
      this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), ModSounds.get(gait == 2 ? "dragon.gallop" : "dragon.step"), this.getSoundSource(), volume, pitch, false);
      BlockState state = this.groundState();
      if (state != null && !state.isAir()) {
         float soft = (gait == 2 ? 0.5F : gait == 1 ? 0.4F : 0.3F) * size;
         //#if MC >= 260400
         BlockSoundSet ground = state.getSounds(this.level());
         ground.stepSound().ifPresent(step -> this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), step.value(), this.getSoundSource(), ground.volume() * soft, ground.pitch() * 0.62F * pitch, false));
         //#else
         SoundType ground = state.getSoundType();
         this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), ground.getStepSound(), this.getSoundSource(), ground.getVolume() * soft, ground.getPitch() * 0.62F * pitch, false);
         //#endif
         this.stepDust(state, size);
      }
   }

   private int lastFootfall;

   protected void playStepSound(BlockPos pos, BlockState state) {
      if (com.pokato.skywyrms.rig3.Rig3Data.get(this.kind.id()) != null) {
         return; // 2.0.6: the steps are heard as the paws land (footfallSounds), not every 1.67 blocks
      }

      //#if MC >= 12005
      float size = this.getAgeScale();
      //#else
      float size = this.getScale();
      //#endif
      float pitch = (0.9F + this.random.nextFloat() * 0.2F) / Mth.sqrt(size);
      this.playSound(ModSounds.get("dragon.step"), 0.55F * size * size, pitch);
      if (!state.isAir()) {
         //#if MC >= 260400
         // (26.4: a block's sounds are a set of data, the step sound may be missing)
         BlockSoundSet ground = state.getSounds(this.level());
         ground.stepSound().ifPresent(step -> this.playSound(step, ground.volume() * 0.4F * size, ground.pitch() * 0.62F * pitch));
         //#else
         SoundType ground = state.getSoundType();
         this.playSound(ground.getStepSound(), ground.getVolume() * 0.4F * size, ground.getPitch() * 0.62F * pitch);
         //#endif
         this.stepDust(state, size);
      }
   }

   /** 2.0: every footstep kicks up a little of the ground */
   private void stepDust(BlockState state, float size) {
      if (state.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL) {
         return;
      }

      ParticleOptions chips = new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, state);
      double spread = this.getBbWidth() * 0.3;
      int count = Math.max(2, Math.round(5.0F * size));
      if (this.level() instanceof ServerLevel level) {
         level.sendParticles(chips, this.getX(), this.getY() + 0.1, this.getZ(), count, spread, 0.05, spread, 0.04);
         level.sendParticles(ModParticles.dust(), this.getX(), this.getY() + 0.15, this.getZ(), 1, spread, 0.05, spread, 0.01);
      } else {
         for (int i = 0; i < count; i++) {
            this.level()
               .addParticle(
                  chips,
                  this.getX() + (this.random.nextDouble() - 0.5) * 2.0 * spread,
                  this.getY() + 0.1,
                  this.getZ() + (this.random.nextDouble() - 0.5) * 2.0 * spread,
                  0.0,
                  0.05,
                  0.0
               );
         }
      }
   }

   private void sneezeParticles() {
      Vec3 look = viewVector(0.0F, this.yHeadRot);
      double reach = this.getBbWidth() * 0.55;
      Vec3 nose = this.position().add(look.x * reach, this.getBbHeight() * 0.75, look.z * reach);
      ParticleOptions puff = elementParticle(this.kind);
      ParticleOptions extra = elementParticle(this.blood());

      for (int i = 0; i < 8; i++) {
         Vec3 v = look.scale(0.08 + this.random.nextDouble() * 0.08)
            .add((this.random.nextDouble() - 0.5) * 0.06, this.random.nextDouble() * 0.05, (this.random.nextDouble() - 0.5) * 0.06);
         ParticleOptions p = i % 3 == 2 ? extra : puff;
         this.level().addParticle(p, nose.x, nose.y, nose.z, v.x, v.y, v.z);
      }

      this.level().addParticle(ParticleTypes.POOF, nose.x, nose.y, nose.z, look.x * 0.05, 0.02, look.z * 0.05);
   }

   public static ParticleOptions elementParticle(DragonKind element) {
      return switch (element) {
         case EMBER -> ParticleTypes.FLAME;
         case FROST -> ParticleTypes.SNOWFLAKE;
         case STORM -> ParticleTypes.ELECTRIC_SPARK;
         case THORN -> ParticleTypes.SPORE_BLOSSOM_AIR;
         case VOID -> ParticleTypes.REVERSE_PORTAL;
         case TIDE -> ParticleTypes.BUBBLE_POP;
         case STONE -> ParticleTypes.ASH;
         case GALE -> ParticleTypes.CLOUD;
      };
   }

   public InteractionResult mobInteract(Player player, InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      boolean client = this.level().isClientSide();
      if (stack.is(Items.BOOK)) {
         if (!client && player instanceof ServerPlayer serverPlayer) {
            DragonInfo.send(serverPlayer, this);
         }

         return InteractionResult.SUCCESS;
      } else if (!this.isTame()) {
         if (this.isTameItem(stack) && !this.isBaby()) {
            if (!client) {
               if (this.isHostile() && !ModConfig.get().hostileTamable) {
                  this.level().broadcastEntityEvent(this, (byte)6);
                  message(player, Component.translatable("message.skywyrms.hostile_untamable", new Object[]{this.getDisplayName()}));
                  return InteractionResult.SUCCESS;
               }

               // a dragon you hit takes no food from you while it is angry at you; a hostile one goes for every player
               // near it, so that alone does not stop it from being tamed (1.2.9)
               if (this.getTarget() == player && (!this.isHostile() || this.getLastHurtByMob() == player)) {
                  this.level().broadcastEntityEvent(this, (byte)6);
                  return InteractionResult.SUCCESS;
               }

               //#if MC >= 12005
               stack.consume(1, player);
               //#endif
               //#if MC >= 12102
               this.playSound((SoundEvent)SoundEvents.GENERIC_EAT.value(), 1.0F, this.basePitch());
               //#elif MC < 12005
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               //#if MC < 12102
               this.playSound(SoundEvents.GENERIC_EAT, 1.0F, this.basePitch());
               //#endif
               if (this.random.nextFloat() < ModConfig.get().tameChance) {
                  this.tame(player);
                  this.hostile = false;
                  this.getNavigation().stop();
                  this.setTarget(null);
                  this.setOrderedToSit(false);
                  this.setHealth(this.getMaxHealth());
                  this.level().broadcastEntityEvent(this, (byte)7);
                  this.roar();
               } else {
                  this.level().broadcastEntityEvent(this, (byte)6);
               }
            }

            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.PASS;
         }
      } else if (!this.isOwnedBy(player)) {
         return InteractionResult.PASS;
      } else if ((stack.is(com.pokato.skywyrms.registry.ModItems.horn()) || hand == InteractionHand.OFF_HAND && player.getMainHandItem().is(com.pokato.skywyrms.registry.ModItems.horn()))
         && (player.isSecondaryUseActive() || this.isBaby() || !this.isSaddled())) {
         // 2.1.0: then the horn is blown (a click on a saddled dragon mounts it, also with the horn in the hand). While the
         // horn still rests the game goes on to the other hand: the empty hand would give this one dragon an order of its own.
         return InteractionResult.PASS;
      } else if (isLoveFood(stack)) {
         if (!client) {
            if (this.isBaby()) {
               message(player, Component.translatable("message.skywyrms.too_young_to_breed", new Object[]{this.getDisplayName()}));
            } else if (this.getAge() > 0) {
               message(
                  player,
                  Component.translatable("message.skywyrms.breeding_rest", new Object[]{this.getDisplayName(), Math.max(1, (this.getAge() + 1199) / 1200)})
               );
            } else if (this.isInLove()) {
               message(player, Component.translatable("message.skywyrms.already_in_love", new Object[]{this.getDisplayName()}));
            } else {
               //#if MC >= 12005
               stack.consume(1, player);
               //#endif
               //#if MC >= 12102
               this.playSound((SoundEvent)SoundEvents.GENERIC_EAT.value(), 1.0F, this.basePitch());
               //#elif MC < 12005
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               //#if MC < 12102
               this.playSound(SoundEvents.GENERIC_EAT, 1.0F, this.basePitch());
               //#endif
               this.heal(10.0F);
               this.setInLove(player);
               this.setInLoveTime(1200);
               message(player, Component.translatable("message.skywyrms.in_love", new Object[]{this.getDisplayName()}));
            }
         }

         return InteractionResult.SUCCESS;
      } else if (this.isFood(stack)) {
         if (this.isBaby()) {
            if (!client && this.level() instanceof ServerLevel level) {
               //#if MC >= 12005
               stack.consume(1, player);
               //#else
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               this.ageUp(AgeableMob.getSpeedUpSecondsWhenFeeding(-this.getAge()), false);
               this.updateGrowth();
               this.heal(6.0F);
               //#if MC >= 12102
               this.playSound((SoundEvent)SoundEvents.GENERIC_EAT.value(), 0.8F, 1.5F);
               //#else
               this.playSound(SoundEvents.GENERIC_EAT, 0.8F, 1.5F);
               //#endif
               level.sendParticles(
                  ParticleTypes.HAPPY_VILLAGER,
                  this.getX(),
                  this.getY() + this.getBbHeight() * 0.8,
                  this.getZ(),
                  7,
                  this.getBbWidth() * 0.4,
                  0.3,
                  this.getBbWidth() * 0.4,
                  0.0
               );
               message(player, Component.translatable("message.skywyrms.growing", new Object[]{this.getDisplayName(), Math.round(this.growth() * 100.0F)}));
            }

            return InteractionResult.SUCCESS;
         } else if (this.getHealth() < this.getMaxHealth()) {
            if (!client) {
               //#if MC >= 12005
               stack.consume(1, player);
               //#else
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               this.heal(12.0F);
               //#if MC >= 12102
               this.playSound((SoundEvent)SoundEvents.GENERIC_EAT.value(), 1.0F, this.basePitch());
               //#else
               this.playSound(SoundEvents.GENERIC_EAT, 1.0F, this.basePitch());
               //#endif
               this.level().broadcastEntityEvent(this, (byte)7);
            }

            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.PASS;
         }
      } else if (!this.isSaddled() && stack.is(Items.SADDLE)) {
         if (!client) {
            if (this.isBaby()) {
               message(player, Component.translatable("message.skywyrms.too_young_to_ride", new Object[]{this.getDisplayName()}));
            } else if (!ModConfig.get().allowSaddles) {
               message(player, Component.translatable("message.skywyrms.saddles_disabled"));
            } else {
               this.worn.set(WORN_SADDLE, stack.copyWithCount(1));
               //#if MC >= 12005
               stack.consume(1, player);
               //#else
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               this.setSaddled(true);
               //#if MC >= 12105
               this.playSound((SoundEvent)SoundEvents.HORSE_SADDLE.value(), 1.0F, 0.8F);
               //#else
               this.playSound(SoundEvents.HORSE_SADDLE, 1.0F, 0.8F);
               //#endif
            }
         }

         return InteractionResult.SUCCESS;
      } else if (stack.getItem() instanceof com.pokato.skywyrms.item.DragonArmorItem armorItem) {
         if (!client && this.level() instanceof ServerLevel level) {
            if (this.isBaby()) {
               message(player, Component.translatable("message.skywyrms.too_young_for_gear", new Object[]{this.getDisplayName()}));
            } else {
               int tier = armorItem.tier;
               ItemStack put = stack.copyWithCount(1);
               //#if MC >= 12005
               stack.consume(1, player);
               //#else
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               this.dropGear(level, true, false);
               this.setGear(tier, this.hasBags());
               this.worn.set(WORN_ARMOR, put);
               //#if MC >= 12005
               this.playSound((SoundEvent)SoundEvents.ARMOR_EQUIP_IRON.value(), 1.0F, 0.8F);
               //#else
               this.playSound(SoundEvents.ARMOR_EQUIP_IRON, 1.0F, 0.8F);
               //#endif
            }
         }

         return InteractionResult.SUCCESS;
      } else if (!this.hasBags() && stack.is(com.pokato.skywyrms.registry.ModItems.saddlebags())) {
         if (!client) {
            if (this.isBaby()) {
               message(player, Component.translatable("message.skywyrms.too_young_for_gear", new Object[]{this.getDisplayName()}));
            } else if (!this.isSaddled()) {
               message(player, Component.translatable("message.skywyrms.bags_need_saddle", new Object[]{this.getDisplayName()}));
            } else {
               this.worn.set(WORN_BAGS, stack.copyWithCount(1));
               //#if MC >= 12005
               stack.consume(1, player);
               //#else
               if (!player.getAbilities().instabuild) {
                  stack.shrink(1);
               }

               //#endif
               this.setGear(this.armorTier(), true);
               //#if MC >= 12005
               this.playSound((SoundEvent)SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1.0F, 0.8F);
               //#else
               this.playSound(SoundEvents.ARMOR_EQUIP_LEATHER, 1.0F, 0.8F);
               //#endif
               message(player, Component.translatable("message.skywyrms.bags_on", new Object[]{Component.keybind("key.skywyrms.bags")}));
            }
         }

         return InteractionResult.SUCCESS;
      } else if ((this.isSaddled() || this.armorTier() > 0) && stack.is(Items.SHEARS) && !this.isVehicle()) {
         if (!client && this.level() instanceof ServerLevel level) {
            // 2.0: shears take off the armor first, then the saddlebags, then the saddle
            if (this.armorTier() > 0) {
               this.dropGear(level, true, false);
            } else if (this.hasBags()) {
               this.dropGear(level, false, true);
            } else {
               this.setSaddled(false);
               //#if MC >= 12102
               this.spawnAtLocation(level, this.takeOff(WORN_SADDLE, Items.SADDLE));
               //#else
               this.spawnAtLocation(this.takeOff(WORN_SADDLE, Items.SADDLE));
               //#endif
            }

            this.playSound(SoundEvents.SHEEP_SHEAR, 1.0F, 1.0F);
         }

         return InteractionResult.SUCCESS;
      } else if (player.isSecondaryUseActive()) {
         if (!client) {
            // 1.3.0: follow -> stay -> roam -> follow
            int next = nextOrder(this.order());
            this.giveOrder(next);
            String key = next == STAY ? "message.skywyrms.staying" : next == ROAM ? "message.skywyrms.wandering" : "message.skywyrms.following";
            message(player, Component.translatable(key, new Object[]{this.getDisplayName()}));
         }

         return InteractionResult.SUCCESS;
      } else if (this.isBaby()) {
         if (!client) {
            message(player, Component.translatable("message.skywyrms.too_young_to_ride", new Object[]{this.getDisplayName()}));
         }

         return InteractionResult.SUCCESS;
      } else if (this.isSaddled()) {
         if (!client && !this.isVehicle()) {
            if (!ModConfig.get().allowRiding) {
               message(player, Component.translatable("message.skywyrms.riding_disabled"));
            } else {
               this.setOrderedToSit(false);
               this.setInSittingPose(false);
               this.setWandering(false);
               player.startRiding(this);
            }
         }

         return InteractionResult.SUCCESS;
      } else {
         if (!client) {
            message(player, Component.translatable("message.skywyrms.needs_saddle", new Object[]{this.getDisplayName()}));
         }

         return InteractionResult.SUCCESS;
      }
   }

   /** what its owner told a tamed dragon to do (a sneaking click, or 2.1.0 the horn) */
   public static final int FOLLOW = 0;
   public static final int STAY = 1;
   public static final int ROAM = 2;

   public int order() {
      return this.isOrderedToSit() ? STAY : this.wandering ? ROAM : FOLLOW;
   }

   /** follow, stay, roam, and again */
   public static int nextOrder(int order) {
      return (order + 1) % 3;
   }

   public void giveOrder(int order) {
      this.setOrderedToSit(order == STAY);
      if (order != STAY) {
         // (its sit goal does this when it ends - but one the horn takes out of an unloaded chunk was loaded sitting and
         // is on its way before that goal ever began)
         this.setInSittingPose(false);
      }

      this.setWandering(order == ROAM);
      this.jumping = false;
      this.getNavigation().stop();
      // the fight is over: the goal that hit back would name the same enemy again on its next turn
      this.setTarget(null);
      this.setLastHurtByMob(null);
      this.targetSelector.getAvailableGoals().forEach(goal -> goal.stop());
   }

   /** 2.1.0: the horn calls it from where it is: until it is well on its way it does not turn back on whoever still hits it (it does help its owner) */
   public void comeAway() {
      this.giveOrder(FOLLOW);
      this.comingAway = 100;
   }

   /** Is it tied up? Also in the first moment after its part of the world was loaded, when the game has yet to put the lead back on. */
   public boolean isTied() {
      //#if MC >= 12100
      return this.mayBeLeashed();
      //#else
      return this.isLeashed() || this.leadSaved && this.tickCount == 0;
      //#endif
   }

   /** A wild dragon that attacks players (config hostileChance). Taming it ends that. */
   public boolean isHostile() {
      return this.hostile && !this.isTame();
   }

   public void setHostile(boolean hostile) {
      this.hostile = hostile;
   }

   /** 1.3.0: a tamed dragon told to roam walks and flies around {@link #wanderHome()} (config wanderRadius) instead of following. */
   public boolean isWandering() {
      return this.wandering && this.isTame() && !this.isOrderedToSit();
   }

   public BlockPos wanderHome() {
      // 2.0.6: the home is a place in one dimension. A roaming dragon that came through a portal had the numbers of
      // the other dimension for its home and marched off towards them: its home is now where it came out.
      String here = this.level().dimension().toString();
      if (this.wanderDim.isEmpty()) {
         this.wanderDim = here;
      } else if (!this.wanderDim.equals(here)) {
         this.wanderDim = here;
         this.wanderHome = this.blockPosition();
      }

      return this.wanderHome;
   }

   /** Roaming starts around the spot where the dragon is now. */
   public void setWandering(boolean wandering) {
      this.wandering = wandering;
      if (wandering) {
         this.wanderHome = this.blockPosition();
         this.wanderDim = this.level().dimension().toString();
      }
   }

   /** 1.2.9, config allowRiding: no player can get on (the /ride command still can, it forces it). */
   protected boolean canAddPassenger(Entity passenger) {
      return (ModConfig.get().allowRiding || !(passenger instanceof Player)) && super.canAddPassenger(passenger);
   }

   /**
    * 1.2.9, config wildDespawn: a wild dragon despawns like other mobs when no player is near (vanilla Mob.checkDespawn:
    * at once beyond 128 blocks for a creature, now and then beyond 32). Animal says never, and that stays the default.
    */
   public boolean removeWhenFarAway(double distanceSquared) {
      return ModConfig.get().wildDespawn && !this.isTame() && !this.isBaby() && !this.hasCustomName() && !this.isLeashed() && !this.isVehicle() && !this.isInLove();
   }

   public static void message(Player player, Component message) {
      //#if MC >= 260100
      player.sendOverlayMessage(message);
      //#else
      player.displayClientMessage(message, true);
      //#endif
   }

   public LivingEntity getControllingPassenger() {
      // only a player in the saddle steers a dragon. (The game would let any mob that sits on it steer, as a zombie
      // steers a chicken: put there with /ride, a mob switched the dragon's own walking off.)
      return this.isSaddled() && !this.isBaby() && this.getFirstPassenger() instanceof Player player ? player : null;
   }

   //#if MC >= 12106
   public boolean isFlyingVehicle() {
      return true;
   //#else
   public boolean isNoGravity() {
      return super.isNoGravity() || this.isFlying() && this.getControllingPassenger() != null;
   //#endif
   }

   //#if MC < 12102
   public void setRiderInput(boolean jump, boolean sprint) {
      this.riderJump = jump;
      this.riderSprint = sprint;
   }

   //#endif
   private static boolean isAscending(Player rider) {
      //#if MC >= 12106
      return rider instanceof ServerPlayer serverPlayer ? serverPlayer.getLastClientInput().jump() : rider.isJumping();
      //#elif MC >= 12102 && MC < 12106
      return rider instanceof ServerPlayer serverPlayer ? serverPlayer.getLastClientInput().jump() : rider.isLocalPlayer() && ascendKeyDown;
      //#else
      return rider instanceof ServerPlayer serverPlayer
         ? serverPlayer.getVehicle() instanceof DragonEntity dragon && dragon.riderJump
         : rider.isLocalPlayer() && ascendKeyDown;
      //#endif
   }

   public static boolean isSprintHeld(Player rider) {
      //#if MC >= 12102
      return rider instanceof ServerPlayer serverPlayer ? serverPlayer.getLastClientInput().sprint() : rider.isLocalPlayer() && sprintKeyDown;
      //#else
      return rider instanceof ServerPlayer serverPlayer
         ? serverPlayer.getVehicle() instanceof DragonEntity dragon && dragon.riderSprint
         : rider.isLocalPlayer() && sprintKeyDown;
      //#endif
   }

   public float flightTopSpeed() {
      return (float)(this.getAttributeValue(Attributes.FLYING_SPEED) * 0.1 / 0.09);
   }

   protected void tickRidden(Player rider, Vec3 input) {
      super.tickRidden(rider, input);
      boolean flying = this.isFlying();
      float turn = flying ? 0.13F : 0.22F;
      float change = Mth.wrapDegrees(rider.getYRot() - this.getYRot()) * turn;
      if (!flying && com.pokato.skywyrms.rig3.Rig3Data.get(this.kind.id()) != null) {
         change = Mth.clamp(change, -6.0F, 6.0F); // 2.0: a walking dragon turns no faster than its paws can step round
      }

      float yaw = this.getYRot() + change;
      this.setRot(yaw, Mth.clamp(rider.getXRot(), -80.0F, 60.0F));
      this.yBodyRot = yaw;
      this.yHeadRot = yaw + Mth.clamp(Mth.wrapDegrees(rider.getYRot() - yaw), -80.0F, 80.0F);
      //#if MC >= 12105
      if (!this.level().isClientSide() || this.canSimulateMovement()) {
      //#else
      if (!this.level().isClientSide() || this.isControlledByLocalInstance()) {
      //#endif
         boolean ascending = isAscending(rider);
         if (!flying && ascending && this.takeoffTimer == 0) {
            boolean standing = this.level().isClientSide() ? this.onGround() && !this.isInWater() : !this.isInWater();
            if (standing) {
               this.beginTakeoff(0.62);
            } else {
               this.leap(0.62);
            }
         } else if (flying) {
            this.flyTicks++;
            if (this.onGround() && !ascending && this.flyTicks > 12) {
               this.setFlying(false);
            }
         }

         this.updateDive(rider);
      }
   }

   private void updateDive(Player rider) {
      if (this.isFlying() && !this.isInWater() && !this.onGround()) {
         float pitch = rider.getXRot();
         float steep = rider.zza > 0.0F ? Mth.clamp((pitch - 25.0F) / 45.0F, 0.0F, 1.0F) : 0.0F;
         float target = 1.0F + 1.4000001F * steep;
         if (this.diveBoost < target) {
            this.diveBoost = Math.min(target, this.diveBoost + 0.016F * (0.5F + steep));
         } else {
            this.diveBoost = Math.max(target, this.diveBoost - (pitch < -10.0F ? 0.03F : 0.012F));
         }
      } else {
         this.diveBoost = 1.0F;
      }
   }

   public float diveBoost() {
      return this.diveBoost;
   }

   public void beginTakeoff(double impulse) {
      if (!this.isFlying() && this.takeoffTimer <= 0) {
         this.takeoffTimer = 6;
         this.takeoffImpulse = impulse;
         if (this.level().isClientSide()) {
            this.anim.startWindup();
         } else {
            this.broadcastAnim((byte)74);
         }
      }
   }

   public boolean isTakingOff() {
      return this.takeoffTimer > 0;
   }

   private void tickTakeoff() {
      if (this.takeoffTimer > 0) {
         if (this.getControllingPassenger() == null && !this.aiFlying) {
            this.takeoffTimer = 0;
         } else {
            if (--this.takeoffTimer == 0 && !this.isFlying() && this.isAlive()) {
               this.leap(this.takeoffImpulse);
            }
         }
      }
   }

   private void leap(double impulse) {
      this.takeoffTimer = 0;
      this.setFlying(true);
      this.flyTicks = 0;
      //#if MC >= 12105
      if (this.canSimulateMovement()) {
      //#else
      if (this.isControlledByLocalInstance()) {
      //#endif
         Vec3 motion = this.getDeltaMovement();
         this.setDeltaMovement(motion.x, Math.max(motion.y, impulse), motion.z);
         markMoved(this);
      }
   }

   private void groundEffects(boolean wingBeat) {
      if (this.isAlive()) {
         //#if MC >= 12005
         float size = this.getAgeScale();
         //#else
         float size = this.getScale();
         //#endif
         if (this.anim.leapNow) {
            BlockState ground = this.groundState();
            if (ground != null) {
               this.dustRing(ground, 18, 0.55, 0.22, 0.05);
               if (!this.isSilent()) {
                  //#if MC >= 260400
                  BlockSoundSet type = ground.getSounds(this.level());
                  type.stepSound().ifPresent(step -> this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), step.value(), this.getSoundSource(),
                     type.volume() * 0.9F * size, type.pitch() * 0.55F, false));
                  //#else
                  SoundType type = ground.getSoundType();
                  this.level()
                     .playLocalSound(
                        this.getX(),
                        this.getY(),
                        this.getZ(),
                        type.getStepSound(),
                        this.getSoundSource(),
                        type.getVolume() * 0.9F * size,
                        type.getPitch() * 0.55F,
                        false
                     );
                  //#endif
               }
            }
         }

         if (this.anim.touchdownNow) {
            BlockState ground = this.groundState();
            float pow = this.anim.touchdownPow;
            if (ground != null) {
               this.dustRing(ground, 18 + (int)(26.0F * pow), 0.5, 0.16 + 0.16 * pow, 0.03);
               this.crumbs(ground, 8 + (int)(16.0F * pow));
            }

            if (!this.isSilent()) {
               float pitch = 0.62F / Mth.sqrt(size);
               this.level()
                  .playLocalSound(
                     this.getX(),
                     this.getY(),
                     this.getZ(),
                     ModSounds.get("dragon.step"),
                     this.getSoundSource(),
                     (1.0F + 1.2F * pow) * size * size,
                     pitch,
                     false
                  );
               if (ground != null) {
                  //#if MC >= 260400
                  BlockSoundSet type = ground.getSounds(this.level());
                  type.stepSound().ifPresent(step -> this.level().playLocalSound(this.getX(), this.getY(), this.getZ(), step.value(), this.getSoundSource(),
                     type.volume() * (0.8F + 0.6F * pow) * size, type.pitch() * 0.5F, false));
                  //#else
                  SoundType type = ground.getSoundType();
                  this.level()
                     .playLocalSound(
                        this.getX(),
                        this.getY(),
                        this.getZ(),
                        type.getStepSound(),
                        this.getSoundSource(),
                        type.getVolume() * (0.8F + 0.6F * pow) * size,
                        type.getPitch() * 0.5F,
                        false
                     );
                  //#endif
               }
            }
         }

         if (wingBeat && this.isFlying() && !this.isInWater()) {
            double height = this.heightAboveGround(4.0);
            if (height < 3.5) {
               BlockState groundx = this.level().getBlockState(BlockPos.containing(this.getX(), this.getY() - height - 0.2, this.getZ()));
               if (!groundx.isAir() && groundx.getFluidState().isEmpty()) {
                  float strength = (float)(1.0 - height / 3.5);
                  this.dustRingAt(groundx, this.getY() - height, 6 + (int)(12.0F * strength), 0.7, 0.1 + 0.14 * strength, 0.02);
               }
            }
         }

         int idle = this.anim.idleStarted;
         if (idle != 0 && !this.isSilent()) {
            if (idle == 3 || idle == 5) {
               this.level()
                  .playLocalSound(
                     this.getX(), this.getY(), this.getZ(), ModSounds.get("dragon.flap"), this.getSoundSource(), 0.5F * size * ModConfig.get().wingSoundVolume, this.flapPitch() * 1.1F * ModConfig.get().wingSoundPitch, false
                  );
            } else if (idle == 4) {
               this.level()
                  .playLocalSound(
                     this.getX(),
                     this.getY(),
                     this.getZ(),
                     ModSounds.voice(this.kind, this.isBaby() ? ModSounds.Voice.BABY : ModSounds.Voice.AMBIENT),
                     this.getSoundSource(),
                     0.45F * size,
                     this.getVoicePitch() * 0.8F,
                     false
                  );
            }
         }
      }
   }

   private BlockState groundState() {
      if (this.isInWater()) {
         return null;
      } else {
         BlockState state = this.level().getBlockState(BlockPos.containing(this.getX(), this.getY() - 0.2, this.getZ()));
         return !state.isAir() && state.getFluidState().isEmpty() ? state : null;
      }
   }

   private void dustRing(BlockState ground, int count, double radius, double speed, double rise) {
      this.dustRingAt(ground, this.getY(), count, radius, speed, rise);
   }

   private void dustRingAt(BlockState ground, double y, int count, double radius, double speed, double rise) {
      double r = this.getBbWidth() * radius;
      double start = this.random.nextDouble() * Math.PI * 2.0;

      for (int i = 0; i < count; i++) {
         double angle = start + i * ((Math.PI * 2) / count) + (this.random.nextDouble() - 0.5) * 0.4;
         double cos = Math.cos(angle);
         double sin = Math.sin(angle);
         double v = speed * (0.7 + this.random.nextDouble() * 0.6);
         this.level()
            .addParticle(
               ModParticles.dust(),
               this.getX() + cos * r,
               y + 0.15 + this.random.nextDouble() * 0.2,
               this.getZ() + sin * r,
               cos * v,
               rise * (0.5 + this.random.nextDouble()),
               sin * v
            );
      }
   }

   private void crumbs(BlockState ground, int count) {
      BlockParticleOption crumb = new BlockParticleOption(ParticleTypes.BLOCK, ground);
      double r = this.getBbWidth() * 0.5;

      for (int i = 0; i < count; i++) {
         double angle = this.random.nextDouble() * Math.PI * 2.0;
         double d = r * (0.6 + this.random.nextDouble() * 0.6);
         this.level()
            .addParticle(
               crumb,
               this.getX() + Math.cos(angle) * d,
               this.getY() + 0.1,
               this.getZ() + Math.sin(angle) * d,
               Math.cos(angle) * 0.2,
               0.25 + this.random.nextDouble() * 0.2,
               Math.sin(angle) * 0.2
            );
      }
   }

   //#if MC >= 12100 && MC < 12102
   /**
    * 2.1.0: a creature that comes from far away (by the horn, or catching up with its owner) is shown to the player where it was
    * before and then moved. In 1.21 and 1.21.1 the game moves it only as it ticks, and it does not tick out there, where the
    * player's game has no world: the dragon stood beside him and could not be seen. From 1.21.2 the game puts it there at once.
    */
   public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
      if (this.distanceToSqr(x, y, z) > 4096.0 || !this.level().getChunkSource().hasChunk(this.getBlockX() >> 4, this.getBlockZ() >> 4)) {
         this.moveTo(x, y, z, yRot, xRot);
      }

      super.lerpTo(x, y, z, yRot, xRot, steps);
   }

   //#endif
   public static void markMoved(Entity entity) {
      //#if MC >= 12111
      entity.needsSync = true;
      //#else
      entity.hasImpulse = true;
      //#endif
      //#if MC < 260300
      entity.hurtMarked = true;
      //#else
      entity.syncVelocity = true;
      //#endif
   }

   protected Vec3 getRiddenInput(Player rider, Vec3 travelVector) {
      float strafe = rider.xxa * 0.5F;
      float forward = rider.zza;
      if (!this.isFlying()) {
         if (this.takeoffTimer > 0) {
            return Vec3.ZERO;
         } else {
            if (forward <= 0.0F) {
               forward *= 0.25F;
            }

            return new Vec3(strafe, 0.0, forward);
         }
      } else {
         float up = 0.0F;
         float ahead = 0.0F;
         if (forward != 0.0F) {
            float pitch = rider.getXRot() * (float) (Math.PI / 180.0);
            if (pitch < 0.0F && forward > 0.0F) {
               pitch = -climbAngle(-pitch);
            }

            float cos = Mth.cos(pitch);
            float sin = -Mth.sin(pitch);
            if (forward < 0.0F) {
               cos *= -0.4F;
               sin *= -0.4F;
            }

            up = sin;
            ahead = cos;
         }

         if (isAscending(rider)) {
            up += forward > 0.0F ? 1.0F : 0.9F; // 2.0: was 0.55 - the jump key now climbs at 45 degrees and straight up at nearly full speed
         }

         //#if MC >= 12105
         if (descendKeyDown && this.level().isClientSide() && this.canSimulateMovement()) {
         //#else
         if (descendKeyDown && this.level().isClientSide() && this.isControlledByLocalInstance()) {
         //#endif
            up -= 0.55F;
         }

         return new Vec3(strafe, up, ahead);
      }
   }

   /**
    * 2.0: how steeply a ridden dragon climbs for how far up its rider looks (both in radians). A small look up is a gentle
    * climb, 30 degrees of look is already a 60 degree climb and 45 degrees is straight up - so the rider never has to look
    * so far up that the camera ends under the dragon.
    */
   public static float climbAngle(float look) {
      return DragonAnim.climbAngle(look);
   }

   protected float getRiddenSpeed(Player rider) {
      float speed = (float)this.getAttributeValue(this.isFlying() ? Attributes.FLYING_SPEED : Attributes.MOVEMENT_SPEED);
      if (this.isFlying()) {
         speed *= this.diveBoost;
         if (rider.zza > 0.0F) {
            speed *= 1.0F + 0.2F * Mth.clamp((-rider.getXRot() - 10.0F) / 30.0F, 0.0F, 1.0F); // 2.0: a steep climb pulls harder
         }
      }

      if (!this.isFlying()) {
         // 2.0: on the ground a ridden dragon trots; the sprint key is a gallop. Fast travel is for the air.
         return isSprintHeld(rider) ? speed * 0.82F : speed * 0.5F;
      }

      return isSprintHeld(rider) ? speed * 1.3F : speed;
   }

   /** 2.0: blocks the dragon walked in its last tick on the ground, what the ground left of that pace, ticks off the ground since */
   private double groundPace;
   private double groundLeft;
   private double walkPush;
   private int offGround;
   private boolean dropped;

   /**
    * 2.0: a dragon that walks off a step keeps its pace until it is down. The game lets a mob in the air speed up only a
    * tenth as much as on the ground, so a walking mob drops to a third of its pace on every step down - nobody sees
    * that on a pig, a dragon that takes five ticks to come down a block visibly stalls on every step of a hill.
    */
   @Override
   protected float getFlyingSpeed() {
      float speed = super.getFlyingSpeed();
      if (this.dropped && this.offGround <= 12 && this.walkPush > 1.0E-3) {
         return Math.max(speed, (float)((this.groundPace - this.getDeltaMovement().horizontalDistance()) / this.walkPush));
      }
      return speed;
   }

   public void travel(Vec3 travelVector) {
      //#if MC < 12105
      // Before 1.21.5 the game slows every living thing on the client by a fiftieth each tick (LivingEntity.aiStep: "not
      // the server") - the dragon its own rider steers too, though that one is moved right here, on the client. In the air
      // that drag comes on top of the dragon's own (0.91): a ridden dragon flew and dived a sixth slower than from 1.21.5
      // on, where the game leaves alone what the client moves itself. Taken back before the dragon moves.
      if (this.level().isClientSide() && this.isControlledByLocalInstance()) {
         this.setDeltaMovement(this.getDeltaMovement().scale(1.0 / 0.98));
      }
      // And what a dragon's own mind asks its legs for (no rider) loses a fiftieth there too: LivingEntity.aiStep scales
      // xxa and zza by 0.98 right before it moves. From 1.21.5 on the game does that before the mind speaks, so the mind
      // gets all it asked for - a dragon on its own walked, trotted and galloped a fiftieth slower before 1.21.5
      // (galloping 0.487 blocks a tick, not 0.497). Given back.
      if (!this.level().isClientSide() && this.getControllingPassenger() == null) {
         travelVector = new Vec3(travelVector.x / 0.98F, travelVector.y, travelVector.z / 0.98F);
      }
      //#endif
      if (this.isFlying()) {
         if (this.getControllingPassenger() != null) {
            float speed = this.getSpeed() * 0.1F;
            float water = this.hasElement(DragonKind.TIDE) ? speed * 2.4F : speed * 0.7F;
            //#if MC >= 260400
            this.travelFlying(travelVector, this.isInLava() ? speed * 0.5F : water, speed); // (26.4: one speed for any liquid)
            //#elif MC >= 12106
            this.travelFlying(travelVector, water, speed * 0.5F, speed);
            //#else
            this.travelFlyingCompat(travelVector, water, speed * 0.5F, speed);
            //#endif
         } else if (this.aiFlying) {
            this.move(MoverType.SELF, this.getDeltaMovement());
         } else {
            if (!this.level().isClientSide() && !this.safeUnder) {
               // 2.0.6: nobody steers it (its owner died, logged out, went through a portal; a rider got off in the air)
               // and under it is the void or lava: it used to sink where it was, into it, with its saddle, armor and
               // bags. It stays up and flies back to where it last stood, and comes down there.
               Vec3 motion = this.getDeltaMovement();
               double vx = motion.x * 0.8;
               double vz = motion.z * 0.8;
               double vy = 0.0;
               if (this.lastSafe != null && this.lastSafeDim.equals(this.level().dimension().toString())) {
                  double dx = this.lastSafe.x - this.getX();
                  double dz = this.lastSafe.z - this.getZ();
                  double far = Math.sqrt(dx * dx + dz * dz);
                  if (far > 1.5) {
                     double pace = Math.min(0.45, far * 0.1);
                     vx = dx / far * pace;
                     vz = dz / far * pace;
                     this.setYRot(Mth.rotLerp(0.2F, this.getYRot(), (float)(Mth.atan2(dz, dx) * 180.0F / (float)Math.PI) - 90.0F));
                     this.yBodyRot = this.getYRot();
                  }

                  vy = Mth.clamp((this.lastSafe.y + 4.0 - this.getY()) * 0.1, -0.1, 0.25);
               }

               this.setDeltaMovement(vx, vy, vz);
               this.move(MoverType.SELF, this.getDeltaMovement());
            } else {
               super.travel(travelVector);
               Vec3 motion = this.getDeltaMovement();
               if (motion.y < -0.22) {
                  this.setDeltaMovement(motion.x, -0.22, motion.z);
               }
            }
         }
      } else {
         boolean keeps = com.pokato.skywyrms.rig3.Rig3Data.get(this.kind.id()) != null;
         boolean wasOn = this.onGround();
         double fromX = this.getX();
         double fromZ = this.getZ();
         this.walkPush = Math.min(1.0, Math.hypot(travelVector.x, travelVector.z));
         if (keeps && wasOn) {
            if (this.dropped && this.offGround > 0) {
               // back on the ground after a step down: with what the ground would have left of its pace, or it lurches
               Vec3 v = this.getDeltaMovement();
               double h = v.horizontalDistance();
               if (h > this.groundLeft && h > 1.0E-6) {
                  this.setDeltaMovement(v.x * this.groundLeft / h, v.y, v.z * this.groundLeft / h);
               }
            }
            this.offGround = 0;
            this.dropped = false;
         } else if (keeps) {
            if (this.offGround == 0) {
               this.dropped = this.getDeltaMovement().y <= 0.0 && !this.isInWater(); // it walked off an edge; it did not jump
            }
            this.offGround++;
         }
         super.travel(travelVector);
         if (keeps && wasOn) {
            this.groundPace = Math.hypot(this.getX() - fromX, this.getZ() - fromZ);
            this.groundLeft = this.getDeltaMovement().horizontalDistance();
         }
      //#if MC < 12106
      }
   }

   private void travelFlyingCompat(Vec3 input, float inWater, float inLava, float speed) {
      if (this.isInWater()) {
         this.moveRelative(inWater, input);
         this.move(MoverType.SELF, this.getDeltaMovement());
         this.setDeltaMovement(this.getDeltaMovement().scale(0.8F));
      } else if (this.isInLava()) {
         this.moveRelative(inLava, input);
         this.move(MoverType.SELF, this.getDeltaMovement());
         this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
      } else {
         this.moveRelative(speed, input);
         this.move(MoverType.SELF, this.getDeltaMovement());
         this.setDeltaMovement(this.getDeltaMovement().scale(0.91F));
      //#endif
      }
   }

   //#if MC >= 12105
   public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
   //#else
   public boolean causeFallDamage(float fallDistance, float damageMultiplier, DamageSource source) {
   //#endif
      return false;
   }

   protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
   }

   protected void removePassenger(Entity passenger) {
      super.removePassenger(passenger);
      this.diveBoost = 1.0F;
      if (!this.level().isClientSide()) {
         this.abilityHeld = false;
         this.stopBreath();
      }
      //#if MC < 12102

      this.riderJump = false;
      this.riderSprint = false;
      //#endif
   }

   public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
      Vec3 side = getCollisionHorizontalEscapeVector(this.getBbWidth(), passenger.getBbWidth(), this.getYRot() + 90.0F);
      BlockPos pos = BlockPos.containing(this.getX() + side.x, this.getBoundingBox().minY, this.getZ() + side.z);
      Vec3 safe = DismountHelper.findSafeDismountLocation(passenger.getType(), this.level(), pos, true);
      return safe != null ? safe : super.getDismountLocationForPassenger(passenger);
   }

   private void diveTrail() {
      float yaw = this.yBodyRot * (float) (Math.PI / 180.0);
      double rightX = -Mth.cos(yaw);
      double rightZ = -Mth.sin(yaw);
      double half = this.getBbWidth() * 0.75;
      double y = this.getY() + this.getBbHeight() * 0.75;
      if (!(this.anim.stoop < 0.75F) || (this.tickCount & 1) != 0) {
         for (int side = -1; side <= 1; side += 2) {
            double x = this.getX() + rightX * half * side + (this.random.nextDouble() - 0.5) * 0.6;
            double z = this.getZ() + rightZ * half * side + (this.random.nextDouble() - 0.5) * 0.6;
            this.level().addParticle(ParticleTypes.CLOUD, x, y + (this.random.nextDouble() - 0.5) * 0.6, z, 0.0, 0.02, 0.0);
         }
      }
   }

   public AABB renderBounds() {
      double reach = 10.5 * this.kind.scale();
      return this.getBoundingBox().inflate(reach, 3.5, reach);
   }
}
