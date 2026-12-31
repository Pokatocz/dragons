package com.pokato.skywyrms.entity.ai;

import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.entity.DragonKind;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.Goal.Flag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.levelgen.Heightmap.Types;
//#if MC < 12005
import net.minecraft.world.level.pathfinder.BlockPathTypes;
//#endif
import net.minecraft.world.level.pathfinder.Path;
//#if MC >= 12005
import net.minecraft.world.level.pathfinder.PathType;
//#endif
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;

public class DragonFollowGoal extends Goal {
   private static final double START = 14.0;
   private static final double STOP = 6.0;
   private static final double FLY_DISTANCE = 22.0;
   private static final double FLY_HEIGHT = 5.0;
   private static final double AIR_START = 9.0;
   private static final double CATCH_UP = 96.0;
   private static final double CATCH_UP_HATCHLING = 40.0;
   private static final int STUCK_TICKS = 240;
   private final DragonEntity dragon;
   private LivingEntity owner;
   private DragonFollowGoal.Mode mode = DragonFollowGoal.Mode.WALK;
   private boolean done;
   private int modeTicks;
   private int recalcPath;
   private int failedPaths;
   private float oldWaterCost;
   private Vec3 landing;
   private int ownerAirTicks;
   private double bestDistance;
   private int noProgressTicks;
   private double side = 1.0;
   private Vec3 ownerVel = Vec3.ZERO;
   private Vec3 lastOwnerPos;
   // 2.0: several dragons of one owner fly and stand in a formation instead of inside each other
   private int slot;
   private int slotCount = 1;
   private int slotTicks;
   private boolean ownSpotFailed;
   private int nearTicks;
   private List<DragonEntity> near = Collections.emptyList();

   public DragonFollowGoal(DragonEntity dragon) {
      this.dragon = dragon;
      this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
   }

   private LivingEntity ownerIfFollowable() {
      DragonEntity d = this.dragon;
      if (d.isTame() && !d.unableToMoveToOwner() && !d.isWandering() && !d.isVehicle() && d.isAlive()) {
         LivingEntity owner = d.getOwner();
         return owner != null && owner.isAlive() && !owner.isSpectator() && owner.level() == d.level() ? owner : null;
      } else {
         return null;
      }
   }

   public boolean canUse() {
      LivingEntity owner = this.ownerIfFollowable();
      if (owner == null) {
         return false;
      } else {
         double distance = this.dragon.distanceTo(owner);
         if (!(distance < 14.0) || this.canFly() && isAirborne(owner) && distance > 9.0) {
            this.owner = owner;
            return true;
         } else {
            return false;
         }
      }
   }

   public boolean canContinueToUse() {
      return !this.done && this.owner != null && this.ownerIfFollowable() == this.owner;
   }

   public boolean requiresUpdateEveryTick() {
      return true;
   }

   public void start() {
      DragonEntity d = this.dragon;
      this.done = false;
      this.recalcPath = 0;
      this.failedPaths = 0;
      this.setLanding(null);
      this.ownerAirTicks = 0;
      this.bestDistance = d.distanceTo(this.owner);
      this.noProgressTicks = 0;
      this.side = d.getRandom().nextBoolean() ? 1.0 : -1.0;
      this.ownerVel = Vec3.ZERO;
      this.lastOwnerPos = null;
      this.slotTicks = 0;
      this.nearTicks = 0;
      //#if MC >= 12005
      this.oldWaterCost = d.getPathfindingMalus(PathType.WATER);
      d.setPathfindingMalus(PathType.WATER, 0.0F);
      //#else
      this.oldWaterCost = d.getPathfindingMalus(BlockPathTypes.WATER);
      d.setPathfindingMalus(BlockPathTypes.WATER, 0.0F);
      //#endif
      if (d.isFlying() && this.canFly()) {
         this.setMode(DragonFollowGoal.Mode.FLY);
         d.setAiFlying(true);
      } else {
         this.setMode(DragonFollowGoal.Mode.WALK);
      }
   }

