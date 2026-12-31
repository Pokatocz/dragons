package com.pokato.skywyrms.rig3;

import com.pokato.skywyrms.anim.AnimMath;
import com.pokato.skywyrms.anim.AnimState;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2.0: one dragon posed for one frame - everything of it that is not drawing: the yaw the body is drawn with, the clips
 * (Rig3Animator), the springs of tail and neck (Rig3Springs), the paws held on the ground (Rig3Feet), how far the wing
 * skins bulge, how fast the body rises. It keeps what one dragon carries from frame to frame.
 * The game's layer (DragonRig3Layer) calls it and draws what comes out. The lab (tools/dragonlab/javatest/AnimLab) calls
 * the very same code for a made-up dragon, so what is checked there is what the game draws. Nothing of the game may
 * appear in this file.
 */
public final class Rig3Frame {
   private static final float DEG = (float)(Math.PI / 180.0);
   public final Rig3Feet feet;
   /** tail, neck and wing skin: springs with a memory */
   public final Rig3Springs springs = new Rig3Springs();
   /** the yaw the dragon is drawn with (degrees), and how far the game's body yaw is ahead of it */
   public float yaw = Float.NaN;
   public float lag;
   /** ticks since the frame before (0 in the first), the age of this frame and of the one before */
   public float dt;
   public float age;
   public float ageBefore = Float.NaN;
   /** how high the body was drawn in the frame before (blocks), and how fast it rose then (blocks a tick) */
   public double heightWas = Double.NaN;
   public float rising;
   /** how far each wing skin bulges in this frame */
   public final float[] skinBulge = new float[2];
   /** blocks per model unit in this frame */
   public float blocksPerUnit;
   private final Rig3Data data;
   /** the bones the springs move (tail 1-7; neck 1-3 and the head; the hand of each wing) */
   private final int[] tailBones = new int[7];
   private final int[] neckBones = new int[4];
   private final int[] handBones = new int[2];
   private final int[] wingBones = new int[2];
   private final int chestBone;
   private final Vector3f tmp = new Vector3f();
   private final Vector3f tmp2 = new Vector3f();
   /**
    * The guard against snaps. What the clips and the springs ask of a bone in this frame is compared with what they
    * asked in the frame before: when it has turned further than that bone ever does in a tick of the approved rides
    * (Rig3Data.slewRot), the bone is not drawn there at once - it is drawn where it was, and the difference dies away
    * over a few ticks (ease in, ease out; long enough that it is no faster than the limit). Nothing is changed as long
    * as nothing snaps: the approved rides come out the same to the last bit. It catches what nobody thought of - a
    * landing clip cut off by a take-off, a dive into the ground, an idle act ended by a fright.
    * guard = false draws every bone exactly where it is asked (-Dskywyrms.rig3.guard=off in the game, to compare).
    */
   public boolean guard = true;
   /** how often the guard has stepped in for this dragon (bones times snaps) */
   public int guarded;
   /** the bone it stepped in for last (-1: never yet) and what for (0 its turn, 1 its shift, 2 a leg after the paws were
    *  put down), with the degrees or units a tick it was asked for and its limit: for the log of the game test */
   public int guardedBone = -1;
   public int guardedFor;
   public float guardedAsked;
   public float guardedLimit;
   private final Quaternionf[] asked;
   private final Quaternionf[] off;
   private final float[] offT;
   private final float[] offN;
   private final float[] askedPos;
   private final float[] offPos;
   private final float[] offPosT;
   private final float[] offPosN;
   private boolean guardHas;
   private final Quaternionf q1 = new Quaternionf();
   private final Quaternionf q2 = new Quaternionf();
   private final Vector3f euler = new Vector3f();

