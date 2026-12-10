package com.pokato.skywyrms.anim;

/**
 * 2.0: the few pieces of the game's own arithmetic (Mth) the animation logic uses, written out here so that the logic
 * runs without the game. They give what the game's give: sine and cosine come from the same table of 65536 steps.
 */
public final class AnimMath {
   private static final float[] SIN = new float[65536];

   static {
      for (int i = 0; i < SIN.length; i++) {
         SIN[i] = (float)Math.sin(i * Math.PI * 2.0 / 65536.0);
      }
   }

   private AnimMath() {
   }

   public static float sin(float value) {
      return SIN[(int)(value * 10430.378F) & 65535];
   }

   public static float cos(float value) {
      return SIN[(int)(value * 10430.378F + 16384.0F) & 65535];
   }

   public static float sqrt(float value) {
      return (float)Math.sqrt(value);
   }

   public static float clamp(float value, float min, float max) {
      return value < min ? min : Math.min(value, max);
   }

   public static double clamp(double value, double min, double max) {
      return value < min ? min : Math.min(value, max);
   }

   public static int clamp(int value, int min, int max) {
      return Math.min(Math.max(value, min), max);
   }

   public static float lerp(float delta, float start, float end) {
      return start + delta * (end - start);
   }

   public static double lerp(double delta, double start, double end) {
      return start + delta * (end - start);
   }

   public static float wrapDegrees(float value) {
      float f = value % 360.0F;
      if (f >= 180.0F) {
         f -= 360.0F;
      }

      if (f < -180.0F) {
         f += 360.0F;
      }

      return f;
   }

   public static float rotLerp(float delta, float start, float end) {
      return start + delta * wrapDegrees(end - start);
   }
}
