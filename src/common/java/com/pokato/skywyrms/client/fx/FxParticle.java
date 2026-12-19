package com.pokato.skywyrms.client.fx;

//#if MC >= 260400
import com.mojang.renderpearl.api.pipeline.BlendFunction;
//#elif MC >= 260300
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//#elif MC >= 12109
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
//#else
import com.mojang.blaze3d.vertex.VertexConsumer;
//#endif
//#if MC >= 12109 && MC < 260200
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
//#endif
import com.pokato.skywyrms.Skywyrms;
import com.pokato.skywyrms.registry.ModParticles;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
//#if MC >= 12109
import net.minecraft.client.particle.SingleQuadParticle;
//#else
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
//#endif
import net.minecraft.client.particle.SpriteSet;
//#if MC >= 260100
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
//#elif MC >= 12109
import net.minecraft.client.renderer.state.QuadParticleRenderState;
//#endif
//#if MC >= 12109
import net.minecraft.client.renderer.texture.TextureAtlas;
//#endif
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 2.0: the one particle all reworked ability effects are made of. Unlike a vanilla particle it is not only a picture
 * turned to the camera: it can lie flat on the ground (shock rings, scorch marks), follow its own flight (streaks,
 * shards, drops), stretch between two points (lightning), stand up as two crossed planes (ice spikes, splashes) or be
 * a real tumbling cube (boulders, venom, rubble). "Glow" draws it added on top of the picture, so that overlapping
 * particles get brighter the way fire and lightning do.
 *
 * Everything that depends on the Minecraft version is in this file (drawing the quads and the glow layer):
 * - from 1.21.9 the game asks a particle for its quads (extract) and draws them by layer; the plain, the glowing and
 *   the soft ones are three layers of our own (a pipeline each), held to that order (layers());
 * - before that a particle writes its own corners into a buffer (render): the plain ones into the game's own sheet of
 *   translucent particles, the glowing and the soft ones into buffers of their own, drawn after it (FxGlow) - the same
 *   order.
 */
//#if MC >= 12109
public class FxParticle extends SingleQuadParticle {
//#else
public class FxParticle extends TextureSheetParticle {
//#endif
   public static final Map<ModParticles.Style, SpriteSet> SPRITES = new EnumMap<>(ModParticles.Style.class);
   public static final int BILLBOARD = 0;
   public static final int FLAT = 1;
   public static final int STREAK = 2;
   public static final int AXIS = 3;
   public static final int CROSS = 4;
   public static final int CUBE = 5;
   /** 2.0.7: the mark where the ridden dragon will hit (AimMark) */
   public static final int AIM = 6;
   /** one "pixel" of the mark: half its width at a distance of one block (0.0022 is about 3.4 pixels at 1080 lines) */
   private static final float AIM_PIXEL = 0.0022F;
   /** the squares of the mark, in its pixels: a dot and four arms of three with a gap between */
   private static final int[][] AIM_SHAPE = {{0, 0}, {3, 0}, {4, 0}, {5, 0}, {-3, 0}, {-4, 0}, {-5, 0}, {0, 3}, {0, 4}, {0, 5}, {0, -3}, {0, -4}, {0, -5}};
   private static final float HALF_PI = (float) (Math.PI / 2.0);
   private static final Vector3f SUN = new Vector3f(0.35F, 0.85F, 0.4F).normalize();
   /**
    * 2.0.3: the soft particles have no depth of their own (else every puff would cut its square out of the mist behind
    * it), and what the game draws after the particles - its clouds, rain and snow - was drawn over them: a fire
    * breathed against the sky had the clouds on top of it (seen 11 Dec). So once they are drawn, the same quads are
    * drawn once more into the depth alone, no colour: only where a texel is at least half covering (the game's particle
    * shader leaves out what is under a tenth, and this pass draws with a fifth of the alpha) - thin smoke still lets
    * a cloud show through. Before 1.21.9 FxGlow sets this while it does so.
    */
   static boolean depthPass;
   private static final float DEPTH_ALPHA = 0.2F;
   //#if MC >= 12109
   private static Layer glowLayer;
   private static Layer plainLayer;
   private static Layer softLayer;
   private static Layer depthLayer;
   private static boolean layersMade;
   private static String layerOrder = "not made yet";
   //#endif
   private final SpriteSet sprites;
   private final Quaternionf q = new Quaternionf();
   private final Quaternionf spinQ = new Quaternionf();
   private final Vector3f v = new Vector3f();
   private int mode = BILLBOARD;
   private boolean animate = true;
   private float size0 = 0.3F;
   private float size1 = 0.3F;
   private boolean sizeEase = true;
   private float r0 = 1.0F, g0 = 1.0F, b0 = 1.0F;
   private float rm = 1.0F, gm = 1.0F, bm = 1.0F;
   private float r1 = 1.0F, g1 = 1.0F, b1 = 1.0F;
   private boolean midColor;
   private float alphaMax = 1.0F;
   private float fadeIn = 0.0F;
   private float fadeOut = 0.7F;
   private boolean glow;
   private boolean soft;
   private boolean bright;
   private float spin;
   private float ax, ay = 1.0F, az;
   private float yaw;
   private float tumble;
   private float offX, offY, offZ;
   private int delay;
   // a set flight from A to B over the whole life, lifted in the middle (thrown boulder, spat venom)
   private boolean path;
   private double pax, pay, paz, pbx, pby, pbz, arc;
   // a spiral around a moving point (whirlwind, water foam)
   private boolean helix;
   private double hox, hoy, hoz, hdx, hdy, hdz, hux, huy, huz, hvx, hvy, hvz;
   private float hSpeed, hRadius0, hRadius1, hAngle, hOmega, hDrag = 1.0F, hDist;

