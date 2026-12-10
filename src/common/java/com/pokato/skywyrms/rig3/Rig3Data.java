package com.pokato.skywyrms.rig3;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 2.0: a rig 3 dragon as written by tools/dragonlab/export_game.py (assets/skywyrms/dragon_rig3/&lt;id&gt;.json and
 * &lt;id&gt;_anim.json). Everything is in Blockbench space: +Y up, the dragon faces -Z, its right side is +X, the ground is
 * y 0, 1 unit = 1 texel. Angles are degrees, Euler ZYX. A bone's matrix is
 * parent * T(position offset) * T(pivot) * Rz * Ry * Rx * T(-pivot). Quads are already in the space of their bone.
 */
public final class Rig3Data {
   private static final Map<String, Rig3Data> CACHE = new HashMap<>();
   private static final Rig3Data MISSING = new Rig3Data();
   /** floats per quad: 4 corners of x, y, z, u, v (counter-clockwise seen from outside: the front of the face) and one normal */
   public static final int QUAD = 23;

   public final float scale;
   public final String[] boneNames;
   public final int[] parent;
   /** pivot x, y, z per bone */
   public final float[] pivot;
   /** rest angles x, y, z per bone, degrees */
   public final float[] rest;
   public final float[][] quads;
   public final Map<String, Integer> boneIndex = new HashMap<>();
   public final int seatBone;
   public final float[] seat;
   public final float[] seatRest;
   public final int mouthBone;
   public final float[] mouth;
   /** the breath comes out half way between `mouth` (on the head) and this point on the jaw */
   public final int mouthJawBone;
   public final float[] mouthJaw;
   public final Skin[] skins;
   public final Map<String, Clip> clips = new LinkedHashMap<>();
   /** how far the bone of the right eyelid moves (in its parent) to close the eye; the left one mirrors x */
   public final float[] lidOut = new float[3];
   public final float walkStride;
   /** the part of a walk cycle a paw stands on the ground */
   public final float walkDuty;
   /** the ways of moving on the ground, slowest first (walk, trot, gallop): the clip of each */
   public final String[] gaitClip;
   /** units the body covers in one cycle of each gait */
   public final float[] gaitDistance;
   /** the part of a cycle a paw stands on the ground in each gait */
   public final float[] gaitDuty;
   /** units per second from which each gait is used */
   public final float[] gaitFrom;

   /**
    * The fastest each bone may turn (degrees a tick) and shift (units a tick) before the guard against snaps steps in
    * (Rig3Frame): a little more than the bone ever does in the approved rides. Measured by the lab
    * (tools/dragonlab/animlab.py limits) and kept in <id>_limits.json; null when a dragon has no such file - no guard.
    */
   public float[] slewRot;
   public float[] slewPos;
   /**
    * What a tamed dragon wears - a set each for GEAR_SETS (saddle, armor, saddlebags): quads per bone, laid out like
    * `quads`, in the gear's own texture (one per tier of armor; saddle and bags are the same in all of them). From
    * <id>_gear.json (tools/dragonlab/ember_gear.py); null when a dragon has no such file - it then wears nothing.
    */
   public float[][][] gear;
   public static final String[] GEAR_SETS = {"saddle", "armor", "bags"};

   private Rig3Data() {
      this.scale = 1.0F;
      this.boneNames = new String[0];
      this.parent = new int[0];
      this.pivot = new float[0];
      this.rest = new float[0];
      this.quads = new float[0][];
      this.seatBone = -1;
      this.seat = new float[3];
      this.seatRest = new float[3];
      this.mouthBone = -1;
      this.mouth = new float[3];
      this.mouthJawBone = -1;
      this.mouthJaw = new float[3];
      this.skins = new Skin[0];
      this.walkStride = 1.0F;
      this.walkDuty = 0.66F;
      this.gaitClip = new String[] {"walk"};
      this.gaitDistance = new float[] {1.0F};
      this.gaitDuty = new float[] {0.66F};
      this.gaitFrom = new float[] {0.0F};
   }

