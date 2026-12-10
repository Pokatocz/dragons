package com.pokato.skywyrms.rig3;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 2.0: the pose of one rig 3 dragon in one frame: local angles and position offsets of every bone, blended from
 * keyframe clips and adjusted by code, and the bone matrices solved from them (Blockbench space, see Rig3Data).
 */
public final class Rig3Pose {
   private static final float RAD = (float)(Math.PI / 180.0);
   public final Rig3Data data;
   /** absolute local angles x, y, z per bone, degrees */
   public final float[] rot;
   /** position offset x, y, z per bone */
   public final float[] pos;
   public final Matrix4f[] world;
   private final float[] tmpRot;
   private final float[] tmpPos;

   public Rig3Pose(Rig3Data data) {
      this.data = data;
      int n = data.boneNames.length;
      this.rot = new float[n * 3];
      this.pos = new float[n * 3];
      this.tmpRot = new float[n * 3];
      this.tmpPos = new float[n * 3];
      this.world = new Matrix4f[n];
      for (int i = 0; i < n; i++) {
         this.world[i] = new Matrix4f();
      }
      this.reset();
   }

   /** back to the rest pose */
   public void reset() {
      System.arraycopy(this.data.rest, 0, this.rot, 0, this.rot.length);
      java.util.Arrays.fill(this.pos, 0.0F);
   }

   /** Blends a clip over what is already there: weight 1 replaces it, 0 leaves it. Bones the clip does not move go to rest. */
   public void layer(Rig3Data.Clip clip, float time, float weight) {
      if (clip == null || weight <= 0.0F) {
         return;
      }
      float u = clip.length > 0.0F ? time / clip.length : 0.0F;
      System.arraycopy(this.data.rest, 0, this.tmpRot, 0, this.tmpRot.length);
      java.util.Arrays.fill(this.tmpPos, 0.0F);
      for (int i = 0; i < clip.bones.length; i++) {
         int b = clip.bones[i] * 3;
         for (int c = 0; c < 3; c++) {
            this.tmpRot[b + c] = clip.sample(clip.rot[i], u, c);
         }
      }
      for (int i = 0; i < clip.posBones.length; i++) {
         int b = clip.posBones[i] * 3;
         for (int c = 0; c < 3; c++) {
            this.tmpPos[b + c] = clip.sample(clip.pos[i], u, c);
         }
      }
      if (weight >= 1.0F) {
         System.arraycopy(this.tmpRot, 0, this.rot, 0, this.rot.length);
         System.arraycopy(this.tmpPos, 0, this.pos, 0, this.pos.length);
      } else {
         for (int i = 0; i < this.rot.length; i++) {
            this.rot[i] += (this.tmpRot[i] - this.rot[i]) * weight;
            this.pos[i] += (this.tmpPos[i] - this.pos[i]) * weight;
         }
      }
   }

   /**
    * Lays a clip over what is already there: adds how the clip differs at `time` from its own first key, times weight.
    * So a look round or a yawn works on a dragon that stands as on one that sits. mirror: left and right swapped - only
    * right for clips that move nothing but bones on the middle line (neck, head, jaw).
    */
   public void addDelta(Rig3Data.Clip clip, float time, float weight, boolean mirror) {
      if (clip == null || weight <= 0.0F) {
         return;
      }
      float u = clip.length > 0.0F ? time / clip.length : 0.0F;
      for (int i = 0; i < clip.bones.length; i++) {
         int b = clip.bones[i] * 3;
         for (int c = 0; c < 3; c++) {
            float d = (clip.sample(clip.rot[i], u, c) - clip.sample(clip.rot[i], 0.0F, c)) * weight;
            this.rot[b + c] += mirror && c > 0 ? -d : d;
         }
      }
      for (int i = 0; i < clip.posBones.length; i++) {
         int b = clip.posBones[i] * 3;
         for (int c = 0; c < 3; c++) {
            float d = (clip.sample(clip.pos[i], u, c) - clip.sample(clip.pos[i], 0.0F, c)) * weight;
            this.pos[b + c] += mirror && c == 0 ? -d : d;
         }
      }
   }

   /** moves this pose towards another one of the same rig: weight 0 keeps it, 1 copies the other */
   public void blend(Rig3Pose other, float weight) {
      if (weight <= 0.0F) {
         return;
      }
      for (int i = 0; i < this.rot.length; i++) {
         this.rot[i] += (other.rot[i] - this.rot[i]) * weight;
         this.pos[i] += (other.pos[i] - this.pos[i]) * weight;
      }
   }