   public FxParticle(ClientLevel level, double x, double y, double z, ModParticles.Style sprite) {
      //#if MC >= 12109
      super(level, x, y, z, SPRITES.get(sprite).first());
      //#else
      super(level, x, y, z);
      //#endif
      this.sprites = SPRITES.get(sprite);
      this.xd = 0.0;
      this.yd = 0.0;
      this.zd = 0.0;
      this.gravity = 0.0F;
      this.friction = 1.0F;
      this.hasPhysics = false;
      this.lifetime = 10;
      this.setSprite(this.sprites.get(0, this.lifetime));
   }

   // ---------------------------------------------------------------- settings (all return this)
   public FxParticle vel(double x, double y, double z) {
      this.xd = x;
      this.yd = y;
      this.zd = z;
      return this;
   }

   public FxParticle vel(Vec3 v) {
      return this.vel(v.x, v.y, v.z);
   }

   public FxParticle life(int ticks) {
      this.lifetime = Math.max(1, ticks);
      return this;
   }

   public FxParticle size(float start, float end) {
      this.size0 = start;
      this.size1 = end;
      this.quadSize = start;
      return this;
   }

   /** the size changes evenly instead of fast at first */
   public FxParticle linear() {
      this.sizeEase = false;
      return this;
   }

   public FxParticle rgb(int start, int end) {
      this.r0 = (start >> 16 & 0xFF) / 255.0F;
      this.g0 = (start >> 8 & 0xFF) / 255.0F;
      this.b0 = (start & 0xFF) / 255.0F;
      this.r1 = (end >> 16 & 0xFF) / 255.0F;
      this.g1 = (end >> 8 & 0xFF) / 255.0F;
      this.b1 = (end & 0xFF) / 255.0F;
      this.midColor = false;
      this.rCol = this.r0;
      this.gCol = this.g0;
      this.bCol = this.b0;
      return this;
   }

   public FxParticle rgb(int start, int middle, int end) {
      this.rgb(start, end);
      this.rm = (middle >> 16 & 0xFF) / 255.0F;
      this.gm = (middle >> 8 & 0xFF) / 255.0F;
      this.bm = (middle & 0xFF) / 255.0F;
      this.midColor = true;
      return this;
   }

   public FxParticle rgb(int colour) {
      return this.rgb(colour, colour);
   }

   /** strongest alpha, the part of the life it fades in over, the part of the life after which it fades out */
   public FxParticle alpha(float max, float fadeIn, float fadeOut) {
      this.alphaMax = max;
      this.fadeIn = fadeIn;
      this.fadeOut = fadeOut;
      this.alpha = fadeIn > 0.0F ? 0.0F : max;
      return this;
   }

   public FxParticle glow() {
      this.glow = true;
      this.bright = true;
      return this;
   }

   /**
    * Covers what is behind it, but does not hide it from what is drawn later (flames, smoke). The game's own translucent
    * particles do: a puff of smoke drawn first cut its whole square out of every flame behind it, and the fire could not
    * be seen through the smoke at all. These are drawn oldest first, so young flames lie over old smoke.
    */
   public FxParticle soft() {
      this.soft = true;
      return this;
   }

   /** full light without adding up (water, ice, mist: seen at night, but never white-hot) */
   public FxParticle bright() {
      this.bright = true;
      return this;
   }

   public FxParticle mode(int mode) {
      this.mode = mode;
      return this;
   }

   public FxParticle gravity(float gravity) {
      this.gravity = gravity;
      return this;
   }

   public FxParticle drag(float friction) {
      this.friction = friction;
      return this;
   }

   public FxParticle physics() {
      this.hasPhysics = true;
      return this;
   }

   public FxParticle spin(float perTick) {
      this.spin = perTick;
      return this;
   }

   public FxParticle roll(float angle) {
      this.roll = angle;
      this.oRoll = angle;
      return this;
   }

   public FxParticle yaw(float angle) {
      this.yaw = angle;
      return this;
   }

   /** one fixed random picture instead of playing the pictures over the life */
   public FxParticle frame(RandomSource random) {
      this.animate = false;
      this.setSprite(this.sprites.get(random));
      return this;
   }

   public FxParticle axis(double x, double y, double z) {
      double len = Math.sqrt(x * x + y * y + z * z);
      if (len > 1.0E-6) {
         this.ax = (float) (x / len);
         this.ay = (float) (y / len);
         this.az = (float) (z / len);
      }

      return this;
   }

   public FxParticle tumble(float perTick) {
      this.tumble = perTick;
      return this;
   }

   /** the place inside a tumbling cluster of cubes (turns with it) */
   public FxParticle offset(double x, double y, double z) {
      this.offX = (float) x;
      this.offY = (float) y;
      this.offZ = (float) z;
      return this;
   }

   public FxParticle delay(int ticks) {
      this.delay = Math.max(0, ticks);
      return this;
   }

   public FxParticle path(Vec3 from, Vec3 to, double arc) {
      this.path = true;
      this.pax = from.x;
      this.pay = from.y;
      this.paz = from.z;
      this.pbx = to.x;
      this.pby = to.y;
      this.pbz = to.z;
      this.arc = arc;
      this.setPos(from.x, from.y, from.z);
      this.xo = from.x;
      this.yo = from.y;
      this.zo = from.z;
      return this;
   }

