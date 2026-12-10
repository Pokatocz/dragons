package com.pokato.skywyrms.anim;

/**
 * 2.0: the animator of the reworked dragons (rig 2 - see docs/rework-2.0.md for the bones and the meaning of the axes).
 *
 * What makes these dragons move like animals and not like toys:
 * - Every foot is placed on the ground first and the leg is bent to reach it (inverse kinematics in the frame of the
 *   ground), so whatever the body does above - breathing, swaying, crouching, sitting down - the feet stay where they stand.
 * - Hips and chest are separate: they turn against each other with every step, the head stays level, the tail follows late.
 * - Three gaits picked by speed: walk (one foot at a time), trot (diagonal pairs) and gallop (hind pair, then front pair,
 *   the spine flexes and the body leaps). The cycle is driven by the distance really covered (AnimState.gait / stride).
 * - Wings have an arm, a forearm, a hand and four fingers. In flight the beat travels along them like a whip and the
 *   fingers close on the way up; on the ground the fingers shut like a fan and the wing folds along the flank.
 */
public final class DragonAnimator2 {
   private static final float PI = (float) Math.PI;
   private static final String[] NECK = new String[]{"neck1", "neck2", "neck3", "neck4", "neck5"};
   private static final String[] TAIL = new String[]{"tail1", "tail2", "tail3", "tail4", "tail5", "tail6", "tail7", "tail8"};
   private static final float[] NECK_FLY = new float[]{-0.22F, -0.1F, -0.02F, 0.05F, 0.08F};
   private static final float[] LOOK_YAW = new float[]{0.08F, 0.12F, 0.16F, 0.18F, 0.18F};
   private static final float[] LOOK_PITCH = new float[]{0.05F, 0.08F, 0.14F, 0.2F, 0.2F};
   private static final float[] FINGER_SHUT = new float[]{-0.03F, -0.1F, -0.17F, -0.24F};

   private DragonAnimator2() {
   }

   /** Model pixels covered by one walk cycle at a ground speed (model pixels per tick). Longer legs take longer steps. */
   public static float stride(float speedPx, float legScale) {
      return clamp(22.0F + 8.0F * speedPx, 22.0F, 92.0F) * legScale;
   }

   /** 0 = walk, 1 = full gallop. */
   public static float runOf(float speedPx) {
      return smooth(3.0F, 5.6F, speedPx);
   }

   /** Part of the cycle a foot spends on the ground. */
   public static float duty(float run) {
      return lerp(0.62F, 0.3F, run);
   }

