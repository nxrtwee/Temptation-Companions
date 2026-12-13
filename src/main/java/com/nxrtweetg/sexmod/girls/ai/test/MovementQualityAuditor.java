package com.nxrtweetg.sexmod.girls.ai.test;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Strict per-tick perception &amp; kinematics auditor for {@link GirlEntity}.
 *
 * <p>Records detailed movement, sprint, jump, torso/head orientation, and action-aim telemetry on
 * {@code runServer} and flags player-visible defects:
 * <ol>
 *   <li>Inhuman sprints (1-tick flickers, stationary sprinting, sharp-turn/backward sprints)</li>
 *   <li>Pointless jumps (stationary jumps, ceiling head-bonks, flat-ground hops without purpose)</li>
 *   <li>Pointless spins / state-reset flip-flops (sudden snaps, 90+ deg turn-and-revert, back-turned combat)</li>
 *   <li>Inhuman movement (abnormal ground speed, velocity jitter reversals, micro-teleports)</li>
 *   <li>Missing head turns when attacking mobs, placing blocks, or mining blocks</li>
 * </ol>
 */
public final class MovementQualityAuditor {
   public enum DefectKind {
      INHUMAN_SPRINT,
      POINTLESS_JUMP,
      POINTLESS_SPIN,
      INHUMAN_MOVEMENT,
      MISSING_HEAD_TURN
   }

   public record Defect(int tick, DefectKind kind, String detail) {
   }

   public record AuditReport(
      int totalTicks,
      int sprintTicks,
      int jumpCount,
      int swingCount,
      double maxHorizSpeed,
      double maxHeadYawStepDeg,
      double maxBodyYawStepDeg,
      double avgActionAimErrorDeg,
      int actionAimSamples,
      List<Defect> defects,
      List<String> timelineSamples
   ) {
      public boolean clean() {
         return this.defects.isEmpty();
      }
   }

   private final List<Defect> defects = new ArrayList<>();
   private final List<String> timelineSamples = new ArrayList<>();

   private boolean hasPrev;
   private Vec3 prevPos = Vec3.ZERO;
   private Vec3 prevMoveVec = Vec3.ZERO;
   private boolean prevOnGround = true;
   private boolean prevSprinting;
   private int currentSprintStreak;
   private int sprintToggleCountWindow;
   private final Deque<Integer> sprintToggleTicks = new ArrayDeque<>();

   private float prevHeadYaw;
   private float prevBodyYaw;
   private float prevHeadPitch;
   private int prevYawTurnSign;
   private float accumulatedTurnAngle;
   private int turnStartTick;

   private final Deque<Integer> velocityReversalTicks = new ArrayDeque<>();
   private int backTurnedCombatTicks;
   private int lowSpeedSprintTicks;

   private BlockPos prevWorldTarget;
   private int worldTargetAge;
   private int prevTargetEntityId = -1;
   private int combatTargetAge;
   private int prevSwingTick = -100;

   // Telemetry counters
   private int totalTicks;
   private int sprintTicks;
   private int jumpCount;
   private int swingCount;
   private double maxHorizSpeed;
   private double maxHeadYawStepDeg;
   private double maxBodyYawStepDeg;
   private double sumActionAimErrorDeg;
   private int actionAimSamples;

