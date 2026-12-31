package com.pokato.skywyrms.entity;

import com.pokato.skywyrms.anim.AnimMath;
import com.pokato.skywyrms.anim.AnimSource;
import com.pokato.skywyrms.anim.AnimState;
import com.pokato.skywyrms.anim.DragonAnimator;
import com.pokato.skywyrms.anim.DragonAnimator2;
import com.pokato.skywyrms.rig3.Rig3Data;

/**
 * What a dragon is doing, as the numbers the animators draw from. 2.0: it knows nothing of the game - it asks an
 * AnimSource (in the game: EntityAnimSource) - so it runs in the lab as well, see AnimSource.
 */
public final class DragonAnim {
   private static final float TWO_PI = (float) (Math.PI * 2);
   private static final float DEG = (float) (Math.PI / 180.0);
   private static final float HALF_PI = (float) (Math.PI / 2);
   public float fly;
   public float flyO;
   // 2.0: walk cycle driven by the distance really covered (see DragonAnimator)
   public float gait;
   public float gaitO;
   public float step;
   public float stepO;
   public float run;
   public float runO;
   public float low;
   public float lowO;
   private float strideLen = 30.0F;
   private float strideLenO = 30.0F;
   private float strideDir = 1.0F;
   private float strideDirO = 1.0F;
   private float groundSpeed;
   private float[] legs;
   private boolean rig2; // 2.0: a reworked dragon (flexible spine, three-part hind legs) - it has its own gait numbers
   public float glide;
   public float glideO;
   public float pitch;
   public float pitchO;
   public float roll;
   public float rollO;
   public float yawVel;
   public float yawVelO;
   public float sideVel;
   public float vertVel;
   public float vertVelO;
   public float stoop;
   public float stoopO;
   public float speed;
   public float speedO;
   public float sit;
   public float sitO;
   public float breath;
   public float breathO;
   public float roar;
   public float roarO;
   public float bite;
   public float biteO;
   public float flapPhase;
   public float flapPhaseO;
   private float flapRate = 0.1F;
   private int airTicks;
   private boolean wasFlying;
   public float crouch;
   public float crouchO;
   public float wingLift;
   public float wingLiftO;
   public float leap;
   public float leapO;
   public float flare;
   public float flareO;
   private int windup;
   /** 2.0 rig 3: ticks since the take-off began (with the crouch, or at the push when there was no crouch), -1 = none */
   private int takeoffClock = -1;
   private int takeoffClockO = -1;
   private Rig3Data rig3;
   private boolean rig3Looked;
   /** 2.0 rig 3: the gait the dragon is in (0 walk, 1 trot, 2 gallop) and the same eased, as the animator blends it */
   private int gait3;
   private float run3;
   /** how far the steps have gone past the pace of the border of the next gait up, all in all (units a second, summed
    *  tick by tick); the steps of the last two ticks; ticks in a row the smoothed pace has been under the border of
    *  its own gait (tickGait) */
   private float gaitOver3;
   private float gaitStep1;
   private float gaitStep2;
   private int gaitDown3;
   /** a gait goes up when the smoothed pace is past its border and that is no trick of the net: the step of this tick
    *  is past the border by GAIT_SURE, or the step has grown twice in a row (by GAIT_GROWS), or the steps have gone a
    *  whole step of the border further than the border's pace would have. It goes back down at once under GAIT_DOWN
    *  of its border, as it always did, and now also when the pace has been under GAIT_BACK of it GAIT_HOLD ticks */
   private static final float GAIT_SURE = 1.3F;
   private static final float GAIT_GROWS = 1.01F;
   private static final int GAIT_HOLD = 4;
   private static final float GAIT_DOWN = 0.82F;
   private static final float GAIT_BACK = 0.96F;
   private int crouchHold;
   private int leapTicks = -1;
   private int landTicks = -1;
   private float landFrom = 0.5F;
   private float landPow;
   private int wingHold;
   private float descent;
   private int idleAct;
   private int idleTicks;
   private int idleDuration;
   private long idleWindow = Long.MIN_VALUE;
   private long idlePlannedStart = -1L;
   private int idlePlannedAct;
   /** an act the game test asked for while one of the dragon's own was on: it begins once that one has faded (playIdle) */
   private int idleQueued;
   private boolean idleCut;
   public float idleW;
   public float idleWO;
   public boolean leapNow;
   public boolean touchdownNow;
   public float touchdownPow;
   public int idleStarted;
   private final AnimState scratch = new AnimState();
   public int roarTicks;
   public int biteTicks;
   public int flashTicks;
   public static final int ROAR_DURATION = 32;
   public static final int BITE_DURATION = com.pokato.skywyrms.rig3.Rig3Animator.BITE_TICKS;
   private static final int IDLE_WINDOW = 160;

   /**
    * How far the dragon has moved since this was ticked last. Not the game's own getX() - xo: on a server a dragon a
    * player rides is moved between ticks, by the rider's packets, and xo is where it already is - the server then took a
    * dragon flying at full speed for one hovering on the spot (body upright, head a good two blocks higher), and aimed
    * its breath from there.
    */
   private double moveX;
   private double moveY;
   private double moveZ;
   private double lastX = Double.NaN;
   private double lastY;
   private double lastZ;

