package com.pokato.skywyrms.rig3;

import com.pokato.skywyrms.anim.AnimState;

/**
 * 2.0: turns what a dragon is doing (AnimState) into a rig 3 pose. Keyframe clips made in tools/dragonlab are blended by
 * the state of the dragon, then code adds what keyframes cannot know: how steeply the body really climbs, the bank, where
 * the head looks, the open jaw, the tail and wing skin that lag behind.
 */
public final class Rig3Animator {
   private static final float DEG = (float)(180.0 / Math.PI);
   private static final float[] NECK_SHARE = {0.30F, 0.22F, 0.16F, 0.14F};
   private static final float[] LOOK_YAW = {0.12F, 0.2F, 0.26F, 0.42F};
   private static final float[] LOOK_PITCH = {0.08F, 0.14F, 0.26F, 0.52F};

   /**
    * 2.1.0: the bite (tools/dragonlab/bite_view.py draws it with the same numbers). Degrees of neck1, neck2, neck3 and the
    * head, + = up; on the ground, and in the air, where the neck is stretched already.
    */
   private static final float[][] BITE_WIND = {{12.0F, 10.0F, -6.0F, -15.0F}, {18.0F, 13.0F, -9.0F, -20.0F}};
   private static final float[][] BITE_STRIKE = {{-20.0F, -12.0F, 5.0F, 22.0F}, {-9.0F, -5.0F, 2.0F, 10.0F}};
   private static final float BITE_REACH = 1.1F;
   private static final float BITE_JAW = 34.0F;
   /** how long a bite takes, and when in it the jaws are shut (ticks) */
   public static final int BITE_TICKS = 12;
   public static final int BITE_SHUT = 5;

   private final Rig3Data data;
   private final Rig3Pose air;
   private final Rig3Pose ground;
   private final Rig3Data.Clip[] gaits;
   private final Rig3Data.Clip idle;
   private final Rig3Data.Clip fly;
   private final Rig3Data.Clip glide;
   private final Rig3Data.Clip climb;
   private final Rig3Data.Clip dive;
   private final Rig3Data.Clip hover;
   private final Rig3Data.Clip takeoff;
   private final Rig3Data.Clip land;
   private final Rig3Data.Clip sit;
   private final Rig3Data.Clip stretch;
   private final Rig3Data.Clip shake;
   private final Rig3Data.Clip look;
   private final Rig3Data.Clip yawn;
   private final int lidR;
   private final int lidL;
   private final int root;
   private final int jaw;
   private final int[] neck = new int[4];
   private final int[] tail = new int[7];
   /** the wing joints that fold: wing, wing_fore, hand - right, then left */
   private final int[] wingFold = new int[6];
   /**
    * 2.0.6: a steep dive. The dive clip holds the body 35 degrees down with the neck lifted (the head near level) and
    * the wings half folded; what the body pitched further went on the root, and the neck took most of it back - right
    * for a shallow dive, but in a plunge the body pointed 60 degrees down and the head still looked ahead, the wings
    * spread like a sail (reported 14 Dec). Past 35 degrees the head now goes down with the body and the wings fold
    * further back. -Dskywyrms.anim.plunge=off: as before, to compare.
    */
   private static final boolean STOOP = !"off".equals(System.getProperty("skywyrms.anim.plunge"));
   private static final float STOOP_WING = Float.parseFloat(System.getProperty("skywyrms.anim.stoopwing", "2"));
   /** how far the wing skin bulges out of the wings in the pose made last (units, up positive) */
   public float billow;
   /**
    * The tail trails behind a turn and behind a climb, more towards its tip: with tailLag the animator turns it by
    * that itself, at once (a server, the simulation). A client draws with springs instead (Rig3Springs), which get to
    * the same place late and swing past it.
    */
   public boolean tailLag = true;
   /**
    * How much of what was laid on in the last pose (0 .. 1): the take-off clip, the landing clip after touching down, the
    * landing clip as the flare before it, hovering, the dive, the glide, and the steps on the ground. Not used for
    * drawing - the checks of the lab read them (a landing pose high in the air is a fault whatever the bones look like).
    */
   public float wTakeoff;
   /** how far breath or roar have the jaws open in the pose made last (0 .. 1) */
   private float jawOpen;
   public float wLand;
   public float wFlare;
   public float wHover;
   public float wDive;
   public float wGlide;

