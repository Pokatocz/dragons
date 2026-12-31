package com.pokato.skywyrms.server;

import com.pokato.skywyrms.config.ModConfig;
import com.pokato.skywyrms.entity.DragonEntity;
import com.pokato.skywyrms.registry.ModSounds;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 2.1.0: what the dragon horn does (DragonHornItem).
 * <p>
 * A call: every tamed dragon of the player leaves what it does and comes. One that is near walks or flies over by itself
 * (its own follow goal). One that is far, in another dimension or in a part of the world that is not loaded is put into
 * the sky off to the side of the player, some fifty blocks away, and flies in from there; where there is no sky (the
 * Nether, a cave) it is put on free ground in sight of the player.
 * <p>
 * An order: all dragons of the player around him follow, stay or roam - the same three a sneaking click gives one dragon.
 */
public final class HornCall {
   /** a grown dragon in this range comes by itself (its follow goal would put one that is farther behind its owner) */
   private static final double NEAR = 96.0;
   private static final double NEAR_HATCHLING = 40.0;
   /** a dragon in this range is here already */
   private static final double HERE = 14.0;
   private static final double ORDER_RANGE = 64.0;
   /** how long a dragon in an unloaded part of the world is waited for, in ticks */
   private static final int WAIT = 200;
   /** its chunk is there and it is not: so long its neighbours are waited for */
   private static final int WAIT_LOADED = 40;

   /** a dragon that is on its way from afar */
   private static final class Coming {
      private final MinecraftServer server;
      private final UUID player;
      private final UUID dragon;
      private final String name;
      /** where it is, as the roster has it (null: it was loaded when the horn was blown) */
      private DragonRoster.Entry from;
      private final int place;
      private int delay;
      private boolean asked;
      private int waited;
      private int missing;

      private Coming(MinecraftServer server, UUID player, UUID dragon, String name, DragonRoster.Entry from, int place) {
         this.server = server;
         this.player = player;
         this.dragon = dragon;
         this.name = name;
         this.from = from;
         this.place = place;
         this.delay = 6 + place * 7; // (one after the other)
      }
   }

   private static final List<Coming> COMING = new ArrayList<>();

   private HornCall() {
   }