   private void measureMove(AnimSource dragon) {
      if (Double.isNaN(this.lastX)) {
         this.lastX = dragon.xo();
         this.lastY = dragon.yo();
         this.lastZ = dragon.zo();
      }
      this.moveX = dragon.x() - this.lastX;
      this.moveY = dragon.y() - this.lastY;
      this.moveZ = dragon.z() - this.lastZ;
      if (this.moveX * this.moveX + this.moveY * this.moveY + this.moveZ * this.moveZ > 64.0) {
         this.moveX = this.moveY = this.moveZ = 0.0; // put somewhere else (a command, a portal): that is no flight
      }
      this.lastX = dragon.x();
      this.lastY = dragon.y();
      this.lastZ = dragon.z();
   }

   public boolean tick(AnimSource dragon) {
      this.measureMove(dragon);
      this.tickGait(dragon);
      this.flyO = this.fly;
      this.glideO = this.glide;
      this.pitchO = this.pitch;
      this.rollO = this.roll;
      this.yawVelO = this.yawVel;
      this.vertVelO = this.vertVel;
      this.stoopO = this.stoop;
      this.speedO = this.speed;
      this.sitO = this.sit;
      this.breathO = this.breath;
      this.roarO = this.roar;
      this.biteO = this.bite;
      this.flapPhaseO = this.flapPhase;
      this.crouchO = this.crouch;
      this.wingLiftO = this.wingLift;
      this.leapO = this.leap;
      this.flareO = this.flare;
      this.idleWO = this.idleW;
      this.leapNow = false;
      this.touchdownNow = false;
      this.idleStarted = 0;
      boolean flying = dragon.flying();
      boolean tookOff = flying && !this.wasFlying;
      boolean touchedDown = !flying && this.wasFlying;
      this.wasFlying = flying;
      this.airTicks = flying ? this.airTicks + 1 : 0;
      double dx = this.moveX;
      double dy = this.moveY;
      double dz = this.moveZ;
      float horizontal = (float)Math.sqrt(dx * dx + dz * dz);
      float top = Math.max(0.1F, dragon.flightTopSpeed());
      if (tookOff) {
         this.windup = 0;
         this.crouchHold = 0;
         this.landTicks = -1;
         if (this.crouch > 0.3F) {
            this.leapNow = true;
            this.leapTicks = 0;
            this.flapPhase = this.flapPhaseO = 1.5207964F;
            this.flapRate = 0.45F;
         }
      }

      this.takeoffClockO = this.takeoffClock;
      if (tookOff && this.takeoffClock < 0) {
         this.takeoffClock = 12; // no crouch before it: the clip starts at the push
         this.takeoffClockO = 12;
      }

      if (this.takeoffClock >= 0) {
         this.takeoffClock++;
         if (this.takeoffClock > 28 || !flying && this.windup <= 0 && this.crouchHold <= 0 && this.takeoffClock > 12) {
            this.takeoffClock = -1;
         }
      }

      if (!flying && this.windup > 0) {
         this.windup--;
         this.crouch = 1.0F - this.windup / 6.0F;
         this.wingLift = approach(this.wingLift, 1.0F, 0.33333334F);
         if (this.windup == 0) {
            this.crouchHold = 5;
         }
      } else if (!flying && this.crouchHold > 0) {
         this.crouchHold--;
      } else {
         this.crouch = approach(this.crouch, 0.0F, flying ? 0.5F : 0.25F);
      }

      if (this.leapTicks >= 0) {
         this.leapTicks++;
         this.leap = this.leapTicks <= 2 ? this.leapTicks / 2.0F : Math.max(0.0F, 1.0F - (this.leapTicks - 2) / 10.0F);
         if (this.leapTicks > 12 || !flying) {
            this.leapTicks = -1;
         }
      } else {
         this.leap = approach(this.leap, 0.0F, 0.2F);
      }

      if (flying) {
         this.descent = Math.min((float)dy, this.descent * 0.6F + (float)dy * 0.4F);
      }

      float flareTarget = 0.0F;
      if (flying && this.airTicks > 10 && !dragon.inWater()) {
         double height = dragon.heightAboveGround(6.0);
         float near = 1.0F - smoothstep(1.2F, 4.5F, (float)height);
         float coming = AnimMath.clamp((0.04F - (float)dy) / 0.12F, 0.0F, 1.0F);
         float slow = 1.0F - smoothstep(0.55F, 0.95F, horizontal / top);
         flareTarget = near * coming * slow;
         if (this.rig3 != null) {
            // 2.0 rig 3: the landing clip flares for 17 ticks before the paws touch (body up, one braking beat). So the
            // flare goes by the TIME left to the ground, not by the height: by height alone a dragon coming down fast
            // had only half of it behind it when it touched, landed level and beat its wings down into the ground.
            // (The probe answers "as far as I looked" when it finds no ground. That is no ground - not ground 6 blocks down:
            // read as ground, a dragon that sank faster than a third of a block a tick flared at any height, and came all the
            // way down from the clouds with its wings up in a V. And it looks as far as 18 ticks of this descent reach.)
            double reach = AnimMath.clamp(-dy * 19.0, 6.0, 32.0);
            double below = reach > 6.0 ? dragon.heightAboveGround(reach) : height;
            float left = dy < -0.01 && below < reach - 0.05 ? (float)(below / -dy) : 99.0F;
            // (Not "* slow" as for the old dragons: the ground comes in 18 ticks whether the dragon flies slowly or at full
            // speed, and one that came in fast went into the ground in its flying pose, nose first - the landing clip
            // then came on whole in one frame. A dragon that flies low and level does not flare: it is not sinking.)
            flareTarget = AnimMath.clamp(1.0F - (left - 1.0F) / 17.0F, 0.0F, 1.0F);
         }
      }

      if (touchedDown) {
         this.windup = 0;
         this.leapTicks = -1;
         this.landTicks = 0;
         // The landing clip goes on from where the flare had it (the flare plays its first 0.45). After a whole flare
         // that is the frame in which the ground arrives, 0.5, as ever. After half a flare - the ground came sooner than
         // it looked - the clip is not thrown forward to that frame: the dragon finishes rearing up on the ground. With
         // next to no flare there is nothing to go on from: 0.5 again (the guard against snaps eases that in).
         this.landFrom = this.rig3 != null && this.flare >= 0.3F && this.flare < 0.9F ? 0.45F * this.flare : 0.5F;
         this.landPow = AnimMath.clamp((-this.descent - 0.06F) / 0.45F, 0.0F, 1.0F);
         this.wingLift = 1.0F;
         this.wingHold = 3;
         if (!dragon.inWater()) {
            this.touchdownNow = true;
            this.touchdownPow = this.landPow;
         }

         this.descent = 0.0F;
      }

      this.flare = flying ? approach(this.flare, flareTarget, 0.15F) : approach(this.flare, 0.0F, 0.2F);
      if (this.landTicks >= 0 && ++this.landTicks >= 18) {
         this.landTicks = -1;
      }

      if (flying && this.leapTicks >= 0) {
         if (this.fly > 0.9F) {
            this.wingLift = approach(this.wingLift, 0.0F, 0.2F);
         }
      } else if (flying || this.windup <= 0 && this.crouchHold <= 0) {
         if (this.wingHold > 0) {
            this.wingHold--;
         } else {
            this.wingLift = approach(this.wingLift, 0.0F, flying ? 0.2F : 0.125F);
         }
      }

      float flyTarget = flying ? 1.0F : 0.0F;
      if (flying && dy < 0.03 && this.airTicks > 14) {
         double height = dragon.heightAboveGround(3.0);
         if (height < 2.6) {
            flyTarget = 0.82F + 0.18F * (float)(height / 2.6);
         }
      }

      float flyStep = flying ? (this.leapTicks >= 0 ? 0.14285715F : 0.083333336F) : (this.landTicks >= 0 ? 0.2F : 0.1F);
      this.fly = approach(this.fly, flyTarget, flyStep);
      float speedTarget = AnimMath.clamp(horizontal / top, 0.0F, 1.0F);
      float vertTarget = AnimMath.clamp((float)dy / 0.5F, -1.0F, 1.0F);
      float yawTarget = AnimMath.clamp(AnimMath.wrapDegrees(dragon.bodyYaw() - dragon.bodyYawO()) / 6.0F, -1.0F, 1.0F);
      float bodyYaw = dragon.bodyYaw() * (float) (Math.PI / 180.0);
      float lateral = (float)(dx * -AnimMath.cos(bodyYaw) + dz * -AnimMath.sin(bodyYaw));
      float sideTarget = AnimMath.clamp(lateral / top, -1.0F, 1.0F);
      this.speed = this.speed + (speedTarget - this.speed) * 0.2F;
      this.vertVel = this.vertVel + (vertTarget - this.vertVel) * 0.2F;
      this.yawVel = this.yawVel + (yawTarget - this.yawVel) * 0.18F;
      this.sideVel = this.sideVel + (sideTarget - this.sideVel) * 0.2F;
      float stoopTarget = flying ? AnimMath.clamp(((float)(-dy) / top - 0.95F) / 0.75F, 0.0F, 1.0F) : 0.0F;
      this.stoop = this.stoop + (stoopTarget - this.stoop) * 0.12F;
      float pitchTarget = 0.0F;
      float rollTarget = 0.0F;
      if (flying) {
         float moving = AnimMath.clamp((horizontal + Math.abs((float)dy)) / 0.15F, 0.0F, 1.0F);
         // 2.0: the body noses up to 60 degrees in a steep climb (was 29)
         pitchTarget = AnimMath.clamp((float)Math.atan2(dy, Math.max(horizontal, dy > 0.0 ? 0.12F : 0.3F)) * 0.8F, -0.65F - 0.5F * this.stoop, 1.08F) * moving;
         // 2.0: a ridden dragon turns its nose up as soon as the rider looks up (not only once it really climbs), and a little
         // steeper than the rider looks - the camera behind the rider then sees its back, not its belly
         float lookUp = dragon.riderLooksUp();
         if (lookUp > 0.0F) {
            float look = climbAngle(lookUp * (float) (Math.PI / 180.0));
            pitchTarget = Math.max(pitchTarget, Math.min(1.08F, look * 0.8F));
         }

         pitchTarget = Math.min(pitchTarget, 0.3F + 0.78F * smoothstep(3.0F, 14.0F, this.airTicks));
         if (this.rig3 != null && pitchTarget < 0.0F) {
            // 2.0 rig 3: only a dragon that flies forward noses down. One that sinks slowly - coming in to land, hovering
            // down - keeps its body level (it came down to land nose first, 20 degrees down, until the last moment).
            // 2.0.6: ... and one that plunges. A rider who looks steeply down and flies on goes almost straight down:
            // next to no way forward, so the body stayed level all the way down - with the dive's folded wings once it
            // fell fast enough (reported 14 Dec: "it does not put its head down at all, and the wings are wrong"). Falling
            // faster than the descend key alone sinks (0.55 of the top speed) is a dive whichever way it points.
            // (-Dskywyrms.anim.plunge=off: as before, to compare)
            pitchTarget *= Math.max(smoothstep(0.18F, 0.5F, horizontal / top), PLUNGE ? smoothstep(0.6F, 0.9F, (float)(-dy) / top) : 0.0F);
         }
         float side = this.sideVel;
         if (side * this.yawVel < 0.0F) {
            side *= Math.max(0.0F, 1.0F - Math.abs(this.yawVel) * 4.0F);
         }

         rollTarget = AnimMath.clamp(this.yawVel * 0.95F + side * 1.25F, -0.62F, 0.62F);
         pitchTarget = AnimMath.lerp(this.flare, pitchTarget, 0.18F);
         rollTarget *= 1.0F - 0.7F * this.flare;
      }

      this.pitch = this.pitch + (pitchTarget - this.pitch) * (pitchTarget > this.pitch ? 0.26F : 0.15F);
      this.roll = this.roll + (rollTarget - this.roll) * 0.12F;
      boolean beatBurst = (dragon.age() + dragon.id() * 13) % 130 < 42;
      boolean glideNow = flying
         && this.airTicks > 20
         && this.speed > 0.55F
         && this.vertVel <= 0.08F
         && (!beatBurst || this.vertVel < -0.25F)
         && this.flare < 0.3F;
      this.glide = approach(this.glide, glideNow ? 1.0F : 0.0F, 0.1F);
      float rate;
      if (!flying) {
         rate = 0.1F;
      } else if (this.airTicks < 14) {
         rate = 0.45F;
      } else if (this.flare > 0.4F) {
         rate = 0.34F;
      } else if (this.vertVel > 0.3F) {
         rate = 0.4F;
      } else if (this.speed < 0.15F) {
         rate = 0.36F;
      } else {
         rate = 0.26F;
      }

      rate = AnimMath.lerp(this.glide, rate, 0.05F) * dragon.flapRate();
      this.flapRate = this.flapRate + (rate - this.flapRate) * 0.2F;
      this.flapPhase = this.flapPhase + this.flapRate;
      boolean beat = flying && this.glide < 0.6F && wrapsPast(this.flapPhaseO, this.flapPhase, (float) (Math.PI / 2));
      if (this.flapPhase > (float) (Math.PI * 2)) {
         this.flapPhase -= (float) (Math.PI * 2);
         this.flapPhaseO -= (float) (Math.PI * 2);
      }

      this.sit = approach(this.sit, dragon.sitting() && !flying ? 1.0F : 0.0F, 0.05F);
      this.tickIdle(dragon, flying);
      boolean breathing = dragon.breathing() || this.flashTicks > 0;
      this.breath = approach(this.breath, breathing ? 1.0F : 0.0F, breathing ? 0.2F : 0.125F);
      if (this.flashTicks > 0) {
         this.flashTicks--;
      }

      if (this.roarTicks > 0) {
         this.roarTicks--;
         this.roar = AnimMath.sin((float) Math.PI * (1.0F - this.roarTicks / 32.0F));
      } else {
         this.roar = 0.0F;
      }

      if (this.biteTicks > 0) {
         this.biteTicks--;
         this.bite = 1.0F - (float)this.biteTicks / BITE_DURATION;
      } else {
         this.bite = 0.0F;
         this.biteO = 0.0F;
      }

      return beat;
   }

