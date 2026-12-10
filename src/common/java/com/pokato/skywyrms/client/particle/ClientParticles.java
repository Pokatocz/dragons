package com.pokato.skywyrms.client.particle;

import com.pokato.skywyrms.client.fx.FxEvent;
import com.pokato.skywyrms.client.fx.FxParticle;
import com.pokato.skywyrms.registry.ModParticles;
import java.util.function.Function;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public final class ClientParticles {
   private ClientParticles() {
   }

   public static void register(ClientParticles.Registrar registrar) {
      for (ModParticles.Style style : ModParticles.Style.values()) {
         if (style.fx == 1) {
            registrar.register(ModParticles.type(style), sprites -> {
               FxParticle.SPRITES.put(style, sprites);
               return new FxParticle.Provider(style);
            });
         } else if (style.fx == 2) {
            registrar.register(ModParticles.type(style), sprites -> new FxEvent.Provider(style));
         } else {
            registrar.register(ModParticles.type(style), sprites -> new BreathParticle.Provider(style, sprites));
         }
      }
   }

   @FunctionalInterface
   public interface Registrar {
      void register(SimpleParticleType type, Function<SpriteSet, ParticleProvider<SimpleParticleType>> factory);
   }
}
