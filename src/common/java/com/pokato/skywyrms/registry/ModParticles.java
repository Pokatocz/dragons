package com.pokato.skywyrms.registry;

import com.pokato.skywyrms.Skywyrms;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
//#if MC < 12111
import net.minecraft.resources.ResourceLocation;
//#else
import net.minecraft.resources.Identifier;
//#endif

public final class ModParticles {
   private static final Map<ModParticles.Style, SimpleParticleType> TYPES = new EnumMap<>(ModParticles.Style.class);

   private ModParticles() {
   }

   public static synchronized SimpleParticleType type(ModParticles.Style style) {
      SimpleParticleType type = TYPES.get(style);
      if (type == null) {
         type = new ModParticles.Type();
         TYPES.put(style, type);
      }

      return type;
   }

   public static SimpleParticleType ember() {
      return type(ModParticles.Style.EMBER);
   }

   public static SimpleParticleType frost() {
      return type(ModParticles.Style.FROST);
   }

   public static SimpleParticleType tide() {
      return type(ModParticles.Style.TIDE);
   }

   public static SimpleParticleType venom() {
      return type(ModParticles.Style.VENOM);
   }

   public static SimpleParticleType voidWisp() {
      return type(ModParticles.Style.VOID);
   }

   public static SimpleParticleType spark() {
      return type(ModParticles.Style.SPARK);
   }

   public static SimpleParticleType rock() {
      return type(ModParticles.Style.ROCK);
   }

   public static SimpleParticleType gust() {
      return type(ModParticles.Style.GUST);
   }

   public static SimpleParticleType dust() {
      return type(ModParticles.Style.DUST);
   }

   //#if MC < 12111
   public static void register(BiConsumer<ResourceLocation, ParticleType<?>> registrar) {
   //#else
   public static void register(BiConsumer<Identifier, ParticleType<?>> registrar) {
   //#endif
      for (ModParticles.Style style : ModParticles.Style.values()) {
         registrar.accept(Skywyrms.id(style.id), type(style));
      }
   }

   public static enum Style {
      EMBER("ember", 13, 8, 0.32F, 1.2F, 0.92F, -0.035F, true, true),
      FROST("frost", 16, 9, 0.34F, 1.25F, 0.92F, 0.01F, true, true),
      TIDE("tide", 13, 6, 0.36F, 0.92F, 0.95F, 0.3F, false, true),
      VENOM("venom", 14, 8, 0.3F, 0.65F, 0.93F, 0.25F, false, true),
      VOID("void_wisp", 16, 10, 0.32F, 0.85F, 0.9F, -0.01F, true, false),
      SPARK("spark", 3, 3, 0.45F, 0.6F, 0.8F, 0.0F, true, false),
      DUST("dust", 22, 14, 0.42F, 1.45F, 0.9F, -0.004F, false, true),
      ROCK("rock", 20, 10, 0.34F, 0.26F, 0.97F, 0.85F, false, true),
      GUST("gust", 12, 7, 0.36F, 1.55F, 0.93F, -0.012F, false, false),
      // 2.0: sprite sets of the reworked effects (client/fx) - the look is set by the code that spawns them
      FX_GLOW("fx_glow", 1),
      FX_FLAME("fx_flame", 1),
      FX_SMOKE("fx_smoke", 1),
      FX_SHARD("fx_shard", 1),
      FX_FLAKE("fx_flake", 1),
      FX_BOLT("fx_bolt", 1),
      FX_ARC("fx_arc", 1),
      FX_RING("fx_ring", 1),
      FX_WAVE("fx_wave", 1),
      FX_DROP("fx_drop", 1),
      FX_BUBBLE("fx_bubble", 1),
      FX_BLOB("fx_blob", 1),
      FX_WISP("fx_wisp", 1),
      FX_RIFT("fx_rift", 1),
      FX_STREAK("fx_streak", 1),
      FX_CURL("fx_curl", 1),
      FX_STONE("fx_stone", 1),
      FX_SLIME("fx_slime", 1),
      FX_SPIKE("fx_spike", 1),
      FX_CROWN("fx_crown", 1),
      FX_SCORCH("fx_scorch", 1),
      FX_FROSTMARK("fx_frostmark", 1),
      FX_PUDDLE("fx_puddle", 1),
      FX_CRACK("fx_crack", 1),
      // 2.0: effect events - the server sends one of these (position + a vector), the client builds the whole effect
      EV_FIRE_HIT("fx_fire_hit", 2),
      EV_FROST_HIT("fx_frost_hit", 2),
      EV_TIDE_HIT("fx_tide_hit", 2),
      EV_GALE_HIT("fx_gale_hit", 2),
      EV_BOLT_CAST("fx_bolt_cast", 2),
      EV_VENOM_CAST("fx_venom_cast", 2),
      EV_VOID_CAST("fx_void_cast", 2),
      EV_VOID_ARRIVE("fx_void_arrive", 2),
      EV_BOULDER_CAST("fx_boulder_cast", 2),
      EV_HIT("fx_hit", 2),
      EV_VENOM_POOL("fx_venom_pool", 2),
      EV_CHAIN("fx_chain", 2);

      public final String id;
      public final int life;
      public final int lifeVariation;
      public final float startSize;
      public final float endSize;
      public final float friction;
      public final float gravity;
      public final boolean glow;
      public final boolean physics;
      /** 0 = classic breath particle, 1 = sprite set for FxParticle, 2 = effect event */
      public final int fx;

      private Style(String id, int fx) {
         this.id = id;
         this.life = 10;
         this.lifeVariation = 0;
         this.startSize = 0.3F;
         this.endSize = 0.3F;
         this.friction = 0.95F;
         this.gravity = 0.0F;
         this.glow = false;
         this.physics = false;
         this.fx = fx;
      }

      private Style(String id, int life, int lifeVariation, float startSize, float endSize, float friction, float gravity, boolean glow, boolean physics) {
         this.id = id;
         this.life = life;
         this.lifeVariation = lifeVariation;
         this.startSize = startSize;
         this.endSize = endSize;
         this.friction = friction;
         this.gravity = gravity;
         this.glow = glow;
         this.physics = physics;
         this.fx = 0;
      }
   }

   private static final class Type extends SimpleParticleType {
      Type() {
         super(true);
      }
   }
}