   /** for the recorder (AnimRecord): a take-off was begun / this idle act was started from outside since the last tick */
   public boolean windupAsked;
   public int idleAsked;

   public void startWindup() {
      this.windupAsked = true;
      if (this.windup <= 0 && !(this.crouch > 0.5F) && !this.wasFlying) {
         this.windup = 6;
         this.takeoffClock = 0;
         this.takeoffClockO = 0;
         // (an idle act - a stretch, a shake - is not cut off here: it fades in three ticks, see tickIdle. Cut off, the
         // head and the body were somewhere else from one frame to the next.)
      }
   }

   public float seatDip(float partial) {
      AnimState a = this.scratch;
      a.fly = AnimMath.lerp(partial, this.flyO, this.fly);
      a.crouch = AnimMath.lerp(partial, this.crouchO, this.crouch);
      a.land = this.landValue(partial);
      a.landPow = this.landPow;
      a.low = AnimMath.lerp(partial, this.lowO, this.low);
      return DragonAnimator.seatDip(a);
   }

   private float landValue(float partial) {
      return this.landTicks >= 0 ? AnimMath.clamp((this.landTicks + partial) / 18.0F, 0.001F, 1.0F) : 0.0F;
   }

   private void tickIdle(AnimSource dragon, boolean flying) {
      boolean ridden = dragon.ridden();
      boolean sitting = dragon.sitting();
      boolean calm = !flying
         && this.fly < 0.01F
         && this.crouch < 0.01F
         && this.wingLift < 0.05F
         && this.landTicks < 0
         && this.windup == 0
         && dragon.walkSpeed() < 0.08F
         && !dragon.breathing()
         && this.roarTicks == 0
         && this.biteTicks == 0
         && dragon.hurtTime() == 0
         && dragon.alive();
      long time = dragon.gameTime();
      long window = Math.floorDiv(time, 160);
      if (window != this.idleWindow) {
         this.idleWindow = window;
         long h = mix(dragon.id() * -7046029254386353131L + window);
         this.idlePlannedStart = -1L;
         if ((h & 255L) < 115L) {
            this.idlePlannedStart = window * 160L + (int)((h >>> 8) % 100L);
            int r = (int)((h >>> 20) % 20L);
            this.idlePlannedAct = r < 7 ? ((h >>> 40 & 1L) == 0L ? 1 : 2) : (r < 11 ? 4 : (r < 16 ? 3 : 5));
         }
      }

      if (this.idleAct == 0 && this.idleQueued != 0) { // (asked for from outside: it begins here, in the tick, so that its sound is heard too)
         if (calm) {
            this.startIdle(this.idleQueued);
         }
         this.idleQueued = 0;
      }

      if (this.idleAct == 0 && this.idlePlannedStart >= 0L && time >= this.idlePlannedStart && time < this.idlePlannedStart + 6L) {
         int act = this.idlePlannedAct;
         boolean allowed = act == 4 || !ridden && (!sitting || act == 1 || act == 2);
         if (calm && allowed) {
            this.idleAct = act;
            this.idleTicks = 0;
            this.idleDuration = idleDuration(act);
            this.idleStarted = act;
            this.idlePlannedStart = -1L;
         }
      }

      if (this.idleAct != 0) {
         this.idleTicks++;
         boolean keep = calm && (!ridden || this.idleAct == 4) && !this.idleCut;
         boolean done = this.idleTicks >= this.idleDuration;
         this.idleW = keep && !done ? approach(this.idleW, 1.0F, 0.25F) : approach(this.idleW, 0.0F, done ? 1.0F : this.windup > 0 ? 0.34F : 0.2F);
         if (this.idleW <= 0.0F && (done || !keep)) {
            this.idleAct = 0;
            this.idleWO = 0.0F;
            this.idleCut = false;
            if (this.idleQueued != 0) {
               this.startIdle(this.idleQueued);
               this.idleQueued = 0;
            }
         }
      }
   }

