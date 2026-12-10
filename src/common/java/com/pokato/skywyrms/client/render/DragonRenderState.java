package com.pokato.skywyrms.client.render;

import com.pokato.skywyrms.anim.AnimState;
import com.pokato.skywyrms.entity.DragonKind;
//#if MC >= 12102
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
//#endif

//#if MC >= 12102
public class DragonRenderState extends LivingEntityRenderState {
//#else
public class DragonRenderState {
//#endif
   public DragonKind kind = DragonKind.EMBER;
   public DragonKind blood = DragonKind.EMBER;
   public final AnimState anim = new AnimState();
   /** 1.2.4: the local player's mount drawn see-through (no glow layer either) */
   public boolean seeThrough;
   /** 2.0: 0 = no armor, 1 iron .. 4 netherite */
   public int armorTier;
   public boolean bags;
   /** 2.0 rig 3: which dragon this is, so the renderer can keep what belongs to one dragon between frames (planted paws) */
   public int entityId;
   //#if MC < 12102
   /**
    * 2.0 rig 3: what the game itself keeps in a render state since 1.21.2 (where the dragon is in this frame, how its
    * body is turned, its age in ticks, its size, whether it is invisible). Before that the game hands the renderer the
    * dragon itself; DragonRenderer writes these down so that the rig 3 layer reads the same names in every version.
    */
   public double x;
   public double y;
   public double z;
   public float bodyRot;
   public float ageInTicks;
   public float ageScale = 1.0F;
   public boolean isInvisible;
   //#endif
}
