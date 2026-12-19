package com.pokato.skywyrms.client.fx;

import com.pokato.skywyrms.ability.DragonAbilities;
import com.pokato.skywyrms.config.ModConfig;
import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.entity.DragonKind;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 2.0.7: where the dragon I ride will hit. The game draws its crosshair in first person only, and from behind the middle
 * of the screen is not the place anyway: the camera stands above and behind the rider (RideCamera), the shot goes along
 * the rider's own look. So the first block or creature on that look - or the end of the ability's reach - is found in
 * every frame, and a small cross is drawn over it: white, red on a creature the ability would hit, grey while the dragon
 * has too little energy. One particle (FxParticle.AIM) that is put where the look ends in every frame; it is drawn a
 * block in front of the camera, so it keeps its size on the screen and nothing hides it.
 */
public final class AimMark {
   private static FxParticle mark;
   /** the clock of the client's ticks and when the particle last ticked: the game drops particles when there are too many */
   private static int clock;
   private static int ticked;
   private static LivingEntity target;
   private static boolean tired;

   private AimMark() {
   }

   /** out of the world: nothing of it is kept */
   public static void forget() {
      mark = null;
      target = null;
   }

   private static DragonEntity dragon(Minecraft mc) {
      LocalPlayer player = mc.player;
      return player != null && player.getVehicle() instanceof DragonEntity d && d.getControllingPassenger() == player ? d : null;
   }

   private static boolean wanted(Minecraft mc) {
      return mc.level != null && ModConfig.get().aimMark && mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK && dragon(mc) != null && !hudHidden(mc);
   }

   private static boolean hudHidden(Minecraft mc) {
      //#if MC >= 260200
      return mc.gui.hud.isHidden();
      //#else
      return mc.options.hideGui;
      //#endif
   }

   /** every client tick: the mark is there while it is wanted; which creature the look is on */
   public static void tick(Minecraft mc) {
      clock++;
      if (!wanted(mc)) {
         target = null;
         return;
      }

      DragonEntity dragon = dragon(mc);
      Vec3 eye = mc.player.getEyePosition();
      Vec3 look = mc.player.getLookAngle();
      Vec3 end = end(dragon, mc.player, eye, look);
      // (2.0.8: a breath has no price of its own, but needs some energy to begin - its mark never went grey)
      DragonKind.Ability ability = dragon.getKind().ability();
      tired = ability.held() ? !dragon.isBreathing() && dragon.getEnergy() < DragonEntity.BREATH_MIN_START : dragon.getEnergy() < DragonAbilities.cost(ability);
      target = null;
      double best = Double.MAX_VALUE;
      // (the Void Wyrm blinks past creatures: its mark shows the place it goes to)
      boolean blinks = dragon.getKind().ability() == DragonKind.Ability.VOID_BLINK;
      for (LivingEntity e : blinks ? List.<LivingEntity>of() : mc.level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(1.5), e -> e != mc.player && dragon.canAbilityHit(e))) {
         Vec3 hit = e.getBoundingBox().inflate(0.45).clip(eye, end).orElse(null);
         if (hit != null && hit.distanceToSqr(eye) < best) {
            best = hit.distanceToSqr(eye);
            target = e;
         }
      }

      if (!FxParticle.SPRITES.isEmpty() && (mark == null || !mark.isAlive() || clock - ticked > 5)) {
         if (mark != null) {
            mark.remove();
         }

         ticked = clock;
         mark = Fx.aimMark(mc.level, end);
      }
   }

   /** the first block on the look within the ability's reach, or the end of the reach */
   private static Vec3 end(DragonEntity dragon, LocalPlayer player, Vec3 eye, Vec3 look) {
      Vec3 end = eye.add(look.scale(DragonAbilities.aimReach(dragon.getKind().ability())));
      BlockHitResult hit = dragon.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
      return hit.getType() == HitResult.Type.MISS ? end : hit.getLocation();
   }

   /** the particle's own tick: false when it is to go; `at`: where it is kept (so that the game does not cull it) */
   static boolean keep(FxParticle particle) {
      if (particle != mark || !wanted(Minecraft.getInstance())) {
         return false;
      }

      ticked = clock;
      return true;
   }

   /** where the look ends in this frame, or null */
   public static Vec3 at(float partialTick) {
      Minecraft mc = Minecraft.getInstance();
      if (!wanted(mc)) {
         return null;
      }

      Vec3 eye = mc.player.getEyePosition(partialTick);
      Vec3 look = mc.player.getViewVector(partialTick);
      Vec3 end = end(dragon(mc), mc.player, eye, look);
      if (target != null && target.isAlive()) {
         // (the creature of this tick, between its places of two ticks as it is drawn)
         Vec3 moved = target.getPosition(partialTick).subtract(target.position());
         Vec3 hit = target.getBoundingBox().move(moved).inflate(0.45).clip(eye, end).orElse(null);
         if (hit != null) {
            return hit;
         }
      }

      return end;
   }

   static int colour() {
      // (shader packs brighten what glows: the red came out cream and the grey white, so they start darker there)
      boolean shaders = FxIris.shaders;
      return tired ? (shaders ? 0x484848 : 0xA0A0A0) : target != null ? (shaders ? 0xC00800 : 0xFF4A3A) : 0xFFFFFF;
   }
}
