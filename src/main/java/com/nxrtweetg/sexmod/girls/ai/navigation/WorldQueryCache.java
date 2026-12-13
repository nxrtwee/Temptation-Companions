package com.nxrtweetg.sexmod.girls.ai.navigation;

import com.nxrtweetg.sexmod.girls.ai.inventory.BlockValuePolicy;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Cached terrain & hazard lookup used during A* expansion to keep per-tick CPU overhead minimal.
 */
public final class WorldQueryCache {
   private final Level level;
   private final Map<Long, BlockState> cache = new HashMap<>(1024);

   public WorldQueryCache(Level level) {
      this.level = level;
   }

   public BlockState state(BlockPos pos) {
      long key = pos.asLong();
      BlockState cached = this.cache.get(key);
      if (cached != null) {
         return cached;
      }
      BlockState state = this.level.getBlockState(pos);
      this.cache.put(key, state);
      return state;
   }

   public boolean isLoaded(BlockPos pos) {
      return this.level.isLoaded(pos);
   }

   public boolean isPassable(BlockPos pos) {
      BlockState state = this.state(pos);
      if (state.isAir()) {
         return true;
      }
      if (this.isHazardous(pos)) {
         return false;
      }
      if (!state.getFluidState().isEmpty()) {
         return state.getFluidState().is(FluidTags.WATER);
      }
      if (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock || state.is(BlockTags.CLIMBABLE)) {
         return true;
      }
      VoxelShape shape = state.getCollisionShape(this.level, pos);
      return shape.isEmpty();
   }

   public boolean isSolidSupport(BlockPos pos) {
      BlockState state = this.state(pos);
      if (state.isAir() || !state.getFluidState().isEmpty() || this.isHazardous(pos)) {
         return false;
      }
      if (state.getBlock() instanceof TrapDoorBlock) {
         return true;
      }
      VoxelShape shape = state.getCollisionShape(this.level, pos);
      if (shape.isEmpty()) {
         return false;
      }
      double maxY = shape.max(Direction.Axis.Y);
      // Avoid standing on tall fences/walls (> 1.05 height) as normal flat ground
      return maxY >= 0.45 && maxY <= 1.05;
   }

   public boolean isWater(BlockPos pos) {
      return this.state(pos).getFluidState().is(FluidTags.WATER);
   }

   public boolean isLava(BlockPos pos) {
      return this.state(pos).getFluidState().is(FluidTags.LAVA);
   }

   public boolean isClimbable(BlockPos pos) {
      return this.state(pos).is(BlockTags.CLIMBABLE);
   }

   public boolean isHazardous(BlockPos pos) {
      BlockState state = this.state(pos);
      if (state.getFluidState().is(FluidTags.LAVA)) {
         return true;
      }
      return state.is(Blocks.FIRE)
         || state.is(Blocks.SOUL_FIRE)
         || state.is(Blocks.MAGMA_BLOCK)
         || state.is(Blocks.CACTUS)
         || state.is(Blocks.SWEET_BERRY_BUSH)
         || state.is(Blocks.WITHER_ROSE)
         || state.is(Blocks.CAMPFIRE)
         || state.is(Blocks.SOUL_CAMPFIRE)
         || state.is(Blocks.POWDER_SNOW);
   }

   public boolean hasHazardNearby(BlockPos feetPos) {
      if (this.isHazardous(feetPos) || this.isHazardous(feetPos.above()) || this.isHazardous(feetPos.below())) {
         return true;
      }
      for (Direction dir : Direction.Plane.HORIZONTAL) {
         if (this.isLava(feetPos.relative(dir)) || this.isLava(feetPos.below().relative(dir))) {
            return true;
         }
      }
      return false;
   }

   public boolean canBreakSafely(BlockPos pos) {
      BlockState state = this.state(pos);
      if (state.isAir() || !state.getFluidState().isEmpty()) {
         return false;
      }
      if (BlockValuePolicy.isProtectedFromMining(state)) {
         return false;
      }
      float speed = state.getDestroySpeed(this.level, pos);
      if (speed < 0.0F || speed > 25.0F) {
         return false;
      }
      // Never mine directly adjacent to lava or water pockets above
      if (this.isLava(pos.above()) || this.isWater(pos.above())) {
         return false;
      }
      for (Direction dir : Direction.Plane.HORIZONTAL) {
         if (this.isLava(pos.relative(dir))) {
            return false;
         }
      }
      return true;
   }

   public int estimateBreakTicks(BlockPos pos, GirlInventoryManager inv) {
      BlockState state = this.state(pos);
      float hardness = state.getDestroySpeed(this.level, pos);
      if (hardness <= 0.0F) {
         return 1;
      }
      ItemStack tool = inv != null ? inv.bestToolFor(state) : ItemStack.EMPTY;
      float speed = ItemValuation.miningSpeedFor(tool, state);
      boolean canHarvest = ItemValuation.isCorrectToolFor(tool, state);
      float factor = canHarvest ? 30.0F : 100.0F;
      float progressPerTick = speed / hardness / factor;
      if (progressPerTick <= 0.001F) {
         return 350;
      }
      return Math.max(2, Math.min(350, (int)Math.ceil(1.0F / progressPerTick)));
   }

   public boolean hasSolidNeighborForBridge(BlockPos targetBlock) {
      for (Direction dir : Direction.values()) {
         BlockState neighbor = this.state(targetBlock.relative(dir));
         if (!neighbor.isAir() && neighbor.getFluidState().isEmpty() && !this.isHazardous(targetBlock.relative(dir))) {
            return true;
         }
      }
      return false;
   }
}