   /** The horn is blown: @param hornName the name it got in an anvil, or null */
   public static void call(ServerPlayer player, String hornName) {
      ServerLevel here = level(player);
      MinecraftServer server = here.getServer();
      UUID me = player.getUUID();
      List<DragonEntity> loaded = new ArrayList<>();
      List<DragonRoster.Entry> away = DragonRoster.of(server).of(me);

      for (ServerLevel level : server.getAllLevels()) {
         for (Entity entity : level.getAllEntities()) {
            if (entity instanceof DragonEntity dragon && dragon.isAlive() && dragon.isTame() && me.equals(DragonEntity.ownerUuid(dragon))) {
               loaded.add(dragon);
            }
         }
      }

      for (DragonEntity dragon : loaded) {
         away.removeIf(entry -> entry.dragon.equals(dragon.getUUID()));
      }

      loaded.removeIf(DragonEntity::isNoAi); // (a statue: a map maker's, it does not hear)
      Predicate<String> meant = meant(hornName, loaded, away);
      loaded.removeIf(dragon -> !meant.test(dragon.getName().getString()));
      away.removeIf(entry -> !meant.test(entry.name));
      loaded.sort(Comparator.comparingDouble(dragon -> dragon.level() == here ? dragon.distanceToSqr(player) : Double.MAX_VALUE));
      boolean afar = ModConfig.get().hornCallsFromAfar;
      int around = 0;
      int young = 0;
      int held = 0;
      int tooFar = 0;
      int answers = 0;
      List<Component> coming = new ArrayList<>();

      for (DragonEntity dragon : loaded) {
         if (dragon.isVehicle() || dragon.isPassenger() || dragon.isTied()) {
            held++;
            continue;
         }

         double distance = dragon.level() == here ? dragon.distanceTo(player) : Double.MAX_VALUE;
         if (distance <= (dragon.isBaby() ? NEAR_HATCHLING : NEAR) && here.isPositionEntityTicking(dragon.blockPosition())) {
            if (distance <= HERE) {
               if (dragon.order() != DragonEntity.FOLLOW) { // (else it is left to what it does: it may be fighting for him)
                  dragon.giveOrder(DragonEntity.FOLLOW);
               }

               around++;
            } else {
               dragon.comeAway();
               coming.add(dragon.getDisplayName());
            }

            hears(here, dragon);
            if (answers++ < 2) {
               dragon.runLater(14 + 16 * answers, dragon::roar);
            }
         } else if (dragon.isBaby()) {
            young++;
         } else if (!afar) {
            tooFar++;
         } else if (send(server, me, dragon.getUUID(), dragon.getName().getString(), null, coming.size())) {
            coming.add(dragon.getDisplayName());
         }
      }

      for (DragonRoster.Entry entry : away) {
         if (entry.tied) {
            held++;
         } else if (entry.baby) {
            young++;
         } else if (!afar) {
            tooFar++;
         } else if (send(server, me, entry.dragon, entry.name, entry, coming.size())) {
            coming.add(Component.literal(entry.name));
         }
      }

      if (coming.size() == 1) {
         tell(player, Component.translatable("message.skywyrms.horn_one", new Object[]{coming.get(0)}));
      } else if (!coming.isEmpty()) {
         tell(player, Component.translatable("message.skywyrms.horn_many", new Object[]{coming.size()}));
      } else if (around > 0) {
         tell(player, Component.translatable("message.skywyrms.horn_here"));
      } else if (isExpected(server, me)) {
         tell(player, Component.translatable("message.skywyrms.horn_wait"));
      } else if (tooFar > 0) {
         tell(player, Component.translatable("message.skywyrms.horn_too_far"));
      } else if (young > 0) {
         tell(player, Component.translatable("message.skywyrms.horn_young"));
      } else if (held > 0) {
         tell(player, Component.translatable("message.skywyrms.horn_held"));
      } else {
         tell(player, Component.translatable("message.skywyrms.horn_none"));
      }
   }

   /** The horn is blown by a sneaking player: the dragons around follow, stay or roam. */
   public static void order(ServerPlayer player, String hornName) {
      ServerLevel here = level(player);
      List<DragonEntity> around = new ArrayList<>(here.getEntitiesOfClass(DragonEntity.class, player.getBoundingBox().inflate(ORDER_RANGE),
         dragon -> dragon.isAlive() && !dragon.isNoAi() && dragon.isTame() && player.getUUID().equals(DragonEntity.ownerUuid(dragon)) && !dragon.isVehicle()
            && dragon.distanceTo(player) <= ORDER_RANGE));
      Predicate<String> meant = meant(hornName, around, Collections.emptyList());
      around.removeIf(dragon -> !meant.test(dragon.getName().getString()));
      if (around.isEmpty()) {
         tell(player, Component.translatable("message.skywyrms.horn_nobody"));
         return;
      }

      // all of one mind: the next order, as a click gives it. Mixed: first they all follow.
      int now = around.get(0).order();
      boolean same = around.stream().allMatch(dragon -> dragon.order() == now);
      int next = same ? DragonEntity.nextOrder(now) : DragonEntity.FOLLOW;

      for (DragonEntity dragon : around) {
         dragon.giveOrder(next);
         hears(here, dragon);
      }

      String key = next == DragonEntity.STAY ? "staying" : next == DragonEntity.ROAM ? "wandering" : "following";
      if (around.size() == 1) {
         tell(player, Component.translatable("message.skywyrms." + key, new Object[]{around.get(0).getDisplayName()}));
      } else {
         tell(player, Component.translatable("message.skywyrms.horn_" + key, new Object[]{around.size()}));
      }
   }