   private Rig3Data(JsonObject model, JsonObject anim) {
      this.scale = model.get("scale").getAsFloat();
      JsonArray bones = model.getAsJsonArray("bones");
      int count = bones.size();
      this.boneNames = new String[count];
      this.parent = new int[count];
      this.pivot = new float[count * 3];
      this.rest = new float[count * 3];
      this.quads = new float[count][];
      for (int i = 0; i < count; i++) {
         JsonObject b = bones.get(i).getAsJsonObject();
         this.boneNames[i] = b.get("name").getAsString();
         this.boneIndex.put(this.boneNames[i], i);
         this.parent[i] = b.get("parent").isJsonNull() ? -1 : this.boneIndex.get(b.get("parent").getAsString());
         copy(b.getAsJsonArray("pivot"), this.pivot, i * 3);
         copy(b.getAsJsonArray("rot"), this.rest, i * 3);
         JsonArray quads = b.getAsJsonArray("quads");
         float[] q = new float[quads.size() * QUAD];
         for (int k = 0; k < quads.size(); k++) {
            copy(quads.get(k).getAsJsonArray(), q, k * QUAD);
         }
         this.quads[i] = q;
      }
      this.seatBone = this.boneIndex.get(model.get("seat_bone").getAsString());
      this.seat = floats(model.getAsJsonArray("seat"));
      this.seatRest = floats(model.getAsJsonArray("seat_rest"));
      this.mouthBone = this.boneIndex.get(model.get("mouth_bone").getAsString());
      this.mouth = floats(model.getAsJsonArray("mouth"));
      this.mouthJawBone = model.has("jaw_bone") ? this.boneIndex.get(model.get("jaw_bone").getAsString()) : this.mouthBone;
      this.mouthJaw = model.has("mouth_jaw") ? floats(model.getAsJsonArray("mouth_jaw")) : this.mouth;
      List<Skin> skins = new ArrayList<>();
      for (Map.Entry<String, JsonElement> e : model.getAsJsonObject("skin").entrySet()) {
         skins.add(new Skin(e.getValue().getAsJsonObject(), this.boneIndex));
      }
      this.skins = skins.toArray(new Skin[0]);
      this.walkStride = anim.get("walk_stride").getAsFloat();
      if (anim.has("lid_out")) {
         for (int i = 0; i < 3; i++) {
            this.lidOut[i] = anim.getAsJsonArray("lid_out").get(i).getAsFloat();
         }
      }
      this.walkDuty = anim.has("walk_duty") ? anim.get("walk_duty").getAsFloat() : 0.66F;
      JsonArray gaits = anim.has("gaits") ? anim.getAsJsonArray("gaits") : new JsonArray();
      int gaitCount = Math.max(1, gaits.size());
      this.gaitClip = new String[gaitCount];
      this.gaitDistance = new float[gaitCount];
      this.gaitDuty = new float[gaitCount];
      this.gaitFrom = new float[gaitCount];
      this.gaitClip[0] = "walk";
      this.gaitDistance[0] = this.walkStride;
      this.gaitDuty[0] = this.walkDuty;
      for (int i = 0; i < gaits.size(); i++) {
         JsonObject g = gaits.get(i).getAsJsonObject();
         this.gaitClip[i] = g.get("clip").getAsString();
         this.gaitDistance[i] = g.get("distance").getAsFloat();
         this.gaitDuty[i] = g.get("duty").getAsFloat();
         this.gaitFrom[i] = g.get("from").getAsFloat();
      }
      for (Map.Entry<String, JsonElement> e : anim.getAsJsonObject("clips").entrySet()) {
         this.clips.put(e.getKey(), new Clip(e.getKey(), e.getValue().getAsJsonObject(), this.boneIndex));
      }
   }