   public Rig3Animator(Rig3Data data) {
      this.data = data;
      this.air = new Rig3Pose(data);
      this.ground = new Rig3Pose(data);
      this.gaits = new Rig3Data.Clip[data.gaitClip.length];
      for (int i = 0; i < this.gaits.length; i++) {
         this.gaits[i] = data.clips.get(data.gaitClip[i]);
      }
      this.idle = data.clips.get("idle");
      this.fly = data.clips.get("fly");
      this.glide = data.clips.get("glide");
      this.climb = data.clips.get("climb");
      this.dive = data.clips.get("dive");
      this.hover = data.clips.get("hover");
      this.takeoff = data.clips.get("takeoff");
      this.land = data.clips.get("land");
      this.sit = data.clips.get("sit");
      this.stretch = data.clips.get("stretch");
      this.shake = data.clips.get("shake");
      this.look = data.clips.get("look");
      this.yawn = data.clips.get("yawn");
      this.lidR = data.bone("lid_r");
      this.lidL = data.bone("lid_l");
      this.root = data.bone("root");
      this.jaw = data.bone("jaw");
      for (int i = 0; i < 3; i++) {
         this.neck[i] = data.bone("neck" + (i + 1));
      }
      this.neck[3] = data.bone("head");
      String[] fold = {"wing_r", "wing_fore_r", "hand_r", "wing_l", "wing_fore_l", "hand_l"};
      for (int i = 0; i < 6; i++) {
         this.wingFold[i] = data.bone(fold[i]);
      }
      for (int i = 0; i < 7; i++) {
         this.tail[i] = data.bone("tail" + (i + 1));
      }
   }

   private static float clamp01(float x) {
      return x < 0.0F ? 0.0F : Math.min(x, 1.0F);
   }

   private static float smooth(float x) {
      x = clamp01(x);
      return x * x * (3.0F - 2.0F * x);
   }

   private static float frac(float x) {
      return x - (float)Math.floor(x);
   }

