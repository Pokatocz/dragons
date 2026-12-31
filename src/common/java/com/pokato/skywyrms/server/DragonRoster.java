package com.pokato.skywyrms.server;

import com.pokato.skywyrms.Skywyrms;
import com.pokato.skywyrms.compat.Nbt;
import com.pokato.skywyrms.entity.DragonEntity;
//#if MC >= 12105
import com.mojang.serialization.Codec;
//#endif
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
//#if MC >= 12005 && MC < 12105
import net.minecraft.core.HolderLookup;
//#endif
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
//#if MC >= 12002
import net.minecraft.util.datafix.DataFixTypes;
//#endif
import net.minecraft.world.level.saveddata.SavedData;
//#if MC >= 12105
import net.minecraft.world.level.saveddata.SavedDataType;
//#endif

/**
 * 2.1.0: where every tamed dragon is, also while nobody is near it. The game knows only the creatures whose chunks are
 * loaded; the dragon horn ({@link HornCall}) has to find the one left at home, too. So each tamed dragon writes down once
 * a second where it is, and the list is kept with the world (data/skywyrms_dragons of the overworld).
 * A dragon is on the list from the first second it is in the game: one tamed with an older version once somebody has been
 * near it again.
 */
public final class DragonRoster extends SavedData {
   private static final String FILE = "skywyrms_dragons";
   //#if MC >= 12105
   private static final Codec<DragonRoster> CODEC = CompoundTag.CODEC.xmap(DragonRoster::read, roster -> roster.write(new CompoundTag()));
   //#endif
   //#if MC >= 260100
   private static final SavedDataType<DragonRoster> TYPE = new SavedDataType<>(Skywyrms.id("dragons"), DragonRoster::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
   //#elif MC >= 12105
   private static final SavedDataType<DragonRoster> TYPE = new SavedDataType<>(FILE, DragonRoster::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
   //#elif MC >= 12005
   private static final SavedData.Factory<DragonRoster> TYPE = new SavedData.Factory<>(DragonRoster::new, (tag, registries) -> read(tag), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
   //#elif MC >= 12002
   private static final SavedData.Factory<DragonRoster> TYPE = new SavedData.Factory<>(DragonRoster::new, DragonRoster::read, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
   //#endif

   /** one dragon: whose it is, where it was seen last, and what its owner calls it */
   public static final class Entry {
      public final UUID dragon;
      public final UUID owner;
      /** as {@code level.dimension().toString()} writes it */
      public final String dimension;
      public final BlockPos at;
      public final String name;
      public final boolean baby;
      /** on a lead */
      public final boolean tied;

      private Entry(UUID dragon, UUID owner, String dimension, BlockPos at, String name, boolean baby, boolean tied) {
         this.dragon = dragon;
         this.owner = owner;
         this.dimension = dimension;
         this.at = at;
         this.name = name;
         this.baby = baby;
         this.tied = tied;
      }

      private boolean says(Entry other) {
         return this.owner.equals(other.owner) && this.dimension.equals(other.dimension) && this.at.closerThan(other.at, 4.0) && this.name.equals(other.name) && this.baby == other.baby
            && this.tied == other.tied;
      }
   }

   private final Map<UUID, Entry> dragons = new HashMap<>();

   private DragonRoster() {
   }

   public static DragonRoster of(MinecraftServer server) {
      //#if MC >= 260100
      return server.overworld().getDataStorage().computeIfAbsent(TYPE).withOldList(server);
      //#elif MC >= 12105
      return server.overworld().getDataStorage().computeIfAbsent(TYPE);
      //#elif MC >= 12002
      return server.overworld().getDataStorage().computeIfAbsent(TYPE, FILE);
      //#else
      return server.overworld().getDataStorage().computeIfAbsent(DragonRoster::read, DragonRoster::new, FILE);
      //#endif
   }

   //#if MC >= 260100
   /** the list of the world's older version has been read (kept with the list: read again later, it would bring back dragons that have died since) */
   private boolean oldListRead;

   /**
    * A world from before 26.1 has its list in data/skywyrms_dragons.dat. Since then the game keeps such files in another
    * place, and when it upgrades a world it moves only those of its own: that list is read here, once.
    */
   private DragonRoster withOldList(MinecraftServer server) {
      if (!this.oldListRead) {
         this.oldListRead = true;
         java.nio.file.Path old = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data").resolve(FILE + ".dat");
         if (java.nio.file.Files.isRegularFile(old)) {
            this.setDirty();
            try {
               CompoundTag data = Nbt.getCompound(net.minecraft.nbt.NbtIo.readCompressed(old, net.minecraft.nbt.NbtAccounter.unlimitedHeap()), "data");
               if (data != null) {
                  Map<UUID, Entry> known = read(data).dragons;
                  known.forEach(this.dragons::putIfAbsent);
                  Skywyrms.LOGGER.info("{} tamed dragons are taken over from the list of this world's older version", known.size());
               }
            } catch (java.io.IOException | RuntimeException e) {
               Skywyrms.LOGGER.warn("The list of dragons of this world's older version cannot be read: {}", e.toString());
            }
         }
      }

      return this;
   }
   //#endif

   /** A tamed dragon says where it is (from its tick, once a second). One without a will of its own (NoAI, a statue) is not on the list. */
   public static void note(MinecraftServer server, DragonEntity dragon) {
      UUID owner = DragonEntity.ownerUuid(dragon);
      if (dragon.isNoAi()) {
         of(server).forget(dragon.getUUID());
      } else if (owner != null && dragon.isAlive()) {
         of(server).put(new Entry(dragon.getUUID(), owner, dragon.level().dimension().toString(), dragon.blockPosition(), dragon.getName().getString(), dragon.isBaby(), dragon.isTied()));
      }
   }

   private void put(Entry entry) {
      Entry known = this.dragons.get(entry.dragon);
      if (known == null || !known.says(entry)) {
         this.dragons.put(entry.dragon, entry);
         this.setDirty();
      }
   }

   /** It died, or was taken out of the world. */
   public void forget(UUID dragon) {
      if (this.dragons.remove(dragon) != null) {
         this.setDirty();
      }
   }

   /** where that dragon was seen last, or null */
   public Entry entry(UUID dragon) {
      return this.dragons.get(dragon);
   }

   public List<Entry> of(UUID owner) {
      List<Entry> found = new ArrayList<>();
      for (Entry entry : this.dragons.values()) {
         if (entry.owner.equals(owner)) {
            found.add(entry);
         }
      }

      return found;
   }

   private static DragonRoster read(CompoundTag tag) {
      DragonRoster roster = new DragonRoster();
      CompoundTag list = Nbt.getCompound(tag, "Dragons");
      if (list != null) {
         //#if MC >= 12105
         for (String key : list.keySet()) {
         //#else
         for (String key : list.getAllKeys()) {
         //#endif
            CompoundTag one = Nbt.getCompound(list, key);
            if (one != null) {
               try {
                  UUID dragon = UUID.fromString(key);
                  roster.dragons.put(dragon, new Entry(dragon, UUID.fromString(Nbt.getString(one, "Owner", "")), Nbt.getString(one, "Dimension", ""),
                     new BlockPos(Nbt.getInt(one, "X", 0), Nbt.getInt(one, "Y", 0), Nbt.getInt(one, "Z", 0)), Nbt.getString(one, "Name", ""), Nbt.getBoolean(one, "Baby", false),
                     Nbt.getBoolean(one, "Tied", false)));
               } catch (IllegalArgumentException e) {
                  Skywyrms.LOGGER.warn("A line of the list of dragons cannot be read and is left out: {}", key);
               }
            }
         }
      }

      //#if MC >= 260100
      roster.oldListRead = Nbt.getBoolean(tag, "OldListRead", false);
      //#endif
      return roster;
   }

   private CompoundTag write(CompoundTag tag) {
      CompoundTag list = new CompoundTag();
      for (Entry entry : this.dragons.values()) {
         CompoundTag one = new CompoundTag();
         one.putString("Owner", entry.owner.toString());
         one.putString("Dimension", entry.dimension);
         one.putInt("X", entry.at.getX());
         one.putInt("Y", entry.at.getY());
         one.putInt("Z", entry.at.getZ());
         one.putString("Name", entry.name);
         one.putBoolean("Baby", entry.baby);
         one.putBoolean("Tied", entry.tied);
         list.put(entry.dragon.toString(), one);
      }

      tag.put("Dragons", list);
      //#if MC >= 260100
      tag.putBoolean("OldListRead", this.oldListRead);
      //#endif
      return tag;
   }

   //#if MC >= 12005 && MC < 12105
   public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
      return this.write(tag);
   }
   //#elif MC < 12005
   public CompoundTag save(CompoundTag tag) {
      return this.write(tag);
   }
   //#endif
}
