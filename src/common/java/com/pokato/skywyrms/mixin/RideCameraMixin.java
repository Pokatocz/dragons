package com.pokato.skywyrms.mixin;

import com.pokato.skywyrms.client.render.RideCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
//#if MC >= 12111
import net.minecraft.world.level.Level;
//#endif
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//#if MC < 12106
import org.spongepowered.asm.mixin.injection.ModifyArg;
//#endif
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.0: the third person camera of a dragon's rider is lifted above the rider's eyes (RideCamera) - right before the game
 * moves it back from there, so the game's own check that the camera does not end up in a wall starts from the lifted
 * place. The game has no event that moves the camera; on Forge / NeoForge the same call needs the same mixin.
 * The place is the same in every version (the call of getMaxZoom); what is around it is not: the method it is in and
 * what that is given (26.1: no arguments, the camera keeps its level and entity itself), and whether the zoom is a
 * float (from 1.21) or a double.
 * Before 1.21.6 the same call is also told how far back to go (RideCamera.distance): the game has had an attribute for
 * that only since then, and without it a rider's camera stood 4 blocks back - in the dragon's own back.
 */
@Mixin(Camera.class)
public abstract class RideCameraMixin {
   @Shadow
   private Vec3 position;

   @Shadow
   protected abstract void setPosition(double x, double y, double z);

   @Unique
   private void skywyrms$lift(BlockGetter level, Entity entity) {
      if (level == null || entity == null) {
         return;
      }
      double lift = RideCamera.lift(level, entity, this.position);
      if (lift > 0.0) {
         this.setPosition(this.position.x, this.position.y + lift, this.position.z);
      }
   }

   //#if MC >= 260100
   @Shadow
   private Level level;

   @Shadow
   private Entity entity;

   @Inject(method = "alignWithEntity(F)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
   private void skywyrms$rideCamera(float partialTick, CallbackInfo ci) {
      this.skywyrms$lift(this.level, this.entity);
   }
   //#elif MC >= 12111
   @Inject(method = "setup(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
   private void skywyrms$rideCamera(Level level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
      this.skywyrms$lift(level, entity);
   }
   //#elif MC >= 12100
   @Inject(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
   private void skywyrms$rideCamera(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
      this.skywyrms$lift(level, entity);
   }
   //#else
   @Inject(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(D)D"))
   private void skywyrms$rideCamera(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
      this.skywyrms$lift(level, entity);
   }
   //#endif

   //#if MC < 12106
   @Shadow
   private Entity entity;
   //#endif

   //#if MC >= 12100 && MC < 12106
   @ModifyArg(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
   private float skywyrms$rideDistance(float zoom) {
      return (float)RideCamera.distance(this.entity, zoom);
   }
   //#elif MC < 12100
   @ModifyArg(method = "setup(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/world/entity/Entity;ZZF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(D)D"), index = 0)
   private double skywyrms$rideDistance(double zoom) {
      return RideCamera.distance(this.entity, zoom);
   }
   //#endif
}
