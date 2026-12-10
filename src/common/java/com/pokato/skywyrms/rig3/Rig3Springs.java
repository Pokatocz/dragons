package com.pokato.skywyrms.rig3;

/**
 * What hangs on a rig 3 dragon and has a weight of its own: the tail, the neck and the skin of the wings. Each is a
 * spring with a memory (one Rig3Springs per dragon): it comes after the body late, swings past and settles - when a
 * turn begins or ends, at the leap of a take-off, at touchdown, when a wing stops at the end of a stroke.
 * <p>
 * The springs are driven by how the body really moves as it is drawn - how fast it turns, how fast it rises - and not
 * by values that were smoothed before (a spring that follows a smooth value never swings). In a steady movement they
 * end up where the stateless code before them put these parts (Rig3Animator with tailLag: the tail trailing out of a
 * turn and behind a climb), so what was approved looks the same - the way there and back is new.
 * <p>
 * Angles in degrees, time in ticks; every frame is worked through in steps of a fifth of a tick at most, so the frame
 * rate does not change what the springs do (springs_check.py).
 */
public final class Rig3Springs {
   /** tail, root to tip: how stiff (1 / tick squared: one swing takes 11 ticks at the root, 17 at the tip) */
   private static final float[] TAIL_K = {0.30F, 0.27F, 0.24F, 0.21F, 0.18F, 0.16F, 0.14F};
   /** how fast a swing dies (1 = no swing back at all; 0.38 = it swings a quarter past) */
   private static final float TAIL_DAMP = 0.38F;
   /** degrees a tick a part of the tail is thrown down when the body starts to rise by one block a tick */
   private static final float[] TAIL_JOLT = {1.5F, 2.5F, 3.5F, 4.5F, 5.5F, 6.5F, 8.0F};
   private static final float TAIL_MOST = 14.0F;
   private static final float NECK_K = 0.5F;
   private static final float NECK_DAMP = 0.55F;
   /** degrees a tick the neck stays behind when the body's turning changes by a degree a tick; dips when the rising changes by a block a tick */
   private static final float NECK_KEEP = 0.5F;
   private static final float NECK_JOLT = 6.0F;
   private static final float NECK_MOST = 6.0F;
   /** how the neck's swing is shared out over its three parts; the head turns back by HEAD_BACK of it and keeps looking where it looked */
   private static final float[] NECK_SHARE = {0.40F, 0.35F, 0.25F};
   private static final float HEAD_BACK = 0.85F;
   /** wing skin: units it bulges for a wing moving one unit a tick against it, the most it bulges, one swing in 5 ticks, a light damping (it flutters) */
   private static final float SKIN_GAIN = 0.45F;
   private static final float SKIN_MOST = 2.5F;
   private static final float SKIN_K = 1.6F;
   private static final float SKIN_DAMP = 0.35F;
   /** from the wing's root to its wrist (units): the skin of a folded wing (11) hangs slack and does not bulge, from half open on it does */
   private static final float SKIN_FOLDED = 14.0F;
   private static final float SKIN_OPEN = 26.0F;
   private static final float STEP = 0.2F;

   private final float[] tailYaw = new float[7];
   private final float[] tailYawV = new float[7];
   private final float[] tailPitch = new float[7];
   private final float[] tailPitchV = new float[7];
   private float neckYaw;
   private float neckYawV;
   private float neckPitch;
   private float neckPitchV;
   private final float[] skin = new float[2];
   private final float[] skinV = new float[2];
   private final float[] wingY = new float[2];
   private final boolean[] wingSeen = new boolean[2];
   private float turnWas = Float.NaN;
   private float riseWas = Float.NaN;

   private static float clamp(float x, float most) {
      return Math.max(-most, Math.min(most, x));
   }

   /** where part i of the tail ends up in a steady turn (the same numbers as Rig3Animator's stateless lag) */
   private static float trail(int i) {
      return 0.6F + 0.25F * i;
   }

