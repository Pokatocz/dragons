package com.pokato.skywyrms.client.fx;

import static com.pokato.skywyrms.client.fx.FxParticle.AXIS;
import static com.pokato.skywyrms.client.fx.FxParticle.CROSS;
import static com.pokato.skywyrms.client.fx.FxParticle.CUBE;
import static com.pokato.skywyrms.client.fx.FxParticle.FLAT;
import static com.pokato.skywyrms.client.fx.FxParticle.STREAK;
import static com.pokato.skywyrms.registry.ModParticles.Style.*;

import com.pokato.skywyrms.ability.DragonAbilities;
import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.entity.DragonKind;
import com.pokato.skywyrms.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
//#if MC >= 12102
import net.minecraft.server.level.ParticleStatus;
//#else
import net.minecraft.client.ParticleStatus;
//#endif
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 2.0: what every ability looks like. The breaths are built here every tick on the client; everything else starts from
 * an event particle the server sends (FxEvent): where it happened and one vector (usually "to there").
 * Each dragon has its own shapes: fire is tongues of flame and smoke, frost is mist, shards and ice spikes, lightning
 * is a branching bolt, venom and the boulder really fly, the void pulls in and bursts out, water is a tight jet with a
 * splash crown, the gale is a spiral.
 */
public final class Fx {
   /** the colour of an element and its white-hot core, in the order of DragonKind */
   private static final int[] ELEMENT = {0xFF8A1E, 0x9BE4FF, 0xFFF27A, 0x7BE03A, 0xB45CFF, 0x49B5FF, 0xB9B4AA, 0xF2F7FF};
   private static final int[] ELEMENT_HOT = {0xFFF3C0, 0xFFFFFF, 0xFFFFFF, 0xE8FFB0, 0xF0D8FF, 0xE8FBFF, 0xEDE9E0, 0xFFFFFF};
   private static final float TAU = (float) (Math.PI * 2.0);

   private Fx() {
   }

   // ---------------------------------------------------------------- helpers
   private static FxParticle p(ClientLevel level, ModParticles.Style sprite, Vec3 at) {
      return new FxParticle(level, at.x, at.y, at.z, sprite);
   }

   /**
    * 2.0.7: the one particle of AimMark. 2.0.8: among the plain particles, no longer the soft ones: these have no depth
    * and lie over each other by age, so the dragon's own fire covered the mark. The plain ones come first and write
    * their depth - and nothing in the world is nearer to the camera than the mark, so nothing is drawn over it.
    */
   static FxParticle aimMark(ClientLevel level, Vec3 at) {
      FxParticle mark = p(level, FX_GLOW, at).mode(FxParticle.AIM).life(1000000).size(1.0F, 1.0F).alpha(1.0F, 0.0F, 1.0F).bright();
      add(mark);
      return mark;
   }

   private static void add(FxParticle particle) {
      Minecraft.getInstance().particleEngine.add(particle);
   }

   /** how many of "base" to make with the player's particle setting (All / Decreased / Minimal) */
   private static int n(RandomSource r, double base) {
      ParticleStatus status = Minecraft.getInstance().options.particles().get();
      double value = base * (status == ParticleStatus.ALL ? 1.0 : (status == ParticleStatus.DECREASED ? 0.6 : 0.3));
      int whole = (int) value;
      return whole + (r.nextDouble() < value - whole ? 1 : 0);
   }

   private static boolean near(Vec3 at) {
      return FxParticle.eye().distanceToSqr(at) < 140.0 * 140.0;
   }

   private static Vec3 jet(Vec3 dir, RandomSource r, double spread, double speed) {
      return new Vec3(dir.x + r.nextGaussian() * spread, dir.y + r.nextGaussian() * spread, dir.z + r.nextGaussian() * spread).normalize().scale(speed);
   }

   private static Vec3 ball(RandomSource r) {
      double y = r.nextDouble() * 2.0 - 1.0;
      double a = r.nextDouble() * Math.PI * 2.0;
      double s = Math.sqrt(1.0 - y * y);
      return new Vec3(Math.cos(a) * s, y, Math.sin(a) * s);
   }

   private static Vec3 disc(RandomSource r, double min, double max) {
      double a = r.nextDouble() * Math.PI * 2.0;
      double d = min + r.nextDouble() * (max - min);
      return new Vec3(Math.cos(a) * d, 0.0, Math.sin(a) * d);
   }

   private static float f(RandomSource r, float min, float max) {
      return min + r.nextFloat() * (max - min);
   }

   /** the ground under a point (up to 5 blocks down), for rings and marks; null if there is none */
   private static Vec3 ground(ClientLevel level, Vec3 at) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