   /**
    * An idle act asked for from outside: the shake with which a dragon sheds a scale (2.1.0), the game test, the lab
    * playing its records. One of the dragon's own acts (from the game time, tickIdle) may be on then: cut off, the dragon
    * was elsewhere from one frame to the next (a shake's root 34 degrees in a tick, a yawn's jaw 80 - in records of 9 Dec,
    * made in a fresh world). So that one fades as when the dragon is disturbed, and this one begins after it. A dragon
    * that does not stand calmly then does without it.
    */
   public void playIdle(int act) {
      this.idleAsked = act;
      this.idleQueued = act;
      if (this.idleAct != 0 && this.idleW > 0.0F) {
         this.idleCut = true;
      }
   }

   private void startIdle(int act) {
      this.idleAct = act;
      this.idleTicks = 0;
      this.idleDuration = idleDuration(act);
      this.idleStarted = act;
      this.idleW = 0.0F;
   }

   /**
    * 2.0: 1 while the eyes are closed. Every 70 ticks a dragon has one moment of its own (from its id) at which it
    * blinks for three ticks; now and then twice, now and then not at all.
    */
   public static float blink(int id, float age) {
      long window = (long)Math.floor(age / 70.0F);
      long h = mix(id * -7046029254386353131L + window * 31L + 17L);
      int kind = (int)((h >>> 12) % 6L); // 0: no blink in this window, 1: two
      if (kind == 0) {
         return 0.0F;
      }
      float at = age - window * 70.0F - (float)((h >>> 20) % 56L);
      return at >= 0.0F && at < 3.0F || kind == 1 && at >= 7.0F && at < 10.0F ? 1.0F : 0.0F;
   }

