package com.pokato.skywyrms.entity.ai;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.Target;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

/**
 * 2.0: the paths of a dragon on the ground - the game's own, but for where a path BEGINS.
 *
 * A path is a row of blocks, and a mob wider than a block stands on a path node with that block as the corner of its
 * box, its middle a block and a half further on. The game begins a path at the block the mob's middle is in all the
 * same, so the first node of a wide mob lies a block or so to one side (always the same side); and when a step or a
 * wall is in the way of a mob standing so, it begins at a corner of the mob's box instead - a block BEHIND a dragon
 * that walks east or south. A node counts as reached only from one side as well. A cow does not care. A dragon that
 * walks up the stairs behind its owner gets a new path every ten ticks (DragonFollowGoal): it drifted off sideways
 * with each of them, and with every other one it had its first node behind it, climbed the next step, could not reach
 * that node from up there any more, and turned a whole circle on the stairs to go back for it (seen in the game test,
 * 4 Dec: `r3_stairs_repath`; before, 176 degrees round and seventeen blocks short of where it was sent).
 *
 * And a node on the way counts as reached only from one side: a mob wider than a block must come within half its width
 * of the MIDDLE OF THE NODE'S BLOCK, which for a dragon is a block and a half north-west of where it stands on that
 * node. Walking east or south it has every node long before it gets there; walking west or north it must come within
 * 0.4 blocks, and a dragon that is 0.4 blocks south or east of its path as it goes by (it cuts corners: DragonMoveControl
 * steers at a point four blocks ahead) has missed the node - and turns round for it.
 *
 * So: a path begins at the block that puts the first node under the dragon where it stands (when the dragon can stand
 * so - otherwise at the nearest block beside it from which it can, otherwise as the game has it), and ends with the
 * dragon's middle in the block it was sent to; the nodes of a new
 * path that the dragon stands on already are done with; and so is a node the dragon has gone past on its way to the
 * next one. The game's own rule still comes first wherever it is met - on a straight walk nothing changes.
 */
public class DragonNavigation extends GroundPathNavigation {
   /** blocks: the nodes of a new path that are nearer than this, sideways and along, are where the dragon is already */
   private static final double START = 1.5;
   /** blocks: a node the dragon goes past no further than this to the side of its path has been passed, not missed */
   private static final double BESIDE = 2.0;
   /** the path whose beginning has been seen to */
   private Path begun;

   public DragonNavigation(Mob mob, Level level) {
      super(mob, level);
   }

   @Override
   protected PathFinder createPathFinder(int maxVisitedNodes) {
      this.nodeEvaluator = new Evaluator();
      return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
   }

   @Override
   protected void followThePath() {
      if (this.path != this.begun) {
         this.begun = this.path;
         // (a block and a half: the first node is at most that far from the dragon, see getStart; not the last node: the
         // path is to end where the game ends it)
         while (this.path.getNextNodeIndex() + 1 < this.path.getNodeCount()) {
            Vec3 at = this.path.getNextEntityPos(this.mob);
            if (Math.abs(this.mob.getX() - at.x) >= START || Math.abs(this.mob.getZ() - at.z) >= START || Math.abs(this.mob.getY() - at.y) >= 1.0) {
               break;
            }
            this.path.advance();
         }
      }
      // gone past: level with the node, and beyond it on the way to the next one
      while (this.path.getNextNodeIndex() + 1 < this.path.getNodeCount()) {
         int i = this.path.getNextNodeIndex();
         Vec3 node = this.path.getEntityPosAtNode(this.mob, i);
         Vec3 next = this.path.getEntityPosAtNode(this.mob, i + 1);
         double dx = next.x - node.x;
         double dz = next.z - node.z;
         double length = Math.sqrt(dx * dx + dz * dz);
         double px = this.mob.getX() - node.x;
         double pz = this.mob.getZ() - node.z;
         if (length < 1.0E-6 || Math.abs(this.mob.getY() - node.y) >= 1.0 || px * dx + pz * dz < 0.0 || Math.abs(px * dz - pz * dx) >= BESIDE * length) {
            break;
         }
         this.path.advance();
      }
      super.followThePath();
   }

   private static final class Evaluator extends WalkNodeEvaluator {
      /**
       * Where a path ENDS: at the node on which the mob stands with its middle in the block it was sent to - not with
       * that block as the corner of its box, a block and a half short of its middle (a dragon sent straight ahead along
       * a line of blocks ended its walk with a swerve to the side).
       */
      @Override
      //#if MC >= 12005
      public Target getTarget(double x, double y, double z) {
         return super.getTarget(x - (this.entityWidth - 1) * 0.5, y, z - (this.entityDepth - 1) * 0.5);
      //#else
      public Target getGoal(double x, double y, double z) {
         return super.getGoal(x - (this.entityWidth - 1) * 0.5, y, z - (this.entityDepth - 1) * 0.5);
      //#endif
      }

      @Override
      public Node getStart() {
         Node start = super.getStart();
         if (start == null || this.entityWidth <= 1 && this.entityDepth <= 1) {
            return start;
         }
         // The corner block of the box of a mob that stands on a node right where this one stands - or, where it cannot
         // stand so (its box hangs over the edge of a step it is coming down: the blocks under most of it are air), the
         // nearest block beside that one from which it can.
         int x = Mth.floor(this.mob.getX() - (this.entityWidth - 1) * 0.5);
         int z = Mth.floor(this.mob.getZ() - (this.entityDepth - 1) * 0.5);
         BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
         BlockPos best = null;
         double nearest = Double.MAX_VALUE;
         for (int i = -1; i <= 1; i++) {
            for (int k = -1; k <= 1; k++) {
               double dx = x + i + this.entityWidth * 0.5 - this.mob.getX();
               double dz = z + k + this.entityDepth * 0.5 - this.mob.getZ();
               if (dx * dx + dz * dz < nearest && this.canStartAt(at.set(x + i, start.y, z + k))) {
                  nearest = dx * dx + dz * dz;
                  best = at.immutable();
               }
            }
         }
         if (best == null || best.getX() == start.x && best.getZ() == start.z) {
            return start;
         }
         return this.getStartNode(best);
      }
   }
}