   /**
    * Whom a horn means. One without a name: every dragon. One with a name: the dragons whose name is in it, or that have
    * it in theirs ("Smaug" and "Horn of Smaug" both call Smaug, "Ember" all Ember Wyrms) - and if there is no such dragon,
    * every dragon again: then the name was only given for the looks.
    */
   private static Predicate<String> meant(String hornName, List<DragonEntity> loaded, List<DragonRoster.Entry> away) {
      String horn = hornName == null ? "" : hornName.trim().toLowerCase(Locale.ROOT);
      if (horn.isEmpty()) {
         return name -> true;
      }

      Predicate<String> match = name -> {
         String dragon = name.trim().toLowerCase(Locale.ROOT);
         return !dragon.isEmpty() && (dragon.contains(horn) || dragon.length() >= 3 && horn.contains(dragon));
      };
      boolean any = loaded.stream().anyMatch(dragon -> match.test(dragon.getName().getString())) || away.stream().anyMatch(entry -> match.test(entry.name));
      return any ? match : name -> true;
   }

   /** @return false: it is on its way already */
   private static boolean send(MinecraftServer server, UUID player, UUID dragon, String name, DragonRoster.Entry from, int place) {
      for (Coming other : COMING) {
         if (other.server == server && other.dragon.equals(dragon)) {
            return false;
         }
      }

      COMING.add(new Coming(server, player, dragon, name, from, place));
      return true;
   }

   private static boolean isExpected(MinecraftServer server, UUID player) {
      return COMING.stream().anyMatch(other -> other.server == server && other.player.equals(player));
   }

   public static void tick(MinecraftServer server) {
      if (COMING.isEmpty()) {
         return;
      }


      for (Iterator<Coming> all = COMING.iterator(); all.hasNext(); ) {
         Coming one = all.next();
         ServerPlayer player = one.server == server ? server.getPlayerList().getPlayer(one.player) : null;
         if (player == null || !player.isAlive() || player.isSpectator()) {
            all.remove(); // (he left, or this is another world)
         } else if (--one.delay <= 0) {
            DragonEntity dragon = find(server, one.dragon);
            if (dragon != null) {
               all.remove();
               bring(dragon, player, one.place);
            } else if (!stillLooking(server, one)) {
               all.remove();
               tell(player, Component.translatable("message.skywyrms.horn_lost", new Object[]{one.name}));
            }
         }
      }
   }

   private static DragonEntity find(MinecraftServer server, UUID dragon) {
      for (ServerLevel level : server.getAllLevels()) {
         if (level.getEntity(dragon) instanceof DragonEntity found && found.isAlive()) {
            return found;
         }
      }

      return null;
   }

   /** Has the part of the world the dragon was last seen in loaded, and waits for it. */
   private static boolean stillLooking(MinecraftServer server, Coming one) {
      if (one.from == null) {
         // (it was loaded a moment ago: its part of the world has been unloaded since, or it is between two worlds, or gone)
         one.from = DragonRoster.of(server).entry(one.dragon);
         if (one.from == null) {
            return ++one.waited < WAIT_LOADED;
         }
      }

      for (ServerLevel level : server.getAllLevels()) {
         if (level.dimension().toString().equals(one.from.dimension)) {
            ChunkPos chunk = new ChunkPos(one.from.at.getX() >> 4, one.from.at.getZ() >> 4);
            if (!one.asked) {
               one.asked = true;
               //#if MC >= 12105
               level.getChunkSource().addTicketWithRadius(TicketType.PORTAL, chunk, 3);
               //#else
               level.getChunkSource().addRegionTicket(TicketType.PORTAL, chunk, 3, one.from.at);
               //#endif
            }

            //#if MC >= 260100
            boolean there = level.areEntitiesLoaded(chunk.pack());
            //#else
            boolean there = level.areEntitiesLoaded(chunk.toLong());
            //#endif
            if (there && ++one.missing >= WAIT_LOADED) {
               DragonRoster.of(server).forget(one.dragon); // (not where it was, and nowhere else: seen again, it is on the list again)
               return false;
            }

            return ++one.waited < WAIT;
         }
      }

      return false;
   }

