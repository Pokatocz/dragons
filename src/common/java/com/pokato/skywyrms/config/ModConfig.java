package com.pokato.skywyrms.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.pokato.skywyrms.Skywyrms;
import com.pokato.skywyrms.platform.Platform;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * config/skywyrms.json. Read once on first use; missing keys fall back to the defaults and the file is written back
 * with every key (plus a "_help" section). Every default is the behaviour the mod had before the key existed.
 */
public final class ModConfig {
   public boolean naturalSpawning = true;
   public int spawnIntervalTicks = 400;
   /** 2.0.6: 0.03 (was 0.12 - "they spawn too often") */
   public float spawnChance = 0.03F;
   /** the spawnChance every version up to 2.0.5 wrote into its config file */
   private static final float OLD_SPAWN_CHANCE = 0.12F;
   /** what this version writes as "configVersion" (a file without it was written by 2.0.5 or older) */
   private static final int CONFIG_VERSION = 2;
   public int spawnSpacing = 96;
   public boolean breathAffectsBlocks = true;
   // 2.0: the Stone Wyrm's boulder breaks soft and brittle blocks where it lands (glass, leaves, ice, snow, dirt, sand, wood)
   public boolean boulderBreaksBlocks = true;
   public float eggHatchMinutes = 15.0F;
   public float babyGrowMinutes = 40.0F;
   public float wildHybridChance = 0.08F;
   // 1.2.4: taming, food and breeding items (empty list = the built-in default)
   public List<String> tameItems = new ArrayList<>();
   public float tameChance = 1.0F / 3.0F;
   public List<String> foodItems = new ArrayList<>();
   public List<String> breedItems = new ArrayList<>();
   // 1.2.4: stat multipliers (1.0 = unchanged); they scale each dragon's own inherited value
   public float healthMultiplier = 1.0F;
   public float attackDamageMultiplier = 1.0F;
   public float armorMultiplier = 1.0F;
   public float walkSpeedMultiplier = 1.0F;
   public float flySpeedMultiplier = 1.0F;
   public float abilityDamageMultiplier = 1.0F;
   // 1.2.4: ability switches, keyed by DragonKind.Ability ids
   public final Map<String, Boolean> abilities = new LinkedHashMap<>();
   // 1.2.4: client side - the dragon you ride drawn see-through: "off", "first_person" or "always"
   public String riderSeeThrough = "off";
   /** 2.0.7: client side - a mark where the dragon you ride will hit, seen from behind (there the game has no crosshair) */
   public boolean aimMark = true;
   public float wingSoundVolume = 1.0F;
   public float wingSoundPitch = 1.0F;
   // 1.2.8: true = while the dragon is in the air the sneak key flies down and only dismounts on the ground or in water.
   // The default stays as it always was: the sneak key dismounts, also in the air.
   public boolean sneakFliesDown = false;
   // 1.2.9
   public boolean allowRiding = true;
   public boolean allowSaddles = true;
   public float hostileChance = 0.33F;
   public boolean hostileTamable = true;
   public boolean wildDespawn = false;
   // 1.3.0
   public int wanderRadius = 20;
   // 2.1.0: a dragon horn also calls dragons that are far away, in another dimension or in unloaded parts of the world
   public boolean hornCallsFromAfar = true;
   // 2.1.0: the attack key lets the dragon you ride bite what is in front of it
   public boolean dragonBite = true;
   // 2.1.0: about how often a tamed, grown dragon sheds a scale; 0 = never
   public float scaleShedMinutes = 15.0F;
   // 2.0: client side - false turns off the glowing eyes and markings of dragons and eggs (some shader packs make the whole dragon glow)
   public boolean dragonGlow = true;
   private static ModConfig instance;

   public static final String[] ABILITY_IDS = {"fire_breath", "frost_breath", "lightning", "venom_spit", "void_blink", "tidal_jet", "boulder", "gale_breath"};

   private ModConfig() {
      for (String id : ABILITY_IDS) {
         this.abilities.put(id, true);
      }
   }

   public int eggHatchTicks() {
      return Math.max(20, Math.round(this.eggHatchMinutes * 1200.0F));
   }

   public int babyGrowTicks() {
      return Math.max(20, Math.round(this.babyGrowMinutes * 1200.0F));
   }

