package com.pokato.skywyrms.anim;

import com.pokato.skywyrms.entity.DragonKind;
import com.pokato.skywyrms.entity.GeoData;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * 2.0: the recorder. Writes down, tick by tick, everything the animation logic asked about a dragon (AnimSource) and
 * what was done to it from outside (a take-off begun, a roar, a bite) - and plays such a record back as an AnimSource.
 * A ride recorded in the game then runs in the lab (tools/dragonlab/animlab.py) exactly as it ran in the game: the
 * scenes of the game test, recorded, are the APPROVED rides the limits of the guard against snaps are measured on, and
 * a ride in which the author saw something wrong can be looked at tick by tick without describing it.
 * In the game: -Dskywyrms.record=<folder> records every rig 3 dragon the client ticks, a file per dragon.
 * Nothing of the game may appear in this file.
 */
public final class AnimRecord {
   private static final String HEAD = "skywyrms-anim-record 1";
   private static final String DIR = System.getProperty("skywyrms.record");
   private static final Map<Integer, Writer> OPEN = new HashMap<>();
   private static int files;
   /** the columns of a line */
   private static final int X = 0, Y = 1, Z = 2, XO = 3, YO = 4, ZO = 5, BODY = 6, BODY_O = 7, HEAD_YAW = 8, HEAD_YAW_O = 9, LOOK = 10, LOOK_O = 11, FLAGS = 12, RIDER_UP = 13,
      HURT = 14, HURT_ALL = 15, AGE = 16, TIME = 17, WALK = 18, WALK_O = 19, WALK_POS_O = 20, WALK_POS = 21, TOP = 22, SCALE = 23, HEIGHT = 24, ROAR = 25, BITE = 26, FLASH = 27,
      IDLE = 28, OUT = 29, COLUMNS = 34;
   private static final int FLYING = 1, GROUNDED = 2, WATER = 4, PASSENGER = 8, RIDDEN = 16, SADDLED = 32, SITTING = 64, BREATHING = 128, ALIVE = 256, WINDUP = 512,
      SHOWN = 1024;
   /** client ticks for which what is recorded counts as "on camera" (see shown) */
   private static volatile int shown;

   /**
    * The game test calls this for every frame it keeps for a clip (yes) - and with no for footage of what is known to be
    * wrong. Only ticks marked so are the measure of what a bone may do: a test scene also puts dragons in the air out of
    * nothing and kills them, and none of that was ever looked at, let alone approved.
    */
   public static void shown(boolean yes) {
      shown = yes ? 3 : 0;
   }

   /** once every client tick */
   public static void clientTick() {
      if (shown > 0) {
         shown--;
      }
   }
   /** how far down the ground is looked for when recording (blocks) */
   private static final double REACH = 64.0;

   private AnimRecord() {
   }

   public static boolean on() {
      return DIR != null;
   }

   /** ticks kept in memory per dragon: a minute */
   private static final int RING = 1200;
   private static final Map<Integer, Ring> RINGS = new HashMap<>();

   private static final class Ring {
      String rigId;
      float flapRate;
      final double[][] lines = new double[RING][];
      int next;
      int count;
      long last;
      int age;
   }

   private static String head(String rigId, int id, float flapRate) {
      return String.format(Locale.ROOT, "%s %s %d %.3f%n", HEAD, rigId, id, flapRate);
   }

   private static String line(double[] v) {
      StringBuilder line = new StringBuilder(320);
      line.append(String.format(Locale.ROOT, "%.5f %.5f %.5f %.5f %.5f %.5f %.3f %.3f %.3f %.3f %.3f %.3f %d %.3f %d %d %d %d %.5f %.5f %.5f %.5f %.4f %.4f %.4f %d %d %d %d", v[X], v[Y], v[Z], v[XO],
         v[YO], v[ZO], v[BODY], v[BODY_O], v[HEAD_YAW], v[HEAD_YAW_O], v[LOOK], v[LOOK_O], (int)v[FLAGS], v[RIDER_UP], (int)v[HURT], (int)v[HURT_ALL], (int)v[AGE], (long)v[TIME], v[WALK],
         v[WALK_O], v[WALK_POS_O], v[WALK_POS], v[TOP], v[SCALE], v[HEIGHT], (int)v[ROAR], (int)v[BITE], (int)v[FLASH], (int)v[IDLE]));
      for (int i = OUT; i < COLUMNS; i++) {
         line.append(String.format(Locale.ROOT, " %.5f", v[i]));
      }
      return line.append('\n').toString();
   }