   private static void bring(DragonEntity dragon, ServerPlayer player, int place) {
      if (dragon.isVehicle() || dragon.isPassenger() || dragon.isTied()) {
         tell(player, Component.translatable("message.skywyrms.horn_held")); // (somebody got on or tied it up while the horn was still sounding)
         return;
      }

      ServerLevel to = level(player);
      if (dragon.level() == to && dragon.distanceTo(player) <= HERE * 2.0) {
         dragon.giveOrder(DragonEntity.FOLLOW); // (he went to meet it)
         return;
      }

      Vec3 spot = skySpot(dragon, player, to, place);
      boolean flying = spot != null;
      if (spot == null) {
         spot = groundSpot(dragon, player, to, place);
      }

      if (spot == null) {
         tell(player, Component.translatable("message.skywyrms.horn_no_room", new Object[]{dragon.getDisplayName()}));
         return; // (it stays where it is, with the order it had)
      }

      dragon.giveOrder(DragonEntity.FOLLOW);

      Vec3 way = player.position().subtract(spot);
      float yaw = (float)(Mth.atan2(way.z, way.x) * (180.0 / Math.PI)) - 90.0F;
      dragon.setAiFlying(false);
      dragon.setFlying(false);
      dragon.setDeltaMovement(Vec3.ZERO);
      //#if MC >= 12102
      dragon.teleportTo(to, spot.x, spot.y, spot.z, Set.of(), yaw, 0.0F, false);
      //#else
      dragon.teleportTo(to, spot.x, spot.y, spot.z, Set.of(), yaw, 0.0F);
      //#endif
      // (in another dimension it is a new creature with the same id, made by the game from the old one)
      if (to.getEntity(dragon.getUUID()) instanceof DragonEntity there && there.isAlive()) {
         there.yBodyRot = yaw;
         there.yHeadRot = yaw;
         if (flying) {
            there.flyIn(new Vec3(way.x, 0.0, way.z).normalize().scale(there.flightTopSpeed()), player.onGround() ? player.position() : null);
            if (place < 3) {
               there.answer();
            }
         } else {
            to.sendParticles(ParticleTypes.POOF, spot.x, spot.y + there.getBbHeight() * 0.5, spot.z, 40, there.getBbWidth() * 0.6, there.getBbHeight() * 0.3, there.getBbWidth() * 0.6, 0.03);
            to.playSound(null, there, ModSounds.get(ModSounds.FLAP), SoundSource.NEUTRAL, 2.0F, 0.9F);
            if (place < 3) {
               there.runLater(12, there::roar);
            }
         }
      }
   }

   /**
    * In the sky, off to the side of where the player looks (so it is not seen appearing, and flies into view), or null:
    * there is no sky here to fly in from.
    */
   private static Vec3 skySpot(DragonEntity dragon, ServerPlayer player, ServerLevel level, int place) {
      if (dragon.isBaby() || level.dimensionType().hasCeiling() || !nearSky(dragon, player, level)) {
         return null;
      }

      //#if MC >= 12102
      double roof = level.getMaxY() - 8.0;
      //#else
      double roof = level.getMaxBuildHeight() - 8.0;
      //#endif
      int side = place % 2 == 0 ? 1 : -1;
      double look = Math.toRadians(player.getYRot() + 90.0F);

      for (double away : new double[]{52.0, 42.0, 32.0, 24.0}) {
         for (int turn = 0; turn < 12; turn++) {
            // 65 degrees to one side, then to the other, then further round to the back
            int step = place / 2 + turn / 2;
            double angle = look + Math.toRadians((65.0 + step % 6 * 21.0) * (turn % 2 == 0 ? side : -side));
            double x = player.getX() + Math.cos(angle) * (away + place % 3 * 5.0);
            double z = player.getZ() + Math.sin(angle) * (away + place % 3 * 5.0);
            BlockPos column = BlockPos.containing(x, player.getY(), z);
            if (level.hasChunkAt(column) && level.isPositionEntityTicking(column)) {
               double y = Math.max(player.getY() + 9.0, level.getHeight(Types.MOTION_BLOCKING, column.getX(), column.getZ()) + 12.0) + place % 4 * 3.0;
               Vec3 spot = new Vec3(x, Math.min(y, roof), z);
               if (spot.y >= level.getHeight(Types.MOTION_BLOCKING, column.getX(), column.getZ()) + 3.0 && level.noCollision(dragon, at(dragon, spot).inflate(1.0))) {
                  return spot;
               }
            }
         }
      }

      return null;
   }