   private static int idleDuration(int act) {
      return switch (act) {
         case 3 -> 64;
         case 4 -> 46;
         case 5 -> 30;
         default -> 70;
      };
   }

   /**
    * 2.0: how steeply a ridden dragon climbs for how far up its rider looks (both in radians). A small look up is a gentle
    * climb, 30 degrees of look is already a 60 degree climb and 45 degrees is straight up - so the rider never has to look
    * so far up that the camera ends under the dragon.
    */
   public static float climbAngle(float look) {
      float t = AnimMath.clamp((look - 0.14F) / 0.38F, 0.0F, 1.0F);
      t = t * t * (3.0F - 2.0F * t);
      return Math.min(1.5533F, look * (1.3F + 0.7F * t));
   }

   private static long mix(long z) {
      z = (z ^ z >>> 30) * -4658895280553007687L;
      z = (z ^ z >>> 27) * -7723592293110705685L;
      return z ^ z >>> 31;
   }

   private static float smoothstep(float e0, float e1, float x) {
      float t = AnimMath.clamp((x - e0) / (e1 - e0), 0.0F, 1.0F);
      return t * t * (3.0F - 2.0F * t);
   }

   private static boolean wrapsPast(float from, float to, float mark) {
      return from < mark && to >= mark;
   }

   private static float approach(float value, float target, float step) {
      return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
   }

