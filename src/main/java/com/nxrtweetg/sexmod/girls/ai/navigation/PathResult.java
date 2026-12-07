package com.nxrtweetg.sexmod.girls.ai.navigation;

import java.util.List;

/**
 * Output of a pathfinding query, including whether cheap building blocks must be gathered first.
 */
public record PathResult(
   List<PathStep> steps,
   boolean reachedGoal,
   boolean needsCheapBlocks,
   int estimatedBlocksNeeded,
   int nodesVisited
) {
   public static final PathResult EMPTY = new PathResult(List.of(), false, false, 0, 0);

   public boolean hasSteps() {
      return this.steps != null && !this.steps.isEmpty();
   }
}
