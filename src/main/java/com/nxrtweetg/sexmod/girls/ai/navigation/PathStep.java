package com.nxrtweetg.sexmod.girls.ai.navigation;

import java.util.List;
import net.minecraft.core.BlockPos;

/**
 * A single atomic traversal step planned by {@link SmartPathfinder}.
 */
public record PathStep(
   MoveType type,
   BlockPos from,
   BlockPos to,
   List<BlockPos> breakTargets,
   BlockPos placeTarget,
   double cost
) {
   public boolean involvesBlockEdit() {
      return this.placeTarget != null || (this.breakTargets != null && !this.breakTargets.isEmpty());
   }
}