   /** 0: dragons shed no scales */
   public int scaleShedTicks() {
      return this.scaleShedMinutes <= 0.0F ? 0 : Math.max(20, Math.round(this.scaleShedMinutes * 1200.0F));
   }

   public boolean abilityEnabled(String id) {
      return this.abilities.getOrDefault(id, true);
   }

   /** 0 = off, 1 = first person only, 2 = always */
   public int seeThroughMode() {
      // 2.0.7: also what players write in its place ("first person", "first-person", true, "on", "yes"): anything but the
      // two words used to mean "off" without a word about it
      String m = this.riderSeeThrough == null ? "off" : this.riderSeeThrough.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
      return switch (m) {
         case "always", "all", "both", "2" -> 2;
         case "firstperson", "first", "1stperson", "1st", "true", "on", "yes", "1" -> 1;
         default -> 0;
      };
   }

   /** Does an item (id + its tags) match a configured list? Entries: "minecraft:diamond", "diamond", "#minecraft:meat". */
   public static boolean matches(List<String> list, String itemId, Stream<String> tags) {
      if (list == null || list.isEmpty()) {
         return false;
      }
      List<String> tagList = null;
      for (String raw : list) {
         if (raw == null) {
            continue;
         }
         String e = raw.trim().toLowerCase(Locale.ROOT);
         if (e.isEmpty()) {
            continue;
         }
         if (e.startsWith("#")) {
            if (tagList == null) {
               tagList = tags.toList();
            }
            if (tagList.contains(withNamespace(e.substring(1)))) {
               return true;
            }
         } else if (withNamespace(e).equals(itemId)) {
            return true;
         }
      }
      return false;
   }

   private static String withNamespace(String id) {
      return id.indexOf(':') < 0 ? "minecraft:" + id : id;
   }

   public static synchronized ModConfig get() {
      if (instance == null) {
         instance = load();
         lookedAt = System.nanoTime();
      } else if (System.nanoTime() - lookedAt > 2_000_000_000L) {
         lookedAt = System.nanoTime();
         reread();
      }
      return instance;
   }

   private static long lookedAt;
   /** when the file was last written, as far as this game knows (its own writing counted) */
   private static long fileTime;

