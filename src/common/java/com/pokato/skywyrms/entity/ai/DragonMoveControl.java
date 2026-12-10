package com.pokato.skywyrms.entity.ai;

import com.pokato.skywyrms.entity.DragonEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * 2.0: how a dragon walks along a path. The game points a mob at the next path node, which is a block or two away, so
 * its heading swings with every node and may flip by 90 degrees in one tick. Nobody notices on a pig; a dragon fifteen
 * blocks long visibly wags. So on the ground the dragon steers at a point a few blocks further along its path, turns no
 * faster than a big animal can, and slows down while it is still turning.
 */
public class DragonMoveControl extends MoveControl {
   /** blocks */
   private static final double LOOK_AHEAD = 4.0;
   /** degrees per tick */
   private static final float MAX_TURN = 4.0F;
   /** a path node nearer than this (blocks) is not steered at */
   private static final double NEAR = 1.6;
   private final DragonEntity dragon;
   /** ticks left of steering the game's way, after bumping into something */
   private int blocked;

   public DragonMoveControl(DragonEntity dragon) {
      super(dragon);
      this.dragon = dragon;
   }

   @Override
   public void tick() {
      if (this.operation != MoveControl.Operation.MOVE_TO || this.dragon.isFlying() || this.dragon.isInWater()) {
         super.tick();
         return;
      }
      float from = this.mob.yBodyRot;
      super.tick(); // speed, steps and jumps as always; the heading is decided below
      if (this.mob.horizontalCollision) {
         this.blocked = 30;
      } else if (this.blocked > 0) {
         this.blocked--;
      }
      double tx = this.wantedX;
      double tz = this.wantedZ;
      Vec3 aim = this.blocked > 0 ? null : this.aim();
      if (aim != null) {
         tx = aim.x;
         tz = aim.z;
      }
      double dx = tx - this.mob.getX();
      double dz = tz - this.mob.getZ();
      if (aim == null && dx * dx + dz * dz < NEAR * NEAR) {
         // The node is almost under the dragon (the game takes a wide mob to it until it has dropped off a step or
         // climbed one): the way to it may point anywhere, even back. Head for the node after it, or just keep going.
         Vec3 beyond = this.beyond();
         dx = beyond == null ? 0.0 : beyond.x - this.mob.getX();
         dz = beyond == null ? 0.0 : beyond.z - this.mob.getZ();
      }
      float yaw = from;
      float off = 0.0F;
      if (dx * dx + dz * dz > 1.0E-3) {
         float want = (float)(Mth.atan2(dz, dx) * 180.0F / (float)Math.PI) - 90.0F;
         yaw = from + Mth.clamp(Mth.wrapDegrees(want - from) * 0.3F, -MAX_TURN, MAX_TURN);
         off = Math.abs(Mth.wrapDegrees(want - yaw));
      }
      this.mob.setYRot(yaw);
      this.mob.yBodyRot = yaw;
      // still facing elsewhere: creep while turning, walk once it points the right way
      this.mob.setZza(this.mob.zza * Mth.clamp(1.0F - (off - 25.0F) / 50.0F, 0.2F, 1.0F));
   }

   /** where the dragon stands at the path node after the one it is walking to; null when there is none */
   private Vec3 beyond() {
      Path path = this.mob.getNavigation().getPath();
      if (path == null || path.isDone() || path.getNextNodeIndex() + 1 >= path.getNodeCount()) {
         return null;
      }
      return path.getEntityPosAtNode(this.mob, path.getNextNodeIndex() + 1);
   }

   /** a point LOOK_AHEAD blocks further along the path; only over level ground - steps and jumps are taken head on */
   private Vec3 aim() {
      Path path = this.mob.getNavigation().getPath();
      if (path == null || path.isDone()) {
         return null;
      }
      int i = path.getNextNodeIndex();
      int level = path.getNode(i).y;
      if (Math.abs(level - this.mob.getY()) > 0.6) {
         return null;
      }
      double px = this.mob.getX();
      double pz = this.mob.getZ();
      double left = LOOK_AHEAD;
      for (; i < path.getNodeCount() && path.getNode(i).y == level; i++) {
         Vec3 node = path.getEntityPosAtNode(this.mob, i);
         double dx = node.x - px;
         double dz = node.z - pz;
         double d = Math.sqrt(dx * dx + dz * dz);
         if (d >= left) {
            return new Vec3(px + dx / d * left, node.y, pz + dz / d * left);
         }
         left -= d;
         px = node.x;
         pz = node.z;
      }
      return left < LOOK_AHEAD ? new Vec3(px, this.mob.getY(), pz) : null;
   }
}