   public void sampleTick(ServerLevel level, GirlEntity girl, int tick) {
      if (girl == null || !girl.isAlive()) {
         return;
      }
      this.totalTicks++;

      Vec3 pos = girl.position();
      float headYaw = Mth.wrapDegrees(girl.yHeadRot);
      float bodyYaw = Mth.wrapDegrees(girl.yBodyRot);
      float headPitch = girl.getXRot();
      boolean onGround = girl.onGround();
      boolean sprinting = girl.isSprinting();
      boolean swinging = girl.isSwinging();
      GirlActivity activity = girl.activity();
      String taskId = girl.aiBrain().context().activeTaskId();
      BlockPos worldTarget = girl.aiBrain().context().activeWorldTarget();
      LivingEntity combatTarget = girl.getTarget();

      if (worldTarget == null || !worldTarget.equals(this.prevWorldTarget)) {
         this.prevWorldTarget = worldTarget != null ? worldTarget.immutable() : null;
         this.worldTargetAge = 0;
      } else {
         this.worldTargetAge++;
      }

      int targetId = combatTarget != null ? combatTarget.getId() : -1;
      if (targetId != this.prevTargetEntityId) {
         this.prevTargetEntityId = targetId;
         this.combatTargetAge = 0;
      } else {
         this.combatTargetAge++;
      }

      boolean swingStarted = girl.lastSwingTick() != this.prevSwingTick && girl.ticksSinceLastSwing() <= 1;
      this.prevSwingTick = girl.lastSwingTick();
      if (swingStarted) {
         this.swingCount++;
      }

      if (sprinting) {
         this.sprintTicks++;
      }

      if (!this.hasPrev) {
         this.hasPrev = true;
         this.prevPos = pos;
         this.prevOnGround = onGround;
         this.prevSprinting = sprinting;
         this.prevHeadYaw = headYaw;
         this.prevBodyYaw = bodyYaw;
         this.prevHeadPitch = headPitch;
         return;
      }

      double dx = pos.x - this.prevPos.x;
      double dy = pos.y - this.prevPos.y;
      double dz = pos.z - this.prevPos.z;
      double horizMove = Math.sqrt(dx * dx + dz * dz);
      this.maxHorizSpeed = Math.max(this.maxHorizSpeed, horizMove);

      float headYawDelta = Mth.wrapDegrees(headYaw - this.prevHeadYaw);
      float bodyYawDelta = Mth.wrapDegrees(bodyYaw - this.prevBodyYaw);
      this.maxHeadYawStepDeg = Math.max(this.maxHeadYawStepDeg, Math.abs(headYawDelta));
      this.maxBodyYawStepDeg = Math.max(this.maxBodyYawStepDeg, Math.abs(bodyYawDelta));

      // 1. Inhuman Sprint Checks
      if (sprinting != this.prevSprinting) {
         this.sprintToggleTicks.addLast(tick);
         while (!this.sprintToggleTicks.isEmpty() && tick - this.sprintToggleTicks.peekFirst() > 16) {
            this.sprintToggleTicks.pollFirst();
         }
         if (!sprinting && !girl.isInWater() && this.currentSprintStreak > 0 && this.currentSprintStreak <= 2) {
            this.recordDefect(tick, DefectKind.INHUMAN_SPRINT,
               "Micro-sprint flicker lasting only " + this.currentSprintStreak + " ticks in task=" + taskId);
         }
         if (this.sprintToggleTicks.size() >= 4) {
            this.recordDefect(tick, DefectKind.INHUMAN_SPRINT,
               "Sprint toggled " + this.sprintToggleTicks.size() + " times within 16 ticks in task=" + taskId);
            this.sprintToggleTicks.clear();
         }
         this.currentSprintStreak = sprinting ? 1 : 0;
      } else if (sprinting) {
         this.currentSprintStreak++;
      }

      if (sprinting && onGround) {
         if (horizMove < 0.075) {
            this.lowSpeedSprintTicks++;
            if (this.lowSpeedSprintTicks >= 3) {
               this.recordDefect(tick, DefectKind.INHUMAN_SPRINT,
                  String.format("Sprinting while nearly stationary (speed=%.3f) in task=%s", horizMove, taskId));
            }
         } else {
            this.lowSpeedSprintTicks = 0;
         }
         if (Math.abs(bodyYawDelta) > 40.0F) {
            this.recordDefect(tick, DefectKind.INHUMAN_SPRINT,
               String.format("Sprinting during sharp body snap (dBody=%.1f deg) in task=%s", bodyYawDelta, taskId));
         }
         if (horizMove > 0.08) {
            double moveYaw = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
            double off = Math.abs(Mth.wrapDegrees((float)moveYaw - bodyYaw));
            if (off > 65.0) {
               this.recordDefect(tick, DefectKind.INHUMAN_SPRINT,
                  String.format("Sprinting sideways/backward (bodyMoveOffset=%.1f deg) in task=%s", off, taskId));
            }
         }
      } else {
         this.lowSpeedSprintTicks = 0;
      }

      // 2. Pointless Jump Checks
      if (this.prevOnGround && !onGround && dy > 0.25 && girl.hurtTime == 0) {
         this.jumpCount++;
         BlockPos feet = girl.blockPosition();
         boolean hasCeilingBonk = !level.getBlockState(feet.above(2)).getCollisionShape(level, feet.above(2)).isEmpty();
         boolean inCombat = activity == GirlActivity.COMBAT_MELEE
            || activity == GirlActivity.COMBAT_BOW
            || "smart_combat".equals(taskId);
         boolean swimmingOrClimbing = girl.isInWater() || girl.isInLava() || girl.onClimbable();
         var routeStep = girl.aiBrain().routeExecutor().currentStep();
         boolean plannedVerticalStep = routeStep != null
            && (routeStep.type() == com.nxrtweetg.sexmod.girls.ai.navigation.MoveType.PILLAR_UP
               || routeStep.type() == com.nxrtweetg.sexmod.girls.ai.navigation.MoveType.STEP_UP
               || routeStep.type() == com.nxrtweetg.sexmod.girls.ai.navigation.MoveType.MINE_THROUGH);
         boolean hasStepOrGapAhead = this.hasStepOrGapNear(level, feet, dx, dz);

         if (hasCeilingBonk && !swimmingOrClimbing) {
            this.recordDefect(tick, DefectKind.POINTLESS_JUMP,
               "Jumped directly into a 2-high ceiling at " + feet.toShortString() + " task=" + taskId);
         } else if (horizMove < 0.025 && !inCombat && !swimmingOrClimbing && !plannedVerticalStep && worldTarget == null) {
            this.recordDefect(tick, DefectKind.POINTLESS_JUMP,
               String.format("Stationary pointless jump (horizMove=%.3f, dy=%.3f) in task=%s", horizMove, dy, taskId));
         } else if (!inCombat && !swimmingOrClimbing && !plannedVerticalStep && !hasStepOrGapAhead && worldTarget == null && !girl.aiBrain().routeExecutor().hasActiveRoute()) {
            this.recordDefect(tick, DefectKind.POINTLESS_JUMP,
               String.format("Unmotivated flat-ground jump outside route/combat at %s task=%s", feet.toShortString(), taskId));
         }
      }

      // 3. Pointless Spin / Flip-Flop Checks
      if (tick > 3 && girl.hurtTime == 0) {
         if (Math.abs(headYawDelta) > 52.0F) {
            this.recordDefect(tick, DefectKind.POINTLESS_SPIN,
               String.format("Sudden head yaw snap %.1f deg in 1 tick (task=%s)", headYawDelta, taskId));
         }
         if (Math.abs(bodyYawDelta) > 46.0F) {
            this.recordDefect(tick, DefectKind.POINTLESS_SPIN,
               String.format("Sudden body yaw snap %.1f deg in 1 tick (task=%s)", bodyYawDelta, taskId));
         }

         int turnSign = Math.abs(bodyYawDelta) > 12.0F ? (bodyYawDelta > 0.0F ? 1 : -1) : 0;
         if (turnSign != 0) {
            if (this.prevYawTurnSign != 0 && turnSign != this.prevYawTurnSign && Math.abs(this.accumulatedTurnAngle) > 85.0F && tick - this.turnStartTick <= 10) {
               this.recordDefect(tick, DefectKind.POINTLESS_SPIN,
                  String.format("Body orientation flip-flop: turned %.1f deg then snapped back %.1f deg within %d ticks (task=%s)",
                     this.accumulatedTurnAngle, bodyYawDelta, tick - this.turnStartTick, taskId));
               this.accumulatedTurnAngle = bodyYawDelta;
               this.turnStartTick = tick;
            } else if (turnSign == this.prevYawTurnSign) {
               this.accumulatedTurnAngle += bodyYawDelta;
            } else {
               this.accumulatedTurnAngle = bodyYawDelta;
               this.turnStartTick = tick;
            }
            this.prevYawTurnSign = turnSign;
         } else if (tick - this.turnStartTick > 14) {
            this.accumulatedTurnAngle = 0.0F;
            this.prevYawTurnSign = 0;
         }
      }

      if ((activity == GirlActivity.COMBAT_MELEE || activity == GirlActivity.COMBAT_BOW) && combatTarget != null && combatTarget.isAlive() && this.combatTargetAge >= 4) {
         double desiredYaw = Math.toDegrees(Math.atan2(combatTarget.getZ() - pos.z, combatTarget.getX() - pos.x)) - 90.0;
         float bodyOff = Math.abs(Mth.wrapDegrees((float)desiredYaw - bodyYaw));
         if (bodyOff > 105.0F) {
            this.backTurnedCombatTicks++;
            if (this.backTurnedCombatTicks >= 4) {
               this.recordDefect(tick, DefectKind.POINTLESS_SPIN,
                  String.format("Back turned toward combat target (bodyOff=%.1f deg) for %d ticks", bodyOff, this.backTurnedCombatTicks));
            }
         } else {
            this.backTurnedCombatTicks = 0;
         }
      } else {
         this.backTurnedCombatTicks = 0;
      }

      // 4. Inhuman Movement Checks
      if (tick > 2 && girl.hurtTime == 0) {
         if (horizMove > 0.90) {
            this.recordDefect(tick, DefectKind.INHUMAN_MOVEMENT,
               String.format("Teleport-like displacement %.3f blocks in 1 tick (task=%s)", horizMove, taskId));
         } else if (onGround && horizMove > 0.44) {
            this.recordDefect(tick, DefectKind.INHUMAN_MOVEMENT,
               String.format("Abnormal ground speed %.3f blocks/tick (task=%s)", horizMove, taskId));
         }

         Vec3 curMove = new Vec3(dx, 0.0, dz);
         if (horizMove > 0.06 && this.prevMoveVec.lengthSqr() > 0.0036) {
            double dot = curMove.normalize().dot(this.prevMoveVec.normalize());
            if (dot < -0.55) {
               this.velocityReversalTicks.addLast(tick);
               while (!this.velocityReversalTicks.isEmpty() && tick - this.velocityReversalTicks.peekFirst() > 14) {
                  this.velocityReversalTicks.pollFirst();
               }
               if (this.velocityReversalTicks.size() >= 3) {
                  this.recordDefect(tick, DefectKind.INHUMAN_MOVEMENT,
                     "Rapid back-and-forth movement oscillation (" + this.velocityReversalTicks.size() + " reversals in 14 ticks) in task=" + taskId);
                  this.velocityReversalTicks.clear();
               }
            }
         }
         if (horizMove > 0.03) {
            this.prevMoveVec = curMove;
         }
      }

      // 5. Missing Head Turn on Attack / Place / Break
      boolean eatingFood = "eat_safe_food".equals(taskId)
         || ((activity == GirlActivity.NONE) && combatTarget == null && worldTarget == null && swinging && girl.getHealth() < girl.getMaxHealth());
      if (!eatingFood) {
         if (worldTarget != null && (swingStarted || girl.aiBrain().routeExecutor().blockExecutor().isActivelyBreaking())) {
            this.checkHeadAim(tick, girl, worldTarget.getX() + 0.5, worldTarget.getY() + 0.5, worldTarget.getZ() + 0.5,
               this.worldTargetAge, 40.0F, 42.0F, "block_action(" + worldTarget.toShortString() + ")");
         } else if ((activity == GirlActivity.COMBAT_MELEE || activity == GirlActivity.COMBAT_BOW)
            && combatTarget != null
            && combatTarget.isAlive()
            && (swingStarted || activity == GirlActivity.COMBAT_BOW)) {
            this.checkHeadAim(tick, girl, combatTarget.getX(), combatTarget.getEyeY(), combatTarget.getZ(),
               this.combatTargetAge, 42.0F, 46.0F, "combat_attack(" + combatTarget.getType().toShortString() + ")");
         }
      }

      if (tick % 10 == 0 || swingStarted) {
         this.timelineSamples.add(String.format(
            "t=%d pos=(%.2f,%.2f,%.2f) v=%.3f sprint=%s ground=%s head=(%.1f,%.1f) body=%.1f act=%s task=%s",
            tick, pos.x, pos.y, pos.z, horizMove, sprinting, onGround, headYaw, headPitch, bodyYaw, activity.id(), taskId
         ));
      }

      this.prevPos = pos;
      this.prevOnGround = onGround;
      this.prevSprinting = sprinting;
      this.prevHeadYaw = headYaw;
      this.prevBodyYaw = bodyYaw;
      this.prevHeadPitch = headPitch;
   }

