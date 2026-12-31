package com.pokato.skywyrms.rig3;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2.0: keeps the paws of one rig 3 dragon where they landed. A walk clip only knows how a paw moves under a body that
 * goes straight ahead at one speed; in the game the body also turns, starts and stops - and a paw that follows the clip
 * alone slides over the ground then. So:
 * <ul>
 * <li>when a paw comes down, its place in the WORLD is remembered, and for as long as it stands the leg is solved again
 * (two-bone IK, the same maths as tools/dragonlab/anim.py) so that the paw stays on that place;</li>
 * <li>a paw in the air heads for where it should land: while the body turns that is ahead of the turn, by half of what
 * the body will turn while the paw stands - the way an animal walks a curve;</li>
 * <li>a standing paw that ends up too far from where the body needs it (turning on the spot, stopping in mid stride)
 * takes a small step of its own, diagonal pairs in turn.</li>
 * <li>the ground is not level: every paw stands on the ground that is really under it. A paw in the air knows from the
 * clip when and where it comes down, so it rises to a step before it gets there and sinks only behind an edge. The body
 * is tipped the way the ground slopes and rides as high as its lowest paw lets it (a leg is never asked to be longer
 * than in the clip); all of it is worked out in the world, so a dragon that the game lifts up a block in one tick
 * climbs it smoothly.</li>
 * <li>in a turn the body leans into it and bends, the faster the more.</li>
 * </ul>
 */
public final class Rig3Feet {
   /** the height of the ground (the world's own, in blocks) at a place in the world; NaN where there is none within reach */
   public interface Ground {
      double height(double x, double z);
   }

