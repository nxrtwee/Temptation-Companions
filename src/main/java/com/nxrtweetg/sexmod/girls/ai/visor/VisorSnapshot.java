package com.nxrtweetg.sexmod.girls.ai.visor;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Immutable spatial perception snapshot produced by {@link GirlVisor}.
 * Captures biome, nearby structures confirmed visually, terrain elevation/cliffs/caves,
 * safe downhill descent candidates, line-of-sight to master, and visible entities.
 */
public record VisorSnapshot(
   long gameTime,
   String biomeId,
   String structureId,
   TerrainFeature.EnvironmentKind environmentKind,
   boolean highGround,
   boolean cliffEdge,
   boolean insideCave,
   boolean nearCaveMouth,
   int localSurroundingMinY,
   int localSurroundingMaxY,
   BlockPos nearestStructurePos,
   BlockPos safeDescentPos,
   Vec3 interestLookPoint,
   boolean masterLineOfSight,
   boolean obstacleBetweenMaster,
   List<TerrainFeature.VisibleEntity> visibleEntities,
   List<TerrainFeature.LandmarkSpot> landmarks
) {
   public static final VisorSnapshot EMPTY = new VisorSnapshot(
      0L,
      "minecraft:plains",
      "",
      TerrainFeature.EnvironmentKind.OPEN_PLAINS,
      false,
      false,
      false,
      false,
      64,
      64,
      null,
      null,
      null,
      false,
      false,
      List.of(),
      List.of()
   );

   public boolean hasHostilesInSight() {
      for (TerrainFeature.VisibleEntity e : this.visibleEntities) {
         if (e.hostile() && e.clearLineOfSight()) {
            return true;
         }
      }
      return false;
   }

   public boolean inSettledStructure() {
      return this.environmentKind == TerrainFeature.EnvironmentKind.VILLAGE
         || this.environmentKind == TerrainFeature.EnvironmentKind.OUTPOST
         || this.environmentKind == TerrainFeature.EnvironmentKind.RUIN;
   }
}