   /** a spiral: the centre leaves "from" along "dir" at "speed" (slowed by drag), the particle circles it */
   public FxParticle helix(Vec3 from, Vec3 dir, Vec3 carry, float speed, float drag, float radius0, float radius1, float angle, float omega) {
      this.helix = true;
      this.hox = from.x;
      this.hoy = from.y;
      this.hoz = from.z;
      this.hdx = dir.x;
      this.hdy = dir.y;
      this.hdz = dir.z;
      Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
      Vec3 u = dir.cross(side).normalize();
      Vec3 w = dir.cross(u).normalize();
      this.hux = u.x;
      this.huy = u.y;
      this.huz = u.z;
      this.hvx = w.x;
      this.hvy = w.y;
      this.hvz = w.z;
      this.xd = carry.x;
      this.yd = carry.y;
      this.zd = carry.z;
      this.hSpeed = speed;
      this.hDrag = drag;
      this.hRadius0 = radius0;
      this.hRadius1 = radius1;
      this.hAngle = angle;
      this.hOmega = omega;
      this.place(0.0F);
      this.xo = this.x;
      this.yo = this.y;
      this.zo = this.z;
      return this;
   }

   // ---------------------------------------------------------------- life
   private void place(float life) {
      float radius = Mth.lerp(life, this.hRadius0, this.hRadius1);
      double c = Math.cos(this.hAngle) * radius;
      double s = Math.sin(this.hAngle) * radius;
      this.setPos(
         this.hox + this.hdx * this.hDist + this.hux * c + this.hvx * s,
         this.hoy + this.hdy * this.hDist + this.huy * c + this.hvy * s,
         this.hoz + this.hdz * this.hDist + this.huz * c + this.hvz * s
      );
   }

   public void tick() {
      //#if MC < 12109
      this.glowSeen = FxGlow.clock;
      //#endif
      if (this.mode == AIM) {
         if (!AimMark.keep(this)) {
            this.remove();
            return;
         }

         Vec3 at = AimMark.at(1.0F);
         if (at != null) {
            this.setPos(at.x, at.y, at.z);
            this.xo = at.x;
            this.yo = at.y;
            this.zo = at.z;
         }

         return;
      }

      if (this.delay > 0) {
         this.delay--;
         return;
      }

      float before = (float) this.age / this.lifetime;
      if (this.path) {
         this.xo = this.x;
         this.yo = this.y;
         this.zo = this.z;
         if (this.age++ >= this.lifetime) {
            this.remove();
            return;
         }

         double t = Math.min(1.0, (double) this.age / this.lifetime);
         this.setPos(Mth.lerp(t, this.pax, this.pbx), Mth.lerp(t, this.pay, this.pby) + this.arc * 4.0 * t * (1.0 - t), Mth.lerp(t, this.paz, this.pbz));
      } else if (this.helix) {
         this.xo = this.x;
         this.yo = this.y;
         this.zo = this.z;
         if (this.age++ >= this.lifetime) {
            this.remove();
            return;
         }

         this.hDist = this.hDist + this.hSpeed;
         this.hSpeed = this.hSpeed * this.hDrag;
         this.hAngle = this.hAngle + this.hOmega;
         this.hox = this.hox + this.xd;
         this.hoy = this.hoy + this.yd;
         this.hoz = this.hoz + this.zd;
         this.xd *= 0.9;
         this.yd *= 0.9;
         this.zd *= 0.9;
         this.place(before);
      } else {
         super.tick();
      }

      if (!this.removed) {
         float life = Mth.clamp((float) this.age / this.lifetime, 0.0F, 1.0F);
         if (this.animate) {
            this.setSprite(this.sprites.get(Math.min(this.age, this.lifetime), this.lifetime));
         }

         this.oRoll = this.roll;
         this.roll = this.roll + this.spin;
         if (this.midColor) {
            if (life < 0.4F) {
               float t = life / 0.4F;
               this.setColor(Mth.lerp(t, this.r0, this.rm), Mth.lerp(t, this.g0, this.gm), Mth.lerp(t, this.b0, this.bm));
            } else {
               float t = (life - 0.4F) / 0.6F;
               this.setColor(Mth.lerp(t, this.rm, this.r1), Mth.lerp(t, this.gm, this.g1), Mth.lerp(t, this.bm, this.b1));
            }
         } else {
            this.setColor(Mth.lerp(life, this.r0, this.r1), Mth.lerp(life, this.g0, this.g1), Mth.lerp(life, this.b0, this.b1));
         }

         float a = this.alphaMax;
         if (this.fadeIn > 0.0F && life < this.fadeIn) {
            a *= life / this.fadeIn;
         }

         if (life > this.fadeOut) {
            a *= 1.0F - (life - this.fadeOut) / Math.max(0.001F, 1.0F - this.fadeOut);
         }

         this.alpha = Mth.clamp(a, 0.0F, 1.0F);
      }
   }

   public float getQuadSize(float partialTick) {
      float life = Mth.clamp((this.age + partialTick) / this.lifetime, 0.0F, 1.0F);
      float eased = this.sizeEase ? 1.0F - (1.0F - life) * (1.0F - life) : life;
      return Mth.lerp(eased, this.size0, this.size1);
   }

   // The game lights a particle by the block its middle is in, and inside a solid block that is no light at all: a puff
   // of dust that starts at the wall of a crater, or drifts into a bank, was a dark square among the pale ones. Such
   // a particle takes the light of the air above it (one block up, then two).
   //#if MC >= 260100
   protected int getLightCoords(float partialTick) {
      if (this.bright) {
         return 15728880;
      }

      int light = super.getLightCoords(partialTick);
      double y0 = this.y;

      for (int up = 0; light == 0 && up < 2; up++) {
         this.y += 1.0;
         light = super.getLightCoords(partialTick);
      }

      this.y = y0;
      return light;
   }

