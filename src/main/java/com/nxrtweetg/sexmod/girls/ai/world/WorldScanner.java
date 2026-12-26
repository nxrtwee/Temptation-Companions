package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.inventory.BlockValuePolicy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.TrappedChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Fast chunk-aware scanner for nearby furnaces, chests/barrels, crafting tables,
 * natural cheap terrain blocks, and safe placement spots.
 */
public final class WorldScanner {
   private WorldScanner() {
   }

   public static List<BlockEntity> nearbyBlockEntities(ServerLevel level, BlockPos center, int radius) {
      int minChunkX = (center.getX() - radius) >> 4;
      int maxChunkX = (center.getX() + radius) >> 4;
      int minChunkZ = (center.getZ() - radius) >> 4;
      int maxChunkZ = (center.getZ() + radius) >> 4;
      double maxDistSq = (double)radius * radius;

      List<BlockEntity> found = new ArrayList<>();
      for (int cx = minChunkX; cx <= maxChunkX; cx++) {
         for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
            if (!level.hasChunk(cx, cz)) {
               continue;
            }
            LevelChunk chunk = level.getChunk(cx, cz);
            for (BlockEntity be : chunk.getBlockEntities().values()) {
               if (!be.isRemoved() && be.getBlockPos().distSqr(center) <= maxDistSq) {
                  found.add(be);
               }
            }
         }
      }
      found.sort(Comparator.comparingDouble(be -> be.getBlockPos().distSqr(center)));
      return found;
   }

   public static AbstractFurnaceBlockEntity findNearestFurnace(ServerLevel level, BlockPos center, int radius, GirlAiContext context) {
      long time = level.getGameTime();
      for (BlockEntity be : nearbyBlockEntities(level, center, radius)) {
         if (be instanceof AbstractFurnaceBlockEntity furnace && !context.isBlockBlacklisted(be.getBlockPos(), time)) {
            return furnace;
         }
      }
      return null;
   }

   public static BlockEntity findNearestStorageContainer(ServerLevel level, BlockPos center, int radius, GirlAiContext context) {
      long time = level.getGameTime();
      for (BlockEntity be : nearbyBlockEntities(level, center, radius)) {
         if (context.isBlockBlacklisted(be.getBlockPos(), time)) {
            continue;
         }
         if ((be instanceof ChestBlockEntity && !(be instanceof TrappedChestBlockEntity)) || be instanceof BarrelBlockEntity) {
            if (be instanceof Container container && hasRoomInContainer(container)) {
               return be;
            }
         }
      }
      return null;
   }

   /** Finds the nearest non-trapped chest/barrel with available space inside the given home territory. */
   public static BlockEntity findNearestStorageInHome(
      ServerLevel level, com.nxrtweetg.sexmod.home.GirlHomeRegion home, BlockPos center, GirlAiContext context
   ) {
      if (home == null) {
         return null;
      }
      long time = level.getGameTime();
      int minChunkX = home.minX() >> 4;
      int maxChunkX = home.maxX() >> 4;
      int minChunkZ = home.minZ() >> 4;
      int maxChunkZ = home.maxZ() >> 4;
      BlockEntity best = null;
      double bestDist = Double.MAX_VALUE;

      for (int cx = minChunkX; cx <= maxChunkX; cx++) {
         for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
            if (!level.hasChunk(cx, cz)) {
               continue;
            }
            LevelChunk chunk = level.getChunk(cx, cz);
            for (BlockEntity be : chunk.getBlockEntities().values()) {
               if (be.isRemoved() || !home.contains(be.getBlockPos()) || context.isBlockBlacklisted(be.getBlockPos(), time)) {
                  continue;
               }
               if ((be instanceof ChestBlockEntity && !(be instanceof TrappedChestBlockEntity)) || be instanceof BarrelBlockEntity) {
                  if (be instanceof Container container && hasRoomInContainer(container)) {
                     double d = be.getBlockPos().distSqr(center);
                     if (d < bestDist) {
                        bestDist = d;
                        best = be;
                     }
                  }
               }
            }
         }
      }
      return best;
   }

   private static boolean hasRoomInContainer(Container container) {
      for (int i = 0; i < container.getContainerSize(); i++) {
         net.minecraft.world.item.ItemStack s = container.getItem(i);
         if (s.isEmpty() || s.getCount() < Math.min(s.getMaxStackSize(), container.getMaxStackSize())) {
            return true;
         }
      }
      return false;
   }

   public static BlockPos findNearestCraftingTable(ServerLevel level, BlockPos center, int radius) {
      BlockPos best = null;
      double bestDist = Double.MAX_VALUE;
      for (int dx = -radius; dx <= radius; dx++) {
         for (int dy = -4; dy <= 4; dy++) {
            for (int dz = -radius; dz <= radius; dz++) {
               BlockPos pos = center.offset(dx, dy, dz);
               if (level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) {
                  double d = pos.distSqr(center);
                  if (d < bestDist) {
                     bestDist = d;
                     best = pos.immutable();
                  }
               }
            }
         }
      }
      return best;
   }

   public static BlockPos findNearestCheapGatherBlock(
      ServerLevel level, GirlEntity girl, GirlAiContext context, int radius, Player master
   ) {
      BlockPos origin = girl.blockPosition();
      long time = level.getGameTime();
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;

      for (int r = 1; r <= radius; r++) {
         for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
               if (Math.abs(dx) != r && Math.abs(dz) != r) {
                  continue;
               }
               for (int dy = 3; dy >= -2; dy--) {
                  BlockPos candidate = origin.offset(dx, dy, dz);
                  if (context.isBlockBlacklisted(candidate, time)) {
                     continue;
                  }
                  if (master != null && candidate.distSqr(master.blockPosition()) > 28.0 * 28.0) {
                     continue;
                  }
                  // Never dig directly under the companion or the player
                  if (candidate.equals(origin.below()) || (master != null && candidate.equals(master.blockPosition().below()))) {
                     continue;
                  }
                  BlockState state = level.getBlockState(candidate);
                  if (!BlockValuePolicy.isSafeNaturalGatherTarget(state)) {
                     continue;
                  }
                  if (girl.aiBrain().inventory().hasNonDirtCheapBuildingBlocks() && BlockValuePolicy.isDirtVariantState(state)) {
                     continue;
                  }
                  if (state.requiresCorrectToolForDrops()
                     && !com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation.isCorrectToolFor(girl.aiBrain().inventory().bestToolFor(state), state)) {
                     continue;
                  }
                  if (!isExposedAndSafeToMine(level, candidate)) {
                     continue;
                  }
                  BlockState aboveState = level.getBlockState(candidate.above());
                  boolean topSurfaceExposed = aboveState.isAir() || aboveState.canBeReplaced();
                  // Strongly prefer surface turf (grass_block / top dirt) over buried dirt beneath grass!
                  boolean hasDirectLos = hasBlockLineOfSight(level, girl, candidate);
                  if (!topSurfaceExposed && !hasDirectLos) {
                     continue;
                  }
                  double hardness = Math.max(0.2, state.getDestroySpeed(level, candidate));
                  double score = candidate.distSqr(origin)
                     + hardness * 3.0
                     + (topSurfaceExposed ? -6.0 : 14.0)
                     + (hasDirectLos ? -3.0 : 4.0);
                  if (score < bestScore) {
                     bestScore = score;
                     best = candidate.immutable();
                  }
               }
            }
         }
         if (best != null && r >= 5) {
            break;
         }
      }

      return best;
   }

   /**
    * Verifies the companion has an unobstructed raycast to the block or one of its exposed faces
    * so she can never break buried blocks through walls or turf.
    */
   public static boolean hasBlockLineOfSight(Level level, LivingEntity observer, BlockPos target) {
      if (observer.distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5) <= 2.25) {
         return true;
      }
      Vec3 eye = observer.getEyePosition();
      Vec3 center = Vec3.atCenterOf(target);
      if (isRayClearToTarget(level, observer, eye, center, target)) {
         return true;
      }
      for (Direction dir : Direction.values()) {
         BlockPos adj = target.relative(dir);
         BlockState adjState = level.getBlockState(adj);
         if (!adjState.isAir() && !adjState.canBeReplaced()) {
            continue;
         }
         Vec3 facePoint = center.add(dir.getStepX() * 0.48, dir.getStepY() * 0.48, dir.getStepZ() * 0.48);
         if (isRayClearToTarget(level, observer, eye, facePoint, target)) {
            return true;
         }
      }
      return false;
   }

   private static boolean isRayClearToTarget(
      Level level, LivingEntity observer, Vec3 from, Vec3 to, BlockPos target
   ) {
      BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, observer));
      return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target);
   }

   private static boolean isExposedAndSafeToMine(ServerLevel level, BlockPos pos) {
      boolean hasOpenFace = false;
      for (Direction dir : Direction.values()) {
         BlockPos adj = pos.relative(dir);
         BlockState s = level.getBlockState(adj);
         if (s.getFluidState().is(FluidTags.LAVA) || (dir == Direction.UP && s.getFluidState().is(FluidTags.WATER))) {
            return false;
         }
         if (BlockValuePolicy.classifyState(s) == BlockValuePolicy.BlockTier.PROTECTED_STATION) {
            return false;
         }
         if ((s.isAir() || s.canBeReplaced()) && dir != Direction.DOWN) {
            hasOpenFace = true;
         }
      }
      return hasOpenFace;
   }

   public static BlockPos findSafeStationPlacePos(ServerLevel level, BlockPos near) {
      for (int r = 1; r <= 4; r++) {
         for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
               for (int dy = -1; dy <= 1; dy++) {
                  BlockPos pos = near.offset(dx, dy, dz);
                  BlockState at = level.getBlockState(pos);
                  BlockState below = level.getBlockState(pos.below());
                  BlockState above = level.getBlockState(pos.above());
                  if ((at.isAir() || at.canBeReplaced())
                     && at.getFluidState().isEmpty()
                     && above.isAir()
                     && !below.isAir()
                     && below.getFluidState().isEmpty()
                     && !below.getCollisionShape(level, pos.below()).isEmpty()
                     && !pos.equals(near)) {
                     return pos.immutable();
                  }
               }
            }
         }
      }
      return null;
   }
}