   public void stop() {
      DragonEntity d = this.dragon;
      this.owner = null;
      this.setLanding(null);
      d.getNavigation().stop();
      //#if MC >= 12005
      d.setPathfindingMalus(PathType.WATER, this.oldWaterCost);
      //#else
      d.setPathfindingMalus(BlockPathTypes.WATER, this.oldWaterCost);
      //#endif
      d.setAiFlying(false);
   }

   public void tick() {
      DragonEntity d = this.dragon;
      LivingEntity owner = this.owner;
      if (this.ownerIfFollowable() != owner) {
         // 2.0.6: the goal is asked whether to go on only every other tick, and ticks every tick: in the tick between,
         // an owner who had just gone through a portal was followed by the coordinates of the other dimension - a
         // "far behind" that put the dragon hundreds of blocks away in its own (found reading the code, 14 Dec).
         this.done = true;
         return;
      }

      this.modeTicks++;
      double distance = d.distanceTo(owner);
      Vec3 ownerPos = owner.position();
      if (this.lastOwnerPos != null) {
         Vec3 step = ownerPos.subtract(this.lastOwnerPos);
         this.ownerVel = step.lengthSqr() > 64.0 ? Vec3.ZERO : this.ownerVel.scale(0.7).add(step.scale(0.3));
      }

      this.lastOwnerPos = ownerPos;
      this.updateSlot();
      this.ownerAirTicks = isAirborne(owner) ? this.ownerAirTicks + 1 : 0;
      boolean ownerMoving = this.ownerVel.lengthSqr() > 0.0064;
      if (!(distance < this.bestDistance - 1.5) && !ownerMoving) {
         this.noProgressTicks++;
      } else {
         this.bestDistance = distance;
         this.noProgressTicks = 0;
      }

      // (2.0.6: a pack of five or more hovers on a ring 16 blocks and more from its owner - further than the 14 that
      // meant "stuck", so every twelve seconds each of them was put behind the owner and flew back to its place)
      double ring = this.mode == DragonFollowGoal.Mode.WALK || this.slotCount <= 1 ? 0.0 : Math.max(10.0, this.slotCount * 3.2) + 6.0;
      boolean stuck = this.noProgressTicks > 240 && distance > Math.max(14.0, ring);
      if (!(distance > (this.canFly() ? 96.0 : 40.0)) && !stuck) {
         switch (this.mode) {
            case WALK:
               this.tickWalk(distance);
               break;
            case FLY:
               this.tickFly();
               break;
            case LAND:
               this.tickLand(distance);
         }
      } else {
         this.catchUp(true);
      }
   }

   private void tickWalk(double distance) {
      DragonEntity d = this.dragon;
      LivingEntity owner = this.owner;
      d.getLookControl().setLookAt(owner, 10.0F, d.getMaxHeadXRot());
      boolean noPath = this.failedPaths >= 2 && underOpenSky(owner);
      // (2.0.6: and it takes off only with the sky over it - not in a cave or a hall, into the roof)
      if (!this.canFly() || !underOpenSky(d) || !(horizontalDistance(d, owner) > 22.0) && !(owner.getY() - d.getY() > 5.0) && this.ownerAirTicks <= 10 && !noPath) {
         boolean close = distance <= 6.0 + d.getBbWidth();
         if (this.slotCount <= 1) {
            if (close) {
               this.done = true;
            } else if (--this.recalcPath <= 0) {
               this.recalcPath = this.adjustedTickDelay(10);
               boolean moving = d.getNavigation().moveTo(owner, distance > 18.0 ? 1.45 : 1.15);
               Path path = d.getNavigation().getPath();
               this.failedPaths = moving && path != null && path.canReach() ? 0 : this.failedPaths + 1;
            }
         } else {
            // 2.0: with more dragons each one walks to its own place on a ring around the owner instead of all to the same spot
            Vec3 spot = this.groundSpot();
            boolean there = spot.distanceToSqr(d.position()) < 6.25;
            if (there || close && this.ownSpotFailed && !this.crowded()) {
               this.done = true;
            } else if (--this.recalcPath <= 0) {
               this.recalcPath = this.adjustedTickDelay(10);
               double pace = distance > 18.0 ? 1.45 : 1.15;
               boolean moving = d.getNavigation().moveTo(spot.x, spot.y, spot.z, pace);
               Path path = d.getNavigation().getPath();
               this.ownSpotFailed = !(moving && path != null && path.canReach());
               if (this.ownSpotFailed) {
                  if (close) {
                     this.done = !this.crowded() || this.modeTicks > 200;
                     return;
                  }

                  moving = d.getNavigation().moveTo(owner, pace);
                  path = d.getNavigation().getPath();
               }

               this.failedPaths = moving && path != null && path.canReach() ? 0 : this.failedPaths + 1;
            }
         }
      } else {
         this.takeOff();
      }
   }