   private static final String[][] LEGS = {{"arm_l", "forearm_l", null, "paw_fr_l", "toes_f_l"}, {"arm_r", "forearm_r", null, "paw_fr_r", "toes_f_r"},
      {"thigh_l", "shin_l", "hock_l", "foot_b_l", "toes_b_l"}, {"thigh_r", "shin_r", "hock_r", "foot_b_r", "toes_b_r"}};
   /** the ball of a paw lower than this (model units) stands on the ground */
   private static final float DOWN = 0.12F;
   /** a standing paw this far (model units) behind where the body needs it takes a step of its own... */
   private static final float STEP_AT = 4.5F;
   /** ...and this far it steps even when a neighbour is in the air */
   private static final float STEP_NOW = 7.5F;
   /**
    * A leg is never pulled straight: from this part of its length on (or from where the clip already has it), what is
    * asked beyond is given less and less, up to SOFT_TOP. A leg pulled dead straight snaps - the knee flicks through
    * tens of degrees in a frame; this way the paw falls behind its place smoothly instead.
    */
   private static final float SOFT_FROM = 0.90F;
   private static final float SOFT_TOP = 0.995F;
   /** a standing paw that has fallen this far (model units) behind its place lets go and steps */
   private static final float RELEASE = 0.8F;
   /** a paw is not sent further than this (model units) towards the middle of the body: the other legs are there */
   private static final float INWARD = 1.5F;
   /** paws take steps of their own only when one stands at least this many ticks (walking, standing): in a run it would be a twitch */
   private static final float STEP_STANCE = 8.5F;
   /** once the dragon stands still, paws further than this from their place are put right */
   private static final float SETTLE_AT = 1.5F;
   /** further than this the dragon was moved by something else (teleport): the paw lets go */
   private static final float LET_GO = 22.0F;
   private static final float STEP_TICKS = 4.0F;
   private static final float STEP_LIFT = 2.4F;
   /** degrees the body leans into a turn per (radian per tick of turning) x (unit per tick of speed): a gallop round a tight bend gives 8 */
   private static final float LEAN = 32.0F;
   /** degrees the body bends into a turn per degree per tick of turning */
   private static final float BEND = 2.0F;
   /** the most a paw lands ahead of where the clip has it (model units) */
   private static final float MAX_AHEAD = 3.0F;
   /** the most the body tips with the ground, degrees: nose up or down, and to a side */
   private static final float PITCH_MOST = 38.0F;
   /** the sit clip of every kind holds the body this many degrees nose up */
   private static final float SIT_UP = 22.0F;
   /** -Dskywyrms.rig3.sitslope=off: a sitting dragon is tipped by the ground as a standing one (up to 2.0.5), to compare */
   private static final boolean SIT_SLOPE = !"off".equals(System.getProperty("skywyrms.rig3.sitslope"));
   /** -Dskywyrms.rig3.newground=off: a paw keeps the last ground it had through a whole flight, as up to 2.0.9 (to compare) */
   private static final boolean NEW_GROUND = !"off".equals(System.getProperty("skywyrms.rig3.newground"));
   private static final float ROLL_MOST = 14.0F;
   /** a leg folds at most this much (model units) more than in the clip: on rougher ground the lowest paws hang */
   private static final float FOLD = 5.5F;
   /** ticks in which the body follows the height it should have, and the most it may be behind it (model units) */
   private static final float BODY_EASE = 0.6F;
   private static final float BODY_LAG = 3.0F;
   /**
    * A paw seen from above, in model units from its ball (-z is ahead): the toes reach 4 ahead (the claws beyond are
    * thin), the palm and heel 10 behind, and it is 7 wide. It stands on the highest ground under all of that - a paw whose
    * heel is still over the step above stands on that step, not through its edge.
    */
   // (every 1.75 units: with three points across and five along, the corner of a block could reach in between them
   // unseen - going across the blocks at a slant, a paw then found the block under its very middle and jumped up
   // half a block in a frame)
   private static final float[] PAW_X = {-3.5F, -1.75F, 0.0F, 1.75F, 3.5F};
   private static final float[] PAW_Z = {-4.0F, -2.25F, -0.5F, 1.25F, 3.0F, 4.75F, 6.5F, 8.25F, 10.0F};
   /** the inner part of a paw: this far in from its edge (a seventh of a block; the checks take "a paw in a block" from there) */
   private static final float PAW_IN = 1.2F;
   /** the body is kept this far (model units) above the ground under it, the tail this far */
   private static final float BELLY_CLEAR = 1.0F;
   private static final float[] TAIL_CLEAR = {7.0F, 6.2F, 5.5F, 5.0F, 4.0F, 5.5F, 5.7F};
   private static final float TAIL_SOFT = 1.5F;
   /** a part of the tail is not turned for a point nearer to its joint than this (model units) */
   private static final float TAIL_LEVER = 5.0F;
   /** a part of the tail is turned up by at most this many degrees to stay off the ground, and follows that in this many ticks */
   private static final float TAIL_UP_MOST = 40.0F;
   private static final float TAIL_EASE = 0.6F;
   /** blocks to every side of a point of the tail in which the ground counts as being under it */
   private static final double TAIL_SIDE = 0.3;
   /** a paw in the air stays clear of the ground this far ahead of it (model units) */
   private static final float CLEAR_AHEAD = 2.0F;
   /** the part of the body's tip that each neck bone and the head take back, so the head stays level */
   private static final float[] NECK_SHARE = {0.30F, 0.22F, 0.16F, 0.14F};
   private static final float[] TAIL_SHARE = {0.30F, 0.25F, 0.20F, 0.15F};
   /** how far to a side (model units) the body moves when it leans over fully */
   private static final float LEAN_SHIFT = 8.0F;
   /**
    * Thigh and shin fold to no less than FOLD_MOST of their length; past that the hock tips back, up to HOCK_GIVE
    * radians. It starts FOLD_SOON before. (The walk folds them to 0.37 and a little more in a turn: on level ground nothing changes.)
    */
   private static final float FOLD_MOST = 0.12F;
   private static final float FOLD_SOON = 0.05F;
   private static final float HOCK_GIVE = 1.2F;
   private static final float MISS_TICKS = 3.0F;
   private static final float HOLD_MOST = 6.0F;
   private static final float HOLD_STEP = 0.5F;
   /** units a frame a held-back paw may go backwards over the ground */
   private static final float HOLD_BACK = 0.2F;
   /**
    * A hind paw that goes up a whole block leaves thigh and shin no room under the hips. Where they would have to fold
    * to less than HIP_ROOM of their length the hips rise, by up to HIP_MOST units: the body tips forward about the
    * shoulders and the other hind leg straightens - it pushes the hips up, as an animal's does.
    */
   private static final float HIP_ROOM = 0.30F;
   private static final float HIP_MOST = 5.0F;
   /**
    * A hind paw in the air is lifted less where its leg is short of room: from SKIM_FROM of the length of thigh and shin
    * down to SKIM_ALL the lift of the clip is taken away (it still stays CLEAR of what is under it). On level ground
    * the walk folds the leg to 0.31, so nothing changes there; a body that rides low on a slope would fold it flat.
    */
   private static final float SKIM_FROM = 0.30F;
   private static final float SKIM_ALL = 0.21F;
   /** ...but no further than a hind leg that stands can straighten: to this part of the length of thigh and shin */
   private static final float HIP_REACH = 0.89F;
   /** a paw goes over the edge of a step at least this high (model units) */
   private static final float CLEAR = 0.6F;
   /** how eagerly the height of a paw follows the ground (per tick), and the most it speeds up or slows down (units per tick squared) */
   private static final float FOLLOW = 3.5F;
   private static final float PAW_ACC = 14.0F;
   /**
    * A paw that comes down a hair past the edge it was to stand on - no further past it than this (model units) - is put
    * down on that edge after all. (See ontoEdge.)
    */
   private static final float EDGE = 1.25F;
   /** per rig, gait and leg: when in the cycle the paw leaves the ground, for how long, and where (x, z) it comes down */
   private static final java.util.Map<Rig3Data, float[][][]> SWINGS = new java.util.WeakHashMap<>();
   private final Rig3Data data;
   private final int[][] bones = new int[4][5];
   private final float[][] length = new float[4][3];
   /** per leg and segment: the frame of the bone's own length axis, transposed */
   private final Matrix3f[][] local = new Matrix3f[4][3];
   private final boolean ok;
   private final boolean[] planted = new boolean[4];
   /** 0..1 while a paw takes a step of its own, -1 otherwise */
   private final float[] stepT = {-1.0F, -1.0F, -1.0F, -1.0F};
   private final float[] fromX = new float[4];
   private final float[] fromZ = new float[4];
   private final double[] lockX = new double[4];
   private final double[] lockZ = new double[4];
   /** how far (model units, in the body's frame) each paw is drawn from where the clip has it */
   private final float[] offX = new float[4];
   private final float[] offZ = new float[4];
   private final float[] lift = new float[4];
   /** how high (in the pose) the ball of each paw was put in the frame before */
   private final float[] tall = new float[4];
   /** the ground each paw is on or over, model units above the world's zero: what its height is measured from */
   private final float[] base = new float[4];
   /** the same as the body sees it: for a paw in the air it goes evenly from where it stood to where it will land */
   private final float[] support = new float[4];
   /** a paw in the air: the ground it left and the ground it is going to */
   private final float[] fromG = new float[4];
   private final float[] toG = new float[4];
   private final boolean[] swinging = new boolean[4];
   /** see seen(): where `support` comes from, its last raw value, the step still being spread and how much of it is done (0..1) */
   private final int[] mode = new int[4];
   private final float[] rawWas = new float[4];
   private final float[] miss = new float[4];
   /** the ground a step of its own was heading for a frame ago (NaN: the step has just begun) */
   private final float[] landWas = {Float.NaN, Float.NaN, Float.NaN, Float.NaN};
   private final float[] missT = {1.0F, 1.0F, 1.0F, 1.0F};
   private final float[] loose = new float[4];
   /** the part of their length thigh and shin of each hind leg were asked to fold to in the frame before (1: not asked) */
   private final float[] folded = {1.0F, 1.0F, 1.0F, 1.0F};
   /** how far (model units) the hips are raised to give a hind leg room */
   private float hipUp;
   /** the part of the clip's lift taken away from each paw in the air (see SKIM_FROM) */
   private final float[] skim = new float[4];
   /** how far (model units) a paw in the air is held back behind its place, until it is high enough for what is ahead */
   private final float[] hold = new float[4];
   /** where each paw was drawn in the frame before (blocks, world); NaN before the first frame */
   private final double[] drawnX = {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
   private final double[] drawnZ = new double[4];
   /** how fast `base` changes, model units per tick */
   private final float[] vel = new float[4];
   /** the ground under a standing paw, looked up once a tick */
   private final float[] stoodOn = new float[4];
   /** 2.1.0: the paw has been in the air with the whole dragon: the ground it had before that is far away now */
   private final boolean[] aloft = new boolean[4];
   private final float[] stoodLow = new float[4];
   private float stoodAge = Float.NaN;
   /** the clip, before the body is moved: the ball of each paw, from its ankle to the ball, the hock, and how paw and hock are turned */
   private final float[] clipX = new float[4];
   private final float[] clipY = new float[4];
   private final float[] clipZ = new float[4];
   private final float[] shoulderY = new float[4];
   private final Vector3f[] footVec = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
   private final Vector3f[] hockVec = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
   private final Matrix3f[] pawRot = {new Matrix3f(), new Matrix3f(), new Matrix3f(), new Matrix3f()};
   private final Matrix3f[] hockRot = {new Matrix3f(), new Matrix3f(), new Matrix3f(), new Matrix3f()};
   /** true while hold() works: legs are then solved for the clip's own paws and hocks, not for those of the moved body */
   private boolean captured;
   /** the height the body is drawn at (model units above the world's zero), eased */
   private float bodyAbs;
   private float bodyPitch;
   private float bodyRoll;
   private float lean;
   private float bend;
   private final int root;
   private final int hips;
   private final int belly;
   private final int chest;
   private final int[] neck = new int[4];
   private final int[] tail = new int[4];
   private final float[][][] swings;
   private double lastX;
   private double lastZ;
   private double cosYaw = 1.0;
   private double sinYaw;
   /** the underside of the body: per point the bone and where on it (model units, rest pose) */
   private final int[] bellyBone;
   private final float[] bellyAt;
   /** the seven parts of the tail, how long each is, and by how many degrees each is turned up to stay off the ground */
   private final int[] tailAll = new int[7];
   private final float[] tailLong = new float[7];
   private final float[] tailUp = new float[7];
   private final float[] tailGround = new float[14];
   /** model units per tick the dragon moves the way it faces (less than 0: backwards) */
   private float along;
   /** between front and hind paws, and between left and right ones (model units) */
   private float span = 20.0F;
   private float track = 18.0F;
   private float lastAge = Float.NaN;
   /** the blocks per model unit of the frame before (see hold(): the heights kept are turned into the new units) */
   private float lastBlocksPerUnit = Float.NaN;
   private float lastYaw;
   private float lastGait;
   /** radians per tick */
   private float turnRate;
   /** walk cycles per tick */
   private float gaitRate;
   private float still;
   /** steps the paws took on their own so far (tests) */
   public int steps;

   public Rig3Feet(Rig3Data data) {
      this.data = data;
      this.root = data.bone("root");
      this.hips = data.bone("hips");
      this.belly = data.bone("belly");
      this.chest = data.bone("chest");
      for (int i = 0; i < 3; i++) {
         this.neck[i] = data.bone("neck" + (i + 1));
      }
      this.neck[3] = data.bone("head");
      for (int i = 0; i < 4; i++) {
         this.tail[i] = data.bone("tail" + (i + 1));
      }
      boolean ok = true;
      for (int i = 0; i < 4; i++) {
         for (int k = 0; k < 5; k++) {
            this.bones[i][k] = LEGS[i][k] == null ? -1 : data.bone(LEGS[i][k]);
            ok &= LEGS[i][k] == null || this.bones[i][k] >= 0;
         }
      }
      this.ok = ok;
      if (!ok) {
         this.swings = null;
         this.bellyBone = new int[0];
         this.bellyAt = new float[0];
         return;
      }
      this.span = Math.max(4.0F, Math.abs(data.pivot[this.bones[0][4] * 3 + 2] - data.pivot[this.bones[2][4] * 3 + 2]));
      this.track = Math.max(4.0F, Math.abs(data.pivot[this.bones[0][4] * 3] - data.pivot[this.bones[1][4] * 3]));
      for (int i = 0; i < 4; i++) {
         int[] chain = this.bones[i][2] >= 0 ? new int[] {this.bones[i][0], this.bones[i][1], this.bones[i][2], this.bones[i][3]}
            : new int[] {this.bones[i][0], this.bones[i][1], this.bones[i][3]};
         for (int s = 0; s + 1 < chain.length; s++) {
            Vector3f seg = new Vector3f(data.pivot[chain[s + 1] * 3] - data.pivot[chain[s] * 3], data.pivot[chain[s + 1] * 3 + 1] - data.pivot[chain[s] * 3 + 1],
               data.pivot[chain[s + 1] * 3 + 2] - data.pivot[chain[s] * 3 + 2]);
            this.length[i][s] = seg.length();
            this.local[i][s] = frame(seg, new Matrix3f()).transpose();
         }
      }
      synchronized (SWINGS) {
         this.swings = SWINGS.computeIfAbsent(data, d -> swings(d, this.bones));
      }
      // the underside of the body: the lowest of what is drawn on chest, belly and hips, at the front and rear end of each
      int[] trunk = {this.chest, this.belly, this.hips};
      int[] bellyBone = new int[6];
      float[] bellyAt = new float[18];
      int n = 0;
      for (int bone : trunk) {
         float[] q = bone >= 0 && bone < data.quads.length ? data.quads[bone] : new float[0];
         float low = Float.MAX_VALUE;
         float front = Float.MAX_VALUE;
         float rear = -Float.MAX_VALUE;
         for (int k = 0; k + Rig3Data.QUAD <= q.length; k += Rig3Data.QUAD) {
            for (int c = 0; c < 4; c++) {
               low = Math.min(low, q[k + c * 5 + 1]);
               front = Math.min(front, q[k + c * 5 + 2]);
               rear = Math.max(rear, q[k + c * 5 + 2]);
            }
         }
         if (low < Float.MAX_VALUE) {
            for (int e = 0; e < 2; e++) {
               bellyBone[n] = bone;
               bellyAt[n * 3 + 1] = low;
               bellyAt[n * 3 + 2] = e == 0 ? front + 1.5F : rear - 1.5F;
               n++;
            }
         }
      }
      this.bellyBone = java.util.Arrays.copyOf(bellyBone, n);
      this.bellyAt = bellyAt;
      for (int i = 0; i < 7; i++) {
         this.tailAll[i] = data.bone("tail" + (i + 1));
      }
      for (int i = 0; i < 7; i++) {
         this.tailLong[i] = i < 6 && this.tailAll[i] >= 0 && this.tailAll[i + 1] >= 0
            ? Math.max(2.0F, Math.abs(data.pivot[this.tailAll[i + 1] * 3 + 2] - data.pivot[this.tailAll[i] * 3 + 2])) : 8.0F;
      }
   }

   private static final java.util.Map<Rig3Data, float[][]> LANDINGS = new java.util.WeakHashMap<>();

   /**
    * 2.0.6, for the sound of the steps: per gait (walk, trot, gallop) and paw (front left, front right, hind left, hind
    * right) the place in the cycle (0..1) where the paw comes down in the gait's clip; NaN for a paw that never leaves
    * the ground or a gait without a clip. Empty for a rig without the leg bones.
    */
   public static float[][] landings(Rig3Data data) {
      synchronized (LANDINGS) {
         float[][] known = LANDINGS.get(data);
         if (known != null) {
            return known;
         }
      }
      int[][] bones = new int[4][5];
      boolean ok = true;
      for (int i = 0; i < 4; i++) {
         for (int k = 0; k < 5; k++) {
            bones[i][k] = LEGS[i][k] == null ? -1 : data.bone(LEGS[i][k]);
            ok &= LEGS[i][k] == null || bones[i][k] >= 0;
         }
      }
      float[][] out = new float[0][];
      if (ok) {
         float[][][] swings;
         synchronized (SWINGS) {
            swings = SWINGS.computeIfAbsent(data, d -> swings(d, bones));
         }
         out = new float[swings.length][4];
         for (int g = 0; g < swings.length; g++) {
            for (int i = 0; i < 4; i++) {
               float[] s = swings[g][i];
               float lands = s == null ? Float.NaN : s[0] + s[1];
               out[g][i] = s == null ? Float.NaN : lands - (float)Math.floor(lands);
            }
         }
      }
      synchronized (LANDINGS) {
         LANDINGS.put(data, out);
      }
      return out;
   }

   /**
    * Reads from the gait clips when each paw is in the air: per gait and leg {the place in the cycle (0..1) where it
    * leaves the ground, the part of the cycle it stays up, x and z of the ball where it comes down}; null for a paw that
    * never leaves the ground or a gait without a clip.
    */
   private static float[][][] swings(Rig3Data data, int[][] bones) {
      final int n = 120;
      float[][][] out = new float[data.gaitClip.length][4][];
      Rig3Pose pose = new Rig3Pose(data);
      Vector3f p = new Vector3f();
      float[][] xs = new float[4][n];
      float[][] ys = new float[4][n];
      float[][] zs = new float[4][n];
      for (int g = 0; g < out.length; g++) {
         Rig3Data.Clip clip = data.clips.get(data.gaitClip[g]);
         if (clip == null) {
            continue;
         }
         for (int k = 0; k < n; k++) {
            pose.layer(clip, k / (float)n * clip.length, 1.0F);
            pose.solve();
            for (int i = 0; i < 4; i++) {
               joint(pose, bones[i][4], p);
               xs[i][k] = p.x;
               ys[i][k] = p.y;
               zs[i][k] = p.z;
            }
         }
         for (int i = 0; i < 4; i++) {
            int start = -1;
            int most = 0;
            for (int k = 0; k < n; k++) {
               if (ys[i][k] >= DOWN && ys[i][(k + n - 1) % n] < DOWN) {
                  int len = 0;
                  while (len < n && ys[i][(k + len) % n] >= DOWN) {
                     len++;
                  }
                  if (len > most) {
                     most = len;
                     start = k;
                  }
               }
            }
            if (start >= 0 && most < n) {
               // between two samples: where the ball goes through the height at which it counts as down
               int up = (start + n - 1) % n;
               float leaves = (DOWN - ys[i][up]) / Math.max(1.0E-4F, ys[i][start] - ys[i][up]);
               int land = (start + most) % n;
               int last = (land + n - 1) % n;
               float lands = (ys[i][last] - DOWN) / Math.max(1.0E-4F, ys[i][last] - ys[i][land]);
               out[g][i] = new float[] {(start - 1.0F + leaves) / n, (most - leaves + lands) / n, xs[i][last] + (xs[i][land] - xs[i][last]) * lands,
                  zs[i][last] + (zs[i][land] - zs[i][last]) * lands};
            }
         }
      }
      return out;
   }

   /** orthonormal frame whose second axis is u and whose first axis is as close to +X (the hinge of every leg joint) as possible */
   private static Matrix3f frame(Vector3f u, Matrix3f dest) {
      return frame(u, new Vector3f(1.0F, 0.0F, 0.0F), dest);
   }

   /** the same with the first axis as close to `hinge` as possible */
   private static Matrix3f frame(Vector3f u, Vector3f hinge, Matrix3f dest) {
      Vector3f y = new Vector3f(u).normalize();
      Vector3f x = new Vector3f(hinge);
      x.sub(new Vector3f(y).mul(x.dot(y))).normalize();
      Vector3f z = new Vector3f(x).cross(y);
      return dest.set(x, y, z);
   }

   /** inverse of Rig3Pose's rotateZYX: local angles in degrees from a rotation */
   private static void setAngles(Rig3Pose pose, int bone, Matrix3f r) {
      float ry = (float)Math.asin(Math.max(-1.0F, Math.min(1.0F, -r.m02)));
      pose.set(bone, (float)Math.toDegrees(Math.atan2(r.m12, r.m22)), (float)Math.toDegrees(ry), (float)Math.toDegrees(Math.atan2(r.m01, r.m00)));
   }

   private static Vector3f joint(Rig3Pose pose, int bone, Vector3f dest) {
      Rig3Data d = pose.data;
      return pose.point(bone, d.pivot[bone * 3], d.pivot[bone * 3 + 1], d.pivot[bone * 3 + 2], dest);
   }

   /** the length a leg takes when `want` is asked of it and the clip itself has it at `clip` (see SOFT_FROM) */
   private float soft(int leg, float want, float clip) {
      float a = this.length[leg][0];
      float b = this.length[leg][1];
      float top = (a + b) * SOFT_TOP;
      float start = Math.min(top, Math.max(clip, (a + b) * SOFT_FROM));
      float dist = want;
      if (want > start) {
         float room = Math.max(top - start, 1.0E-3F);
         dist = start + room * (1.0F - (float)Math.exp(-(want - start) / room));
      }
      return Math.max(Math.abs(a - b) + 1.0E-3F, dist);
   }

   /**
    * Moves the ankle of one leg by (dx, dy, dz) model units and solves the leg for it: the upper two bones reach, the
    * hock (hind legs) keeps its direction and the palm keeps its tilt. The pose must be solved; call pose.solve()
    * afterwards.
    *
    * @return how far short of the asked place the ankle stays (0 when the leg reaches it without being pulled straight)
    */
   public float shift(Rig3Pose pose, int leg, float dx, float dy, float dz) {
      boolean was = this.captured;
      this.captured = false;
      float behind = this.reach(pose, leg, joint(pose, this.bones[leg][3], new Vector3f()).add(dx, dy, dz));
      this.captured = was;
      return behind;
   }

   /**
    * Solves one leg so that its ankle is at `to` (in the pose). Inside hold() the paw and the hock are turned as the
    * clip had them before the body was tipped; otherwise as they are in the pose.
    *
    * @return how far short of that place the ankle stays
    */
   private float reach(Rig3Pose pose, int leg, Vector3f to) {
      int b0 = this.bones[leg][0];
      int b1 = this.bones[leg][1];
      int b2 = this.bones[leg][2];
      int paw = this.bones[leg][3];
      Matrix4f[] w = pose.world;
      Vector3f s = joint(pose, b0, new Vector3f());
      Vector3f ankle = joint(pose, paw, new Vector3f());
      Matrix3f rPaw = this.captured ? this.pawRot[leg] : w[paw].get3x3(new Matrix3f());
      Vector3f target = new Vector3f(to);
      Vector3f before = new Vector3f(ankle);
      Matrix3f rHock = null;
      float a = this.length[leg][0];
      float b = this.length[leg][1];
      if (b2 >= 0) {
         Vector3f hock = joint(pose, b2, new Vector3f());
         Vector3f dm = new Vector3f(ankle).sub(hock).normalize().mul(this.length[leg][2]);
         before.sub(dm);
         if (this.captured) {
            Vector3f hv = new Vector3f(this.hockVec[leg]);
            rHock = new Matrix3f(this.hockRot[leg]);
            // a paw lifted so high that thigh and shin could not fold between hip and hock: the hock gives - it tips
            // back, the way a hind leg lifted onto a step does. (It starts to give a little before that, so that it
            // does not start with a jerk.)
            float soon = (a + b) * FOLD_SOON;
            float has = new Vector3f(to).sub(hv).distance(s);
            this.folded[leg] = has / (a + b);
            if (has < (a + b) * FOLD_MOST + soon) {
               float least = (a + b) * FOLD_MOST + soon * (float)Math.exp((has - (a + b) * FOLD_MOST - soon) / soon);
               Matrix3f tip = new Matrix3f();
               float lo = 0.0F;
               float hi = HOCK_GIVE;
               for (int n = 0; n < 12; n++) {
                  float mid = (lo + hi) * 0.5F;
                  if (new Vector3f(to).sub(tip.rotationX(mid).transform(new Vector3f(this.hockVec[leg]))).distance(s) < least) {
                     lo = mid;
                  } else {
                     hi = mid;
                  }
               }
               tip.rotationX(hi).transform(hv);
               rHock = tip.mul(rHock);
            }
            target.sub(hv);
         } else {
            target.sub(dm);
            rHock = w[b2].get3x3(new Matrix3f());
         }
      }
      // two-bone reach from the shoulder / hip to the target, bending towards the pole
      Vector3f along = new Vector3f(target).sub(s);
      float want = along.length();
      along.div(want);
      float dist = this.soft(leg, want, before.distance(s));
      float ca = (a * a + dist * dist - b * b) / (2.0F * a * dist);
      boolean front = leg < 2;
      // bend the way the leg is bent in the clip (it decides how far a knee points out): that way is carried over from
      // where the clip has the leg to where it reaches now. A leg that is nearly straight in the clip has no such way
      // and bends the usual one: elbows back, knees forward, a little out
      Vector3f usual = new Vector3f((front ? 0.5F : 0.36F) * (leg % 2 == 0 ? -1.0F : 1.0F), 0.1F, front ? 1.0F : -1.0F);
      usual.sub(new Vector3f(along).mul(usual.dot(along))).normalize();
      Vector3f was = new Vector3f(before).sub(s).normalize();
      Vector3f pole = joint(pose, b1, new Vector3f()).sub(s);
      pole.sub(new Vector3f(was).mul(pole.dot(was)));
      float bent = pole.length();
      new Quaternionf().rotationTo(was, along).transform(pole);
      pole.add(usual.mul(Math.max(0.0F, 1.0F - bent)));
      pole.sub(new Vector3f(along).mul(pole.dot(along))).normalize();
      Vector3f mid = new Vector3f(s).add(new Vector3f(along).mul(ca * a)).add(pole.mul((float)Math.sqrt(Math.max(0.0F, 1.0F - ca * ca)) * a));
      Vector3f end = new Vector3f(s).add(along.mul(dist));
      Matrix3f r0 = frame(new Vector3f(mid).sub(s), new Matrix3f()).mul(this.local[leg][0]);
      // the elbow is a hinge: the forearm turns about the hinge of the upper arm and does not twist (as in the clips);
      // the hind leg keeps both bones square to the body
      Vector3f hinge = front ? r0.transform(new Vector3f(this.local[leg][0]. getRow(0, new Vector3f()))) : new Vector3f(1.0F, 0.0F, 0.0F);
      Matrix3f r1 = frame(new Vector3f(end).sub(mid), hinge, new Matrix3f()).mul(this.local[leg][1]);
      Matrix3f rParent = this.data.parent[b0] >= 0 ? w[this.data.parent[b0]].get3x3(new Matrix3f()) : new Matrix3f();
      setAngles(pose, b0, new Matrix3f(rParent).transpose().mul(r0));
      setAngles(pose, b1, new Matrix3f(r0).transpose().mul(r1));
      if (rHock != null) {
         setAngles(pose, b2, new Matrix3f(r1).transpose().mul(rHock));
         setAngles(pose, paw, new Matrix3f(rHock).transpose().mul(rPaw));
      } else {
         setAngles(pose, paw, new Matrix3f(r1).transpose().mul(rPaw));
      }
      return Math.max(0.0F, want - dist);
   }

   /** where the ankle of a leg is when the ball of its paw is (x, z) from where the clip has it, at height y in the pose */
   private Vector3f ankleAt(int leg, float x, float y, float z, Vector3f dest) {
      return dest.set(this.clipX[leg] + x, y, this.clipZ[leg] + z).sub(this.footVec[leg]);
   }

   /** How far behind that place (see ankleAt) the ankle of a leg would stay. The pose must be solved. */
   private float behind(Rig3Pose pose, int leg, float x, float y, float z) {
      Vector3f ankle = joint(pose, this.bones[leg][3], new Vector3f());
      Vector3f target = this.ankleAt(leg, x, y, z, new Vector3f());
      if (this.bones[leg][2] >= 0) {
         ankle.sub(new Vector3f(ankle).sub(joint(pose, this.bones[leg][2], new Vector3f())).normalize().mul(this.length[leg][2]));
         target.sub(this.hockVec[leg]);
      }
      Vector3f s = joint(pose, this.bones[leg][0], new Vector3f());
      float want = target.distance(s);
      return Math.max(0.0F, want - this.soft(leg, want, ankle.distance(s)));
   }

   /**
    * The largest part (0..1) of an offset (x, z) that the leg of a paw still reaches at the height the paw had last.
    * Found by halving, so it changes smoothly from frame to frame.
    */
   private float fit(Rig3Pose pose, int leg, float x, float z) {
      float y = this.tall[leg];
      float least = this.behind(pose, leg, 0.0F, y, 0.0F) + 0.02F; // what it is short of with no offset at all cannot be helped here
      if (this.behind(pose, leg, x, y, z) <= least) {
         return 1.0F;
      }
      float lo = 0.0F;
      float hi = 1.0F;
      for (int n = 0; n < 10; n++) {
         float mid = (lo + hi) * 0.5F;
         if (this.behind(pose, leg, x * mid, y, z * mid) <= least) {
            lo = mid;
         } else {
            hi = mid;
         }
      }
      return lo;
   }

   /** shortens the offset of a paw until its leg reaches it: a paw is never sent where it could not follow */
   private void withinReach(Rig3Pose pose, int leg) {
      float f = this.fit(pose, leg, this.offX[leg], this.offZ[leg]);
      this.offX[leg] *= f;
      this.offZ[leg] *= f;
   }

   /**
    * Moves the height a paw is measured from towards `to`, no more abruptly than a leg moves: a paw neither jumps up a
    * step nor drops off one in a frame; it may be a tick late on the ground instead.
    */
   private void follow(int i, float to, float dt) {
      int n = Math.max(1, (int)Math.ceil(dt / 0.1F));
      float h = dt / n;
      for (int k = 0; k < n; k++) {
         float a = FOLLOW * FOLLOW * (to - this.base[i]) - 2.0F * FOLLOW * this.vel[i];
         this.vel[i] += Math.max(-PAW_ACC, Math.min(PAW_ACC, a)) * h;
         this.base[i] += this.vel[i] * h;
      }
   }

   /**
    * What the body takes the ground of a paw to be. `raw` comes from one of three sources (0 the ground the paw stands
    * on, 1 the plan of a paw in the air, 2 the ground under a paw without a plan); where one hands over to another, or the
    * ground of a standing paw turns out different, the step between them is spread over MISS_TICKS - the body never jumps.
    */
   private void seen(int i, int source, float raw, float dt) {
      if (source != this.mode[i] || source == 0 && Math.abs(raw - this.rawWas[i]) > 0.01F) {
         this.miss[i] = this.support[i] - raw;
         this.missT[i] = 0.0F;
         this.mode[i] = source;
      }
      this.rawWas[i] = raw;
      // (a step of half a block is spread over MISS_TICKS, a bigger one over as much longer: a paw that came down on a
      // whole block nobody had planned for heaved the body up 0.8 units a frame)
      this.missT[i] = Math.min(1.0F, this.missT[i] + dt / (MISS_TICKS * Math.max(1.0F, Math.abs(this.miss[i]) / 4.0F)));
      this.support[i] = raw + this.miss[i] * (1.0F - smooth(this.missT[i]));
   }

   /** the height a paw is measured from is at least `least` */
   private void atLeast(int i, float least) {
      if (this.base[i] < least) {
         this.base[i] = least;
         this.vel[i] = Math.max(0.0F, this.vel[i]);
      }
   }

   private static float smooth(float x) {
      x = x < 0.0F ? 0.0F : Math.min(x, 1.0F);
      return x * x * (3.0F - 2.0F * x);
   }

   private static double higher(double a, double b) {
      return Double.isNaN(a) ? b : Double.isNaN(b) ? a : Math.max(a, b);
   }

   /**
    * The ground (model units above the world's zero) at a place in the world; `wide`: the highest under a whole paw
    * whose ball is there (see PAW_X). Where there is none within reach the paw stays level with the dragon's feet, as
    * if the ground went on.
    */
   /** the highest ground under the inner part of a paw at (wx, wz): PAW_IN units in from the edge of its palm and toes */
   private float groundInner(Ground ground, double wx, double wz, float blocksPerUnit, float feet) {
      double h = ground.height(wx, wz);
      for (int a = 0; a < PAW_X.length; a++) {
         float px = PAW_X[a] - Math.signum(PAW_X[a]) * PAW_IN;
         for (int b = 0; b < PAW_Z.length; b++) {
            float pz = b == 0 ? PAW_Z[b] + PAW_IN : b == PAW_Z.length - 1 ? PAW_Z[b] - PAW_IN : PAW_Z[b];
            h = higher(h, ground.height(wx + (px * this.cosYaw + pz * this.sinYaw) * blocksPerUnit, wz + (-px * this.sinYaw + pz * this.cosYaw) * blocksPerUnit));
         }
      }
      return Double.isNaN(h) ? feet : (float)(h / blocksPerUnit);
   }

   private float groundAt(Ground ground, double wx, double wz, float blocksPerUnit, float feet, boolean wide) {
      double h = ground.height(wx, wz);
      if (wide) {
         for (float px : PAW_X) {
            for (float pz : PAW_Z) {
               h = higher(h, ground.height(wx + (px * this.cosYaw + pz * this.sinYaw) * blocksPerUnit, wz + (-px * this.sinYaw + pz * this.cosYaw) * blocksPerUnit));
            }
         }
      }
      return Double.isNaN(h) ? feet : (float)(h / blocksPerUnit);
   }

   /**
    * How far back (model units) a paw that lands at (mx, mz) is put, to stand on the ground it was headed for.
    *
    * A paw in the air knows where it will come down, and the body is already on its way to the height that goes with
    * that ground. But a paw is seen to be down in a frame, not at the instant it touches, and by then it is a fraction of
    * a unit further on than the plan had it. Nearly always that is nothing. Where the plan had the heel still on the
    * edge of a step, though, the paw now found itself wholly past the edge, over ground a block lower that nobody had
    * planned for: the body, which never jumps, took six ticks to come down to it, and for those the leg did not reach -
    * the paw hung a quarter of a block in the air (seen in the game test at the end of a field of bumps and on the way
    * down from a landing: now and then, with the stride and the frame that happened to fall there). So such a paw is put
    * down where it was headed: back by the little that puts its heel on the edge again - an eighth of a unit and a
    * sixth of one in the two that were measured, never more than EDGE.
    */
   private float ontoEdge(Ground ground, double x, double z, double mx, double mz, float headed, float blocksPerUnit, float feet) {
      float lo = 0.0F;
      float hi = EDGE;
      for (int n = 0; n < 7; n++) {
         // (first where it landed, then as far back as it may be put, then halving: the least that will do)
         float back = n == 0 ? 0.0F : n == 1 ? EDGE : (lo + hi) * 0.5F;
         double bz = mz + back;
         boolean on = this.groundAt(ground, x + (mx * this.cosYaw + bz * this.sinYaw) * blocksPerUnit, z + (-mx * this.sinYaw + bz * this.cosYaw) * blocksPerUnit, blocksPerUnit, feet, true) >= headed - 0.5F;
         if (n < 2 && on == (n == 0)) {
            return 0.0F; // it stands on what it was headed for as it is - or would not even EDGE further back
         }
         if (n >= 2) {
            if (on) {
               hi = back;
            } else {
               lo = back;
            }
         }
      }
      return hi;
   }

   /** true while the paw stands on its remembered place (not in the air, not stepping) */
   public boolean standing(int leg) {
      return this.planted[leg] && this.stepT[leg] < 0.0F;
   }

   /** how far the paw is drawn from where the clip has it, model units */
   public float offset(int leg) {
      return (float)Math.sqrt(this.offX[leg] * this.offX[leg] + this.offZ[leg] * this.offZ[leg]);
   }

   /** how far the ground under the paws tips the body, degrees nose up (for the checks) */
   public float bodyPitch() {
      return this.bodyPitch;
   }

   private boolean free(int leg) {
      return this.standing(leg ^ 1) && this.standing(leg ^ 2);
   }

   /**
    * @param pose the clip pose, solved; it is corrected and solved again here
    * @param x, y, z where the dragon is in the world (as drawn this frame)
    * @param bodyYaw the yaw the dragon is drawn with, degrees
    * @param blocksPerUnit model units to blocks (model scale * age scale / 16)
    * @param onGround false in the air: every paw lets go
    * @param age the dragon's age in ticks with the part of this frame
    * @param gait the walk cycle counter (whole cycles), to know how long a paw stands
    * @param duty the part of a cycle a paw stands in the gait in use
    * @param stride units the body covers in one cycle of that gait
    * @param changing true while one gait runs into the next: two clips with different footfalls are blended then, a paw
    *        held on its place would be torn between them, so for those few ticks the paws just follow the blend
    * @param ground the ground of the world, or null for level ground at the dragon's feet
    * @param rest 1 when the dragon sits: its tail may lie right on the ground
    */
   public void hold(Rig3Pose pose, double x, double y, double z, float bodyYaw, float blocksPerUnit, boolean onGround, float age, float gait,
      float duty, float stride, boolean changing, Ground ground, float rest) {
      if (!this.ok) {
         return;
      }
      boolean fresh = Float.isNaN(this.lastAge) || age < this.lastAge || age - this.lastAge > 5.0F;
      float dt = fresh ? 0.0F : age - this.lastAge;
      this.lastAge = age;
      double turn = Math.toRadians(180.0 - bodyYaw);
      double cos = Math.cos(turn);
      double sin = Math.sin(turn);
      this.cosYaw = cos;
      this.sinYaw = sin;
      // 2.0.4: a young dragon grows in small steps (its size a few thousandths larger at a time; seen as its hind
      // legs going up now and then). The heights kept here are model units above the world's zero, and a unit is a little
      // shorter for a bigger dragon: a step of growth moved every one of them (at y = -60 a hatchling is some 1600 units
      // from zero - a step of 1 % put the ground it stood on 16 units, half a block, away from where it is), and a paw
      // reached for ground that was not there. They are turned into the new units: the ground stays where it is.
      if (!fresh && !Float.isNaN(this.lastBlocksPerUnit) && blocksPerUnit != this.lastBlocksPerUnit) {
         float k = this.lastBlocksPerUnit / blocksPerUnit;
         for (int i = 0; i < 4; i++) {
            this.base[i] *= k;
            this.support[i] *= k;
            this.fromG[i] *= k;
            this.toG[i] *= k;
            this.rawWas[i] *= k;
            this.loose[i] *= k;
            this.stoodOn[i] *= k;
            this.stoodLow[i] *= k;
            if (!Float.isNaN(this.landWas[i])) {
               this.landWas[i] *= k;
            }
         }
         this.bodyAbs *= k;
      }
      this.lastBlocksPerUnit = blocksPerUnit;
      float feet = (float)(y / blocksPerUnit); // the dragon's own feet: model units above the world's zero
      boolean terrain = onGround && ground != null;
      Vector3f p = new Vector3f();
      Vector3f q = new Vector3f();
      // ---- the clip as it is, before anything is moved
      float midX = 0.0F;
      float midZ = 0.0F;
      for (int i = 0; i < 4; i++) {
         joint(pose, this.bones[i][4], p);
         this.clipX[i] = p.x;
         this.clipY[i] = p.y;
         this.clipZ[i] = p.z;
         joint(pose, this.bones[i][3], q);
         this.footVec[i].set(p).sub(q);
         pose.world[this.bones[i][3]].get3x3(this.pawRot[i]);
         if (this.bones[i][2] >= 0) {
            this.hockVec[i].set(q).sub(joint(pose, this.bones[i][2], p));
            pose.world[this.bones[i][2]].get3x3(this.hockRot[i]);
         }
         joint(pose, this.bones[i][0], p);
         this.shoulderY[i] = p.y;
         midX += p.x * 0.25F;
         midZ += p.z * 0.25F;
      }
      this.captured = true;
      if (fresh) {
         // first frame, or not drawn for a while: start from the clip, on the ground that is there
         for (int i = 0; i < 4; i++) {
            this.planted[i] = false;
            this.swinging[i] = false;
            this.stepT[i] = -1.0F;
            this.offX[i] = this.offZ[i] = this.lift[i] = this.hold[i] = 0.0F;
            this.tall[i] = this.clipY[i];
            this.base[i] = feet;
            if (terrain) {
               this.base[i] = groundAt(ground, x + (this.clipX[i] * cos + this.clipZ[i] * sin) * blocksPerUnit,
                  z + (-this.clipX[i] * sin + this.clipZ[i] * cos) * blocksPerUnit, blocksPerUnit, feet, true);
            }
            this.support[i] = this.fromG[i] = this.toG[i] = this.stoodOn[i] = this.stoodLow[i] = this.base[i];
            this.vel[i] = this.miss[i] = 0.0F;
            this.rawWas[i] = this.loose[i] = this.base[i];
            this.mode[i] = 0;
         }
         this.bodyAbs = feet;
         this.bodyPitch = this.bodyRoll = this.lean = this.bend = this.hipUp = 0.0F;
         java.util.Arrays.fill(this.tailUp, 0.0F);
         this.turnRate = this.gaitRate = this.still = this.along = 0.0F;
         this.lastYaw = bodyYaw;
         this.lastGait = gait;
         this.lastX = x;
         this.lastZ = z;
      } else if (dt > 1.0E-4F) {
         float k = 1.0F - (float)Math.exp(-dt / 3.0F);
         float turned = bodyYaw - this.lastYaw;
         turned -= 360.0F * Math.round(turned / 360.0F);
         float cycles = Math.abs(gait - this.lastGait) / dt;
         this.turnRate += ((float)Math.toRadians(turned) / dt - this.turnRate) * k;
         this.gaitRate += ((cycles > 0.5F ? this.gaitRate : cycles) - this.gaitRate) * k; // more than that is the counter wrapping
         float went = (float)((-(x - this.lastX) * sin - (z - this.lastZ) * cos) / blocksPerUnit) / dt;
         this.along += (Math.max(-12.0F, Math.min(12.0F, went)) - this.along) * k;
         this.lastYaw = bodyYaw;
         this.lastGait = gait;
         this.lastX = x;
         this.lastZ = z;
         this.still = Math.abs(this.turnRate) < 0.004F && this.gaitRate < 0.002F ? this.still + dt : 0.0F;
      }
      if (!onGround) {
         for (int i = 0; i < 4; i++) {
            this.base[i] = this.support[i] = feet;
            this.vel[i] = 0.0F;
            this.swinging[i] = false;
            if (NEW_GROUND) {
               this.aloft[i] = true;
               this.miss[i] = 0.0F;
            }
         }
      }
      // ---- the body: tipped as the ground under the paws slopes, leaning into a turn
      float ease = fresh ? 1.0F : 1.0F - (float)Math.exp(-dt / 3.0F);
      float front = (this.support[0] + this.support[1]) * 0.5F;
      float hind = (this.support[2] + this.support[3]) * 0.5F;
      float left = (this.support[0] + this.support[2]) * 0.5F;
      float right = (this.support[1] + this.support[3]) * 0.5F;
      float pitchWant = terrain ? (float)Math.toDegrees(Math.atan2(front - hind, this.span)) : 0.0F;
      float rollWant = terrain ? (float)Math.toDegrees(Math.atan2(right - left, this.track)) : 0.0F;
      float pitchAim = Math.max(-PITCH_MOST, Math.min(PITCH_MOST, pitchWant));
      if (SIT_SLOPE && rest > 0.0F) {
         // 2.0.6: sitting on a slope. The sit clip itself holds the body SIT_UP degrees nose up; the tip of the ground was
         // added to that - facing up a hillside the dragon sat 60 degrees up and more, all but upright on its hind legs
         // (reported 14 Dec: "it got into that odd pose again and sat on its hind legs only"; game test part "sit",
         // slope_down and slope_side). Sitting, the body tips up only by what the slope is steeper than the sit itself,
         // and down no further than level.
         float sat = pitchAim >= 0.0F ? Math.max(0.0F, pitchAim - SIT_UP) : Math.max(pitchAim, -SIT_UP);
         pitchAim += (sat - pitchAim) * Math.min(1.0F, rest);
      }
      this.bodyPitch += (pitchAim - this.bodyPitch) * ease;
      this.bodyRoll += (Math.max(-ROLL_MOST, Math.min(ROLL_MOST, rollWant)) - this.bodyRoll) * ease;
      // turning right (yaw grows) is -Z for the lean (the right side goes down) and -Y for the chest (it swings right)
      float speed = this.gaitRate * stride;
      float leanWant = onGround ? Math.max(-9.0F, Math.min(9.0F, -this.turnRate * speed * LEAN)) : 0.0F;
      float bendWant = onGround ? Math.max(-8.0F, Math.min(8.0F, (float)-Math.toDegrees(this.turnRate) * BEND)) : 0.0F;
      this.lean += (leanWant - this.lean) * ease;
      this.bend += (bendWant - this.bend) * ease;
      // the hips rise for a hind leg that has no room (see HIP_ROOM): what it lacked in the frame before, eased
      // Hind paws on two heights (one already down a step, or already up one): the hips belong half way between what
      // the two legs want - the lower leg straightens, the upper one folds. That much is known from the ground under
      // them; what a leg still lacked in the frame before is added; and none of it goes further than a hind leg that
      // stands can straighten.
      float tight = Math.min(this.folded[2], this.folded[3]);
      float hindLong = this.length[2][0] + this.length[2][1];
      float hipWant = Math.max(0.5F * Math.abs(this.support[2] - this.support[3]), this.hipUp + (HIP_ROOM - tight) * hindLong);
      for (int i = 2; i < 4; i++) {
         // (also - above all - for a leg that is stretched PAST its length, 1.0 exactly is "not measured": with one hind
         // paw on a block and the other on the ground beside it the hips stayed half a block up, the lower leg could not
         // reach its paw's place and the paw was drawn in the air, pulled in under the hip - into a slab that lay there)
         if (this.standing(i) && this.folded[i] != 1.0F) {
            hipWant = Math.min(hipWant, this.hipUp + (HIP_REACH - this.folded[i]) * hindLong);
         }
      }
      hipWant = terrain ? Math.max(0.0F, Math.min(HIP_MOST, hipWant)) : 0.0F;
      for (int i = 2; i < 4; i++) {
         float flat = terrain ? smooth((SKIM_FROM - this.folded[i]) / (SKIM_FROM - SKIM_ALL)) : 0.0F;
         this.skim[i] += (flat - this.skim[i]) * (fresh ? 1.0F : 1.0F - (float)Math.exp(-dt / 0.5F));
      }
      // (down slowly - but fast when a hind paw that stands is out of its leg's reach: that paw hangs in the air meanwhile)
      boolean over = this.standing(2) && this.folded[2] > 1.0F || this.standing(3) && this.folded[3] > 1.0F;
      this.folded[2] = this.folded[3] = 1.0F;
      this.hipUp += (hipWant - this.hipUp) * (fresh ? 1.0F : 1.0F - (float)Math.exp(-dt / (hipWant > this.hipUp || over ? 0.4F : 2.0F)));
      float tip = this.bodyPitch - (float)Math.toDegrees(Math.atan2(this.hipUp, this.span));
      // the tail: going up a slope it would point into the ground behind - it is lifted by as much as the body is tipped,
      // and each part of it by what it takes to keep it off the ground (tailUp, found at the end of the frame before)
      float tailLift = Math.max(0.0F, tip);
      float tailTurned = tailLift;
      for (int i = 0; i < 7; i++) {
         tailTurned += this.tailUp[i];
      }
      // (by `tip`, not by the pitch alone: with raised hips the body is tipped while its pitch is nothing. Counting the
      // pitch, a dragon that stood on uneven ground dropped its rear by a fifth of a block in one frame, a second or two
      // after it had stopped - at the moment its tail had settled.)
      boolean moved = Math.abs(tip) + Math.abs(this.bodyRoll) + Math.abs(this.lean) + Math.abs(this.bend) + tailTurned > 1.0E-3F;
      if (moved) {
         for (int i = 0; i < 7; i++) {
            pose.turn(this.tailAll[i], -(i < 4 ? tailLift * TAIL_SHARE[i] : 0.0F) - this.tailUp[i], 0.0F, 0.0F);
         }
         pose.turn(this.root, tip, 0.0F, this.bodyRoll + this.lean);
         pose.turn(this.hips, 0.0F, -this.bend * 0.5F, 0.0F); // the rear swings out of the turn, the front into it
         pose.turn(this.belly, 0.0F, this.bend * 0.5F, 0.0F);
         pose.turn(this.chest, 0.0F, this.bend * 0.5F, 0.0F);
         for (int i = 0; i < 4; i++) {
            pose.turn(this.neck[i], -tip * NECK_SHARE[i], 0.0F, -this.bodyRoll * NECK_SHARE[i]); // the head stays level
         }
         pose.solve();
         // the middle of the body stays over the paws; leaning into a turn it moves that way
         float nowX = 0.0F;
         float nowZ = 0.0F;
         for (int i = 0; i < 4; i++) {
            joint(pose, this.bones[i][0], p);
            nowX += p.x * 0.25F;
            nowZ += p.z * 0.25F;
         }
         pose.move(this.root, midX - nowX - (float)Math.sin(Math.toRadians(this.lean)) * LEAN_SHIFT, 0.0F, midZ - nowZ);
      }
      // ---- its height: as high as the lowest paw lets it (no leg longer than in the clip), but no leg folded too far
      float want = feet;
      if (onGround) {
         float low = Float.MAX_VALUE;
         float high = -Float.MAX_VALUE;
         for (int i = 0; i < 4; i++) {
            float a = this.support[i] - (moved ? joint(pose, this.bones[i][0], p).y - this.shoulderY[i] : 0.0F);
            low = Math.min(low, a + (i >= 2 ? this.hipUp : 0.0F)); // (raised hips: the hind legs straighten by that much)
            high = Math.max(high, a);
         }
         want = Math.max(low, high - FOLD);
         if (terrain) {
            // and the underside of the body stays off the ground (the edge of a step under a dragon that goes down it)
            for (int k = 0; k < this.bellyBone.length; k++) {
               pose.point(this.bellyBone[k], 0.0F, this.bellyAt[k * 3 + 1], this.bellyAt[k * 3 + 2], p);
               for (int side = -1; side <= 1; side++) {
                  double mx = p.x + side * 4.0;
                  double g = ground.height(x + (mx * cos + p.z * sin) * blocksPerUnit, z + (-mx * sin + p.z * cos) * blocksPerUnit);
                  if (!Double.isNaN(g)) {
                     want = Math.max(want, (float)(g / blocksPerUnit) + BELLY_CLEAR - p.y);
                  }
               }
            }
         }
      }
      this.bodyAbs += (want - this.bodyAbs) * (fresh ? 1.0F : 1.0F - (float)Math.exp(-dt / BODY_EASE));
      this.bodyAbs = want + Math.max(-BODY_LAG, Math.min(BODY_LAG, this.bodyAbs - want));
      this.bodyAbs = feet + Math.max(-14.0F, Math.min(8.0F, this.bodyAbs - feet)); // never far from where the game has the dragon
      float lifted = this.bodyAbs - feet;
      if (moved || Math.abs(lifted) > 1.0E-3F) {
         pose.move(this.root, 0.0F, lifted, 0.0F);
         pose.solve();
         moved = true;
      }
      // A paw should land so that half way through its time on the ground it is where the clip has it then. The body
      // will have turned by "lead" and walked "half" (model units) by then: the landing place is that much ahead.
      float stance = Math.min(duty / Math.max(this.gaitRate, 1.0E-4F), 12.0F);
      float lead = Math.max(-0.6F, Math.min(0.6F, this.turnRate * stance * 0.5F));
      float half = this.gaitRate * stride * stance * 0.5F;
      float lc = (float)Math.cos(lead);
      float ls = (float)Math.sin(lead);
      float hx = half * (float)Math.sin(lead * 0.5F);
      float hz = -half * (float)Math.cos(lead * 0.5F);
      float fade = (float)Math.exp(-dt / 2.5F);
      float stepAt = this.still > 6.0F ? SETTLE_AT : STEP_AT;
      float quick = fresh ? 1.0F : 1.0F - (float)Math.exp(-dt / 0.8F);
      boolean look = Float.isNaN(this.stoodAge) || Math.floor(age) != Math.floor(this.stoodAge);
      this.stoodAge = age;
      // which gait the clip is in, and where in its cycle: from that a paw in the air knows where it comes down
      int gaitNow = 0;
      for (int g = 1; g < this.data.gaitDistance.length; g++) {
         if (Math.abs(this.data.gaitDistance[g] - stride) < Math.abs(this.data.gaitDistance[gaitNow] - stride)) {
            gaitNow = g;
         }
      }
      float cycle = gait - (float)Math.floor(gait);
      boolean planned = !changing && this.along > 0.02F && this.gaitRate > 0.002F;
      float heading = this.along > 0.02F ? 1.0F : this.along < -0.02F ? -1.0F : 0.0F;
      boolean changed = false;
      for (int i = 0; i < 4; i++) {
         float cx = this.clipX[i];
         float cz = this.clipZ[i];
         float tx = hx + cx * lc - (cz + half) * ls - cx;
         float tz = hz + cx * ls + (cz + half) * lc - cz;
         float ahead = (float)Math.sqrt(tx * tx + tz * tz);
         if (ahead > MAX_AHEAD) {
            tx *= MAX_AHEAD / ahead;
            tz *= MAX_AHEAD / ahead;
         }
         if ((i % 2 == 0 ? tx : -tx) > INWARD) {
            tx = i % 2 == 0 ? INWARD : -INWARD; // left paws are at -x: +x is towards the middle
         }
         float reach = this.fit(pose, i, tx, tz); // and only as far as the leg reaches
         tx *= reach;
         tz *= reach;
         ahead = (float)Math.sqrt(tx * tx + tz * tz);
         if (changing) {
            tx = 0.0F;
            tz = 0.0F;
         }
         boolean landed = false;
         if (onGround && !changing && this.clipY[i] < DOWN) {
            if (!this.planted[i]) {
               this.planted[i] = true;
               this.stepT[i] = -1.0F;
               this.offZ[i] += this.hold[i]; // it lands where it was drawn
               this.hold[i] = 0.0F;
               if (terrain && this.swinging[i]) {
                  this.offZ[i] += this.ontoEdge(ground, x, z, cx + this.offX[i], cz + this.offZ[i], this.toG[i], blocksPerUnit, feet);
               }
               this.withinReach(pose, i); // and where the leg reaches
               this.lock(i, cx + this.offX[i], cz + this.offZ[i], x, z, cos, sin, blocksPerUnit);
               landed = true;
            }
            if (this.stepT[i] >= 0.0F) {
               this.stepT[i] += dt / STEP_TICKS;
               if (this.stepT[i] >= 1.0F) {
                  this.stepT[i] = -1.0F;
                  this.offX[i] = tx;
                  this.offZ[i] = tz;
                  this.lift[i] = 0.0F;
                  this.withinReach(pose, i);
                  this.lock(i, cx + this.offX[i], cz + this.offZ[i], x, z, cos, sin, blocksPerUnit);
                  landed = true;
               } else {
                  float t = this.stepT[i];
                  float k = t * t * (3.0F - 2.0F * t);
                  this.offX[i] = this.fromX[i] + (tx - this.fromX[i]) * k;
                  this.offZ[i] = this.fromZ[i] + (tz - this.fromZ[i]) * k;
                  float arc = (float)Math.sin(Math.PI * t);
                  // leaves and lands softly; lower where the leg has little room under the body (sitting down, the hips are low already)
                  this.lift[i] = arc * arc * STEP_LIFT * (1.0F - 0.6F * rest) * (1.0F - 0.8F * this.skim[i]);
               }
            } else {
               double wx = (this.lockX[i] - x) / blocksPerUnit;
               double wz = (this.lockZ[i] - z) / blocksPerUnit;
               this.offX[i] = (float)(wx * cos - wz * sin) - cx;
               this.offZ[i] = (float)(wx * sin + wz * cos) - cz;
               this.lift[i] = 0.0F;
               // how far the paw is from where it would land now; right after landing that is nothing
               float far = (float)Math.sqrt((this.offX[i] - tx) * (this.offX[i] - tx) + (this.offZ[i] - tz) * (this.offZ[i] - tz)) - ahead;
               if (this.offset(i) > LET_GO) {
                  this.offX[i] = this.offZ[i] = 0.0F;
                  this.lock(i, cx, cz, x, z, cos, sin, blocksPerUnit);
                  landed = true;
               } else if (stance > STEP_STANCE && (far > STEP_NOW || far > stepAt && this.free(i))) {
                  this.step(i);
               }
            }
         } else {
            this.planted[i] = false;
            this.stepT[i] = -1.0F;
            this.offX[i] += (tx - this.offX[i]) * (1.0F - fade);
            this.offZ[i] += (tz - this.offZ[i]) * (1.0F - fade);
            this.lift[i] *= fade;
         }
         // ---- how high: on the ground that is under it
         if (terrain) {
            double mx = cx + this.offX[i];
            double mz = cz + this.offZ[i] + this.hold[i];
            double wx = x + (mx * cos + mz * sin) * blocksPerUnit;
            double wz = z + (-mx * sin + mz * cos) * blocksPerUnit;
            if (this.planted[i] && this.stepT[i] >= 0.0F) {
               // a step of its own: from the ground it stood on to the ground where it will stand, clear of what is between
               double lx = cx + tx;
               double lz = cz + tz;
               float land = groundAt(ground, x + (lx * cos + lz * sin) * blocksPerUnit, z + (-lx * sin + lz * cos) * blocksPerUnit, blocksPerUnit, feet, true);
               float d = land - this.stoodOn[i];
               float t = this.stepT[i];
               float plan = this.stoodOn[i] + d * (d >= 0.0F ? smooth(t / 0.55F) : smooth((t - 0.45F) / 0.55F));
               float under = groundAt(ground, wx, wz, blocksPerUnit, feet, true);
               this.follow(i, Math.max(plan, under - this.lift[i] + Math.min(CLEAR, this.lift[i])), dt);
               this.atLeast(i, groundAt(ground, wx, wz, blocksPerUnit, feet, false) + 0.1F - this.lift[i]);
               float raw = this.stoodOn[i] + d * smooth(t);
               // The ground it is heading for may turn out different while the step is on its way (the body settles
               // and the place moves over the edge of a slab): that is spread like any other step in what the body
               // stands on. (The Void, standing: its front dropped 0.9 units in a frame.)
               if (this.mode[i] == 1 && !Float.isNaN(this.landWas[i]) && Math.abs(land - this.landWas[i]) > 0.01F) {
                  this.miss[i] = this.support[i] - raw;
                  this.missT[i] = 0.0F;
               }
               this.landWas[i] = land;
               this.seen(i, 1, raw, dt);
               this.swinging[i] = false;
            } else if (this.planted[i]) {
               if (landed || look) {
                  this.stoodOn[i] = groundAt(ground, wx, wz, blocksPerUnit, feet, true);
                  this.stoodLow[i] = groundAt(ground, wx, wz, blocksPerUnit, feet, false);
               }
               // down or up softly; but its middle is never in the ground
               this.follow(i, this.stoodOn[i], dt);
               this.atLeast(i, this.stoodLow[i]);
               this.seen(i, 0, this.stoodOn[i], dt);
               this.swinging[i] = false;
            } else {
               float here = groundAt(ground, wx, wz, blocksPerUnit, feet, false);
               float under = groundAt(ground, wx, wz, blocksPerUnit, feet, true);
               // 2.1.0: just down from a flight, it starts from the ground that is under it now. (A dragon that loses its pilot in
               // the air - told to sit up there, or its rider gets off - falls for six ticks before it flies by itself again,
               // and for those its own feet are its ground. That height stayed in `loose` all the way down: it landed on a
               // meadow with its front up as far as it goes, for as long as seven seconds.)
               if (this.aloft[i]) {
                  this.stoodOn[i] = under;
                  this.loose[i] = this.support[i];
               }
               float[] swing = planned ? this.swings[gaitNow][i] : null;
               float plan = Float.NaN;
               float seen = Float.NaN;
               float less = 0.0F; // the part of the clip's own lift that is left out
               float sight = CLEAR_AHEAD + Math.abs(this.along) * 0.8F; // the faster, the further ahead it has to look
               float togo = sight; // how far ahead the paw still goes before it lands
               if (swing != null) {
                  // s: how much of its time in the air is over. Then it lands where the clip puts it down, and the body
                  // will be further on by what is left of that time.
                  float since = cycle - swing[0];
                  since -= (float)Math.floor(since);
                  float s = since <= swing[1] ? since / swing[1] : since - swing[1] < (1.0F - swing[1]) * 0.5F ? 1.0F : 0.0F;
                  float ticks = (1.0F - s) * swing[1] / Math.max(this.gaitRate, 1.0E-4F);
                  float near = 1.0F - (float)Math.exp(-ticks / 2.5F); // how much closer to where it is headed it gets by then
                  double lx = swing[2] + this.offX[i] + (tx - this.offX[i]) * near;
                  double lz = swing[3] + this.offZ[i] + (tz - this.offZ[i]) * near - (1.0F - s) * swing[1] * stride;
                  togo = Math.max(0.0F, Math.min(sight, (float)(mz - lz)));
                  float land = groundAt(ground, x + (lx * cos + lz * sin) * blocksPerUnit, z + (-lx * sin + lz * cos) * blocksPerUnit, blocksPerUnit, feet, true);
                  if (!this.swinging[i]) {
                     this.swinging[i] = true;
                     this.fromG[i] = this.stoodOn[i];
                     this.toG[i] = land;
                  } else {
                     this.toG[i] += (land - this.toG[i]) * quick;
                  }
                  // up a step: rise first, then go over it; down a step: go over the edge first, then sink
                  float d = this.toG[i] - this.fromG[i];
                  plan = this.fromG[i] + d * (d >= 0.0F ? smooth(s / 0.55F) : smooth((s - 0.45F) / 0.55F));
                  seen = this.fromG[i] + d * smooth(s);
                  // up a step the plan itself lifts the paw; the whole lift of the clip on top would only fold the leg for nothing
                  less = 0.75F * Math.max(0.0F, Math.min(1.0F, d / 8.0F));
               } else {
                  this.swinging[i] = false;
               }
               // and whatever the plan says, clear of the ground under the paw and a little ahead of it
               float clear = under;
               if (heading != 0.0F && togo > 0.05F) {
                  double e = togo * heading * blocksPerUnit;
                  clear = Math.max(clear, groundAt(ground, wx - sin * e, wz - cos * e, blocksPerUnit, feet, true));
               }
               // with a plan the lift of the clip counts: the paw only has to be CLEAR above what is in its way
               float up = Math.max(0.0F, this.clipY[i]);
               less = Math.max(less, this.skim[i]);
               this.follow(i, Math.max((Float.isNaN(plan) ? clear : plan) - up * less, clear - up + Math.min(CLEAR, up)), dt);
               // Up first, then ahead: where the paw is not yet as high as the ground under its toes, it is held back
               // (as far as it takes, found by halving so that it does not jump) until it has risen above it.
               float bottom = this.base[i] + up + this.lift[i] + 0.05F;
               float need = 0.0F;
               if (heading > 0.0F && under > bottom) {
                  float lo = 0.0F;
                  float hi = HOLD_MOST;
                  // The NEAREST place further back at which nothing is in its way: looked for in steps of half a unit, then
                  // exactly. (Halving the whole stretch at once found any such place - between two blocks a far one, and the
                  // paw was pulled back five units in a frame: the legs snapped when the dragon trotted over single blocks.)
                  hi = -1.0F;
                  for (float back = HOLD_STEP; back <= HOLD_MOST + 1.0E-3F; back += HOLD_STEP) {
                     if (this.groundAt(ground, wx + sin * back * blocksPerUnit, wz + cos * back * blocksPerUnit, blocksPerUnit, feet, true) <= bottom) {
                        hi = back;
                        lo = back - HOLD_STEP;
                        break;
                     }
                  }
                  if (hi < 0.0F) {
                     need = -1.0F; // something is in the way further back as well: only up helps
                  } else {
                     for (int n = 0; n < 4; n++) {
                        float mid = (lo + hi) * 0.5F;
                        if (this.groundAt(ground, wx + sin * mid * blocksPerUnit, wz + cos * mid * blocksPerUnit, blocksPerUnit, feet, true) > bottom) {
                           lo = mid;
                        } else {
                           hi = mid;
                        }
                     }
                     need = hi;
                  }
               }
               // A paw that is held back waits where it is - it is never pulled backwards over the ground (by more than
               // HOLD_BACK units a frame). Where waiting is not enough - a block right beside or behind it as well, on a
               // way across the blocks at a slant - only up helps. (The nearest free place can be five units back: the
               // paw jumped there in one frame as it left the ground.)
               if (need > 0.0F && !Double.isNaN(this.drawnX[i])) {
                  float fell = (float)(((wx - this.drawnX[i]) * sin + (wz - this.drawnZ[i]) * cos) / blocksPerUnit); // how far behind where it was drawn last
                  float most = Math.max(0.0F, -fell) + HOLD_BACK;
                  if (need > most) {
                     this.hold[i] += most;
                     need = -1.0F;
                  }
               }
               if (need < 0.0F) {
                  // (At once only for what is under the INNER part of the paw. Where just its rim has come over a block -
                  // a paw that drifts back while the dragon stops - the spring lifts it in a tick or two: lifted at once
                  // it jumped half a block in a frame, with its rim a hair inside the block's side.)
                  double heldZ = cz + this.offZ[i] + Math.min(HOLD_MOST, this.hold[i]);
                  this.atLeast(i, this.groundInner(ground, x + (mx * cos + heldZ * sin) * blocksPerUnit, z + (-mx * sin + heldZ * cos) * blocksPerUnit, blocksPerUnit, feet) - up - this.lift[i]);
               } else if (need > 0.0F) {
                  this.hold[i] += need;
               }
               this.hold[i] = need != 0.0F ? Math.min(HOLD_MOST, this.hold[i]) : this.hold[i] * (float)Math.exp(-dt / 0.7F);
               this.atLeast(i, here + 0.1F - up - this.lift[i]);
               if (Float.isNaN(seen)) {
                  // without a plan the body follows the ground under the paw only slowly: the paw may just be passing over a bump
                  if (this.mode[i] != 2) {
                     this.loose[i] = this.support[i];
                  }
                  this.loose[i] += (under - this.loose[i]) * ease;
                  this.seen(i, 2, this.loose[i], dt);
               } else {
                  this.seen(i, 1, seen, dt);
               }
               this.stoodOn[i] = under;
            }
         } else if (onGround) {
            this.base[i] = this.support[i] = feet;
            this.vel[i] = 0.0F;
            this.swinging[i] = false;
         }
         if (onGround) {
            this.aloft[i] = false;
         }
         double shownX = cx + this.offX[i];
         double shownZ = cz + this.offZ[i] + this.hold[i];
         this.drawnX[i] = x + (shownX * cos + shownZ * sin) * blocksPerUnit;
         this.drawnZ[i] = z + (-shownX * sin + shownZ * cos) * blocksPerUnit;
         // (Two clips blended in a change of gait can put a paw under the ground - it is kept on it: that is the max with 0.)
         float ty = (onGround ? Math.max(-26.0F, this.base[i] - feet) + Math.max(0.0F, this.clipY[i]) : this.clipY[i]) + this.lift[i];
         this.tall[i] = ty;
         if (moved || Math.abs(this.offX[i]) > 1.0E-3F || Math.abs(this.offZ[i] + this.hold[i]) > 1.0E-3F || Math.abs(ty - this.clipY[i]) > 1.0E-3F) {
            // a place that is out of reach sideways is let go of; ground that is too far below is just not reached
            float behind = this.reach(pose, i, this.ankleAt(i, this.offX[i], ty, this.offZ[i] + this.hold[i], p));
            if (this.standing(i) && behind > RELEASE && this.offset(i) > 1.0F) {
               this.step(i);
            }
            changed = true;
         }
      }
      this.captured = false;
      if (changed) {
         pose.solve();
      }
      this.tailOffGround(pose, x, z, cos, sin, blocksPerUnit, feet, terrain ? ground : null, fresh, dt, rest);
   }

   /**
    * The tail lies on nothing. Every part is looked at in its middle and at its far end. A part is turned up for what
    * the points after its joint need (a point right behind a joint is lifted by the parts before it: the lever is
    * longer there): eased where a point is nearer to the ground under it than TAIL_CLEAR - with room to spare the
    * part comes back down - and at once where it would really touch (TAIL_SOFT nearer): the tip of a long tail comes
    * down fast when the body levels out. From the root to the tip, each part seeing what the ones before it did.
    */
   private void tailOffGround(Rig3Pose pose, double x, double z, double cos, double sin, float blocksPerUnit, float feet, Ground ground, boolean fresh, float dt, float rest) {
      float ease = fresh ? 1.0F : 1.0F - (float)Math.exp(-dt / TAIL_EASE);
      Vector3f p = new Vector3f();
      Vector3f q = new Vector3f();
      float[] under = this.tailGround;
      for (int k = 0; k < 14; k++) {
         int bone = this.tailAll[k / 2];
         under[k] = Float.NaN;
         if (ground != null && bone >= 0) {
            pose.point(bone, this.data.pivot[bone * 3], this.data.pivot[bone * 3 + 1], this.data.pivot[bone * 3 + 2] + this.tailLong[k / 2] * (k % 2 + 1) * 0.5F, p);
            // the highest ground under the point AND a little to every side of it (TAIL_SIDE): the tail has a width, and
            // when the dragon turns on the spot its tip sweeps sideways a quarter of a block a frame - looking only right
            // under its middle, it was in the block beside it for a frame before it was lifted
            double wx = x + (p.x * cos + p.z * sin) * blocksPerUnit;
            double wz = z + (-p.x * sin + p.z * cos) * blocksPerUnit;
            double g = ground.height(wx, wz);
            for (int side = 0; side < 4; side++) {
               double h = ground.height(wx + (side == 0 ? TAIL_SIDE : side == 1 ? -TAIL_SIDE : 0.0), wz + (side == 2 ? TAIL_SIDE : side == 3 ? -TAIL_SIDE : 0.0));
               if (!Double.isNaN(h) && (Double.isNaN(g) || h > g)) {
                  g = h;
               }
            }
            under[k] = Double.isNaN(g) ? Float.NaN : (float)(g / blocksPerUnit);
         }
      }
      for (int k = 0; k < 7; k++) {
         int bone = this.tailAll[k];
         if (bone < 0) {
            continue;
         }
         // the most any point after this joint asks of it, as the sine of the turn: with the margin, and without
         float soft = -1.0F;
         float hard = 0.0F;
         joint(pose, bone, q);
         for (int j = k * 2; j < 14; j++) {
            int other = this.tailAll[j / 2];
            if (other < 0 || Float.isNaN(under[j])) {
               continue;
            }
            pose.point(other, this.data.pivot[other * 3], this.data.pivot[other * 3 + 1], this.data.pivot[other * 3 + 2] + this.tailLong[j / 2] * (j % 2 + 1) * 0.5F, p);
            float lever = p.distance(q);
            if (lever < TAIL_LEVER) {
               continue;
            }
            float low = under[j] + TAIL_CLEAR[j / 2] - TAIL_SOFT * rest - (feet + p.y); // (at rest it may lie down: no margin)
            soft = Math.max(soft, low / lever);
            hard = Math.max(hard, (low - TAIL_SOFT * (1.0F - rest)) / lever);
         }
         float now = this.tailUp[k];
         float goal = ground == null ? 0.0F : now + (float)Math.toDegrees(Math.asin(Math.max(-0.3F, Math.min(1.0F, soft)))) * 0.6F;
         float next = now + (Math.max(0.0F, Math.min(TAIL_UP_MOST, goal)) - now) * ease;
         if (hard > 0.0F) {
            next = Math.max(next, Math.min(TAIL_UP_MOST, now + (float)Math.toDegrees(Math.asin(Math.min(1.0F, hard))) * (k < 6 ? 0.8F : 1.0F)));
         }
         if (Math.abs(next - now) > 1.0E-3F) {
            pose.turn(bone, now - next, 0.0F, 0.0F);
            pose.solveFrom(bone);
            this.tailUp[k] = next;
         }
      }
   }

   private void step(int leg) {
      this.stepT[leg] = 0.0F;
      this.landWas[leg] = Float.NaN;
      this.fromX[leg] = this.offX[leg];
      this.fromZ[leg] = this.offZ[leg];
      this.steps++;
   }

   /** remembers the place in the world of a point given in the body's frame */
   private void lock(int leg, float mx, float mz, double x, double z, double cos, double sin, float blocksPerUnit) {
      this.lockX[leg] = x + (mx * cos + mz * sin) * blocksPerUnit;
      this.lockZ[leg] = z + (-mx * sin + mz * cos) * blocksPerUnit;
   }
}