   /**
    * 2.0: advances the walk cycle by the distance the dragon moved this tick. One cycle covers "stride" model pixels, and
    * the animator moves every planted foot back by exactly that much, so the feet do not slide - whatever the speed,
    * ridden or not, forwards or backwards. Turning on the spot makes the legs step too.
    */
   private static final boolean PLUNGE = !"off".equals(System.getProperty("skywyrms.anim.plunge"));
   /**
    * 2.0.6: the paws that came down in this tick (bit 0 front left, 1 front right, 2 hind left, 3 hind right) and in which
    * gait (0 walk, 1 trot, 2 gallop) - read off the gait's clip at the place the cycle is in, so the sound of a step is
    * heard when the paw is seen to land: four steps to a cycle of the walk, two beats to a trot or a gallop. (Up to 2.0.5
    * the game's own step sound, one every 1.67 blocks: a gallop sounded like a fast walk - reported 14 Dec.)
    */
   public int footfalls;
   public int footfallGait;

   private void tickGait(AnimSource dragon) {
      this.gaitO = this.gait;
      this.stepO = this.step;
      this.runO = this.run;
      this.lowO = this.low;
      this.strideLenO = this.strideLen;
      this.strideDirO = this.strideDir;
      if (this.legs == null) {
         this.rig2 = dragon.geo().byName.containsKey("spine2");
         this.legs = legs(dragon.geo(), this.rig2);
      }

      float px = 16.0F / Math.max(0.05F, dragon.geo().scale * dragon.scale());
      float dx = (float)this.moveX;
      float dz = (float)this.moveZ;
      boolean walking = !dragon.flying() && !dragon.passenger() && (dragon.grounded() || dragon.inWater());
      float dist = walking ? AnimMath.sqrt(dx * dx + dz * dz) * px : 0.0F;
      if (dist > 40.0F) {
         dist = 0.0F; // teleported
      }

      float yaw = dragon.bodyYaw() * (float) (Math.PI / 180.0);
      float forward = walking && dist > 0.0F ? (-AnimMath.sin(yaw) * dx + AnimMath.cos(yaw) * dz) * px : 0.0F;
      float turn = walking ? Math.abs(AnimMath.wrapDegrees(dragon.bodyYaw() - dragon.bodyYawO())) * (float) (Math.PI / 180.0) * 16.0F : 0.0F;
      float moved = dist + 0.6F * Math.min(turn, 6.0F);
      this.groundSpeed = this.groundSpeed + (dist - this.groundSpeed) * 0.35F;
      float legScale = this.legs[0] / 22.2F;
      float want = this.rig2
         ? DragonAnimator2.stride(this.groundSpeed, legScale)
         : AnimMath.clamp(14.0F + 5.2F * this.groundSpeed + 0.25F * this.groundSpeed * this.groundSpeed, 14.0F, 84.0F) * legScale;
      this.strideLen = this.strideLen + (want - this.strideLen) * 0.25F;
      if (!this.rig3Looked) {
         this.rig3Looked = true;
         this.rig3 = Rig3Data.get(dragon.rigId());
      }

      if (this.rig3 != null) {
         // 2.0 rig 3: every gait covers a fixed distance per cycle, so the paws stay where they land. The gait is
         // picked by speed (model units per second, so a small dragon breaks into a trot sooner); it changes up at the
         // speed the data gives and back down a little lower, so it does not flicker at the border.
         float unitsPerSecond = this.groundSpeed * dragon.geo().scale / this.rig3.scale * 20.0F;
         int top = this.rig3.gaitFrom.length - 1;
         // UP only when it is no trick of the net (8 Dec). A dragon the server moves comes as a place every third tick
         // and is walked there in three even steps; a place that comes a tick early makes three steps a third longer.
         // The first of them lifted the smoothed pace of a walk over the border of the trot (a third more of 0.35 is
         // 12 %, the walk is 8 % under it), and the trot stayed: the border back down lies under a walk. So a pace
         // past the border is believed only when
         //  - the step of this tick is past the border by GAIT_SURE (a place that came early makes 4/3 of the pace:
         //    1.23 of the border for a walk, 1.15 of the gallop's for a ridden trot), or
         //  - the step has grown twice in a row: what its own rider steers speeds up from tick to tick, while a place
         //    that comes early or late changes the step once, or
         //  - the steps have gone a whole step of the border further than the border's pace would have: a place that
         //    comes early brings one step of the dragon's own pace more, all in all and however it is spread - less
         //    than that for every pace under the border.
         // A dragon that really speeds up is past one of the three at once or within a tick or two.
         float stepPerSecond = dist * dragon.geo().scale / this.rig3.scale * 20.0F;
         float next = this.gait3 < top ? this.rig3.gaitFrom[this.gait3 + 1] : Float.MAX_VALUE;
         boolean grows = this.gaitStep1 > this.gaitStep2 * GAIT_GROWS && stepPerSecond > this.gaitStep1 * GAIT_GROWS;
         this.gaitStep2 = this.gaitStep1;
         this.gaitStep1 = stepPerSecond;
         this.gaitOver3 = Math.max(0.0F, this.gaitOver3 + stepPerSecond - next);
         int gaitWas = this.gait3;
         if (unitsPerSecond > next && (stepPerSecond > next * GAIT_SURE || grows || this.gaitOver3 > next)) {
            while (this.gait3 < top && unitsPerSecond > this.rig3.gaitFrom[this.gait3 + 1]) {
               this.gait3++;
            }
         }

         while (this.gait3 > 0 && unitsPerSecond < this.rig3.gaitFrom[this.gait3] * GAIT_DOWN) {
            this.gait3--;
         }

         // DOWN also when the pace has stayed a little under the border (8 Dec): a walk is 0.92 of the trot's, more
         // than GAIT_DOWN of it, so a dragon that slowed from a trot to a walk without stopping went on trotting, and
         // a trot that began by mistake never ended. (A trot's own tick without a step is under it for one tick.)
         boolean under = this.gait3 > 0 && unitsPerSecond < this.rig3.gaitFrom[this.gait3] * GAIT_BACK;
         this.gaitDown3 = under ? this.gaitDown3 + 1 : 0;
         if (this.gaitDown3 >= GAIT_HOLD) {
            this.gaitDown3 = 0;
            this.gait3--;
         }

         if (this.gait3 != gaitWas) {
            this.gaitOver3 = 0.0F; // (it was counted against another border)
         }

         this.run3 += AnimMath.clamp(this.gait3 - this.run3, -0.2F, 0.2F);
         this.strideLen = this.rig3.distance(this.run3) * this.rig3.scale / dragon.geo().scale;
         moved = dist; // a turn does not push the cycle on: paws that end up out of place step by themselves (Rig3Feet)
      }

      this.gait = this.gait + moved / this.strideLen;
      if (this.gait > 256.0F) {
         this.gait -= 256.0F;
         this.gaitO -= 256.0F;
      }

      this.footfalls = 0;
      if (this.rig3 != null && walking && dragon.grounded() && moved > 0.02F && this.gait > this.gaitO) {
         float[][] lands = com.pokato.skywyrms.rig3.Rig3Feet.landings(this.rig3);
         int g = Math.max(0, Math.min(lands.length - 1, Math.round(this.run3)));
         if (lands.length > 0) {
            float from = this.gaitO - (float)Math.floor(this.gaitO);
            float to = from + (this.gait - this.gaitO);
            for (int i = 0; i < 4; i++) {
               float p = lands[g][i];
               if (!Float.isNaN(p) && (p > from && p <= to || p + 1.0F > from && p + 1.0F <= to)) {
                  this.footfalls |= 1 << i;
               }
            }
            this.footfallGait = g;
         }
      }

      if (moved > 0.02F) {
         this.strideDir = this.strideDir + (AnimMath.clamp(forward / moved, -1.0F, 1.0F) - this.strideDir) * 0.4F;
      }

      float stepping = AnimMath.clamp(moved / 0.6F, 0.0F, 1.0F);
      // rig 3 eases into its first step a little slower: straight from standing into a gallop the legs would jump
      this.step = this.step + (stepping - this.step) * (stepping > this.step ? (this.rig3 != null ? 0.35F : 0.5F) : 0.2F);
      if (this.step < 0.002F) {
         this.step = 0.0F;
      }

      float fast = AnimMath.clamp((this.groundSpeed - 2.6F) / 4.4F, 0.0F, 1.0F);
      fast = this.rig2 ? DragonAnimator2.runOf(this.groundSpeed) : fast * fast * (3.0F - 2.0F * fast);
      this.run = this.rig3 != null ? this.run3 : this.run + (fast - this.run) * 0.3F;
      // walking legs are bent: the body rides lower, just enough for the feet to reach the length of the step
      float travel = (this.rig2 ? DragonAnimator2.duty(this.run) : AnimMath.lerp(this.run, 0.66F, 0.36F)) * this.strideLen * Math.abs(this.strideDir);
      float need = 0.0F;

      for (int i = 0; i < 2; i++) {
         float reach = this.legs[1 + i * 2];
         float height = this.legs[2 + i * 2];
         float half = Math.min(travel / 1.8F, reach * 0.98F);
         need = Math.max(need, Math.min(height * (this.rig2 ? 0.22F : 0.2F), height - AnimMath.sqrt(reach * reach - half * half)));
      }

      this.low = this.low + (Math.max(0.0F, need) * this.step - this.low) * 0.3F;
   }

