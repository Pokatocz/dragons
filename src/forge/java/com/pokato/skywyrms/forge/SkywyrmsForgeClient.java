package com.pokato.skywyrms.forge;

import com.pokato.skywyrms.client.ClientHooks;
import com.pokato.skywyrms.client.ModKeys;
import com.pokato.skywyrms.client.SkywyrmsClient;
import com.pokato.skywyrms.client.particle.ClientParticles;
import com.pokato.skywyrms.client.render.ModModelLayers;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
//#if MC < 260400
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
//#endif
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions;
//#if MC < 260400
import net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers;
//#endif
//#if MC < 12106
import net.minecraftforge.common.MinecraftForge;
//#endif
//#if MC >= 12006
import net.minecraftforge.event.TickEvent.ClientTickEvent.Post;
//#endif
//#if MC >= 12106
import net.minecraftforge.eventbus.api.bus.BusGroup;
//#elif MC < 12006
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
//#endif
//#if MC < 12106
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;
//#endif

public final class SkywyrmsForgeClient {
   private SkywyrmsForgeClient() {
   }

   //#if MC >= 12106
   public static void init(BusGroup modBus) {
   //#else
   public static void init(IEventBus modBus) {
   //#endif
      SkywyrmsClient.init();
      //#if MC >= 260400
      // 26.4: the renderers and the particle providers are registries of the game's client. Forge 67 (its first build
      // for 26.4) has no events of its own for them any more and fires no registry event for them either (tried: the
      // game stopped at start, "missing corresponding provider registration") - so they are written into the
      // registries as on Fabric 26.4: right after Forge's registry event has made the mod's entity and particle types
      // (SkywyrmsForge adds its listener first, so it runs first; the types cannot be made before that, the game's
      // registries are closed then - "Registry minecraft:entity_type is already frozen")
      net.minecraftforge.registries.RegisterEvent.getBus(modBus).addListener(event -> {
         if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.ENTITY_TYPE)) {
            registerRenderers();
         } else if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.PARTICLE_TYPE)) {
            registerParticles();
         }
      });
      RegisterLayerDefinitions.BUS.addListener(event -> ModModelLayers.register(event::registerLayerDefinition));
      RegisterKeyMappingsEvent.BUS.addListener(event -> ModKeys.register(event::register));
      //#elif MC >= 12109
      RegisterRenderers.BUS.addListener(event -> SkywyrmsClient.registerRenderers(event::registerEntityRenderer));
      RegisterLayerDefinitions.BUS.addListener(event -> ModModelLayers.register(event::registerLayerDefinition));
      RegisterKeyMappingsEvent.BUS.addListener(event -> ModKeys.register(event::register));
      RegisterParticleProvidersEvent.BUS.addListener(event -> ClientParticles.register((type, factory) -> event.registerSpriteSet(type, factory::apply)));
      //#elif MC >= 12106 && MC < 12109
      RegisterRenderers.getBus(modBus).addListener(event -> SkywyrmsClient.registerRenderers(event::registerEntityRenderer));
      RegisterLayerDefinitions.getBus(modBus).addListener(event -> ModModelLayers.register(event::registerLayerDefinition));
      RegisterKeyMappingsEvent.getBus(modBus).addListener(event -> ModKeys.register(event::register));
      RegisterParticleProvidersEvent.getBus(modBus)
         .addListener(event -> ClientParticles.register((type, factory) -> event.registerSpriteSet(type, factory::apply)));
      //#endif
      //#if MC >= 12106
      Post.BUS.addListener(event -> ClientHooks.onClientTick(Minecraft.getInstance()));
      //#else
      modBus.addListener(EventPriority.NORMAL, false, RegisterRenderers.class, event -> SkywyrmsClient.registerRenderers(event::registerEntityRenderer));
      modBus.addListener(EventPriority.NORMAL, false, RegisterLayerDefinitions.class, event -> ModModelLayers.register(event::registerLayerDefinition));
      modBus.addListener(EventPriority.NORMAL, false, RegisterKeyMappingsEvent.class, event -> ModKeys.register(event::register));
      modBus.addListener(
         EventPriority.NORMAL,
         false,
         RegisterParticleProvidersEvent.class,
         event -> ClientParticles.register((type, factory) -> event.registerSpriteSet(type, factory::apply))
      );
      //#endif
      //#if MC >= 12006 && MC < 12106
      MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, Post.class, event -> ClientHooks.onClientTick(Minecraft.getInstance()));
      //#elif MC < 12006
      MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ClientTickEvent.class, event -> {
         if (event.phase == Phase.END) {
            ClientHooks.onClientTick(Minecraft.getInstance());
         }
      });
      //#endif
   }
   //#if MC >= 260400

   private static void registerRenderers() {
      // (by the ids the mod gives its types)
      java.util.Map<net.minecraft.world.entity.EntityType<?>, net.minecraft.resources.Identifier> entities = new java.util.IdentityHashMap<>();
      com.pokato.skywyrms.registry.ModEntities.register((id, type) -> entities.put(type, id));
      withOpen(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, () -> SkywyrmsClient.registerRenderers(new SkywyrmsClient.RendererRegistrar() {
         public <T extends net.minecraft.world.entity.Entity> void register(net.minecraft.world.entity.EntityType<? extends T> type, net.minecraft.client.renderer.entity.EntityRendererProvider<T> provider) {
            put(net.minecraft.client.core.registries.BuiltInClientRegistries.ENTITY_RENDERER, entities.get(type), provider);
         }
      }));
   }

   private static void registerParticles() {
      java.util.Map<net.minecraft.core.particles.ParticleType<?>, net.minecraft.resources.Identifier> particles = new java.util.IdentityHashMap<>();
      com.pokato.skywyrms.registry.ModParticles.register((id, type) -> particles.put(type, id));
      withOpen(net.minecraft.client.core.registries.BuiltInClientRegistries.PARTICLE_PROVIDER, () -> ClientParticles.register((type, factory) -> {
         net.minecraft.resources.Identifier id = particles.get(type);
         put(net.minecraft.client.core.registries.BuiltInClientRegistries.PARTICLE_PROVIDER, id, spriteProvider(id, factory));
      }));
   }

   /**
    * An entry written into a registry that has been closed already: given its value and (no) tags at once, as closing
    * the registry gives them to every entry (MappedRegistry.freeze - which cannot be run a second time: "Tags already
    * present before freezing").
    */
   private static <R, T extends R> void put(net.minecraft.core.Registry<R> registry, net.minecraft.resources.Identifier id, T value) {
      net.minecraft.core.Holder.Reference<T> holder = net.minecraft.core.Registry.registerForHolder(registry, id, value);
      holder.bindValue(value);
      holder.bindTags(java.util.List.of());
   }

   /**
    * Runs `fill` with the registry open for writing. The game closes (freezes) its client registries before Forge
    * makes the mods (ClientBootstrap, in Main); it is opened for that moment and closed again (put() has given the new
    * entries what closing it would).
    */
   private static void withOpen(net.minecraft.core.Registry<?> registry, Runnable fill) {
      try {
         java.lang.reflect.Field frozen = net.minecraft.core.MappedRegistry.class.getDeclaredField("frozen");
         frozen.setAccessible(true);
         boolean was = frozen.getBoolean(registry);
         frozen.setBoolean(registry, false);
         try {
            fill.run();
         } finally {
            frozen.setBoolean(registry, was);
         }
      } catch (ReflectiveOperationException e) {
         throw new IllegalStateException("cannot open " + registry, e);
      }
   }

   /**
    * A particle provider with a sprite set the game fills from the particle's json - made as the game makes it for its
    * own particles (ParticleResources.register, which is private): a new MutableSpriteSet, kept in ParticleResources'
    * SPRITE_SETS under the provider's key. Reached by name: neither is open to mods.
    */
   @SuppressWarnings("unchecked")
   private static net.minecraft.client.particle.ParticleProvider<?> spriteProvider(net.minecraft.resources.Identifier id,
         java.util.function.Function<net.minecraft.client.particle.SpriteSet, net.minecraft.client.particle.ParticleProvider<net.minecraft.core.particles.SimpleParticleType>> factory) {
      try {
         Class<?> mutable = Class.forName("net.minecraft.client.particle.ParticleResources$MutableSpriteSet");
         java.lang.reflect.Constructor<?> make = mutable.getDeclaredConstructor();
         make.setAccessible(true);
         Object sprites = make.newInstance();
         java.lang.reflect.Field sets = net.minecraft.client.particle.ParticleResources.class.getDeclaredField("SPRITE_SETS");
         sets.setAccessible(true);
         ((java.util.Map<Object, Object>) sets.get(null)).put(net.minecraft.resources.ResourceKey.create(net.minecraft.client.core.registries.ClientRegistries.PARTICLE_PROVIDER, id), sprites);
         return factory.apply((net.minecraft.client.particle.SpriteSet) sprites);
      } catch (ReflectiveOperationException e) {
         throw new IllegalStateException("cannot make the particle provider of " + id, e);
      }
   }
   //#endif
}