   /** Fills the pose (angles and offsets; call pose.solve() afterwards). */
   public void animate(Rig3Pose pose, AnimState a) {
      float seconds = a.time / 20.0F;
      // ---------------------------------------------------------------- on the ground: standing, walking, running
      pose.layer(this.idle, seconds % this.idle.length, 1.0F);
      // sitting: the haunches go down, the hind paws come forward under the body (Rig3Feet has them step there)
      float sitW = this.sit == null ? 0.0F : smooth(a.sit);
      if (sitW > 0.0F) {
         pose.layer(this.sit, seconds % this.sit.length, sitW);
      }
      // with nothing to do: a stretch or a shake (the whole body, only standing) ...
      float act = clamp01(a.idleW) * smooth(a.idleT / 0.08F) * (1.0F - smooth((a.idleT - 0.9F) / 0.1F));
      if (act > 0.0F && a.idle == AnimState.IDLE_STRETCH && this.stretch != null) {
         pose.layer(this.stretch, a.idleT * this.stretch.length, act * (1.0F - sitW));
      } else if (act > 0.0F && a.idle == AnimState.IDLE_SHAKE && this.shake != null) {
         pose.layer(this.shake, a.idleT * this.shake.length, act * (1.0F - sitW));
      }
      float stepW = smooth(a.step);
      if (stepW > 0.0F) {
         // a.run says which gait (0 walk, 1 trot, 2 gallop); all gaits share the place in the cycle, so one runs into the next
         float u = frac(a.gait);
         float g = Math.max(0.0F, Math.min(this.gaits.length - 1, a.run));
         int lo = Math.min(this.gaits.length - 1, (int)g);
         float f = g - lo;
         Rig3Data.Clip first = this.gaits[lo];
         float firstU = lo == 0 && a.stride < 0.0F ? 1.0F - u : u; // walking backwards plays the walk backwards
         if (first == null) {
            // no such clip: the dragon stands
         } else if (f < 0.001F || lo + 1 >= this.gaits.length || this.gaits[lo + 1] == null) {
            pose.layer(first, firstU * first.length, stepW);
         } else {
            this.ground.layer(first, firstU * first.length, 1.0F);
            this.ground.layer(this.gaits[lo + 1], u * this.gaits[lo + 1].length, smooth(f));
            pose.blend(this.ground, stepW);
         }
      }

      // ---------------------------------------------------------------- in the air
      float flyW = smooth(a.fly);
      this.wTakeoff = this.wLand = this.wFlare = this.wHover = this.wDive = this.wGlide = 0.0F;
      float beat = frac((a.flapPhase - (float)(Math.PI / 2.0)) / (float)(Math.PI * 2.0));
      float pitch = a.pitch * DEG;
      float extraPitch = 0.0F;
      float flap = 0.0F;
      float steep = 0.0F;
      if (flyW > 0.001F) {
         steep = STOOP ? flyW * smooth((-pitch - 35.0F) / 25.0F) : 0.0F;
         float climbW = clamp01(pitch / 30.0F);
         float diveW = clamp01(Math.max(-pitch / 35.0F, a.stoop));
         float hoverW = (1.0F - smooth((a.speed - 0.04F) / 0.16F)) * (1.0F - Math.max(climbW, diveW)) * (1.0F - a.glide);
         this.wHover = hoverW * flyW;
         this.wDive = diveW * flyW;
         this.wGlide = clamp01(a.glide) * flyW;
         Rig3Pose air = this.air;
         air.layer(this.fly, beat * this.fly.length, 1.0F);
         air.layer(this.glide, seconds % this.glide.length, clamp01(a.glide));
         air.layer(this.climb, beat * this.climb.length, climbW);
         air.layer(this.dive, seconds % this.dive.length, diveW);
         air.layer(this.hover, beat * this.hover.length, hoverW);
         pose.blend(air, flyW);
         // the clips hold the body at 30 degrees up (climb) or 35 down (dive); the rest of the real pitch is added here
         float inClips = (climbW * 30.0F) * (1.0F - diveW) - diveW * 35.0F;
         extraPitch = (pitch - inClips) * (1.0F - hoverW) * flyW;
         flap = flyW * (1.0F - clamp01(a.glide)) * (1.0F - diveW);
      }

      // ---------------------------------------------------------------- leaving the ground and coming back
      // the landing clip after the touch-down - also under a take-off that begins before it is over
      float landW = 0.0F;
      if (this.land != null && a.land > 0.0F) {
         landW = 1.0F - smooth((a.land - 0.8F) / 0.2F);
         pose.layer(this.land, (a.landFrom + (1.0F - a.landFrom) * a.land) * this.land.length, landW);
         this.wLand = landW;
      }
      if (a.takeoff >= 0.0F && this.takeoff != null) {
         float x = a.takeoff / this.takeoff.length;
         // Out of standing the take-off clip is there in two ticks (both begin in the same pose). Out of a landing that is
         // still going on - wings up, body down in its legs - it comes in over the six ticks of its crouch: the dragon
         // gathers itself out of the landing and goes. (It used to replace the landing clip from one frame to the next.)
         float w = smooth(a.takeoff / (landW > 0.0F ? 0.3F : 0.1F)) * (1.0F - smooth((x - 0.82F) / 0.18F));
         pose.layer(this.takeoff, a.takeoff, w);
         this.wTakeoff = w;
         extraPitch *= 1.0F - w;
         flap *= 1.0F - w * (x < 0.42F ? 1.0F : 0.0F);
      } else if (this.land != null) {
         if (a.land > 0.0F) {
            // (laid on above)
         } else if (a.flare > 0.02F && a.fly > 0.5F) {
            // (the clip is all there after the first quarter of the flare: blended in as slowly as the flare itself grows,
            // its beginning - wings spread, body coming up - was never seen, only the end of the braking beat)
            float flareW = smooth(Math.min(1.0F, a.flare * 4.0F));
            pose.layer(this.land, 0.45F * a.flare * this.land.length, flareW);
            this.wFlare = flareW;
            extraPitch *= 1.0F - flareW;
         }
      }

      // ---------------------------------------------------------------- code on top of the clips
      float roll = -a.roll * DEG * flyW; // + = left side down
      float turn = -a.yawVel; // + = turning left
      pose.turn(this.root, extraPitch, 0.0F, roll);
      if (steep > 0.0F) {
         // the wings further back and closed (the right ones; the left mirrored)
         float w = steep * STOOP_WING;
         pose.turn(this.wingFold[0], 0.0F, -18.0F * w, 0.0F);
         pose.turn(this.wingFold[1], 0.0F, 22.0F * w, 0.0F);
         pose.turn(this.wingFold[2], 0.0F, -18.0F * w, 0.0F);
         pose.turn(this.wingFold[3], 0.0F, 18.0F * w, 0.0F);
         pose.turn(this.wingFold[4], 0.0F, -22.0F * w, 0.0F);
         pose.turn(this.wingFold[5], 0.0F, 18.0F * w, 0.0F);
      }
      float yaw = Math.max(-75.0F, Math.min(75.0F, -a.headYaw * DEG));
      // ... or a look round or a yawn, laid over standing or sitting (less of a look round when the head is turned already)
      float calm = clamp01(a.idleW) * (1.0F - flyW);
      if (calm > 0.0F && (a.idle == AnimState.IDLE_LOOK_L || a.idle == AnimState.IDLE_LOOK_R) && this.look != null) {
         pose.addDelta(this.look, a.idleT * this.look.length, calm * (1.0F - clamp01(Math.abs(yaw) / 50.0F)), a.idle == AnimState.IDLE_LOOK_R);
      } else if (calm > 0.0F && a.idle == AnimState.IDLE_YAWN && this.yawn != null) {
         pose.addDelta(this.yawn, a.idleT * this.yawn.length, calm, false);
      }
      // the eyes: closed in a blink, in the middle of a yawn and when it is hurt
      boolean shut = a.blink > 0.5F || a.hurt > 0.5F || calm > 0.5F && a.idle == AnimState.IDLE_YAWN && a.idleT > 0.22F && a.idleT < 0.8F;
      if (shut && this.lidR >= 0 && this.lidL >= 0) {
         pose.move(this.lidR, this.data.lidOut[0], this.data.lidOut[1], this.data.lidOut[2]);
         pose.move(this.lidL, -this.data.lidOut[0], this.data.lidOut[1], this.data.lidOut[2]);
      }
      float look = Math.max(-40.0F, Math.min(40.0F, -a.headPitch * DEG)) * (1.0F - 0.6F * flyW);
      this.jawOpen = clamp01(Math.max(a.breath, a.roar));
      for (int i = 0; i < 4; i++) {
         // the neck takes back most of the extra pitch and of the roll: the head stays level; then it looks where it should
         // (in a steep dive it does not: the head points where the dragon falls, and the neck lets go of some of the
         // lift the dive clip gives it)
         float back = extraPitch < 0.0F ? 1.0F - 0.9F * steep : 1.0F;
         pose.turn(this.neck[i], -extraPitch * NECK_SHARE[i] * back - (i < 2 ? 3.0F * steep : 0.0F) + look * LOOK_PITCH[i] + (i == 3 ? a.roar * 8.0F - a.hurt * 6.0F : 0.0F),
            yaw * LOOK_YAW[i] + turn * flyW * (i == 3 ? 6.0F : 4.0F), -roll * NECK_SHARE[i]);
      }
      pose.turn(this.jaw, -26.0F * this.jawOpen, 0.0F, 0.0F);
      for (int i = 0; i < 7; i++) {
         // the tail lags behind a turn and behind a change of height, more towards its tip
         float k = 0.6F + 0.25F * i;
         pose.turn(this.tail[i], extraPitch * 0.1F * k + (this.tailLag ? a.vertVel * 2.2F * flyW * k : 0.0F), this.tailLag ? -turn * (flyW * 3.0F + 2.0F) * k : 0.0F, 0.0F);
      }
      this.billow = flap * (beat < 0.55F ? 2.0F * (float)Math.sin(Math.PI * beat / 0.55F) : -1.5F * (float)Math.sin(Math.PI * (beat - 0.55F) / 0.45F));
   }