      for (int i = 0; i <= 5; i++) {
         pos.set(Math.floor(at.x), Math.floor(at.y + 0.2) - i, Math.floor(at.z));
         BlockState state = level.getBlockState(pos);
         if (!state.isAir()) {
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
               return new Vec3(at.x, pos.getY() + shape.max(Direction.Axis.Y) + 0.03, at.z);
            }
         }
      }

      return null;
   }

   /**
    * 2.0.6: is there anything at the end of a shot's flight - a block within a block of it, or a creature? A boulder
    * or a glob of venom that lands nowhere (the server found nothing: the void, the edge of the loaded world) just
    * flies out of sight; it does not burst in mid-air.
    */
   private static boolean struck(ClientLevel level, Vec3 at) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

      for (int dx = -1; dx <= 1; dx++) {
         for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
               pos.set(Math.floor(at.x) + dx, Math.floor(at.y) + dy, Math.floor(at.z) + dz);
               BlockState state = level.getBlockState(pos);
               if (!state.isAir() && !state.getCollisionShape(level, pos).isEmpty()) {
                  return true;
               }
            }
         }
      }

      return !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(2.5)).isEmpty();
   }

   private static Vec3 pathPoint(Vec3 a, Vec3 b, double arc, double t) {
      return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t + arc * 4.0 * t * (1.0 - t), a.z + (b.z - a.z) * t);
   }

   private static void ring(ClientLevel level, Vec3 at, float from, float to, int life, int delay, int start, int end, float alpha, boolean glow) {
      FxParticle ring = p(level, FX_RING, at).mode(FLAT).life(life).delay(delay).size(from, to).rgb(start, end).alpha(alpha, 0.0F, 0.3F);
      add(glow ? ring.glow() : ring.bright());
   }

   private static void flash(ClientLevel level, Vec3 at, float from, float to, int life, int start, int end, float alpha) {
      add(p(level, FX_GLOW, at).life(life).size(from, to).rgb(start, end).alpha(alpha, 0.0F, 0.0F).glow());
   }

   // ---------------------------------------------------------------- the breaths (every client tick while a dragon breathes)
   public static void breath(DragonEntity dragon) {
      if (!(dragon.level() instanceof ClientLevel level) || FxParticle.SPRITES.isEmpty()) {
         return;
      }

      Vec3 mouth = dragon.mouthPosition();
      if (!near(mouth)) {
         return;
      }

      RandomSource r = dragon.getRandom();
      Vec3 dir = DragonAbilities.breathDirection(dragon);
      Vec3 carry = new Vec3(dragon.getX() - dragon.xo, dragon.getY() - dragon.yo, dragon.getZ() - dragon.zo);
      switch (dragon.getKind().ability()) {
         case FIRE_BREATH -> fire(level, r, mouth, dir, carry);
         case FROST_BREATH -> frost(level, r, mouth, dir, carry);
         case TIDAL_JET -> tide(level, r, mouth, dir, carry);
         case GALE_BREATH -> gale(level, r, mouth, dir, carry);
         default -> {
         }
      }

      DragonKind blood = dragon.blood();
      if (blood != dragon.getKind()) {
         // a hybrid: sparks in the colour of its second element ride along
         for (int i = n(r, 3); i > 0; i--) {
            Vec3 v = jet(dir, r, 0.1, 1.2 + r.nextDouble() * 0.6).add(carry);
            add(
               p(level, FX_STREAK, mouth.add(v.scale(r.nextDouble())))
                  .vel(v)
                  .life(8 + r.nextInt(5))
                  .size(0.3F, 0.12F)
                  .rgb(ELEMENT_HOT[blood.ordinal()], ELEMENT[blood.ordinal()])
                  .alpha(0.95F, 0.0F, 0.5F)
                  .drag(0.94F)
                  .mode(STREAK)
                  .glow()
            );
         }
      }
   }

   // 2.0.3 (11 Dec: the breaths should be mightier): every breath half as dense again, wider, its puffs bigger, and
   // as long as it reaches - the breath hits 20 blocks out (DragonAbilities.BREATH_RANGE); the fire used to end at 10-15.
   private static void fire(ClientLevel level, RandomSource r, Vec3 m, Vec3 dir, Vec3 carry) {
      flash(level, m, 1.5F, 2.4F, 2, 0xFFE7A0, 0xFF9A24, 0.55F);

      for (int i = n(r, 3); i > 0; i--) {     // the white-hot core
         add(
            p(level, FX_GLOW, m)
               .vel(jet(dir, r, 0.03, 1.6 + r.nextDouble() * 0.6).add(carry))
               .life(8 + r.nextInt(4))
               .size(0.55F, 2.0F)
               .rgb(0xFFF2B0, 0xFFB030, 0xFF6A10)
               .alpha(0.6F, 0.0F, 0.35F)
               .drag(0.93F)
               .glow()
         );
      }

      // The flames have a body of their own. They used to be light only, added to what is behind them - and light added
      // to a bright sky is white on white: from the saddle, with the sky ahead, there was no fire, only its smoke.
      for (int i = n(r, 14); i > 0; i--) {    // tongues of flame, yellow to red
         Vec3 v = jet(dir, r, 0.13, 1.15 + r.nextDouble() * 0.9).add(carry);
         add(
            p(level, FX_FLAME, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(13 + r.nextInt(9))
               .size(f(r, 0.6F, 1.0F), f(r, 2.6F, 3.8F))
               .rgb(0xFFE070, 0xFF8A1C, 0xC02000)
               .alpha(0.7F, 0.08F, 0.45F)
               .drag(0.92F)
               .gravity(-0.25F)
               .mode(STREAK)
               .bright()
               .soft()
         );
      }

      // The far half of the jet rolls: puffs of fire that darken into smoke. They make the fire as wide as a dragon's
      // fire should be - and wider than the dragon's own head, which hides a thin jet from the one who rides it.
      for (int i = n(r, 4); i > 0; i--) {
         add(
            p(level, FX_SMOKE, m.add(jet(dir, r, 0.15, 3.5 + r.nextDouble() * 11.0)))
               .vel(jet(dir, r, 0.18, 0.5 + r.nextDouble() * 0.4).add(carry))
               .life(14 + r.nextInt(10))
               .size(f(r, 1.0F, 1.4F), f(r, 3.0F, 4.2F))
               .rgb(0xFFC040, 0xF05A12, 0x4A2218)
               .alpha(0.55F, 0.15F, 0.5F)
               .drag(0.93F)
               .gravity(-0.3F)
               .roll(r.nextFloat() * TAU)
               .spin(f(r, -0.05F, 0.05F))
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 4); i > 0; i--) {     // and their light, on top of that
         Vec3 v = jet(dir, r, 0.1, 1.15 + r.nextDouble() * 0.9).add(carry);
         add(
            p(level, FX_FLAME, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(12 + r.nextInt(7))
               .size(f(r, 0.6F, 1.0F), f(r, 2.3F, 3.3F))
               .rgb(0xFFD060, 0xFF7A14, 0xB81800)
               .alpha(0.4F, 0.08F, 0.45F)
               .drag(0.92F)
               .gravity(-0.25F)
               .mode(STREAK)
               .glow()
         );
      }

      for (int i = n(r, 5); i > 0; i--) {     // embers drifting up
         Vec3 at = m.add(dir.scale(1.0 + r.nextDouble() * 12.0));
         add(
            p(level, FX_GLOW, at)
               .vel(jet(dir, r, 0.35, 0.4 + r.nextDouble() * 0.5).add(carry))
               .life(18 + r.nextInt(16))
               .size(f(r, 0.07F, 0.13F), 0.02F)
               .rgb(0xFFE08A, 0xFF7A1A, 0xB02000)
               .alpha(1.0F, 0.0F, 0.6F)
               .drag(0.95F)
               .gravity(-0.3F)
               .glow()
         );
      }

      if (n(r, 0.7) > 0) {                    // dark smoke where the fire ends: thin, it veils the fire and does not hide it
         Vec3 at = m.add(jet(dir, r, 0.12, 13.0 + r.nextDouble() * 7.0)).add(0.0, 0.4, 0.0);
         // (a dragon that flies would be in its own smoke a second later, and its rider would see nothing: the faster it
         // goes, the sooner the smoke is gone)
         int life = (int)((30 + r.nextInt(14)) / (1.0 + 4.0 * carry.length()));
         add(
            p(level, FX_SMOKE, at)
               .vel(dir.x * 0.12, 0.08, dir.z * 0.12)
               .life(life)
               .size(1.4F, 4.2F)
               .rgb(0x46302A, 0x17120F) // (a warm dark: a neutral grey over yellow fire is olive green)
               .alpha(0.34F, 0.25F, 0.4F)
               .drag(0.96F)
               .roll(r.nextFloat() * TAU)
               .spin(f(r, -0.03F, 0.03F))
               .soft()
         );
      }
   }

   private static void frost(ClientLevel level, RandomSource r, Vec3 m, Vec3 dir, Vec3 carry) {
      flash(level, m, 1.3F, 2.1F, 2, 0xE8FBFF, 0x7FD4FF, 0.5F);

      for (int i = n(r, 3); i > 0; i--) {     // the cold light at the heart of it
         add(
            p(level, FX_GLOW, m)
               .vel(jet(dir, r, 0.04, 1.5 + r.nextDouble() * 0.7).add(carry))
               .life(9 + r.nextInt(5))
               .size(0.55F, 2.1F)
               .rgb(0xFFFFFF, 0xBFEFFF, 0x4FB8FF)
               .alpha(0.6F, 0.0F, 0.35F)
               .drag(0.93F)
               .glow()
         );
      }

      // The breath has a body of its own, as the fire has: a stream of freezing air, white at the mouth, ice blue further
      // out. Its mist used to be the game's kind of translucent particle, which has a depth of its own - each puff cut
      // its whole square out of the light and the mist behind it, and nothing could be seen through it.
      // The rule for all abilities since: what has soft edges and flies in or before mist, smoke or dust is soft() or
      // glow() - shards, water, drops, curls of wind. Left with a depth of its own it cuts its outline out of the mist
      // behind it (a dark rim around every shard). Plain are only the stone and slime cubes and what lies or stands on
      // the ground (marks, puddles, spikes, crowns).
      for (int i = n(r, 12); i > 0; i--) {
         Vec3 v = jet(dir, r, 0.09, 1.25 + r.nextDouble() * 0.85).add(carry);
         add(
            p(level, FX_SMOKE, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(12 + r.nextInt(8))
               .size(f(r, 0.45F, 0.65F), f(r, 2.0F, 2.9F))
               .rgb(0xFFFFFF, 0xC9F0FF, 0x7CCBF5)
               .alpha(0.7F, 0.08F, 0.45F)
               .drag(0.92F)
               .roll(r.nextFloat() * TAU)
               .spin(f(r, -0.06F, 0.06F))
               .bright()
               .soft()
         );
      }

      // mist rolls off its far half: thin, a veil over what is behind it (and the faster the dragon flies, the sooner
      // it is gone: it would be in its own mist a second later)
      for (int i = n(r, 4); i > 0; i--) {
         add(
            p(level, FX_SMOKE, m.add(jet(dir, r, 0.14, 3.5 + r.nextDouble() * 10.0)))
               .vel(jet(dir, r, 0.18, 0.45 + r.nextDouble() * 0.35).add(carry))
               .life(Math.max(5, (int) ((18 + r.nextInt(9)) / (1.0 + 4.0 * carry.length()))))
               .size(f(r, 1.1F, 1.5F), f(r, 3.2F, 4.4F))
               .rgb(0xEAF8FF, 0xA9DCF5)
               .alpha(0.36F, 0.2F, 0.4F)
               .drag(0.93F)
               .roll(r.nextFloat() * TAU)
               .spin(f(r, -0.04F, 0.04F))
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 11); i > 0; i--) {    // shards of ice shot along the breath
         Vec3 v = jet(dir, r, 0.1, 1.8 + r.nextDouble() * 0.8).add(carry);
         float size = f(r, 0.4F, 0.7F);
         add(
            p(level, FX_SHARD, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(9 + r.nextInt(6))
               .size(size, size * 0.8F)
               .rgb(0xFFFFFF, 0x9FE0FF)
               .alpha(1.0F, 0.0F, 0.7F)
               .drag(0.95F)
               .gravity(0.15F)
               .mode(STREAK)
               .frame(r)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 7); i > 0; i--) {     // glittering snow that hangs in the air
         Vec3 v = jet(dir, r, 0.25, 0.3 + r.nextDouble() * 0.4).add(carry);
         add(
            p(level, FX_FLAKE, m.add(dir.scale(r.nextDouble() * 14.0)).add(ball(r).scale(0.7)))
               .vel(v)
               .life(24 + r.nextInt(17))
               .size(f(r, 0.12F, 0.2F), 0.05F)
               .rgb(0xFFFFFF, 0xBDEBFF)
               .alpha(1.0F, 0.1F, 0.5F)
               .drag(0.93F)
               .gravity(0.12F)
               .spin(f(r, -0.2F, 0.2F))
               .frame(r)
               .glow()
         );
      }
   }

   private static void tide(ClientLevel level, RandomSource r, Vec3 m, Vec3 dir, Vec3 carry) {
      for (int i = n(r, 3); i > 0; i--) {     // a faint shine so the jet shows in the dark too
         add(p(level, FX_GLOW, m).vel(jet(dir, r, 0.02, 1.9 + r.nextDouble() * 0.3).add(carry)).life(10).size(0.7F, 1.3F).rgb(0x9FE0FF, 0x2F8FFF).alpha(0.3F, 0.0F, 0.4F).drag(0.97F).gravity(0.22F).glow());
      }

      for (int i = n(r, 16); i > 0; i--) {    // the body of the jet: a solid column of blue water
         Vec3 v = jet(dir, r, 0.03, 1.8 + r.nextDouble() * 0.45).add(carry);
         add(
            p(level, FX_GLOW, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(9 + r.nextInt(4))
               .size(0.75F, 1.35F)
               .rgb(0xC8F2FF, 0x2F9BFF, 0x1560D0)
               .alpha(0.9F, 0.0F, 0.55F)
               .drag(0.97F)
               .gravity(0.22F)
               .bright()
               .soft()
         );
      }

      flash(level, m, 1.0F, 1.6F, 2, 0xE8FAFF, 0x49B5FF, 0.4F);

      for (int i = n(r, 20); i > 0; i--) {    // fast drops flung along and off it
         Vec3 v = jet(dir, r, 0.065, 1.7 + r.nextDouble() * 0.7).add(carry);
         float size = f(r, 0.5F, 0.8F);
         add(
            p(level, FX_DROP, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(8 + r.nextInt(5))
               .size(size, size * 0.9F)
               .rgb(0xF2FDFF, 0x58BDFF, 0x2E86E0)
               .alpha(0.95F, 0.0F, 0.6F)
               .drag(0.97F)
               .gravity(0.25F)
               .mode(STREAK)
               .frame(r)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 4); i > 0; i--) {     // white water around it
         Vec3 v = jet(dir, r, 0.08, 1.3 + r.nextDouble() * 0.6).add(carry);
         add(
            p(level, FX_SMOKE, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(10 + r.nextInt(6))
               .size(0.45F, 1.6F)
               .rgb(0xFFFFFF, 0xA8E0FF)
               .alpha(0.5F, 0.1F, 0.3F)
               .drag(0.95F)
               .gravity(0.2F)
               .roll(r.nextFloat() * TAU)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 4); i > 0; i--) {     // foam winding around the jet
         add(
            p(level, FX_GLOW, m)
               .helix(m, dir, carry, 1.9F, 0.97F, 0.25F, 1.4F, r.nextFloat() * TAU, 0.7F)
               .life(11)
               .size(0.32F, 0.12F)
               .rgb(0xFFFFFF, 0xBFEFFF)
               .alpha(0.9F, 0.0F, 0.5F)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 1.3); i > 0; i--) {   // spray hanging along the jet
         add(
            p(level, FX_SMOKE, m.add(jet(dir, r, 0.06, 4.0 + r.nextDouble() * 14.0)))
               .vel(dir.x * 0.1, 0.02, dir.z * 0.1)
               .life(22)
               .size(1.4F, 3.6F)
               .rgb(0xDFF4FF, 0x9FD0F0)
               .alpha(0.2F, 0.2F, 0.4F)
               .roll(r.nextFloat() * TAU)
               .bright()
               .soft()
         );
      }
   }

   private static void gale(ClientLevel level, RandomSource r, Vec3 m, Vec3 dir, Vec3 carry) {
      flash(level, m, 1.0F, 1.6F, 2, 0xFFFFFF, 0xDDEEFF, 0.3F);

      for (int i = n(r, 7); i > 0; i--) {     // the whirl: curls of wind circling the stream and widening
         float omega = (r.nextBoolean() ? 1.0F : -1.0F) * f(r, 0.55F, 0.9F);
         add(
            p(level, FX_CURL, m)
               .helix(m, dir, carry, f(r, 1.5F, 1.95F), 0.95F, 0.3F, f(r, 2.2F, 3.4F), r.nextFloat() * TAU, omega)
               .life(15 + r.nextInt(6))
               .size(0.75F, 2.3F)
               .rgb(0xFFFFFF, 0xDDEEFF)
               .alpha(0.7F, 0.15F, 0.45F)
               .roll(r.nextFloat() * TAU)
               .spin(omega * 0.5F)
               .frame(r)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 14); i > 0; i--) {    // straight lines of speed
         Vec3 v = jet(dir, r, 0.1, 2.0 + r.nextDouble() * 0.8).add(carry);
         float size = f(r, 0.7F, 1.1F);
         add(
            p(level, FX_STREAK, m.add(v.scale(r.nextDouble() * 1.5)))
               .vel(v)
               .life(6 + r.nextInt(4))
               .size(size, size)
               .rgb(0xFFFFFF)
               .alpha(0.7F, 0.2F, 0.4F)
               .drag(0.96F)
               .mode(STREAK)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 4); i > 0; i--) {     // thin haze
         Vec3 v = jet(dir, r, 0.14, 1.25 + r.nextDouble() * 0.6).add(carry);
         add(
            p(level, FX_SMOKE, m.add(v.scale(r.nextDouble())))
               .vel(v)
               .life(16 + r.nextInt(8))
               .size(0.9F, 3.8F)
               .rgb(0xFFFFFF, 0xE6F0FA)
               .alpha(0.28F, 0.2F, 0.4F)
               .drag(0.93F)
               .roll(r.nextFloat() * TAU)
               .bright()
               .soft()
         );
      }
   }

   // ---------------------------------------------------------------- events from the server
   /** how long an event keeps running on the client (ticks) */
   public static int duration(ModParticles.Style event, Vec3 a, Vec3 b) {
      double distance = a.distanceTo(b);
      return switch (event) {
         case EV_BOLT_CAST -> 11;
         case EV_VENOM_CAST -> DragonAbilities.flightTicks(DragonKind.Ability.VENOM_SPIT, distance) + 1;
         case EV_BOULDER_CAST -> DragonAbilities.flightTicks(DragonKind.Ability.BOULDER, distance) + 1;
         default -> 1;
      };
   }

   /** a: where, v: the vector that came with the event (b = a + v), age: ticks since it arrived */
   public static void event(ModParticles.Style event, ClientLevel level, RandomSource r, Vec3 a, Vec3 v, int age) {
      if (FxParticle.SPRITES.isEmpty() || !near(a)) {
         return;
      }

      Vec3 b = a.add(v);
      switch (event) {
         case EV_FIRE_HIT -> fireHit(level, r, a, v.x > 0.5);
         case EV_FROST_HIT -> frostHit(level, r, a, v.x > 0.5);
         case EV_TIDE_HIT -> tideHit(level, r, a, v.x > 0.5);
         case EV_GALE_HIT -> galeHit(level, r, a, v.x > 0.5);
         case EV_BOLT_CAST -> boltCast(level, r, a, b, age);
         case EV_CHAIN -> {
            bolt(level, r, a, b, 0.28, 4, 0xFFFFFF, 0xFFF27A, false);
            flash(level, b, 0.8F, 1.6F, 3, 0xFFFFFF, 0xFFF27A, 0.7F);
         }
         case EV_VENOM_CAST -> venomCast(level, r, a, b, age);
         case EV_VENOM_POOL -> venomPool(level, r, a, v.x);
         case EV_BOULDER_CAST -> boulderCast(level, r, a, b, age);
         case EV_VOID_CAST -> voidCast(level, r, a, b);
         case EV_VOID_ARRIVE -> voidArrive(level, r, a);
         case EV_HIT -> hit(level, r, a, Math.max(0, Math.min(ELEMENT.length - 1, (int) Math.round(v.x))));
         default -> {
         }
      }
   }

   private static void fireHit(ClientLevel level, RandomSource r, Vec3 a, boolean ground) {
      if (ground) {
         float size = f(r, 0.9F, 1.5F);
         add(p(level, FX_SCORCH, a.add(0.0, 0.02 + r.nextDouble() * 0.02, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(110 + r.nextInt(60)).size(size, size).alpha(0.9F, 0.02F, 0.55F).frame(r));
      }

      flash(level, a.add(0.0, 0.4, 0.0), 1.4F, 2.3F, 4, 0xFFD27A, 0xFF7A1A, 0.5F);

      for (int i = n(r, 5); i > 0; i--) {
         FxParticle flame = p(level, FX_FLAME, a.add(disc(r, 0.0, 0.6)).add(0.0, 0.2, 0.0))
            .vel(r.nextGaussian() * 0.03, 0.12 + r.nextDouble() * 0.12, r.nextGaussian() * 0.03)
            .life(10 + r.nextInt(9))
            .size(0.35F, f(r, 0.7F, 1.1F))
            .rgb(0xFFF6C0, 0xFF9A24, 0xC4200A)
            .alpha(0.85F, 0.1F, 0.4F)
            .mode(STREAK);
         add(i % 3 == 0 ? flame.glow() : flame.bright().soft()); // (a body of their own, as the breath: light alone is lost on a bright ground)
      }

      for (int i = n(r, 4); i > 0; i--) {
         Vec3 v = ball(r).scale(0.15);
         add(
            p(level, FX_GLOW, a.add(0.0, 0.3, 0.0))
               .vel(v.x, Math.abs(v.y) + 0.2 + r.nextDouble() * 0.2, v.z)
               .life(16 + r.nextInt(15))
               .size(0.09F, 0.02F)
               .rgb(0xFFE08A, 0xFF6A1A)
               .gravity(0.35F)
               .drag(0.96F)
               .glow()
         );
      }

      if (n(r, 0.7) > 0) {
         add(p(level, FX_SMOKE, a.add(0.0, 1.0, 0.0)).vel(0.0, 0.08, 0.0).life(30 + r.nextInt(15)).size(0.8F, 2.4F).rgb(0x46302A, 0x17120F).alpha(0.36F, 0.25F, 0.4F).roll(r.nextFloat() * TAU).soft());
      }
   }

   private static void frostHit(ClientLevel level, RandomSource r, Vec3 a, boolean ground) {
      if (ground) {
         float size = f(r, 0.9F, 1.5F);
         add(p(level, FX_FROSTMARK, a.add(0.0, 0.02 + r.nextDouble() * 0.02, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(120 + r.nextInt(60)).size(size * 0.4F, size).alpha(0.9F, 0.02F, 0.6F).frame(r).bright());

         for (int i = n(r, 2); i > 0; i--) {  // ice spikes shoot out of the ground
            add(
               p(level, FX_SPIKE, a.add(disc(r, 0.0, 0.8)))
                  .mode(CROSS)
                  .yaw(r.nextFloat() * TAU)
                  .life(50 + r.nextInt(35))
                  .size(0.08F, f(r, 0.3F, 0.65F))
                  .alpha(0.95F, 0.0F, 0.8F)
                  .frame(r)
                  .bright()
            );
         }
      }

      for (int i = n(r, 5); i > 0; i--) {
         Vec3 v = ball(r).scale(0.12);
         add(
            p(level, FX_FLAKE, a.add(0.0, 0.3, 0.0))
               .vel(v.x, Math.abs(v.y) + 0.05, v.z)
               .life(18 + r.nextInt(14))
               .size(f(r, 0.12F, 0.2F), 0.04F)
               .rgb(0xFFFFFF, 0xBDEBFF)
               .gravity(0.1F)
               .drag(0.93F)
               .spin(f(r, -0.2F, 0.2F))
               .frame(r)
               .glow()
         );
      }

      add(p(level, FX_SMOKE, a.add(0.0, 0.4, 0.0)).vel(0.0, 0.03, 0.0).life(18 + r.nextInt(8)).size(0.6F, 2.0F).rgb(0xF4FDFF, 0x9FDCFF).alpha(0.3F, 0.15F, 0.4F).roll(r.nextFloat() * TAU).bright().soft());
   }

   private static void tideHit(ClientLevel level, RandomSource r, Vec3 a, boolean ground) {
      if (ground) {
         float crown = f(r, 0.5F, 0.85F);
         add(p(level, FX_CROWN, a).mode(CROSS).yaw(r.nextFloat() * TAU).life(8 + r.nextInt(3)).size(crown, crown).rgb(0xFFFFFF, 0x9FDCFF).alpha(0.85F, 0.0F, 0.6F).bright());
         add(p(level, FX_PUDDLE, a.add(0.0, 0.02 + r.nextDouble() * 0.02, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(70 + r.nextInt(35)).size(0.6F, f(r, 1.0F, 1.4F)).rgb(0x7CC8F8, 0x4A9AE0).alpha(0.5F, 0.05F, 0.6F).bright());
         ring(level, a.add(0.0, 0.05, 0.0), 0.15F, 1.1F, 9, 0, 0xFFFFFF, 0xBFEFFF, 0.7F, false);
         ring(level, a.add(0.0, 0.05, 0.0), 0.15F, 0.9F, 9, 4, 0xFFFFFF, 0xBFEFFF, 0.5F, false);
      }

      for (int i = n(r, 8); i > 0; i--) {
         Vec3 out = disc(r, 0.12, 0.3);
         float size = f(r, 0.16F, 0.26F);
         add(
            p(level, FX_DROP, a.add(0.0, 0.2, 0.0))
               .vel(out.x, 0.25 + r.nextDouble() * 0.3, out.z)
               .life(10 + r.nextInt(7))
               .size(size, size * 0.7F)
               .rgb(0xF2FDFF, 0x58BDFF)
               .gravity(1.0F)
               .drag(0.98F)
               .mode(STREAK)
               .frame(r)
               .bright()
               .soft()
         );
      }

      add(p(level, FX_SMOKE, a.add(0.0, 0.5, 0.0)).vel(0.0, 0.03, 0.0).life(14).size(0.5F, 1.7F).rgb(0xFFFFFF, 0xBFE4FF).alpha(0.3F, 0.15F, 0.4F).roll(r.nextFloat() * TAU).bright().soft());
   }

   private static void galeHit(ClientLevel level, RandomSource r, Vec3 a, boolean ground) {
      if (ground) {
         add(p(level, FX_WAVE, a.add(0.0, 0.05, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(10).size(0.4F, 2.0F).rgb(0xEFEADB, 0xD8D2C0).alpha(0.5F, 0.0F, 0.3F));
      }

      for (int i = n(r, 3); i > 0; i--) {
         Vec3 out = disc(r, 0.05, 0.14);
         add(p(level, FX_SMOKE, a.add(0.0, 0.3, 0.0)).vel(out.x, 0.03, out.z).life(16 + r.nextInt(9)).size(0.5F, 1.6F).rgb(0xE6E0D0, 0xC8C0AE).alpha(0.34F, 0.1F, 0.4F).drag(0.93F).roll(r.nextFloat() * TAU).soft());
      }

      for (int i = n(r, 2); i > 0; i--) {
         add(p(level, FX_CURL, a.add(ball(r).scale(0.6)).add(0.0, 0.6, 0.0)).life(10).size(0.4F, 1.0F).alpha(0.6F, 0.2F, 0.4F).roll(r.nextFloat() * TAU).spin(f(r, 0.3F, 0.5F)).frame(r).bright().soft());
      }
   }

   /** A jagged bolt from a to b, made of pieces that each run along their own stretch of it. */
   private static void bolt(ClientLevel level, RandomSource r, Vec3 a, Vec3 b, double jag, int life, int core, int edge, boolean branches) {
      Vec3 delta = b.subtract(a);
      double length = delta.length();
      if (length < 0.3) {
         return;
      }

      Vec3 dir = delta.scale(1.0 / length);
      Vec3 side = dir.cross(Math.abs(dir.y) > 0.95 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0)).normalize();
      Vec3 up = dir.cross(side);
      int pieces = Math.max(3, Math.min(40, (int) (length / 1.7)));
      Vec3[] points = new Vec3[pieces + 1];
      double wanderS = 0.0, wanderU = 0.0;

      for (int i = 0; i <= pieces; i++) {
         double t = (double) i / pieces;
         double pinned = Math.sqrt(Math.sin(t * Math.PI));
         wanderS = wanderS * 0.6 + r.nextGaussian() * jag;
         wanderU = wanderU * 0.6 + r.nextGaussian() * jag;
         points[i] = a.add(delta.scale(t)).add(side.scale(wanderS * pinned)).add(up.scale(wanderU * pinned));
      }

      for (int i = 0; i < pieces; i++) {
         piece(level, r, points[i], points[i + 1], life, core, edge, 1.0F);
         add(p(level, FX_GLOW, points[i]).life(life).size(0.55F, 0.3F).rgb(edge).alpha(0.4F, 0.0F, 0.2F).glow());
      }

      if (branches) {
         for (int k = Math.max(2, Math.min(7, (int) (length / 4.0))); k > 0; k--) {
            Vec3 from = points[1 + r.nextInt(pieces - 1)];
            Vec3 go = dir.scale(0.6).add(side.scale(r.nextGaussian())).add(up.scale(r.nextGaussian())).normalize();

            for (int s = 2 + r.nextInt(3); s > 0; s--) {
               Vec3 to = from.add(go.scale(0.7 + r.nextDouble() * 0.5)).add(ball(r).scale(0.25));
               piece(level, r, from, to, Math.max(2, life - 1), core, edge, 0.75F);
               from = to;
            }
         }
      }
   }

   private static void piece(ClientLevel level, RandomSource r, Vec3 from, Vec3 to, int life, int core, int edge, float alpha) {
      Vec3 d = to.subtract(from);
      float half = (float) (d.length() * 0.54);
      add(p(level, FX_BOLT, from.add(d.scale(0.5))).mode(AXIS).axis(d.x, d.y, d.z).life(life).size(half, half).rgb(core, edge).alpha(alpha, 0.0F, 0.35F).frame(r).glow());
      add(p(level, FX_BOLT, from.add(d.scale(0.5))).mode(AXIS).axis(d.x, d.y, d.z).life(life).size(half * 1.7F, half * 1.7F).rgb(edge).alpha(alpha * 0.4F, 0.0F, 0.2F).frame(r).glow());
   }

   // 2.0.3 (11 Dec: "the shots are weak" - little was seen to leave the mouth): what a dragon shoots now starts
   // with a burst at its mouth, and the shot itself is bigger and leaves a trail.
   private static void boltCast(ClientLevel level, RandomSource r, Vec3 a, Vec3 b, int age) {
      if (age == 0 || age == 2 || age == 4 || age == 7) {  // the bolt flickers: drawn again three times, each on a new path
         bolt(level, r, a, b, age == 0 ? 0.42 : 0.3, age == 0 ? 5 : 3, 0xFFFFFF, age == 0 ? 0xFFF27A : 0xBFE0FF, age == 0);
      }

      if (age < 10) {                          // the jaws crackle with what is left of it, less and less
         for (int i = n(r, 5.0 - age * 0.4); i > 0; i--) {
            float size = f(r, 0.6F, 1.1F);
            add(p(level, FX_ARC, a.add(ball(r).scale(0.3 + r.nextDouble() * 0.5))).life(3 + r.nextInt(3)).size(size, size).rgb(0xFFFFFF, 0xFFF27A).alpha(1.0F, 0.0F, 0.4F).roll(r.nextFloat() * TAU).frame(r).glow());
         }
      }

      if (age != 0) {
         return;
      }

      flash(level, a, 2.4F, 4.5F, 4, 0xFFFFFF, 0xFFF27A, 0.9F);
      add(p(level, FX_GLOW, a).life(12).size(1.6F, 0.5F).rgb(0xFFFFFF, 0xFFF27A).alpha(0.7F, 0.0F, 0.6F).glow());
      Vec3 dir = b.subtract(a).normalize();

      for (int i = n(r, 18); i > 0; i--) {    // sparks spat out of the mouth along the bolt
         Vec3 v = jet(dir, r, 0.3, 0.5 + r.nextDouble() * 0.8);
         add(p(level, FX_STREAK, a).vel(v).life(6 + r.nextInt(5)).size(f(r, 0.3F, 0.5F), 0.1F).rgb(0xFFFFFF, 0xFFF27A).drag(0.9F).mode(STREAK).glow());
      }
      flash(level, b, 4.0F, 7.5F, 4, 0xFFFFFF, 0xBFE0FF, 0.95F);
      Vec3 floor = ground(level, b);
      Vec3 at = floor != null ? floor : b;
      ring(level, at.add(0.0, 0.04, 0.0), 0.4F, 5.5F, 9, 0, 0xFFFFFF, 0xFFF27A, 0.9F, true);
      ring(level, at.add(0.0, 0.05, 0.0), 0.3F, 3.5F, 7, 3, 0xFFFFFF, 0xBFE0FF, 0.7F, true);
      if (floor != null) {
         float size = f(r, 1.4F, 1.9F);
         add(p(level, FX_SCORCH, floor).mode(FLAT).yaw(r.nextFloat() * TAU).life(150).size(size, size).alpha(0.9F, 0.02F, 0.6F).frame(r));
      }

      for (int i = n(r, 12); i > 0; i--) {    // arcs crawling over the ground
         Vec3 out = disc(r, 0.5, 1.6);
         float size = f(r, 0.4F, 0.8F);
         add(
            p(level, FX_ARC, at.add(out).add(0.0, 0.15 + r.nextDouble() * 0.4, 0.0))
               .vel(out.x * 0.15, 0.0, out.z * 0.15)
               .life(4 + r.nextInt(4))
               .delay(r.nextInt(7))
               .size(size, size)
               .rgb(0xFFFFFF, 0xFFF27A)
               .alpha(1.0F, 0.0F, 0.4F)
               .roll(r.nextFloat() * TAU)
               .frame(r)
               .glow()
         );
      }

      for (int i = n(r, 30); i > 0; i--) {    // a shower of sparks
         Vec3 v = ball(r).scale(0.3 + r.nextDouble() * 0.6);
         add(
            p(level, FX_STREAK, b)
               .vel(v.x, Math.abs(v.y) * 0.9 + 0.1, v.z)
               .life(10 + r.nextInt(13))
               .size(f(r, 0.25F, 0.4F), 0.1F)
               .rgb(0xFFFFFF, 0xFFF27A, 0xFF9A1E)
               .gravity(0.9F)
               .drag(0.96F)
               .mode(STREAK)
               .glow()
         );
      }

      for (int i = n(r, 4); i > 0; i--) {     // (smoke, dust and gas are soft everywhere: a veil, never a wall - see frost())
         add(p(level, FX_SMOKE, at.add(disc(r, 0.0, 0.8)).add(0.0, 0.5, 0.0)).vel(0.0, 0.06 + r.nextDouble() * 0.05, 0.0).life(30 + r.nextInt(20)).size(0.8F, 2.6F).rgb(0x6A6A70, 0x2A2A30).alpha(0.34F, 0.15F, 0.4F).roll(r.nextFloat() * TAU).soft());
      }
   }

   private static void venomCast(ClientLevel level, RandomSource r, Vec3 a, Vec3 b, int age) {
      double distance = a.distanceTo(b);
      int flight = DragonAbilities.flightTicks(DragonKind.Ability.VENOM_SPIT, distance);
      double arc = 0.06 * distance + 0.25;
      if (age == 0) {
         Vec3 spin = ball(r);
         float[] sizes = {0.38F, 0.28F, 0.24F, 0.2F, 0.17F};

         for (int i = 0; i < sizes.length; i++) {  // the glob: a few jelly cubes tumbling together
            Vec3 off = i == 0 ? Vec3.ZERO : ball(r).scale(0.32);
            add(p(level, FX_SLIME, a).mode(CUBE).path(a, b, arc).life(flight).size(sizes[i], sizes[i]).alpha(0.92F, 0.0F, 1.0F).axis(spin.x, spin.y, spin.z).tumble(0.45F).offset(off.x, off.y, off.z).bright());
         }

         // and the poison's own light around it, all the way
         add(p(level, FX_GLOW, a).path(a, b, arc).life(flight).size(1.2F, 1.0F).rgb(0xD8FF8A, 0x6FE03A).alpha(0.55F, 0.0F, 0.15F).glow());
         flash(level, a, 1.4F, 2.6F, 3, 0xE8FFB0, 0x6FE03A, 0.75F);
         Vec3 dir = b.subtract(a).normalize();

         for (int i = n(r, 18); i > 0; i--) {     // it is spat: a spray of venom out of the mouth
            add(p(level, FX_DROP, a).vel(jet(dir, r, 0.22, 0.4 + r.nextDouble() * 0.5)).life(9 + r.nextInt(6)).size(f(r, 0.18F, 0.3F), 0.1F).rgb(0xD8FF8A, 0x5FCB2A).gravity(0.7F).mode(STREAK).frame(r).bright().soft());
         }

         for (int i = n(r, 4); i > 0; i--) {      // and a puff of its gas
            add(p(level, FX_SMOKE, a.add(dir.scale(r.nextDouble() * 0.8))).vel(jet(dir, r, 0.3, 0.08 + r.nextDouble() * 0.1)).life(16 + r.nextInt(10)).size(0.6F, 2.2F).rgb(0xC8FF7A, 0x4E9F1F).alpha(0.42F, 0.1F, 0.5F).roll(r.nextFloat() * TAU).soft());
         }
      } else if (age < flight) {
         Vec3 at = pathPoint(a, b, arc, (double) age / flight);

         for (int i = n(r, 3); i > 0; i--) {       // it drips on the way
            add(p(level, FX_DROP, at.add(ball(r).scale(0.22))).vel(r.nextGaussian() * 0.03, -0.05, r.nextGaussian() * 0.03).life(9 + r.nextInt(5)).size(0.22F, 0.1F).rgb(0xD8FF8A, 0x5FCB2A).gravity(0.6F).mode(STREAK).frame(r).bright().soft());
         }

         add(p(level, FX_GLOW, at).life(7).size(0.8F, 0.2F).rgb(0xC8FF7A, 0x5FCB2A).alpha(0.55F, 0.0F, 0.0F).glow());
         add(p(level, FX_SMOKE, at).vel(ball(r).scale(0.02)).life(12 + r.nextInt(6)).size(0.5F, 1.3F).rgb(0xC8FF7A, 0x4E9F1F).alpha(0.3F, 0.1F, 0.5F).roll(r.nextFloat() * TAU).soft());
      } else if (age == flight && struck(level, b)) {
         venomSplash(level, r, b);
      }
   }

   private static void venomSplash(ClientLevel level, RandomSource r, Vec3 b) {
      Vec3 floor = ground(level, b);
      Vec3 at = floor != null ? floor : b;
      flash(level, b, 2.0F, 3.6F, 4, 0xE8FFB0, 0x6FE03A, 0.7F);
      ring(level, at.add(0.0, 0.05, 0.0), 0.3F, 5.0F, 10, 0, 0xD8FF8A, 0x5FCB2A, 0.85F, true);
      ring(level, at.add(0.0, 0.06, 0.0), 0.3F, 3.0F, 8, 3, 0xE8FFB0, 0x7BE03A, 0.6F, true);
      if (floor != null) {
         add(p(level, FX_PUDDLE, floor.add(0.0, 0.02, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(150).size(0.8F, 3.4F).rgb(0x9BEE5A, 0x4FAF22).alpha(0.75F, 0.03F, 0.75F).bright());

         for (int i = 0; i < 3; i++) {             // the splash stands up for a moment like a crown
            float crown = f(r, 0.7F, 1.2F);
            add(p(level, FX_CROWN, floor.add(disc(r, 0.0, 0.9))).mode(CROSS).yaw(r.nextFloat() * TAU).life(9 + r.nextInt(4)).size(crown, crown).rgb(0xE8FFB0, 0x6FD030).alpha(0.9F, 0.0F, 0.6F).bright());
         }
      }

      for (int i = n(r, 44); i > 0; i--) {
         Vec3 out = disc(r, 0.12, 0.5);
         float size = f(r, 0.2F, 0.34F);
         add(
            p(level, FX_DROP, at.add(0.0, 0.25, 0.0))
               .vel(out.x, 0.25 + r.nextDouble() * 0.45, out.z)
               .life(12 + r.nextInt(11))
               .size(size, 0.12F)
               .rgb(0xE8FFB0, 0x7BE03A, 0x3F9A1C)
               .gravity(1.0F)
               .drag(0.98F)
               .mode(STREAK)
               .frame(r)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 8); i > 0; i--) {
         Vec3 out = disc(r, 0.08, 0.3);
         float size = f(r, 0.2F, 0.35F);
         add(
            p(level, FX_BLOB, at.add(0.0, 0.3, 0.0))
               .vel(out.x, 0.2 + r.nextDouble() * 0.35, out.z)
               .life(14 + r.nextInt(11))
               .size(size, size * 0.8F)
               .rgb(0xB8F060, 0x4FAF22)
               .alpha(0.95F, 0.0F, 0.7F)
               .gravity(0.9F)
               .drag(0.98F)
               .spin(f(r, -0.3F, 0.3F))
               .frame(r)
               .bright()
               .soft()
         );
      }

      for (int i = n(r, 7); i > 0; i--) {     // the poison cloud that stays
         add(
            p(level, FX_SMOKE, at.add(disc(r, 0.0, 1.7)).add(0.0, 0.4, 0.0))
               .vel(r.nextGaussian() * 0.015, 0.02 + r.nextDouble() * 0.03, r.nextGaussian() * 0.015)
               .life(50 + r.nextInt(26))
               .size(1.0F, 3.0F)
               .rgb(0xC8FF7A, 0x4E9F1F)
               .alpha(0.34F, 0.15F, 0.5F)
               .roll(r.nextFloat() * TAU)
               .spin(f(r, -0.02F, 0.02F))
               .soft()
         );
      }
   }

   /** the pool of venom while it lies there: bubbles rise and burst, now and then a wisp of gas */
   private static void venomPool(ClientLevel level, RandomSource r, Vec3 a, double radius) {
      for (int i = n(r, Math.max(2.0, radius * 1.2)); i > 0; i--) {
         add(
            p(level, FX_BUBBLE, a.add(disc(r, 0.0, radius * 0.85)).add(0.0, 0.1, 0.0))
               .vel(0.0, 0.015 + r.nextDouble() * 0.02, 0.0)
               .life(9 + r.nextInt(6))
               .delay(r.nextInt(4))
               .size(0.08F, f(r, 0.16F, 0.26F))
               .rgb(0xD8FF9A, 0x8DE84A)
               .alpha(0.9F, 0.0F, 0.85F)
               .bright()
               .soft()
         );
      }

      if (n(r, 0.8) > 0) {
         add(p(level, FX_SMOKE, a.add(disc(r, 0.0, radius * 0.7)).add(0.0, 0.3, 0.0)).vel(0.0, 0.03, 0.0).life(30 + r.nextInt(16)).size(0.6F, 1.8F).rgb(0xB8F070, 0x4E8F1F).alpha(0.28F, 0.2F, 0.5F).roll(r.nextFloat() * TAU).soft());
      }

      if (r.nextInt(3) == 0) {
         add(p(level, FX_GLOW, a.add(disc(r, 0.0, radius * 0.6)).add(0.0, 0.15, 0.0)).life(12).size(0.8F, 1.4F).rgb(0x9BEE5A, 0x4FAF22).alpha(0.18F, 0.3F, 0.5F).glow());
      }
   }

   private static void boulderCast(ClientLevel level, RandomSource r, Vec3 a, Vec3 b, int age) {
      double distance = a.distanceTo(b);
      int flight = DragonAbilities.flightTicks(DragonKind.Ability.BOULDER, distance);
      double arc = 0.1 * distance + 0.8;
      if (age == 0) {
         Vec3 spin = ball(r);
         float[] sizes = {0.67F, 0.48F, 0.42F, 0.35F, 0.32F, 0.26F};
         double[][] offsets = {{0.0, 0.0, 0.0}, {0.58, 0.16, 0.08}, {-0.48, 0.26, -0.16}, {0.08, -0.5, 0.32}, {-0.16, 0.38, 0.48}, {0.32, 0.32, -0.5}};

         for (int i = 0; i < sizes.length; i++) {  // one rock out of six stone cubes, turning as a whole
            add(p(level, FX_STONE, a).mode(CUBE).path(a, b, arc).life(flight).size(sizes[i], sizes[i]).alpha(1.0F, 0.0F, 1.0F).axis(spin.x, spin.y, spin.z).tumble(0.35F).offset(offsets[i][0], offsets[i][1], offsets[i][2]).frame(r));
         }

         Vec3 dir = b.subtract(a).normalize();
         flash(level, a, 1.2F, 2.2F, 3, 0xFFF4DC, 0xE8C890, 0.35F);

         for (int i = n(r, 9); i > 0; i--) {      // the dust it is hurled out with
            add(p(level, FX_SMOKE, a.add(ball(r).scale(0.5))).vel(jet(dir, r, 0.4, 0.12 + r.nextDouble() * 0.22)).life(16 + r.nextInt(10)).size(0.8F, 2.6F).rgb(0xCFC6B4, 0x9A927F).alpha(0.45F, 0.1F, 0.3F).drag(0.9F).roll(r.nextFloat() * TAU).soft());
         }

         for (int i = n(r, 16); i > 0; i--) {
            Vec3 v = jet(dir, r, 0.4, 0.25 + r.nextDouble() * 0.35);
            level.addParticle(ModParticles.rock(), a.x, a.y, a.z, v.x, v.y, v.z);
         }

         for (int i = n(r, 6); i > 0; i--) {      // chips of stone that fly ahead, fall and stay lying
            Vec3 v = jet(dir, r, 0.3, 0.35 + r.nextDouble() * 0.3);
            Vec3 tumble = ball(r);
            float size = f(r, 0.08F, 0.16F);
            add(p(level, FX_STONE, a).mode(CUBE).vel(v).life(30 + r.nextInt(20)).size(size, size).alpha(1.0F, 0.0F, 0.85F).gravity(1.0F).drag(0.98F).physics().axis(tumble.x, tumble.y, tumble.z).tumble(f(r, 0.25F, 0.55F)).frame(r));
         }
      } else if (age < flight) {
         Vec3 at = pathPoint(a, b, arc, (double) age / flight);

         for (int i = n(r, 3); i > 0; i--) {       // a trail of dust
            add(p(level, FX_SMOKE, at.add(ball(r).scale(0.45))).vel(ball(r).scale(0.02)).life(16 + r.nextInt(8)).size(0.7F, 2.1F).rgb(0xCFC6B4, 0x9A927F).alpha(0.36F, 0.1F, 0.3F).roll(r.nextFloat() * TAU).soft());
         }

         if (n(r, 0.8) > 0) {
            level.addParticle(ModParticles.rock(), at.x, at.y, at.z, r.nextGaussian() * 0.04, -0.02, r.nextGaussian() * 0.04);
         }
      } else if (age == flight && struck(level, b)) {
         boulderImpact(level, r, b);
      }
   }

   private static void boulderImpact(ClientLevel level, RandomSource r, Vec3 b) {
      Vec3 floor = ground(level, b);
      Vec3 at = floor != null ? floor : b;
      flash(level, at.add(0.0, 0.6, 0.0), 3.0F, 5.5F, 3, 0xFFF4DC, 0xE8C890, 0.5F);
      add(p(level, FX_WAVE, at.add(0.0, 0.06, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(13).size(0.8F, 7.5F).rgb(0xD8CFBC, 0xA89F8C).alpha(0.75F, 0.0F, 0.35F));
      ring(level, at.add(0.0, 0.08, 0.0), 0.5F, 6.0F, 9, 0, 0xFFFFFF, 0xD8CFBC, 0.45F, true);
      if (floor != null) {
         float size = f(r, 2.0F, 2.6F);
         add(p(level, FX_CRACK, floor.add(0.0, 0.01, 0.0)).mode(FLAT).yaw(r.nextFloat() * TAU).life(200).size(size, size).alpha(0.9F, 0.02F, 0.75F).frame(r));
      }

      for (int i = n(r, 10); i > 0; i--) {    // rubble: real little cubes that fly out, fall and stay lying
         Vec3 out = disc(r, 0.18, 0.5);
         Vec3 spin = ball(r);
         float size = f(r, 0.1F, 0.26F);
         add(
            p(level, FX_STONE, at.add(0.0, 0.4, 0.0))
               .mode(CUBE)
               .vel(out.x, 0.3 + r.nextDouble() * 0.4, out.z)
               .life(45 + r.nextInt(36))
               .size(size, size)
               .alpha(1.0F, 0.0F, 0.85F)
               .gravity(1.0F)
               .drag(0.98F)
               .physics()
               .axis(spin.x, spin.y, spin.z)
               .tumble(f(r, 0.25F, 0.55F))
               .frame(r)
         );
      }

      for (int i = n(r, 30); i > 0; i--) {
         Vec3 v = ball(r).scale(0.4);
         level.addParticle(ModParticles.rock(), at.x, at.y + 0.3, at.z, v.x, Math.abs(v.y) + 0.25, v.z);
      }

      for (int i = n(r, 11); i > 0; i--) {    // the dust cloud
         Vec3 out = disc(r, 0.1, 0.3);
         add(
            p(level, FX_SMOKE, at.add(disc(r, 0.0, 1.2)).add(0.0, 0.3, 0.0))
               .vel(out.x, 0.04 + r.nextDouble() * 0.08, out.z)
               .life(36 + r.nextInt(25))
               .size(1.1F, 3.6F)
               .rgb(0xD0C8B6, 0x8F8878)
               .alpha(0.42F, 0.1F, 0.35F)
               .drag(0.93F)
               .roll(r.nextFloat() * TAU)
               .spin(f(r, -0.03F, 0.03F))
               .soft()
         );
      }

      BlockPos under = BlockPos.containing(at.x, at.y - 0.3, at.z);
      BlockState state = level.getBlockState(under);
      if (state.getRenderShape() == RenderShape.MODEL) {
         BlockParticleOption chips = new BlockParticleOption(ParticleTypes.BLOCK, state);

         for (int i = n(r, 24); i > 0; i--) {
            Vec3 out = disc(r, 0.0, 1.4);
            level.addParticle(chips, at.x + out.x, at.y + 0.1, at.z + out.z, out.x * 0.3, 0.3 + r.nextDouble() * 0.3, out.z * 0.3);
         }
      }
   }

   private static void voidCast(ClientLevel level, RandomSource r, Vec3 a, Vec3 b) {
      // The event comes from the dragon's middle where it was; the void pours out of its mouth. By the time the event is
      // drawn the dragon has usually jumped already (it is at b): its mouth is found where it is and put back where it was.
      Vec3 mouth = a;
      Vec3 out = b.subtract(a).normalize();
      DragonEntity who = null;
      double best = Double.MAX_VALUE;
      for (Vec3 at : new Vec3[] {a, b}) {
         for (DragonEntity d : level.getEntitiesOfClass(DragonEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(6.0))) {
            double dist = d.position().add(0.0, d.getBbHeight() * 0.5, 0.0).distanceToSqr(at);
            if (dist < best) {
               best = dist;
               who = d;
            }
         }
         if (who != null) {
            break;
         }
      }
      if (who != null) {
         Vec3 offset = who.mouthPosition().subtract(who.position());
         mouth = a.subtract(0.0, who.getBbHeight() * 0.5, 0.0).add(offset);
         Vec3 ahead = new Vec3(offset.x, 0.0, offset.z);
         if (ahead.lengthSqr() > 0.01) {
            out = ahead.normalize().add(0.0, 0.1, 0.0).normalize();  // out of the jaws, ahead of the dragon
         }
      }
      flash(level, mouth, 1.6F, 3.0F, 4, 0xF0D8FF, 0xB45CFF, 0.8F);
      add(p(level, FX_RIFT, mouth).life(9).size(0.4F, 2.0F).rgb(0xF0D8FF, 0xB45CFF).alpha(0.9F, 0.0F, 0.6F).spin(0.6F).frame(r).glow());

      // A gush of void out of the mouth, fast and far: the dragon jumps ahead, as a rule about as far as its own head is
      // long, and would hide a short gush with its own body the moment it is there (seen in the effects reel).
      for (int i = n(r, 26); i > 0; i--) {
         add(p(level, FX_WISP, mouth).vel(jet(out, r, 0.22, 0.8 + r.nextDouble() * 0.8)).life(12 + r.nextInt(7)).size(0.7F, 0.2F).rgb(0xF0D8FF, 0xB45CFF, 0x5A1FB0).alpha(0.9F, 0.0F, 0.5F).drag(0.9F).spin(f(r, -0.3F, 0.3F)).glow());
      }

      for (int i = n(r, 10); i > 0; i--) {    // and its glow, a stream of purple light
         add(p(level, FX_GLOW, mouth).vel(jet(out, r, 0.12, 0.8 + r.nextDouble() * 0.7)).life(10 + r.nextInt(6)).size(0.6F, 1.6F).rgb(0xF0D8FF, 0xB45CFF, 0x5A1FB0).alpha(0.6F, 0.0F, 0.4F).drag(0.9F).glow());
      }

      for (int i = n(r, 4); i > 0; i--) {
         add(p(level, FX_SMOKE, mouth.add(out.scale(r.nextDouble()))).vel(jet(out, r, 0.3, 0.06 + r.nextDouble() * 0.08)).life(14 + r.nextInt(8)).size(0.6F, 2.0F).rgb(0x2A1245, 0x0A0414).alpha(0.4F, 0.1F, 0.4F).roll(r.nextFloat() * TAU).soft());
      }

      for (int i = n(r, 36); i > 0; i--) {    // everything is pulled into the point the dragon leaves
         Vec3 start = a.add(ball(r).scale(2.5 + r.nextDouble() * 1.7));
         add(p(level, FX_WISP, start).vel(a.subtract(start).scale(1.0 / 9.0)).life(9).size(0.55F, 0.12F).rgb(0xE9C8FF, 0xB45CFF, 0x5A1FB0).alpha(0.9F, 0.2F, 0.7F).spin(0.3F).glow());
      }

      Vec3 floor = ground(level, a);
      add(p(level, FX_RING, floor != null ? floor.add(0.0, 0.05, 0.0) : a).mode(FLAT).life(8).size(4.5F, 0.3F).rgb(0xB45CFF, 0xE9C8FF).alpha(0.8F, 0.2F, 0.8F).glow());
      add(p(level, FX_RIFT, a).life(6).size(0.3F, 2.8F).rgb(0xE9C8FF, 0xB45CFF).alpha(0.9F, 0.0F, 0.6F).spin(0.5F).frame(r).glow());
      add(p(level, FX_RIFT, a).life(6).delay(6).size(2.8F, 0.1F).linear().rgb(0xB45CFF, 0xE9C8FF).alpha(0.9F, 0.0F, 0.6F).spin(0.5F).frame(r).glow());
      add(p(level, FX_SMOKE, a).life(10).size(2.2F, 0.4F).rgb(0x1A0A2E, 0x05020A).alpha(0.75F, 0.1F, 0.6F));
      bolt(level, r, mouth, b, 0.16, 7, 0xF0D8FF, 0xB45CFF, false);   // the tear through the air to where it comes out
      double distance = a.distanceTo(b);

      for (int i = n(r, distance * 1.2); i > 0; i--) {
         double t = r.nextDouble();
         Vec3 at = a.add(b.subtract(a).scale(t)).add(ball(r).scale(0.4));
         add(p(level, FX_GLOW, at).vel(ball(r).scale(0.03)).life(14 + r.nextInt(11)).delay((int) (t * 5.0)).size(0.16F, 0.03F).rgb(0xF0D8FF, 0x8A2BE2).alpha(1.0F, 0.0F, 0.5F).glow());
      }
   }

   private static void voidArrive(ClientLevel level, RandomSource r, Vec3 a) {
      flash(level, a, 4.0F, 7.5F, 4, 0xFFFFFF, 0xC890FF, 0.9F);
      Vec3 floor = ground(level, a);
      Vec3 at = floor != null ? floor : a;
      ring(level, at.add(0.0, 0.05, 0.0), 0.4F, 7.5F, 11, 0, 0xF0D8FF, 0xB45CFF, 0.9F, true);
      ring(level, at.add(0.0, 0.06, 0.0), 0.3F, 4.8F, 9, 3, 0xF0D8FF, 0xB45CFF, 0.7F, true);
      add(p(level, FX_RIFT, a).life(12).size(3.2F, 0.15F).linear().rgb(0xF0D8FF, 0xB45CFF).alpha(0.95F, 0.0F, 0.7F).spin(-0.45F).frame(r).glow());

      for (int i = n(r, 44); i > 0; i--) {    // and bursts out where it arrives
         add(
            p(level, FX_WISP, a.add(ball(r).scale(0.5)))
               .vel(ball(r).scale(0.3 + r.nextDouble() * 0.55))
               .life(14 + r.nextInt(13))
               .size(0.5F, 0.14F)
               .rgb(0xF0D8FF, 0xB45CFF, 0x5A1FB0)
               .alpha(0.9F, 0.0F, 0.5F)
               .drag(0.88F)
               .spin(f(r, -0.3F, 0.3F))
               .glow()
         );
      }

      for (int i = n(r, 16); i > 0; i--) {
         add(
            p(level, FX_FLAKE, a.add(ball(r).scale(1.0 + r.nextDouble() * 2.5)))
               .vel(ball(r).scale(0.02))
               .life(30 + r.nextInt(26))
               .delay(r.nextInt(11))
               .size(f(r, 0.14F, 0.22F), 0.04F)
               .rgb(0xFFFFFF, 0xC890FF)
               .alpha(1.0F, 0.2F, 0.5F)
               .spin(0.15F)
               .frame(r)
               .glow()
         );
      }

      for (int i = n(r, 5); i > 0; i--) {
         add(p(level, FX_SMOKE, a.add(ball(r).scale(1.2))).vel(ball(r).scale(0.05)).life(20 + r.nextInt(12)).size(1.0F, 2.6F).rgb(0x2A1245, 0x0A0414).alpha(0.36F, 0.1F, 0.4F).roll(r.nextFloat() * TAU).soft());
      }
   }

   /** something was hit: a small burst in the colour of the element */
   private static void hit(ClientLevel level, RandomSource r, Vec3 a, int element) {
      int colour = ELEMENT[element];
      int hot = ELEMENT_HOT[element];
      flash(level, a, 0.8F, 1.7F, 3, hot, colour, 0.65F);
      add(p(level, FX_RING, a).life(5).size(0.3F, 1.3F).rgb(hot, colour).alpha(0.7F, 0.0F, 0.2F).glow());

      for (int i = n(r, 9); i > 0; i--) {
         add(
            p(level, FX_STREAK, a)
               .vel(ball(r).scale(0.25 + r.nextDouble() * 0.35))
               .life(6 + r.nextInt(6))
               .size(0.24F, 0.08F)
               .rgb(hot, colour)
               .gravity(0.3F)
               .drag(0.9F)
               .mode(STREAK)
               .glow()
         );
      }
   }
}
