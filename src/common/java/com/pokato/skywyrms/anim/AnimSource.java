package com.pokato.skywyrms.anim;

import com.pokato.skywyrms.entity.GeoData;

/**
 * 2.0: everything the animation logic (DragonAnim) wants to know about a dragon, as plain numbers. In the game a dragon
 * answers (EntityAnimSource); in the lab a made-up flight or a ride recorded in the game does (tools/dragonlab/javatest).
 * So the whole of "what is the dragon doing, and what does it look like doing it" - DragonAnim, the animators, the paws,
 * the springs - runs without the game, thousands of game minutes a second, and can be checked there.
 * Nothing of the game may appear in this file or in what it is used by.
 */
public interface AnimSource {
   /** where the dragon is (blocks), and where the game says it was a tick ago (only asked at the very first tick) */
   double x();

   double y();

   double z();

   double xo();

   double yo();

   double zo();

   /** degrees, the game's own: 0 = south, growing clockwise seen from above; the same a tick ago */
   float bodyYaw();

   float bodyYawO();

   float headYaw();

   float headYawO();

   /** degrees the dragon looks down (negative: up); the same a tick ago */
   float lookPitch();

   float lookPitchO();

   boolean flying();

   boolean grounded();

   boolean inWater();

   /** the dragon itself rides something */
   boolean passenger();

   /** something rides the dragon */
   boolean ridden();

   boolean saddled();

   boolean sitting();

   boolean breathing();

   boolean alive();

   /** degrees up that a rider who steers the dragon forwards looks; 0 when it looks level or down, or nobody steers */
   float riderLooksUp();

   int hurtTime();

   int hurtDuration();

   int id();

   /** ticks the dragon has lived */
   int age();

   /** ticks of the world */
   long gameTime();

   /** the game's own measure of how fast the legs go (0 .. about 1), now and between two ticks */
   float walkSpeed();

   float walkSpeed(float partial);

   float walkPos(float partial);

   /** blocks a tick, the fastest it flies */
   float flightTopSpeed();

   /** how fast this kind beats its wings (1 = the Ember) */
   float flapRate();

   /** the size of this dragon against a grown one */
   float scale();

   /** blocks to the ground straight under the feet; `max` when there is none within `max` */
   double heightAboveGround(double max);

   /** the old model of its kind (leg sizes, scale) */
   GeoData geo();

   String animKey();

   /** the name its rig 3 data is filed under */
   String rigId();
}