   /**
    * One tick of one dragon. Call it right after the animation logic was ticked, with what it was given from outside
    * before that tick (roar, bite and flash ticks as they stood; whether a take-off was begun, an idle act started) and a
    * few of the numbers that came out (the lab checks that it gets the same). The tick is kept in memory (the last
    * minute of every dragon, see dump) and, with -Dskywyrms.record, written to that dragon's file at once.
    */
   public static synchronized void write(AnimSource s, int roar, int bite, int flash, boolean windup, int idle, float... out) {
      double[] v = new double[COLUMNS];
      v[X] = s.x();
      v[Y] = s.y();
      v[Z] = s.z();
      v[XO] = s.xo();
      v[YO] = s.yo();
      v[ZO] = s.zo();
      v[BODY] = s.bodyYaw();
      v[BODY_O] = s.bodyYawO();
      v[HEAD_YAW] = s.headYaw();
      v[HEAD_YAW_O] = s.headYawO();
      v[LOOK] = s.lookPitch();
      v[LOOK_O] = s.lookPitchO();
      v[FLAGS] = (s.flying() ? FLYING : 0) | (s.grounded() ? GROUNDED : 0) | (s.inWater() ? WATER : 0) | (s.passenger() ? PASSENGER : 0) | (s.ridden() ? RIDDEN : 0)
         | (s.saddled() ? SADDLED : 0) | (s.sitting() ? SITTING : 0) | (s.breathing() ? BREATHING : 0) | (s.alive() ? ALIVE : 0) | (windup ? WINDUP : 0) | (shown > 0 ? SHOWN : 0);
      v[RIDER_UP] = s.riderLooksUp();
      v[HURT] = s.hurtTime();
      v[HURT_ALL] = s.hurtDuration();
      v[AGE] = s.age();
      v[TIME] = s.gameTime();
      v[WALK] = s.walkSpeed();
      v[WALK_O] = s.walkSpeed(0.0F);
      v[WALK_POS_O] = s.walkPos(0.0F);
      v[WALK_POS] = s.walkPos(1.0F);
      v[TOP] = s.flightTopSpeed();
      v[SCALE] = s.scale();
      v[HEIGHT] = s.heightAboveGround(REACH);
      v[ROAR] = roar;
      v[BITE] = bite;
      v[FLASH] = flash;
      v[IDLE] = idle;
      for (int i = 0; i < COLUMNS - OUT && i < out.length; i++) {
         v[OUT + i] = out[i];
      }
      Ring ring = RINGS.get(s.id());
      if (ring != null && (s.age() < ring.age || !ring.rigId.equals(s.rigId()))) {
         // Another dragon under the number of an old one (numbers start again in every world the player enters): its
         // minute must not begin with the last ticks of the other one - played back, that is a dragon that jumps.
         ring = null;
      }
      if (ring == null) {
         if (RINGS.size() >= 24) { // dragons that are long gone: those not heard of for a minute (in this world or another)
            RINGS.values().removeIf(r -> Math.abs(s.gameTime() - r.last) > RING);
         }
         ring = new Ring();
         ring.rigId = s.rigId();
         ring.flapRate = s.flapRate();
         RINGS.put(s.id(), ring);
      }
      ring.lines[ring.next] = v;
      ring.next = (ring.next + 1) % RING;
      ring.count = Math.min(RING, ring.count + 1);
      ring.last = s.gameTime();
      ring.age = s.age();
      if (DIR == null) {
         return;
      }
      try {
         Writer w = OPEN.get(s.id());
         if (w == null) {
            if (OPEN.size() > 64) { // dragons long gone
               for (Writer old : OPEN.values()) {
                  old.close();
               }
               OPEN.clear();
            }
            File dir = new File(DIR);
            dir.mkdirs();
            w = Files.newBufferedWriter(new File(dir, String.format(Locale.ROOT, "%04d_%s_%d.txt", ++files, s.rigId(), s.id())).toPath(), StandardCharsets.UTF_8);
            w.write(head(s.rigId(), s.id(), s.flapRate()));
            OPEN.put(s.id(), w);
         }
         w.write(line(v));
         if (s.age() % 20 == 0) {
            w.flush();
         }
      } catch (IOException e) {
         throw new IllegalStateException("cannot record to " + DIR, e);
      }
   }

   /**
    * Saves what is in memory - the last minute of every dragon that was near the player - into `dir`, a file per dragon.
    * Returns how many dragons. The files are what the lab plays (python tools/dragonlab/animlab.py play <folder>).
    */
   public static synchronized int dump(File dir) throws IOException {
      int n = 0;
      for (Map.Entry<Integer, Ring> e : RINGS.entrySet()) {
         Ring ring = e.getValue();
         if (ring.count < 20) {
            continue;
         }
         dir.mkdirs();
         try (Writer w = Files.newBufferedWriter(new File(dir, String.format(Locale.ROOT, "%02d_%s_%d.txt", ++n, ring.rigId, e.getKey())).toPath(), StandardCharsets.UTF_8)) {
            w.write(head(ring.rigId, e.getKey(), ring.flapRate));
            for (int i = 0; i < ring.count; i++) {
               w.write(line(ring.lines[(ring.next - ring.count + i + 2 * RING) % RING]));
            }
         }
      }
      return n;
   }