   /** the rig 3 data of a dragon ("ember_wyrm"), or null when that dragon has none (it is drawn the old way then) */
   public static synchronized Rig3Data get(String id) {
      Rig3Data data = CACHE.get(id);
      if (data == null) {
         JsonObject model = read("/assets/skywyrms/dragon_rig3/" + id + ".json");
         JsonObject anim = read("/assets/skywyrms/dragon_rig3/" + id + "_anim.json");
         data = model == null || anim == null ? MISSING : new Rig3Data(model, anim);
         JsonObject gear = data == MISSING ? null : read("/assets/skywyrms/dragon_rig3/" + id + "_gear.json");
         if (gear != null) {
            JsonObject sets = gear.getAsJsonObject("sets");
            data.gear = new float[GEAR_SETS.length][data.boneNames.length][];
            for (int s = 0; s < GEAR_SETS.length; s++) {
               JsonObject set = sets.has(GEAR_SETS[s]) ? sets.getAsJsonObject(GEAR_SETS[s]) : new JsonObject();
               for (int b = 0; b < data.boneNames.length; b++) {
                  JsonArray quads = set.has(data.boneNames[b]) ? set.getAsJsonArray(data.boneNames[b]) : new JsonArray();
                  float[] q = new float[quads.size() * QUAD];
                  for (int k = 0; k < quads.size(); k++) {
                     copy(quads.get(k).getAsJsonArray(), q, k * QUAD);
                  }
                  data.gear[s][b] = q;
               }
            }
         }
         JsonObject limits = data == MISSING ? null : read("/assets/skywyrms/dragon_rig3/" + id + "_limits.json");
         if (limits != null) {
            data.slewRot = new float[data.boneNames.length];
            data.slewPos = new float[data.boneNames.length];
            java.util.Arrays.fill(data.slewRot, Float.MAX_VALUE);
            java.util.Arrays.fill(data.slewPos, Float.MAX_VALUE);
            for (Map.Entry<String, com.google.gson.JsonElement> e : limits.getAsJsonObject("rot").entrySet()) {
               Integer b = data.boneIndex.get(e.getKey());
               if (b != null) {
                  data.slewRot[b] = e.getValue().getAsFloat();
               }
            }
            for (Map.Entry<String, com.google.gson.JsonElement> e : limits.getAsJsonObject("pos").entrySet()) {
               Integer b = data.boneIndex.get(e.getKey());
               if (b != null) {
                  data.slewPos[b] = e.getValue().getAsFloat();
               }
            }
         }
         CACHE.put(id, data);
      }
      return data == MISSING ? null : data;
   }

