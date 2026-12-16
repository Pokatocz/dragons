package com.pokato.skywyrms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.pokato.skywyrms.Skywyrms;
import com.pokato.skywyrms.config.ModConfig;
//#if MC < 12102
import com.pokato.skywyrms.entity.DragonEntity;
//#endif
import com.pokato.skywyrms.entity.DragonKind;
import com.pokato.skywyrms.rig3.Rig3Animator;
import com.mojang.math.Axis;
import com.pokato.skywyrms.anim.AnimState;
import com.pokato.skywyrms.rig3.Rig3Data;
import com.pokato.skywyrms.rig3.Rig3Feet;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;
import com.pokato.skywyrms.rig3.Rig3Pose;
//#if MC >= 12109
import net.minecraft.client.renderer.SubmitNodeCollector;
//#else
import net.minecraft.client.renderer.MultiBufferSource;
//#endif
//#if MC < 12111
import net.minecraft.client.renderer.RenderType;
//#endif
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
//#if MC >= 12111
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
//#endif
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 2.0: draws a rig 3 dragon. The old models are ModelParts; this one is a list of textured quads per bone and one
 * triangle mesh per wing (the skin), so every vertex is computed here from the bone matrices of the pose and handed to
 * the game as custom geometry. The vertices of a frame are copied into their own array, because the game draws them
 * later than this method runs.
 * <p>
 * The same in every version of the game the mod is built for; what differs is how the game takes a layer's drawing
 * (1.21.9: collected and drawn later; before: drawn at once), what it hands a layer (1.21.2: a render state; before: the
 * entity - DragonRenderer then fills the model's own DragonRenderState) and how a vertex is written (1.21).
 */
//#if MC >= 12102
public class DragonRig3Layer extends RenderLayer<DragonRenderState, DragonModel> {
//#else
public class DragonRig3Layer extends RenderLayer<DragonEntity, DragonModel> {
//#endif
   /** floats per vertex: x, y, z, u, v, normal x, y, z */
   private static final int VERTEX = 8;
   private static final int FULL_BRIGHT = 15728880;
   private final DragonKind kind;
   private final Rig3Data data;
   private final Rig3Animator animator;
   private final Rig3Pose pose;
   /** by the dragon's blood (DragonKind.ordinal()): its own kind, or as a hybrid the colours of its other parent */
   private final RenderType[] body;
   private final RenderType[] bodyFaint;
   private final RenderType[] glow;
   /** the glow textures by blood, and which quads have anything that glows in them (found in the texture when first drawn) */
   private final String[] glowTexture;
   private final int[][] glowQuads;
   /** the texture of the gear (saddle, armor, saddlebags), one per tier of armor */
   private final RenderType[] gear;
   private final RenderType[] gearFaint;
   /**
    * how strong (of 255) the dragon its rider sees through is drawn, in first person and from behind. In first person
    * not at all: back, neck and head lie one behind the other right where the rider aims, and even at a tenth (the
    * least the game's shader draws) their layers add up to half a dragon.
    */
   private static final int FAINT_FIRST = Integer.getInteger("skywyrms.faint.first", 0);
   private static final int FAINT_THIRD = Integer.getInteger("skywyrms.faint.third", 90);
   private final int vertexCount;
   /** the vertices without the second copies of the wing skins at the end (the glow is drawn from both sides anyway) */
   private final int glowCount;
   private final float[][] skinPoints;
   private final Vector3f tmp = new Vector3f();
   private final Vector3f tmp2 = new Vector3f();
   /** the pose stack's matrices where the dragon is drawn in this frame, and a bone's matrix with it */
   private final Matrix4f view = new Matrix4f();
   private final org.joml.Matrix3f viewNormal = new org.joml.Matrix3f();
   private final Matrix4f boneView = new Matrix4f();
   /** how far each wing skin bulges in this frame (from the dragon's Rig3Frame) */
   private final float[] skinBulge = new float[2];
   /** the seat's bone in the standing dragon, turned back (to find how far a pose turns it), and two quaternions to work with */
   private final org.joml.Quaternionf seatRest = new org.joml.Quaternionf();
   private final org.joml.Quaternionf seatTurn = new org.joml.Quaternionf();
   private final org.joml.Quaternionf drawnTurn = new org.joml.Quaternionf();
   private final java.util.HashMap<Integer, Runtime> runtimes = new java.util.HashMap<>();
   /**
    * test builds: where the four paws of every drawn dragon were in the world in the last frame (x, z, height in units,
    * 1 when the paw is held on its place, how far it is from where the clip has it, blocks from the ground under it,
    * blocks over the lowest ground under it),
    * and as a fifth entry the age of that frame in ticks and the yaw the dragon was drawn with
    */
   public static final java.util.Map<Integer, double[][]> PAWS = new java.util.concurrent.ConcurrentHashMap<>();
   public static boolean recordPaws;
   /** for the game test: the time between the two frames (ms) at which Rig3Points.riderGap was largest */
   public static float riderGapMs;
   private static long seatFrame;
   private static int seatLogged;
   private static int guardLogged;
   /**
    * tail, neck and wing skin are drawn with springs (Rig3Springs). -Dskywyrms.rig3.springs=off draws them the way they
    * were before, without a memory - to compare the two.
    */
   private static final boolean SPRINGS = !"off".equals(System.getProperty("skywyrms.rig3.springs"));
   /** -Dskywyrms.rig3.glow=all draws the glow over every quad, as up to 2.0.0 - to compare */
   private static final boolean GLOW_ALL = "all".equals(System.getProperty("skywyrms.rig3.glow"));
   /** the guard against snaps (Rig3Frame). -Dskywyrms.rig3.guard=off draws every bone exactly where the clips put it - to compare. */
   private static final boolean GUARD = !"off".equals(System.getProperty("skywyrms.rig3.guard"));

   /**
    * a change of the age scale from one frame to the next bigger than this is a jump (a young dragon fed: 0.06 a bite);
    * the steps it grows by on its own are 0.003 (DragonEntity.updateGrowth), a grown dragon's never changes
    */
   private static final float SCALE_JUMP = 0.01F;
   /** -Dskywyrms.rig3.regrow=off: a dragon that grew at a bite keeps its frame (as before 9 Dec) - to compare */
   private static final boolean REGROW = !"off".equals(System.getProperty("skywyrms.rig3.regrow"));

   /** what one dragon keeps between frames */
   private static final class Runtime {
      /** the dragon posed for a frame, and what that keeps from frame to frame (the yaw it is drawn with, paws, springs) */
      final com.pokato.skywyrms.rig3.Rig3Frame frame;
      /** seat and mouth as drawn (Rig3Points.DRAWN) */
      final float[] drawn = new float[com.pokato.skywyrms.rig3.Rig3Points.DRAWN_SIZE];
      /** where the rider's seat was in the frame before (blocks from the dragon), and the age of that frame */
      final double[] seatWas = new double[3];
      float seatAge = Float.NaN;
      /** how far apart two frames usually are (ticks), and how far the frame before was from the one before it */
      float seatStep;
      float seatStepWas;
      /** how often the guard had stepped in when the game test looked last */
      int guardedSeen;
      /** the age scale it was posed at in the frame before */
      float scaleWas = Float.NaN;
      /** the arrays its vertices are written into: the body, what it wears, what glows */
      final Ring bodyRing = new Ring();
      final Ring gearRing = new Ring();
      final Ring glowRing = new Ring();

      Runtime(Rig3Data data) {
         this.frame = new com.pokato.skywyrms.rig3.Rig3Frame(data);
      }
   }

   /**
    * 2.0.1: three arrays for a frame's vertices, taken in turn. Up to 2.0.0 every frame of every dragon had a new one
    * (9000 vertices, a third of a megabyte): 16 dragons in sight, about 700 MB a second for the garbage collector, which
    * then stopped the game for a few milliseconds several times a second (measured in the game). An array
    * cannot be written again in the very next frame: since 1.21.9 the game draws what a layer hands it later, and a
    * dragon may be drawn twice in a frame (a shadow pass of a shader pack); by the third time round its vertices have
    * long been drawn.
    */
   private static final class Ring {
      private final float[][] slots = new float[3][];
      private int next;

      float[] take(int floats) {
         int i = this.next;
         this.next = (i + 1) % this.slots.length;
         float[] a = this.slots[i];
         if (a == null || a.length < floats) {
            a = this.slots[i] = new float[floats];
         }
         return a;
      }
   }

   //#if MC >= 12102
   public DragonRig3Layer(RenderLayerParent<DragonRenderState, DragonModel> parent, DragonKind kind, Rig3Data data) {
   //#else
   public DragonRig3Layer(RenderLayerParent<DragonEntity, DragonModel> parent, DragonKind kind, Rig3Data data) {
   //#endif
      super(parent);
      this.kind = kind;
      this.data = data;
      this.animator = new Rig3Animator(data);
      this.pose = new Rig3Pose(data);
      // Only the fronts of faces are drawn (not "no cull"). A render type that draws both sides lights the back of a face
      // the other way round since 1.21.11 (PER_FACE_LIGHTING in the entity shader) - and what is the back is decided by
      // the order of the corners. With one-sided faces the light is the same in every version: from above, as on every
      // mob. The quads come with their corners counter-clockwise seen from outside (export_game.py checks it); the wing
      // skins, which are seen from both sides, are put in twice, once each way round.
      DragonKind[] bloods = DragonKind.values();
      this.body = new RenderType[bloods.length];
      this.bodyFaint = new RenderType[bloods.length];
      this.glow = new RenderType[bloods.length];
      this.glowTexture = new String[bloods.length];
      this.glowQuads = new int[bloods.length][];
      for (DragonKind blood : bloods) {
         // a hybrid has the body of this kind in the colours of the other one (as in 1.x: hybrid/<body>_<blood>)
         String name = blood == kind ? kind.id() : "hybrid/" + kind.element() + "_" + blood.element();
         this.body[blood.ordinal()] = cutout("textures/entity/rig3/" + name + ".png");
         this.bodyFaint[blood.ordinal()] = faint("textures/entity/rig3/" + name + ".png");
         this.glowTexture[blood.ordinal()] = "textures/entity/rig3/" + name + "_glow.png";
         this.glow[blood.ordinal()] = eyes(this.glowTexture[blood.ordinal()]);
      }
      String[] tiers = com.pokato.skywyrms.item.DragonArmorItem.NAMES;
      this.gear = new RenderType[tiers.length];
      this.gearFaint = new RenderType[tiers.length];
      for (int i = 0; i < tiers.length; i++) {
         this.gear[i] = cutout("textures/entity/rig3/" + kind.id() + "_gear_" + tiers[i] + ".png");
         this.gearFaint[i] = faint("textures/entity/rig3/" + kind.id() + "_gear_" + tiers[i] + ".png");
      }
      int count = 0;
      int twice = 0;
      for (float[] quads : data.quads) {
         count += quads.length / Rig3Data.QUAD * 4;
      }
      this.skinPoints = new float[data.skins.length][];
      for (int s = 0; s < data.skins.length; s++) {
         this.skinPoints[s] = new float[data.skins[s].names.length * 3];
         count += data.skins[s].tris.length / 3 * 4;
         twice += data.skins[s].tris.length / 3 * 4;
      }
      this.glowCount = count;
      this.animator.tailLag = !SPRINGS; // (the springs do that here)
      if (data.seatBone >= 0) {
         Rig3Pose rest = new Rig3Pose(data);
         rest.reset();
         rest.solve();
         rest.world[data.seatBone].getNormalizedRotation(this.seatRest).invert();
      }
      this.vertexCount = count + twice;
   }

   /**
    * The dragon its rider sees through from behind (config riderSeeThrough "always"): the game's own render type for a
    * body that only its team can see - one-sided like the rest, see-through. 2.0 to 2.0.6 drew nothing at all there.
    */
   private static RenderType faint(String texture) {
      //#if MC >= 260300
      return RenderTypes.entityTranslucentCull(Skywyrms.id(texture));
      //#elif MC >= 260100
      return RenderTypes.entityTranslucentCullItemTarget(Skywyrms.id(texture));
      //#elif MC >= 12111
      return RenderTypes.itemEntityTranslucentCull(Skywyrms.id(texture));
      //#else
      return RenderType.itemEntityTranslucentCull(Skywyrms.id(texture));
      //#endif
   }

   private static RenderType cutout(String texture) {
      //#if MC >= 12111
      //#if MC >= 260100
      return RenderTypes.entityCutoutCull(Skywyrms.id(texture)); // (26.1 turned the names round: the plain one no longer culls)
      //#else
      return RenderTypes.entityCutout(Skywyrms.id(texture));
      //#endif
      //#else
      return RenderType.entityCutout(Skywyrms.id(texture));
      //#endif
   }

   private static RenderType eyes(String texture) {
      //#if MC >= 12111
      return RenderTypes.eyes(Skywyrms.id(texture));
      //#else
      return RenderType.eyes(Skywyrms.id(texture));
      //#endif
   }

   //#if MC >= 12109
   @Override
   public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, DragonRenderState state, float yRot, float xRot) {
      this.draw(poseStack, collector, light, state, LivingEntityRenderer.getOverlayCoords(state, 0.0F));
   }

   private static void send(PoseStack poseStack, SubmitNodeCollector sink, RenderType type, float[] v, int count, int light, int overlay, int alpha) {
      sink.submitCustomGeometry(poseStack, type, (pose, buffer) -> emit(pose, buffer, v, count, light, overlay, alpha));
   }

   private void draw(PoseStack poseStack, SubmitNodeCollector sink, int light, DragonRenderState state, int overlay) {
   //#else
   //#if MC >= 12102
   @Override
   public void render(PoseStack poseStack, MultiBufferSource buffer, int light, DragonRenderState state, float yRot, float xRot) {
      this.draw(poseStack, buffer, light, state, LivingEntityRenderer.getOverlayCoords(state, 0.0F));
   }
   //#else
   @Override
   public void render(PoseStack poseStack, MultiBufferSource buffer, int light, DragonEntity entity, float limbSwing, float limbSwingAmount, float partialTick,
      float ageInTicks, float netHeadYaw, float headPitch) {
      // (DragonRenderer has written what is read here into the model's own state before it drew the dragon)
      this.draw(poseStack, buffer, light, this.getParentModel().state, LivingEntityRenderer.getOverlayCoords(entity, 0.0F));
   }
   //#endif

   private static void send(PoseStack poseStack, MultiBufferSource sink, RenderType type, float[] v, int count, int light, int overlay, int alpha) {
      emit(poseStack.last(), sink.getBuffer(type), v, count, light, overlay, alpha);
   }

   private void draw(PoseStack poseStack, MultiBufferSource sink, int light, DragonRenderState state, int overlay) {
   //#endif
      if (this.runtimes.size() > 256) {
         this.runtimes.clear();
      }
      Runtime rt = this.runtimes.computeIfAbsent(state.entityId, id -> new Runtime(this.data));
      if (REGROW && !Float.isNaN(rt.scaleWas) && Math.abs(state.ageScale - rt.scaleWas) > SCALE_JUMP) {
         // a young dragon that grew at a bite: what its frame keeps of paws and ground is in units of the model at the
         // size it had (blocks / blocks per unit, from the world's zero), and no longer fits - it stood up on its hind legs
         // and stayed so (9 Dec). It is posed afresh, as one that has just come into sight.
         rt = new Runtime(this.data);
         this.runtimes.put(state.entityId, rt);
      }
      rt.scaleWas = state.ageScale;
      AnimState a = state.anim;
      // posed by Rig3Frame: the yaw it is drawn with, the clips, the springs, the paws on the ground - code that knows
      // nothing of the game, so the lab runs the very same
      float age = state.ageInTicks;
      Level level = Minecraft.getInstance().level;
      double feetY = state.y;
      this.columns.clear();
      rt.frame.guard = GUARD;
      rt.frame.pose(this.animator, this.pose, a, state.x, state.y, state.z, state.bodyRot, age, state.ageScale,
         level == null ? null : (gx, gz) -> this.ground(level, gx, gz, feetY), SPRINGS);
      float lag = rt.frame.lag;
      float blocksPerUnit = rt.frame.blocksPerUnit;
      this.skinBulge[0] = rt.frame.skinBulge[0];
      this.skinBulge[1] = rt.frame.skinBulge[1];
      if (recordPaws) {
         this.recordPaws(state, rt, blocksPerUnit);
         // the game test's log says when the guard against snaps stepped in, and for which bone
         if (rt.frame.guarded != rt.guardedSeen && guardLogged++ < 60 && rt.frame.guardedBone >= 0) {
            com.pokato.skywyrms.Skywyrms.LOGGER.info(String.format(java.util.Locale.ROOT, "[autotest] GUARD %d times at age %.2f, last for %s (%s): asked %.1f a tick, limit %.1f; step %.2f run %.2f fly %.2f",
               rt.frame.guarded - rt.guardedSeen, age, this.data.boneNames[rt.frame.guardedBone], rt.frame.guardedFor == 0 ? "turn" : rt.frame.guardedFor == 1 ? "shift" : "leg",
               rt.frame.guardedAsked, rt.frame.guardedLimit, a.step, a.run, a.fly));
         }
         rt.guardedSeen = rt.frame.guarded;
      }
      // where the rider sits and the breath comes out, as drawn in this frame (DragonEntity asks for them every tick)
      com.pokato.skywyrms.rig3.Rig3Points.toWorld(com.pokato.skywyrms.rig3.Rig3Points.seat(this.data, this.pose, this.tmp), rt.frame.yaw, blocksPerUnit);
      rt.drawn[0] = this.tmp.x;
      rt.drawn[1] = this.tmp.y;
      rt.drawn[2] = this.tmp.z;
      com.pokato.skywyrms.rig3.Rig3Points.toWorld(com.pokato.skywyrms.rig3.Rig3Points.mouth(this.data, this.pose, this.tmp, this.tmp2), rt.frame.yaw, blocksPerUnit);
      rt.drawn[3] = this.tmp.x;
      rt.drawn[4] = this.tmp.y;
      rt.drawn[5] = this.tmp.z;
      rt.drawn[6] = age;
      // how the seat is turned in this pose, in world axes (the model is drawn turned round Y by 180 - yaw): a rider leans with it
      this.pose.world[this.data.seatBone].getNormalizedRotation(this.seatTurn).mul(this.seatRest);
      this.drawnTurn.rotationY((float)Math.toRadians(180.0 - rt.frame.yaw));
      this.seatTurn.premul(this.drawnTurn).mul(this.drawnTurn.conjugate());
      rt.drawn[7] = this.seatTurn.x;
      rt.drawn[8] = this.seatTurn.y;
      rt.drawn[9] = this.seatTurn.z;
      rt.drawn[10] = this.seatTurn.w;
      if (com.pokato.skywyrms.rig3.Rig3Points.DRAWN.size() > 512) {
         com.pokato.skywyrms.rig3.Rig3Points.DRAWN.clear();
      }
      com.pokato.skywyrms.rig3.Rig3Points.DRAWN.put(state.entityId, rt.drawn);
      this.seatRider(state, rt);
      poseStack.pushPose();
      // Blockbench space (+Y up, ground y 0) -> the model space of the game (y down, ground 1.501 below the origin)
      float f = this.data.scale / this.kind.scale() / 16.0F;
      poseStack.translate(0.0F, 1.501F, 0.0F);
      poseStack.scale(-f, -f, f);
      //#if MC >= 260300
      poseStack.rotate(Axis.YP.rotationDegrees(lag));
      //#else
      poseStack.mulPose(Axis.YP.rotationDegrees(lag));
      //#endif
      // (A dragon under a potion of invisibility: like every invisible creature of the game it is not drawn, but what it
      // wears is. This layer is the whole dragon, so it has to ask - the game only leaves out the model, not the layers.)
      // 2.0.1: the vertices are written where the game draws them (the pose stack's matrix of this moment taken into each
      // bone's matrix), so that the game does not turn every one of them once more - a third of the time it took
      PoseStack.Pose last = poseStack.last();
      this.view.set(last.pose());
      this.viewNormal.set(last.normal());
      float[] v = this.vertices(rt.bodyRing.take(this.vertexCount * VERTEX));
      int n = this.vertexCount;
      boolean faint = state.seeThrough;
      int alpha = !faint ? 255 : Minecraft.getInstance().options.getCameraType().isFirstPerson() ? FAINT_FIRST : FAINT_THIRD;
      if (alpha <= 0) {
         poseStack.popPose(); // (posed all the same: the rider's seat and the dragon's mouth go by the pose drawn last)
         return;
      }
      boolean seen = !state.isInvisible;
      if (seen) {
         send(poseStack, sink, (faint ? this.bodyFaint : this.body)[state.blood.ordinal()], v, n, light, overlay, alpha);
      }
      if (this.data.gear != null && (a.saddled || state.armorTier > 0 || state.bags)) {
         // saddle, armor and saddlebags: boxes on the dragon's own bones, in the texture of the armor's tier
         int gn = this.gearCount(a.saddled, state.armorTier > 0, state.bags);
         if (gn > 0) {
            float[] g = this.gearVertices(a.saddled, state.armorTier > 0, state.bags, rt.gearRing.take(gn * VERTEX));
            int tier = Math.max(0, Math.min(this.gear.length - 1, state.armorTier - 1));
            send(poseStack, sink, (faint ? this.gearFaint : this.gear)[tier], g, gn, light, overlay, alpha);
         }
      }
      if (seen && !faint && ModConfig.get().dragonGlow) {
         // 2.0.1: only the quads that have something glowing in them (4 to 153 of more than 2000; up to 2.0.0 all of them
         // were drawn a second time, and as the glow is see-through the game sorted all of them by distance in every frame)
         int[] lit = GLOW_ALL ? null : this.glowQuads(state.blood, v);
         if (lit == null) {
            send(poseStack, sink, this.glow[state.blood.ordinal()], v, this.glowCount, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 255);
         } else if (lit.length > 0) {
            int quad = 4 * VERTEX;
            float[] g = rt.glowRing.take(lit.length * quad);
            for (int i = 0; i < lit.length; i++) {
               System.arraycopy(v, lit[i] * quad, g, i * quad, quad);
            }
            send(poseStack, sink, this.glow[state.blood.ordinal()], g, lit.length * 4, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 255);
         }
      }
      poseStack.popPose();
   }

   /**
    * The rider sits on the seat as it is drawn in every frame. The game moves a rider once a tick and draws it between
    * the places of the last two ticks - while the dragon's body is posed anew in every frame. When the body rises fast
    * (the leap of a take-off, a wing beat, the flare before landing) the rider was up to a tick behind: drawn up to
    * 0.58 blocks from the seat, sunk into the back. So in every frame the rider is given the seat of THIS frame's pose -
    * as an offset from the dragon, at the dragon's place of this tick and of the last one, so that it still flies along
    * with the dragon between ticks. It is drawn there from the next frame on (its place for this one was read before
    * the dragon was drawn): one frame late in the pose instead of one tick.
    */
   private void seatRider(DragonRenderState state, Runtime rt) {
      Level level = Minecraft.getInstance().level;
      if (level == null || !(level.getEntity(state.entityId) instanceof com.pokato.skywyrms.entity.DragonEntity dragon)) {
         return;
      }
      net.minecraft.world.entity.Entity rider = dragon.getFirstPassenger();
      if (rider == null) {
         return;
      }
      net.minecraft.world.phys.Vec3 hips = com.pokato.skywyrms.entity.DragonEntity.hips(rider, dragon);
      double ox = rt.drawn[0] - hips.x;
      double oy = rt.drawn[1] - hips.y;
      double oz = rt.drawn[2] - hips.z;
      float partial = Mth.clamp(state.ageInTicks - dragon.tickCount, 0.0F, 1.0F);
      double dx = Mth.lerp(partial, rider.xo, rider.getX()) - (state.x + ox);
      double dy = Mth.lerp(partial, rider.yo, rider.getY()) - (state.y + oy);
      double dz = Mth.lerp(partial, rider.zo, rider.getZ()) - (state.z + oz);
      long frame = System.nanoTime();
      float gap = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (gap > com.pokato.skywyrms.rig3.Rig3Points.riderGap) {
         com.pokato.skywyrms.rig3.Rig3Points.riderGap = gap;
         riderGapMs = seatFrame == 0L ? 0.0F : (frame - seatFrame) / 1.0E6F;
      }
      if (recordPaws && gap > 0.15F && seatLogged++ < 40) {
         net.minecraft.world.phys.Vec3 v = dragon.getDeltaMovement();
         com.pokato.skywyrms.Skywyrms.LOGGER.info(String.format(java.util.Locale.ROOT,
            "[autotest] SEAT GAP %.3f at age %.2f (the frame before at %.2f, %.0f ms ago; that one %.2f ticks after its own; usual %.2f): the rider is off by %.3f %.3f %.3f,"
               + " the seat went %.3f %.3f %.3f from the dragon since; the dragon at %.3f %.3f %.3f (tick: %.3f %.3f %.3f) moves %.3f %.3f %.3f a tick, on the ground %b, rider tick %d",
            gap, state.ageInTicks, rt.seatAge, seatFrame == 0L ? 0.0F : (frame - seatFrame) / 1.0E6F, rt.seatStepWas, rt.seatStep, dx, dy, dz,
            ox - rt.seatWas[0], oy - rt.seatWas[1], oz - rt.seatWas[2],
            state.x, state.y, state.z, dragon.getX(), dragon.getY(), dragon.getZ(), v.x, v.y, v.z, dragon.onGround(), rider.tickCount));
      }
      seatFrame = frame;
      if (com.pokato.skywyrms.rig3.Rig3Points.glueRider) {
         // (it is drawn there a frame later: by then the seat has gone on as it went since the frame before - at most a
         // fifth of a block, when a pose jumps)
         if (rt.seatAge == rt.frame.ageBefore && !Float.isNaN(rt.seatAge)) {
            // A frame that took long (a busy computer) has the seat far from where it was - and the next frame will not
            // take as long again: the seat goes on for the time a frame usually takes, not for as long as this one took.
            // (By reasoning, 7 Dec; not measured: the gaps of that day turned out to be another matter - see the check
            // rig3_rider_on_seat in AutoTest.)
            float step = state.ageInTicks - rt.seatAge;
            float ahead = rt.seatStep > 0.0F && step > rt.seatStep ? rt.seatStep / step : 1.0F;
            ox += Mth.clamp((ox - rt.seatWas[0]) * ahead, -0.2, 0.2);
            oy += Mth.clamp((oy - rt.seatWas[1]) * ahead, -0.2, 0.2);
            oz += Mth.clamp((oz - rt.seatWas[2]) * ahead, -0.2, 0.2);
            if (step > 0.0F) {
               // (a long frame counts as twice the usual at most: one of them does not make long frames usual)
               rt.seatStep = rt.seatStep > 0.0F ? rt.seatStep + (Math.min(step, 2.0F * rt.seatStep) - rt.seatStep) * 0.2F : step;
               rt.seatStepWas = step;
            }
         }
         rider.setPos(dragon.getX() + ox, dragon.getY() + oy, dragon.getZ() + oz);
         rider.xo = rider.xOld = dragon.xo + ox;
         rider.yo = rider.yOld = dragon.yo + oy;
         rider.zo = rider.zOld = dragon.zo + oz;
      }
      rt.seatWas[0] = rt.drawn[0] - hips.x;
      rt.seatWas[1] = rt.drawn[1] - hips.y;
      rt.seatWas[2] = rt.drawn[2] - hips.z;
      rt.seatAge = state.ageInTicks;
   }

   /** a block column whose ground was not looked up in this frame yet; one whose blocks are not the same all over (stairs): ask for the very spot */
   private static final double UNSEEN = Double.MAX_VALUE;
   private static final double UNEVEN = -Double.MAX_VALUE;
   /** the ground of the block columns looked at in this frame (Rig3Feet asks about a hundred spots a frame, in a dozen columns) */
   private final it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap columns = new it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap();

   {
      this.columns.defaultReturnValue(UNSEEN);
   }

   /** groundAt, with what was found for a whole block column kept for the frame */
   private double ground(Level level, double x, double z, double feetY) {
      int bx = Mth.floor(x);
      int bz = Mth.floor(z);
      long key = ((long)bx << 32) ^ (bz & 0xFFFFFFFFL);
      double top = this.columns.get(key);
      if (top == UNSEEN) {
         top = column(level, bx, bz, feetY);
         this.columns.put(key, top);
      }
      return top == UNEVEN ? groundAt(level, x, z, feetY) : top;
   }

   /** the ground of a whole block column as groundAt finds it, or UNEVEN when a block in it is not one box from edge to edge */
   private static double column(Level level, int bx, int bz, double feetY) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      double most = feetY + 1.3;
      double[] box = new double[2];
      for (int by = Mth.floor(most); by >= Mth.floor(feetY - 3.2); by--) {
         pos.set(bx, by, bz);
         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
         if (shape.isEmpty()) {
            continue;
         }
         box[0] = 0.0;
         shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
            box[0] += x1 <= 1.0E-6 && z1 <= 1.0E-6 && x2 >= 1.0 - 1.0E-6 && z2 >= 1.0 - 1.0E-6 ? 1.0 : 100.0;
            box[1] = y2;
         });
         if (box[0] != 1.0) {
            return UNEVEN;
         }
         if (by + box[1] <= most) {
            return by + box[1];
         }
      }
      return Double.NaN;
   }

   /**
    * The top of the ground at (x, z) that a paw of a dragon standing at feetY can be on: the highest top of a collision
    * box there that is no more than a step above its feet (what is higher is a wall), looked for down to three blocks
    * below them. NaN where there is none: over an edge that deep the paw stays level with the feet.
    */
   public static double groundAt(Level level, double x, double z, double feetY) {
      BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
      int bx = Mth.floor(x);
      int bz = Mth.floor(z);
      double fx = x - bx;
      double fz = z - bz;
      double most = feetY + 1.3;
      double[] top = new double[1];
      for (int by = Mth.floor(most); by >= Mth.floor(feetY - 3.2); by--) {
         pos.set(bx, by, bz);
         VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
         if (shape.isEmpty()) {
            continue;
         }
         // a stair or a slab is lower in places: the boxes of the shape that are over this very spot
         top[0] = Double.NaN;
         final int y0 = by;
         shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
            if (fx >= x1 && fx <= x2 && fz >= z1 && fz <= z2 && y0 + y2 <= most && !(y0 + y2 <= top[0])) {
               top[0] = y0 + y2;
            }
         });
         if (!Double.isNaN(top[0])) {
            return top[0];
         }
      }
      return Double.NaN;
   }

   /** test builds: the joints of each leg below the shoulder, and points on the underside of body and tail (Ember; as in Rig3Check) */
   private static final String[][] LEG_PARTS = {{"arm_l", "forearm_l", "paw_fr_l"}, {"arm_r", "forearm_r", "paw_fr_r"},
      {"thigh_l", "shin_l", "hock_l", "foot_b_l"}, {"thigh_r", "shin_r", "hock_r", "foot_b_r"}};
   private static final String[] UNDER_BONE = {"chest", "chest", "belly", "hips", "hips", "tail2", "tail4", "tail6", "tail7"};
   private static final float[][] UNDER = {{0.0F, 9.6F, -15.0F}, {0.0F, 9.6F, -5.0F}, {0.0F, 12.4F, 2.0F}, {0.0F, 11.8F, 15.5F}, {0.0F, 13.9F, 19.5F},
      {0.0F, 14.0F, 29.0F}, {0.0F, 15.3F, 43.0F}, {0.0F, 16.9F, 56.0F}, {0.0F, 14.6F, 64.5F}};

   /** how deep (blocks) a point of the pose is in the ground; 0 when it is above it */
   private double depth(Level level, DragonRenderState state, Vector3f at, double cos, double sin, float blocksPerUnit) {
      double g = groundAt(level, state.x + (at.x * cos + at.z * sin) * blocksPerUnit, state.z + (-at.x * sin + at.z * cos) * blocksPerUnit, state.y);
      return Double.isNaN(g) ? 0.0 : Math.max(0.0, g - (state.y + at.y * blocksPerUnit));
   }

   private void recordPaws(DragonRenderState state, Runtime rt, float blocksPerUnit) {
      float yaw = rt.frame.yaw;
      double turn = Math.toRadians(180.0 - yaw);
      double cos = Math.cos(turn);
      double sin = Math.sin(turn);
      String[] toes = {"toes_f_l", "toes_f_r", "toes_b_l", "toes_b_r"};
      double[][] out = new double[6][];
      out[4] = new double[] {state.ageInTicks, yaw, rt.frame.feet.bodyPitch()};
      // [5]: how deep (blocks) the middle of a leg part, the underside of the body and the tail are in the ground
      out[5] = new double[3];
      Level world = Minecraft.getInstance().level;
      if (world != null) {
         Vector3f at = new Vector3f();
         Vector3f before = new Vector3f();
         for (String[] chain : LEG_PARTS) {
            for (int k = 0; k < chain.length; k++) {
               int b = this.data.bone(chain[k]);
               if (b < 0) {
                  continue;
               }
               this.pose.point(b, this.data.pivot[b * 3], this.data.pivot[b * 3 + 1], this.data.pivot[b * 3 + 2], at);
               if (k > 0) {
                  out[5][0] = Math.max(out[5][0], this.depth(world, state, at, cos, sin, blocksPerUnit));
                  out[5][0] = Math.max(out[5][0], this.depth(world, state, new Vector3f(at).add(before).mul(0.5F), cos, sin, blocksPerUnit));
               }
               before.set(at);
            }
         }
         for (int k = 0; k < UNDER.length; k++) {
            int b = this.data.bone(UNDER_BONE[k]);
            if (b >= 0) {
               this.pose.point(b, UNDER[k][0], UNDER[k][1], UNDER[k][2], at);
               int which = k < 5 ? 1 : 2;
               out[5][which] = Math.max(out[5][which], this.depth(world, state, at, cos, sin, blocksPerUnit));
            }
         }
      }
      for (int i = 0; i < 4; i++) {
         int b = this.data.bone(toes[i]);
         this.pose.point(b, this.data.pivot[b * 3], this.data.pivot[b * 3 + 1], this.data.pivot[b * 3 + 2], this.tmp);
         out[i] = new double[] {state.x + (this.tmp.x * cos + this.tmp.z * sin) * blocksPerUnit, state.z + (-this.tmp.x * sin + this.tmp.z * cos) * blocksPerUnit,
            this.tmp.y, rt.frame.feet.standing(i) ? 1.0 : 0.0, rt.frame.feet.offset(i), 0.0, 0.0};
         Level level = Minecraft.getInstance().level;
         if (level != null) {
            // a paw stands on the highest ground under its palm and toes (Rig3Feet.PAW_X): [5] and [6] how far above that
            // its underside is (less than 0: a part of the paw is in a block)
            // (with a little to spare at its edges, both ways: in a block when lower than the ground under its inner part,
            // off the ground when on none of the heights of ground found under it or right at its edge)
            double inner = -1.0E9;
            double height = state.y + this.tmp.y * blocksPerUnit;
            double near = 1.0E9;
            // (the inner part is 1.2 units in from the paw's edge - Rig3Feet.PAW_IN, what the rig itself keeps out of a
            // block at once: see the same measure in tools/dragonlab/javatest/Rig3Check)
            for (float fx = -3.9F; fx < 3.95F; fx += 0.65F) {
               for (float fz = -4.4F; fz < 10.45F; fz += 0.74F) {
                  double g = groundAt(level, out[i][0] + (fx * cos + fz * sin) * blocksPerUnit, out[i][1] + (-fx * sin + fz * cos) * blocksPerUnit, state.y);
                  g = Double.isNaN(g) ? state.y : g;
                  near = Math.abs(height - g) < Math.abs(near) ? height - g : near;
                  if (Math.abs(fx) < 2.3F && fz > -2.8F && fz < 8.8F) {
                     inner = Math.max(inner, g);
                  }
               }
            }
            out[i][5] = near;
            out[i][6] = height - inner;
         }
      }
      PAWS.put(state.entityId, out);
   }

   /** the vertices as they are (already where the pose stack had the dragon when it was handed over: `pose` is that one) */
   private static void emit(PoseStack.Pose pose, VertexConsumer buffer, float[] v, int count, int light, int overlay, int alpha) {
      //#if MC >= 12100
      for (int i = 0; i < count; i++) {
         int k = i * VERTEX;
         buffer.addVertex(v[k], v[k + 1], v[k + 2]).setColor(alpha << 24 | 0xFFFFFF).setUv(v[k + 3], v[k + 4]).setOverlay(overlay).setLight(light)
            .setNormal(v[k + 5], v[k + 6], v[k + 7]);
      }
      //#else
      // (before 1.21 a vertex is written piece by piece in the order of the format and closed by hand)
      for (int i = 0; i < count; i++) {
         int k = i * VERTEX;
         buffer.vertex(v[k], v[k + 1], v[k + 2]).color(255, 255, 255, alpha).uv(v[k + 3], v[k + 4]).overlayCoords(overlay).uv2(light)
            .normal(v[k + 5], v[k + 6], v[k + 7]).endVertex();
      }
      //#endif
   }

   /** how many vertices the gear the dragon wears in this frame has (the sets asked for) */
   private int gearCount(boolean saddle, boolean armor, boolean bags) {
      boolean[] on = {saddle, armor, bags};
      int count = 0;
      for (int s = 0; s < on.length; s++) {
         if (on[s]) {
            for (float[] q : this.data.gear[s]) {
               count += q.length / Rig3Data.QUAD * 4;
            }
         }
      }
      return count;
   }

   /** the gear the dragon wears in this frame (the sets asked for), posed like the body, written into `out` */
   private float[] gearVertices(boolean saddle, boolean armor, boolean bags, float[] out) {
      boolean[] on = {saddle, armor, bags};
      int o = 0;
      for (int s = 0; s < on.length; s++) {
         if (on[s]) {
            o = this.quadVertices(this.data.gear[s], out, o);
         }
      }
      return out;
   }

   /** which quads of the first glowCount vertices have anything that glows in them (null: all of them) */
   private int[] glowQuads(DragonKind blood, float[] v) {
      int b = blood.ordinal();
      if (this.glowQuads[b] == null) {
         this.glowQuads[b] = litQuads(this.glowTexture[b], v, this.glowCount / 4);
      }
      return this.glowQuads[b].length == 1 && this.glowQuads[b][0] < 0 ? null : this.glowQuads[b];
   }

   /**
    * The quads whose part of the texture (the rectangle round their corners' UVs) has a pixel that is not see-through
    * and not black - the glow is added to what is under it, so black adds nothing either. Read from the texture the game
    * has (a resource pack's too), once a layer (the layers are made anew when the resources are reloaded). When it cannot
    * be read: {-1}, all of them, as up to 2.0.0.
    */
   private static int[] litQuads(String texture, float[] v, int quads) {
      try (java.io.InputStream in = Minecraft.getInstance().getResourceManager().getResource(Skywyrms.id(texture)).orElseThrow().open();
           com.mojang.blaze3d.platform.NativeImage image = com.mojang.blaze3d.platform.NativeImage.read(in)) {
         int w = image.getWidth();
         int h = image.getHeight();
         int[] lit = new int[quads];
         int n = 0;
         for (int q = 0; q < quads; q++) {
            float u0 = Float.MAX_VALUE;
            float u1 = -Float.MAX_VALUE;
            float v0 = Float.MAX_VALUE;
            float v1 = -Float.MAX_VALUE;
            for (int c = 0; c < 4; c++) {
               int k = (q * 4 + c) * VERTEX;
               u0 = Math.min(u0, v[k + 3]);
               u1 = Math.max(u1, v[k + 3]);
               v0 = Math.min(v0, v[k + 4]);
               v1 = Math.max(v1, v[k + 4]);
            }
            int x0 = Mth.clamp(Mth.floor(u0 * w), 0, w - 1);
            int x1 = Mth.clamp(Math.max(x0 + 1, Mth.ceil(u1 * w)), 1, w);
            int y0 = Mth.clamp(Mth.floor(v0 * h), 0, h - 1);
            int y1 = Mth.clamp(Math.max(y0 + 1, Mth.ceil(v1 * h)), 1, h);
            boolean glows = false;
            for (int y = y0; y < y1 && !glows; y++) {
               for (int x = x0; x < x1 && !glows; x++) {
                  //#if MC >= 12102
                  int px = image.getPixel(x, y);
                  //#else
                  int px = image.getPixelRGBA(x, y);
                  //#endif
                  glows = (px >>> 24) != 0 && (px & 0xFFFFFF) != 0; // (alpha is the top byte in both orders, ARGB and ABGR)
               }
            }
            if (glows) {
               lit[n++] = q;
            }
         }
         return java.util.Arrays.copyOf(lit, n);
      } catch (Throwable t) {
         Skywyrms.LOGGER.warn("Dragons: cannot read {} ({}), all of the dragon is drawn with it", texture, t.toString());
         return new int[]{-1};
      }
   }

   /**
    * the quads of every bone, moved by the bone's matrix of this pose and then by the pose stack's (view), written into
    * `out` from `o` on; returns where it ended. The normals as the game turned them up to 2.0.0: by the pose stack's
    * normal matrix, made one long.
    */
   private int quadVertices(float[][] quads, float[] out, int o) {
      Vector3f p = this.tmp;
      for (int b = 0; b < quads.length; b++) {
         float[] q = quads[b];
         if (q.length == 0) {
            continue;
         }
         Matrix4f world = this.pose.world[b];
         Matrix4f m = this.boneView.set(this.view).mul(world);
         for (int k = 0; k < q.length; k += Rig3Data.QUAD) {
            world.transformDirection(q[k + 20], q[k + 21], q[k + 22], p);
            this.viewNormal.transform(p).normalize();
            float nx = p.x;
            float ny = p.y;
            float nz = p.z;
            for (int c = 0; c < 4; c++) {
               int i = k + c * 5;
               m.transformPosition(q[i], q[i + 1], q[i + 2], p);
               out[o++] = p.x;
               out[o++] = p.y;
               out[o++] = p.z;
               out[o++] = q[i + 3];
               out[o++] = q[i + 4];
               out[o++] = nx;
               out[o++] = ny;
               out[o++] = nz;
            }
         }
      }
      return o;
   }

   /** every vertex of this frame in Blockbench space, written into `out`: the quads of all bones, then the wing skins (triangles as quads) */
   private float[] vertices(float[] out) {
      int o = this.quadVertices(this.data.quads, out, 0);
      Vector3f p = this.tmp;
      int skinsFrom = o;
      for (int s = 0; s < this.data.skins.length; s++) {
         Rig3Data.Skin skin = this.data.skins[s];
         float[] pts = this.skinPoints[s];
         this.pose.skin(skin, SPRINGS ? this.skinBulge[Math.min(s, 1)] : this.animator.billow, pts);
         for (int t = 0; t < skin.tris.length; t += 3) {
            int a = skin.tris[t];
            int b = skin.tris[t + 1];
            int c = skin.tris[t + 2];
            float ux = pts[b * 3] - pts[a * 3];
            float uy = pts[b * 3 + 1] - pts[a * 3 + 1];
            float uz = pts[b * 3 + 2] - pts[a * 3 + 2];
            float wx = pts[c * 3] - pts[a * 3];
            float wy = pts[c * 3 + 1] - pts[a * 3 + 1];
            float wz = pts[c * 3 + 2] - pts[a * 3 + 2];
            float nx = uy * wz - uz * wy;
            float ny = uz * wx - ux * wz;
            float nz = ux * wy - uy * wx;
            float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1.0E-6F) {
               nx = 0.0F;
               ny = 1.0F;
               nz = 0.0F;
               len = 1.0F;
            }
            if (ny < 0.0F) {
               len = -len; // the skin is lit as if seen from above on both sides
            }
            this.viewNormal.transform(nx / len, ny / len, nz / len, this.tmp2).normalize();
            for (int corner = 0; corner < 4; corner++) {
               int i = corner == 0 ? a : corner == 1 ? b : c;
               this.view.transformPosition(pts[i * 3], pts[i * 3 + 1], pts[i * 3 + 2], p);
               out[o++] = p.x;
               out[o++] = p.y;
               out[o++] = p.z;
               out[o++] = skin.uv[i * 2];
               out[o++] = skin.uv[i * 2 + 1];
               out[o++] = this.tmp2.x;
               out[o++] = this.tmp2.y;
               out[o++] = this.tmp2.z;
            }
         }
      }
      // the skins once more the other way round, with the same normals: whichever side is looked at, its front is drawn
      int skinsTo = o;
      for (int k = skinsFrom; k < skinsTo; k += 4 * VERTEX) {
         for (int corner = 3; corner >= 0; corner--) {
            System.arraycopy(out, k + corner * VERTEX, out, o, VERTEX);
            o += VERTEX;
         }
      }
      return out;
   }
}
