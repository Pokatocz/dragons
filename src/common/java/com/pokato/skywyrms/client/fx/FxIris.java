package com.pokato.skywyrms.client.fx;

import com.pokato.skywyrms.Skywyrms;
import java.lang.reflect.Method;

/**
 * 2.0.5: the breaths under shader packs (seen 13 Dec: with shaders the breaths could not be seen).
 *
 * The fire, the mist, the sparks... are drawn in particle pipelines of our own (the glow adds its colours, the soft ones
 * write no depth). Iris (and Oculus, which keeps its API) draws every pipeline it knows with a program of the shader
 * pack, and one it does not know with nothing that the pack keeps: with Complementary the fire and the mist were gone,
 * with BSL the fire and half the mist. Iris lets a mod name the program for a pipeline of its own: ours are its
 * translucent particles, as the game's own are. All of it by reflection - without Iris nothing changes.
 */
public final class FxIris {
   private static boolean looked;
   private static boolean found;
   private static Object api;
   private static Method assign;
   private static Method inUse;
   private static Object particles;
   private static boolean warned;
   /** a shader pack is on now (looked up once a tick, see tick()) */
   static volatile boolean shaders;

   private FxIris() {
   }

   private static void look() {
      if (looked) {
         return;
      }

      looked = true;

      Class<?> type;
      try {
         type = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
         found = true;
         api = type.getMethod("getInstance").invoke(null);
         inUse = type.getMethod("isShaderPackInUse");
      } catch (ClassNotFoundException e) {
         api = null; // no Iris
         return;
      } catch (Throwable t) {
         api = null;
         Skywyrms.LOGGER.warn("Iris found, but its API could not be used: {}", t.toString());
         return;
      }

      // (an Iris older than its pipelines - before 1.21.5 - has no IrisProgram: the particles are the game's own there)
      try {
         Class<?> program = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
         for (Method m : type.getMethods()) {
            if (m.getName().equals("assignPipeline") && m.getParameterCount() == 2 && m.getParameterTypes()[1] == program) {
               assign = m;
            }
         }

         particles = program.getField("PARTICLES_TRANSLUCENT").get(null);
      } catch (Throwable t) {
         assign = null;
      }

      Skywyrms.LOGGER.info("Iris found: the dragons' particles {}", assign != null ? "are given to it as its translucent particles" : "are drawn as the game's own (no assignPipeline)");
   }

   /** Iris (or Oculus) is there, with a shader pack on or without */
   static boolean found() {
      look();
      return found;
   }

   /** Tells Iris to draw these pipelines (com.mojang.blaze3d RenderPipeline) as its translucent particles. */
   static void assign(Object... pipelines) {
      look();
      if (api == null || assign == null) {
         return;
      }

      for (Object pipeline : pipelines) {
         if (pipeline != null) {
            try {
               assign.invoke(api, pipeline, particles);
            } catch (Throwable t) {
               if (!warned) {
                  warned = true;
                  Skywyrms.LOGGER.warn("Iris did not take a particle pipeline: {}", t.toString());
               }
            }
         }
      }
   }

   private static final java.util.Set<Object> GIVEN = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

   /** 26.4: the game makes the pipeline of a layer when it draws it - each is given to Iris once; returns it */
   static <T> T assigned(T pipeline) {
      if (pipeline != null && GIVEN.add(pipeline)) {
         assign(pipeline);
      }

      return pipeline;
   }

   /** once a client tick: whether a shader pack is on (the depth pass of the soft particles is left out then) */
   public static void tick() {
      look();
      if (api == null || inUse == null) {
         shaders = false;
         return;
      }

      try {
         shaders = (Boolean)inUse.invoke(api);
      } catch (Throwable t) {
         shaders = false;
      }
   }
}
