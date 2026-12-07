package com.nxrtweetg.sexmod.girls.ai.movement;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.navigation.MoveType;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathStep;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Minecraft-style jumping policy (standard sprint-jump boost, no shooter velocity hacking).
 *
 * <p>Companions walk normally on short paths and only jump when it makes sense:
 * <ol>
 *   <li>Edge jump: standing at a block edge before a safe 1-3 block drop (verified zero fall damage).</li>
 *   <li>Distance sprint-hop: covering a long open stretch (&gt; 18 blocks) with clear headroom and safe landing.</li>
 * </ol>
 */
public final class BunnyHopPolicy {
   private static final double LONG_DISTANCE_HOP_THRESHOLD_SQR = 18.0 * 18.0;
   private static final int MAX_SAFE_DROP_BLOCKS = 3;

   private int groundCooldownTicks;

   public boolean shouldBunnyHop(
      GirlEntity girl,
      List<PathStep> steps,
      int currentIndex,
      double remainingTotalDistSqr,
      boolean allowDistanceSprintHop
   ) {
      // Open-ground bunny-hopping and blind step-down edge jumps are disabled:
      // obstacle clearing uses explicit MoveType.PARKOUR_JUMP and MoveType.STEP_UP steps in RouteExecutor.
      return false;
   }

   public void executeBunnyHop(GirlEntity girl, Vec3 targetCenter, boolean isEdgeJump) {
      // No-op: obstacle jumps run through RouteExecutor.PARKOUR_JUMP / STEP_UP.
   }

   public static boolean isHeadroomClear(Level level, BlockPos feet) {
      BlockState head2 = level.getBlockState(feet.above(2));
      return head2.getCollisionShape(level, feet.above(2)).isEmpty() && head2.getFluidState().isEmpty();
   }

   private static boolean isSafeFallLanding(Level level, int takeoffY, BlockPos landingFeet) {
      for (int drop = 0; drop <= MAX_SAFE_DROP_BLOCKS; drop++) {
         BlockPos check = landingFeet.below(drop);
         BlockState at = level.getBlockState(check);
         if (at.getFluidState().is(FluidTags.LAVA)) {
            return false;
         }
         if (at.getFluidState().is(FluidTags.WATER)) {
            BlockState deeper = level.getBlockState(check.below());
            return deeper.getFluidState().is(FluidTags.WATER);
         }
         BlockState floor = level.getBlockState(check.below());
         if (floor.getFluidState().is(FluidTags.LAVA)) {
            return false;
         }
         if (!floor.getCollisionShape(level, check.below()).isEmpty()) {
            int totalFall = takeoffY - check.getY();
            return totalFall <= MAX_SAFE_DROP_BLOCKS;
         }
      }
      return false;
   }

   private static double horizDistSqr(Vec3 a, Vec3 b) {
      double dx = a.x - b.x;
      double dz = a.z - b.z;
      return dx * dx + dz * dz;
   }
}
