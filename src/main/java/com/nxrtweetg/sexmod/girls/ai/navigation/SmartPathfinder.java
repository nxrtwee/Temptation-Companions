package com.nxrtweetg.sexmod.girls.ai.navigation;

import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/**
 * Custom Baritone-inspired 3D A* pathfinder supporting walking, stepping, 1-3 block parkour jumps
 * over pits/lava, bridging, pillaring up, obstacle mining, swimming, and climbing.
 */
public final class SmartPathfinder {
   private static final double HEURISTIC_WEIGHT = 1.25;
   private static final int MAX_PARKOUR_GAP = 3;

   private SmartPathfinder() {
   }

   public static PathResult findPath(
      Level level,
      BlockPos start,
      BlockPos goal,
      int goalToleranceSq,
      GirlInventoryManager inventory,
      GirlAiContext context,
      long currentTick,
      int maxNodes,
      boolean allowBlockManipulation
   ) {
      int availableBlocks = allowBlockManipulation && inventory != null ? inventory.countCheapBuildingBlocks() : 0;
      PathResult primary = runSearch(
         level, start, goal, goalToleranceSq, inventory, context, currentTick, maxNodes, allowBlockManipulation, availableBlocks
      );

      // If we failed to reach the goal (or made poor progress) and we have zero cheap blocks,
      // check whether having cheap blocks would unlock a valid route (pillar / bridge).
      if (allowBlockManipulation && availableBlocks == 0 && !primary.reachedGoal()) {
         PathResult hypothetical = runSearch(
            level, start, goal, goalToleranceSq, inventory, context, currentTick, Math.min(maxNodes, 1800), true, 16
         );
         if (hypothetical.reachedGoal() || hypotheticalBestCloser(primary, hypothetical, start, goal)) {
            int blocksUsed = countBlocksPlaced(hypothetical.steps());
            if (blocksUsed > 0) {
               return new PathResult(List.of(), false, true, blocksUsed, primary.nodesVisited() + hypothetical.nodesVisited());
            }
         }
      }

      return primary;
   }

   private static boolean hypotheticalBestCloser(PathResult primary, PathResult hypothetical, BlockPos start, BlockPos goal) {
      if (!hypothetical.hasSteps()) {
         return false;
      }
      BlockPos hypEnd = hypothetical.steps().get(hypothetical.steps().size() - 1).to();
      BlockPos priEnd = primary.hasSteps() ? primary.steps().get(primary.steps().size() - 1).to() : start;
      return hypEnd.distSqr(goal) + 9.0 < priEnd.distSqr(goal);
   }

   private static int countBlocksPlaced(List<PathStep> steps) {
      int count = 0;
      for (PathStep step : steps) {
         if (step.placeTarget() != null) {
            count++;
         }
      }
      return count;
   }