   private void checkHeadAim(
      int tick,
      GirlEntity girl,
      double tx,
      double ty,
      double tz,
      int targetAgeTicks,
      float maxYawErr,
      float maxPitchErr,
      String actionLabel
   ) {
      Vec3 eye = girl.getEyePosition();
      double dx = tx - eye.x;
      double dy = ty - eye.y;
      double dz = tz - eye.z;
      double horiz = Math.sqrt(dx * dx + dz * dz);
      if (horiz < 1e-4 && Math.abs(dy) < 1e-4) {
         return;
      }
      float desiredYaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
      float desiredPitch = (float)(-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
      float yawErr = Math.abs(Mth.wrapDegrees(desiredYaw - girl.yHeadRot));
      float pitchErr = Math.abs(desiredPitch - girl.getXRot());
      double totalErr = Math.sqrt(yawErr * yawErr + pitchErr * pitchErr);
      this.sumActionAimErrorDeg += totalErr;
      this.actionAimSamples++;

      // Allow 2 ticks for initial organic saccade turn on a brand new target
      if (targetAgeTicks >= 2 && (yawErr > maxYawErr || pitchErr > maxPitchErr)) {
         this.recordDefect(tick, DefectKind.MISSING_HEAD_TURN,
            String.format("Head not turned during %s: yawErr=%.1f (head=%.1f vs want=%.1f), pitchErr=%.1f (pitch=%.1f vs want=%.1f)",
               actionLabel, yawErr, girl.yHeadRot, desiredYaw, pitchErr, girl.getXRot(), desiredPitch));
      }
   }

   private boolean hasStepOrGapNear(ServerLevel level, BlockPos feet, double dx, double dz) {
      if (Math.abs(dx) < 0.01 && Math.abs(dz) < 0.01) {
         return false;
      }
      int sx = (int)Math.signum(dx);
      int sz = (int)Math.signum(dz);
      for (int r = 1; r <= 2; r++) {
         BlockPos ahead = feet.offset(sx * r, 0, sz * r);
         if (!level.getBlockState(ahead).getCollisionShape(level, ahead).isEmpty()) {
            return true;
         }
         if (level.getBlockState(ahead.below()).getCollisionShape(level, ahead.below()).isEmpty()) {
            return true;
         }
      }
      return false;
   }

   private void recordDefect(int tick, DefectKind kind, String detail) {
      // Avoid spamming identical defect kinds on consecutive ticks
      if (!this.defects.isEmpty()) {
         Defect last = this.defects.get(this.defects.size() - 1);
         if (last.kind() == kind && tick - last.tick() <= 3) {
            return;
         }
      }
      this.defects.add(new Defect(tick, kind, detail));
      SexmodMod.LOGGER.warn("[AUDIT][{}] t={}: {}", kind, tick, detail);
   }

   public AuditReport finish() {
      double avgAim = this.actionAimSamples > 0 ? this.sumActionAimErrorDeg / this.actionAimSamples : 0.0;
      return new AuditReport(
         this.totalTicks,
         this.sprintTicks,
         this.jumpCount,
         this.swingCount,
         this.maxHorizSpeed,
         this.maxHeadYawStepDeg,
         this.maxBodyYawStepDeg,
         avgAim,
         this.actionAimSamples,
         List.copyOf(this.defects),
         List.copyOf(this.timelineSamples)
      );
   }
}