   private int light(float partialTick) {
      return this.getLightCoords(partialTick);
   }
   //#else
   protected int getLightColor(float partialTick) {
      if (this.bright) {
         return 15728880;
      }

      int light = super.getLightColor(partialTick);
      double y0 = this.y;

      for (int up = 0; light == 0 && up < 2; up++) {
         this.y += 1.0;
         light = super.getLightColor(partialTick);
      }

      this.y = y0;
      return light;
   }

   private int light(float partialTick) {
      return this.getLightColor(partialTick);
   }
   //#endif

   /** the colour for the depth pass: a fifth of the alpha (see depthPass) */
   private static int depthColour(int colour) {
      return (int) ((colour >>> 24) * DEPTH_ALPHA) << 24 | colour & 0xFFFFFF;
   }

   private static int argb(float a, float r, float g, float b) {
      return (int) (Mth.clamp(a, 0.0F, 1.0F) * 255.0F + 0.5F) << 24 | (int) (Mth.clamp(r, 0.0F, 1.0F) * 255.0F + 0.5F) << 16
         | (int) (Mth.clamp(g, 0.0F, 1.0F) * 255.0F + 0.5F) << 8 | (int) (Mth.clamp(b, 0.0F, 1.0F) * 255.0F + 0.5F);
   }

   //#if MC < 12109
   /** FxGlow: its clock when this particle was ticked last */
   int glowSeen;
   private boolean glowListed;

   ClientLevel world() {
      return this.level;
   }

   public ParticleRenderType getRenderType() {
      if (this.glow || this.soft || FxGlow.drawsAll()) {
         // the game only ticks it; FxGlow draws it
         if (!this.glowListed) {
            this.glowListed = true;
            FxGlow.add(this, this.glow, this.soft, this.level);
         }

         return ParticleRenderType.NO_RENDER;
      }

      return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
   }
   //#else
   protected Layer getLayer() {
      layers();
      Layer layer = this.glow ? glowLayer : this.soft ? softLayer : plainLayer;
      return layer != null ? layer : Layer.TRANSLUCENT;
   }

   /**
    * A pipeline like the one of the game's translucent particles with a blending of ours. `asGame`: it writes its depth
    * and leaves out its back sides as the game's does (the plain particles); otherwise it writes no depth and shows
    * both sides (glow, soft).
    */
   //#if MC >= 260400
   private static Layer layer(String name, BlendFunction blend, boolean asGame) {
      return layer(name, blend, asGame, false);
   }

   private static Layer layer(String name, BlendFunction blend, boolean asGame, boolean depthOnly) {
      // 26.4: the game makes a particle pipeline itself, from a "variant" (the blend, the depth, the sides) - ours are
      // three such, made like the game's translucent one. With the game's "improved transparency" on (OIT, off by
      // default) a translucent layer is drawn in stages the variant must support: the plain ones do (they are the
      // game's), the glow and the soft ones then fall back to the game's translucent particles - seen, not lost.
      net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant like = net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant.TRANSLUCENT;
      net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant variant = new net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant(
         "skywyrms_" + name,
         depthOnly ? new com.mojang.renderpearl.api.pipeline.ColorTargetState(java.util.Optional.empty(), com.mojang.renderpearl.api.pipeline.ColorTargetState.WRITE_NONE)
            : new com.mojang.renderpearl.api.pipeline.ColorTargetState(blend),
         asGame ? like.nonOitDepthStencilState() : new com.mojang.renderpearl.api.pipeline.DepthStencilState(like.nonOitDepthStencilState().depthTest(), depthOnly),
         asGame && like.supportsOit(),
         asGame && like.cull()
      );
      // (a new provider and layer at every call: the order the game draws the layers in follows the layer's identity)
      return new Layer(true, TextureAtlas.LOCATION_PARTICLES, stage -> FxIris.assigned(net.minecraft.client.renderer.pipeline.RenderPipelines.particle(
         new net.minecraft.client.renderer.pipeline.RenderPipelines.ParticleParameters(stage == null || variant.supportsOit() ? variant : like, stage))));
   }
   //#else
   private static Layer layer(RenderPipeline pipeline) {
      //#if MC >= 260300
      // 26.3 with "improved transparency" on (OIT, off by default) draws the translucent layers in three stages, each with
      // a pipeline from the layer's set - and stops the game at a layer that has none (2.0.8, GitHub #5). All of ours
      // are given the set of the game's own particles: glow and soft ones are drawn as plain translucent ones there.
      return new Layer(true, TextureAtlas.LOCATION_PARTICLES, pipeline, net.minecraft.client.renderer.RenderPipelines.OIT_PARTICLE);
      //#else
      return new Layer(true, TextureAtlas.LOCATION_PARTICLES, pipeline);
      //#endif
   }

   private static RenderPipeline pipeline(String name, BlendFunction blend, boolean asGame) {
      return pipeline(name, blend, asGame, false);
   }