   private static PathResult runSearch(
      Level level,
      BlockPos start,
      BlockPos goal,
      int goalToleranceSq,
      GirlInventoryManager inventory,
      GirlAiContext context,
      long currentTick,
      int maxNodes,
      boolean allowMining,
      int buildingBudget
   ) {
      if (start.distSqr(goal) <= goalToleranceSq) {
         return new PathResult(List.of(), true, false, 0, 1);
      }

      WorldQueryCache world = new WorldQueryCache(level);
      Map<BlockPos, SearchNode> allNodes = new HashMap<>(1024);
      PriorityQueue<SearchNode> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));

      SearchNode startNode = new SearchNode(start.immutable(), null, null, 0.0, heuristic(start, goal), buildingBudget);
      allNodes.put(start, startNode);
      open.add(startNode);

      SearchNode bestFallback = startNode;
      double bestFallbackDist = start.distSqr(goal);
      int visited = 0;

      List<PathStep> scratchNeighbors = new ArrayList<>(24);

      while (!open.isEmpty() && visited < maxNodes) {
         SearchNode current = open.poll();
         if (current.closed) {
            continue;
         }
         current.closed = true;
         visited++;

         double distToGoal = current.pos.distSqr(goal);
         if (distToGoal <= goalToleranceSq) {
            return new PathResult(reconstruct(current), true, false, 0, visited);
         }

         if (distToGoal < bestFallbackDist) {
            bestFallbackDist = distToGoal;
            bestFallback = current;
         }

         scratchNeighbors.clear();
         expandNeighbors(world, current, inventory, context, currentTick, allowMining, scratchNeighbors);

         for (PathStep step : scratchNeighbors) {
            if (context != null && context.isEdgeBlacklisted(step.from(), step.to(), currentTick)) {
               continue;
            }
            int nextBudget = current.blocksRemaining - (step.placeTarget() != null ? 1 : 0);
            if (nextBudget < 0) {
               continue;
            }

            double turnPenalty = directionChangePenalty(current.incomingStep, step);
            double tentativeG = current.g + step.cost() + turnPenalty;
            SearchNode existing = allNodes.get(step.to());
            if (existing != null) {
               if (existing.closed || tentativeG >= existing.g - 1e-4) {
                  continue;
               }
               existing.parent = current;
               existing.incomingStep = step;
               existing.g = tentativeG;
               existing.f = tentativeG + HEURISTIC_WEIGHT * heuristic(step.to(), goal);
               existing.blocksRemaining = nextBudget;
               open.add(existing);
            } else {
               SearchNode next = new SearchNode(
                  step.to().immutable(),
                  current,
                  step,
                  tentativeG,
                  tentativeG + HEURISTIC_WEIGHT * heuristic(step.to(), goal),
                  nextBudget
               );
               allNodes.put(next.pos, next);
               open.add(next);
            }
         }
      }

      if (bestFallback == startNode) {
         return new PathResult(List.of(), false, false, 0, visited);
      }
      return new PathResult(reconstruct(bestFallback), false, false, 0, visited);
   }

   private static void expandNeighbors(
      WorldQueryCache world,
      SearchNode node,
      GirlInventoryManager inv,
      GirlAiContext context,
      long currentTick,
      boolean allowMining,
      List<PathStep> out
   ) {
      BlockPos pos = node.pos;
      if (!world.isLoaded(pos)) {
         return;
      }

      boolean inWater = world.isWater(pos);
      boolean onClimbable = world.isClimbable(pos);

      // 1. Cardinal moves: walk, step-up, step-down, bridge, mine-through, swim
      for (Direction dir : Direction.Plane.HORIZONTAL) {
         BlockPos next = pos.relative(dir);
         if (!world.isLoaded(next)) {
            continue;
         }

         double hazardPenalty = world.hasHazardNearby(next) ? 4.0 : 0.0;

         // Flat walk, swim into/through water, or drop down
         if (isClearBody(world, next, node)) {
            if (world.isWater(next)) {
               out.add(new PathStep(MoveType.SWIM, pos, next, List.of(), null, (inWater ? 1.8 : 2.1) + hazardPenalty));
            } else if (isSupported(world, next, node)) {
               out.add(new PathStep(MoveType.WALK, pos, next, List.of(), null, 1.0 + hazardPenalty));
            } else if (world.isWater(next.below())) {
               out.add(new PathStep(MoveType.SWIM, pos, next, List.of(), null, 2.2 + hazardPenalty));
            } else {
               // Drop 1..3 blocks down (or into deeper water)
               boolean dropped = false;
               for (int drop = 1; drop <= 3; drop++) {
                  BlockPos dropPos = next.below(drop);
                  if (!isClearBody(world, dropPos, node)) {
                     break;
                  }
                  if (isSupported(world, dropPos, node) || world.isWater(dropPos)) {
                     double cost = 1.15 + drop * 0.35 + (world.hasHazardNearby(dropPos) ? 6.0 : 0.0);
                     out.add(new PathStep(MoveType.STEP_DOWN, pos, dropPos, List.of(), null, cost));
                     dropped = true;
                     break;
                  }
               }

               // Bridge across pit/lava if drop didn't find safe footing within 3 blocks (or over lava)
               if (!dropped && node.blocksRemaining > 0 && !isBlacklistPos(context, next.below(), currentTick)) {
                  BlockPos bridgeBlock = next.below();
                  if ((world.state(bridgeBlock).isAir() || world.isWater(bridgeBlock) || world.isLava(bridgeBlock))
                     && (world.hasSolidNeighborForBridge(bridgeBlock) || isSolidIncludingPlaced(world, pos.below(), node))) {
                     out.add(new PathStep(MoveType.BRIDGE, pos, next, List.of(), bridgeBlock, 4.8));
                  }
               }
            }
         }

         // Step up +1
         BlockPos up = next.above();
         if (isPassable(world, pos.above(2), node) && isClearBody(world, up, node) && isSupported(world, up, node)) {
            out.add(new PathStep(MoveType.STEP_UP, pos, up, List.of(), null, 1.45 + hazardPenalty));
         }

         // Mine through 1-2 blocks horizontally (flat)
         if (allowMining && isSupported(world, next, node)) {
            tryAddMineMove(world, pos, next, false, inv, context, currentTick, node, out);
         }

         // Mine through step-up (+1)
         if (allowMining && isSupported(world, up, node)) {
            tryAddMineMove(world, pos, up, true, inv, context, currentTick, node, out);
         }
      }

      // 2. Diagonal walks (flat only, strict corner clearance, no hazards)
      for (int dx : new int[]{-1, 1}) {
         for (int dz : new int[]{-1, 1}) {
            BlockPos diag = pos.offset(dx, 0, dz);
            BlockPos sideA = pos.offset(dx, 0, 0);
            BlockPos sideB = pos.offset(0, 0, dz);
            if (!world.isLoaded(diag)) {
               continue;
            }
            if (isClearBody(world, diag, node)
               && isSupported(world, diag, node)
               && isClearBody(world, sideA, node)
               && isClearBody(world, sideB, node)
               && !world.hasHazardNearby(diag)
               && !world.isHazardous(sideA.below())
               && !world.isHazardous(sideB.below())) {
               out.add(new PathStep(MoveType.WALK, pos, diag, List.of(), null, 1.414));
            }
         }
      }

      // 3. Parkour jumps across 1..3 block gaps (including lava lakes and pits!)
      if (!inWater && isSolidIncludingPlaced(world, pos.below(), node) && isPassable(world, pos.above(2), node)) {
         for (Direction dir : Direction.Plane.HORIZONTAL) {
            tryAddParkourJumps(world, pos, dir, node, out);
         }
      }

      // 4. Pillar up (+1)
      if (allowMining && node.blocksRemaining > 0 && isSolidIncludingPlaced(world, pos.below(), node)) {
         BlockPos headAfterJump = pos.above(2);
         if (isPassable(world, pos.above(), node)
            && isPassable(world, headAfterJump, node)
            && !isBlacklistPos(context, pos, currentTick)) {
            out.add(new PathStep(MoveType.PILLAR_UP, pos, pos.above(), List.of(), pos, 5.5));
         }
      }

      // 5. Climb ladders/vines, climb waterfalls, or swim up/down
      if (onClimbable || inWater) {
         BlockPos up = pos.above();
         if (isPassable(world, up, node) && isPassable(world, up.above(), node)) {
            boolean waterfallUp = !onClimbable && inWater && world.isWater(up);
            MoveType type = onClimbable ? MoveType.CLIMB : MoveType.SWIM;
            out.add(new PathStep(type, pos, up, List.of(), null, waterfallUp ? 2.1 : 1.9));
         }
      }
      if (onClimbable || inWater) {
         BlockPos down = pos.below();
         if (isPassable(world, down, node) && (world.isClimbable(down) || isSupported(world, down, node) || inWater && world.isWater(down))) {
            MoveType type = onClimbable && !inWater ? MoveType.CLIMB : MoveType.SWIM;
            out.add(new PathStep(type, pos, down, List.of(), null, 1.65));
         }
      }
   }

   private static void tryAddParkourJumps(
      WorldQueryCache world, BlockPos pos, Direction dir, SearchNode node, List<PathStep> out
   ) {
      // Only consider parkour if the immediate adjacent block isn't already a simple flat walk
      BlockPos adj = pos.relative(dir);
      boolean adjacentFlatWalkable = isClearBody(world, adj, node) && isSupported(world, adj, node);
      if (adjacentFlatWalkable) {
         return;
      }

      for (int gap = 1; gap <= MAX_PARKOUR_GAP; gap++) {
         int dist = gap + 1;
         BlockPos flatLanding = pos.relative(dir, dist);
         if (!world.isLoaded(flatLanding)) {
            break;
         }

         // Verify jump corridor overhead clearance across all intermediate columns
         boolean corridorClear = true;
         boolean gapIsLava = false;
         for (int step = 1; step <= gap; step++) {
            BlockPos col = pos.relative(dir, step);
            if (!isPassable(world, col, node) || !isPassable(world, col.above(), node) || !isPassable(world, col.above(2), node)) {
               corridorClear = false;
               break;
            }
            if (world.isLava(col.below()) || world.isLava(col.below(2))) {
               gapIsLava = true;
            }
         }
         if (!corridorClear) {
            break;
         }

         double lavaPenalty = gapIsLava ? 1.8 : 0.0;

         // Flat landing
         if (isClearBody(world, flatLanding, node) && isPassable(world, flatLanding.above(2), node) && isSupported(world, flatLanding, node)) {
            double cost = 1.6 + gap * 0.85 + lavaPenalty;
            out.add(new PathStep(MoveType.PARKOUR_JUMP, pos, flatLanding, List.of(), null, cost));
         }

         // Step-up (+1) parkour landing (safe up to 2-block gap)
         if (gap <= 2) {
            BlockPos upLanding = flatLanding.above();
            if (isClearBody(world, upLanding, node) && isSupported(world, upLanding, node)) {
               double cost = 2.1 + gap * 0.95 + lavaPenalty;
               out.add(new PathStep(MoveType.PARKOUR_JUMP, pos, upLanding, List.of(), null, cost));
            }
         }

         // Drop (-1) parkour landing
         BlockPos downLanding = flatLanding.below();
         if (isClearBody(world, downLanding, node) && isPassable(world, flatLanding.above(), node) && isSupported(world, downLanding, node)) {
            double cost = 1.8 + gap * 0.8 + lavaPenalty;
            out.add(new PathStep(MoveType.PARKOUR_JUMP, pos, downLanding, List.of(), null, cost));
         }
      }
   }

   private static void tryAddMineMove(
      WorldQueryCache world,
      BlockPos from,
      BlockPos to,
      boolean stepUp,
      GirlInventoryManager inv,
      GirlAiContext context,
      long currentTick,
      SearchNode node,
      List<PathStep> out
   ) {
      List<BlockPos> toBreak = new ArrayList<>(3);
      if (stepUp && !isPassable(world, from.above(2), node)) {
         if (!canBreak(world, from.above(2), context, currentTick)) {
            return;
         }
         toBreak.add(from.above(2));
      }
      if (!isPassable(world, to, node)) {
         if (!canBreak(world, to, context, currentTick)) {
            return;
         }
         toBreak.add(to);
      }
      if (!isPassable(world, to.above(), node)) {
         if (!canBreak(world, to.above(), context, currentTick)) {
            return;
         }
         toBreak.add(to.above());
      }

      if (toBreak.isEmpty()) {
         return;
      }

      double totalBreakCost = 6.5;
      for (BlockPos bp : toBreak) {
         int ticks = world.estimateBreakTicks(bp, inv);
         var st = world.state(bp);
         boolean hasRightTool = !st.requiresCorrectToolForDrops()
            || (inv != null && com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation.isCorrectToolFor(inv.bestToolFor(st), st));
         totalBreakCost += (hasRightTool ? 2.5 : 28.0) + ticks * 0.35;
      }
      out.add(new PathStep(MoveType.MINE_THROUGH, from, to, List.copyOf(toBreak), null, totalBreakCost));
   }

   private static boolean canBreak(WorldQueryCache world, BlockPos pos, GirlAiContext context, long currentTick) {
      return !isBlacklistPos(context, pos, currentTick) && world.canBreakSafely(pos);
   }

   private static boolean isBlacklistPos(GirlAiContext context, BlockPos pos, long currentTick) {
      return context != null && context.isBlockBlacklisted(pos, currentTick);
   }

   private static boolean isClearBody(WorldQueryCache world, BlockPos feetPos, SearchNode node) {
      return isPassable(world, feetPos, node) && isPassable(world, feetPos.above(), node);
   }

   private static boolean isPassable(WorldQueryCache world, BlockPos pos, SearchNode node) {
      // Check recent simulated edits in parent chain (last 10 steps)
      SearchNode cur = node;
      for (int depth = 0; cur != null && depth < 10; depth++, cur = cur.parent) {
         PathStep s = cur.incomingStep;
         if (s == null) {
            continue;
         }
         if (s.placeTarget() != null && s.placeTarget().equals(pos)) {
            return false;
         }
         if (s.breakTargets() != null && s.breakTargets().contains(pos)) {
            return true;
         }
      }
      return world.isPassable(pos);
   }

   private static boolean isSupported(WorldQueryCache world, BlockPos feetPos, SearchNode node) {
      if (isSolidIncludingPlaced(world, feetPos.below(), node)) {
         return true;
      }
      return world.isClimbable(feetPos) || world.isClimbable(feetPos.below());
   }

   private static boolean isSolidIncludingPlaced(WorldQueryCache world, BlockPos supportPos, SearchNode node) {
      SearchNode cur = node;
      for (int depth = 0; cur != null && depth < 10; depth++, cur = cur.parent) {
         PathStep s = cur.incomingStep;
         if (s == null) {
            continue;
         }
         if (s.placeTarget() != null && s.placeTarget().equals(supportPos)) {
            return true;
         }
         if (s.breakTargets() != null && s.breakTargets().contains(supportPos)) {
            return false;
         }
      }
      return world.isSolidSupport(supportPos);
   }

   private static double directionChangePenalty(PathStep prev, PathStep next) {
      if (prev == null || next == null || prev.type() != MoveType.WALK || next.type() != MoveType.WALK) {
         return 0.0;
      }
      double pdx = prev.to().getX() - prev.from().getX();
      double pdz = prev.to().getZ() - prev.from().getZ();
      double ndx = next.to().getX() - next.from().getX();
      double ndz = next.to().getZ() - next.from().getZ();
      double pl = Math.sqrt(pdx * pdx + pdz * pdz);
      double nl = Math.sqrt(ndx * ndx + ndz * ndz);
      if (pl < 1e-4 || nl < 1e-4) {
         return 0.0;
      }
      double dot = (pdx * ndx + pdz * ndz) / (pl * nl);
      if (dot > 0.96) {
         return 0.0;
      }
      if (dot > 0.65) {
         return 0.14; // mild bias against unnecessary 45-degree weaving
      }
      return 0.36; // strong bias against 90-degree staircase zig-zags
   }

   private static double heuristic(BlockPos from, BlockPos to) {
      double dx = Math.abs(from.getX() - to.getX());
      double dy = Math.abs(from.getY() - to.getY());
      double dz = Math.abs(from.getZ() - to.getZ());
      return Math.sqrt(dx * dx + dz * dz) + dy * 1.35;
   }

   private static List<PathStep> reconstruct(SearchNode end) {
      List<PathStep> steps = new ArrayList<>();
      SearchNode cur = end;
      while (cur != null && cur.incomingStep != null) {
         steps.add(cur.incomingStep);
         cur = cur.parent;
      }
      Collections.reverse(steps);
      return steps;
   }

   private static final class SearchNode {
      final BlockPos pos;
      SearchNode parent;
      PathStep incomingStep;
      double g;
      double f;
      int blocksRemaining;
      boolean closed;

      SearchNode(BlockPos pos, SearchNode parent, PathStep incomingStep, double g, double f, int blocksRemaining) {
         this.pos = pos;
         this.parent = parent;
         this.incomingStep = incomingStep;
         this.g = g;
         this.f = f;
         this.blocksRemaining = blocksRemaining;
      }
   }
}
