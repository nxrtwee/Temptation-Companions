package com.nxrtweetg.sexmod.girls.ai.behavior;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import com.nxrtweetg.sexmod.girls.ai.visor.VisorSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Visor- &amp; Context-aware "Follow me" catchup behavior:
 * follows alongside the player when traveling, catches up immediately across obstacles/terrain
 * differences via A* + parkour + building/mining, respects safe mountain descents, and uses ZERO
 * teleportation or creative-flight speed hacks.
 */
public final class GirlFollowCatchupTask implements GirlAiTask {
   public static final double MAX_ROAM_RADIUS = 26.0;
   private static final double CATCHUP_TRIGGER_DISTANCE = 12.0;
   private static final double ACTIVE_WALK_TRIGGER_DISTANCE = 6.5;
   private static final double OCCLUDED_TRIGGER_DISTANCE = 5.5;
   private static final double COMFORTABLE_STOP_DISTANCE = 4.5;

   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private Player master;
   private BlockPos lastGoalPos;
   private int repathCooldown;
   private boolean waitingForCheapBlocks;

   public GirlFollowCatchupTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "follow_catchup";
   }

   @Override
   public int priority() {
      return 50;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (!this.girl.coreState().hasMaster() || this.girl.isStayingAtHome() || this.girl.coreState().isGoingHome()) {
         return false;
      }
      Player player = this.girl.master();
      if (player == null || player.isSpectator() || player.level() != level) {
         return false;
      }

      // If we paused specifically to mine cheap blocks for a bridge/pillar, yield temporarily
      if (this.waitingForCheapBlocks && this.context.pendingCheapBlocksNeeded(level.getGameTime()) > 0 && this.inventory.countCheapBuildingBlocks() < 6) {
         return false;
      }
      this.waitingForCheapBlocks = false;

      double distSqr = this.girl.distanceToSqr(player);
      if (distSqr > CATCHUP_TRIGGER_DISTANCE * CATCHUP_TRIGGER_DISTANCE) {
         this.master = player;
         return true;
      }

      if (Math.abs(this.girl.getY() - player.getY()) >= 4.0 && distSqr > 4.0 * 4.0) {
         this.master = player;
         return true;
      }

      VisorSnapshot visor = this.girl.aiBrain().visor().snapshot();
      boolean occludedOrBlocked = !visor.masterLineOfSight() || visor.obstacleBetweenMaster();
      if (occludedOrBlocked && distSqr > OCCLUDED_TRIGGER_DISTANCE * OCCLUDED_TRIGGER_DISTANCE) {
         this.master = player;
         return true;
      }

      boolean masterActive = !this.context.isMasterIdle() || player.getDeltaMovement().horizontalDistanceSqr() > 0.008;
      if (masterActive && distSqr > ACTIVE_WALK_TRIGGER_DISTANCE * ACTIVE_WALK_TRIGGER_DISTANCE) {
         this.master = player;
         return true;
      }

      return false;
   }

   @Override
   public boolean canContinue() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.waitingForCheapBlocks && this.context.pendingCheapBlocksNeeded(level.getGameTime()) > 0 && this.inventory.countCheapBuildingBlocks() < 6) {
         return false;
      }
      if (this.master == null || !this.master.isAlive() || this.master.isSpectator() || this.master.level() != level) {
         return false;
      }
      if (!this.girl.coreState().hasMaster() || this.girl.isStayingAtHome() || this.girl.coreState().isGoingHome()) {
         return false;
      }
      return this.girl.distanceToSqr(this.master) > COMFORTABLE_STOP_DISTANCE * COMFORTABLE_STOP_DISTANCE;
   }

   @Override
   public void start() {
      this.repathCooldown = 0;
      this.lastGoalPos = null;
      this.waitingForCheapBlocks = false;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level) || this.master == null) {
         return;
      }

      BlockPos goal = resolveReachableMasterGoal(level, this.master);
      boolean goalShifted = this.lastGoalPos == null || this.lastGoalPos.distSqr(goal) > 25.0;

      if ((!this.routeExecutor.hasActiveRoute() || goalShifted) && --this.repathCooldown <= 0) {
         this.repathCooldown = 16;
         this.lastGoalPos = goal;
         PathResult path = SmartPathfinder.findPath(
            level,
            this.girl.blockPosition(),
            goal,
            16,
            this.inventory,
            this.context,
            level.getGameTime(),
            2800,
            true
         );
         if (path.needsCheapBlocks()) {
            this.context.requestCheapBlocks(path.estimatedBlocksNeeded() + 4, level.getGameTime());
            this.waitingForCheapBlocks = true;
            this.routeExecutor.clearRoute();
            return;
         }
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status status = this.routeExecutor.tick(level, 1.12);
         if (status == RouteExecutor.Status.NEED_CHEAP_BLOCKS) {
            this.waitingForCheapBlocks = true;
         } else if (status == RouteExecutor.Status.STUCK_REPATH) {
            this.repathCooldown = 8;
         }
      } else if (this.master.isInWater() && this.girl.isInWater()
         && this.girl.getMoveControl() instanceof GirlMoveControl move) {
         // Open-water fallback: large oceans/rivers often fail A* within the node budget. Instead of
         // bobbing in place or being pushed out, swim straight at the player (and climb if above).
         boolean climb = this.master.getY() > this.girl.getY() + 1.0;
         if (climb) {
            this.girl.getJumpControl().jump();
         }
         this.girl.setSwimming(!climb);
         this.girl.setSprinting(!climb);
         move.steerWater(this.master.getX(), this.master.getY() + 0.2, this.master.getZ(), 1.1, !climb, climb);
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.master = null;
      this.lastGoalPos = null;
   }

   private static BlockPos resolveReachableMasterGoal(ServerLevel level, Player master) {
      BlockPos masterPos = master.blockPosition();
      if (master.onGround() || master.isInWater()) {
         return masterPos;
      }
      // If player is flying in creative above terrain, target ground under player rather than air
      for (int dy = 0; dy <= 24; dy++) {
         BlockPos check = masterPos.below(dy);
         if (!level.getBlockState(check.below()).isAir() && level.getBlockState(check).isAir()) {
            return check;
         }
      }
      int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, masterPos.getX(), masterPos.getZ());
      return new BlockPos(masterPos.getX(), surfaceY, masterPos.getZ());
   }
}
