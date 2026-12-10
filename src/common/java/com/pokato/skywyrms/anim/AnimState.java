package com.pokato.skywyrms.anim;

public final class AnimState {
   public static final int TAKEOFF_WINDUP = 6;
   public static final int LAND_TICKS = 18;
   public static final int IDLE_NONE = 0;
   public static final int IDLE_LOOK_L = 1;
   public static final int IDLE_LOOK_R = 2;
   public static final int IDLE_STRETCH = 3;
   public static final int IDLE_YAWN = 4;
   public static final int IDLE_SHAKE = 5;
   public float time;
   public float walkPos;
   public float walkSpeed;
   /** 2.0: place in the walk cycle, counted in whole cycles (one cycle = every leg steps once). */
   public float gait;
   /** 2.0: model px the body covers in one walk cycle; negative when the dragon walks backwards. */
   public float stride = 30.0F;
   /** 2.0: 0 = standing still, 1 = stepping. */
   public float step;
   /** 2.0: 0 = walk, 1 = full run. */
   public float run;
   /** 2.0: how many model px lower the body rides while walking (bent legs). */
   public float low;
   public float fly;
   public float flapPhase;
   public float glide;
   public float pitch;
   public float roll;
   public float headYaw;
   public float headPitch;
   public float yawVel;
   public float vertVel;
   public float speed;
   public float sit;
   public float breath;
   public float roar;
   public float bite;
   public float hurt;
   public float stoop;
   public float crouch;
   public float wingLift;
   public float leap;
   public float flare;
   public float land;
   /**
    * 2.0 rig 3: the part of the landing clip the dragon was at when it touched down (the clip then runs from there to its
    * end). 0.5 - the frame in which the ground arrives - after a whole flare, and after next to none.
    */
   public float landFrom = 0.5F;
   public float landPow;
   /** 2.0 rig 3: seconds into the take-off clip, -1 when the dragon is not taking off */
   public float takeoff = -1.0F;
   public int idle;
   public float idleT;
   public float idleW;
   /** 2.0 rig 3: 1 while the eyes are closed in a blink */
   public float blink;
   public boolean saddled;
   public String kind = "fire";

   public AnimState copy() {
      AnimState c = new AnimState();
      c.time = this.time;
      c.walkPos = this.walkPos;
      c.walkSpeed = this.walkSpeed;
      c.gait = this.gait;
      c.stride = this.stride;
      c.step = this.step;
      c.run = this.run;
      c.low = this.low;
      c.fly = this.fly;
      c.flapPhase = this.flapPhase;
      c.glide = this.glide;
      c.pitch = this.pitch;
      c.roll = this.roll;
      c.headYaw = this.headYaw;
      c.headPitch = this.headPitch;
      c.yawVel = this.yawVel;
      c.vertVel = this.vertVel;
      c.speed = this.speed;
      c.sit = this.sit;
      c.breath = this.breath;
      c.roar = this.roar;
      c.bite = this.bite;
      c.hurt = this.hurt;
      c.stoop = this.stoop;
      c.saddled = this.saddled;
      c.kind = this.kind;
      c.crouch = this.crouch;
      c.wingLift = this.wingLift;
      c.leap = this.leap;
      c.flare = this.flare;
      c.land = this.land;
      c.landPow = this.landPow;
      c.takeoff = this.takeoff;
      c.idle = this.idle;
      c.idleT = this.idleT;
      c.idleW = this.idleW;
      c.blink = this.blink;
      return c;
   }
}
