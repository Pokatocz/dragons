package com.pokato.skywyrms.ability;

import com.pokato.skywyrms.config.ModConfig;
import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.entity.DragonKind;
import com.pokato.skywyrms.registry.ModParticles;
import com.pokato.skywyrms.registry.ModSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
//#if MC >= 12102
import net.minecraft.world.entity.EntitySpawnReason;
//#endif
//#if MC < 260200
import net.minecraft.world.entity.EntityType;
//#else
import net.minecraft.world.entity.EntityTypes;
//#endif
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
//#if MC < 12111
import net.minecraft.world.level.GameRules;
//#endif
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
//#if MC < 260400
import net.minecraft.world.level.block.SoundType;
//#endif
import net.minecraft.world.level.block.state.BlockState;
//#if MC >= 12111
import net.minecraft.world.level.gamerules.GameRules;
//#endif
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public final class DragonAbilities {
   public static final double BREATH_RANGE = 20.0;
   private static final double CONE_SLOPE = 0.26;
   private static final double FX = 1.33;

   private DragonAbilities() {
   }

   public static int cost(DragonKind.Ability ability) {
      return switch (ability) {
         case LIGHTNING -> 30;
         case VENOM_SPIT -> 25;
         case VOID_BLINK -> 40;
         case BOULDER -> 30;
         default -> 0;
      };
   }

   public static int cooldown(DragonKind.Ability ability) {
      return switch (ability) {
         case LIGHTNING -> 14;
         case VENOM_SPIT -> 12;
         case VOID_BLINK -> 24;
         case BOULDER -> 16;
         default -> 0;
      };
   }

   public static double aiRange(DragonKind.Ability ability) {
      return switch (ability) {
         case LIGHTNING -> 34.0;
         case VENOM_SPIT -> 29.0;
         case VOID_BLINK -> 26.0;
         case BOULDER -> 30.0;
         default -> 14.5;
      };
   }

   /** 2.0.7: how far along the rider's look the ability reaches (blocks) - for the mark that shows where it will hit */
   public static double aimReach(DragonKind.Ability ability) {
      return switch (ability) {
         case LIGHTNING -> 85.0;
         case VENOM_SPIT -> 53.0;
         case BOULDER -> 48.0;
         case VOID_BLINK -> 37.0;
         default -> BREATH_RANGE + 6.0; // (a breath goes from the mouth to this point of the look, see aimPoint)
      };
   }

   private static Vec3 jitter(Vec3 direction, RandomSource random, double spread) {
      return new Vec3(direction.x + random.nextGaussian() * spread, direction.y + random.nextGaussian() * spread, direction.z + random.nextGaussian() * spread);
   }

   private static Vec3 direction(Vec3 from, Vec3 to, DragonEntity dragon) {
      Vec3 delta = to.subtract(from);
      return delta.lengthSqr() < 1.0E-4 ? DragonEntity.viewVector(dragon.getXRot(), dragon.yHeadRot) : delta.normalize();
   }

   private static boolean mobGriefing(ServerLevel level) {
      return ModConfig.get().breathAffectsBlocks && griefRule(level);
   }

   /** the game rule mobGriefing alone */
   private static boolean griefRule(ServerLevel level) {
      //#if MC < 12111
      return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
      //#else
      return (Boolean)level.getGameRules().get(GameRules.MOB_GRIEFING);
      //#endif
   }

   /**
    * 2.0: what a thrown boulder breaks where it lands - the soft and the brittle: glass and panes, leaves, ice, snow,
    * dirt, sand, wood. Nothing that holds things (chests, signs...), nothing as hard as stone, nothing unbreakable.
    */
   public static boolean boulderBreaks(Level level, BlockPos pos, BlockState state) {
      if (state.isAir() || state.hasBlockEntity()) {
         return false;
      }

      float hardness = state.getDestroySpeed(level, pos);
      if (hardness < 0.0F || hardness > 2.0F) {
         return false;
      }

      return state.is(BlockTags.LEAVES)
         || state.is(BlockTags.ICE)
         || state.is(BlockTags.SNOW)
         || state.is(BlockTags.DIRT)
         || state.is(BlockTags.SAND)
         || state.is(BlockTags.IMPERMEABLE)
         || state.is(BlockTags.LOGS)
         || state.is(BlockTags.PLANKS)
         || state.is(BlockTags.WOODEN_SLABS)
         || state.is(BlockTags.WOODEN_STAIRS)
         || state.is(BlockTags.WOODEN_FENCES)
         //#if MC >= 260400
         || state.getBlock() instanceof IronBarsBlock && state.getSounds().equals(java.util.Optional.of(net.minecraft.world.level.block.sounds.BlockSoundSets.GLASS));
         //#else
         || state.getBlock() instanceof IronBarsBlock && state.getSoundType() == SoundType.GLASS;
         //#endif
   }

   private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
      level.playSound(null, at.x, at.y, at.z, sound, SoundSource.NEUTRAL, volume, pitch);
   }

   private static BlockHitResult clipBlocks(DragonEntity dragon, Vec3 from, Vec3 to, Fluid fluid) {
      return dragon.level().clip(new ClipContext(from, to, Block.COLLIDER, fluid, dragon));
   }

   private static boolean clearPath(DragonEntity dragon, Vec3 from, Vec3 to) {
      return clipBlocks(dragon, from, to, Fluid.NONE).getType() == Type.MISS;
   }

   private static Vec3 impactPoint(DragonEntity dragon, Vec3 mouth, double range) {
      LivingEntity user = dragon.abilityUser();
      Vec3 from = user != dragon ? user.getEyePosition() : mouth;
      Vec3 aim = dragon.aimPoint(range);
      Vec3 dir = direction(from, aim, dragon);
      Vec3 end = from.add(dir.scale(range));
      Vec3 hit = firstHit(dragon, user, from, end);
      return hit != null ? hit : end;
   }

   /** the first block or creature (one the dragon's abilities may hit) on the way from one point to another, or null */
   private static Vec3 firstHit(DragonEntity dragon, LivingEntity user, Vec3 from, Vec3 end) {
      boolean any = false;
      BlockHitResult block = clipBlocks(dragon, from, end, Fluid.NONE);
      if (block.getType() != Type.MISS) {
         end = block.getLocation();
         any = true;
      }

      Vec3 best = end;
      double bestDistance = from.distanceToSqr(end);
      AABB search = new AABB(from, end).inflate(1.5);

      for (LivingEntity entity : dragon.level().getEntitiesOfClass(LivingEntity.class, search, dragon::canAbilityHit)) {
         if (entity != user) {
            Optional<Vec3> hit = entity.getBoundingBox().inflate(0.45).clip(from, end);
            if (hit.isPresent()) {
               double distance = from.distanceToSqr(hit.get());
               if (distance < bestDistance) {
                  bestDistance = distance;
                  best = entity.getBoundingBox().getCenter();
                  any = true;
               }
            }
         }
      }

      return any ? best : null;
   }

   /**
    * 2.0.6: where a thrown boulder or a spat glob of venom comes down. Up to 2.0.5 it burst at the end of its reach
    * whatever was there - aimed at the sky or over a valley, in mid-air (reported 14 Dec: "only ever when it lands on the
    * ground or hits a wall"). Now: what the straight way to the aim hits within its reach, as before; with nothing
    * there it goes on from the end of its reach and falls, until it hits a block or a creature. Null when it never
    * does (into the void, or out of the loaded world): then nothing bursts.
    */
   private static Vec3 landingPoint(DragonEntity dragon, Vec3 mouth, double range, double speed, double gravity) {
      LivingEntity user = dragon.abilityUser();
      Vec3 from = user != dragon ? user.getEyePosition() : mouth;
      Vec3 dir = direction(from, dragon.aimPoint(range), dragon);
      Vec3 at = from.add(dir.scale(range));
      Vec3 hit = firstHit(dragon, user, from, at);
      if (hit != null) {
         return hit;
      }

      Level level = dragon.level();
      Vec3 vel = dir.scale(speed);

      for (int tick = 0; tick < 200; tick++) {
         vel = new Vec3(vel.x * 0.97, vel.y - gravity, vel.z * 0.97); // (it slows and drops fast: thrown at the sky it comes down some 25-50 blocks on)
         Vec3 next = at.add(vel);
         //#if MC >= 12102
         if (next.y < level.getMinY() - 16 || !level.hasChunkAt(BlockPos.containing(next))) {
         //#else
         if (next.y < level.getMinBuildHeight() - 16 || !level.hasChunkAt(BlockPos.containing(next))) {
         //#endif
            return null;
         }

         hit = firstHit(dragon, user, at, next);
         if (hit != null) {
            return hit;
         }

         at = next;
      }

      return null;
   }

   /** 2.0.6: where a shot that lands nowhere is last seen (for its flight on the clients): far along its aim, falling */
   private static Vec3 lostPoint(DragonEntity dragon, Vec3 mouth, double range) {
      LivingEntity user = dragon.abilityUser();
      Vec3 from = user != dragon ? user.getEyePosition() : mouth;
      Vec3 dir = direction(from, dragon.aimPoint(range), dragon);
      return from.add(dir.scale(range * 2.5)).add(0.0, -range, 0.0);
   }

   /** 2.0: the looks of the breaths; set by the client (client/fx/Fx), a server has none */
   public static java.util.function.Consumer<DragonEntity> breathFx;

   public static void breathParticles(DragonEntity dragon) {
      if (breathFx != null) {
         breathFx.accept(dragon);
      }
   }

   public static Vec3 breathDirection(DragonEntity dragon) {
      return direction(dragon.mouthPosition(), dragon.aimPoint(20.0), dragon);
   }

   /** 2.0: ticks a spat or thrown thing is in the air - the server hits that much later, the client shows the flight */
   public static int flightTicks(DragonKind.Ability ability, double distance) {
      // (2.0.6: past its straight reach - 48 blocks the boulder, 53 the venom - it falls on at the pace it had there)
      return ability == DragonKind.Ability.BOULDER
         ? Math.max(5, Math.min(26, (int)Math.round(distance / 1.25))) + (int)Math.round(Math.max(0.0, distance - 48.0) / 1.85)
         : Math.max(3, Math.min(18, (int)Math.round(distance / 1.7))) + (int)Math.round(Math.max(0.0, distance - 53.0) / 2.94);
   }

   /**
    * 2.0: one effect event for everybody who can see it (client/fx/FxEvent). It travels as a single particle whose
    * "speed" is the vector that belongs to the event.
    */
   private static void fx(ServerLevel level, ModParticles.Style event, Vec3 at, Vec3 vector) {
      for (ServerPlayer player : level.players()) {
         if (player.distanceToSqr(at) < 16384.0) {
            //#if MC >= 12104
            level.sendParticles(player, ModParticles.type(event), true, true, at.x, at.y, at.z, 0, vector.x, vector.y, vector.z, 1.0);
            //#else
            level.sendParticles(player, ModParticles.type(event), true, at.x, at.y, at.z, 0, vector.x, vector.y, vector.z, 1.0);
            //#endif
         }
      }
   }

   private static void fxHit(ServerLevel level, Vec3 at, DragonKind element) {
      fx(level, ModParticles.Style.EV_HIT, at, new Vec3(element.ordinal(), 0.0, 0.0));
   }

   public static ParticleOptions accentParticle(DragonKind blood) {
      return switch (blood) {
         case EMBER -> ModParticles.ember();
         case FROST -> ModParticles.frost();
         case STORM -> ModParticles.spark();
         case THORN -> ModParticles.venom();
         case VOID -> ModParticles.voidWisp();
         case TIDE -> ModParticles.tide();
         case STONE -> ModParticles.rock();
         case GALE -> ModParticles.gust();
      };
   }

   private static void accentBurst(DragonEntity dragon, ServerLevel level, Vec3 at, int count) {
      DragonKind blood = dragon.blood();
      if (blood != dragon.getKind()) {
         fxHit(level, at.add(0.0, 0.7, 0.0), blood);
         level.sendParticles(DragonEntity.elementParticle(blood), at.x, at.y + 0.4, at.z, count, 1.33, 0.8, 1.33, 0.05);
      }
   }

   public static void infuse(DragonEntity dragon, ServerLevel level, LivingEntity target) {
      DragonKind blood = dragon.blood();
      if (!com.pokato.skywyrms.config.ModConfig.get().abilityEnabled(blood.ability().id())) {
         return; // 1.2.4: that element's ability is switched off, so its blood effect is too
      }
      if (blood != dragon.getKind() && target.isAlive()) {
         float power = dragon.abilityPower();
         switch (blood) {
            case EMBER:
               if (!target.fireImmune()) {
                  //#if MC >= 12100
                  target.igniteForSeconds(3.0F);
                  //#elif MC >= 12005 && MC < 12100
                  target.igniteForSeconds(3);
                  //#else
                  target.setSecondsOnFire(3);
                  //#endif
               }
               break;
            case FROST:
               if (target.canFreeze()) {
                  target.setTicksFrozen(Math.min(target.getTicksRequiredToFreeze() + 60, target.getTicksFrozen() + 40));
               }

               //#if MC >= 12105
               target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), dragon);
               //#else
               target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1), dragon);
               //#endif
               break;
            case STORM:
               Vec3 from = target.getBoundingBox().getCenter();
               LivingEntity next = level.getEntitiesOfClass(
                     LivingEntity.class, target.getBoundingBox().inflate(6.6), entity -> entity != target && dragon.canAbilityHit(entity)
                  )
                  .stream()
                  .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(from)))
                  .orElse(null);
               LivingEntity zapped = next != null ? next : target;
               Vec3 to = zapped.getBoundingBox().getCenter();
               fx(level, ModParticles.Style.EV_CHAIN, from, to.subtract(from));
               //#if MC >= 12102
               zapped.hurtServer(level, dragon.abilityDamage(DamageTypes.LIGHTNING_BOLT), 3.0F * power);
               //#else
               zapped.hurt(dragon.abilityDamage(DamageTypes.LIGHTNING_BOLT), 3.0F * power);
               //#endif
               break;
            case THORN:
               target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), dragon);
               break;
            case VOID:
               target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0), dragon);
               Vec3 at = target.getBoundingBox().getCenter();
               fxHit(level, at, DragonKind.VOID);
               break;
            case TIDE:
               target.clearFire();
               Vec3 away = target.position().subtract(dragon.position());
               Vec3 push = new Vec3(away.x, 0.0, away.z);
               if (push.lengthSqr() > 1.0E-4) {
                  double resist = 1.0 - Math.min(0.8, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                  push = push.normalize().scale(0.45 * resist);
                  target.push(push.x, 0.15 * resist, push.z);
                  DragonEntity.markMoved(target);
               }

               if (target.isSensitiveToWater() || target.fireImmune()) {
                  //#if MC >= 12102
                  target.hurtServer(level, dragon.abilityDamage(DamageTypes.MOB_ATTACK), 3.0F * power);
                  //#else
                  target.hurt(dragon.abilityDamage(DamageTypes.MOB_ATTACK), 3.0F * power);
                  //#endif
               }
               break;
            case STONE:
               //#if MC >= 12105
               target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 50, 2), dragon);
               //#else
               target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 2), dragon);
               //#endif
               //#if MC >= 12102
               target.hurtServer(level, dragon.abilityDamage(DamageTypes.MOB_ATTACK), 2.0F * power);
               //#else
               target.hurt(dragon.abilityDamage(DamageTypes.MOB_ATTACK), 2.0F * power);
               //#endif
               Vec3 chest = target.getBoundingBox().getCenter();
               fxHit(level, chest, DragonKind.STONE);
               break;
            case GALE:
               Vec3 off = target.position().subtract(dragon.position());
               Vec3 blow = new Vec3(off.x, 0.0, off.z);
               if (blow.lengthSqr() > 1.0E-4) {
                  double grip = 1.0 - Math.min(0.8, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                  blow = blow.normalize().scale(0.6 * grip);
                  target.push(blow.x, 0.32 * grip, blow.z);
                  DragonEntity.markMoved(target);
               }
         }
      }
   }

   public static void breathTick(DragonEntity dragon, ServerLevel level, int tick) {
      DragonKind.Ability ability = dragon.getKind().ability();
      Vec3 mouth = dragon.mouthPosition();
      Vec3 aim = dragon.aimPoint(20.0);
      lastBreathAim = aim;
      Vec3 dir = direction(mouth, aim, dragon);
      RandomSource random = dragon.getRandom();
      if (tick == 0) {
         sound(level, mouth, ModSounds.voice(dragon.getKind(), ModSounds.Voice.ROAR), 1.6F, 1.05F + random.nextFloat() * 0.1F);
      }

      if (tick % 7 == 0) {
         String chunk = switch (ability) {
            case FIRE_BREATH -> "ability.fire_breath";
            case FROST_BREATH -> "ability.frost_breath";
            case TIDAL_JET -> "ability.tidal_jet";
            case GALE_BREATH -> "ability.gale_breath";
            default -> null;
         };
         if (chunk != null) {
            sound(level, mouth, ModSounds.get(chunk), 1.8F, 0.92F + random.nextFloat() * 0.16F);
         }
      }

      if (tick % 10 == 3) {
         hitCone(dragon, level, mouth, dir, ability);
      }

      if (tick % 3 == 0) {
         touchBlocks(dragon, level, mouth, dir, ability, random);
      }
   }

   private static void hitCone(DragonEntity dragon, ServerLevel level, Vec3 mouth, Vec3 dir, DragonKind.Ability ability) {
      Vec3 end = mouth.add(dir.scale(20.0));
      AABB box = new AABB(mouth, end).inflate(7.2);

      for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, dragon::canAbilityHit)) {
         Vec3 center = target.getBoundingBox().getCenter();
         Vec3 offset = center.subtract(mouth);
         double along = offset.dot(dir);
         if (!(along < -0.5) && !(along > 20.0)) {
            double beside = offset.subtract(dir.scale(along)).length();
            if (!(beside > 1.2 + target.getBbWidth() * 0.5 + Math.max(0.0, along) * 0.26) && clearPath(dragon, mouth, center)) {
               float power = dragon.abilityPower();
               fxHit(level, center, dragon.getKind());
               switch (ability) {
                  case FIRE_BREATH:
                     if (!target.fireImmune()) {
                        //#if MC >= 12100
                        target.igniteForSeconds(6.0F);
                        //#elif MC >= 12005 && MC < 12100
                        target.igniteForSeconds(6);
                        //#else
                        target.setSecondsOnFire(6);
                        //#endif
                     }

                     //#if MC >= 12102
                     target.hurtServer(level, dragon.abilityDamage(DamageTypes.FIREBALL), 6.0F * power);
                     //#else
                     target.hurt(dragon.abilityDamage(DamageTypes.FIREBALL), 6.0F * power);
                     //#endif
                     break;
                  case FROST_BREATH:
                     target.clearFire();
                     if (target.canFreeze()) {
                        target.setTicksFrozen(Math.min(target.getTicksRequiredToFreeze() + 140, target.getTicksFrozen() + 90));
                     }

                     //#if MC >= 12105
                     target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 3), dragon);
                     //#else
                     target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 3), dragon);
                     //#endif
                     //#if MC >= 12102
                     target.hurtServer(level, dragon.abilityDamage(DamageTypes.FREEZE), 4.0F * power);
                     //#else
                     target.hurt(dragon.abilityDamage(DamageTypes.FREEZE), 4.0F * power);
                     //#endif
                     break;
                  case TIDAL_JET:
                     target.clearFire();
                     float damage = (!target.isSensitiveToWater() && !target.fireImmune() ? 4.0F : 9.0F) * power;
                     //#if MC >= 12102
                     target.hurtServer(level, dragon.abilityDamage(DamageTypes.MOB_ATTACK), damage);
                     //#else
                     target.hurt(dragon.abilityDamage(DamageTypes.MOB_ATTACK), damage);
                     //#endif
                     double resist = 1.0 - Math.min(0.8, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                     target.push(dir.x * 1.1 * resist, 0.3 * resist, dir.z * 1.1 * resist);
                     DragonEntity.markMoved(target);
                     break;
                  case GALE_BREATH:
                     target.clearFire();
                     //#if MC >= 12102
                     target.hurtServer(level, dragon.abilityDamage(DamageTypes.MOB_ATTACK), 3.0F * power);
                     //#else
                     target.hurt(dragon.abilityDamage(DamageTypes.MOB_ATTACK), 3.0F * power);
                     //#endif
                     double hold = 1.0 - Math.min(0.8, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                     target.push(dir.x * 1.7 * hold, (0.55 + Math.max(0.0, dir.y) * 0.6) * hold, dir.z * 1.7 * hold);
                     DragonEntity.markMoved(target);
               }

               infuse(dragon, level, target);
            }
         }
      }
   }

   private static void touchBlocks(DragonEntity dragon, ServerLevel level, Vec3 mouth, Vec3 dir, DragonKind.Ability ability, RandomSource random) {
      boolean griefing = mobGriefing(level) && (dragon.getControllingPassenger() != null || !dragon.isTame());

      for (int i = 0; i < 3; i++) {
         Vec3 ray = jitter(dir, random, 0.156).normalize();
         Vec3 end = mouth.add(ray.scale(20.0 * (0.6 + random.nextDouble() * 0.4)));
         Fluid fluid = ability == DragonKind.Ability.FROST_BREATH ? Fluid.SOURCE_ONLY : Fluid.NONE;
         BlockHitResult hit = clipBlocks(dragon, mouth, end, fluid);
         if (hit.getType() != Type.MISS) {
            BlockPos pos = hit.getBlockPos();
            BlockPos front = pos.relative(hit.getDirection());
            Vec3 at = hit.getLocation();
            Vec3 flags = new Vec3(hit.getDirection() == Direction.UP ? 1.0 : 0.0, 0.0, 0.0); // marks on the ground only where the breath meets a floor
            boolean show = random.nextInt(5) < 3;
            switch (ability) {
               case FIRE_BREATH:
                  if (show) {
                     fx(level, ModParticles.Style.EV_FIRE_HIT, at, flags);
                  }

                  if (griefing && random.nextInt(3) == 0 && level.getBlockState(front).isAir() && BaseFireBlock.canBePlacedAt(level, front, Direction.UP)) {
                     level.setBlockAndUpdate(front, BaseFireBlock.getState(level, front));
                  }
                  break;
               case FROST_BREATH:
                  if (show) {
                     fx(level, ModParticles.Style.EV_FROST_HIT, at, flags);
                  }

                  extinguish(level, front);
                  if (griefing
                     && level.getFluidState(pos).is(FluidTags.WATER)
                     && level.getFluidState(pos).isSource()
                     && level.getBlockState(pos.above()).isAir()) {
                     for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
                        BlockState state = level.getBlockState(near);
                        if (state.is(Blocks.WATER) && level.getFluidState(near).isSource() && level.getBlockState(near.above()).isAir()) {
                           level.setBlockAndUpdate(near.immutable(), Blocks.FROSTED_ICE.defaultBlockState());
                        }
                     }
                  }
                  break;
               case TIDAL_JET:
                  if (show) {
                     fx(level, ModParticles.Style.EV_TIDE_HIT, at, flags);
                  }

                  extinguish(level, front);
                  extinguish(level, pos);
                  break;
               case GALE_BREATH:
                  if (show) {
                     fx(level, ModParticles.Style.EV_GALE_HIT, at, flags);
                  }

                  extinguish(level, front);
            }
         }
      }
   }

   /** (2.0.9: not with breathAffectsBlocks or the rule mobGriefing off - a block is taken away all the same) */
   private static void extinguish(ServerLevel level, BlockPos pos) {
      if (mobGriefing(level) && level.getBlockState(pos).getBlock() instanceof BaseFireBlock) {
         level.removeBlock(pos, false);
         level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.6F);
      }
   }

   public static void blinkArrival(DragonEntity dragon, ServerLevel level) {
      LivingEntity user = dragon.abilityUser();
      Vec3 to = dragon.position();
      double width = dragon.getBbWidth() * 0.6;
      double height = dragon.getBbHeight() * 0.5;
      Vec3 arrived = to.add(0.0, height, 0.0);
      fx(level, ModParticles.Style.EV_VOID_ARRIVE, arrived, Vec3.ZERO);
      sound(level, to, ModSounds.get("ability.void_arrive"), 2.2F, 0.95F + level.getRandom().nextFloat() * 0.1F);
      accentBurst(dragon, level, to, 24);

      for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(arrived, arrived).inflate(7.3), dragon::canAbilityHit)) {
         if (target != user) {
            //#if MC >= 12102
            target.hurtServer(level, dragon.abilityDamage(DamageTypes.DRAGON_BREATH), 8.0F * dragon.abilityPower());
            //#else
            target.hurt(dragon.abilityDamage(DamageTypes.DRAGON_BREATH), 8.0F * dragon.abilityPower());
            //#endif
            infuse(dragon, level, target);
            Vec3 away = target.position().subtract(to);
            Vec3 push = new Vec3(away.x, 0.0, away.z);
            if (push.lengthSqr() > 1.0E-4) {
               push = push.normalize().scale(0.9);
               target.push(push.x, 0.35, push.z);
               DragonEntity.markMoved(target);
            }
         }
      }
   }

   public static boolean cast(DragonEntity dragon, ServerLevel level) {
      Vec3 mouth = dragon.mouthPosition();

      return switch (dragon.getKind().ability()) {
         case LIGHTNING -> lightning(dragon, level, mouth);
         case VENOM_SPIT -> venom(dragon, level, mouth);
         case VOID_BLINK -> blink(dragon, level);
         case BOULDER -> boulder(dragon, level, mouth);
         default -> false;
      };
   }

   private static boolean lightning(DragonEntity dragon, ServerLevel level, Vec3 mouth) {
      Vec3 impact = impactPoint(dragon, mouth, 85.0);
      //#if MC >= 12102 && MC < 260200
      LightningBolt bolt = (LightningBolt)EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
      //#elif MC >= 260200
      LightningBolt bolt = (LightningBolt)EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
      //#else
      LightningBolt bolt = (LightningBolt)EntityType.LIGHTNING_BOLT.create(level);
      //#endif
      if (bolt != null) {
         //#if MC >= 12105
         bolt.snapTo(impact.x, impact.y, impact.z);
         //#else
         bolt.moveTo(impact.x, impact.y, impact.z);
         //#endif
         bolt.setVisualOnly(true);
         if (dragon.abilityUser() instanceof ServerPlayer player) {
            bolt.setCause(player);
         }

         level.addFreshEntity(bolt);
      }

      fx(level, ModParticles.Style.EV_BOLT_CAST, mouth, impact.subtract(mouth));
      sound(level, mouth, ModSounds.get("ability.lightning"), 3.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
      accentBurst(dragon, level, impact, 22);
      float power = dragon.abilityPower();
      List<LivingEntity> struck = new ArrayList<>();

      for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(4.7), dragon::canAbilityHit)) {
         //#if MC >= 12102
         target.hurtServer(level, dragon.abilityDamage(DamageTypes.LIGHTNING_BOLT), 12.0F * power);
         //#else
         target.hurt(dragon.abilityDamage(DamageTypes.LIGHTNING_BOLT), 12.0F * power);
         //#endif
         infuse(dragon, level, target);
         struck.add(target);
      }

      Vec3 from = impact;

      for (int jump = 0; jump < 3; jump++) {
         Vec3 origin = from;
         LivingEntity next = level.getEntitiesOfClass(
               LivingEntity.class, new AABB(origin, origin).inflate(9.3), entity -> dragon.canAbilityHit(entity) && !struck.contains(entity)
            )
            .stream()
            .min(Comparator.comparingDouble(entity -> entity.distanceToSqr(origin)))
            .orElse(null);
         if (next == null) {
            break;
         }

         Vec3 to = next.getBoundingBox().getCenter();
         fx(level, ModParticles.Style.EV_CHAIN, from, to.subtract(from));
         //#if MC >= 12102
         next.hurtServer(level, dragon.abilityDamage(DamageTypes.LIGHTNING_BOLT), 7.0F * power);
         //#else
         next.hurt(dragon.abilityDamage(DamageTypes.LIGHTNING_BOLT), 7.0F * power);
         //#endif
         infuse(dragon, level, next);
         struck.add(next);
         from = to;
      }

      return true;
   }

   private static boolean boulder(DragonEntity dragon, ServerLevel level, Vec3 mouth) {
      Vec3 landing = landingPoint(dragon, mouth, 48.0, 1.85, 0.12);
      Vec3 impact = landing != null ? landing : lostPoint(dragon, mouth, 48.0);
      fx(level, ModParticles.Style.EV_BOULDER_CAST, mouth, impact.subtract(mouth));
      sound(level, mouth, ModSounds.get("ability.boulder"), 2.2F, 0.95F + level.getRandom().nextFloat() * 0.1F);
      if (landing != null) {
         dragon.runLater(flightTicks(DragonKind.Ability.BOULDER, mouth.distanceTo(impact)), () -> boulderImpact(dragon, level, impact));
      }

      return true;
   }

   /** where the last boulder or glob of venom came down, or the last blink went (the game test reads it) */
   public static volatile Vec3 lastImpact;
   /** what the last tick of a breath was aimed at (the game test reads it) */
   public static volatile Vec3 lastBreathAim;

   private static void boulderImpact(DragonEntity dragon, ServerLevel level, Vec3 impact) {
      lastImpact = impact;
      sound(level, impact, ModSounds.get("ability.boulder_hit"), 2.6F, 0.9F + level.getRandom().nextFloat() * 0.15F);
      accentBurst(dragon, level, impact, 22);
      float power = dragon.abilityPower();

      for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(3.8), dragon::canAbilityHit)) {
         //#if MC >= 12102
         target.hurtServer(level, dragon.abilityDamage(DamageTypes.MOB_ATTACK), 11.0F * power);
         //#else
         target.hurt(dragon.abilityDamage(DamageTypes.MOB_ATTACK), 11.0F * power);
         //#endif
         //#if MC >= 12105
         target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 2), dragon);
         //#else
         target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2), dragon);
         //#endif
         Vec3 away = target.position().subtract(impact);
         Vec3 push = new Vec3(away.x, 0.0, away.z);
         double resist = 1.0 - Math.min(0.8, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
         if (push.lengthSqr() > 1.0E-4) {
            push = push.normalize().scale(0.8 * resist);
         }

         target.push(push.x, 0.42 * resist, push.z);
         DragonEntity.markMoved(target);
         infuse(dragon, level, target);
      }

      // 2.0: and it breaks what is soft or brittle within two and a half blocks of where it lands (config
      // "boulderBreaksBlocks"; never with the game rule mobGriefing off; a tamed dragon only when its rider throws it)
      if (ModConfig.get().boulderBreaksBlocks && griefRule(level) && (dragon.getControllingPassenger() != null || !dragon.isTame())) {
         BlockPos centre = BlockPos.containing(impact);
         List<BlockPos> broken = new ArrayList<>();

         for (BlockPos p : BlockPos.betweenClosed(centre.offset(-2, -1, -2), centre.offset(2, 2, 2))) {
            if (p.distToCenterSqr(impact) <= 6.25 && boulderBreaks(level, p, level.getBlockState(p))) {
               broken.add(p.immutable());
            }
         }

         for (BlockPos p : broken) {
            level.destroyBlock(p, true, dragon);
         }
      }

   }

   private static boolean venom(DragonEntity dragon, ServerLevel level, Vec3 mouth) {
      Vec3 landing = landingPoint(dragon, mouth, 53.0, 2.94, 0.14);
      Vec3 impact = landing != null ? landing : lostPoint(dragon, mouth, 53.0);
      fx(level, ModParticles.Style.EV_VENOM_CAST, mouth, impact.subtract(mouth));
      sound(level, mouth, ModSounds.get("ability.venom_spit"), 2.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
      if (landing != null) {
         dragon.runLater(flightTicks(DragonKind.Ability.VENOM_SPIT, mouth.distanceTo(impact)), () -> venomImpact(dragon, level, impact));
      }

      return true;
   }

   private static void venomImpact(DragonEntity dragon, ServerLevel level, Vec3 impact) {
      lastImpact = impact;
      sound(level, impact, ModSounds.get("ability.venom_splat"), 1.8F, 0.95F + level.getRandom().nextFloat() * 0.1F);
      accentBurst(dragon, level, impact, 20);

      for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(3.3), dragon::canAbilityHit)) {
         //#if MC >= 12102
         target.hurtServer(level, dragon.abilityDamage(DamageTypes.INDIRECT_MAGIC), 6.0F * dragon.abilityPower());
         //#else
         target.hurt(dragon.abilityDamage(DamageTypes.INDIRECT_MAGIC), 6.0F * dragon.abilityPower());
         //#endif
         target.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 1), dragon);
         infuse(dragon, level, target);
      }

      // 1.2.8: the lingering venom is the dragon's own pool (tickVenomPools) and no vanilla effect cloud any more: that
      // one also poisoned the dragon's owner and the owner's animals and slowed the dragon itself
      dragon.addVenomPool(impact);
   }

   /**
    * The venom left by Venom Spit: for 7 seconds, shrinking from 4.7 to 2.4 blocks, it poisons and slows whatever the
    * dragon's abilities may hit - so not its owner, its owner's animals, the dragon itself or (without PvP) other players.
    * A pool is {x, y, z, age in ticks}.
    */
   public static void tickVenomPools(DragonEntity dragon, ServerLevel level, List<double[]> pools) {
      for (java.util.Iterator<double[]> it = pools.iterator(); it.hasNext(); ) {
         double[] pool = it.next();
         int age = (int)pool[3];
         pool[3] = age + 1;
         if (age >= 148) {
            it.remove();
            continue;
         }

         double radius = 4.7 - Math.max(0, age - 8) * 0.016785713;
         if (age % 4 == 0) {
            fx(level, ModParticles.Style.EV_VENOM_POOL, new Vec3(pool[0], pool[1], pool[2]), new Vec3(radius, 0.0, 0.0));
         }

         if (age % 20 == 8) {
            AABB box = new AABB(pool[0] - radius, pool[1] - 0.5, pool[2] - radius, pool[0] + radius, pool[1] + 1.0, pool[2] + radius);

            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, dragon::canAbilityHit)) {
               double dx = target.getX() - pool[0];
               double dz = target.getZ() - pool[2];
               if (dx * dx + dz * dz <= radius * radius && target.isAffectedByPotions()) {
                  target.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 1), dragon);
                  //#if MC >= 12105
                  target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 0), dragon);
                  //#else
                  target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 0), dragon);
                  //#endif
               }
            }
         }
      }
   }

   /**
    * 2.0.7: the rider looks at a block within reach: the dragon goes right there (where AimMark shows it) - onto the
    * ground, before a wall, under a ceiling; if it does not fit, a little higher or nearer along the look. Until now the
    * way went from the dragon's middle, along the rider's look: it ran into the ground long before the place looked at,
    * and looking at the ground the dragon did not blink at all. Null: there is no room.
    * 2.0.9: the same when the look ends in the air: the rider goes to its end, and where the dragon under the rider would
    * be in the ground it is raised out of it. Looking ahead and a little down (up to 7 degrees, how one mostly rides) the
    * old way still ran into the ground, and nothing happened.
    */
   private static Vec3 blinkToLook(DragonEntity dragon, ServerLevel level, LivingEntity rider, boolean riders) {
      Vec3 from = dragon.position();
      Vec3 eye = rider.getEyePosition();
      Vec3 look = rider.getLookAngle();
      double far = aimReach(DragonKind.Ability.VOID_BLINK);
      BlockHitResult seen = level.clip(new ClipContext(eye, eye.add(look.scale(far)), Block.COLLIDER, Fluid.NONE, rider));
      if (seen.getType() == Type.MISS) {
         return blinkPlace(dragon, level, from.add(look.scale(far)), look, far, eye.y - from.y + 0.5, riders);
      }

      Direction side = seen.getDirection();
      double out = dragon.getBbWidth() * 0.5 + 0.05;
      double top = dragon.getBbHeight(); // (under a ceiling: the highest of the dragon and who sits on it)
      if (riders) {
         for (Entity passenger : dragon.getPassengers()) {
            top = Math.max(top, passenger.getBoundingBox().maxY - from.y + HEADROOM);
         }
      }

      double down = switch (side) {
         case UP -> -0.01;
         case DOWN -> top + 0.05;
         default -> dragon.getBbHeight() * 0.5;
      };
      Vec3 place = seen.getLocation().add(side.getStepX() * out, -down, side.getStepZ() * out);
      return blinkPlace(dragon, level, place, look, seen.getLocation().distanceTo(eye), 2.0, riders);
   }

   /** there, or a little higher (up to `climb`), or nearer along the look */
   private static Vec3 blinkPlace(DragonEntity dragon, ServerLevel level, Vec3 place, Vec3 look, double far, double climb, boolean riders) {
      for (double back = 0.0; back < far; back += 0.5) {
         for (double up = 0.0; up <= climb; up += 0.5) {
            Vec3 at = place.subtract(look.scale(back)).add(0.0, up, 0.0);
            Vec3 offset = at.subtract(dragon.position());
            if (offset.length() >= 4.0 && fits(dragon, level, offset, riders)) {
               return at;
            }
         }
      }

      return null;
   }

   private static final double HEADROOM = 0.15;

   /**
    * Does the dragon fit there? 2.0.9, `riders`: and those who sit on it? A rider's head is more than a block above the
    * dragon's own hitbox: a blink under a ceiling put it into the ceiling.
    */
   private static boolean fits(DragonEntity dragon, ServerLevel level, Vec3 offset, boolean riders) {
      if (!level.noCollision(dragon, dragon.getBoundingBox().move(offset.x, offset.y, offset.z))) {
         return false;
      }

      return !riders || ridersFit(dragon, level, offset);
   }

   private static boolean ridersFit(DragonEntity dragon, ServerLevel level, Vec3 offset) {
      for (Entity passenger : dragon.getPassengers()) {
         if (!level.noCollision(passenger, passenger.getBoundingBox().move(offset.x, offset.y, offset.z).expandTowards(0.0, HEADROOM, 0.0))) {
            return false;
         }
      }

      return true;
   }

   private static boolean blink(DragonEntity dragon, ServerLevel level) {
      LivingEntity user = dragon.abilityUser();
      Vec3 from = dragon.position();
      double reach = 37.0;
      Vec3 dir;
      if (user != dragon) {
         dir = user.getLookAngle();
      } else {
         if (dragon.getTarget() == null) {
            return false;
         }

         Vec3 toTarget = dragon.getTarget().position().subtract(from);
         reach = Math.max(4.0, toTarget.length() - 3.5);
         dir = toTarget.normalize();
      }

      Vec3 centre = dragon.getBoundingBox().getCenter();
      BlockHitResult wall = clipBlocks(dragon, centre, centre.add(dir.scale(reach)), Fluid.NONE);
      if (wall.getType() != Type.MISS) {
         reach = Math.max(0.0, wall.getLocation().distanceTo(centre) - 2.0);
      }

      // (in a tunnel so low that the rider's head is in the ceiling already, the blink still goes along it)
      boolean riders = ridersFit(dragon, level, Vec3.ZERO);
      Vec3 to = user != dragon ? blinkToLook(dragon, level, user, riders) : null;

      for (double distance = reach; to == null && distance >= 4.0; distance--) {
         Vec3 offset = dir.scale(distance);
         if (fits(dragon, level, offset, riders)) {
            to = from.add(offset);
         } else if (offset.y < 0.0 && fits(dragon, level, new Vec3(offset.x, 0.0, offset.z), riders)) {
            to = from.add(offset.x, 0.0, offset.z); // (2.0.9: along the ground, not into it)
         }
      }

      if (to == null) {
         return false;
      } else {
         double width = dragon.getBbWidth() * 0.6;
         double height = dragon.getBbHeight() * 0.5;
         fx(level, ModParticles.Style.EV_VOID_CAST, centre, to.add(0.0, dragon.getBbHeight() * 0.5, 0.0).subtract(centre));
         sound(level, from, ModSounds.get("ability.void_blink"), 2.0F, 0.95F + level.getRandom().nextFloat() * 0.1F);
         dragon.teleportWithRider(to);
         lastImpact = to;
         blinkArrival(dragon, level);
         return true;
      }
   }
}
