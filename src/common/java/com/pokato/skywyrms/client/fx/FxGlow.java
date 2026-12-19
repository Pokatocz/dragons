//#if MC < 12109
package com.pokato.skywyrms.client.fx;

//#if MC < 12105
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
//#else
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.RenderType;
//#endif
//#if MC >= 12104
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
//#endif
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pokato.skywyrms.Skywyrms;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 2.0, before 1.21.9: the glowing and the soft particles, drawn the way 1.21.9 draws them in layers of their own -
 * glow added on top of the picture, soft covering what is behind it without a depth of its own.
 *
 * The game of these versions draws only its own kinds of particles (a kind a mod adds is drawn by Forge and NeoForge,
 * not by the game itself, and from 1.21 a kind cannot put the blending back after itself). One of the game's kinds,
 * CUSTOM, is there for a particle that draws itself. So one particle of that kind that nobody sees - this one, the
 * carrier - draws all glowing and all soft particles in one go, each kind with its own blending, and leaves the
 * game's settings as it found them. The particles themselves are of the kind the game only ticks (NO_RENDER).
 * - up to 1.21.3 the carrier draws from its own buffer, between the game's own kinds of particles;
 * - 1.21.4 draws its particles by layer already, but a layer is still made of the old settings: the carrier draws
 *   from its own buffer as before and sets by hand what a layer would (light map, where to draw, depth test);
 * - 1.21.5 - 1.21.8 it is given the game's buffers and asks for two layers of its own: the game's layer of translucent
 *   particles with another pipeline (blending, no depth written). The game keeps the making of a layer to itself, so
 *   it is found by what it takes, not by its name (the names differ between Fabric and the others).
 * If any of that fails the particles are drawn like the game's own translucent ones.
 *
 * 2.0.9, with Iris (with a shader pack on or without): Iris has the game draw its particles in two goes, and CUSTOM is in
 * the first, before the creatures, the glass and the water: those were then drawn over thin fire and glow in front of
 * them. There the carrier is one of the translucent particles, which are in the second go, and it draws the plain ones
 * as well, so that the order stays plain, glow, soft (drawsAll) - always from a buffer of its own: the game is just
 * filling its own with its translucent particles, and asking it for another layer would end that one.
 * The same on NeoForge 1.21.4 - 1.21.8, always: it draws the particles in two goes too, and CUSTOM in both of them. The
 * depth of the soft ones from the first go hid the bright core of the fire in the second.
 */
final class FxGlow extends Particle {
   private static final List<FxParticle> SOFT = new ArrayList<>();
   private static final List<FxParticle> GLOW = new ArrayList<>();
   /** only when drawsAll() */
   private static final List<FxParticle> PLAIN = new ArrayList<>();
   /** ticks of the carrier: a particle the game has stopped ticking (its list was cleared) is not drawn any more */
   static int clock;
   private static FxGlow carrier;
   private long tickedAt;
   private int idle;

   private FxGlow(ClientLevel level, Vec3 at) {
      super(level, at.x, at.y, at.z);
      this.lifetime = Integer.MAX_VALUE;
      this.hasPhysics = false;
      this.tickedAt = level.getGameTime();
      this.around(at);
   }

   /** for the game test: as if Iris were there (there is none for every version and loader to test with) */
   private static final boolean AS_WITH_IRIS = Boolean.getBoolean("skywyrms.autotest.drawsall");

   /** the plain particles are drawn here too, in the go of the game's translucent ones (Iris, see above) */
   static boolean drawsAll() {
      //#if NEOFORGE && MC >= 12104
      return true;
      //#else
      return AS_WITH_IRIS || FxIris.found();
      //#endif
   }

   /** a particle the game is about to take and only ticks */
   static void add(FxParticle particle, boolean glow, boolean soft, ClientLevel level) {
      long now = level.getGameTime();
      if (carrier == null || !carrier.isAlive() || carrier.level != level || now - carrier.tickedAt > 20L) {
         // (also a carrier the game dropped without a word: the level was left, its list cleared)
         if (carrier != null) {
            carrier.remove();
         }

         clock += 10; // whatever is still listed from before is out of date at once
         carrier = new FxGlow(level, FxParticle.eye());
         Minecraft.getInstance().particleEngine.add(carrier);
      }

      particle.glowSeen = clock;
      (glow ? GLOW : soft ? SOFT : PLAIN).add(particle);
   }

   /** out of the world: nothing of it is kept */
   static void forget() {
      SOFT.clear();
      GLOW.clear();
      PLAIN.clear();
      carrier = null;
   }

   /**
    * the carrier stays where the camera is, in a box no view can miss: Forge and NeoForge do not draw a particle whose
    * box is out of sight
    */
   private void around(Vec3 eye) {
      this.setPos(eye.x, eye.y, eye.z);
      this.xo = eye.x;
      this.yo = eye.y;
      this.zo = eye.z;
      this.setBoundingBox(new AABB(eye.x - 512.0, eye.y - 512.0, eye.z - 512.0, eye.x + 512.0, eye.y + 512.0, eye.z + 512.0));
   }

