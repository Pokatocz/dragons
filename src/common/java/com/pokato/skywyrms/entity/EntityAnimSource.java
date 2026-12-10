package com.pokato.skywyrms.entity;

import com.pokato.skywyrms.anim.AnimSource;
import net.minecraft.world.entity.player.Player;

/** 2.0: a dragon of the game, as the animation logic asks about it (see AnimSource). Nothing is worked out here. */
final class EntityAnimSource implements AnimSource {
   private final DragonEntity dragon;

   EntityAnimSource(DragonEntity dragon) {
      this.dragon = dragon;
   }

   @Override
   public double x() {
      return this.dragon.getX();
   }

   @Override
   public double y() {
      return this.dragon.getY();
   }

   @Override
   public double z() {
      return this.dragon.getZ();
   }

   @Override
   public double xo() {
      return this.dragon.xo;
   }

   @Override
   public double yo() {
      return this.dragon.yo;
   }

   @Override
   public double zo() {
      return this.dragon.zo;
   }

   @Override
   public float bodyYaw() {
      return this.dragon.yBodyRot;
   }

   @Override
   public float bodyYawO() {
      return this.dragon.yBodyRotO;
   }

   @Override
   public float headYaw() {
      return this.dragon.yHeadRot;
   }

   @Override
   public float headYawO() {
      return this.dragon.yHeadRotO;
   }

   @Override
   public float lookPitch() {
      return this.dragon.getXRot();
   }

   @Override
   public float lookPitchO() {
      return this.dragon.xRotO;
   }

   @Override
   public boolean flying() {
      return this.dragon.isFlying();
   }

   @Override
   public boolean grounded() {
      return this.dragon.onGround();
   }

   @Override
   public boolean inWater() {
      return this.dragon.isInWater();
   }

   @Override
   public boolean passenger() {
      return this.dragon.isPassenger();
   }

   @Override
   public boolean ridden() {
      return this.dragon.isVehicle();
   }

   @Override
   public boolean saddled() {
      return this.dragon.isSaddled();
   }

   @Override
   public boolean sitting() {
      return this.dragon.isInSittingPose();
   }

   @Override
   public boolean breathing() {
      return this.dragon.isBreathing();
   }

   @Override
   public boolean alive() {
      return this.dragon.isAlive();
   }

   @Override
   public float riderLooksUp() {
      return this.dragon.getControllingPassenger() instanceof Player rider && rider.zza > 0.0F && rider.getXRot() < 0.0F ? -rider.getXRot() : 0.0F;
   }

   @Override
   public int hurtTime() {
      return this.dragon.hurtTime;
   }

   @Override
   public int hurtDuration() {
      return this.dragon.hurtDuration;
   }

   @Override
   public int id() {
      return this.dragon.getId();
   }

   @Override
   public int age() {
      return this.dragon.tickCount;
   }

   @Override
   public long gameTime() {
      return this.dragon.level().getGameTime();
   }

   @Override
   public float walkSpeed() {
      return this.dragon.walkAnimation.speed();
   }

   @Override
   public float walkSpeed(float partial) {
      return this.dragon.walkAnimation.speed(partial);
   }

   @Override
   public float walkPos(float partial) {
      return this.dragon.walkAnimation.position(partial);
   }

   @Override
   public float flightTopSpeed() {
      return this.dragon.flightTopSpeed();
   }

   @Override
   public float flapRate() {
      return this.dragon.getKind().flapRate();
   }

   @Override
   public float scale() {
      return this.dragon.getScale();
   }

   @Override
   public double heightAboveGround(double max) {
      return this.dragon.heightAboveGround(max);
   }

   @Override
   public GeoData geo() {
      return this.dragon.getKind().geo();
   }

   @Override
   public String animKey() {
      return this.dragon.getKind().animKey();
   }

   @Override
   public String rigId() {
      return this.dragon.getKind().id();
   }
}