   /** a recorded dragon, played back tick by tick */
   public static final class Played implements AnimSource {
      public final String name;
      private final String rigId;
      private final int id;
      private final float flapRate;
      private final List<double[]> lines = new ArrayList<>();
      private double[] now;
      private int at = -1;

      public Played(File file) throws IOException {
         this.name = file.getName();
         InputStream in = new FileInputStream(file);
         if (file.getName().endsWith(".gz")) {
            in = new GZIPInputStream(in);
         }
         try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String head = reader.readLine();
            if (head == null || !head.startsWith(HEAD)) {
               throw new IOException("not a record of the animation: " + file);
            }
            String[] h = head.substring(HEAD.length()).trim().split(" ");
            this.rigId = h[0];
            this.id = Integer.parseInt(h[1]);
            this.flapRate = Float.parseFloat(h[2]);
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
               String[] p = line.trim().split(" ");
               if (p.length < COLUMNS) {
                  continue; // (the last line of a game that was stopped)
               }
               double[] v = new double[COLUMNS];
               for (int i = 0; i < COLUMNS; i++) {
                  v[i] = Double.parseDouble(p[i]);
               }
               this.lines.add(v);
            }
         }
      }

      public int ticks() {
         return this.lines.size();
      }

      /** the next tick; false when the record is over */
      public boolean next() {
         if (this.at + 1 >= this.lines.size()) {
            return false;
         }
         this.now = this.lines.get(++this.at);
         return true;
      }

      private boolean flag(int f) {
         return ((int)this.now[FLAGS] & f) != 0;
      }

      /** what was done to the animation logic from outside before this tick */
      public int roar() {
         return (int)this.now[ROAR];
      }

      public int bite() {
         return (int)this.now[BITE];
      }

      public int flash() {
         return (int)this.now[FLASH];
      }

      public boolean windup() {
         return this.flag(WINDUP);
      }

      /** this tick was on camera in the game test (see AnimRecord.shown) */
      public boolean shown() {
         return this.flag(SHOWN);
      }

      public int idle() {
         return (int)this.now[IDLE];
      }

      /** the i-th number that came out of the animation logic in the game at this tick */
      public float out(int i) {
         return (float)this.now[OUT + i];
      }

      /** blocks to the ground as recorded (at most 64) */
      public double height() {
         return this.now[HEIGHT];
      }

      @Override public double x() { return this.now[X]; }
      @Override public double y() { return this.now[Y]; }
      @Override public double z() { return this.now[Z]; }
      @Override public double xo() { return this.now[XO]; }
      @Override public double yo() { return this.now[YO]; }
      @Override public double zo() { return this.now[ZO]; }
      @Override public float bodyYaw() { return (float)this.now[BODY]; }
      @Override public float bodyYawO() { return (float)this.now[BODY_O]; }
      @Override public float headYaw() { return (float)this.now[HEAD_YAW]; }
      @Override public float headYawO() { return (float)this.now[HEAD_YAW_O]; }
      @Override public float lookPitch() { return (float)this.now[LOOK]; }
      @Override public float lookPitchO() { return (float)this.now[LOOK_O]; }
      @Override public boolean flying() { return this.flag(FLYING); }
      @Override public boolean grounded() { return this.flag(GROUNDED); }
      @Override public boolean inWater() { return this.flag(WATER); }
      @Override public boolean passenger() { return this.flag(PASSENGER); }
      @Override public boolean ridden() { return this.flag(RIDDEN); }
      @Override public boolean saddled() { return this.flag(SADDLED); }
      @Override public boolean sitting() { return this.flag(SITTING); }
      @Override public boolean breathing() { return this.flag(BREATHING); }
      @Override public boolean alive() { return this.flag(ALIVE); }
      @Override public float riderLooksUp() { return (float)this.now[RIDER_UP]; }
      @Override public int hurtTime() { return (int)this.now[HURT]; }
      @Override public int hurtDuration() { return (int)this.now[HURT_ALL]; }
      @Override public int id() { return this.id; }
      @Override public int age() { return (int)this.now[AGE]; }
      @Override public long gameTime() { return (long)this.now[TIME]; }
      @Override public float walkSpeed() { return (float)this.now[WALK]; }
      @Override public float walkSpeed(float partial) { return AnimMath.lerp(partial, (float)this.now[WALK_O], (float)this.now[WALK]); }
      @Override public float walkPos(float partial) { return AnimMath.lerp(partial, (float)this.now[WALK_POS_O], (float)this.now[WALK_POS]); }
      @Override public float flightTopSpeed() { return (float)this.now[TOP]; }
      @Override public float flapRate() { return this.flapRate; }
      @Override public float scale() { return (float)this.now[SCALE]; }
      @Override public double heightAboveGround(double max) { return this.now[HEIGHT] >= max ? max : this.now[HEIGHT]; }
      @Override public GeoData geo() { return DragonKind.byName(this.rigId).geo(); }
      @Override public String animKey() { return DragonKind.byName(this.rigId).animKey(); }
      @Override public String rigId() { return this.rigId; }
   }
}