   /** depthOnly: no colour written, the depth written (the pass after the soft particles - see depthPass) */
   private static RenderPipeline pipeline(String name, BlendFunction blend, boolean asGame, boolean depthOnly) {
      //#if MC >= 260200
      // from 26.2 a pipeline names what it is given in layouts of its own: all of that is taken over from the game's
      // own translucent particles (their shaders too), only the blend is ours and whether the depth is written.
      // The depth test is the game's as well: from 26.2 its depth runs the other way (near is the larger number),
      // and with the old "less or equal" a particle was drawn only where it was BEHIND something - no fire at all.
      RenderPipeline like = net.minecraft.client.renderer.RenderPipelines.TRANSLUCENT_PARTICLE;
      RenderPipeline.Builder builder = RenderPipeline.builder()
         .withLocation(Skywyrms.id("pipeline/" + name))
         //#if MC >= 260300
         .withVertexShader(like.getShaders().get(com.mojang.renderpearl.api.pipeline.ShaderType.VERTEX))
         .withFragmentShader(like.getShaders().get(com.mojang.renderpearl.api.pipeline.ShaderType.FRAGMENT))
         .withPushConstantSize(like.pushConstantSize())
         .withColorTargetState(depthOnly
            ? new com.mojang.renderpearl.api.pipeline.ColorTargetState(java.util.Optional.empty(), like.getColorTargetStates().get(0).format(), com.mojang.renderpearl.api.pipeline.ColorTargetState.WRITE_NONE)
            : new com.mojang.renderpearl.api.pipeline.ColorTargetState(blend))
         .withDepthStencilState(asGame ? like.getDepthStencilState() : new com.mojang.renderpearl.api.pipeline.DepthStencilState(like.getDepthStencilState().depthTest(), depthOnly))
         //#else
         .withVertexShader(like.getVertexShader())
         .withFragmentShader(like.getFragmentShader())
         .withColorTargetState(depthOnly
            ? new com.mojang.blaze3d.pipeline.ColorTargetState(java.util.Optional.empty(), like.getColorTargetState().format(), com.mojang.blaze3d.pipeline.ColorTargetState.WRITE_NONE)
            : new com.mojang.blaze3d.pipeline.ColorTargetState(blend))
         .withDepthStencilState(asGame ? like.getDepthStencilState() : new com.mojang.blaze3d.pipeline.DepthStencilState(like.getDepthStencilState().depthTest(), depthOnly))
         //#endif
         .withPrimitiveTopology(like.getPrimitiveTopology())
         .withCull(asGame && like.isCull());
      for (var layout : like.getBindGroupLayouts()) {
         builder.withBindGroupLayout(layout);
      }
      //#if MC >= 260300
      int bindings = like.getVertexFormatBindings().size();
      //#else
      int bindings = like.getVertexFormatBindings().length;
      //#endif
      for (int i = 0; i < bindings; i++) {
         builder.withVertexBinding(i, like.getVertexFormatBinding(i));
      }
      return builder.build();
      //#else
      RenderPipeline like = net.minecraft.client.renderer.RenderPipelines.TRANSLUCENT_PARTICLE;
      return RenderPipeline.builder()
         .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
         .withUniform("Projection", UniformType.UNIFORM_BUFFER)
         .withUniform("Fog", UniformType.UNIFORM_BUFFER)
         .withVertexShader("core/particle")
         .withFragmentShader("core/particle")
         .withSampler("Sampler0")
         .withSampler("Sampler2")
         .withVertexFormat(DefaultVertexFormat.PARTICLE, VertexFormat.Mode.QUADS)
         .withLocation(Skywyrms.id("pipeline/" + name))
         //#if MC >= 260100
         .withColorTargetState(depthOnly
            ? new com.mojang.blaze3d.pipeline.ColorTargetState(java.util.Optional.empty(), com.mojang.blaze3d.pipeline.ColorTargetState.WRITE_NONE)
            : new com.mojang.blaze3d.pipeline.ColorTargetState(blend))
         .withDepthStencilState(asGame ? like.getDepthStencilState() : new com.mojang.blaze3d.pipeline.DepthStencilState(com.mojang.blaze3d.platform.CompareOp.LESS_THAN_OR_EQUAL, depthOnly))
         //#else
         .withBlend(blend)
         .withColorWrite(!depthOnly)
         .withDepthWrite(depthOnly || asGame && like.isWriteDepth())
         //#endif
         .withCull(asGame && like.isCull())
         .build();
      //#endif
   }
   //#endif