   /** adds degrees to the local angles of a bone (does nothing for a bone the rig does not have) */
   public void turn(int bone, float x, float y, float z) {
      if (bone >= 0) {
         this.rot[bone * 3] += x;
         this.rot[bone * 3 + 1] += y;
         this.rot[bone * 3 + 2] += z;
      }
   }

   public void set(int bone, float x, float y, float z) {
      if (bone >= 0) {
         this.rot[bone * 3] = x;
         this.rot[bone * 3 + 1] = y;
         this.rot[bone * 3 + 2] = z;
      }
   }

   public void move(int bone, float x, float y, float z) {
      if (bone >= 0) {
         this.pos[bone * 3] += x;
         this.pos[bone * 3 + 1] += y;
         this.pos[bone * 3 + 2] += z;
      }
   }

   /** bone matrices from the angles; bones are stored parents first */
   public void solve() {
      this.solveFrom(0);
   }

   /** solves bone `first` and everything stored after it again (after a change that only touches later bones) */
   public void solveFrom(int first) {
      Rig3Data d = this.data;
      for (int i = first; i < this.world.length; i++) {
         Matrix4f m = this.world[i];
         if (d.parent[i] < 0) {
            m.identity();
         } else {
            m.set(this.world[d.parent[i]]);
         }
         int k = i * 3;
         m.translate(this.pos[k] + d.pivot[k], this.pos[k + 1] + d.pivot[k + 1], this.pos[k + 2] + d.pivot[k + 2]);
         m.rotateZYX(this.rot[k + 2] * RAD, this.rot[k + 1] * RAD, this.rot[k] * RAD);
         m.translate(-d.pivot[k], -d.pivot[k + 1], -d.pivot[k + 2]);
      }
   }

   public Vector3f point(int bone, float x, float y, float z, Vector3f dest) {
      return this.world[bone].transformPosition(x, y, z, dest);
   }

   /**
    * World positions of the points of one wing skin into out (x, y, z per point).
    * billow: how far the free middle of every panel is pushed up out of the wing by the air (down when negative).
    */
   public void skin(Rig3Data.Skin s, float billow, float[] out) {
      Vector3f v = new Vector3f();
      int n = s.names.length;
      for (int i = 0; i < n; i++) {
         if (s.bone[i] >= 0) {
            this.world[s.bone[i]].transformPosition(s.local[i * 3], s.local[i * 3 + 1], s.local[i * 3 + 2], v);
            out[i * 3] = v.x;
            out[i * 3 + 1] = v.y;
            out[i * 3 + 2] = v.z;
         }
      }
      for (int i = 0; i < n; i++) {
         if (s.bone[i] < 0) {
            float x = 0.0F;
            float y = 0.0F;
            float z = 0.0F;
            for (int k = 0; k < s.of[i].length; k++) {
               int p = s.of[i][k] * 3;
               x += out[p] * s.weight[i][k];
               y += out[p + 1] * s.weight[i][k];
               z += out[p + 2] * s.weight[i][k];
            }
            int[] b = s.billow[i];
            if (b != null && billow != 0.0F) {
               float ax = out[b[1] * 3] - out[b[0] * 3];
               float ay = out[b[1] * 3 + 1] - out[b[0] * 3 + 1];
               float az = out[b[1] * 3 + 2] - out[b[0] * 3 + 2];
               float bx = out[b[2] * 3] - out[b[0] * 3];
               float by = out[b[2] * 3 + 1] - out[b[0] * 3 + 1];
               float bz = out[b[2] * 3 + 2] - out[b[0] * 3 + 2];
               float nx = ay * bz - az * by;
               float ny = az * bx - ax * bz;
               float nz = ax * by - ay * bx;
               float len = (float)Math.sqrt(nx * nx + ny * ny + nz * nz);
               if (len > 1.0E-5F) {
                  float k = (ny >= 0.0F ? billow : -billow) / len;
                  x += nx * k;
                  y += ny * k;
                  z += nz * k;
               }
            }
            out[i * 3] = x;
            out[i * 3 + 1] = y;
            out[i * 3 + 2] = z;
         }
      }
   }
}