   public static void animate(Skeleton s, AnimState a) {
      s.reset();
      float t = a.time;
      float fly = c01(a.fly);
      float ground = 1.0F - fly;
      float sit = smooth(0.0F, 1.0F, c01(a.sit)) * ground;
      float stand = ground * (1.0F - sit);
      float walk = c01(a.step) * stand;
      float run = c01(a.run);
      float gl = c01(a.glide);
      float speed = c01(a.speed);
      float hover = fly * (1.0F - smooth(0.12F, 0.55F, speed)) * (1.0F - gl);
      float stoop = fly * smooth(0.0F, 1.0F, c01(a.stoop));
      float dive = Math.max(fly * smooth(0.3F, 0.9F, -a.vertVel) * c01((-a.pitch - 0.15F) * 2.0F), stoop);
      float climb = fly * c01(a.vertVel);
      float breath = c01(a.breath);
      float roar = smooth(0.0F, 1.0F, c01(a.roar));
      float hurt = c01(a.hurt);
      float bite = c01(a.bite);
      float flare = c01(a.flare);
      float idleW = c01(a.idleW) * ground * (1.0F - breath) * (1.0F - roar);
      float idleT = c01(a.idleT);
      Bone root = s.get("root");
      Bone hips = s.get("hips");
      Bone sp1 = s.get("spine1");
      Bone sp2 = s.get("spine2");
      Bone head = s.get("head");
      Bone jaw = s.get("jaw");
      Bone[] neck = new Bone[5];
      Bone[] tail = new Bone[8];

      for (int i = 0; i < 5; i++) {
         neck[i] = s.get(NECK[i]);
      }

      for (int i = 0; i < 8; i++) {
         tail[i] = s.get(TAIL[i]);
      }

      // ---------------------------------------------------------------- attitude of the whole body in flight
      root.rx += -a.pitch - hover * 0.22F;
      root.rz += -a.roll;
      float f = a.flapPhase;
      float flapW = 1.0F - gl;
      root.y += fly * flapW * 1.3F * cos(f + 0.4F) * (1.0F - 0.5F * dive); // the body rises on the down stroke

      // ---------------------------------------------------------------- breathing and weight (always there)
      float br = sin(t * 0.085F);
      sp2.rx += -0.012F * br * (1.0F - 0.5F * fly);
      sp1.rx += 0.008F * sin(t * 0.085F - 0.9F);
      jaw.rx += 0.02F * (1.0F + br);
      float bodyY = 0.35F * br * ground;
      float shift = sin(t * 0.027F) * stand * (1.0F - walk);
      hips.rz += 0.018F * shift;
      sp2.rz += -0.014F * shift;
      hips.x += 0.6F * shift;

      // ---------------------------------------------------------------- the walk cycle
      float gp = a.gait - (float) Math.floor(a.gait);
      float wp = gp * 2.0F * PI;
      float duty = duty(run);
      float trot = smooth(0.08F, 0.45F, run);
      float gal = smooth(0.55F, 0.9F, run);
      float pBL = 0.0F;
      float pBR = lerp(0.5F, 0.1F, gal);
      float pFL = lerp(lerp(0.25F, 0.5F, trot), 0.45F, gal);
      float pFR = lerp(lerp(0.75F, 1.0F, trot), 0.57F, gal);
      float dip = DragonAnimator.bodyDip(a);
      float low = Math.max(0.0F, a.low) * stand;
      float down = low + dip + 9.0F * sit;
      float reach = reach(s, down);
      float stride = a.stride;
      if (Math.abs(stride) * duty > reach) {
         duty = Math.max(0.2F, reach / Math.max(1.0F, Math.abs(stride)));
      }

      float travel = clamp(stride * duty, -reach, reach) * walk;
      float dir = clamp(stride / 24.0F, -1.0F, 1.0F);
      float uBL = wp - pBL * 2.0F * PI;
      float uFL = wp - pFL * 2.0F * PI;
      float swayAmp = walk * dir * (0.075F - 0.05F * run);
      float hipsYaw = swayAmp * cos(uBL);
      float chestYaw = swayAmp * cos(uFL);
      float hipsRoll = -walk * 0.03F * sin(uBL);
      float chestRoll = -walk * 0.03F * sin(uFL);
      float bob = walk * (1.0F - gal) * (0.5F + 1.2F * run) * cos(2.0F * (wp - duty * PI)) + walk * gal * 2.4F * cos(wp - 2.2F);
      float flex = walk * gal * 0.09F * sin(wp - 1.3F); // gallop: the back arches and stretches
      bodyY += low + bob;
      hips.y += bodyY + dip + 9.0F * sit;
      hips.ry += hipsYaw;
      hips.rz += hipsRoll;
      hips.rx += flex * 0.6F - 0.24F * sit;
      sp1.ry += (chestYaw - hipsYaw) * 0.5F;
      sp2.ry += (chestYaw - hipsYaw) * 0.5F;
      sp1.rz += (chestRoll - hipsRoll) * 0.5F;
      sp2.rz += (chestRoll - hipsRoll) * 0.5F;
      sp1.rx += -flex * 0.5F + 0.09F * sit + walk * gal * 0.05F * cos(wp - 2.2F);
      sp2.rx += -flex * 0.5F + 0.08F * sit + 0.03F * run * walk;

      for (int i = 0; i < 3; i++) { // the head stays on course while the chest turns under it
         neck[i].ry -= chestYaw * 0.32F;
         neck[i].rz -= chestRoll * 0.3F;
      }

      neck[1].rx += walk * (0.03F + 0.03F * gal) * cos(2.0F * wp + 0.4F);
      neck[3].rx -= walk * (0.03F + 0.03F * gal) * cos(2.0F * wp + 0.4F);
      neck[0].rx += flex * 0.5F + 0.06F * sit;
      tail[0].ry -= hipsYaw * 0.6F;

      for (int i = 0; i < 8; i++) { // the tail follows the hips late, like a whip
         tail[i].ry += -walk * dir * (0.045F + 0.016F * i) * (1.0F - 0.4F * run) * cos(uBL - 0.55F * (i + 1));
         tail[i].rx += walk * (0.008F + 0.006F * i) * cos(2.0F * wp - 0.45F * i) - flex * 0.08F + walk * run * 0.004F;
      }

      // ---------------------------------------------------------------- legs: every foot is put on the ground
      float legW = 1.0F - smooth(0.0F, 0.5F, fly);
      if (legW > 0.001F) {
         float[] rh = DragonAnimator.rotZYX(hips.rx, hips.ry, hips.rz);
         float[] th = new float[]{hips.x, hips.y, hips.z};
         float[] r1 = DragonAnimator.mul(rh, DragonAnimator.rotZYX(sp1.rx, sp1.ry, sp1.rz));
         float[] t1 = add(th, rh, sp1.x, sp1.y, sp1.z);
         float[] r2 = DragonAnimator.mul(r1, DragonAnimator.rotZYX(sp2.rx, sp2.ry, sp2.rz));
         float[] t2 = add(t1, r1, sp2.x, sp2.y, sp2.z);
         float liftH = (2.6F + 2.4F * run + 0.05F * Math.abs(travel)) * walk;
         step(s, "leg_bl", false, rh, th, gp - pBL, duty, travel, liftH, -5.0F * sit, legW);
         step(s, "leg_br", false, rh, th, gp - pBR, duty, travel, liftH, -5.0F * sit, legW);
         step(s, "leg_fl", true, r2, t2, gp - pFL, duty, travel, liftH * 1.15F, 0.0F, legW);
         step(s, "leg_fr", true, r2, t2, gp - pFR, duty, travel, liftH * 1.15F, 0.0F, legW);
      }

      float tuck = smooth(0.2F, 0.9F, fly) * (1.0F - 0.4F * hover) * (1.0F - 0.6F * flare);
      if (tuck > 0.001F) { // in the air the legs fold against the body
         for (int k = 0; k < 2; k++) {
            String side = k == 0 ? "l" : "r";
            toward(s.get("leg_f" + side), 1.1F, tuck);
            toward(s.get("leg_f" + side + "_shin"), -1.95F, tuck);
            toward(s.get("leg_f" + side + "_foot"), 0.9F, tuck);
            toward(s.get("leg_b" + side), 0.7F, tuck);
            toward(s.get("leg_b" + side + "_shin"), 0.45F, tuck);
            toward(s.get("leg_b" + side + "_hock"), 0.2F, tuck);
            toward(s.get("leg_b" + side + "_foot"), 0.8F, tuck);
         }
      }

      // ---------------------------------------------------------------- neck and head
      for (int i = 0; i < 5; i++) {
         neck[i].ry += 0.018F * sin(t * 0.045F - i * 0.5F) * (1.0F - 0.5F * sit);
         neck[i].rx += 0.012F * sin(t * 0.06F + i * 0.8F);
         if (fly > 0.001F) { // stretched forward in flight; in a climb the nose points where the dragon goes, not back
            neck[i].rx += (NECK_FLY[i] - neck[i].rx0) * fly * 0.9F;
            neck[i].rx += fly * flapW * 0.028F * sin(f - 0.5F * (4 - i) - 0.3F) + climb * 0.045F - dive * 0.02F;
         }
      }

      head.rx += (0.12F - head.rx0) * fly * 0.9F + fly * flapW * 0.03F * sin(f + 0.9F) + climb * 0.05F;
      float turn = clamp(a.yawVel, -1.0F, 1.0F) * (0.35F + 0.65F * fly) + clamp(a.roll, -1.0F, 1.0F) * 0.35F * fly;
      float yaw = clamp(a.headYaw, -1.5F, 1.5F);
      float pit = clamp(a.headPitch, -0.9F, 0.9F) * (1.0F - 0.6F * fly);

      for (int i = 0; i < 5; i++) {
         neck[i].ry += yaw * LOOK_YAW[i] + turn * (0.04F + 0.025F * i);
         neck[i].rx += pit * LOOK_PITCH[i];
         neck[i].rz += -turn * 0.03F * fly;
      }

      head.ry += yaw * 0.28F + turn * 0.1F;
      head.rx += pit * 0.33F;
      head.rz += yaw * 0.08F;

      // ---------------------------------------------------------------- tail
      for (int i = 0; i < 8; i++) {
         float ph = t * 0.07F - i * 0.55F;
         tail[i].ry += (0.03F + 0.016F * i) * sin(ph) * (1.0F - 0.5F * fly) * (1.0F - 0.6F * sit);
         tail[i].rx += 0.008F * (1 + i) * sin(t * 0.05F - i * 0.4F) * ground;
         tail[i].ry += -turn * (0.03F + 0.022F * i);
         tail[i].ry += sit * 0.2F;
         if (fly > 0.001F) {
            tail[i].rx += ((i == 0 ? -0.06F : 0.015F) - tail[i].rx0) * fly;
            tail[i].rx += fly * flapW * (0.02F + 0.008F * i) * sin(f - 0.5F * i - 1.0F) + climb * 0.03F - dive * 0.02F;
         }
      }

      // ---------------------------------------------------------------- breath, roar, bite, hurt
      if (breath > 0.001F) {
         neck[0].rx += 0.3F * breath;
         neck[1].rx += 0.16F * breath;
         neck[3].rx -= 0.14F * breath;
         neck[4].rx -= 0.16F * breath;
         head.rx -= 0.1F * breath;
         jaw.rx += 0.6F * breath + 0.03F * breath * sin(t * 1.3F);
         head.ry += 0.02F * breath * sin(t * 0.9F);
         sp2.rx += 0.03F * breath * stand;
      }

      if (roar > 0.001F) {
         neck[0].rx -= 0.16F * roar;
         neck[2].rx -= 0.12F * roar;
         head.rx -= 0.3F * roar;
         jaw.rx += 0.85F * roar + 0.04F * roar * sin(t * 2.1F);
         head.rz += 0.05F * roar * sin(t * 1.7F);
         sp2.rx -= 0.05F * roar * stand;
         for (int i = 0; i < 8; i++) {
            tail[i].ry += roar * 0.03F * sin(t * 1.1F + i);
         }
      }

      if (bite > 0.001F) {
         float lunge = smooth(0.0F, 0.3F, bite) * (1.0F - smooth(0.55F, 1.0F, bite));
         neck[0].rx += 0.34F * lunge;
         neck[1].rx += 0.2F * lunge;
         neck[3].rx -= 0.22F * lunge;
         neck[4].rx -= 0.2F * lunge;
         head.rx -= 0.12F * lunge;
         jaw.rx += 0.8F * smooth(0.0F, 0.22F, bite) * (1.0F - smooth(0.5F, 0.62F, bite));
         sp2.rx += 0.04F * lunge * stand;
      }

      if (hurt > 0.001F) {
         neck[0].rx -= 0.16F * hurt;
         neck[2].rx -= 0.1F * hurt;
         head.rx -= 0.12F * hurt;
         head.ry += hurt * 0.26F * sin(t * 2.2F);
         head.rz += hurt * 0.12F * sin(t * 2.9F + 1.0F);
         sp2.rz += hurt * 0.045F * sin(t * 2.6F);
         jaw.rx += 0.3F * hurt;
      }

      // ---------------------------------------------------------------- small things a resting dragon does
      float stretch = 0.0F;
      if (idleW > 0.001F && a.idle != AnimState.IDLE_NONE) {
         float e = smooth(0.0F, 0.2F, idleT) * (1.0F - smooth(0.75F, 1.0F, idleT)) * idleW;
         if (a.idle == AnimState.IDLE_LOOK_L || a.idle == AnimState.IDLE_LOOK_R) {
            float sd = a.idle == AnimState.IDLE_LOOK_L ? 1.0F : -1.0F;
            for (int i = 0; i < 5; i++) {
               neck[i].ry += sd * e * 0.17F;
            }

            head.ry += sd * e * 0.3F;
            head.rz += sd * e * 0.1F;
         } else if (a.idle == AnimState.IDLE_YAWN) {
            neck[1].rx -= 0.12F * e;
            head.rx -= 0.25F * e;
            jaw.rx += 0.8F * e;
         } else if (a.idle == AnimState.IDLE_STRETCH) {
            stretch = e;
            sp2.rx += 0.1F * e;
            hips.rx -= 0.06F * e;
            neck[0].rx += 0.18F * e;
            for (int i = 0; i < 8; i++) {
               tail[i].rx += 0.03F * e;
            }
         } else if (a.idle == AnimState.IDLE_SHAKE) {
            float sh = e * sin(t * 2.4F);
            head.rz += 0.3F * sh;
            sp2.rz += 0.06F * sh;
            hips.rz -= 0.05F * sh;
            for (int i = 0; i < 5; i++) {
               neck[i].rz += 0.07F * sh;
            }
         }
      }

      // ---------------------------------------------------------------- wings
      float lift = c01(a.wingLift);
      float unfold = Math.max(fly, Math.max(0.3F * roar, 0.14F * hurt) * (1.0F - 0.5F * sit));
      unfold = Math.max(unfold, Math.max(0.8F * lift, 0.55F * stretch));
      wings(s, a, unfold, fly, gl, hover, dive, stoop, climb, flare, br, walk, wp);
      s.get("saddle").visible = a.saddled;
   }

