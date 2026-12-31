package com.pokato.skywyrms.rig3;

import com.pokato.skywyrms.anim.AnimState;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.joml.Vector3f;

/**
 * Where the rider sits on a rig 3 dragon and where its breath comes out: two points of the model that move with the
 * pose (the seat with the chest, the mouth half way between the tips of snout and jaw - in the gap when it opens).
 * <p>
 * A client knows them exactly for the dragons it draws: DragonRig3Layer writes them down every frame, after the paws
 * were put on the ground (on stairs the body tips, and the rider has to go with the back that is drawn). A server -
 * and a client for a dragon it does not draw right now - poses the dragon from the clips alone.
 */
public final class Rig3Points {
   /** how many floats DRAWN keeps per dragon */
   public static final int DRAWN_SIZE = 11;
   /**
    * client: the dragons drawn last, by entity id - seat x, y, z and mouth x, y, z in blocks from the entity's position
    * (world axes), the age in ticks of the frame they are from, and how the seat is turned out of its place in the
    * standing dragon (a quaternion x, y, z, w in world axes: a rider leans by that)
    */
   public static final Map<Integer, float[]> DRAWN = new ConcurrentHashMap<>();
   /**
    * client: put the rider on the seat of every FRAME (DragonRig3Layer), not only of every tick. Off only to measure what
    * that is good for.
    */
   public static boolean glueRider = !"tick".equals(System.getProperty("skywyrms.rig3.rider"));
   /** client, test builds: the furthest a rider's hips were drawn from the seat of the dragon under it (blocks) */
   public static float riderGap;

   private final Rig3Data data;
   private final Rig3Animator animator;
   private final Rig3Pose pose;
   private final Vector3f point = new Vector3f();
   private final Vector3f other = new Vector3f();

   public Rig3Points(Rig3Data data) {
      this.data = data;
      this.animator = new Rig3Animator(data);
      this.pose = new Rig3Pose(data);
   }

   /** poses the dragon as the clips have it (the paws are not put on the ground: only a client that draws it does that) */
   public void pose(AnimState state) {
      this.animator.animate(this.pose, state);
      this.animator.bite(this.pose, state);
      this.pose.solve();
   }

   /** the seat (which = 0) or the mouth (1) of the pose made last, in blocks from the entity's position in world axes */
   public Vector3f world(int which, float yaw, float blocksPerUnit) {
      if (which == 0) {
         seat(this.data, this.pose, this.point);
      } else {
         mouth(this.data, this.pose, this.point, this.other);
      }
      return toWorld(this.point, yaw, blocksPerUnit);
   }

   /** the seat of a solved pose, in model units */
   public static Vector3f seat(Rig3Data data, Rig3Pose pose, Vector3f out) {
      return pose.point(data.seatBone, data.seat[0], data.seat[1], data.seat[2], out);
   }

   /** the mouth of a solved pose, in model units: half way between the point on the head and the point on the jaw */
   public static Vector3f mouth(Rig3Data data, Rig3Pose pose, Vector3f out, Vector3f tmp) {
      pose.point(data.mouthBone, data.mouth[0], data.mouth[1], data.mouth[2], out);
      pose.point(data.mouthJawBone, data.mouthJaw[0], data.mouthJaw[1], data.mouthJaw[2], tmp);
      return out.add(tmp).mul(0.5F);
   }

   /** model units (+Y up, the dragon faces -Z) to blocks from the entity's position in world axes, for a dragon drawn with this yaw */
   public static Vector3f toWorld(Vector3f p, float yaw, float blocksPerUnit) {
      double turn = Math.toRadians(180.0 - yaw);
      float cos = (float)Math.cos(turn);
      float sin = (float)Math.sin(turn);
      return p.set((p.x * cos + p.z * sin) * blocksPerUnit, p.y * blocksPerUnit, (-p.x * sin + p.z * cos) * blocksPerUnit);
   }
}
