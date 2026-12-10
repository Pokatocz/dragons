package com.pokato.skywyrms.neoforge;

import com.pokato.skywyrms.client.ClientHooks;
import com.pokato.skywyrms.client.ModKeys;
import com.pokato.skywyrms.client.SkywyrmsClient;
import com.pokato.skywyrms.client.particle.ClientParticles;
import com.pokato.skywyrms.client.render.ModModelLayers;
import net.minecraft.client.Minecraft;
//#if MC >= 12004
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//#endif
//#if MC >= 12006
import net.neoforged.api.distmarker.Dist;
//#endif
import net.neoforged.bus.api.IEventBus;
//#if MC >= 12006
import net.neoforged.fml.common.Mod;
//#endif
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
//#if MC < 260400
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
//#endif
//#if MC >= 12005
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
//#endif
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions;
//#if MC < 260400
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;
//#endif
//#if MC >= 12107
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
//#endif
import net.neoforged.neoforge.common.NeoForge;
//#if MC < 12005
import net.neoforged.neoforge.event.TickEvent.ClientTickEvent;
import net.neoforged.neoforge.event.TickEvent.Phase;
//#endif
//#if MC >= 12004 && MC < 12107
import net.neoforged.neoforge.network.PacketDistributor;
//#endif

//#if MC >= 12006
@Mod(
   value = "skywyrms",
   dist = {Dist.CLIENT}
)
//#endif
public class SkywyrmsNeoForgeClient {
   //#if MC >= 12006
   public SkywyrmsNeoForgeClient(IEventBus modBus) {
      init(modBus);
   }

   //#endif
   static void init(IEventBus modBus) {
      SkywyrmsClient.init();
      //#if MC >= 12005 && MC < 12107
      SkywyrmsNeoForge.clientSender = payload -> PacketDistributor.sendToServer(payload, new CustomPacketPayload[0]);
      //#elif MC >= 12107
      SkywyrmsNeoForge.clientSender = x$0 -> ClientPacketDistributor.sendToServer(x$0, new CustomPacketPayload[0]);
      //#elif MC >= 12004 && MC < 12005
      SkywyrmsNeoForge.clientSender = payload -> PacketDistributor.SERVER.noArg().send(new CustomPacketPayload[]{payload});
      //#else
      SkywyrmsNeoForge.clientSender = payload -> SkywyrmsNeoForge.channel.sendToServer(payload);
      //#endif
      //#if MC >= 260400
      // 26.4: the renderers and the particle providers are registries of the game's client, filled as any registry is
      modBus.addListener(net.neoforged.neoforge.registries.RegisterEvent.class, SkywyrmsNeoForgeClient::onRegister);
      //#else
      modBus.addListener(RegisterRenderers.class, event -> SkywyrmsClient.registerRenderers(event::registerEntityRenderer));
      //#endif
      modBus.addListener(RegisterLayerDefinitions.class, event -> ModModelLayers.register(event::registerLayerDefinition));
      //#if MC < 260400
      modBus.addListener(
         RegisterParticleProvidersEvent.class, event -> ClientParticles.register((type, factory) -> event.registerSpriteSet(type, factory::apply))
      );
      //#endif
      //#if MC < 12109
      modBus.addListener(RegisterKeyMappingsEvent.class, event -> ModKeys.register(event::register));
      //#else
      modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
         event.registerCategory(ModKeys.CATEGORY);
         ModKeys.register(event::register);
      //#endif
      //#if MC < 12005
      NeoForge.EVENT_BUS.addListener(ClientTickEvent.class, event -> {
         if (event.phase == Phase.END) {
            ClientHooks.onClientTick(Minecraft.getInstance());
         }
      //#endif
      //#if MC < 12005 || MC >= 12109
      });
      //#endif
      //#if MC >= 12005
      NeoForge.EVENT_BUS.addListener(Post.class, event -> ClientHooks.onClientTick(Minecraft.getInstance()));
      //#endif
   }
   //#if MC >= 260400

   private static void onRegister(net.neoforged.neoforge.registries.RegisterEvent event) {
      if (event.getRegistryKey().equals(net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER)) {
         // (by the ids the mod gives its types: a type the registry did not know yet would read as the default, the pig)
         java.util.Map<net.minecraft.world.entity.EntityType<?>, net.minecraft.resources.Identifier> ids = new java.util.IdentityHashMap<>();
         com.pokato.skywyrms.registry.ModEntities.register((id, type) -> ids.put(type, id));
         SkywyrmsClient.registerRenderers(new SkywyrmsClient.RendererRegistrar() {
            public <T extends net.minecraft.world.entity.Entity> void register(net.minecraft.world.entity.EntityType<? extends T> type, net.minecraft.client.renderer.entity.EntityRendererProvider<T> provider) {
               event.register(net.minecraft.client.core.registries.ClientRegistries.ENTITY_RENDERER, ids.get(type), () -> provider);
            }
         });
      } else if (event.getRegistryKey().equals(net.minecraft.client.core.registries.ClientRegistries.PARTICLE_PROVIDER)) {
         java.util.Map<net.minecraft.core.particles.ParticleType<?>, net.minecraft.resources.Identifier> ids = new java.util.IdentityHashMap<>();
         com.pokato.skywyrms.registry.ModParticles.register((id, type) -> ids.put(type, id));
         ClientParticles.register((type, factory) -> event.register(net.minecraft.client.core.registries.ClientRegistries.PARTICLE_PROVIDER, ids.get(type), () -> spriteProvider(type, factory)));
      }
   }

   /**
    * A particle provider with a sprite set the game fills from the particle's json. NeoForge makes the set itself
    * (ParticleResources.instantiateSpriteParticleRegistration, added by NeoForge); what that takes is a type of the game
    * that only NeoForge opens to mods - this jar is compiled against the plain game, so both are reached by name.
    */
   private static net.minecraft.client.particle.ParticleProvider<?> spriteProvider(net.minecraft.core.particles.SimpleParticleType type,
         java.util.function.Function<net.minecraft.client.particle.SpriteSet, net.minecraft.client.particle.ParticleProvider<net.minecraft.core.particles.SimpleParticleType>> factory) {
      try {
         Class<?> registration = Class.forName("net.minecraft.client.particle.ParticleResources$SpriteParticleRegistration");
         Object made = java.lang.reflect.Proxy.newProxyInstance(registration.getClassLoader(), new Class<?>[] {registration}, (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
               return switch (method.getName()) {
                  case "hashCode" -> System.identityHashCode(proxy);
                  case "equals" -> proxy == args[0];
                  default -> "skywyrms sprites of " + type;
               };
            }
            return factory.apply((net.minecraft.client.particle.SpriteSet) args[0]);
         });
         for (java.lang.reflect.Method m : net.minecraft.client.particle.ParticleResources.class.getDeclaredMethods()) {
            if (m.getName().equals("instantiateSpriteParticleRegistration") && m.getParameterCount() == 2) {
               m.setAccessible(true);
               return (net.minecraft.client.particle.ParticleProvider<?>) m.invoke(null, type, made);
            }
         }
         throw new IllegalStateException("NeoForge has no ParticleResources.instantiateSpriteParticleRegistration");
      } catch (ReflectiveOperationException e) {
         throw new IllegalStateException("cannot make the particle provider of " + type, e);
      }
   }
   //#endif
}