   /** Leg sizes of a model: [longest stretch of the shorter leg, front stretch, front rest height, hind stretch, hind rest height]. */
   private static float[] legs(GeoData geo, boolean rig2) {
      float[] out = new float[]{22.2F, 22.2F, 22.4F, 22.2F, 22.4F};
      String[] names = new String[]{"leg_fl", "leg_bl"};

      for (int i = 0; i < 2; i++) {
         GeoData.Part thigh = geo.byName.get(names[i]);
         GeoData.Part shin = geo.byName.get(names[i] + "_shin");
         GeoData.Part foot = geo.byName.get(names[i] + (rig2 && i == 1 ? "_hock" : "_foot")); // rig 2: thigh + shin reach for the hock
         if (thigh != null && shin != null && foot != null && shin.py > 0.0F && foot.py > 0.0F) {
            out[1 + i * 2] = shin.py + foot.py - (rig2 ? 0.6F : 0.8F);
            out[2 + i * 2] = shin.py * AnimMath.cos(thigh.rx) + foot.py * AnimMath.cos(thigh.rx + shin.rx);
         }
      }

      out[0] = Math.min(out[1], out[3]);
      return out;
   }

   public void fill(AnimState a, AnimSource dragon, float partial) {
      a.kind = dragon.animKey();
      a.saddled = dragon.saddled();
      a.time = dragon.age() + partial + dragon.id() * 37 % 211;
      a.walkPos = dragon.walkPos(partial) * 0.75F;
      a.walkSpeed = Math.min(1.0F, dragon.walkSpeed(partial));
      a.gait = AnimMath.lerp(partial, this.gaitO, this.gait);
      a.stride = AnimMath.lerp(partial, this.strideLenO * this.strideDirO, this.strideLen * this.strideDir);
      a.step = AnimMath.lerp(partial, this.stepO, this.step);
      a.run = AnimMath.lerp(partial, this.runO, this.run);
      a.low = AnimMath.lerp(partial, this.lowO, this.low);
      a.fly = AnimMath.lerp(partial, this.flyO, this.fly);
      a.flapPhase = AnimMath.lerp(partial, this.flapPhaseO, this.flapPhase);
      a.glide = AnimMath.lerp(partial, this.glideO, this.glide);
      a.pitch = AnimMath.lerp(partial, this.pitchO, this.pitch);
      a.roll = AnimMath.lerp(partial, this.rollO, this.roll);
      a.yawVel = AnimMath.lerp(partial, this.yawVelO, this.yawVel);
      a.vertVel = AnimMath.lerp(partial, this.vertVelO, this.vertVel);
      a.stoop = AnimMath.lerp(partial, this.stoopO, this.stoop);
      a.speed = AnimMath.lerp(partial, this.speedO, this.speed);
      a.sit = AnimMath.lerp(partial, this.sitO, this.sit);
      a.breath = AnimMath.lerp(partial, this.breathO, this.breath);
      a.roar = AnimMath.lerp(partial, this.roarO, this.roar);
      a.bite = AnimMath.lerp(partial, this.biteO, this.bite);
      a.hurt = dragon.hurtTime() > 0 && dragon.hurtDuration() > 0 ? AnimMath.clamp((dragon.hurtTime() - partial) / dragon.hurtDuration(), 0.0F, 1.0F) : 0.0F;
      float bodyYaw = AnimMath.rotLerp(partial, dragon.bodyYawO(), dragon.bodyYaw());
      float headYaw = AnimMath.rotLerp(partial, dragon.headYawO(), dragon.headYaw());
      a.headYaw = AnimMath.wrapDegrees(headYaw - bodyYaw) * (float) (Math.PI / 180.0);
      a.headPitch = AnimMath.lerp(partial, dragon.lookPitchO(), dragon.lookPitch()) * (float) (Math.PI / 180.0);
      a.crouch = AnimMath.lerp(partial, this.crouchO, this.crouch);
      a.wingLift = AnimMath.lerp(partial, this.wingLiftO, this.wingLift);
      a.leap = AnimMath.lerp(partial, this.leapO, this.leap);
      a.flare = AnimMath.lerp(partial, this.flareO, this.flare);
      a.land = this.landValue(partial);
      a.landFrom = this.landFrom;
      a.landPow = this.landPow;
      a.takeoff = this.takeoffClock < 0 ? -1.0F : AnimMath.lerp(partial, (float)Math.max(0, this.takeoffClockO), (float)this.takeoffClock) / 20.0F;
      a.idle = this.idleAct;
      a.idleT = this.idleAct == 0 ? 0.0F : AnimMath.clamp((this.idleTicks + partial) / Math.max(1, this.idleDuration), 0.0F, 1.0F);
      a.idleW = AnimMath.lerp(partial, this.idleWO, this.idleW);
      a.blink = blink(dragon.id(), dragon.age() + partial);
   }
}