   private static float smooth(float t) {
      t = AnimMath.clamp(t, 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static float between(Quaternionf a, Quaternionf b) {
      return (float)Math.toDegrees(2.0 * Math.acos(Math.min(1.0F, Math.abs(a.dot(b)))));
   }

   private void note(int bone, int what, float asked, float limit) {
      this.guardedBone = bone;
      this.guardedFor = what;
      this.guardedAsked = asked;
      this.guardedLimit = limit;
   }

   private void guard(Rig3Pose pose, float dt) {
      float[] slewRot = this.data.slewRot, slewPos = this.data.slewPos;
      if (!this.guard || slewRot == null) {
         this.guardHas = false;
         return;
      }
      boolean fresh = !this.guardHas || dt <= 0.0F || dt >= 5.0F;
      this.guardHas = true;
      for (int b = 0; b < this.asked.length; b++) {
         int i = b * 3;
         Quaternionf now = this.q1.rotationZYX(pose.rot[i + 2] * DEG, pose.rot[i + 1] * DEG, pose.rot[i] * DEG);
         if (fresh) {
            this.asked[b].set(now);
            this.offN[b] = 0.0F;
            this.offPosN[b] = 0.0F;
            System.arraycopy(pose.pos, i, this.askedPos, i, 3);
            continue;
         }
         // ---- the turn of the bone
         float left = this.offN[b] > 0.0F ? 1.0F - smooth(this.offT[b] / this.offN[b]) : 0.0F; // how much of an old difference is still drawn
         float jump = between(this.asked[b], now);
         if (jump > slewRot[b] * dt) {
            // drawn in the frame before: asked-then * what was left of the difference-then. Kept: now * off = that.
            this.q2.set(this.asked[b]);
            if (left > 0.0F) {
               this.q2.mul(new Quaternionf().slerp(this.off[b], left));
            }
            this.off[b].set(now).conjugate().mul(this.q2);
            float all = between(now, this.q2);
            this.offN[b] = AnimMath.clamp(1.5F * all / slewRot[b], 3.0F, 16.0F);
            this.offT[b] = 0.0F;
            this.guarded++;
            this.note(b, 0, jump / dt, slewRot[b]);
         }
         this.asked[b].set(now);
         if (this.offN[b] > 0.0F) {
            this.offT[b] += dt;
            float keep = 1.0F - smooth(this.offT[b] / this.offN[b]);
            if (keep <= 0.0F) {
               this.offN[b] = 0.0F;
            } else {
               now.mul(this.q2.identity().slerp(this.off[b], keep)).getEulerAnglesZYX(this.euler);
               pose.rot[i] = this.euler.x / DEG;
               pose.rot[i + 1] = this.euler.y / DEG;
               pose.rot[i + 2] = this.euler.z / DEG;
            }
         }
         // ---- and its shift (the body going up and down)
         float dx = pose.pos[i] - this.askedPos[i], dy = pose.pos[i + 1] - this.askedPos[i + 1], dz = pose.pos[i + 2] - this.askedPos[i + 2];
         float leftPos = this.offPosN[b] > 0.0F ? 1.0F - smooth(this.offPosT[b] / this.offPosN[b]) : 0.0F;
         if ((float)Math.sqrt(dx * dx + dy * dy + dz * dz) > slewPos[b] * dt) {
            float all = 0.0F;
            for (int c = 0; c < 3; c++) {
               this.offPos[i + c] = this.askedPos[i + c] + this.offPos[i + c] * leftPos - pose.pos[i + c];
               all += this.offPos[i + c] * this.offPos[i + c];
            }
            this.offPosN[b] = AnimMath.clamp(1.5F * (float)Math.sqrt(all) / slewPos[b], 3.0F, 16.0F);
            this.offPosT[b] = 0.0F;
            this.guarded++;
            this.note(b, 1, (float)Math.sqrt(dx * dx + dy * dy + dz * dz) / dt, slewPos[b]);
         }
         System.arraycopy(pose.pos, i, this.askedPos, i, 3);
         if (this.offPosN[b] > 0.0F) {
            this.offPosT[b] += dt;
            float keep = 1.0F - smooth(this.offPosT[b] / this.offPosN[b]);
            if (keep <= 0.0F) {
               this.offPosN[b] = 0.0F;
            } else {
               pose.pos[i] += this.offPos[i] * keep;
               pose.pos[i + 1] += this.offPos[i + 1] * keep;
               pose.pos[i + 2] += this.offPos[i + 2] * keep;
            }
         }
      }
   }

   /**
    * The same guard once more, for the legs alone, after the paws were put on the ground (Rig3Feet). Rig3Feet takes the
    * legs over from the clips, and gives them back, in one frame - which is nothing when both have them in the same
    * place (a take-off, a landing as the clips mean them), and a snap when they do not (a take-off begun in the middle
    * of a landing). Here a leg bone is compared, against its parent, with where it was a frame before, as it will be
    * drawn; one that snaps is turned back about its joint and let go slowly, and what hangs on it goes with it. While
    * that lasts the paw is not exactly on its place - it was about to jump anyway.
    * Only while the dragon is leaving the ground or coming back to it (watch). A dragon that walks is left alone: on
    * stairs and over blocks Rig3Feet moves a leg faster than it ever does on the flat ground the limits were measured
    * on - held back there, a paw was drawn a block deep in the stairs (the game test, 4 Dec).
    */
   private void guardLegs(Rig3Pose pose, float dt, boolean watch) {
      float[] slewRot = this.data.slewRot;
      if (!this.guard || slewRot == null) {
         this.legsHas = false;
         return;
      }
      boolean fresh = !this.legsHas || dt <= 0.0F || dt >= 5.0F;
      this.legsHas = true;
      for (int b : this.legBones) {
         int parent = this.data.parent[b];
         Matrix4f carried = this.fixed[parent] ? this.fix[parent] : null; // what a bone further up was turned back by
         Matrix4f world = pose.world[b];
         if (carried != null) {
            carried.mul(world, world);
         }
         this.fixed[b] = false;
         Quaternionf now = pose.world[parent].getNormalizedRotation(this.q2).conjugate().mul(world.getNormalizedRotation(this.q1));
         if (fresh) {
            this.legAsked[b].set(now);
            this.legOffN[b] = 0.0F;
            continue;
         }
         float left = this.legOffN[b] > 0.0F ? 1.0F - smooth(this.legOffT[b] / this.legOffN[b]) : 0.0F;
         if (watch && between(this.legAsked[b], now) > slewRot[b] * dt) {
            Quaternionf drawn = new Quaternionf(this.legAsked[b]);
            if (left > 0.0F) {
               drawn.mul(new Quaternionf().slerp(this.legOff[b], left));
            }
            this.legOff[b].set(now).conjugate().mul(drawn);
            this.legOffN[b] = AnimMath.clamp(1.5F * between(now, drawn) / slewRot[b], 3.0F, 16.0F);
            this.legOffT[b] = 0.0F;
            this.guarded++;
            this.note(b, 2, between(drawn, now) / dt, slewRot[b]);
         }
         this.legAsked[b].set(now);
         float keep = 0.0F;
         if (this.legOffN[b] > 0.0F) {
            this.legOffT[b] += dt;
            keep = 1.0F - smooth(this.legOffT[b] / this.legOffN[b]);
            if (keep <= 0.0F) {
               this.legOffN[b] = 0.0F;
            }
         }
         if (keep > 0.0F) {
            // turned by what is left of the difference, about the bone's own joint: in the axes of the model that is
            // R * left * R^-1 about where the joint is
            Quaternionf turn = world.getNormalizedRotation(new Quaternionf());
            turn.mul(this.q2.identity().slerp(this.legOff[b], keep)).mul(world.getNormalizedRotation(this.q1).conjugate());
            world.transformPosition(this.tmp.set(this.data.pivot[b * 3], this.data.pivot[b * 3 + 1], this.data.pivot[b * 3 + 2]));
            Matrix4f about = this.fix[b].rotationAround(turn, this.tmp.x, this.tmp.y, this.tmp.z);
            about.mul(world, world);
            if (carried != null) {
               about.mul(carried);
            }
            this.fixed[b] = true;
         } else if (carried != null) {
            this.fix[b].set(carried);
            this.fixed[b] = true;
         }
      }
   }

   /** the bones of the four legs, parents first; what each was turned back by in this frame (for what hangs on it) */
   private final int[] legBones;
   private final Matrix4f[] fix;
   private final boolean[] fixed;
   private final Quaternionf[] legAsked;
   private final Quaternionf[] legOff;
   private final float[] legOffT;
   private final float[] legOffN;
   private boolean legsHas;

   public Rig3Frame(Rig3Data data) {
      this.data = data;
      this.feet = new Rig3Feet(data);
      int bones = data.boneNames.length;
      boolean[] leg = new boolean[bones];
      int legs = 0;
      for (int b = 0; b < bones; b++) { // (bones are stored parents first)
         String name = data.boneNames[b];
         leg[b] = name.startsWith("arm_") || name.startsWith("thigh_") || data.parent[b] >= 0 && leg[data.parent[b]];
         legs += leg[b] ? 1 : 0;
      }
      this.legBones = new int[legs];
      this.fix = new Matrix4f[bones];
      this.fixed = new boolean[bones];
      this.legAsked = new Quaternionf[bones];
      this.legOff = new Quaternionf[bones];
      this.legOffT = new float[bones];
      this.legOffN = new float[bones];
      for (int b = 0, k = 0; b < bones; b++) {
         if (leg[b]) {
            this.legBones[k++] = b;
            this.fix[b] = new Matrix4f();
            this.legAsked[b] = new Quaternionf();
            this.legOff[b] = new Quaternionf();
         }
      }
      this.asked = new Quaternionf[bones];
      this.off = new Quaternionf[bones];
      for (int b = 0; b < bones; b++) {
         this.asked[b] = new Quaternionf();
         this.off[b] = new Quaternionf();
      }
      this.offT = new float[bones];
      this.offN = new float[bones];
      this.askedPos = new float[bones * 3];
      this.offPos = new float[bones * 3];
      this.offPosT = new float[bones];
      this.offPosN = new float[bones];
      for (int i = 0; i < 7; i++) {
         this.tailBones[i] = data.bone("tail" + (i + 1));
      }
      for (int i = 0; i < 4; i++) {
         this.neckBones[i] = data.bone(i < 3 ? "neck" + (i + 1) : "head");
      }
      this.handBones[0] = data.bone("hand_r");
      this.handBones[1] = data.bone("hand_l");
      this.wingBones[0] = data.bone("wing_r");
      this.wingBones[1] = data.bone("wing_l");
      this.chestBone = data.bone("chest");
   }

   /**
    * Poses `pose` for the frame at `age` ticks: the dragon stands at (x, y, z) blocks, the game has its body turned to
    * bodyRot degrees, it is ageScale of a grown one, `ground` is the top of the ground under a place (null: flat, at y).
    * springsOn false draws tail, neck and skin without a memory (the animator must then have its own tail lag on).
    */
   public void pose(Rig3Animator animator, Rig3Pose pose, AnimState a, double x, double y, double z, float bodyRot, float age, float ageScale,
      Rig3Feet.Ground ground, boolean springsOn) {
      // the body yaw reaches the client in steps of a few ticks; the dragon is drawn with a yaw that follows them smoothly
      float dt = Float.isNaN(this.yaw) ? 0.0F : AnimMath.clamp(age - this.age, 0.0F, 5.0F);
      float yawWas = this.yaw;
      this.ageBefore = this.age;
      this.age = age;
      this.dt = dt;
      if (Float.isNaN(this.yaw) || dt >= 5.0F) {
         this.yaw = bodyRot;
      } else {
         float most = AnimMath.lerp(a.fly, 5.0F, 90.0F) * dt; // on the ground the paws have to keep up with the turn
         this.yaw += AnimMath.clamp(AnimMath.wrapDegrees(bodyRot - this.yaw) * (1.0F - (float)Math.exp(-dt / AnimMath.lerp(a.fly, 3.0F, 0.5F))), -most, most);
         this.yaw = bodyRot - AnimMath.clamp(AnimMath.wrapDegrees(bodyRot - this.yaw), -45.0F, 45.0F);
      }
      this.lag = AnimMath.wrapDegrees(bodyRot - this.yaw);
      float headYaw = a.headYaw;
      a.headYaw += this.lag * DEG; // the head still looks where the game says
      animator.animate(pose, a);
      a.headYaw = headYaw;
      // tail and neck come after the body late and swing past: springs, pushed by how the turning and the rising change
      // (how fast the body rises is taken from where it was DRAWN in the last two frames: on stairs the entity jumps a
      // block in a tick, the body that is drawn does not)
      float turning = Float.isNaN(yawWas) || dt <= 0.0F ? 0.0F : AnimMath.wrapDegrees(this.yaw - yawWas) / dt;
      float flying = AnimMath.clamp(a.fly, 0.0F, 1.0F);
      if (springsOn) {
         this.springs.bones(pose, this.tailBones, this.neckBones, Float.isNaN(yawWas) ? 5.0F : dt, turning, this.rising, flying * flying * (3.0F - 2.0F * flying));
      }
      this.guard(pose, dt);
      animator.bite(pose, a);
      pose.solve();
      this.blocksPerUnit = this.data.scale * ageScale / 16.0F;
      this.feet.hold(pose, x, y, z, this.yaw, this.blocksPerUnit, a.fly < 0.3F, age, a.gait, this.data.duty(a.run), this.data.distance(a.run),
         Math.abs(a.run - Math.round(a.run)) > 0.02F, ground, a.sit);
      this.guardLegs(pose, dt, a.fly > 0.02F);
      // the wing skins bulge against the way the wings move (a spring again: it flutters when a stroke ends)
      for (int side = 0; side < 2; side++) {
         int hand = this.handBones[side];
         int wing = this.wingBones[side];
         if (hand >= 0 && wing >= 0) {
            pose.point(hand, this.data.pivot[hand * 3], this.data.pivot[hand * 3 + 1], this.data.pivot[hand * 3 + 2], this.tmp);
            pose.point(wing, this.data.pivot[wing * 3], this.data.pivot[wing * 3 + 1], this.data.pivot[wing * 3 + 2], this.tmp2);
            this.skinBulge[side] = this.springs.skin(side, this.tmp.y, this.tmp.distance(this.tmp2), Float.isNaN(yawWas) ? 5.0F : dt);
         }
      }
      if (this.chestBone >= 0) {
         pose.point(this.chestBone, this.data.pivot[this.chestBone * 3], this.data.pivot[this.chestBone * 3 + 1], this.data.pivot[this.chestBone * 3 + 2], this.tmp);
         double height = y + this.tmp.y * this.blocksPerUnit;
         this.rising = Double.isNaN(this.heightWas) || dt <= 0.0F || dt >= 5.0F ? 0.0F : (float)AnimMath.clamp((height - this.heightWas) / dt, -1.5, 1.5);
         if (dt > 0.0F || Double.isNaN(this.heightWas)) {
            this.heightWas = height;
         }
      }
   }
}
