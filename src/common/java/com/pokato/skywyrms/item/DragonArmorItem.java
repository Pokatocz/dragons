package com.pokato.skywyrms.item;

import net.minecraft.world.item.Item;

/** 2.0: armor for a tamed dragon. Right-click your dragon with it; shears take it off again. */
public class DragonArmorItem extends Item {
   /** tier 1..4, also the file names of the gear textures and the item ids ("iron_dragon_armor") */
   public static final String[] NAMES = {"iron", "golden", "diamond", "netherite"};
   private static final double[] ARMOR = {0.0, 5.0, 7.0, 11.0, 14.0};
   private static final double[] TOUGHNESS = {0.0, 0.0, 0.0, 2.0, 4.0};
   public final int tier;

   public DragonArmorItem(int tier, Properties properties) {
      super(properties);
      this.tier = tier;
   }

   public static double armorBonus(int tier) {
      return tier > 0 && tier < ARMOR.length ? ARMOR[tier] : 0.0;
   }

   public static double toughness(int tier) {
      return tier > 0 && tier < TOUGHNESS.length ? TOUGHNESS[tier] : 0.0;
   }
}