   private static JsonObject read(String path) {
      try (InputStream in = Rig3Data.class.getResourceAsStream(path)) {
         if (in == null) {
            return null;
         }
         try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
         }
      } catch (IOException e) {
         throw new IllegalStateException("cannot read " + path, e);
      }
   }

   private static void copy(JsonArray from, float[] to, int at) {
      for (int i = 0; i < from.size(); i++) {
         to[at + i] = from.get(i).getAsFloat();
      }
   }

   private static float[] floats(JsonArray array) {
      float[] out = new float[array.size()];
      copy(array, out, 0);
      return out;
   }

   /** a value of a gait table at gait g: 0 = the slowest gait, 1 = the next one, in between a blend of the two */
   private static float at(float[] table, float g) {
      g = Math.max(0.0F, Math.min(table.length - 1, g));
      int i = Math.min(table.length - 1, (int)g);
      return i + 1 < table.length ? table[i] + (table[i + 1] - table[i]) * (g - i) : table[i];
   }

   /** units the body covers in one cycle at gait g (see at) */
   public float distance(float g) {
      return at(this.gaitDistance, g);
   }

   /** the part of a cycle a paw stands at gait g */
   public float duty(float g) {
      return at(this.gaitDuty, g);
   }

   public int bone(String name) {
      Integer i = this.boneIndex.get(name);
      return i == null ? -1 : i;
   }

   /** One wing skin: points that ride on bones, points in the free middle of a panel, triangles between them. */
   public static final class Skin {
      public final String[] names;
      /** bone of every point, -1 for a middle point */
      public final int[] bone;
      /** x, y, z of a point on its bone */
      public final float[] local;
      /** per middle point: indices of the points it is the weighted mean of, and the weights */
      public final int[][] of;
      public final float[][] weight;
      /** per middle point: three points whose plane it bulges out of (wrist and two finger tips), or null */
      public final int[][] billow;
      public final int[] tris;
      public final float[] uv;

      Skin(JsonObject json, Map<String, Integer> boneIndex) {
         JsonObject anchors = json.getAsJsonObject("anchors");
         JsonArray mids = json.getAsJsonArray("mids");
         int n = anchors.size() + mids.size();
         this.names = new String[n];
         this.bone = new int[n];
         this.local = new float[n * 3];
         this.of = new int[n][];
         this.weight = new float[n][];
         this.billow = new int[n][];
         Map<String, Integer> index = new HashMap<>();
         int i = 0;
         for (Map.Entry<String, JsonElement> e : anchors.entrySet()) {
            JsonArray a = e.getValue().getAsJsonArray();
            this.names[i] = e.getKey();
            this.bone[i] = boneIndex.get(a.get(0).getAsString());
            for (int k = 0; k < 3; k++) {
               this.local[i * 3 + k] = a.get(1 + k).getAsFloat();
            }
            index.put(e.getKey(), i++);
         }
         for (JsonElement me : mids) {
            JsonObject m = me.getAsJsonObject();
            this.names[i] = m.get("name").getAsString();
            this.bone[i] = -1;
            JsonObject of = m.getAsJsonObject("of");
            this.of[i] = new int[of.size()];
            this.weight[i] = new float[of.size()];
            int k = 0;
            for (Map.Entry<String, JsonElement> e : of.entrySet()) {
               this.of[i][k] = index.get(e.getKey());
               this.weight[i][k++] = e.getValue().getAsFloat();
            }
            if (m.has("billow") && !m.get("billow").isJsonNull()) {
               JsonArray b = m.getAsJsonArray("billow");
               this.billow[i] = new int[] {index.get(b.get(0).getAsString()), index.get(b.get(1).getAsString()), index.get(b.get(2).getAsString())};
            }
            index.put(this.names[i], i++);
         }
         JsonArray tris = json.getAsJsonArray("tris");
         this.tris = new int[tris.size() * 3];
         for (int t = 0; t < tris.size(); t++) {
            JsonArray tri = tris.get(t).getAsJsonArray();
            for (int k = 0; k < 3; k++) {
               this.tris[t * 3 + k] = index.get(tri.get(k).getAsString());
            }
         }
         this.uv = new float[n * 2];
         JsonObject uv = json.getAsJsonObject("uv");
         for (int p = 0; p < n; p++) {
            JsonArray a = uv.getAsJsonArray(this.names[p]);
            this.uv[p * 2] = a.get(0).getAsFloat();
            this.uv[p * 2 + 1] = a.get(1).getAsFloat();
         }
      }
   }

   /** One keyframe animation: evenly spaced keys, Catmull-Rom between them; a loop wraps, a one-shot holds its ends. */
   public static final class Clip {
      public final String name;
      public final float length;
      public final boolean loop;
      public final int keys;
      public final int[] bones;
      /** per animated bone: keys * 3 absolute local angles in degrees */
      public final float[][] rot;
      public final int[] posBones;
      public final float[][] pos;

      Clip(String name, JsonObject json, Map<String, Integer> boneIndex) {
         this.name = name;
         this.length = json.get("length").getAsFloat();
         this.loop = json.get("loop").getAsBoolean();
         this.keys = json.get("keys").getAsInt();
         JsonObject bones = json.getAsJsonObject("bones");
         this.bones = new int[bones.size()];
         this.rot = new float[bones.size()][];
         int i = 0;
         for (Map.Entry<String, JsonElement> e : bones.entrySet()) {
            this.bones[i] = boneIndex.get(e.getKey());
            this.rot[i++] = track(e.getValue().getAsJsonArray());
         }
         JsonObject pos = json.getAsJsonObject("pos");
         this.posBones = new int[pos.size()];
         this.pos = new float[pos.size()][];
         i = 0;
         for (Map.Entry<String, JsonElement> e : pos.entrySet()) {
            this.posBones[i] = boneIndex.get(e.getKey());
            this.pos[i++] = track(e.getValue().getAsJsonArray());
         }
      }

      private static float[] track(JsonArray keys) {
         float[] out = new float[keys.size() * 3];
         for (int k = 0; k < keys.size(); k++) {
            JsonArray v = keys.get(k).getAsJsonArray();
            for (int c = 0; c < 3; c++) {
               out[k * 3 + c] = v.get(c).getAsFloat();
            }
         }
         return out;
      }

      /** value of one track at position u (0..1 of the clip), component c */
      public float sample(float[] track, float u, int c) {
         int n = this.keys;
         int i0;
         int i1;
         int i2;
         int i3;
         float f;
         if (this.loop) {
            float x = (u - (float)Math.floor(u)) * n;
            int i = (int)Math.floor(x);
            f = x - i;
            i1 = i % n;
            i0 = (i1 + n - 1) % n;
            i2 = (i1 + 1) % n;
            i3 = (i1 + 2) % n;
         } else {
            float x = Math.max(0.0F, Math.min(1.0F, u)) * (n - 1);
            int i = Math.min(n - 2, (int)Math.floor(x));
            f = x - i;
            i1 = i;
            i0 = Math.max(0, i - 1);
            i2 = i + 1;
            i3 = Math.min(n - 1, i + 2);
         }
         float p0 = track[i0 * 3 + c];
         float p1 = track[i1 * 3 + c];
         float p2 = track[i2 * 3 + c];
         float p3 = track[i3 * 3 + c];
         return 0.5F * (2.0F * p1 + (p2 - p0) * f + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * f * f + (3.0F * p1 - p0 - 3.0F * p2 + p3) * f * f * f);
      }
   }
}
