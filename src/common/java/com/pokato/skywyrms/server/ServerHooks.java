package com.pokato.skywyrms.server;

import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.net.AbilityPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

public final class ServerHooks {
   /** 2.1.0: what a client sends for the rider's bite (0 and 1: the ability key, 2: the saddlebags, 16 and more: jump and sprint) */
   public static final byte BITE = 3;

   private ServerHooks() {
   }

   public static void onServerTick(MinecraftServer server) {
      DragonSpawner.tick(server);
      HornCall.tick(server);
   }

   public static void onAbility(ServerPlayer player, AbilityPayload payload) {
      if (payload.ability() == 2) {
         DragonEntity.openBagsFor(player);
         return;
      }

      if (payload.ability() == BITE) {
         if (player.getVehicle() instanceof DragonEntity dragon) {
            dragon.onBiteKey(player);
         }

         return;
      }

      //#if MC >= 12102
      if (player.getVehicle() instanceof DragonEntity dragon) {
         dragon.onAbilityKey(player, payload.ability() != 0);
      //#else
      int bits = payload.ability();
      if ((bits & 16) != 0) {
         if (player.getVehicle() instanceof DragonEntity dragon) {
            dragon.setRiderInput((bits & 1) != 0, (bits & 2) != 0);
         }
      } else {
         if (player.getVehicle() instanceof DragonEntity dragon) {
            dragon.onAbilityKey(player, payload.ability() != 0);
         }
      //#endif
      }
   }
}
