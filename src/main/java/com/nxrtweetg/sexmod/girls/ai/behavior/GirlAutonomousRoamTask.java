package com.nxrtweetg.sexmod.girls.ai.behavior;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import com.nxrtweetg.sexmod.girls.ai.navigation.WorldQueryCache;
import com.nxrtweetg.sexmod.girls.ai.visor.TerrainFeature;
import com.nxrtweetg.sexmod.girls.ai.visor.VisorSnapshot;
import com.nxrtweetg.sexmod.home.GirlHomeRegion;
import com.nxrtweetg.sexmod.home.SexmodHomeData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Natural autonomous roaming behavior.
 *
 * <p>When following a player ("Follow me"), the companion explores and stays busy within a
 * 30-block radius (biased toward keeping near the player rather than hugging 2 blocks behind),
 * pausing naturally to observe her surroundings.
 */
public final class GirlAutonomousRoamTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private BlockPos roamTarget;
   private int roamTicks;

   public GirlAutonomousRoamTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "autonomous_roam";
   }

   @Override
   public int priority() {
      return 10;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel)) {
         return false;
      }
      if (this.context.roamPauseTicks() > 0) {
         return false;
      }
      Player master = this.girl.master();
      if (master != null && !this.girl.isStayingAtHome() && !this.context.isMasterIdle()) {
         // Wait calmly while master walks/moves so companion does not drift backward
         return false;
      }
      return true;
   }

   @Override
   public boolean canContinue() {
      Player master = this.girl.master();
      if (master != null && !this.girl.isStayingAtHome() && !this.context.isMasterIdle() && this.roamTicks > 15) {
         return false;
      }
      return this.roamTicks < 180 && (this.routeExecutor.hasActiveRoute() || this.roamTarget == null);
   }

   @Override
   public void start() {
      this.roamTicks = 0;
      this.roamTarget = null;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return;
      }
      this.roamTicks++;

      if (!this.routeExecutor.hasActiveRoute()) {
         if (this.roamTarget != null) {
            // Reached roam target: take a relaxed pause before moving again
            this.context.setRoamPauseTicks(35 + this.girl.getRandom().nextInt(65));
            this.roamTarget = null;
            return;
         }

         BlockPos picked = this.pickRoamTarget(level);
         if (picked == null) {
            this.context.setRoamPauseTicks(40 + this.girl.getRandom().nextInt(50));
            return;
         }

         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), picked, 3, this.inventory, this.context, level.getGameTime(), 1200, false
         );
         if (path.hasSteps()) {
            this.roamTarget = picked;
            this.routeExecutor.setRoute(path);
         } else {
            this.context.setRoamPauseTicks(40);
            return;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status status = this.routeExecutor.tick(level, 0.85, false);
         if (status == RouteExecutor.Status.ARRIVED || status == RouteExecutor.Status.STUCK_REPATH) {
            this.routeExecutor.clearRoute();
            this.roamTarget = null;
            this.context.setRoamPauseTicks(35 + this.girl.getRandom().nextInt(75));
         }
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      this.roamTarget = null;
   }

   private BlockPos pickRoamTarget(ServerLevel level) {
      RandomSource rand = this.girl.getRandom();
      Player master = this.girl.master();
      WorldQueryCache world = new WorldQueryCache(level);
      VisorSnapshot visor = this.girl.aiBrain().visor().snapshot();
      long now = level.getGameTime();
      int girlY = this.girl.getBlockY();

      GirlHomeRegion homeRegion = null;
      if (this.girl.isStayingAtHome() && !this.girl.assignedHomeName().isEmpty()) {
         homeRegion = SexmodHomeData.get(level).getHome(this.girl.assignedHomeName());
      }

      // First check if Visor spotted an interesting nearby landmark (village house, cave mouth, structure)
      // on the SAME side of any crossed obstacle and at a safe elevation
      if (homeRegion == null && !visor.landmarks().isEmpty() && rand.nextFloat() < 0.40F) {
         for (TerrainFeature.LandmarkSpot landmark : visor.landmarks()) {
            BlockPos cand = landmark.pos();
            if (master != null && !this.girl.isStayingAtHome() && cand.distSqr(master.blockPosition()) > 12.0 * 12.0) {
               continue;
            }
            if (this.isValidRoamCandidate(world, cand, girlY, master, visor, now, homeRegion)) {
               this.context.setMemoryFocus("inspect_" + landmark.label());
               return cand;
            }
         }
      }

      // When following an idle master, stay near master's current side/elevation (never backtrack 25 blocks!)
      BlockPos anchor = this.girl.blockPosition();
      int spread = 11;
      if (master != null && !this.girl.isStayingAtHome()) {
         anchor = master.blockPosition();
         spread = 9;
      } else if (homeRegion != null) {
         anchor = homeRegion.center();
         spread = 11;
      }

      for (int attempt = 0; attempt < 14; attempt++) {
         int rx = anchor.getX() + rand.nextInt(spread * 2 + 1) - spread;
         int rz = anchor.getZ() + rand.nextInt(spread * 2 + 1) - spread;
         if (master != null && !this.girl.isStayingAtHome()) {
            double distToMasterSq = master.blockPosition().distSqr(new BlockPos(rx, master.getBlockY(), rz));
            if (distToMasterSq > 11.0 * 11.0 || distToMasterSq < 3.0 * 3.0) {
               continue;
            }
         }

         int guessY = master != null && !this.girl.isStayingAtHome() ? master.getBlockY() : girlY;
         int surfaceY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, rx, rz);
         int targetY = Math.abs(surfaceY - guessY) <= 5 ? surfaceY : guessY;

         for (int dy = 2; dy >= -3; dy--) {
            BlockPos candidate = new BlockPos(rx, targetY + dy, rz);
            if (this.isValidRoamCandidate(world, candidate, girlY, master, visor, now, homeRegion)) {
               return candidate;
            }
         }
      }
      return null;
   }

   private boolean isValidRoamCandidate(
      WorldQueryCache world,
      BlockPos candidate,
      int girlY,
      Player master,
      VisorSnapshot visor,
      long now,
      GirlHomeRegion homeRegion
   ) {
      if (homeRegion != null && !homeRegion.contains(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5)) {
         return false;
      }
      if (!world.isLoaded(candidate)
         || !world.isPassable(candidate)
         || !world.isPassable(candidate.above())
         || !world.isSolidSupport(candidate.below())
         || world.hasHazardNearby(candidate)) {
         return false;
      }
      if (this.context.wouldBacktrackOverCrossedObstacle(candidate, master, now)) {
         return false;
      }
      if (this.context.isNearRecentThreat(candidate, now)) {
         return false;
      }
      if (!this.context.isElevationSafeForRoam(candidate, girlY, master, visor)) {
         return false;
      }
      if (master != null && !this.girl.isStayingAtHome() && Math.abs(candidate.getY() - master.getBlockY()) > 3) {
         return false;
      }
      return true;
   }
}