   /** (Forge asks a particle this before it leaves it out as out of sight) */
   public boolean shouldCull() {
      return false;
   }

   public void tick() {
      clock++;
      this.tickedAt = this.level.getGameTime();
      this.around(FxParticle.eye());
      if (SOFT.isEmpty() && GLOW.isEmpty() && PLAIN.isEmpty()) {
         if (++this.idle > 200) {
            this.remove();
         }
      } else {
         this.idle = 0;
      }
   }

   public ParticleRenderType getRenderType() {
      return drawsAll() ? ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT : ParticleRenderType.CUSTOM;
   }

   /** drops what is gone; true: nothing is left to draw */
   private boolean prune() {
      SOFT.removeIf(this::gone);
      GLOW.removeIf(this::gone);
      PLAIN.removeIf(this::gone);
      return SOFT.isEmpty() && GLOW.isEmpty() && PLAIN.isEmpty();
   }

   private boolean gone(FxParticle particle) {
      return !particle.isAlive() || particle.world() != this.level || clock - particle.glowSeen > 3;
   }

   //#if MC < 12105
   private static final Tesselator OWN = new Tesselator(1 << 18);

   //#if MC >= 12104
   public void render(VertexConsumer unused, Camera camera, float partialTick) {
      if (drawsAll() && this == carrier && !this.prune()) {
         drawByHand(camera, partialTick);
      }
   }

   public void renderCustom(PoseStack pose, MultiBufferSource buffers, Camera camera, float partialTick) {
      if (drawsAll() || this != carrier || this.prune()) {
         return;
      }

      // after the game's own particles, as in the versions before
      if (buffers instanceof MultiBufferSource.BufferSource source) {
         source.endBatch();
      }

      drawByHand(camera, partialTick);
   }

   private static void drawByHand(Camera camera, float partialTick) {
      Minecraft minecraft = Minecraft.getInstance();
      com.mojang.blaze3d.pipeline.RenderTarget target = minecraft.levelRenderer.getParticlesTarget();
      if (target != null) {
         target.bindWrite(false);
      }

      minecraft.gameRenderer.lightTexture().turnOnLightLayer();
      RenderSystem.enableDepthTest();
      RenderSystem.depthFunc(515);
      drawBoth(camera, partialTick);
      RenderSystem.disableDepthTest();
      minecraft.gameRenderer.lightTexture().turnOffLightLayer();
      if (target != null) {
         minecraft.getMainRenderTarget().bindWrite(false);
      }
   }
   //#else
   public void render(VertexConsumer unused, Camera camera, float partialTick) {
      if (this != carrier || this.prune()) {
         return;
      }

      RenderSystem.enableDepthTest();
      drawBoth(camera, partialTick);
   }
   //#endif

   private static void drawBoth(Camera camera, float partialTick) {
      boolean all = drawsAll();
      //#if MC < 12104
      if (!all) { // (else between the game's own translucent particles: their shader and texture are set and are kept)
      //#else
      {
      //#endif
         //#if MC >= 12102
         RenderSystem.setShader(net.minecraft.client.renderer.CoreShaders.PARTICLE);
         //#else
         RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getParticleShader);
         //#endif
         RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
      }

      if (all && !PLAIN.isEmpty()) {
         RenderSystem.enableCull();
         RenderSystem.enableBlend();
         RenderSystem.defaultBlendFunc();
         RenderSystem.depthMask(true);
         draw(PLAIN, camera, partialTick);
      }

      RenderSystem.depthMask(false);
      RenderSystem.disableCull();
      RenderSystem.enableBlend();
      // the glow first, the soft ones over it: the way 1.21.11 was seen to draw its layers (smoke dims the fire it covers)
      if (!GLOW.isEmpty()) {
         RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
         draw(GLOW, camera, partialTick);
      }

      if (!SOFT.isEmpty()) {
         RenderSystem.blendFuncSeparate(
            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA
         );
         draw(SOFT, camera, partialTick);
         // and once more into the depth alone, where they cover (FxParticle.depthPass): clouds and rain come after
         RenderSystem.colorMask(false, false, false, false);
         RenderSystem.depthMask(true);
         FxParticle.depthPass = true;
         try {
            draw(SOFT, camera, partialTick);
         } finally {
            FxParticle.depthPass = false;
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(false);
         }
      }

      // as the game has it between two kinds of particles
      RenderSystem.enableCull();
      RenderSystem.defaultBlendFunc();
      if (!all) { // (the game's translucent ones are drawn after this, with the settings as they are then)
         RenderSystem.disableBlend();
      }

      RenderSystem.depthMask(true);
   }

   private static void draw(List<FxParticle> particles, Camera camera, float partialTick) {
      //#if MC >= 12100
      BufferBuilder buffer = OWN.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
      for (FxParticle particle : particles) {
         particle.drawInto(buffer, camera, partialTick);
      }

      com.mojang.blaze3d.vertex.MeshData mesh = buffer.build();
      if (mesh != null) {
         com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
      }
      //#else
      BufferBuilder buffer = OWN.getBuilder();
      buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
      for (FxParticle particle : particles) {
         particle.drawInto(buffer, camera, partialTick);
      }

      OWN.end();
      //#endif
   }
   //#else
   private static RenderType softType;
   private static RenderType glowType;
   private static RenderType depthType;
   /** only when drawsAll() */
   private static MultiBufferSource.BufferSource own;

