package com.pokato.skywyrms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pokato.skywyrms.Skywyrms;
//#if MC < 12102
import com.pokato.skywyrms.entity.DragonEntity;
//#endif
import com.pokato.skywyrms.entity.DragonKind;
import com.pokato.skywyrms.item.DragonArmorItem;
//#if MC < 12109
import net.minecraft.client.renderer.MultiBufferSource;
//#endif
//#if MC < 12111
import net.minecraft.client.renderer.RenderType;
//#endif
//#if MC >= 12109
import net.minecraft.client.renderer.SubmitNodeCollector;
//#endif
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//#if MC >= 12111
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//#endif

/**
 * 2.0: dragon armor and saddlebags. They are parts of the dragon's own model (names "gear_..."), drawn here by a second
 * copy of the model that shows nothing else, with the texture of the armor tier.
 */
//#if MC < 12102
public class DragonGearLayer extends RenderLayer<DragonEntity, DragonModel> {
//#else
public class DragonGearLayer extends RenderLayer<DragonRenderState, DragonModel> {
//#endif
   private final DragonModel model;
   private final RenderType[] renderTypes = new RenderType[DragonArmorItem.NAMES.length];

   //#if MC < 12102
   public DragonGearLayer(RenderLayerParent<DragonEntity, DragonModel> parent, DragonModel model, DragonKind kind) {
   //#else
   public DragonGearLayer(RenderLayerParent<DragonRenderState, DragonModel> parent, DragonModel model, DragonKind kind) {
   //#endif
      super(parent);
      this.model = model;

      for (int i = 0; i < this.renderTypes.length; i++) {
         //#if MC < 12111
         this.renderTypes[i] = RenderType.entityCutoutNoCull(Skywyrms.id("textures/entity/gear/" + kind.element() + "_" + DragonArmorItem.NAMES[i] + ".png"));
         //#elif MC < 260100
         this.renderTypes[i] = RenderTypes.entityCutoutNoCull(Skywyrms.id("textures/entity/gear/" + kind.element() + "_" + DragonArmorItem.NAMES[i] + ".png"));
         //#else
         this.renderTypes[i] = RenderTypes.entityCutout(Skywyrms.id("textures/entity/gear/" + kind.element() + "_" + DragonArmorItem.NAMES[i] + ".png")); // (26.1: the plain one is the one that does not cull)
         //#endif
      }
   }

   //#if MC < 12102
   public void render(
      PoseStack poseStack,
      MultiBufferSource buffer,
      int light,
      DragonEntity entity,
      float limbSwing,
      float limbSwingAmount,
      float partialTick,
      float ageInTicks,
      float netHeadYaw,
      float headPitch
   ) {
      DragonRenderState state = this.model.state;
      if (state.seeThrough || state.armorTier == 0 && !state.bags) {
         return;
      }
      this.model.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
      //#if MC >= 12100
      this.model.renderToBuffer(poseStack, buffer.getBuffer(this.renderTypes[Math.max(0, state.armorTier - 1)]), light, LivingEntityRenderer.getOverlayCoords(entity, 0.0F));
      //#else
      this.model.renderToBuffer(poseStack, buffer.getBuffer(this.renderTypes[Math.max(0, state.armorTier - 1)]), light, LivingEntityRenderer.getOverlayCoords(entity, 0.0F), 1.0F, 1.0F, 1.0F, 1.0F);
      //#endif
   //#elif MC >= 12109
   public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, DragonRenderState state, float yRot, float xRot) {
      if (state.seeThrough || state.armorTier == 0 && !state.bags) {
         return;
      }
      //#if MC >= 260300
      collector.submitModel(this.model, state, poseStack, this.renderTypes[Math.max(0, state.armorTier - 1)], light, LivingEntityRenderer.getOverlayCoords(state, 0.0F), state.outlineColor);
      //#else
      collector.submitModel(
         this.model, state, poseStack, this.renderTypes[Math.max(0, state.armorTier - 1)], light, LivingEntityRenderer.getOverlayCoords(state, 0.0F), state.outlineColor, null
      );
      //#endif
   //#else
   public void render(PoseStack poseStack, MultiBufferSource buffer, int light, DragonRenderState state, float yRot, float xRot) {
      if (state.seeThrough || state.armorTier == 0 && !state.bags) {
         return;
      }
      this.model.setupAnim(state);
      this.model.renderToBuffer(poseStack, buffer.getBuffer(this.renderTypes[Math.max(0, state.armorTier - 1)]), light, LivingEntityRenderer.getOverlayCoords(state, 0.0F));
   //#endif
   }
}
