package com.pokato.skywyrms.client;

import com.pokato.skywyrms.config.ModConfig;
import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.net.AbilityPayload;
import com.pokato.skywyrms.platform.Platform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ClientHooks {
   private static boolean abilityDown;
   private static int lastInput;
   private static int ridingTicks;
   private static int attackTicks;
   //#if MC < 12104
   private static boolean propertiesAdded;
   //#endif

   private ClientHooks() {
   }

   public static void onClientTick(Minecraft minecraft) {
      //#if AUTOTEST
      AutoTest.tick(minecraft);
      //#endif
      //#if MC < 12104
      if (!propertiesAdded) {
         propertiesAdded = true;
         addHornProperty();
      }
      //#endif
      if (minecraft.level != null) {
         // the particle layers are made as a world is entered, not at the first breath: the search for their order takes
         // up to a tenth of a second, a stutter a player saw at the first fire (measured, 11 Dec)
         com.pokato.skywyrms.client.fx.FxParticle.prepare();
         com.pokato.skywyrms.client.fx.FxIris.tick();
         com.pokato.skywyrms.client.fx.AimMark.tick(minecraft);
      } else {
         // 2.0.9: in the menu the last world is let go - the particles, the mark and the sound of the dive kept it in memory
         com.pokato.skywyrms.client.fx.FxParticle.forget();
         com.pokato.skywyrms.client.fx.AimMark.forget();
         DiveWindSound.forget();
      }
      LocalPlayer player = minecraft.player;
      if (player == null) {
         DragonEntity.descendKeyDown = false;
         DragonEntity.sprintKeyDown = false;
         DragonEntity.ascendKeyDown = false;
         abilityDown = false;
         lastInput = 0;
         ridingTicks = 0;
         attackTicks = 0;
      } else {
         DragonEntity dragon = player.getVehicle() instanceof DragonEntity d && d.getControllingPassenger() == player ? d : null;
         // 1.2.8, config sneakFliesDown: in the air the sneak key flies down too (the server keeps the rider on, see DragonEntity.serverTick)
         DragonEntity.descendKeyDown = dragon != null && (ModKeys.DESCEND.isDown() || minecraft.options.keyShift.isDown() && dragon.sneakFliesDown());
         DragonEntity.sprintKeyDown = dragon != null && minecraft.options.keySprint.isDown();
         DragonEntity.ascendKeyDown = dragon != null && minecraft.options.keyJump.isDown();
         //#if MC < 12102
         int input = dragon == null ? 0 : (DragonEntity.ascendKeyDown ? 1 : 0) | (DragonEntity.sprintKeyDown ? 2 : 0);
         if (input != lastInput) {
            lastInput = input;
            Platform.get().sendToServer(new AbilityPayload((byte)(16 | input)));
         }

         //#endif
         DiveWindSound.update(minecraft, player, dragon);
         boolean down = dragon != null && ModKeys.ABILITY.isDown();
         if (down != abilityDown) {
            abilityDown = down;
            if (dragon != null || !down) {
               Platform.get().sendToServer(new AbilityPayload((byte)(down ? 1 : 0)));
            }
         }

         // 2.1.0: the attack key bites, held down it goes on biting (the server says how often). What the player does with it
         // himself stays as it is; when he is breaking a block the dragon keeps out of it
         boolean attack = dragon != null && minecraft.options.keyAttack.isDown() && dragon.offersBite();
         if (!attack) {
            attackTicks = 0;
         } else if (attackTicks++ % 5 == 0 && !digging(minecraft, player, dragon)) {
            Platform.get().sendToServer(new AbilityPayload(com.pokato.skywyrms.server.ServerHooks.BITE));
         }

         while (ModKeys.ABILITY.consumeClick()) {
         }

         while (ModKeys.RECORD.consumeClick()) {
            // 2.0: the last minute of every dragon near me, as the animation saw it - for the lab, when something looked wrong
            String name = "skywyrms-recordings/" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            Component told;
            try {
               int saved = com.pokato.skywyrms.anim.AnimRecord.dump(new java.io.File(minecraft.gameDirectory, name));
               told = saved == 0 ? Component.translatable("message.skywyrms.recording_none") : Component.translatable("message.skywyrms.recording_saved", saved, name);
            } catch (java.io.IOException e) {
               told = Component.translatable("message.skywyrms.recording_failed", String.valueOf(e.getMessage()));
            }
            //#if MC < 260100
            player.displayClientMessage(told, false);
            //#else
            player.sendSystemMessage(told);
            //#endif
         }

         while (ModKeys.BAGS.consumeClick()) {
            Platform.get().sendToServer(new AbilityPayload((byte)2)); // 2.0: open the saddlebags of the dragon I ride or look at
         }

         if (dragon == null) {
            ridingTicks = 0;
         } else {
            ridingTicks++;
            if (ridingTicks <= 130) {
               if (ridingTicks % 10 == 1) {
                  overlay(player, ridingTicks > 80 && dragon.offersBite() ? Component.translatable("message.skywyrms.controls_bite", minecraft.options.keyAttack.getTranslatedKeyMessage())
                     : controlsHint(minecraft, dragon));
               }
            } else if (ridingTicks % 4 == 0) {
               overlay(player, HudBar.build(dragon));
            }
         }
      }
   }

   //#if MC < 12104
   /**
    * 2.1.0: the horn held to the mouth has a model of its own; models/item/dragon_horn.json asks for it by the property
    * "tooting" (from 1.21.4 on items/dragon_horn.json does that with what the game has itself). The game's function to add
    * a property is private, and Forge and NeoForge have one of their own beside it: it is looked up by what it takes.
    */
   private static void addHornProperty() {
      net.minecraft.client.renderer.item.ClampedItemPropertyFunction tooting =
         (stack, level, holder, seed) -> holder != null && holder.isUsingItem() && holder.getUseItem() == stack ? 1.0F : 0.0F;
      try {
         for (java.lang.reflect.Method method : net.minecraft.client.renderer.item.ItemProperties.class.getDeclaredMethods()) {
            Class<?>[] takes = method.getParameterTypes();
            if (java.lang.reflect.Modifier.isStatic(method.getModifiers()) && takes.length == 3 && takes[0] == net.minecraft.world.item.Item.class
               && takes[1] == net.minecraft.resources.ResourceLocation.class && takes[2].isInstance(tooting)) {
               method.setAccessible(true);
               method.invoke(null, com.pokato.skywyrms.registry.ModItems.horn(), com.pokato.skywyrms.Skywyrms.id("tooting"), tooting);
               return;
            }
         }

         com.pokato.skywyrms.Skywyrms.LOGGER.warn("The dragon horn keeps one model: no way to add an item property was found");
      } catch (ReflectiveOperationException | RuntimeException e) {
         com.pokato.skywyrms.Skywyrms.LOGGER.warn("The dragon horn keeps one model: {}", e.toString());
      }
   }

   //#endif
   /** a block is in the player's own reach under the cross, and no creature before it */
   private static boolean digging(Minecraft minecraft, LocalPlayer player, DragonEntity dragon) {
      HitResult hit = minecraft.hitResult;
      if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
         return false;
      }

      Vec3 eye = player.getEyePosition();
      Vec3 to = hit.getLocation();
      for (LivingEntity other : player.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, to).inflate(1.0))) {
         if (other != player && other != dragon && other.isAlive() && other.getBoundingBox().inflate(0.2).clip(eye, to).isPresent()) {
            return false;
         }
      }

      return true;
   }

   private static Component controlsHint(Minecraft minecraft, DragonEntity dragon) {
      return Component.translatable(
         ModConfig.get().sneakFliesDown ? "message.skywyrms.controls_safe" : "message.skywyrms.controls",
         new Object[]{
            minecraft.options.keyJump.getTranslatedKeyMessage(),
            ModKeys.DESCEND.getTranslatedKeyMessage(),
            minecraft.options.keySprint.getTranslatedKeyMessage(),
            ModKeys.ABILITY.getTranslatedKeyMessage(),
            Component.translatable("ability.skywyrms." + dragon.getKind().ability().id()),
            minecraft.options.keyShift.getTranslatedKeyMessage()
         }
      );
   }

   public static void overlay(LocalPlayer player, Component message) {
      //#if MC < 260100
      player.displayClientMessage(message, true);
      //#else
      player.sendOverlayMessage(message);
      //#endif
   }
}