   /** Is the player under the open sky, or in a house or under a tree with open ground around - where a dragon can land? */
   private static boolean nearSky(DragonEntity dragon, ServerPlayer player, ServerLevel level) {
      if (player.getY() >= level.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ()) - 1.0) {
         return true;
      }

      for (int i = 0; i < 16; i++) {
         double angle = Math.PI / 8.0 * i;
         double radius = dragon.getBbWidth() + (i % 2 == 0 ? 6.5 : 8.5);
         int x = Mth.floor(player.getX() + Math.cos(angle) * radius);
         int z = Mth.floor(player.getZ() + Math.sin(angle) * radius);
         if (level.hasChunkAt(new BlockPos(x, 0, z))) {
            int ground = level.getHeight(Types.MOTION_BLOCKING, x, z);
            if (Math.abs(ground - player.getY()) <= 4.0 && level.getFluidState(new BlockPos(x, ground - 1, z)).isEmpty()
               && level.noCollision(dragon, at(dragon, new Vec3(x + 0.5, ground, z + 0.5)))) {
               return true;
            }
         }
      }

      return false;
   }

   /** Free, firm ground in sight of the player, in front of him rather than behind; or null. */
   private static Vec3 groundSpot(DragonEntity dragon, ServerPlayer player, ServerLevel level, int place) {
      double look = Math.toRadians(player.getYRot() + 90.0F);
      Vec3 eye = player.getEyePosition();
      int side = place % 2 == 0 ? 1 : -1;
      int feet = Mth.floor(player.getY() + 0.01);

      // (its head reaches some three blocks out of the box it stands with: right beside the player only if there is no more room)
      for (double radius : new double[]{7.0, 8.5, 10.0, 11.5, 13.0, 5.5, 4.0}) {
         for (int turn = 0; turn < 16; turn++) {
            double angle = look + Math.toRadians((22.5 * ((turn + 1) / 2)) * (turn % 2 == 0 ? side : -side));
            int x = Mth.floor(player.getX() + Math.cos(angle) * radius);
            int z = Mth.floor(player.getZ() + Math.sin(angle) * radius);
            if (!level.hasChunkAt(new BlockPos(x, feet, z))) {
               continue;
            }

            for (int dy = 0; dy <= 10; dy++) {
               int y = feet + (dy % 2 == 0 ? -dy / 2 : (dy + 1) / 2);
               BlockPos below = new BlockPos(x, y - 1, z);
               BlockState ground = level.getBlockState(below);
               if (ground.isFaceSturdy(level, below, Direction.UP) && (dragon.fireImmune() || ground.getBlock() != Blocks.MAGMA_BLOCK)) {
                  Vec3 spot = new Vec3(x + 0.5, y, z + 0.5);
                  AABB box = at(dragon, spot);
                  if (level.noCollision(dragon, box) && !level.containsAnyLiquid(box) && !dragon.wouldHarm(level, box) && !box.intersects(player.getBoundingBox())
                     && level.clip(new ClipContext(eye, box.getCenter(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS
                     && level.getEntitiesOfClass(DragonEntity.class, box.inflate(2.0), other -> other != dragon && other.isAlive()).isEmpty()) {
                     return spot;
                  }
               }
            }
         }
      }

      return null;
   }

   private static AABB at(DragonEntity dragon, Vec3 spot) {
      return dragon.getBoundingBox().move(spot.subtract(dragon.position()));
   }

   /** a note over the head of a dragon that heard the horn */
   private static void hears(ServerLevel level, DragonEntity dragon) {
      level.sendParticles(ParticleTypes.NOTE, dragon.getX(), dragon.getY() + dragon.getBbHeight() + 0.9, dragon.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
   }

   /** In the action bar; to the rider of a dragon in the chat: its energy bar has the other place. */
   private static void tell(ServerPlayer player, Component message) {
      if (player.getVehicle() instanceof DragonEntity) {
         player.sendSystemMessage(message);
      } else {
         DragonEntity.message(player, message);
      }
   }

   private static ServerLevel level(ServerPlayer player) {
      return (ServerLevel)player.level();
   }
}