   /**
    * 2.1.0: the bite, on top of a finished pose: the neck is drawn back and the jaws open (three ticks), the head shoots
    * forward, the jaws shut at the end of that (BITE_SHUT), and it comes back. Up to 2.0.9 a bite only opened the jaws.
    * On its own, after the guard against snaps (Rig3Frame): it is meant to be as quick as that.
    */
   public void bite(Rig3Pose pose, AnimState a) {
      float t = clamp01(a.bite) * BITE_TICKS;
      if (t <= 0.0F || t >= BITE_TICKS) {
         return;
      }
      float wind = smooth(t / 3.0F) * (1.0F - smooth((t - 3.0F) / 1.8F));
      float strike = smooth((t - 3.0F) / 2.2F) * (1.0F - smooth((t - 6.8F) / 5.2F));
      float open = smooth((t - 0.5F) / 3.0F) * (1.0F - smooth(t - 4.6F));
      float air = smooth(a.fly);
      for (int i = 0; i < 4; i++) {
         pose.turn(this.neck[i], wind * (BITE_WIND[0][i] + (BITE_WIND[1][i] - BITE_WIND[0][i]) * air) + strike * (BITE_STRIKE[0][i] + (BITE_STRIKE[1][i] - BITE_STRIKE[0][i]) * air), 0.0F, 0.0F);
         pose.move(this.neck[i], 0.0F, 0.0F, -BITE_REACH * strike);
      }
      pose.turn(this.jaw, -BITE_JAW * open * (1.0F - this.jawOpen), 0.0F, 0.0F);
   }
}