   private void takeOff() {
      DragonEntity d = this.dragon;
      d.getNavigation().stop();
      d.setAiFlying(true);
      if (d.onGround() && !d.isInWater()) {
         d.beginTakeoff(0.6);
      } else {
         d.setFlying(true);
         Vec3 motion = d.getDeltaMovement();
         d.setDeltaMovement(motion.x, Math.max(motion.y, 0.6), motion.z);
         DragonEntity.markMoved(d);
      }

      this.setLanding(null);
      this.setMode(DragonFollowGoal.Mode.FLY);
   }

   private void tickFly() {
      DragonEntity d = this.dragon;
      if (!d.isTakingOff()) {
         LivingEntity owner = this.owner;
         double horizontal = horizontalDistance(d, owner);
         boolean ownerFlying = this.ownerAirTicks > 0;
         Vec3 ownerFlat = new Vec3(this.ownerVel.x, 0.0, this.ownerVel.z);
         Vec3 target;
         if (ownerFlying && ownerFlat.lengthSqr() > 0.0144) {
            Vec3 heading = ownerFlat.normalize();
            Vec3 right = new Vec3(-heading.z, 0.0, heading.x);
            if (this.slotCount <= 1) {
               target = owner.position().add(heading.scale(-9.0)).add(right.scale(this.side * 7.0)).add(0.0, 3.0, 0.0);
            } else {
               // 2.0: a V behind the owner - two dragons per row, each row further back, wider and a little higher
               int row = this.slot / 2 + 1;
               double wing = this.slot % 2 == 0 ? 1.0 : -1.0;
               target = owner.position().add(heading.scale(-(6.0 + 9.0 * row))).add(right.scale(wing * (11.0 * row - 2.0))).add(0.0, 3.0 + 2.5 * (row - 1), 0.0);
            }
         } else if (ownerFlying && this.slotCount > 1) {
            double radius = Math.max(10.0, this.slotCount * 3.2);
            double angle = this.slotAngle();
            target = owner.position().add(Math.cos(angle) * radius, 2.0 + this.slot % 2 * 2.5, Math.sin(angle) * radius);
         } else if (ownerFlying) {
            Vec3 out = d.position().subtract(owner.position());
            out = new Vec3(out.x, 0.0, out.z);
            out = out.lengthSqr() < 0.001 ? new Vec3(this.side, 0.0, 0.0) : out.normalize();
            target = owner.position().add(out.scale(10.0)).add(0.0, 2.0, 0.0);
         } else if (horizontal > 12.0) {
            double cruiseY = Math.max(Math.max(owner.getY(), surfaceAt(owner)) + 7.0, d.getY() - d.heightAboveGround(12.0) + 8.0);
            double spread = this.slotCount > 1 ? 7.0 : 0.0;
            double angle = this.slotAngle();
            target = new Vec3(owner.getX() + Math.cos(angle) * spread, cruiseY + this.slot % 3 * 2.5, owner.getZ() + Math.sin(angle) * spread);
         } else {
            this.setLanding(this.findLanding());
            if (this.landing != null) {
               this.setMode(DragonFollowGoal.Mode.LAND);
               return;
            }

            if (!underOpenSky(owner) && this.modeTicks > 60) {
               this.catchUp(false);
               return;
            }

            double angle = this.modeTicks * 0.035 * this.side;
            double circle = 9.0;
            double y = Math.max(owner.getY(), surfaceAt(owner)) + 7.0;
            if (this.slotCount > 1) {
               // 2.0: one carousel for the whole pack, every dragon a fixed part of the circle ahead of the next
               angle = d.level().getGameTime() * 0.03 + this.slotAngle();
               circle = Math.max(9.0, this.slotCount * 2.0);
               y += this.slot % 2 * 2.5;
            }

            target = new Vec3(owner.getX() + Math.cos(angle) * circle, y, owner.getZ() + Math.sin(angle) * circle);
         }

         double toTarget = target.distanceTo(d.position());
         double top = d.flightTopSpeed();
         double speed = top * Mth.clamp(toTarget / 20.0, 0.3, 1.0);
         if (toTarget > 32.0) {
            speed = top * Math.min(1.8, 1.0 + (toTarget - 32.0) / 40.0);
         }

         if (ownerFlying) {
            double ownerSpeed = this.ownerVel.length();
            speed = Math.max(speed, Math.min(top * 1.8, ownerSpeed * 1.05));
         }

         this.steer(target, speed, 0.1, true);
      }
   }