   /**
    * The three layers, made together at the first particle: the plain ones (as the game's own translucent particles),
    * the glowing ones (colours add up) and the soft ones (translucent, without a depth of their own).
    *
    * The game keeps its particle layers in a hash map and draws them in the order the map gives them, and that follows
    * from an identity hash (of each layer's pipeline up to 26.1, of the layer itself from 26.2): by chance, one launch
    * to the next, one set of mods to the next. It shows: with the soft ones under the glow a fire burns white through
    * its own smoke (seen on Forge 1.21.11), with the glow under the plain ones the mist of the frost has a white core
    * all along (seen on Fabric 26.1). The order the dragons were approved in, and the one the versions before 1.21.9
    * have by themselves (the game's sheet, then FxGlow), is plain, glow, soft: first what has a depth of its own, then
    * the light, tested against that depth (a glow behind a puff of mist does not shine through it), then the soft
    * ones over all (smoke dims the fire it covers). So the layers are made again until the game's kind of map, of
    * every size, gives them in that order. The plain particles are in a layer of ours for this alone: the game's own
    * layer cannot be moved.
    * -Dskywyrms.autotest.softfirst=true asks for the order backwards (the test's proof that the order is what is seen).
    */
   private static void layers() {
      if (layersMade) {
         return;
      }

      layersMade = true;
      long started = System.nanoTime();

      try {
         //#if MC >= 260400
         boolean backwards = Boolean.getBoolean("skywyrms.autotest.softfirst");
         Layer[] made;
         int tries = 0;
         boolean ordered;

         do {
            made = new Layer[] {
               layer("glow", BlendFunction.LIGHTNING, false), layer("plain", BlendFunction.TRANSLUCENT, true), layer("soft", BlendFunction.TRANSLUCENT, false),
               layer("soft_depth", BlendFunction.TRANSLUCENT, false, true)
            };
            ordered = backwards ? inOrder(made[2], made[3], made[0], made[1]) : inOrder(made[1], made[0], made[2], made[3]);
         } while (!ordered && ++tries < 400000);
         //#else
         RenderPipeline glow = pipeline("glow_particle", BlendFunction.LIGHTNING, false);
         RenderPipeline plain = pipeline("plain_particle", BlendFunction.TRANSLUCENT, true);
         RenderPipeline soft = pipeline("soft_particle", BlendFunction.TRANSLUCENT, false);
         RenderPipeline depth = pipeline("soft_depth_particle", BlendFunction.TRANSLUCENT, false, true);
         boolean backwards = Boolean.getBoolean("skywyrms.autotest.softfirst");
         Layer[] made;
         int tries = 0;
         boolean ordered;

         do {
            //#if MC < 260200
            if (tries > 0) {      // the order hangs on the pipelines: new ones (from 26.2 on the layers: these stay)
               glow = pipeline("glow_particle", BlendFunction.LIGHTNING, false);
               plain = pipeline("plain_particle", BlendFunction.TRANSLUCENT, true);
               soft = pipeline("soft_particle", BlendFunction.TRANSLUCENT, false);
               depth = pipeline("soft_depth_particle", BlendFunction.TRANSLUCENT, false, true);
            }
            //#endif

            made = new Layer[] {layer(glow), layer(plain), layer(soft), layer(depth)};
            ordered = backwards ? inOrder(made[2], made[3], made[0], made[1]) : inOrder(made[1], made[0], made[2], made[3]);
         } while (!ordered && ++tries < 400000);
         FxIris.assign(glow, plain, soft, depth); // under a shader pack: drawn as its translucent particles
         //#endif

         glowLayer = made[0];
         plainLayer = made[1];
         softLayer = made[2];
         depthLayer = made[3];
         layerOrder = (!ordered ? "left to chance" : (backwards ? "soft, depth, glow, plain" : "plain, glow, soft, depth") + " at try " + (tries + 1))
            + " in " + (System.nanoTime() - started) / 1000000L + " ms";

         if (!ordered) {
            Skywyrms.LOGGER.warn("The order of the particle layers is left to chance");
         }
      } catch (Throwable t) {
         glowLayer = null;
         plainLayer = null;
         softLayer = null;
         depthLayer = null;
         layerOrder = "no layers of our own";
         Skywyrms.LOGGER.warn("Glowing and soft particles fall back to plain translucent: {}", t.toString());
      }
   }

   /** Does the game's map of layers, of every size, give these in this order? */
   private static boolean inOrder(Layer... layers) {
      //#if MC >= 260200
      // An IdentityHashMap of the layers themselves, made anew every frame. In such a map one key can push another out
      // of its place, so the game's own translucent layers are put in as well, once after ours and once before: the
      // two maps must come out the same (nobody pushed anybody), with ours in their order.
      Layer[] others = {Layer.TRANSLUCENT_TERRAIN, Layer.TRANSLUCENT_ITEMS, Layer.TRANSLUCENT};

      for (int expected : new int[] {21, 42, 85, 170, 341}) {      // tables of 32 (the game's), 64 ... 512 places
         java.util.IdentityHashMap<Layer, Boolean> ours = new java.util.IdentityHashMap<>(expected);
         java.util.IdentityHashMap<Layer, Boolean> theirs = new java.util.IdentityHashMap<>(expected);

         for (int i = layers.length - 1; i >= 0; i--) {
            ours.put(layers[i], true);
         }

         for (Layer other : others) {
            ours.put(other, false);
            theirs.put(other, false);
         }

         for (Layer layer : layers) {
            theirs.put(layer, true);
         }

         if (!new java.util.ArrayList<>(ours.keySet()).equals(new java.util.ArrayList<>(theirs.keySet()))) {
            return false;
         }

         int at = 0;
         for (Map.Entry<Layer, Boolean> entry : ours.entrySet()) {
            if (entry.getValue() && entry.getKey() != layers[at++]) {
               return false;
            }
         }
      }

      return true;
      //#else
      // A HashMap by the layer's hash, which holds the identity hash of its pipeline; up to 1024 buckets (768 layers).
      for (int size = 16; size <= 1024; size <<= 1) {
         java.util.HashMap<Layer, Boolean> map = new java.util.HashMap<>(size);

         for (int i = layers.length - 1; i >= 0; i--) {      // backwards: two in one bucket come out as they were put in - a "no"
            map.put(layers[i], true);
         }

         int at = 0;
         for (Layer layer : map.keySet()) {
            if (layer != layers[at++]) {
               return false;
            }
         }
      }

      return true;
      //#endif
   }

   //#endif

   /** out of the world: nothing of it is kept (ClientHooks) */
   public static void forget() {
      //#if MC < 12109
      FxGlow.forget();
      //#endif
   }

   /** the layers made now (as a world is entered - ClientHooks), not at the first particle: see layers() */
   public static void prepare() {
      //#if MC >= 12109
      layers();
      //#endif
   }

   /** For the game test: in what order the glow and the soft particles are drawn, and how that is made sure. */
   public static String layerOrder() {
      //#if MC >= 12109
      layers();
      return layerOrder;
      //#else
      return "plain, glow, soft, depth: the game's sheet, then FxGlow";
      //#endif
   }

   // ---------------------------------------------------------------- drawing
   //#if MC >= 12109
   private QuadParticleRenderState sink;