   /**
    * Tail and neck, before the pose is solved. dt: ticks since the frame before (5 or more: a dragon seen for the first
    * time or again after a while - everything is put where it belongs, at rest); turn: how fast the body turns as it
    * is drawn (degrees a tick, + = its heading grows: a turn to the right); rise: how fast the body goes up (blocks a
    * tick); fly: 0 on the ground .. 1 in the air.
    */
   public void bones(Rig3Pose pose, int[] tail, int[] neck, float dt, float turn, float rise, float fly) {
      // (a turn to the right: the rear swings left and the tail, staying behind, is to the right of the body - +Y for a
      // part that points backwards. A climb: the tail trails down, +X.)
      float yawTo = clamp(turn / 6.0F, 1.0F) * (3.0F * fly + 2.0F);
      float pitchTo = clamp(rise / 0.5F, 1.0F) * 2.2F * fly;
      if (dt <= 0.0F && !Float.isNaN(this.turnWas)) {
         // the same moment drawn again (the game is paused, or draws the dragon twice): as it was
      } else if (Float.isNaN(this.turnWas) || dt >= 5.0F) {
         this.turnWas = turn;
         this.riseWas = rise;
         for (int i = 0; i < 7; i++) {
            this.tailYaw[i] = yawTo * trail(i);
            this.tailPitch[i] = pitchTo * trail(i);
            this.tailYawV[i] = this.tailPitchV[i] = 0.0F;
         }
         this.neckYaw = this.neckYawV = this.neckPitch = this.neckPitchV = 0.0F;
      } else {
         // what changed in the body's movement since the last frame is a push: the parts keep going as they went
         float dTurn = clamp(turn - this.turnWas, 8.0F);
         float dRise = clamp(rise - this.riseWas, 0.8F);
         this.turnWas = turn;
         this.riseWas = rise;
         for (int i = 0; i < 7; i++) {
            this.tailPitchV[i] += dRise * TAIL_JOLT[i];
         }
         this.neckYawV += dTurn * NECK_KEEP;
         this.neckPitchV -= dRise * NECK_JOLT;
         int steps = Math.max(1, (int)Math.ceil(dt / STEP));
         float h = dt / steps;
         for (int s = 0; s < steps; s++) {
            for (int i = 0; i < 7; i++) {
               float c = 2.0F * TAIL_DAMP * (float)Math.sqrt(TAIL_K[i]);
               this.tailYawV[i] += (TAIL_K[i] * (yawTo * trail(i) - this.tailYaw[i]) - c * this.tailYawV[i]) * h;
               this.tailYaw[i] = clamp(this.tailYaw[i] + this.tailYawV[i] * h, TAIL_MOST);
               this.tailPitchV[i] += (TAIL_K[i] * (pitchTo * trail(i) - this.tailPitch[i]) - c * this.tailPitchV[i]) * h;
               this.tailPitch[i] = clamp(this.tailPitch[i] + this.tailPitchV[i] * h, TAIL_MOST);
            }
            float c = 2.0F * NECK_DAMP * (float)Math.sqrt(NECK_K);
            this.neckYawV += (-NECK_K * this.neckYaw - c * this.neckYawV) * h;
            this.neckYaw = clamp(this.neckYaw + this.neckYawV * h, NECK_MOST);
            this.neckPitchV += (-NECK_K * this.neckPitch - c * this.neckPitchV) * h;
            this.neckPitch = clamp(this.neckPitch + this.neckPitchV * h, NECK_MOST);
         }
      }
      for (int i = 0; i < 7; i++) {
         if (tail[i] >= 0) {
            pose.turn(tail[i], this.tailPitch[i], this.tailYaw[i], 0.0F);
         }
      }
      for (int i = 0; i < 3; i++) {
         if (neck[i] >= 0) {
            pose.turn(neck[i], this.neckPitch * NECK_SHARE[i], this.neckYaw * NECK_SHARE[i], 0.0F);
         }
      }
      if (neck[3] >= 0) {
         pose.turn(neck[3], -this.neckPitch * HEAD_BACK, -this.neckYaw * HEAD_BACK, 0.0F);
      }
   }

   /**
    * The skin of one wing (side 0 or 1), after the pose is solved: how far it bulges out of the wing (units, up
    * positive). height: how high the wrist of that wing is in the model - the skin bulges against the way the wing
    * moves; span: from the wing's root to its wrist - the skin of a folded wing does not bulge.
    */
   public float skin(int side, float height, float span, float dt) {
      if (this.wingSeen[side] && dt <= 0.0F) {
         return this.skin[side];
      }
      if (!this.wingSeen[side] || dt >= 5.0F) {
         this.wingSeen[side] = true;
         this.wingY[side] = height;
         this.skin[side] = this.skinV[side] = 0.0F;
         return 0.0F;
      }
      float open = Math.max(0.0F, Math.min(1.0F, (span - SKIN_FOLDED) / (SKIN_OPEN - SKIN_FOLDED)));
      open = open * open * (3.0F - 2.0F * open);
      float want = clamp(-(height - this.wingY[side]) / dt * SKIN_GAIN, SKIN_MOST) * open;
      this.wingY[side] = height;
      int steps = Math.max(1, (int)Math.ceil(dt / STEP));
      float h = dt / steps;
      float c = 2.0F * SKIN_DAMP * (float)Math.sqrt(SKIN_K);
      for (int s = 0; s < steps; s++) {
         this.skinV[side] += (SKIN_K * (want - this.skin[side]) - c * this.skinV[side]) * h;
         this.skin[side] = clamp(this.skin[side] + this.skinV[side] * h, SKIN_MOST * 1.3F);
      }
      return this.skin[side] * open;
   }
}
