package com.pokato.skywyrms.client.fx;

import com.pokato.skywyrms.registry.ModParticles;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.core.particles.SimpleParticleType;
//#if MC >= 12109
import net.minecraft.util.RandomSource;
//#endif
import net.minecraft.world.phys.Vec3;

/**
 * 2.0: an effect event. The server sends it as one invisible particle (its "speed" is the vector that belongs to the
 * event, for example from the mouth to where a boulder lands); here it runs for as long as the effect needs and lets
 * Fx build it tick by tick. No own network packet is needed that way.
 */
public class FxEvent extends NoRenderParticle {
   private final ModParticles.Style event;
   private final Vec3 at;
   private final Vec3 vector;

   protected FxEvent(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, ModParticles.Style event) {
      super(level, x, y, z);
      this.event = event;
      this.at = new Vec3(x, y, z);
      this.vector = new Vec3(vx, vy, vz);
      this.lifetime = Fx.duration(event, this.at, this.at.add(this.vector));
      Fx.event(event, level, this.random, this.at, this.vector, 0);
   }

   public void tick() {
      if (++this.age >= this.lifetime) {
         this.remove();
      } else {
         Fx.event(this.event, this.level, this.random, this.at, this.vector, this.age);
      }
   }

   public static final class Provider implements ParticleProvider<SimpleParticleType> {
      private final ModParticles.Style event;

      public Provider(ModParticles.Style event) {
         this.event = event;
      }

      //#if MC < 12109
      public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
      //#else
      public Particle createParticle(
         SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed, RandomSource random
      ) {
      //#endif
         return new FxEvent(level, x, y, z, xSpeed, ySpeed, zSpeed, this.event);
      }
   }
}