   private void quad(float x, float y, float z, Quaternionf rotation, float size, int colour, int light) {
      this.sink.add(
         this.getLayer(), x, y, z, rotation.x, rotation.y, rotation.z, rotation.w, size, this.getU0(), this.getU1(), this.getV0(), this.getV1(), colour, light
      );
      if (this.soft && !this.glow && depthLayer != null && depthOn()) {
         this.sink.add(
            depthLayer, x, y, z, rotation.x, rotation.y, rotation.z, rotation.w, size, this.getU0(), this.getU1(), this.getV0(), this.getV1(), depthColour(colour), light
         );
      }
   }

   /** the depth pass is drawn unless "improved transparency" is on (from 26.3: a layer of ours is then drawn as the game's translucent one) or a shader pack */
   private static boolean depthOn() {
      // (not under a shader pack either: the pack draws the layer with a program of its own, which may write colour)
      //#if MC >= 260300
      return !FxIris.shaders && !net.minecraft.client.Minecraft.getInstance().options.improvedTransparency().get();
      //#else
      return !FxIris.shaders;
      //#endif
   }

   public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
      this.sink = state;
      this.draw(camera, partialTick);
      this.sink = null;
   }

   static Vec3 eye(Camera camera) {
      return camera.position();
   }
   //#else
   private VertexConsumer sink;
   private final Vector3f corner = new Vector3f();

   /** the four corners the way the game from 1.21.9 lays them out for the same turn and size */
   private void quad(float x, float y, float z, Quaternionf rotation, float size, int colour, int light) {
      if (depthPass) {
         colour = depthColour(colour);
      }

      this.corner(x, y, z, rotation, size, 1.0F, -1.0F, this.getU1(), this.getV1(), colour, light);
      this.corner(x, y, z, rotation, size, 1.0F, 1.0F, this.getU1(), this.getV0(), colour, light);
      this.corner(x, y, z, rotation, size, -1.0F, 1.0F, this.getU0(), this.getV0(), colour, light);
      this.corner(x, y, z, rotation, size, -1.0F, -1.0F, this.getU0(), this.getV1(), colour, light);
   }

   private void corner(float x, float y, float z, Quaternionf rotation, float size, float cx, float cy, float u, float v, int colour, int light) {
      rotation.transform(this.corner.set(cx, cy, 0.0F)).mul(size).add(x, y, z);
      //#if MC >= 12100
      this.sink.addVertex(this.corner.x, this.corner.y, this.corner.z).setUv(u, v).setColor(colour >> 16 & 255, colour >> 8 & 255, colour & 255, colour >>> 24).setLight(light);
      //#else
      this.sink.vertex(this.corner.x, this.corner.y, this.corner.z).uv(u, v).color(colour >> 16 & 255, colour >> 8 & 255, colour & 255, colour >>> 24).uv2(light).endVertex();
      //#endif
   }

   public void render(VertexConsumer buffer, Camera camera, float partialTick) {
      // (2.0.9, GitHub #6: those FxGlow draws are NO_RENDER - but Iris on Fabric 1.20 - 1.20.6 has the game draw those
      // too, into a buffer nobody has begun: the game stopped at the first of them)
      if (!this.glowListed) {
         this.drawInto(buffer, camera, partialTick);
      }
   }

   /** FxGlow's: into its own buffer */
   void drawInto(VertexConsumer buffer, Camera camera, float partialTick) {
      this.sink = buffer;
      this.draw(camera, partialTick);
      this.sink = null;
   }

   static Vec3 eye(Camera camera) {
      return camera.getPosition();
   }
   //#endif

   //#if MC < 12100
   private final Quaternionf facing = new Quaternionf();
   //#endif

   /** the turn of a quad that faces the camera, the way the game has it from 1.21 (before, its camera looked along +z) */
   private Quaternionf facing(Camera camera) {
      //#if MC >= 12100
      return camera.rotation();
      //#else
      return this.facing.set(camera.rotation()).rotateY((float) Math.PI);
      //#endif
   }

   /** where the player's camera is */
   public static Vec3 eye() {
      //#if MC >= 260200
      return eye(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera());
      //#else
      return eye(net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera());
      //#endif
   }

   /** only the solid middle of the sprite is drawn (the glow's: white all over), for squares with sharp edges */
   private void drawAim(Camera camera, float partialTick) {
      Vec3 at = AimMark.at(partialTick);
      if (at == null) {
         return;
      }

      Vec3 to = at.subtract(eye(camera));
      if (to.lengthSqr() < 0.01) {
         return;
      }

      to = to.normalize();
      this.q.set(this.facing(camera));
      this.solid = true;
      int colour = AimMark.colour();
      int light = this.light(partialTick);
      for (int pass = 0; pass < 2; pass++) { // a dark edge first, so it is seen on snow and sky, then the mark itself
         float size = AIM_PIXEL * (pass == 0 ? 1.9F : 1.0F);
         int c = pass == 0 ? argb(1.0F, 0.05F, 0.05F, 0.06F) : argb(1.0F, (colour >> 16 & 255) / 255.0F, (colour >> 8 & 255) / 255.0F, (colour & 255) / 255.0F);
         float near = pass == 0 ? 1.0F : 0.995F;
         for (int[] square : AIM_SHAPE) {
            this.v.set(square[0] * 2.0F * AIM_PIXEL, square[1] * 2.0F * AIM_PIXEL, 0.0F);
            this.q.transform(this.v);
            this.quad(((float) to.x + this.v.x) * near, ((float) to.y + this.v.y) * near, ((float) to.z + this.v.z) * near, this.q, size * near, c, light);
         }
      }

      this.solid = false;
   }

   private boolean solid;

   protected float getU0() {
      return this.solid ? Mth.lerp(0.48F, super.getU0(), super.getU1()) : super.getU0();
   }

