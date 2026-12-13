package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.BlockValuePolicy;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.movement.BlockActionExecutor;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/**
 * Gathers cheap building blocks (dirt, stone, cobbled deepslate, logs, etc.) when the companion
 * needs blocks for bridging/pillaring and refuses to spend valuable blocks.
 */
public final class GatherCheapBlocksTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private BlockPos targetBlock;
   private int gatheredCount;
   private int goalAmount;
   private int targetInventoryTotal;
   private int repathCooldown;
   private int taskTicks;
   private int pickupWaitTicks;

   public GatherCheapBlocksTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "gather_cheap_blocks";
   }

   @Override
   public int priority() {
      return 35;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.context.gatherCooldownTicks() > 0 || !this.inventory.hasEmptyOrNearlyEmptySpace()) {
         return false;
      }
      long time = level.getGameTime();
      int requested = this.context.pendingCheapBlocksNeeded(time);
      int cheapHave = this.inventory.countCheapBuildingBlocks();
      if (requested <= 0 || cheapHave >= requested) {
         return false;
      }
      Player master = this.girl.master();
      if (master != null && this.girl.distanceToSqr(master) > 25.0 * 25.0) {
         return false;
      }
      this.targetBlock = WorldScanner.findNearestCheapGatherBlock(level, this.girl, this.context, 14, master);
      return this.targetBlock != null;
   }

   @Override
   public boolean canContinue() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      Player master = this.girl.master();
      if (master != null && this.girl.distanceToSqr(master) > 28.0 * 28.0) {
         return false;
      }
      long time = level.getGameTime();
      int requested = this.context.pendingCheapBlocksNeeded(time);
      int cheapHave = this.inventory.countCheapBuildingBlocks();
      if (this.pickupWaitTicks <= 0 && (requested <= 0 || cheapHave >= this.targetInventoryTotal)) {
         return false;
      }
      if (this.inventory.hasNonDirtCheapBuildingBlocks()
         && requested <= cheapHave
         && this.targetBlock != null
         && BlockValuePolicy.isDirtVariantState(level.getBlockState(this.targetBlock))) {
         return false;
      }
      return this.taskTicks < 360
         && (this.gatheredCount < this.goalAmount || this.pickupWaitTicks > 0)
         && this.inventory.freeSlots() > 0;
   }

   @Override
   public void start() {
      this.gatheredCount = 0;
      this.taskTicks = 0;
      this.repathCooldown = 0;
      this.pickupWaitTicks = 0;
      long time = this.girl.level().getGameTime();
      int requested = this.context.pendingCheapBlocksNeeded(time);
      int cheapHave = this.inventory.countCheapBuildingBlocks();
      this.targetInventoryTotal = Math.max(10, Math.min(16, requested));
      this.goalAmount = Math.max(1, this.targetInventoryTotal - cheapHave);
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return;
      }
      this.taskTicks++;

      if (this.pickupWaitTicks > 0) {
         this.pickupWaitTicks--;
         this.inventory.pickupNearbyDrops(level);
         if (this.inventory.countCheapBuildingBlocks() >= this.targetInventoryTotal) {
            this.context.clearCheapBlockRequest();
         }
         return;
      }

      if (this.targetBlock == null || !BlockValuePolicy.isSafeNaturalGatherTarget(level.getBlockState(this.targetBlock))) {
         this.targetBlock = WorldScanner.findNearestCheapGatherBlock(level, this.girl, this.context, 14, this.girl.master());
         this.routeExecutor.clearRoute();
         if (this.targetBlock == null) {
            this.gatheredCount = this.goalAmount;
            this.context.setGatherCooldownTicks(120);
            return;
         }
      }

      double distSqr = this.girl.distanceToSqr(this.targetBlock.getX() + 0.5, this.targetBlock.getY() + 0.5, this.targetBlock.getZ() + 0.5);
      boolean hasLos = WorldScanner.hasBlockLineOfSight(level, this.girl, this.targetBlock);
      if (distSqr <= 6.8 && hasLos) {
         if (this.routeExecutor.hasActiveRoute()) {
            this.routeExecutor.clearRoute();
         }
         ((com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl)this.girl.getMoveControl()).stopMovement();
         BlockActionExecutor.BreakResult res = this.routeExecutor.blockExecutor().tickBreakBlock(
            level, this.girl, this.inventory, this.context, this.targetBlock
         );
         if (res == BlockActionExecutor.BreakResult.BROKEN) {
            this.gatheredCount++;
            this.targetBlock = null;
            this.pickupWaitTicks = 12;
         } else if (res == BlockActionExecutor.BreakResult.ABORTED) {
            this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 240);
            this.targetBlock = null;
         }
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 14;
         PathResult path = SmartPathfinder.findPath(
            level,
            this.girl.blockPosition(),
            this.targetBlock,
            2,
            this.inventory,
            this.context,
            level.getGameTime(),
            1600,
            false
         );
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         } else {
            this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 240);
            this.targetBlock = null;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status status = this.routeExecutor.tick(level, 1.0);
         if (status == RouteExecutor.Status.STUCK_REPATH) {
            this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 200);
            this.targetBlock = null;
         }
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
      this.targetBlock = null;
      if (this.girl.level() instanceof ServerLevel level) {
         long time = level.getGameTime();
         int requested = this.context.pendingCheapBlocksNeeded(time);
         if (requested <= 0 || this.inventory.countCheapBuildingBlocks() >= Math.max(10, requested)) {
            this.context.clearCheapBlockRequest();
            this.context.setGatherCooldownTicks(80);
         }
      }
   }
}