   /**
    * 2.0.7: the file is looked at every two seconds, and read again when somebody has changed it: a setting changed while
    * the game runs used to do nothing until the game was started again. A file that cannot be read (saved half way, a
    * comma missing) changes nothing; it is never written here - the player may still have it open.
    */
   private static void reread() {
      try {
         Path file = Platform.get().configDir().resolve("skywyrms.json");
         if (!Files.isRegularFile(file)) {
            return;
         }
         long time = Files.getLastModifiedTime(file).toMillis();
         if (time == fileTime) {
            return;
         }
         fileTime = time;
         try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            instance = fromJson(JsonParser.parseReader(reader).getAsJsonObject());
         }
         Skywyrms.LOGGER.info("{} was changed: read again", file.getFileName());
      } catch (Exception e) {
         Skywyrms.LOGGER.warn("skywyrms.json was changed but cannot be read (the settings stay as they were): {}", e.toString());
      }
   }

   private static ModConfig load() {
      ModConfig config = new ModConfig();
      Path file;
      try {
         file = Platform.get().configDir().resolve("skywyrms.json");
      } catch (RuntimeException e) {
         return config;
      }
      try {
         if (Files.isRegularFile(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
               config = fromJson(JsonParser.parseReader(reader).getAsJsonObject());
            }
         }
         Files.createDirectories(file.getParent());
         try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            new GsonBuilder().setPrettyPrinting().create().toJson(config.toJson(), writer);
         }
         fileTime = Files.getLastModifiedTime(file).toMillis();
      } catch (Exception e) {
         Skywyrms.LOGGER.warn("Could not read or write {}: {}", file, e.toString());
      }
      return config;
   }

   /** The settings in a parsed skywyrms.json (missing or broken keys keep their defaults). */
   public static ModConfig fromJson(JsonObject json) {
      ModConfig c = new ModConfig();
      if (json.has("naturalSpawning")) {
         c.naturalSpawning = bool(json, "naturalSpawning", c.naturalSpawning);
      }
      c.spawnIntervalTicks = Math.round(number(json, "spawnIntervalTicks", c.spawnIntervalTicks, 20, Integer.MAX_VALUE));
      c.spawnChance = number(json, "spawnChance", c.spawnChance, 0.0F, 1.0F);
      // 2.0.6: every config file has a spawnChance written in it - the old default, unless its owner changed it. A file
      // of 2.0.5 or older that still has exactly the old default gets the new one; a number its owner chose stays.
      int written = json.has("configVersion") ? Math.round(number(json, "configVersion", 1, 1, Integer.MAX_VALUE)) : 1;
      if (written < CONFIG_VERSION && Math.abs(c.spawnChance - OLD_SPAWN_CHANCE) < 1.0E-4F) {
         c.spawnChance = new ModConfig().spawnChance;
      }
      c.spawnSpacing = Math.round(number(json, "spawnSpacing", c.spawnSpacing, 16, Integer.MAX_VALUE));
      c.breathAffectsBlocks = bool(json, "breathAffectsBlocks", c.breathAffectsBlocks);
      c.boulderBreaksBlocks = bool(json, "boulderBreaksBlocks", c.boulderBreaksBlocks);
      c.eggHatchMinutes = number(json, "eggHatchMinutes", c.eggHatchMinutes, 0.1F, 1000.0F);
      c.babyGrowMinutes = number(json, "babyGrowMinutes", c.babyGrowMinutes, 0.1F, 1000.0F);
      c.wildHybridChance = number(json, "wildHybridChance", c.wildHybridChance, 0.0F, 1.0F);
      c.tameItems = strings(json, "tameItems");
      c.tameChance = number(json, "tameChance", c.tameChance, 0.0F, 1.0F);
      c.foodItems = strings(json, "foodItems");
      c.breedItems = strings(json, "breedItems");
      c.healthMultiplier = number(json, "healthMultiplier", 1.0F, 0.05F, 100.0F);
      c.attackDamageMultiplier = number(json, "attackDamageMultiplier", 1.0F, 0.0F, 100.0F);
      c.armorMultiplier = number(json, "armorMultiplier", 1.0F, 0.0F, 100.0F);
      c.walkSpeedMultiplier = number(json, "walkSpeedMultiplier", 1.0F, 0.05F, 10.0F);
      c.flySpeedMultiplier = number(json, "flySpeedMultiplier", 1.0F, 0.05F, 10.0F);
      c.abilityDamageMultiplier = number(json, "abilityDamageMultiplier", 1.0F, 0.0F, 100.0F);
      if (json.has("abilities") && json.get("abilities").isJsonObject()) {
         JsonObject a = json.getAsJsonObject("abilities");
         for (String id : ABILITY_IDS) {
            c.abilities.put(id, bool(a, id, true));
         }
      }
      if (json.has("riderSeeThrough")) {
         try {
            c.riderSeeThrough = json.get("riderSeeThrough").getAsString();
         } catch (RuntimeException ignored) {
         }
      }
      c.aimMark = bool(json, "aimMark", true);
      c.wingSoundVolume = number(json, "wingSoundVolume", 1.0F, 0.0F, 4.0F);
      c.wingSoundPitch = number(json, "wingSoundPitch", 1.0F, 0.25F, 2.0F);
      c.sneakFliesDown = bool(json, "sneakFliesDown", false);
      c.allowRiding = bool(json, "allowRiding", true);
      c.allowSaddles = bool(json, "allowSaddles", true);
      c.hostileChance = number(json, "hostileChance", 0.33F, 0.0F, 1.0F);
      c.hostileTamable = bool(json, "hostileTamable", true);
      c.wildDespawn = bool(json, "wildDespawn", false);
      c.wanderRadius = Math.round(number(json, "wanderRadius", c.wanderRadius, 6, 64));
      c.hornCallsFromAfar = bool(json, "hornCallsFromAfar", true);
      c.dragonBite = bool(json, "dragonBite", true);
      c.scaleShedMinutes = number(json, "scaleShedMinutes", c.scaleShedMinutes, 0.0F, 10000.0F);
      c.dragonGlow = bool(json, "dragonGlow", true);
      return c;
   }

   /** All settings (and the explanations) as written to skywyrms.json. */
   public JsonObject toJson() {
      JsonObject out = new JsonObject();
      out.addProperty("naturalSpawning", this.naturalSpawning);
      out.addProperty("spawnIntervalTicks", this.spawnIntervalTicks);
      out.addProperty("spawnChance", this.spawnChance);
      out.addProperty("configVersion", CONFIG_VERSION);
      out.addProperty("spawnSpacing", this.spawnSpacing);
      out.addProperty("breathAffectsBlocks", this.breathAffectsBlocks);
      out.addProperty("boulderBreaksBlocks", this.boulderBreaksBlocks);
      out.addProperty("eggHatchMinutes", this.eggHatchMinutes);
      out.addProperty("babyGrowMinutes", this.babyGrowMinutes);
      out.addProperty("wildHybridChance", this.wildHybridChance);
      out.add("tameItems", array(this.tameItems));
      out.addProperty("tameChance", this.tameChance);
      out.add("foodItems", array(this.foodItems));
      out.add("breedItems", array(this.breedItems));
      out.addProperty("healthMultiplier", this.healthMultiplier);
      out.addProperty("attackDamageMultiplier", this.attackDamageMultiplier);
      out.addProperty("armorMultiplier", this.armorMultiplier);
      out.addProperty("walkSpeedMultiplier", this.walkSpeedMultiplier);
      out.addProperty("flySpeedMultiplier", this.flySpeedMultiplier);
      out.addProperty("abilityDamageMultiplier", this.abilityDamageMultiplier);
      JsonObject a = new JsonObject();
      for (Map.Entry<String, Boolean> e : this.abilities.entrySet()) {
         a.addProperty(e.getKey(), e.getValue());
      }
      out.add("abilities", a);
      out.addProperty("riderSeeThrough", this.riderSeeThrough);
      out.addProperty("aimMark", this.aimMark);
      out.addProperty("wingSoundVolume", this.wingSoundVolume);
      out.addProperty("wingSoundPitch", this.wingSoundPitch);
      out.addProperty("sneakFliesDown", this.sneakFliesDown);
      out.addProperty("allowRiding", this.allowRiding);
      out.addProperty("allowSaddles", this.allowSaddles);
      out.addProperty("hostileChance", this.hostileChance);
      out.addProperty("hostileTamable", this.hostileTamable);
      out.addProperty("wildDespawn", this.wildDespawn);
      out.addProperty("wanderRadius", this.wanderRadius);
      out.addProperty("hornCallsFromAfar", this.hornCallsFromAfar);
      out.addProperty("dragonBite", this.dragonBite);
      out.addProperty("scaleShedMinutes", this.scaleShedMinutes);
      out.addProperty("dragonGlow", this.dragonGlow);
      JsonObject h = new JsonObject();
      // 2.0.1: there was no word on spawning, and a player read spawnChance 0.12 as 0.12 % (10 Dec)
      help(h, "spawning", "naturalSpawning (default true), spawnIntervalTicks (default 400 = 20 seconds) and spawnChance (0 to 1, default 0.03 = 3 %; it was 0.12 up to 2.0.5): every spawnIntervalTicks each player has a spawnChance chance that one wild dragon appears 40-90 blocks away, in a biome its kind lives in - with the defaults about one every 11 minutes. spawnSpacing (default 96): not within that many blocks of another wild dragon, and not while a wild dragon is within that many blocks of the player. More dragons: a higher spawnChance (0.12 = four times more). Fewer: a lower one or a longer spawnIntervalTicks. Wild dragons stay unless wildDespawn is true.");
      help(h, "items", "Item lists take item ids (\"minecraft:diamond\" or just \"diamond\") and tags (\"#minecraft:meat\"). An empty list [] keeps the default.");
      help(h, "tameItems", "Items that tame a wild adult dragon, e.g. [\"diamond\", \"emerald\", \"gold_ingot\"]. Default: meat (Tide Wyrm also fish).");
      help(h, "tameChance", "Chance per item that the dragon is tamed (0..1). Default 0.333.");
      help(h, "foodItems", "Items that heal a tamed dragon and help a hatchling grow. Default: meat (Tide Wyrm also fish).");
      help(h, "breedItems", "Items for breeding. Default: golden apples.");
      help(h, "multipliers", "healthMultiplier, attackDamageMultiplier, armorMultiplier, walkSpeedMultiplier, flySpeedMultiplier, abilityDamageMultiplier: 1.0 = normal, 2.0 = double.");
      help(h, "abilities", "false switches an ability off for every dragon (riders and wild dragons, and a hybrid's blood effect).");
      help(h, "riderSeeThrough", "\"off\", \"first_person\" (in first person the dragon you ride is not drawn, so it does not block the view) or \"always\" (the same, and seen from behind it is see-through). Only for you: set it on your own game, not on the server.");
      help(h, "aimMark", "true (default): while you ride and look from behind (F5), a small cross shows where the dragon will hit (the Void Wyrm: where it goes) - red on a creature, grey while it has too little energy. Only for you.");
      help(h, "changes", "A change to this file is picked up within a few seconds, also while the game runs (health and other stats of dragons that are already there: when they are loaded again).");
      help(h, "wingSound", "wingSoundVolume and wingSoundPitch: 1.0 = normal; a lower pitch sounds heavier.");
      help(h, "allowRiding", "true (default): players can ride saddled dragons. false: nobody can climb on a dragon; tamed dragons still follow and fight for their owner.");
      help(h, "allowSaddles", "true (default): a saddle can be put on a tamed dragon. false: saddles can't be put on (shears still take off a saddle that is already on).");
      help(h, "hostileChance", "0 to 1, default 0.33: the chance that a naturally spawned wild dragon is hostile. A hostile dragon attacks players who come within about 24 blocks (not in creative, spectator or peaceful) and shows angry particles. Summoned dragons are never hostile.");
      help(h, "hostileTamable", "true (default): a hostile dragon can be tamed with its taming item like any wild dragon and then stops being hostile. false: hostile dragons can't be tamed.");
      help(h, "wildDespawn", "false (default): wild dragons never despawn. true: wild dragons despawn like other mobs when no player is near (at once beyond 128 blocks, now and then beyond 32). Tamed, named, leashed dragons and hatchlings never despawn.");
      help(h, "wanderRadius", "6-64, default 20: how far a tamed dragon told to roam walks and flies from the spot where you left it. Sneak + right-click a tamed dragon switches follow -> stay -> roam.");
      help(h, "hornCallsFromAfar", "true (default): a dragon horn calls your grown dragons from wherever they are, also from another dimension. false: only dragons within about 96 blocks hear it.");
      help(h, "dragonBite", "true (default): the attack key (left mouse button) lets the dragon you ride bite what is in front of it. false: a rider can only use its ability.");
      help(h, "scaleShedMinutes", "15 (default): a tamed, grown dragon sheds a dragon scale about every 15 minutes (between two thirds and four thirds of that), while it is on the ground without a rider and a player is near. 0: never, then scales only come from killed dragons.");
      help(h, "dragonGlow", "true (default): the eyes and markings of dragons and the cracks of eggs glow in the dark. false: no glow at all - use it if a shader pack or another mod makes the whole dragon glow or flicker. Client side.");
      help(h, "sneakFliesDown", "false (default): the sneak key (Left Shift) dismounts, also in the air. true: in the air the sneak key flies down and you only dismount on the ground or in water. In multiplayer set it on the server and in your own game.");
      help(h, "restart", "Not needed (since 2.0.7): changes in this file are picked up within a few seconds, on a server too. Only the multipliers reach a dragon that is already there when it is loaded the next time.");
      out.add("_help", h);
      return out;
   }

   private static boolean bool(JsonObject json, String key, boolean def) {
      try {
         return json.has(key) ? json.get(key).getAsBoolean() : def;
      } catch (RuntimeException e) {
         return def;
      }
   }

   private static float number(JsonObject json, String key, float def, float min, float max) {
      try {
         if (json.has(key)) {
            float v = json.get(key).getAsFloat();
            if (!Float.isNaN(v)) {
               return Math.max(min, Math.min(max, v));
            }
         }
      } catch (RuntimeException ignored) {
      }
      return def;
   }

   private static List<String> strings(JsonObject json, String key) {
      List<String> out = new ArrayList<>();
      if (json.has(key)) {
         JsonElement e = json.get(key);
         try {
            if (e.isJsonArray()) {
               for (JsonElement x : e.getAsJsonArray()) {
                  out.add(x.getAsString());
               }
            } else if (e.isJsonPrimitive()) {
               out.add(e.getAsString());
            }
         } catch (RuntimeException ignored) {
         }
      }
      return out;
   }

   private static JsonArray array(List<String> list) {
      JsonArray a = new JsonArray();
      for (String s : list) {
         a.add(s);
      }
      return a;
   }

   private static void help(JsonObject h, String key, String text) {
      h.addProperty(key, text);
   }
}