   // ------------------------------------------------------------------------------------------------ legs

   /** How far a planted foot can travel under the body before the shortest leg is stretched out. */
   private static float reach(Skeleton s, float down) {
      float out = 60.0F;

      for (int k = 0; k < 2; k++) {
         boolean front = k == 0;
         String name = front ? "leg_fl" : "leg_bl";
         Bone t = s.get(name);
         Bone sh = s.get(name + "_shin");
         float l1 = sh.y0;
         float l2 = front ? s.get(name + "_foot").y0 : s.get(name + "_hock").y0;
         if (l1 > 0.0F && l2 > 0.0F) {
            float h = l1 * cos(t.rx0) + l2 * cos(t.rx0 + sh.rx0) - down;
            float r = l1 + l2 - 0.6F;
            out = Math.min(out, 1.8F * (float) Math.sqrt(Math.max(1.0F, r * r - h * h)));
         }
      }

      return out;
   }

   /** One leg of the walk cycle: where the paw should be now (planted and moving back with the ground, or lifted and swinging forward). */
   private static void step(Skeleton s, String name, boolean front, float[] pR, float[] pT, float u, float duty, float travel, float liftH, float shiftZ, float w) {
      u -= (float) Math.floor(u);
      float off;
      float lift = 0.0F;
      float toe = 0.0F;
      float hock = 0.0F;
      if (u < duty) {
         float k = u / duty;
         off = travel * (k - 0.5F);
         toe = 0.3F * smooth(0.8F, 1.0F, k) * clamp(travel / 12.0F, -1.0F, 1.0F); // the heel leaves the ground first
      } else {
         float v = (u - duty) / (1.0F - duty);
         float m = Math.min(1.0F, (1.0F - duty) / duty);
         float v2 = v * v;
         float v3 = v2 * v;
         off = travel * ((2.0F * v3 - 3.0F * v2 + 1.0F) * 0.5F + (v3 - 2.0F * v2 + v) * m + (-2.0F * v3 + 3.0F * v2) * -0.5F + (v3 - v2) * m);
         float arc = sin(PI * v);
         lift = liftH * arc * (0.55F + 0.45F * arc);
         float amount = clamp(travel / 12.0F, -1.0F, 1.0F);
         toe = (0.3F * (1.0F - v) + arc * lerp(0.5F, -0.35F, v)) * amount;
         hock = -0.4F * arc * Math.abs(amount);
      }

      float[] rest = restAnkle(s, name, front);
      place(s, name, front, pR, pT, rest[0], rest[1] - lift, rest[2] + off + shiftZ, hock, toe, w);
   }

