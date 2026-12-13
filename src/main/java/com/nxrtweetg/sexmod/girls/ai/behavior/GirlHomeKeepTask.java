package com.nxrtweetg.sexmod.girls.ai.behavior;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import com.nxrtweetg.sexmod.home.GirlHomeRegion;
import com.nxrtweetg.sexmod.home.SexmodHomeData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Keeps a companion inside her assigned {@link GirlHomeRegion} using smart navigation
 * (no abrupt teleportation).
 */
public final class GirlHomeKeepTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private BlockPos targetHomePos;
   private int repathCooldown;

   public GirlHomeKeepTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "home_keep";
   }

   @Override
   public int priority() {
      return 55;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (!this.girl.isStayingAtHome() || this.girl.coreState().isGoingHome() || this.girl.assignedHomeName().isEmpty()) {
         return false;
      }
      GirlHomeRegion region = SexmodHomeData.get(level).getHome(this.girl.assignedHomeName());
      if (region == null || region.contains(this.girl.getX(), this.girl.getY(), this.girl.getZ())) {
         return false;
      }
      this.targetHomePos = region.center();
      return true;
   }

   @Override
   public boolean canContinue() {
      return this.canStart();
   }

   @Override
   public void start() {
      this.repathCooldown = 0;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level) || this.targetHomePos == null) {
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 14;
         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), this.targetHomePos, 4, this.inventory, this.context, level.getGameTime(), 2400, true
         );
         if (path.needsCheapBlocks()) {
            this.context.requestCheapBlocks(path.estimatedBlocksNeeded() + 4, level.getGameTime());
            return;
         }
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status status = this.routeExecutor.tick(level, 1.0);
         if (status == RouteExecutor.Status.NEED_CHEAP_BLOCKS || status == RouteExecutor.Status.STUCK_REPATH) {
            this.repathCooldown = 10;
         }
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.targetHomePos = null;
   }
}
