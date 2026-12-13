package com.nxrtweetg.sexmod.girls.ai.test;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.movement.BlockActionExecutor;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

/**
 * High-priority task driven by {@code /sexmod test} commands so in-game obstacle, building,
 * gathering, and breaking tests use the exact real pathfinder and movement executors.
 */
public final class GirlTestDirectiveTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private int repathCooldown;
   private boolean waitingForGather;
   private int totalTicks;

   public GirlTestDirectiveTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "test_directive";
   }

   @Override
   public int priority() {
      return 80;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      long time = level.getGameTime();
      if (this.waitingForGather && this.context.pendingCheapBlocksNeeded(time) > 0 && this.inventory.countCheapBuildingBlocks() < 6) {
         return false;
      }
      this.waitingForGather = false;
      return this.context.testMoveGoal(time) != null || !this.context.testBreakQueue(time).isEmpty();
   }

   @Override
   public boolean canContinue() {
      return this.canStart();
   }

   @Override
   public void start() {
      this.repathCooldown = 0;
      this.totalTicks = 0;
      this.waitingForGather = false;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return;
      }
      long time = level.getGameTime();
      this.totalTicks++;

      var breakQueue = this.context.testBreakQueue(time);
      if (!breakQueue.isEmpty()) {
         BlockPos target = breakQueue.peek();
         if (level.getBlockState(target).isAir()) {
            breakQueue.poll();
            this.inventory.pickupNearbyDrops(level);
            if (breakQueue.isEmpty()) {
               this.report(level, "[Test] PASSED: All test blocks broken and drops spawned/collected in " + this.totalTicks + " ticks.");
               this.context.clearTestDirective();
            }
            return;
         }
         double distSqr = this.girl.distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
         if (distSqr > 12.0) {
            if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
               this.repathCooldown = 10;
               PathResult path = SmartPathfinder.findPath(level, this.girl.blockPosition(), target, 4, this.inventory, this.context, time, 1400, true);
               if (path.hasSteps()) {
                  this.routeExecutor.setRoute(path);
               }
            }
            if (this.routeExecutor.hasActiveRoute()) {
               this.routeExecutor.tick(level, 1.0, false);
            }
            return;
         }
         if (this.routeExecutor.hasActiveRoute()) {
            this.routeExecutor.clearRoute();
         }
         ((GirlMoveControl)this.girl.getMoveControl()).stopMovement();
         BlockActionExecutor.BreakResult res = this.routeExecutor.blockExecutor().tickBreakBlock(level, this.girl, this.inventory, this.context, target);
         if (res == BlockActionExecutor.BreakResult.BROKEN) {
            breakQueue.poll();
            this.report(level, "[Test] Broke block at " + target.toShortString() + " (" + breakQueue.size() + " left).");
            if (breakQueue.isEmpty()) {
               this.report(level, "[Test] PASSED: All test blocks broken in " + this.totalTicks + " ticks.");
               this.context.clearTestDirective();
            }
         }
         return;
      }

      BlockPos goal = this.context.testMoveGoal(time);
      if (goal == null) {
         return;
      }

      if (this.girl.blockPosition().distSqr(goal) <= this.context.testGoalToleranceSq()) {
         this.report(level, "[Test] PASSED: Reached goal " + goal.toShortString() + " in " + this.totalTicks + " ticks!");
         this.context.clearTestDirective();
         if (this.routeExecutor.hasActiveRoute()) {
            this.routeExecutor.clearRoute();
         }
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 14;
         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), goal, this.context.testGoalToleranceSq(), this.inventory, this.context, time, 3200, true
         );
         if (path.needsCheapBlocks()) {
            this.report(level, "[Test] No cheap building blocks (only valuables) — pausing to gather cheap blocks first!");
            this.context.requestCheapBlocks(path.estimatedBlocksNeeded() + 4, time);
            this.waitingForGather = true;
            if (this.routeExecutor.hasActiveRoute()) {
            this.routeExecutor.clearRoute();
         }
            return;
         }
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
            this.report(level, "[Test] Planned route: " + path.steps().size() + " steps (nodes=" + path.nodesVisited() + ", reached=" + path.reachedGoal() + ").");
         } else {
            this.report(level, "[Test] Path search found 0 steps toward " + goal.toShortString() + "; retrying...");
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status status = this.routeExecutor.tick(level, 1.12, true);
         if (status == RouteExecutor.Status.NEED_CHEAP_BLOCKS) {
            this.waitingForGather = true;
            this.report(level, "[Test] Ran out of cheap blocks — gathering more!");
         } else if (status == RouteExecutor.Status.STUCK_REPATH) {
            this.repathCooldown = 8;
         }
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
   }

   private void report(ServerLevel level, String message) {
      if (this.context.testReporterId() == null) {
         return;
      }
      Player player = level.getPlayerByUUID(this.context.testReporterId());
      if (player != null) {
         player.displayClientMessage(Component.literal(message), false);
      }
   }
}
