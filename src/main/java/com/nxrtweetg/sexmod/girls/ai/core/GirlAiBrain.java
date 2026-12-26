package com.nxrtweetg.sexmod.girls.ai.core;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.behavior.GirlAutonomousRoamTask;
import com.nxrtweetg.sexmod.girls.ai.behavior.GirlFollowCatchupTask;
import com.nxrtweetg.sexmod.girls.ai.behavior.GirlHomeKeepTask;
import com.nxrtweetg.sexmod.girls.ai.behavior.GirlPickupItemTask;
import com.nxrtweetg.sexmod.girls.ai.behavior.GirlSurvivalTask;
import com.nxrtweetg.sexmod.girls.ai.combat.GirlCombatTask;
import com.nxrtweetg.sexmod.girls.ai.dialogue.GirlDialogueController;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.look.GirlGazeDirector;
import com.nxrtweetg.sexmod.girls.ai.look.GirlHumanLookControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.test.GirlTestDirectiveTask;
import com.nxrtweetg.sexmod.girls.ai.visor.GirlVisor;
import com.nxrtweetg.sexmod.girls.ai.world.ChestDepositTask;
import com.nxrtweetg.sexmod.girls.ai.world.CraftUtilityTask;
import com.nxrtweetg.sexmod.girls.ai.world.EatAndCareTask;
import com.nxrtweetg.sexmod.girls.ai.world.FurnaceCookingTask;
import com.nxrtweetg.sexmod.girls.ai.world.GatherCheapBlocksTask;
import com.nxrtweetg.sexmod.girls.ai.world.GirlGatherOrderTask;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;

/**
 * Central AI coordinator owning the companion's context, inventory manager, route executor,
 * human gaze director, and prioritized autonomous tasks.
 */
public final class GirlAiBrain {
   private final GirlEntity girl;
   private final GirlAiCapabilities capabilities;
   private final GirlAiContext context = new GirlAiContext();
   private final GirlInventoryManager inventoryManager;
   private final RouteExecutor routeExecutor;
   private final GirlGazeDirector gazeDirector;
   private final GirlVisor visor;
   private final GirlDialogueController dialogueController;
   private GirlGatherOrderTask gatherOrderTask;
   private final List<GirlAiTask> tasks = new ArrayList<>();

   private GirlAiTask activeTask;

