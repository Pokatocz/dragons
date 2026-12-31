package com.pokato.skywyrms.item;

//#if MC < 12102
import com.pokato.skywyrms.entity.DragonEntity;
//#endif
import com.pokato.skywyrms.registry.ModSounds;
import com.pokato.skywyrms.server.HornCall;
//#if MC < 12105
import java.util.List;
//#endif
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
//#if MC >= 12005
import net.minecraft.core.component.DataComponents;
//#endif
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
//#if MC >= 12102
import net.minecraft.world.InteractionResult;
//#else
import net.minecraft.world.InteractionResultHolder;
//#endif
//#if MC >= 12100
import net.minecraft.world.entity.LivingEntity;
//#endif
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
//#if MC >= 12102
import net.minecraft.world.item.ItemUseAnimation;
//#endif
import net.minecraft.world.item.TooltipFlag;
//#if MC < 12102
import net.minecraft.world.item.UseAnim;
//#endif
import net.minecraft.world.item.Item.Properties;
//#if MC >= 12005
import net.minecraft.world.item.Item.TooltipContext;
//#endif
//#if MC >= 12105
import net.minecraft.world.item.component.TooltipDisplay;
//#endif
import net.minecraft.world.level.Level;

/**
 * 2.1.0: the dragon horn. Blown, it calls its owner's dragons from wherever they are; blown while sneaking, it tells all
 * of them around to follow, to stay or to roam (both in {@link HornCall}). A horn that got a name in an anvil speaks only
 * to the dragons of that name. It is held to the mouth like the game's goat horn; its sounds: tools/art/horn_sounds.py.
 */
public class DragonHornItem extends Item {
   /** as long as the game's goat horn is held to the mouth */
   private static final int USE_TICKS = 140;
   private static final int CALL_COOLDOWN = 100;
   /** shorter: the order wanted may be the third one */
   private static final int ORDER_COOLDOWN = 30;

   public DragonHornItem(Properties properties) {
      super(properties);
   }

   //#if MC >= 12102
   public InteractionResult use(Level level, Player player, InteractionHand hand) {
   //#else
   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
   //#endif
      ItemStack stack = player.getItemInHand(hand);
      //#if MC >= 12102
      // (the key itself, not the game's note of who sneaks: that is cleared when a player gets off a dragon, and the client
      // tells only changes - with the key still held the order would have been a call to all dragons everywhere)
      boolean orders = player instanceof ServerPlayer caller ? caller.getLastClientInput().shift() : player.isSecondaryUseActive();
      //#else
      // (config sneakFliesDown: in the air the dragon takes the note back from its rider every tick, and knows of it)
      boolean orders = player.isSecondaryUseActive() || player.getVehicle() instanceof DragonEntity dragon && dragon.holdsSneakKey(player);
      //#endif
      player.startUsingItem(hand);
      if (player instanceof ServerPlayer caller) {
         level.playSound(null, player, ModSounds.get(orders ? ModSounds.HORN_ORDER : ModSounds.HORN_CALL), SoundSource.PLAYERS, orders ? 4.0F : 8.0F, 1.0F);
         if (orders) {
            HornCall.order(caller, name(stack));
         } else {
            HornCall.call(caller, name(stack));
         }

         player.awardStat(Stats.ITEM_USED.get(this));
      }

      int rest = orders ? ORDER_COOLDOWN : CALL_COOLDOWN;
      //#if MC >= 12102
      player.getCooldowns().addCooldown(stack, rest);
      return InteractionResult.CONSUME;
      //#else
      player.getCooldowns().addCooldown(this, rest);
      return InteractionResultHolder.consume(stack);
      //#endif
   }

   //#if MC >= 12102
   public ItemUseAnimation getUseAnimation(ItemStack stack) {
      return ItemUseAnimation.TOOT_HORN;
   }
   //#else
   public UseAnim getUseAnimation(ItemStack stack) {
      return UseAnim.TOOT_HORN;
   }
   //#endif

   //#if MC >= 12100
   public int getUseDuration(ItemStack stack, LivingEntity user) {
   //#else
   public int getUseDuration(ItemStack stack) {
   //#endif
      return USE_TICKS;
   }

   /** the name it got in an anvil, or null */
   private static String name(ItemStack stack) {
      //#if MC >= 12005
      Component name = (Component)stack.get(DataComponents.CUSTOM_NAME);
      //#else
      Component name = stack.hasCustomHoverName() ? stack.getHoverName() : null;
      //#endif
      return name == null ? null : name.getString();
   }

   //#if MC >= 12105
   public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
      tooltip(tooltip);
   //#elif MC >= 12005 && MC < 12105
   public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
   //#else
   public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
   //#endif
      //#if MC < 12105
      tooltip(tooltip::add);
      //#endif
   }

   private static void tooltip(Consumer<Component> tooltip) {
      for (String line : new String[]{"call", "order", "name"}) {
         tooltip.accept(Component.translatable("item.skywyrms.dragon_horn." + line).withStyle(ChatFormatting.GRAY));
      }
   }
}
