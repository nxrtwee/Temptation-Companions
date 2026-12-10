package com.nxrtweetg.sexmod.girls.ai.combat;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.look.GirlGazeDirector;
import com.nxrtweetg.sexmod.girls.ai.movement.BlockActionExecutor;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import com.nxrtweetg.sexmod.girls.ai.navigation.WorldQueryCache;
import com.nxrtweetg.sexmod.girls.ai.world.WorldScanner;
import com.nxrtweetg.sexmod.girls.inventory.GirlEquipmentSlot;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Unified smart combat & danger-response task integrated directly into {@link com.nxrtweetg.sexmod.girls.ai.core.GirlAiBrain}.
 *
 * <p>Replaces conflicting vanilla melee/bow goals with Visor + 3D Pathfinder reachability
 * (bridging, pillaring, mining to unreachable targets), threat &amp; crowd assessment,
 * slope/skeleton adaptation, hit-and-space dodging, adaptive crit selection, tactical retreat,
 * and emergency barricade/foxhole fortification.
 */
public final class GirlCombatTask implements GirlAiTask {
   private static final int MELEE_SWING_COOLDOWN_TICKS = 15;
   private static final int BOW_CHARGE_TICKS = 32;
   private static final int BOW_RECOVERY_TICKS = 20;

   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private ThreatAssessment currentAssessment = ThreatAssessment.SAFE;
   private LivingEntity activeEnemy;

   // Melee state
   private int attackCooldownTicks;
   private int critJumpCooldown;
   private boolean pendingCritJump;
   private int pendingCritTicks;
   private int meleeAimWaitTicks;
   private int creeperBackoffTicks;
   private long creeperEscapeUntilTick;
   private Vec3 lockedEscapeDir;
   private long escapeDirLockUntilTick;
   private int escapeSprintTicks;

   // Bow state
   private int bowChargeTicks;
   private int strafeDir = 1;
   private int strafeHoldTicks;

   // Pursuit / retreat / fortify state
   private BlockPos lastGoalPos;
   private int repathCooldown;
   private int unreachableTicks;
   private boolean waitingForCheapBlocks;
   private UUID gatherTriedTargetId;

   // Eating & fortify cover state
   private int eatFoodSlot = -1;
   private int eatChewTicks;
   private ItemStack savedEatMainhand = ItemStack.EMPTY;
   private boolean eatHandOverridden;
   private int fortifyTicks;
   private int digDepthDone;