   public void render(VertexConsumer unused, Camera camera, float partialTick) {
      if (drawsAll() && this == carrier && !this.prune()) {
         if (own == null) {
            own = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 18));
         }

         if (!PLAIN.isEmpty()) {
            VertexConsumer buffer = own.getBuffer(RenderType.translucentParticle(TextureAtlas.LOCATION_PARTICLES));
            for (FxParticle particle : PLAIN) {
               particle.drawInto(buffer, camera, partialTick);
            }
         }

         drawLayers(own, camera, partialTick);
         own.endBatch();
      }
   }

   public void renderCustom(PoseStack pose, MultiBufferSource buffers, Camera camera, float partialTick) {
      if (!drawsAll() && this == carrier && !this.prune()) {
         drawLayers(buffers, camera, partialTick);
      }
   }

   private static void drawLayers(MultiBufferSource buffers, Camera camera, float partialTick) {
      // (the glow first, the soft ones over it: the way 1.21.11 was seen to draw its layers)
      if (!GLOW.isEmpty()) {
         if (glowType == null) {
            glowType = type("glow_particle", BlendFunction.LIGHTNING);
         }

         VertexConsumer buffer = buffers.getBuffer(glowType);
         for (FxParticle particle : GLOW) {
            particle.drawInto(buffer, camera, partialTick);
         }
      }

      if (!SOFT.isEmpty()) {
         if (softType == null) {
            softType = type("soft_particle", BlendFunction.TRANSLUCENT);
         }

         VertexConsumer buffer = buffers.getBuffer(softType);
         for (FxParticle particle : SOFT) {
            particle.drawInto(buffer, camera, partialTick);
         }

         // and once more into the depth alone, where they cover (FxParticle.depthPass): clouds and rain come after
         if (depthType == null) {
            depthType = type("soft_depth_particle", BlendFunction.TRANSLUCENT, true);
         }

         if (!FxIris.shaders && depthType != RenderType.translucentParticle(TextureAtlas.LOCATION_PARTICLES)) { // (not under a shader pack)
            VertexConsumer depth = buffers.getBuffer(depthType);
            FxParticle.depthPass = true;
            try {
               for (FxParticle particle : SOFT) {
                  particle.drawInto(depth, camera, partialTick);
               }
            } finally {
               FxParticle.depthPass = false;
            }
         }
      }
   }

   /** the game's layer of translucent particles with our blending, and without a depth of its own */
   private static RenderType type(String name, BlendFunction blend) {
      return type(name, blend, false);
   }

   /** depthOnly: no colour, the depth written (FxParticle.depthPass); if it cannot be made, the game's layer - not used */
   private static RenderType type(String name, BlendFunction blend, boolean depthOnly) {
      RenderType like = RenderType.translucentParticle(TextureAtlas.LOCATION_PARTICLES);
      try {
         RenderPipeline from = RenderPipelines.TRANSLUCENT_PARTICLE;
         RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation(Skywyrms.id("pipeline/" + name))
            .withVertexShader(from.getVertexShader())
            .withFragmentShader(from.getFragmentShader())
            .withVertexFormat(from.getVertexFormat(), from.getVertexFormatMode())
            .withBlend(blend)
            .withColorWrite(!depthOnly)
            .withDepthWrite(depthOnly)
            .withCull(false);
         for (String sampler : from.getSamplers()) {
            builder.withSampler(sampler);
         }

         for (RenderPipeline.UniformDescription uniform : from.getUniforms()) {
            builder.withUniform(uniform.name(), uniform.type());
         }

         RenderPipeline pipeline = builder.build();
         FxIris.assign(pipeline); // under a shader pack: drawn as its translucent particles
         // RenderType.create(name, buffer size, pipeline, state): the only one of its methods that takes these four
         for (Method create : RenderType.class.getDeclaredMethods()) {
            Class<?>[] takes = create.getParameterTypes();
            if (!Modifier.isStatic(create.getModifiers()) || takes.length != 4 || takes[0] != String.class || takes[1] != int.class || takes[2] != RenderPipeline.class) {
               continue;
            }

            // the state (texture, light map, where it is drawn to) is the one the game's layer has
            for (Class<?> c = like.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
               for (Field field : c.getDeclaredFields()) {
                  if (field.getType() == takes[3] && !Modifier.isStatic(field.getModifiers())) {
                     field.setAccessible(true);
                     create.setAccessible(true);
                     return (RenderType) create.invoke(null, "skywyrms_" + name, 1536, pipeline, field.get(like));
                  }
               }
            }
         }

         Skywyrms.LOGGER.warn("Particles of the layer {} are drawn as plain translucent ones: the game's way to make a layer was not found", name);
      } catch (Throwable t) {
         Skywyrms.LOGGER.warn("Particles of the layer {} are drawn as plain translucent ones: {}", name, t.toString());
      }

      return like;
   }
   //#endif
}
//#endif