   private void tickLand(double distance) {
      DragonEntity d = this.dragon;
      LivingEntity owner = this.owner;
      if (this.ownerAirTicks <= 10 && this.landing != null && !(this.landing.distanceTo(owner.position()) > 12.0)) {
         if (this.modeTicks <= 12 || !d.onGround() && !d.isInWater()) {
            if (this.modeTicks > 300) {
               this.setLanding(null);
               this.setMode(DragonFollowGoal.Mode.FLY);
            } else {
               Vec3 to = this.landing.subtract(d.position());
               double horizontal = Math.sqrt(to.x * to.x + to.z * to.z);
               Vec3 target = horizontal > 2.0 ? this.landing.add(0.0, Math.min(6.0, horizontal * 0.5), 0.0) : this.landing;
               double speed = d.flightTopSpeed() * Mth.clamp(to.length() / 14.0, 0.15, 0.5);
               this.steer(target, speed, 0.12, false);
               if (horizontal < 4.0) {
                  d.getLookControl().setLookAt(owner, 10.0F, d.getMaxHeadXRot());
               }
            }
         } else {
            this.touchDown();
            this.done = distance <= 14.0;
         }
      } else {
         this.setLanding(null);
         this.setMode(DragonFollowGoal.Mode.FLY);
      }
   }

   private void touchDown() {
      DragonEntity d = this.dragon;
      d.setAiFlying(false);
      d.setFlying(false);
      Vec3 motion = d.getDeltaMovement();
      d.setDeltaMovement(motion.x * 0.2, 0.0, motion.z * 0.2);
      this.setLanding(null);
      this.recalcPath = 0;
      this.failedPaths = 0;
      this.setMode(DragonFollowGoal.Mode.WALK);
   }

   private Vec3 findLanding() {
      DragonEntity d = this.dragon;
      LivingEntity owner = this.owner;
      Level level = d.level();
      Vec3 from = d.position().subtract(owner.position());
      double base = from.horizontalDistanceSqr() > 1.0E-4 ? Math.atan2(from.z, from.x) : d.getRandom().nextDouble() * Math.PI * 2.0;
      double reach = d.getBbWidth() + 6.5;
      List<DragonEntity> others = level.getEntitiesOfClass(DragonEntity.class, owner.getBoundingBox().inflate(28.0, 16.0, 28.0), o -> o != d && o.isAlive());
      int spots = this.slotCount > 1 ? 36 : 18;

      for (int pass = 0; pass < 2; pass++) {
         for (int i = 0; i < spots; i++) {
            double angle = base + (i + 1) / 2 * (i % 2 == 0 ? 1.0 : -1.0) * 0.35;
            double radius = reach + i / 6 * 2.0;
            int x = Mth.floor(owner.getX() + Math.cos(angle) * radius);
            int z = Mth.floor(owner.getZ() + Math.sin(angle) * radius);
            if (level.hasChunkAt(new BlockPos(x, 0, z))) {
               int ground = level.getHeight(Types.MOTION_BLOCKING, x, z);
               if ((pass != 0 || ground == level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z))
                  //#if MC >= 12102
                  && ground > level.getMinY() + 1
                  //#else
                  && ground > level.getMinBuildHeight() + 1
                  //#endif
                  && !(Math.abs(ground - owner.getY()) > 4.0)
                  // (2.0.6: a Tide Wyrm lands on water - not on lava, which "any fluid" let it do)
                  && (level.getFluidState(new BlockPos(x, ground - 1, z)).isEmpty()
                     || d.hasElement(DragonKind.TIDE) && level.getFluidState(new BlockPos(x, ground - 1, z)).is(net.minecraft.tags.FluidTags.WATER))) {
                  Vec3 spot = new Vec3(x + 0.5, ground, z + 0.5);
                  if (taken(d, spot, others)) {
                     continue;
                  }

                  AABB box = d.getBoundingBox().move(spot.subtract(d.position()));
                  if (level.noCollision(d, box) && level.noCollision(d, box.move(0.0, 3.0, 0.0)) && !d.wouldHarm(level, box)) { // (2.1.0: nor into a fire)
                     return spot;
                  }
               }
            }
         }
      }