   public GirlCombatTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "smart_combat";
   }

   @Override
   public int priority() {
      return 70;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.waitingForCheapBlocks
         && this.context.pendingCheapBlocksNeeded(level.getGameTime()) > 0
         && this.inventory.countCheapBuildingBlocks() < 10) {
         ThreatAssessment quick = ThreatAssessor.assess(level, this.girl, this.inventory, this.context, this.girl.aiBrain().visor().snapshot());
         if (quick.closeHostilesCount() == 0 && quick.rangedThreatsCount() == 0 && !quick.creeperDanger()) {
            return false;
         }
      }
      this.waitingForCheapBlocks = false;

      ThreatAssessment assessment = ThreatAssessor.assess(
         level, this.girl, this.inventory, this.context, this.girl.aiBrain().visor().snapshot()
      );
      if (!assessment.hasThreat()) {
         if (this.girl.getTarget() != null && !this.girl.getTarget().isAlive()) {
            this.girl.setTarget(null);
         }
         return false;
      }
      this.currentAssessment = assessment;
      return true;
   }

   @Override
   public boolean canContinue() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.waitingForCheapBlocks
         && this.context.pendingCheapBlocksNeeded(level.getGameTime()) > 0
         && this.inventory.countCheapBuildingBlocks() < 10) {
         ThreatAssessment quick = ThreatAssessor.assess(level, this.girl, this.inventory, this.context, this.girl.aiBrain().visor().snapshot());
         if (quick.closeHostilesCount() == 0 && quick.rangedThreatsCount() == 0 && !quick.creeperDanger()) {
            return false;
         }
      }
      ThreatAssessment assessment = ThreatAssessor.assess(
         level, this.girl, this.inventory, this.context, this.girl.aiBrain().visor().snapshot()
      );
      this.currentAssessment = assessment;
      return assessment.hasThreat();
   }

   @Override
   public void start() {
      this.attackCooldownTicks = Math.min(this.attackCooldownTicks, 6);
      this.critJumpCooldown = 0;
      this.pendingCritJump = false;
      this.pendingCritTicks = 0;
      this.meleeAimWaitTicks = 0;
      this.creeperBackoffTicks = 0;
      this.creeperEscapeUntilTick = 0L;
      this.lockedEscapeDir = null;
      this.escapeDirLockUntilTick = 0L;
      this.escapeSprintTicks = 0;
      this.bowChargeTicks = 0;
      this.strafeHoldTicks = 0;
      this.repathCooldown = 0;
      this.unreachableTicks = 0;
      this.lastGoalPos = null;
      this.restoreEatHand();
      this.eatFoodSlot = -1;
      this.eatChewTicks = 0;
      this.fortifyTicks = 0;
      this.digDepthDone = 0;
      this.waitingForCheapBlocks = false;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return;
      }

      if (this.attackCooldownTicks > 0) {
         this.attackCooldownTicks--;
      }
      if (this.critJumpCooldown > 0) {
         this.critJumpCooldown--;
      }
      if (this.repathCooldown > 0) {
         this.repathCooldown--;
      }
      if (this.creeperBackoffTicks > 0) {
         this.creeperBackoffTicks--;
      }

      ThreatAssessment assessment = this.currentAssessment;
      if (!assessment.hasThreat()) {
         return;
      }
      this.activeEnemy = assessment.primaryTarget();
      this.context.setMemoryFocus("combat_" + assessment.posture().name().toLowerCase());

      switch (assessment.posture()) {
         case ENGAGE_RANGED -> this.tickRangedCombat(level, assessment);
         case ENGAGE_MELEE -> this.tickMeleeCombat(level, assessment);
         case TACTICAL_RETREAT -> this.tickTacticalRetreat(level, assessment);
         case FORTIFY_COVER -> this.tickFortifyCover(level, assessment);
         case NONE -> {
         }
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.pendingCritJump = false;
      this.pendingCritTicks = 0;
      this.bowChargeTicks = 0;
      this.restoreEatHand();
      this.eatFoodSlot = -1;
      this.eatChewTicks = 0;
      this.fortifyTicks = 0;
      this.digDepthDone = 0;
      this.activeEnemy = null;
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      if (this.girl.activity() == GirlActivity.COMBAT_MELEE || this.girl.activity() == GirlActivity.COMBAT_BOW) {
         this.girl.setActivity(GirlActivity.NONE);
      }
   }

   private void tickRangedCombat(ServerLevel level, ThreatAssessment assessment) {
      LivingEntity target = assessment.primaryTarget();
      if (target == null || !target.isAlive()) {
         return;
      }

      this.routeExecutor.clearRoute();
      this.pendingCritJump = false;
      this.girl.setTarget(target);
      this.girl.setActivity(GirlActivity.COMBAT_BOW);
      this.girl.setSprinting(false);

      double dist = Math.sqrt(this.girl.distanceToSqr(target));
      WorldQueryCache world = new WorldQueryCache(level);

      // Smooth committed lateral strafe (avoids tick-by-tick twitching and avoids stepping off cliffs/into lava)
      if (--this.strafeHoldTicks <= 0) {
         this.strafeDir = -this.strafeDir;
         this.strafeHoldTicks = 28 + this.girl.getRandom().nextInt(18);
      }

      float fwd = dist < 7.5 ? -0.45F : (dist > 15.0 ? 0.45F : 0.0F);
      float side = this.strafeDir * 0.88F;

      if (!isLocalMoveSafe(world, this.girl, target.getX(), target.getZ(), fwd, side)) {
         if (isLocalMoveSafe(world, this.girl, target.getX(), target.getZ(), fwd, -side)) {
            this.strafeDir = -this.strafeDir;
            this.strafeHoldTicks = 30;
            side = this.strafeDir * 0.88F;
         } else if (isLocalMoveSafe(world, this.girl, target.getX(), target.getZ(), fwd, 0.0F)) {
            side = 0.0F;
         } else {
            fwd = 0.0F;
            side = 0.0F;
         }
      }

      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         if (fwd == 0.0F && side == 0.0F) {
            move.stopMovement();
         } else {
            move.steerCombatStrafe(target.getX(), target.getZ(), fwd, side, 0.92);
         }
      }

      boolean aimed = GirlGazeDirector.isHeadAimedAt(this.girl, target.getX(), target.getEyeY(), target.getZ(), 22.0F, 26.0F);
      if (!aimed && this.bowChargeTicks <= 0) {
         return;
      }

      if (++this.bowChargeTicks >= BOW_CHARGE_TICKS) {
         if (aimed) {
            this.shootBow(level, target);
            this.bowChargeTicks = -BOW_RECOVERY_TICKS;
         } else {
            this.bowChargeTicks = BOW_CHARGE_TICKS - 1;
         }
      }
   }

   private void tickMeleeCombat(ServerLevel level, ThreatAssessment assessment) {
      LivingEntity target = assessment.primaryTarget();
      if (target == null || !target.isAlive()) {
         return;
      }

      this.bowChargeTicks = 0;
      WorldQueryCache world = new WorldQueryCache(level);

      long now = level.getGameTime();
      Creeper fusingCreeper = this.findNearestFusingCreeper(level, 8.0);
      double targetHorizSq = (this.girl.getX() - target.getX()) * (this.girl.getX() - target.getX())
         + (this.girl.getZ() - target.getZ()) * (this.girl.getZ() - target.getZ());
      double expectedHitDmg = ThreatAssessor.estimateGirlMeleeHit(this.girl);
      boolean isOneHitFinish = target instanceof Creeper tc0
         && tc0.getHealth() <= expectedHitDmg * 1.05
         && tc0.getSwelling(0.0F) < 0.72F
         && (fusingCreeper == null || fusingCreeper == tc0);
      boolean canFinishFreshCreeperHit = target instanceof Creeper tc
         && (fusingCreeper == tc || fusingCreeper == null)
         && (tc.getSwelling(0.0F) < 0.36F || isOneHitFinish)
         && this.attackCooldownTicks <= 2
         && targetHorizSq <= 3.45 * 3.45
         && Math.abs(this.girl.getY() - tc.getY()) <= 2.2
         && (now >= this.creeperEscapeUntilTick || isOneHitFinish);
      boolean finishMidSprint = this.girl.isSprinting() && this.escapeSprintTicks < 5;
      if (fusingCreeper != null && !canFinishFreshCreeperHit) {
         this.creeperEscapeUntilTick = Math.max(this.creeperEscapeUntilTick, now + 18L);
      }
      if ((now < this.creeperEscapeUntilTick || fusingCreeper != null || finishMidSprint) && (!canFinishFreshCreeperHit || finishMidSprint)) {
         Creeper escapeRef = fusingCreeper != null ? fusingCreeper : this.findNearestAnyCreeper(level, 10.5);
         boolean safeToReengage = !finishMidSprint
            && fusingCreeper == null
            && (escapeRef == null || this.girl.distanceToSqr(escapeRef) >= 6.0 * 6.0)
            && this.creeperEscapeUntilTick - now <= 4L
            && !this.girl.isSprinting();
         if (!safeToReengage && escapeRef != null) {
            this.pendingCritJump = false;
            this.pendingCritTicks = 0;
            if (this.routeExecutor.hasActiveRoute()) {
               this.routeExecutor.clearRoute();
            }
            this.girl.setActivity(GirlActivity.NONE);
            this.girl.setTarget(target);
            this.context.markActivelyChased(now + 40L);
            this.stepAwayEmergencyFromCreeper(level, world, escapeRef);
            return;
         }
         this.creeperEscapeUntilTick = 0L;
      }
      this.lockedEscapeDir = null;
      this.escapeSprintTicks = 0;

      this.context.setActivePathLookTarget(null);
      this.girl.setTarget(target);

      double dx = target.getX() - this.girl.getX();
      double dz = target.getZ() - this.girl.getZ();
      double horizSqr = dx * dx + dz * dz;
      double horizDist = Math.sqrt(horizSqr);
      double absDy = Math.abs(target.getY() - this.girl.getY());
      boolean hasLos = this.girl.getSensing().hasLineOfSight(target);
      boolean enemyIsRanged = ThreatAssessor.isRangedMob(target);
      double pursuitTriggerDist = enemyIsRanged && hasLos && absDy <= 1.6 ? 4.2 : 3.25;

      // 1. Out of close melee reach or obstructed/vertical gap -> 3D SmartPathfinder pursuit (bridge, pillar, mine, climb)
      if (!this.pendingCritJump && (horizDist > pursuitTriggerDist || absDy > 2.25 || !hasLos)) {
         if (this.girl.activity() == GirlActivity.COMBAT_MELEE || this.girl.activity() == GirlActivity.COMBAT_BOW) {
            this.girl.setActivity(GirlActivity.NONE);
         }
         this.tickPursuitToTarget(level, target, assessment);
         return;
      }

      // 2. Inside close combat zone
      this.unreachableTicks = 0;
      if (this.routeExecutor.hasActiveRoute()) {
         this.routeExecutor.clearRoute();
      }
      this.girl.setActivity(GirlActivity.COMBAT_MELEE);

      // Handle in-progress crit jump
      if (this.pendingCritJump) {
         this.pendingCritTicks++;
         this.girl.setSprinting(false);
         if (!this.girl.onGround() && horizDist > 0.9 && horizDist < 3.6) {
            Vec3 cur = this.girl.getDeltaMovement();
            double trackSpeed = Math.min(0.20, horizDist * 0.09);
            this.girl.setDeltaMovement((dx / horizDist) * trackSpeed, cur.y, (dz / horizDist) * trackSpeed);
         }

         boolean descending = !this.girl.onGround() && (this.girl.getDeltaMovement().y < -0.01 || this.girl.fallDistance > 0.0F);
         boolean inCritStrikeReach = horizDist <= 3.05 && Math.abs(this.girl.getY() - target.getY()) <= 2.35;
         boolean headAimed = GirlGazeDirector.isHeadAimedAt(this.girl, target.getX(), target.getEyeY(), target.getZ(), 38.0F, 48.0F);

         if (this.attackCooldownTicks <= 0 && inCritStrikeReach && (descending || this.pendingCritTicks >= 8) && headAimed) {
            this.performMeleeStrike(level, target);
            this.pendingCritJump = false;
            this.pendingCritTicks = 0;
            return;
         }

         if ((this.girl.onGround() && this.pendingCritTicks >= 4) || this.pendingCritTicks >= 16) {
            this.pendingCritJump = false;
            this.pendingCritTicks = 0;
         }
         return;
      }

      // Evaluate enemy melee threat ("will the mob reach/hit us right now?")
      double enemyReach = estimateEnemyMeleeReach(target);
      boolean enemyClosing = isEnemyClosingIn(target, this.girl);
      boolean targetIsCreeper = target instanceof Creeper;
      double desiredApproachDist = enemyIsRanged ? 2.45 : (targetIsCreeper ? 2.95 : 2.85);
      double strikeReachMax = enemyIsRanged ? 2.65 : (targetIsCreeper ? 3.15 : 3.05);

      // After striking a Creeper (or if any other Creeper crowds inside 4.0m during cooldown), step back cleanly!
      if (this.attackCooldownTicks > 2) {
         Creeper crowdCreeper = this.findNearestAnyCreeper(level, 4.0);
         if (targetIsCreeper && horizDist < 5.4) {
            this.executeSafeCombatDodgeSpeed(world, target, -1.0F, 1.22);
            return;
         }
         if (crowdCreeper != null) {
            this.executeSafeCombatDodgeSpeed(world, crowdCreeper, -1.0F, 1.22);
            return;
         }
      }

      // Ready or almost ready to swing
      if (this.attackCooldownTicks <= 3) {
         boolean wantCrit = assessment.critAdvisable()
            && !targetIsCreeper
            && this.critJumpCooldown <= 0
            && horizDist >= 1.75
            && horizDist <= 3.35
            && !this.girl.isSprinting();

         if (wantCrit) {
            boolean aimed = GirlGazeDirector.isHeadAimedAt(this.girl, target.getX(), target.getEyeY(), target.getZ(), 40.0F, 45.0F);
            if (!aimed && this.meleeAimWaitTicks < 3) {
               this.meleeAimWaitTicks++;
               if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
                  move.stopMovement();
               }
               return;
            }
            this.meleeAimWaitTicks = 0;
            this.girl.setSprinting(false);
            if (this.girl.performImmediateJump()) {
               if (horizDist > 0.85) {
                  Vec3 cur = this.girl.getDeltaMovement();
                  this.girl.setDeltaMovement((dx / horizDist) * 0.15, cur.y, (dz / horizDist) * 0.15);
               }
               this.pendingCritJump = true;
               this.pendingCritTicks = 0;
               this.critJumpCooldown = 22;
               return;
            }
         }

         // Standing strike / edge-of-reach spacing (close within 2.5m on skeletons so hits connect!)
         if (horizDist > desiredApproachDist) {
            if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
               double approachSpeed = enemyIsRanged ? 1.18 : 1.05;
               if (isLocalMoveSafe(world, this.girl, target.getX(), target.getZ(), 1.0F, 0.0F)) {
                  move.steerCombatStrafe(target.getX(), target.getZ(), 1.0F, 0.0F, approachSpeed);
               } else {
                  this.executeSafeCombatDodge(world, target, 0.0F);
               }
            }
            return;
         }

         boolean headAimed = GirlGazeDirector.isHeadAimedAt(this.girl, target.getX(), target.getEyeY(), target.getZ(), 34.0F, 45.0F);
         if (!headAimed && this.meleeAimWaitTicks < 3) {
            this.meleeAimWaitTicks++;
            if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
               move.stopMovement();
            }
            return;
         }

         if (this.attackCooldownTicks <= 0 && horizDist <= strikeReachMax && headAimed) {
            this.meleeAimWaitTicks = 0;
            this.performMeleeStrike(level, target);
            if (targetIsCreeper) {
               this.creeperBackoffTicks = 12;
               if (target.isAlive() && target instanceof Creeper tc && (tc.getSwellDir() > 0 || tc.isIgnited() || tc.getSwelling(0.0F) >= 0.20F)) {
                  this.creeperEscapeUntilTick = Math.max(this.creeperEscapeUntilTick, now + 16L);
                  this.girl.setActivity(GirlActivity.NONE);
                  this.stepAwayEmergencyFromCreeper(level, world, tc);
               } else {
                  this.executeSafeCombatDodgeSpeed(world, target, -1.0F, 1.22);
               }
            } else if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
               move.stopMovement();
            }
            return;
         }
      }

      // On cooldown between swings: hit-and-space / dodge so we don't soak hits like a sponge
      if (targetIsCreeper && horizDist < 5.4) {
         this.executeSafeCombatDodgeSpeed(world, target, -1.0F, 1.18);
      } else if (!enemyIsRanged && horizDist <= enemyReach + 1.15 && (enemyClosing || target.hurtTime == 0)) {
         this.executeSafeCombatDodge(world, target, -1.0F);
      } else if (enemyIsRanged && horizDist > 2.35 && hasLos) {
         // Stay inside 2.5m on skeletons even between swings so they cannot kite out of sword reach
         if (this.girl.getMoveControl() instanceof GirlMoveControl move
            && isLocalMoveSafe(world, this.girl, target.getX(), target.getZ(), 0.90F, this.strafeDir * 0.45F)) {
            move.steerCombatStrafe(target.getX(), target.getZ(), 0.90F, this.strafeDir * 0.45F, 1.12);
         } else {
            this.executeSafeCombatDodge(world, target, 0.50F);
         }
      } else if (enemyIsRanged && horizDist <= 2.35 && hasLos) {
         this.executeSafeCombatDodge(world, target, 0.30F);
      } else if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
   }

   private void tickPursuitToTarget(ServerLevel level, LivingEntity target, ThreatAssessment assessment) {
      BlockPos goal = target.blockPosition();
      boolean goalShifted = this.lastGoalPos == null || this.lastGoalPos.distSqr(goal) > 9.0;

      if ((!this.routeExecutor.hasActiveRoute() || goalShifted) && this.repathCooldown <= 0) {
         this.repathCooldown = 12;
         this.lastGoalPos = goal;
         PathResult path = SmartPathfinder.findPath(
            level,
            this.girl.blockPosition(),
            goal,
            4,
            this.inventory,
            this.context,
            level.getGameTime(),
            2200,
            true
         );
         if (path.needsCheapBlocks()) {
            if (ThreatAssessor.hasBowEquipped(this.girl) && this.girl.getSensing().hasLineOfSight(target)) {
               this.tickRangedCombat(level, assessment);
               return;
            }
            boolean alreadyTriedGather = target.getUUID().equals(this.gatherTriedTargetId);
            BlockPos gatherSpot = !alreadyTriedGather && this.inventory.freeSlots() > 0
               ? WorldScanner.findNearestCheapGatherBlock(level, this.girl, this.context, 14, this.girl.master())
               : null;
            if (gatherSpot != null) {
               this.gatherTriedTargetId = target.getUUID();
               this.context.requestCheapBlocks(Math.max(10, path.estimatedBlocksNeeded() + 4), level.getGameTime());
               this.waitingForCheapBlocks = true;
               this.routeExecutor.clearRoute();
               return;
            }
            // No gatherable blocks exist (empty inventory & barren terrain) or target remained unreachable -> ignore target cleanly
            this.context.blacklistTarget(target.getUUID(), level.getGameTime(), 240);
            this.context.clearCheapBlockRequest();
            this.girl.setTarget(null);
            this.routeExecutor.clearRoute();
            this.waitingForCheapBlocks = false;
            return;
         }
         if (path.hasSteps()) {
            this.unreachableTicks = 0;
            this.routeExecutor.setRoute(path);
         } else {
            this.unreachableTicks += 12;
            int maxUnreachable = this.inventory.countCheapBuildingBlocks() > 0 ? 60 : 24;
            if (this.unreachableTicks >= maxUnreachable) {
               this.context.blacklistTarget(target.getUUID(), level.getGameTime(), 240);
               this.girl.setTarget(null);
               this.routeExecutor.clearRoute();
            }
            return;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         double distToTargetSq = this.girl.distanceToSqr(target);
         boolean allowSprint = !assessment.onDangerousSlope()
            && !assessment.creeperDanger()
            && !(target instanceof Creeper)
            && distToTargetSq > (this.girl.isSprinting() ? 5.5 * 5.5 : 11.0 * 11.0);
         RouteExecutor.Status status = this.routeExecutor.tick(level, 1.12, allowSprint);
         if (status == RouteExecutor.Status.NEED_CHEAP_BLOCKS) {
            this.waitingForCheapBlocks = true;
         } else if (status == RouteExecutor.Status.STUCK_REPATH) {
            this.repathCooldown = 6;
            this.unreachableTicks += 10;
         }
      }
   }

   private void tickTacticalRetreat(ServerLevel level, ThreatAssessment assessment) {
      // Clear target so gaze & body align forward along the escape route (no backward 180-deg flip-flop!)
      this.girl.setTarget(null);
      if (this.girl.activity() == GirlActivity.COMBAT_MELEE || this.girl.activity() == GirlActivity.COMBAT_BOW) {
         this.girl.setActivity(GirlActivity.NONE);
      }

      LivingEntity threat = assessment.primaryTarget();
      if (threat != null) {
         this.context.recordThreatZone(threat.blockPosition(), level.getGameTime() + 140L);
      }
      this.context.setRoamPauseTicks(90);
      double threatDist = threat != null ? Math.sqrt(this.girl.distanceToSqr(threat)) : 16.0;
      boolean activelyChasedNow = threat != null
         && threat.isAlive()
         && (threatDist < 12.0 || this.girl.getSensing().hasLineOfSight(threat) && threatDist < 15.0);
      if (activelyChasedNow) {
         this.context.markActivelyChased(level.getGameTime() + 30L);
      }

      // Only heal while retreating once genuinely safe (not while mobs are chasing with LoS!)
      if (!activelyChasedNow && this.context.isSafeToHeal(this.girl, level.getGameTime()) && this.eatSafeFoodTick(level)) {
         this.routeExecutor.clearRoute();
         if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
            move.stopMovement();
         }
         return;
      }

      if ((!this.routeExecutor.hasActiveRoute() || this.repathCooldown <= 0)) {
         this.repathCooldown = 16;
         BlockPos retreatPos = this.findSafeRetreatAnchor(level, threat);
         if (retreatPos != null) {
            PathResult path = SmartPathfinder.findPath(
               level,
               this.girl.blockPosition(),
               retreatPos,
               3,
               this.inventory,
               this.context,
               level.getGameTime(),
               1400,
               false
            );
            if (path.hasSteps()) {
               this.routeExecutor.setRoute(path);
            }
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         double sprintCutoff = this.girl.isSprinting() ? 12.5 : 9.5;
         boolean shouldSprintRetreat = !assessment.onDangerousSlope() && threatDist < sprintCutoff;
         this.routeExecutor.tick(level, shouldSprintRetreat ? 1.22 : 1.0, shouldSprintRetreat);
      } else if (threat != null) {
         // Local safe step away if pathfinder had no long route
         WorldQueryCache world = new WorldQueryCache(level);
         this.executeSafeCombatDodge(world, threat, -1.0F);
      }
   }

   private void tickFortifyCover(ServerLevel level, ThreatAssessment assessment) {
      this.girl.setTarget(null);
      if (this.girl.activity() == GirlActivity.COMBAT_MELEE || this.girl.activity() == GirlActivity.COMBAT_BOW) {
         this.girl.setActivity(GirlActivity.NONE);
      }
      this.routeExecutor.clearRoute();
      this.fortifyTicks++;

      LivingEntity threat = assessment.primaryTarget();
      WorldQueryCache world = new WorldQueryCache(level);
      BlockPos feet = this.girl.blockPosition();
      BlockActionExecutor executor = this.routeExecutor.blockExecutor();

      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }

      // If already mid-chew behind cover, finish the bite so HP recovers cleanly
      if (this.eatChewTicks > 0 && this.eatSafeFoodTick(level)) {
         return;
      }

      // 1. Place quick barricade blocks when >= 4 cheap blocks available (and not mid-foxhole)
      if (threat != null && this.digDepthDone == 0 && this.inventory.countCheapBuildingBlocks() >= 4) {
         if (this.girl.ticksSinceLastSwing() < 3) {
            return;
         }
         Direction toThreat = horizontalDirectionToward(feet, threat.blockPosition());
         Direction cw = toThreat.getClockWise();
         Direction ccw = toThreat.getCounterClockWise();
         BlockPos frontFoot = feet.relative(toThreat);
         BlockPos[] coverCandidates = assessment.rangedThreatsCount() > 0
            ? new BlockPos[]{
               frontFoot,
               frontFoot.above(),
               frontFoot.relative(cw).above(),
               frontFoot.relative(ccw).above(),
               feet.relative(cw).above(),
               feet.relative(ccw).above(),
               feet.above(2)
            }
            : new BlockPos[]{
               frontFoot,
               frontFoot.above(),
               feet.relative(cw),
               feet.relative(ccw)
            };

         for (BlockPos placePos : coverCandidates) {
            if (level.getBlockState(placePos).isAir() || level.getBlockState(placePos).canBeReplaced()) {
               if (placePos.equals(feet)
                  || placePos.equals(feet.above())
                  || this.girl.getBoundingBox().inflate(0.05).intersects(new net.minecraft.world.phys.AABB(placePos))) {
                  continue;
               }
               this.context.setWorldTargetWithHold(placePos, 6);
               if (!GirlGazeDirector.isHeadAimedAt(this.girl, placePos.getX() + 0.5, placePos.getY() + 0.5, placePos.getZ() + 0.5, 36.0F, 40.0F)) {
                  return;
               }
               executor.placeCheapBlock(level, this.girl, this.inventory, this.context, placePos);
               return;
            }
         }
      } else if (this.digDepthDone < 2 && world.canBreakSafely(feet.below()) && world.isSolidSupport(feet.below(3))) {
         // 2. Fallback: dig a quick 2-block foxhole if pinned without enough barricade blocks
         BlockPos digTarget = feet.below();
         this.context.setWorldTargetWithHold(digTarget, 6);
         BlockActionExecutor.BreakResult res = executor.tickBreakBlock(level, this.girl, this.inventory, this.context, digTarget);
         if (res == BlockActionExecutor.BreakResult.BROKEN) {
            this.digDepthDone++;
         }
         return;
      } else if (this.digDepthDone >= 2
         && assessment.rangedThreatsCount() > 0
         && this.inventory.countCheapBuildingBlocks() > 0
         && level.getBlockState(feet.above(2)).isAir()) {
         // Cap foxhole overhead against skeletons/archers
         BlockPos roofPos = feet.above(2);
         this.context.setWorldTargetWithHold(roofPos, 6);
         if (!GirlGazeDirector.isHeadAimedAt(this.girl, roofPos.getX() + 0.5, roofPos.getY() + 0.5, roofPos.getZ() + 0.5, 42.0F, 55.0F)) {
            return;
         }
         executor.placeCheapBlock(level, this.girl, this.inventory, this.context, roofPos);
         return;
      }

      // 3. Eat safe food behind cover to recover HP
      if (this.eatSafeFoodTick(level)) {
         return;
      }

      // Timeout recovery so she doesn't camp inside cover forever if food ran out
      if (this.fortifyTicks > 140) {
         this.fortifyTicks = 0;
      }
   }

   private boolean eatSafeFoodTick(ServerLevel level) {
      if (this.context.eatCooldownTicks() > 0) {
         return false;
      }
      if (this.girl.getHealth() >= this.girl.getMaxHealth() - 0.05F && !this.context.isHungry()) {
         return false;
      }
      // A vanilla player cannot eat on a full hunger bar; health then regenerates from saturation.
      if (this.eatFoodSlot < 0 && this.context.hunger() >= GirlAiContext.MAX_HUNGER - 0.01F) {
         return false;
      }
      if (this.eatFoodSlot < 0) {
         this.eatFoodSlot = this.inventory.findBestSafeFoodSlot();
         if (this.eatFoodSlot < 0) {
            return false;
         }
         this.eatChewTicks = 20;
         // Show one unit of food in her hand while she chews, and keep auto-equip from swapping it.
         this.showEatHand(this.inventory.backpack().getItem(this.eatFoodSlot));
      }

      ItemStack stack = this.inventory.backpack().getItem(this.eatFoodSlot);
      if (stack.isEmpty()) {
         this.restoreEatHand();
         this.eatFoodSlot = -1;
         this.eatChewTicks = 0;
         return false;
      }

      if (this.eatChewTicks % 4 == 0) {
         level.sendParticles(
            new ItemParticleOption(ParticleTypes.ITEM, stack.getItem()),
            this.girl.getX(),
            this.girl.getEyeY() - 0.18,
            this.girl.getZ(),
            2,
            0.12,
            0.08,
            0.12,
            0.01
         );
      }
      if (this.eatChewTicks % 5 == 0) {
         this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
         level.playSound(null, this.girl.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.55F, 1.0F);
      }

      this.eatChewTicks--;
      if (this.eatChewTicks <= 0) {
         FoodProperties props = stack.get(DataComponents.FOOD);
         if (props != null) {
            // Nutrition only: HP regeneration follows the player-like hunger simulation, never a
            // instant heal on the bite itself.
            this.context.addNutrition(props.nutrition(), props.saturation());
         }
         stack.shrink(1);
         if (stack.isEmpty()) {
            this.inventory.backpack().setItem(this.eatFoodSlot, ItemStack.EMPTY);
         }
         this.inventory.backpack().setChanged();
         level.playSound(null, this.girl.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.45F, 1.0F);
         this.context.setEatCooldownTicks(30);
         this.eatFoodSlot = -1;
         this.restoreEatHand();
      }
      return true;
   }

   private void showEatHand(ItemStack food) {
      this.savedEatMainhand = this.girl.getItemBySlot(EquipmentSlot.MAINHAND).copy();
      ItemStack shown = food.copy();
      shown.setCount(1);
      this.girl.setItemSlot(EquipmentSlot.MAINHAND, shown);
      this.eatHandOverridden = true;
      this.context.setVisualEating(true);
   }

   private void restoreEatHand() {
      if (this.eatHandOverridden) {
         this.girl.setItemSlot(EquipmentSlot.MAINHAND, this.savedEatMainhand);
         this.savedEatMainhand = ItemStack.EMPTY;
         this.eatHandOverridden = false;
      }
      this.context.setVisualEating(false);
   }

   private void performMeleeStrike(ServerLevel level, LivingEntity target) {
      this.attackCooldownTicks = MELEE_SWING_COOLDOWN_TICKS;
      this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      this.girl.doHurtTarget(level, target);
      this.girl.cycleAttackVariant();
   }

   /**
    * Player-accurate bow shot: predicts the target's movement, then solves the low ballistic arc
    * for vanilla arrow gravity instead of the old flat {@code horizontal * 0.2} upward fudge.
    * That fudge made the arrow sail over anything farther than a few blocks, which is why the
    * previous logic missed most shots.
    */
   private void shootBow(ServerLevel level, LivingEntity target) {
      ItemStack bow = this.girl.equipmentContainer().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      float power = BowItem.getPowerForTime(BOW_CHARGE_TICKS);
      double speed = Math.max(0.1, power * 3.0);
      Arrow arrow = new Arrow(level, this.girl, new ItemStack(Items.ARROW), bow);

      Vec3 eye = new Vec3(arrow.getX(), arrow.getY(), arrow.getZ());
      Vec3 targetCenter = new Vec3(target.getX(), target.getY(0.55), target.getZ());
      Vec3 targetVelocity = target.getDeltaMovement();

      // Iteratively predict where the target will be when the arrow arrives.
      double flight = eye.distanceTo(targetCenter) / speed;
      Vec3 aim = targetCenter;
      for (int i = 0; i < 6; i++) {
         aim = targetCenter.add(targetVelocity.scale(flight));
         double horizontal = Math.hypot(aim.x - eye.x, aim.z - eye.z);
         flight = horizontal / (speed * 0.985);
      }

      double dx = aim.x - eye.x;
      double dz = aim.z - eye.z;
      double horizontal = Math.hypot(dx, dz);
      double dy = aim.y - eye.y;

      if (horizontal < 0.05) {
         arrow.shoot(0.0, Math.signum(dy), 0.0, (float)speed, 0.0F);
      } else {
         double gravity = 0.05;
         double v2 = speed * speed;
         double disc = v2 * v2 - gravity * (gravity * horizontal * horizontal + 2.0 * dy * v2);
         if (disc >= 0.0) {
            // Low arc solution: tan(theta) = (v^2 - sqrt(disc)) / (g * d)
            double tan = (v2 - Math.sqrt(disc)) / (gravity * horizontal);
            double cos = 1.0 / Math.sqrt(1.0 + tan * tan);
            double sin = tan * cos;
            arrow.shoot(dx / horizontal * cos, sin, dz / horizontal * cos, (float)speed, 0.0F);
         } else {
            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            arrow.shoot(dx / len, dy / len, dz / len, (float)speed, 0.0F);
         }
      }

      level.addFreshEntity(arrow);
      this.girl.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (this.girl.getRandom().nextFloat() * 0.4F + 0.8F));
   }

   private Creeper findNearestFusingCreeper(ServerLevel level, double radius) {
      List<Creeper> creepers = level.getEntitiesOfClass(
         Creeper.class,
         this.girl.getBoundingBox().inflate(radius, 3.0, radius),
         c -> c.isAlive() && (c.getSwellDir() > 0 || c.isIgnited() || c.getSwelling(0.0F) >= 0.28F)
      );
      Creeper best = null;
      double bestSq = Double.MAX_VALUE;
      for (Creeper c : creepers) {
         double d2 = this.girl.distanceToSqr(c);
         boolean activeFuse = c.getSwellDir() > 0 || c.isIgnited();
         double limit = activeFuse ? radius : 6.6;
         if (d2 <= limit * limit && d2 < bestSq) {
            bestSq = d2;
            best = c;
         }
      }
      return best;
   }

   private Creeper findNearestAnyCreeper(ServerLevel level, double radius) {
      List<Creeper> creepers = level.getEntitiesOfClass(
         Creeper.class,
         this.girl.getBoundingBox().inflate(radius, 3.0, radius),
         LivingEntity::isAlive
      );
      Creeper best = null;
      double bestSq = Double.MAX_VALUE;
      for (Creeper c : creepers) {
         double d2 = this.girl.distanceToSqr(c);
         if (d2 <= radius * radius && d2 < bestSq) {
            bestSq = d2;
            best = c;
         }
      }
      return best;
   }

   private void stepAwayEmergencyFromCreeper(ServerLevel level, WorldQueryCache world, Creeper creeper) {
      if (!(this.girl.getMoveControl() instanceof GirlMoveControl move)) {
         return;
      }
      long now = level.getGameTime();
      boolean needNewDir = this.lockedEscapeDir == null || now >= this.escapeDirLockUntilTick;
      if (!needNewDir) {
         BlockPos checkAhead1 = BlockPos.containing(
            this.girl.getX() + this.lockedEscapeDir.x * 1.4,
            this.girl.getY(),
            this.girl.getZ() + this.lockedEscapeDir.z * 1.4
         );
         BlockPos checkAhead2 = BlockPos.containing(
            this.girl.getX() + this.lockedEscapeDir.x * 2.8,
            this.girl.getY(),
            this.girl.getZ() + this.lockedEscapeDir.z * 2.8
         );
         if (!world.isLoaded(checkAhead1) || !world.isPassable(checkAhead1) || !world.isPassable(checkAhead1.above())
            || world.hasHazardNearby(checkAhead1) || !world.isSolidSupport(checkAhead1.below())
            || !world.isPassable(checkAhead2) || !world.isSolidSupport(checkAhead2.below())) {
            needNewDir = true;
         }
      }

      if (needNewDir) {
         List<Monster> nearbyHostiles = level.getEntitiesOfClass(
            Monster.class,
            this.girl.getBoundingBox().inflate(9.0, 3.0, 9.0),
            LivingEntity::isAlive
         );
         List<Creeper> nearbyCreepers = new java.util.ArrayList<>();
         double sumX = 0.0;
         double sumZ = 0.0;
         for (Monster m : nearbyHostiles) {
            double dx = this.girl.getX() - m.getX();
            double dz = this.girl.getZ() - m.getZ();
            double d = Math.max(0.5, Math.sqrt(dx * dx + dz * dz));
            double weight;
            if (m instanceof Creeper c) {
               nearbyCreepers.add(c);
               weight = (c.getSwellDir() > 0 ? 2.5 : 1.2) / (d * d);
            } else {
               if (d > 6.0) {
                  continue;
               }
               weight = 0.6 / (d * d);
            }
            sumX += (dx / d) * weight;
            sumZ += (dz / d) * weight;
         }
         if (sumX * sumX + sumZ * sumZ < 1e-6 && creeper != null) {
            sumX = this.girl.getX() - creeper.getX();
            sumZ = this.girl.getZ() - creeper.getZ();
         }
         double len = Math.sqrt(sumX * sumX + sumZ * sumZ);
         double baseAx = len > 1e-4 ? sumX / len : 1.0;
         double baseAz = len > 1e-4 ? sumZ / len : 0.0;

         double chosenAx = baseAx;
         double chosenAz = baseAz;
         double bestScore = -Double.MAX_VALUE;
         for (int deg : new int[]{0, 35, -35, 70, -70, 105, -105, 140, -140, 175}) {
            double rad = Math.toRadians(deg);
            double rx = baseAx * Math.cos(rad) - baseAz * Math.sin(rad);
            double rz = baseAx * Math.sin(rad) + baseAz * Math.cos(rad);
            BlockPos check1 = BlockPos.containing(this.girl.getX() + rx * 1.4, this.girl.getY(), this.girl.getZ() + rz * 1.4);
            BlockPos check2 = BlockPos.containing(this.girl.getX() + rx * 2.8, this.girl.getY(), this.girl.getZ() + rz * 2.8);
            BlockPos check3 = BlockPos.containing(this.girl.getX() + rx * 4.5, this.girl.getY(), this.girl.getZ() + rz * 4.5);
            if (!world.isLoaded(check1) || !world.isPassable(check1) || !world.isPassable(check1.above())
               || world.hasHazardNearby(check1) || !world.isSolidSupport(check1.below())) {
               continue;
            }
            double minCreepSq = Double.MAX_VALUE;
            double candX = this.girl.getX() + rx * 4.0;
            double candZ = this.girl.getZ() + rz * 4.0;
            for (Creeper c : nearbyCreepers) {
               double cdx = candX - c.getX();
               double cdz = candZ - c.getZ();
               minCreepSq = Math.min(minCreepSq, cdx * cdx + cdz * cdz);
            }
            double depthBonus = (world.isPassable(check2) && world.isSolidSupport(check2.below()) ? 3.5 : -6.0)
               + (world.isPassable(check3) && world.isSolidSupport(check3.below()) ? 3.5 : -4.0);
            double score = Math.sqrt(Math.min(100.0, minCreepSq)) + depthBonus - Math.abs(deg) * 0.018;
            if (score > bestScore) {
               bestScore = score;
               chosenAx = rx;
               chosenAz = rz;
            }
         }
         this.lockedEscapeDir = new Vec3(chosenAx, 0.0, chosenAz);
         this.escapeDirLockUntilTick = now + 22L;
      }

      double tx = this.girl.getX() + this.lockedEscapeDir.x * 5.0;
      double tz = this.girl.getZ() + this.lockedEscapeDir.z * 5.0;
      this.context.setActivePathLookTarget(new Vec3(tx, this.girl.getEyeY(), tz));
      if (this.girl.isSprinting()) {
         this.escapeSprintTicks++;
      } else {
         this.escapeSprintTicks = 0;
      }
      boolean allowSprintWindow = this.girl.isSprinting() || (this.creeperEscapeUntilTick - now >= 10L);
      if (allowSprintWindow) {
         move.steerEmergencyEscape(tx, this.girl.getY(), tz, 1.12);
      } else {
         move.steerToward(tx, this.girl.getY(), tz, 1.12, false);
      }
      float escapeYaw = (float)(Mth.atan2(this.lockedEscapeDir.z, this.lockedEscapeDir.x) * (180.0 / Math.PI)) - 90.0F;
      BlockPos ahead2 = BlockPos.containing(this.girl.getX() + this.lockedEscapeDir.x * 1.8, this.girl.getY(), this.girl.getZ() + this.lockedEscapeDir.z * 1.8);
      BlockPos ahead3 = BlockPos.containing(this.girl.getX() + this.lockedEscapeDir.x * 3.4, this.girl.getY(), this.girl.getZ() + this.lockedEscapeDir.z * 3.4);
      if (this.girl.onGround()
         && this.girl.isSprinting()
         && Math.abs(Mth.wrapDegrees(escapeYaw - this.girl.getYRot())) < 32.0F
         && world.isPassable(this.girl.blockPosition().above(2))
         && world.isPassable(ahead2)
         && world.isSolidSupport(ahead2.below())
         && world.isPassable(ahead3)
         && world.isSolidSupport(ahead3.below())) {
         this.girl.performImmediateJump();
      }
   }

   private void executeSafeCombatDodge(WorldQueryCache world, LivingEntity target, float preferredFwd) {
      this.executeSafeCombatDodgeSpeed(world, target, preferredFwd, 0.95);
   }

   private void executeSafeCombatDodgeSpeed(WorldQueryCache world, LivingEntity target, float preferredFwd, double speed) {
      if (!(this.girl.getMoveControl() instanceof GirlMoveControl move)) {
         return;
      }
      if (--this.strafeHoldTicks <= 0) {
         this.strafeDir = -this.strafeDir;
         this.strafeHoldTicks = 24 + this.girl.getRandom().nextInt(16);
      }

      float[][] candidates = new float[][]{
         {preferredFwd, this.strafeDir * 0.35F},
         {preferredFwd * 0.8F, this.strafeDir * 0.75F},
         {preferredFwd * 0.8F, -this.strafeDir * 0.75F},
         {0.0F, this.strafeDir * 0.95F},
         {0.0F, -this.strafeDir * 0.95F}
      };

      for (float[] cand : candidates) {
         if (isLocalMoveSafe(world, this.girl, target.getX(), target.getZ(), cand[0], cand[1])) {
            move.steerCombatStrafe(target.getX(), target.getZ(), cand[0], cand[1], speed);
            return;
         }
      }

      move.stopMovement();
   }

   private BlockPos findSafeRetreatAnchor(ServerLevel level, LivingEntity primaryThreat) {
      BlockPos origin = this.girl.blockPosition();
      WorldQueryCache world = new WorldQueryCache(level);

      // Compute away vector from nearby threats
      Vec3 threatCentroid = Vec3.ZERO;
      int count = 0;
      List<Monster> hostiles = level.getEntitiesOfClass(Monster.class, this.girl.getBoundingBox().inflate(14.0, 5.0, 14.0), LivingEntity::isAlive);
      for (Monster m : hostiles) {
         threatCentroid = threatCentroid.add(m.position());
         count++;
      }
      if (count == 0 && primaryThreat != null) {
         threatCentroid = primaryThreat.position();
         count = 1;
      }

      Vec3 awayDir;
      if (count > 0) {
         Vec3 avg = threatCentroid.scale(1.0 / count);
         Vec3 diff = this.girl.position().subtract(avg);
         Vec3 horiz = new Vec3(diff.x, 0.0, diff.z);
         awayDir = horiz.lengthSqr() > 1e-4 ? horiz.normalize() : new Vec3(1.0, 0.0, 0.0);
      } else {
         awayDir = new Vec3(1.0, 0.0, 0.0);
      }

      // Bias toward master if master is safe and not inside the mob cluster
      Player master = this.girl.master();
      Vec3 masterDir = null;
      if (master != null && master.level() == level && this.girl.distanceToSqr(master) > 25.0) {
         Vec3 toMaster = master.position().subtract(this.girl.position());
         Vec3 horizM = new Vec3(toMaster.x, 0.0, toMaster.z);
         if (horizM.lengthSqr() > 1e-4) {
            masterDir = horizM.normalize();
         }
      }

      BlockPos best = null;
      double bestScore = -Double.MAX_VALUE;
      for (int dist : new int[]{9, 7, 12}) {
         for (int angleDeg : new int[]{0, 35, -35, 70, -70}) {
            double rad = Math.toRadians(angleDeg);
            double rx = awayDir.x * Math.cos(rad) - awayDir.z * Math.sin(rad);
            double rz = awayDir.x * Math.sin(rad) + awayDir.z * Math.cos(rad);
            int tx = Mth.floor(origin.getX() + rx * dist);
            int tz = Mth.floor(origin.getZ() + rz * dist);
            int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
            int candY = Math.abs(surfY - origin.getY()) <= 4 ? surfY : origin.getY();

            for (int dy = 1; dy >= -2; dy--) {
               BlockPos cand = new BlockPos(tx, candY + dy, tz);
               if (!world.isLoaded(cand)
                  || !world.isPassable(cand)
                  || !world.isPassable(cand.above())
                  || !world.isSolidSupport(cand.below())
                  || world.hasHazardNearby(cand)) {
                  continue;
               }
               double score = dist - Math.abs(angleDeg) * 0.05;
               if (primaryThreat != null) {
                  score += Math.sqrt(cand.distSqr(primaryThreat.blockPosition())) * 0.8;
               }
               if (masterDir != null) {
                  Vec3 cVec = new Vec3(tx - origin.getX(), 0.0, tz - origin.getZ()).normalize();
                  score += cVec.dot(masterDir) * 3.0;
               }
               if (score > bestScore) {
                  bestScore = score;
                  best = cand.immutable();
               }
            }
         }
      }
      return best;
   }

   private static boolean isLocalMoveSafe(
      WorldQueryCache world, GirlEntity girl, double faceX, double faceZ, float fwdInput, float sideInput
   ) {
      double dx = faceX - girl.getX();
      double dz = faceZ - girl.getZ();
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 1e-4) {
         return false;
      }
      double fx = dx / len;
      double fz = dz / len;
      // In Minecraft yaw: right vector relative to forward (fx, fz) is (-fz, fx) or (fz, -fx) depending on xxa sign.
      // Let's check both ±1.2m around the step direction:
      // In MC moveRelative: xxa > 0 moves left (counter-clockwise from forward): left = (fz, -fx).
      double vx = fx * fwdInput + fz * sideInput;
      double vz = fz * fwdInput - fx * sideInput;
      double vLen = Math.sqrt(vx * vx + vz * vz);
      if (vLen < 1e-4) {
         return true;
      }
      vx /= vLen;
      vz /= vLen;

      BlockPos probe = BlockPos.containing(girl.getX() + vx * 1.25, girl.getY() + 0.1, girl.getZ() + vz * 1.25);
      if (!world.isLoaded(probe) || !world.isPassable(probe) || !world.isPassable(probe.above()) || world.hasHazardNearby(probe)) {
         return false;
      }
      // Require solid floor within 1 block drop (never dodge off a >= 2 block drop or cliff!)
      return world.isSolidSupport(probe.below()) || world.isSolidSupport(probe.below(2));
   }

   private static double estimateEnemyMeleeReach(LivingEntity target) {
      return Math.max(2.15, target.getBbWidth() * 1.5 + 1.25);
   }

   private static boolean isEnemyClosingIn(LivingEntity target, GirlEntity girl) {
      Vec3 vel = target.getDeltaMovement();
      if (vel.horizontalDistanceSqr() < 0.001) {
         return false;
      }
      Vec3 toGirl = girl.position().subtract(target.position());
      return vel.x * toGirl.x + vel.z * toGirl.z > 0.0;
   }

   private static Direction horizontalDirectionToward(BlockPos from, BlockPos to) {
      int dx = to.getX() - from.getX();
      int dz = to.getZ() - from.getZ();
      if (Math.abs(dx) >= Math.abs(dz)) {
         return dx >= 0 ? Direction.EAST : Direction.WEST;
      }
      return dz >= 0 ? Direction.SOUTH : Direction.NORTH;
   }
}