   public GirlAiBrain(GirlEntity girl) {
      this.girl = girl;
      this.capabilities = GirlAiCapabilities.forEntity(girl);
      this.inventoryManager = new GirlInventoryManager(girl);
      this.routeExecutor = new RouteExecutor(girl, this.inventoryManager, this.context);
      this.visor = new GirlVisor(girl);
      this.gazeDirector = new GirlGazeDirector(girl, this.context, this.visor);
      this.dialogueController = new GirlDialogueController(girl, this.context, this.visor, this.gazeDirector);

      if (this.capabilities.fullAutonomousAi()) {
         this.tasks.add(new GirlSurvivalTask(girl));
         this.tasks.add(new GirlTestDirectiveTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new GirlCombatTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new EatAndCareTask(girl, this.inventoryManager, this.context));
         this.gatherOrderTask = new GirlGatherOrderTask(girl, this.inventoryManager, this.context, this.routeExecutor);
         this.tasks.add(this.gatherOrderTask);
         this.tasks.add(new GirlHomeKeepTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new GirlFollowCatchupTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new GatherCheapBlocksTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new FurnaceCookingTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new GirlPickupItemTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new ChestDepositTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new CraftUtilityTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.add(new GirlAutonomousRoamTask(girl, this.inventoryManager, this.context, this.routeExecutor));
         this.tasks.sort(Comparator.comparingInt(GirlAiTask::priority).reversed());
      }
   }

   public GirlAiCapabilities capabilities() {
      return this.capabilities;
   }

   public GirlAiContext context() {
      return this.context;
   }

   public GirlInventoryManager inventory() {
      return this.inventoryManager;
   }

   public RouteExecutor routeExecutor() {
      return this.routeExecutor;
   }

   public GirlVisor visor() {
      return this.visor;
   }

   public com.nxrtweetg.sexmod.girls.ai.look.GirlGazeDirector gazeDirector() {
      return this.gazeDirector;
   }

   public GirlDialogueController dialogueController() {
      return this.dialogueController;
   }

   public GirlGatherOrderTask gatherOrderTask() {
      return this.gatherOrderTask;
   }

   public void tickAlwaysServer(ServerLevel level) {
      this.context.tickCooldowns(level.getGameTime());
      if (!this.girl.hasActiveScene() && !this.girl.isDowned()) {
         this.visor.tick(level);
         this.context.updateElevationAndMasterMemory(this.girl.getBlockY(), this.girl.master(), this.visor.snapshot());
         this.dialogueController.tick(level);
      }

      if (this.capabilities.inventoryEnabled() && !this.girl.hasActiveScene() && !this.girl.isDowned()) {
         this.inventoryManager.tickMaintenance(level);
      }

      // Player-like hunger simulation: action exhaustion, saturation/hunger drain, natural regen.
      if (!this.girl.hasActiveScene() && !this.girl.isDowned()) {
         this.context.tickFood(level, this.girl);
      }
   }

   /**
    * Invoked inside {@code customServerAiStep} after goal execution and right before
    * {@code moveControl.tick()} / {@code lookControl.tick()} so head gaze is always synchronized
    * on the exact same tick an attack, block place, or block break occurs.
    */
   public void tickGazeServer() {
      if (this.capabilities.humanLook()
         && !this.girl.hasActiveScene()
         && !this.girl.isDowned()
         && this.girl.getLookControl() instanceof GirlHumanLookControl humanLook) {
         this.gazeDirector.tick(humanLook);
      }
   }

   public void tickMovementTasks() {
      if (!this.capabilities.fullAutonomousAi()) {
         return;
      }

      if (this.girl.hasActiveScene() || this.girl.isDowned() || this.girl.isInteractingWithMenu() || this.girl.coreState().isGoingHome()) {
         this.stopActiveTask();
         return;
      }

      // Brief natural stop-and-look pause during scenic/discovery remarks (yields to danger or far catch-up)
      if (this.gazeDirector.isReactionPausing() && !this.visor.snapshot().hasHostilesInSight()) {
         net.minecraft.world.entity.player.Player master = this.girl.master();
         boolean masterFar = master != null && this.girl.distanceToSqr(master) > 100.0;
         String activeId = this.activeTask != null ? this.activeTask.id() : "";
         boolean urgent = "combat".equals(activeId) || "survival".equals(activeId) || "eat_and_care".equals(activeId)
            || this.activeTask instanceof GirlGatherOrderTask
            || (this.gatherOrderTask != null && this.gatherOrderTask.hasActiveOrder());
         if (!masterFar && !urgent) {
            this.girl.getNavigation().stop();
            this.context.setActivePathLookTarget(null);
            return;
         }
      }

      // Do not interrupt an in-progress block break unless survival hazard occurs
      GirlAiTask bestHigher = this.findHighestPreemptingTask();
      boolean breakingNow = this.routeExecutor.blockExecutor().isActivelyBreaking();
      if (bestHigher != null && bestHigher != this.activeTask && (!breakingNow || bestHigher.priority() >= 90)) {
         this.stopActiveTask();
         this.activeTask = bestHigher;
         this.context.setActiveTaskId(this.activeTask.id());
         this.activeTask.start();
      } else if (this.activeTask != null && !this.activeTask.canContinue()) {
         this.stopActiveTask();
      }

      if (this.activeTask == null) {
         for (GirlAiTask candidate : this.tasks) {
            if (candidate.canStart()) {
               this.activeTask = candidate;
               this.context.setActiveTaskId(this.activeTask.id());
               this.activeTask.start();
               break;
            }
         }
      }

      if (this.activeTask != null) {
         this.activeTask.tick();
      }
   }

   private GirlAiTask findHighestPreemptingTask() {
      int activePriority = this.activeTask != null ? this.activeTask.priority() : Integer.MIN_VALUE;
      for (GirlAiTask candidate : this.tasks) {
         if (candidate.priority() <= activePriority) {
            break;
         }
         if (candidate.canStart()) {
            return candidate;
         }
      }
      return null;
   }

   public void stopActiveTask() {
      if (this.activeTask != null) {
         this.activeTask.stop();
         this.activeTask = null;
      }
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
      this.context.setActiveTaskId("idle");
   }
}