   protected float getU1() {
      return this.solid ? Mth.lerp(0.52F, super.getU0(), super.getU1()) : super.getU1();
   }

   protected float getV0() {
      return this.solid ? Mth.lerp(0.48F, super.getV0(), super.getV1()) : super.getV0();
   }

   protected float getV1() {
      return this.solid ? Mth.lerp(0.52F, super.getV0(), super.getV1()) : super.getV1();
   }

   private void draw(Camera camera, float partialTick) {
      if (this.mode == AIM) {
         this.drawAim(camera, partialTick);
         return;
      }

      if (this.delay > 0 || this.alpha <= 0.003F) {
         return;
      }

      Vec3 cam = eye(camera);
      float x = (float) (Mth.lerp(partialTick, this.xo, this.x) - cam.x());
      float y = (float) (Mth.lerp(partialTick, this.yo, this.y) - cam.y());
      float z = (float) (Mth.lerp(partialTick, this.zo, this.z) - cam.z());
      float size = this.getQuadSize(partialTick);
      int light = this.light(partialTick);
      int colour = argb(this.alpha, this.rCol, this.gCol, this.bCol);
      float roll = Mth.lerp(partialTick, this.oRoll, this.roll);
      switch (this.mode) {
         case FLAT:
            this.quad(x, y, z, this.q.rotationX(-HALF_PI).rotateZ(this.yaw + roll), size, colour, light);
            if (!this.glow) {
               this.quad(x, y, z, this.q.rotationX(HALF_PI).rotateZ(-this.yaw - roll), size, colour, light);
            }
            break;
         case STREAK: {
            this.v.set((float) this.xd, (float) this.yd, (float) this.zd);
            if (this.helix || this.path) {
               this.v.set((float) (this.x - this.xo), (float) (this.y - this.yo), (float) (this.z - this.zo));
            }

            this.facing(camera).transformInverse(this.v);
            float turn = this.v.x * this.v.x + this.v.y * this.v.y < 1.0E-8F ? 0.0F : (float) Math.atan2(-this.v.x, this.v.y);
            this.quad(x, y, z, this.q.set(this.facing(camera)).rotateZ(turn), size, colour, light);
            break;
         }
         case AXIS: {
            // a quad that runs along the axis and turns around it to face the camera
            float wx = -x, wy = -y, wz = -z;
            float cx = this.ay * wz - this.az * wy;
            float cy = this.az * wx - this.ax * wz;
            float cz = this.ax * wy - this.ay * wx;
            float len = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
            if (len < 1.0E-5F) {
               this.quad(x, y, z, this.q.set(this.facing(camera)), size, colour, light);
            } else {
               cx /= len;
               cy /= len;
               cz /= len;
               float nx = cy * this.az - cz * this.ay;
               float ny = cz * this.ax - cx * this.az;
               float nz = cx * this.ay - cy * this.ax;
               this.q.setFromNormalized(new Matrix3f(cx, cy, cz, this.ax, this.ay, this.az, nx, ny, nz));
               this.quad(x, y, z, this.q, size, colour, light);
            }
            break;
         }
         case CROSS:
            for (int i = 0; i < 4; i++) {
               this.quad(x, y + size, z, this.q.rotationY(this.yaw + i * HALF_PI), size, colour, light);
            }
            break;
         case CUBE: {
            float angle = (this.age + partialTick) * this.tumble + this.yaw;
            this.spinQ.rotationAxis(angle, this.ax, this.ay, this.az);
            this.v.set(this.offX, this.offY, this.offZ);
            this.spinQ.transform(this.v);
            float cx = x + this.v.x, cy = y + this.v.y, cz = z + this.v.z;
            for (int face = 0; face < 6; face++) {
               this.q.set(this.spinQ);
               switch (face) {
                  case 1 -> this.q.rotateY((float) Math.PI);
                  case 2 -> this.q.rotateY(HALF_PI);
                  case 3 -> this.q.rotateY(-HALF_PI);
                  case 4 -> this.q.rotateX(-HALF_PI);
                  case 5 -> this.q.rotateX(HALF_PI);
                  default -> {
                  }
               }

               this.v.set(0.0F, 0.0F, 1.0F);
               this.q.transform(this.v);
               float shade = this.bright ? 0.82F + 0.18F * Math.max(0.0F, this.v.dot(SUN)) : 0.55F + 0.45F * Math.max(0.0F, this.v.dot(SUN));
               int faceColour = argb(this.alpha, this.rCol * shade, this.gCol * shade, this.bCol * shade);
               this.quad(cx + this.v.x * size, cy + this.v.y * size, cz + this.v.z * size, this.q, size, faceColour, light);
            }
            break;
         }
         default:
            this.q.set(this.facing(camera));
            if (roll != 0.0F) {
               this.q.rotateZ(roll);
            }

            this.quad(x, y, z, this.q, size, colour, light);
      }
   }

   /** the position right now (for trails behind a thrown cluster) */
   public Vec3 pos() {
      return new Vec3(this.x, this.y, this.z);
   }

   /** "/particle skywyrms:fx_glow" and the like: a plain picture, mainly for testing the sprites */
   public static final class Provider implements ParticleProvider<SimpleParticleType> {
      private final ModParticles.Style style;

      public Provider(ModParticles.Style style) {
         this.style = style;
      }

      //#if MC < 12109
      public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
      //#else
      public Particle createParticle(
         SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, RandomSource random
      ) {
      //#endif
         return new FxParticle(level, x, y, z, this.style).vel(xSpeed, ySpeed, zSpeed).life(20).size(0.4F, 0.6F).alpha(1.0F, 0.0F, 0.6F).bright();
      }
   }
}