   /** The ankle (the joint just above the paw) of a leg standing at rest, in the frame of the root. */
   private static float[] restAnkle(Skeleton s, String name, boolean front) {
      Bone hips = s.get("hips");
      Bone t = s.get(name);
      Bone sh = s.get(name + "_shin");
      Bone ft = s.get(name + "_foot");
      float x = hips.x0 + t.x0 + sh.x0;
      float y = hips.y0 + t.y0;
      float z = hips.z0 + t.z0;
      float a1 = t.rx0;
      float a2 = a1 + sh.rx0;
      if (front) {
         Bone s1 = s.get("spine1");
         Bone s2 = s.get("spine2");
         x += s1.x0 + s2.x0;
         y += s1.y0 + s2.y0 + sh.y0 * cos(a1) + ft.y0 * cos(a2);
         z += s1.z0 + s2.z0 + sh.y0 * sin(a1) + ft.y0 * sin(a2);
      } else {
         Bone hk = s.get(name + "_hock");
         float a3 = a2 + hk.rx0;
         y += sh.y0 * cos(a1) + hk.y0 * cos(a2) + ft.y0 * cos(a3);
         z += sh.y0 * sin(a1) + hk.y0 * sin(a2) + ft.y0 * sin(a3);
      }

      return new float[]{x, y, z};
   }