      return null;
   }

   private void steer(Vec3 target, double speed, double response, boolean keepClear) {
      DragonEntity d = this.dragon;
      Vec3 to = target.subtract(d.position());
      double length = to.length();
      Vec3 desired = length < 0.001 ? Vec3.ZERO : to.scale(Math.min(speed, length * 0.25) / length);
      Vec3 apart = this.separation();
      if (apart != Vec3.ZERO) {
         // 2.0: steer away from dragons that are too close (weaker on the last metres of a landing)
         double weight = keepClear ? 1.0 : Mth.clamp(length / 8.0, 0.0, 1.0);
         desired = desired.add(apart.scale(Math.max(0.12, speed) * weight));
      }

      if (keepClear) {
         boolean blocked = d.horizontalCollision || this.blockedAhead(desired);
         if (blocked) {
            desired = new Vec3(desired.x * 0.4, Math.max(desired.y, 0.4), desired.z * 0.4);
         } else if (d.heightAboveGround(4.0) < 3.0 && desired.y < 0.15) {
            desired = new Vec3(desired.x, 0.15, desired.z);
         }
      }

      desired = new Vec3(desired.x, Mth.clamp(desired.y, -0.35, 0.45), desired.z);
      Vec3 velocity = d.getDeltaMovement();
      velocity = velocity.add(desired.subtract(velocity).scale(response));
      d.setDeltaMovement(velocity);
      float yaw;
      if (velocity.horizontalDistanceSqr() > 0.004) {
         yaw = (float)(Mth.atan2(velocity.z, velocity.x) * (180.0 / Math.PI)) - 90.0F;
      } else {
         Vec3 look = this.owner.position().subtract(d.position());
         yaw = (float)(Mth.atan2(look.z, look.x) * (180.0 / Math.PI)) - 90.0F;
      }

      d.setYRot(Mth.approachDegrees(d.getYRot(), yaw, 6.0F));
      d.yBodyRot = d.getYRot();
      d.yHeadRot = d.getYRot();
      d.setXRot(0.0F);
   }

   private boolean blockedAhead(Vec3 desired) {
      DragonEntity d = this.dragon;
      Vec3 flat = new Vec3(desired.x, 0.0, desired.z);
      if (flat.lengthSqr() < 1.0E-4) {
         return false;
      } else {
         Vec3 dir = flat.normalize();
         double reach = d.getBbWidth() * 0.5 + 4.0;

         for (double y : new double[]{0.4, d.getBbHeight() * 0.6}) {
            Vec3 from = d.position().add(0.0, y, 0.0);
            if (d.level().clip(new ClipContext(from, from.add(dir.scale(reach)), Block.COLLIDER, Fluid.NONE, d)).getType() != Type.MISS) {
               return true;
            }
         }

         return false;
      }
   }

   private void catchUp(boolean viaAir) {
      DragonEntity d = this.dragon;
      LivingEntity owner = this.owner;
      boolean moved = false;
      if (viaAir && this.canFly()) {
         Vec3 heading = this.heading(owner);

         for (double back = 24.0; back >= 12.0 && !moved; back -= 4.0) {
            Vec3 spot = owner.position().add(heading.scale(-back)).add(0.0, 5.0, 0.0);
            BlockPos column = BlockPos.containing(spot);
            if (d.level().hasChunkAt(column)
               && !(spot.y < d.level().getHeight(Types.MOTION_BLOCKING, column.getX(), column.getZ()) + 2.0)
               && d.level().noCollision(d, d.getBoundingBox().move(spot.subtract(d.position())))) {
               d.teleportTo(spot.x, spot.y, spot.z);
               d.setAiFlying(true);
               d.setFlying(true);
               d.setDeltaMovement(this.ownerVel);
               DragonEntity.markMoved(d);
               this.setMode(DragonFollowGoal.Mode.FLY);
               moved = true;
            }
         }
      }

      if (!moved) {
         Vec3 before = d.position();
         d.tryToTeleportToOwner();
         boolean put = d.position().distanceToSqr(before) > 4.0;
         if (!viaAir || put || d.onGround() || d.isInWater() || !this.canFly()) {
            d.setAiFlying(false);
            d.setFlying(false);
            this.setMode(DragonFollowGoal.Mode.WALK);
         } else {
            // 2.0.6: far behind, in the air, and there is nowhere to put it: it used to stop flying every tick - and
            // fell, over whatever was under it. It flies on after its owner.
            d.setAiFlying(true);
            d.setFlying(true);
            if (this.mode != DragonFollowGoal.Mode.FLY) {
               this.setMode(DragonFollowGoal.Mode.FLY);
            }

            this.tickFly();
         }
      }

      this.bestDistance = d.distanceTo(owner);
      this.noProgressTicks = 0;
      this.failedPaths = 0;
      this.recalcPath = 0;
   }

   private void setLanding(Vec3 spot) {
      this.landing = spot;
      this.dragon.landingClaim = spot;
   }

   /** 2.0: which place this dragon has among all dragons that follow the same owner (stable order by UUID). */
   private void updateSlot() {
      if (--this.slotTicks <= 0) {
         this.slotTicks = 20;
         DragonEntity d = this.dragon;
         LivingEntity owner = this.owner;
         List<DragonEntity> pack = d.level().getEntitiesOfClass(DragonEntity.class, owner.getBoundingBox().inflate(128.0), o -> o == d || o.isFollower(owner));
         int before = 0;

         for (DragonEntity other : pack) {
            if (other != d && other.getUUID().compareTo(d.getUUID()) < 0) {
               before++;
            }
         }

         this.slot = before;
         this.slotCount = Math.max(1, pack.size());
      }
   }

   private double slotAngle() {
      return Math.PI * 2.0 * this.slot / Math.max(1, this.slotCount);
   }

   /** 2.0: this dragon's own place on a ring around the owner. */
   private Vec3 groundSpot() {
      DragonEntity d = this.dragon;
      double radius = Math.max(6.0 + d.getBbWidth(), this.slotCount * 8.0 / (Math.PI * 2.0));
      double angle = this.slotAngle();
      return this.owner.position().add(Math.cos(angle) * radius, 0.0, Math.sin(angle) * radius);
   }

   private boolean crowded() {
      DragonEntity d = this.dragon;

      for (DragonEntity other : d.level().getEntitiesOfClass(DragonEntity.class, d.getBoundingBox().inflate(8.0, 3.0, 8.0), o -> o != d && o.isAlive() && !o.isFlying())) {
         double dx = other.getX() - d.getX();
         double dz = other.getZ() - d.getZ();
         if (dx * dx + dz * dz < Mth.square(DragonEntity.personalSpace(d, other))) {
            return true;
         }
      }

      return false;
   }

   private static boolean taken(DragonEntity d, Vec3 spot, List<DragonEntity> others) {
      for (DragonEntity other : others) {
         double keep = DragonEntity.personalSpace(d, other) + 1.5;
         Vec3 claim = other.landingClaim;
         if (claim != null && horizontalSqr(claim, spot) < keep * keep) {
            return true;
         }

         if (!other.isFlying() && Math.abs(other.getY() - spot.y) < 6.0 && horizontalSqr(other.position(), spot) < keep * keep) {
            return true;
         }
      }

      return false;
   }

   private static double horizontalSqr(Vec3 a, Vec3 b) {
      double dx = a.x - b.x;
      double dz = a.z - b.z;
      return dx * dx + dz * dz;
   }

   /** 2.0: a push away from flying dragons that are closer than a wingspan (the owner's mount included). */
   private Vec3 separation() {
      DragonEntity d = this.dragon;
      if (--this.nearTicks <= 0) {
         this.nearTicks = 4;
         this.near = d.level().getEntitiesOfClass(DragonEntity.class, d.getBoundingBox().inflate(18.0), o -> o != d && o.isAlive() && o.isFlying());
      }

      if (this.near.isEmpty()) {
         return Vec3.ZERO;
      }

      double x = 0.0;
      double y = 0.0;
      double z = 0.0;

      for (DragonEntity other : this.near) {
         if (other.isAlive() && other.isFlying()) {
            Vec3 away = d.position().subtract(other.position());
            double keep = 7.0 + d.getBbWidth() + other.getBbWidth();
            double dist = away.length();
            if (dist < keep) {
               if (dist < 0.05) {
                  double angle = this.slotAngle() + d.getId();
                  away = new Vec3(Math.cos(angle), 0.4, Math.sin(angle));
                  dist = 1.0;
               }

               double force = (1.0 - dist / keep) * 1.6 / dist;
               x += away.x * force;
               y += away.y * force * 0.6;
               z += away.z * force;
            }
         }
      }

      return x == 0.0 && y == 0.0 && z == 0.0 ? Vec3.ZERO : new Vec3(x, y, z);
   }

   private void setMode(DragonFollowGoal.Mode mode) {
      this.mode = mode;
      this.modeTicks = 0;
   }

   private boolean canFly() {
      // 2.0.6: not under a ceiling of the world (the Nether). The flight goes by the height of the surface - there the
      // bedrock roof: a following dragon rose to the roof, found no place to land, and was dropped where it was, over
      // the lava. There it follows on foot and is put beside its owner like any pet.
      return !this.dragon.isBaby() && !this.dragon.level().dimensionType().hasCeiling();
   }

   private static double surfaceAt(Entity entity) {
      return entity.level().getHeight(Types.MOTION_BLOCKING, entity.getBlockX(), entity.getBlockZ());
   }

   private static boolean underOpenSky(Entity entity) {
      return entity.getY() >= entity.level().getHeight(Types.MOTION_BLOCKING_NO_LEAVES, entity.getBlockX(), entity.getBlockZ()) - 1.0;
   }

   private static double horizontalDistance(Entity a, Entity b) {
      double dx = a.getX() - b.getX();
      double dz = a.getZ() - b.getZ();
      return Math.sqrt(dx * dx + dz * dz);
   }

   private Vec3 heading(LivingEntity owner) {
      Vec3 flat = new Vec3(this.ownerVel.x, 0.0, this.ownerVel.z);
      if (flat.lengthSqr() < 0.01) {
         flat = new Vec3(owner.getLookAngle().x, 0.0, owner.getLookAngle().z);
      }

      return flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
   }

   public static boolean isAirborne(LivingEntity owner) {
      if (owner.isFallFlying()) {
         return true;
      } else if (owner instanceof Player player && player.getAbilities().flying) {
         return true;
      } else {
         Entity vehicle = owner.getVehicle();
         if (vehicle instanceof DragonEntity mount) {
            return mount.isFlying();
         } else {
            Entity body = (Entity)(vehicle != null ? vehicle : owner);
            if (!body.onGround() && !body.isInWater()) {
               Vec3 from = body.position();
               return body.level().clip(new ClipContext(from, from.add(0.0, -5.0, 0.0), Block.COLLIDER, Fluid.ANY, body)).getType() == Type.MISS;
            } else {
               return false;
            }
         }
      }
   }

   private static enum Mode {
      WALK,
      FLY,
      LAND;
   }
}
