package com.nxrtweetg.sexmod.girls.ai.visor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Classification primitives and lightweight observations produced by {@link GirlVisor}.
 */
public final class TerrainFeature {
   public enum EnvironmentKind {
      OPEN_PLAINS,
      FOREST,
      HILLS,
      MOUNTAIN_PEAK,
      CAVE_INTERIOR,
      CAVE_MOUTH,
      RIVER_SHORE,
      VILLAGE,
      OUTPOST,
      RUIN
   }

   public record VisibleEntity(
      LivingEntity entity,
      boolean hostile,
      boolean villager,
      boolean master,
      double distanceSqr,
      boolean clearLineOfSight
   ) {
   }

   public record LandmarkSpot(
      BlockPos pos,
      EnvironmentKind kind,
      Vec3 lookPoint,
      String label
   ) {
   }

   private TerrainFeature() {
   }
}