   /**
    * Bends a leg so that its ankle is at (tx, ty, tz) in the frame of the root. pR / pT = where the part the leg hangs
    * from (hips or chest) is right now. The paw stays flat on the ground, the leg leans sideways as far as needed.
    */
   private static void place(Skeleton s, String name, boolean front, float[] pR, float[] pT, float tx, float ty, float tz, float hockTilt, float toe, float w) {
      Bone t = s.get(name);
      Bone sh = s.get(name + "_shin");
      Bone ft = s.get(name + "_foot");
      Bone hk = front ? null : s.get(name + "_hock");
      float dx = tx - (pT[0] + pR[0] * t.x + pR[1] * t.y + pR[2] * t.z);
      float dy = ty - (pT[1] + pR[3] * t.x + pR[4] * t.y + pR[5] * t.z);
      float dz = tz - (pT[2] + pR[6] * t.x + pR[7] * t.y + pR[8] * t.z);
      float lx = pR[0] * dx + pR[3] * dy + pR[6] * dz;
      float ly = pR[1] * dx + pR[4] * dy + pR[7] * dz;
      float lz = pR[2] * dx + pR[5] * dy + pR[8] * dz;
      float sideways = lx - sh.x0;
      float lean = (float) -Math.atan2(sideways, Math.max(ly, 1.0F));
      float vy = (float) Math.sqrt(ly * ly + sideways * sideways);
      float vz = lz;
      float pitch = (float) Math.atan2(pR[7], pR[8]);
      float l1 = sh.y0;
      float l2 = front ? ft.y0 : hk.y0;
      float a3 = 0.0F;
      if (!front) {
         a3 = t.rx0 + sh.rx0 + hk.rx0 + hockTilt - pitch;
         vy -= ft.y0 * cos(a3);
         vz -= ft.y0 * sin(a3);
      }

      float r = clamp((float) Math.sqrt(vy * vy + vz * vz), Math.abs(l1 - l2) + 0.5F, l1 + l2 - 0.25F);
      float sgn = front ? -1.0F : 1.0F;
      float knee = (float) Math.acos(clamp((l1 * l1 + l2 * l2 - r * r) / (2.0F * l1 * l2), -1.0F, 1.0F));
      float alpha = (float) Math.acos(clamp((l1 * l1 + r * r - l2 * l2) / (2.0F * l1 * r), -1.0F, 1.0F));
      float n1 = (float) Math.atan2(vz, vy) - sgn * alpha;
      float n2 = sgn * (PI - knee);
      t.rx += (n1 - t.rx) * w;
      sh.rx += (n2 - sh.rx) * w;
      t.rz += (lean - t.rz) * w;
      if (front) {
         ft.rx += (toe - pitch - n1 - n2 - ft.rx) * w;
      } else {
         hk.rx += (a3 - n1 - n2 - hk.rx) * w;
         ft.rx += (toe - pitch - a3 - ft.rx) * w;
      }

      ft.rz += (-lean - ft.rz) * w;
   }

