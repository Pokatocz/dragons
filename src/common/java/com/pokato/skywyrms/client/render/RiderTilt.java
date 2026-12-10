package com.pokato.skywyrms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.rig3.Rig3Points;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * A rider leans with the back of a rig 3 dragon: up with it in a climb, down in a dive, to the side in a banked turn.
 * The game draws every rider upright; on a back that points 60 degrees up the rider then stood in the dragon to its
 * waist. The dragon's layer writes down how its seat is turned in every frame (Rig3Points.DRAWN); here the rider's own
 * model is turned by that about its hips, where it sits.
 * <p>
 * Called from the place the game draws living things (mixin RiderTiltMixin): `extract` when the game reads an
 * entity for a frame, `apply` right before it turns the model to face its way. (Before 1.21.2 the game has no render
 * state: both are called one after the other with the entity itself in its place.)
 */
public final class RiderTilt {
   /** by render state: the turn (a quaternion, world axes) and the hips (blocks from the rider's feet) */
   private static final Map<Object, float[]> TILT = new WeakHashMap<>();
   private static final Quaternionf TURN = new Quaternionf();

   private RiderTilt() {
   }

   public static void extract(LivingEntity entity, Object state) {
      float[] tilt = TILT.get(state);
      if (entity.getVehicle() instanceof DragonEntity dragon) {
         float[] drawn = Rig3Points.DRAWN.get(dragon.getId());
         if (drawn != null && Math.abs(dragon.tickCount - drawn[6]) < 3.0F) {
            if (tilt == null) {
               tilt = new float[8];
               TILT.put(state, tilt);
            }
            Vec3 hips = DragonEntity.hips(entity, dragon);
            System.arraycopy(drawn, 7, tilt, 0, 4);
            tilt[4] = (float)hips.x;
            tilt[5] = (float)hips.y;
            tilt[6] = (float)hips.z;
            tilt[7] = 1.0F;
            return;
         }
      }
      if (tilt != null) {
         tilt[7] = 0.0F; // (render states are used again for other frames and other entities)
      }
   }

   /** scale: how much bigger than life the game draws this entity (its pose is scaled already) */
   public static void apply(Object state, PoseStack poseStack, float scale) {
      float[] tilt = TILT.get(state);
      if (tilt == null || tilt[7] == 0.0F) {
         return;
      }
      float s = scale == 0.0F ? 1.0F : 1.0F / scale;
      poseStack.translate(tilt[4] * s, tilt[5] * s, tilt[6] * s);
      //#if MC >= 260300
      poseStack.rotate(TURN.set(tilt[0], tilt[1], tilt[2], tilt[3]));
      //#else
      poseStack.mulPose(TURN.set(tilt[0], tilt[1], tilt[2], tilt[3]));
      //#endif
      poseStack.translate(-tilt[4] * s, -tilt[5] * s, -tilt[6] * s);
   }
}
