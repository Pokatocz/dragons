package com.pokato.skywyrms.client.render;

import com.pokato.skywyrms.anim.Bone;
import com.pokato.skywyrms.anim.DragonAnimator;
import com.pokato.skywyrms.anim.Skeleton;
//#if MC < 12102
import com.pokato.skywyrms.entity.DragonEntity;
//#endif
import com.pokato.skywyrms.entity.DragonKind;
import com.pokato.skywyrms.entity.GeoData;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
//#if MC >= 12102
import net.minecraft.client.model.EntityModel;
//#else
import net.minecraft.client.model.HierarchicalModel;
//#endif
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.core.Direction;

//#if MC >= 12102
public class DragonModel extends EntityModel<DragonRenderState> {
//#else
public class DragonModel extends HierarchicalModel<DragonEntity> {
   public final DragonRenderState state = new DragonRenderState();
   private final ModelPart root;
//#endif
   private final Skeleton skeleton = new Skeleton();
   private final ModelPart[] parts;
   private final Bone[] bones;
   private final float[] rest;
   private final int[] gearOf;
   private final boolean gearPass;
   private static final float SHEET_GAP = 0.1F;

   //#if MC < 12102
   public ModelPart root() {
      return this.root;
   }

   //#endif
   public DragonModel(ModelPart root, GeoData geo) {
      this(root, geo, false);
   }

   /** gearPass: this copy of the model draws only the armor and saddlebags (DragonGearLayer), the normal one never draws them */
   public DragonModel(ModelPart root, GeoData geo, boolean gearPass) {
      //#if MC >= 12102
      super(root);
      //#else
      this.root = root;
      //#endif
      int count = geo.parts.size();
      this.parts = new ModelPart[count];
      this.bones = new Bone[count];
      this.rest = new float[count * 3];
      this.gearOf = new int[count];
      this.gearPass = gearPass;
      Map<String, ModelPart> byName = new HashMap<>();

      for (int i = 0; i < count; i++) {
         GeoData.Part part = geo.parts.get(i);
         ModelPart parent = part.parent == null ? root : byName.get(part.parent);
         ModelPart modelPart = parent.getChild(part.name);
         byName.put(part.name, modelPart);
         Bone bone = new Bone(part.name, part.px, part.py, part.pz, part.rx, part.ry, part.rz);
         this.skeleton.add(bone);
         this.parts[i] = modelPart;
         this.bones[i] = bone;
         this.rest[i * 3] = part.sx;
         this.rest[i * 3 + 1] = part.sy;
         this.rest[i * 3 + 2] = part.sz;
         this.gearOf[i] = part.gear;
         if (gearPass && part.gear == 0) {
            modelPart.skipDraw = true;
         }
      }
   }

   public static LayerDefinition createLayer(DragonKind kind) {
      GeoData geo = kind.geo();
      MeshDefinition mesh = new MeshDefinition();
      Map<String, PartDefinition> definitions = new HashMap<>();

      for (GeoData.Part part : geo.parts) {
         CubeListBuilder cubes = CubeListBuilder.create();

         for (GeoData.Cube cube : part.cubes) {
            cubes.texOffs(cube.u, cube.v).mirror(cube.mirror);
            if (cube.inflate != 0.0F || cube.w != 0.0F && cube.h != 0.0F && cube.d != 0.0F) {
               cubes.addBox(cube.x, cube.y, cube.z, cube.w, cube.h, cube.d, new CubeDeformation(cube.inflate));
            } else {
               addSheet(cubes, cube);
            }
         }

         PartDefinition parent = part.parent == null ? mesh.getRoot() : definitions.get(part.parent);
         definitions.put(
            part.name, parent.addOrReplaceChild(part.name, cubes, PartPose.offsetAndRotation(part.px, part.py, part.pz, part.rx, part.ry, part.rz))
         );
      }

      return LayerDefinition.create(mesh, geo.textureWidth, geo.textureHeight);
   }

   private static void addSheet(CubeListBuilder cubes, GeoData.Cube c) {
      float e = 0.05F;
      if (c.h == 0.0F) {
         cubes.addBox(c.x, c.y - e, c.z, c.w, 0.0F, c.d, EnumSet.of(Direction.DOWN));
         cubes.addBox(c.x, c.y + e, c.z, c.w, 0.0F, c.d, EnumSet.of(Direction.UP));
      } else if (c.w == 0.0F) {
         float s = c.mirror ? -e : e;
         cubes.addBox(c.x - s, c.y, c.z, 0.0F, c.h, c.d, EnumSet.of(Direction.WEST));
         cubes.addBox(c.x + s, c.y, c.z, 0.0F, c.h, c.d, EnumSet.of(Direction.EAST));
      } else {
         cubes.addBox(c.x, c.y, c.z - e, c.w, c.h, 0.0F, EnumSet.of(Direction.NORTH));
         cubes.addBox(c.x, c.y, c.z + e, c.w, c.h, 0.0F, EnumSet.of(Direction.SOUTH));
      }
   }

   //#if MC >= 12102
   public void setupAnim(DragonRenderState state) {
      super.setupAnim(state);
      this.pose(state);
   //#else
   public void setupAnim(DragonEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
      this.pose(this.state);
   //#endif
   }

   private void pose(DragonRenderState state) {
      DragonAnimator.animate(this.skeleton, state.anim);

      for (int i = 0; i < this.parts.length; i++) {
         ModelPart part = this.parts[i];
         Bone bone = this.bones[i];
         part.x = bone.x;
         part.y = bone.y;
         part.z = bone.z;
         part.xRot = bone.rx;
         part.yRot = bone.ry;
         part.zRot = bone.rz;
         part.xScale = bone.sx * this.rest[i * 3];
         part.yScale = bone.sy * this.rest[i * 3 + 1];
         part.zScale = bone.sz * this.rest[i * 3 + 2];
         part.visible = bone.visible;
         int gear = this.gearOf[i];
         if (gear != 0) {
            part.visible = this.gearPass && (gear == 1 ? state.armorTier > 0 : state.bags);
         }
      }
   }
}