   // ------------------------------------------------------------------------------------------------ wings

   private static void wings(Skeleton s, AnimState a, float unfold, float fly, float gl, float hover, float dive, float stoop, float climb, float flare, float br, float walk, float wp) {
      float f = a.flapPhase;
      float lock = 1.0F - smooth(0.3F, 0.9F, fly); // on the ground the wings are held, not beaten
      float sf = lerp(sin(f), 0.55F, lock);
      float cf = lerp(cos(f), 0.25F, lock);
      float flapW = 1.0F - gl;
      float amp = 0.62F * flapW * (1.0F + 0.28F * hover + 0.2F * climb) * (1.0F - 0.65F * dive) * (1.0F - 0.8F * stoop);
      float k = amp / 0.62F;
      float up = Math.max(0.0F, sf);
      float down = Math.max(0.0F, -sf);
      float upfold = (float) Math.pow(Math.max(0.0F, cf), 1.5) * k * (1.0F - lock);
      float flutter = (0.028F * sin(a.time * 1.1F) + 0.012F * sin(a.time * 0.37F)) * gl;
      Bone foreL = s.get("wing_l_fore");
      Bone handL = s.get("wing_l_hand");
      // the open wing: the beat runs from the shoulder to the finger tips, each part a little later than the one before
      float aRz = -(0.12F + amp * (0.85F * up - 0.35F * down) + 0.1F * gl - 0.08F * dive + 0.05F * stoop);
      float aRy = -(0.05F + 0.1F * upfold + 0.1F * dive + 0.12F * stoop) + 0.1F * flare + hover * 0.08F * -cf * flapW;
      float aRx = 0.1F * -cf * k + 0.04F * climb - 0.04F * dive - 0.06F * flare;
      float fRz = amp * 0.4F * (cf * 0.9689F + sf * 0.2474F) + 0.08F * gl + 0.04F * dive + 0.45F * amp * down;
      float fRy = foreL.ry0 + 0.32F * upfold - 0.5F * dive - 0.3F * stoop + 0.06F * flare;
      float fRx = 0.12F * -cf * k;
      float hRz = amp * 0.5F * (cf * 0.7648F + sf * 0.6442F) + 0.07F * gl - flutter + 0.3F * amp * down;
      float hRy = handL.ry0 - (0.06F + 0.3F * upfold + 0.5F * dive - 0.1F * stoop);
      float hRx = 0.1F * -(cf * 0.8776F + sf * 0.4794F) * k;
      float spread = 1.0F - 0.35F * upfold - 0.5F * dive - 0.3F * stoop;
      float[] eA;
      float[] eF;
      float[] eH;
      float skin;
      if (unfold >= 0.9999F) {
         eA = new float[]{aRx, aRy, aRz};
         eF = new float[]{fRx, fRy, fRz};
         eH = new float[]{hRx, hRy, hRz};
         skin = 1.0F - 0.12F * upfold - 0.2F * dive - 0.2F * stoop;
      } else {
         // folded: the arm points up and back, the forearm comes forward again, the closed hand lies back along the flank
         float[] k0a = DragonAnimator.frame(0.28F, -0.2F, 0.94F, 0.3F, 1.0F, 0.15F);
         float[] k0f = DragonAnimator.frame(0.1F, 0.1F, -0.98F, 0.28F, 1.0F, 0.0F);
         float[] k0h = DragonAnimator.frame(0.06F, 0.3F, 0.95F, 0.22F, 1.0F, 0.0F);
         float[] k1a = DragonAnimator.frame(0.55F, -0.72F, 0.42F, -0.15F, 0.35F, 1.0F);
         float[] k1f = DragonAnimator.frame(0.5F, -0.84F, -0.2F, 0.0F, 0.3F, 1.0F);
         float[] k1h = DragonAnimator.frame(0.78F, -0.56F, 0.28F, 0.0F, 0.25F, 1.0F);
         float[] k2a = DragonAnimator.rotZYX(aRx, aRy, aRz);
         float[] k2f = DragonAnimator.mul(k2a, DragonAnimator.rotZYX(fRx, fRy, fRz));
         float[] k2h = DragonAnimator.mul(k2f, DragonAnimator.rotZYX(hRx, hRy, hRz));
         float p = unfold * 2.0F;
         float[] A;
         float[] Fo;
         float[] H;
         if (p <= 1.0F) {
            A = DragonAnimator.slerp(k0a, k1a, smooth(0.0F, 0.85F, p));
            Fo = DragonAnimator.slerp(k0f, k1f, smooth(0.0F, 1.0F, p));
            H = DragonAnimator.slerp(k0h, k1h, smooth(0.15F, 1.0F, p));
         } else {
            float w = smooth(0.0F, 1.0F, p - 1.0F);
            A = DragonAnimator.slerp(k1a, k2a, w);
            Fo = DragonAnimator.slerp(k1f, k2f, w);
            H = DragonAnimator.slerp(k1h, k2h, w);
         }

         eA = DragonAnimator.euler(A);
         eF = DragonAnimator.euler(DragonAnimator.mulT(A, Fo));
         eH = DragonAnimator.euler(DragonAnimator.mulT(Fo, H));
         float folded = 1.0F - c01(p);
         eA[2] += (0.02F * br + walk * 0.04F * cos(2.0F * wp + 1.1F)) * folded; // folded wings breathe and bounce with the steps
         eA[0] += walk * 0.03F * sin(2.0F * wp + 0.4F) * folded;
         spread *= smooth(0.45F, 1.0F, unfold);
         skin = lerp(0.26F, 1.0F, smooth(0.3F, 1.0F, unfold));
      }

      for (int side = 0; side < 2; side++) {
         float m = side == 0 ? 1.0F : -1.0F;
         String n = side == 0 ? "wing_l" : "wing_r";
         set(s.get(n), eA, m);
         set(s.get(n + "_fore"), eF, m);
         set(s.get(n + "_hand"), eH, m);
         s.get(n + "_mem").sz = skin;
         s.get(n + "_fore_mem").sz = skin;
         float before = 0.0F;
         float beforeOpen = 0.0F;

         for (int i = 0; i < 4; i++) {
            Bone finger = s.get(n + "_f" + (i + 1));
            float open = finger.ry0 * m;
            float now = lerp(FINGER_SHUT[i], open, c01(spread));
            finger.ry = now * m;
            if (i > 0) { // the skin between two fingers is exactly as wide as the gap between them
               s.get(n + "_f" + (i + 1) + "_mem").sz = clamp((before - now) / Math.max(0.01F, beforeOpen - open), 0.08F, 1.2F);
            }

            before = now;
            beforeOpen = open;
         }

         s.get(n + "_f4_web").sz = Math.max(0.12F, c01(spread) * skin);
      }
   }

