package com.pokato.skywyrms.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pokato.skywyrms.client.render.RiderTilt;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
//#if MC >= 12102
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
//#endif
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * One of the two mixins of the mod (2.0; the other lifts the riding camera): a rider of a rig 3 dragon is drawn leaning
 * with the dragon's back (RiderTilt). No loader has an event that turns the model of another mod's or the game's own
 * entity before the game turns it itself, so the same mixin is used on Fabric, Forge and NeoForge.
 * <p>
 * Since 1.21.2 the game reads an entity into a render state first and draws from that; before, it draws from the entity.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class RiderTiltMixin {
   //#if MC >= 12102
   @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
   private void skywyrms$riderTilt(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
      RiderTilt.extract(entity, state);
   }

   @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V", at = @At("HEAD"))
   private void skywyrms$riderTilt(LivingEntityRenderState state, PoseStack poseStack, float bodyRot, float scale, CallbackInfo ci) {
      RiderTilt.apply(state, poseStack, scale);
   }
   //#elif MC >= 12005
   @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("HEAD"))
   private void skywyrms$riderTilt(LivingEntity entity, PoseStack poseStack, float bob, float bodyRot, float partialTick, float scale, CallbackInfo ci) {
      RiderTilt.extract(entity, entity);
      RiderTilt.apply(entity, poseStack, scale);
   }
   //#else
   @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V", at = @At("HEAD"))
   private void skywyrms$riderTilt(LivingEntity entity, PoseStack poseStack, float bob, float bodyRot, float partialTick, CallbackInfo ci) {
      RiderTilt.extract(entity, entity);
      RiderTilt.apply(entity, poseStack, 1.0F);
   }
   //#endif
}
