package com.pokato.skywyrms.client.render;

import com.pokato.skywyrms.entity.DragonEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 2.0: the third person camera of a dragon's rider stands higher than the rider's eyes. The game puts it straight behind
 * them, so the line of sight runs through the dragon's own head: the crosshair lies on the head, and the breath - which
 * goes along that line - lies behind head and neck on the screen, where its rider never sees it. Lifted, the rider looks
 * over the head: at what it aims at, and at its fire.
 */
public final class RideCamera {
   /** blocks (3 Dec: "about 1.5" - 2.5 showed more of the fire but put the dragon too low on the screen) */
   public static final double LIFT = 1.5;
   /** room kept between the camera and a ceiling */
   private static final double HEAD_ROOM = 0.3;
   private static double now;
   private static long stamp;

   private RideCamera() {
   }

   /**
    * Before 1.21.6 (no camera distance attribute in the game): how far back the third person camera goes - what the game
    * asks for (`zoom`: 4 blocks times the player's scale) for everybody else, the dragon's distance for its rider. The
    * game takes the larger of the two from 1.21.6 on as well.
    */
   public static double distance(Entity entity, double zoom) {
      return entity != null && entity.getVehicle() instanceof DragonEntity ? Math.max(zoom, DragonEntity.CAMERA_DISTANCE) : zoom;
   }

   /**
    * How far up to move the camera from `from` (where the game has put it: the rider's eyes) for this frame: LIFT on a
    * dragon, less under a low ceiling, nothing otherwise. It eases in and out over a quarter of a second, so mounting,
    * dismounting and a ceiling do not make the picture jump.
    */
   public static double lift(BlockGetter level, Entity entity, Vec3 from) {
      double want = 0.0;
      if (level != null && entity != null && entity.getVehicle() instanceof DragonEntity) {
         BlockHitResult hit = level.clip(new ClipContext(from, from.add(0.0, LIFT + HEAD_ROOM, 0.0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, entity));
         want = hit.getType() == HitResult.Type.MISS ? LIFT : Math.max(0.0, hit.getLocation().y - from.y - HEAD_ROOM);
      }

      long time = System.nanoTime();
      double dt = stamp == 0L ? 1.0 : Math.min(1.0, (time - stamp) / 1.0E9);
      stamp = time;
      double step = dt * LIFT / 0.25;
      now = want > now ? Math.min(want, now + step) : Math.max(want, now - step);
      return now;
   }
}