   private static void set(Bone b, float[] e, float m) {
      b.rx = e[0];
      b.ry = e[1] * m;
      b.rz = e[2] * m;
   }

   // ------------------------------------------------------------------------------------------------ helpers

   private static void toward(Bone b, float target, float w) {
      b.rx += (target - b.rx) * w;
      b.rz += (0.0F - b.rz) * w;
   }

   private static float[] add(float[] t, float[] r, float x, float y, float z) {
      return new float[]{t[0] + r[0] * x + r[1] * y + r[2] * z, t[1] + r[3] * x + r[4] * y + r[5] * z, t[2] + r[6] * x + r[7] * y + r[8] * z};
   }

   private static float sin(float v) {
      return (float) Math.sin(v);
   }

   private static float cos(float v) {
      return (float) Math.cos(v);
   }

   private static float c01(float v) {
      return v < 0.0F ? 0.0F : Math.min(v, 1.0F);
   }

   private static float clamp(float v, float lo, float hi) {
      return v < lo ? lo : Math.min(v, hi);
   }

   private static float lerp(float a, float b, float t) {
      return a + (b - a) * t;
   }

   private static float smooth(float e0, float e1, float x) {
      float t = c01((x - e0) / (e1 - e0));
      return t * t * (3.0F - 2.0F * t);
   }
}
