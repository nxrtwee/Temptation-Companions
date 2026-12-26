package com.nxrtweetg.sexmod.girls.ai.movement;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.look.GirlGazeDirector;
import com.nxrtweetg.sexmod.girls.ai.navigation.MoveType;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathStep;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Executes a planned {@link PathResult} step-by-step with Minecraft-style bunny-hopping,
 * 1-3 block parkour jumps, bridging, pillaring, door opening, mining, and stuck recovery.
 */
public final class RouteExecutor {
   public enum Status {
      IDLE,
      MOVING,
      ARRIVED,
      NEED_CHEAP_BLOCKS,
      STUCK_REPATH
   }

   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final BlockActionExecutor blockExecutor = new BlockActionExecutor();

   private List<PathStep> steps = List.of();
   private int index;
   private int stepTicks;
   private int breakSubIndex;
   private boolean parkourLaunched;
   private boolean bridgePlaced;
   private boolean pillarPlaced;
   private boolean activelySwimmingHorizontally;
   private boolean climbingWaterfall;
   private int swimModeTicks;
   private Vec3 lastProgressPos = Vec3.ZERO;
   private int stalledTicks;

   public RouteExecutor(GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
   }

   public void setRoute(PathResult result) {
      this.clearRoute();
      if (result == null || !result.hasSteps()) {
         return;
      }
      this.steps = result.steps();
      this.index = 0;
      this.lastProgressPos = this.girl.position();
      this.context.setPathingBusy(true);
   }

   public boolean hasActiveRoute() {
      return this.steps != null && this.index < this.steps.size();
   }

   public PathStep currentStep() {
      return this.hasActiveRoute() ? this.steps.get(this.index) : null;
   }

   public void clearRoute() {
      this.blockExecutor.resetBreak(this.girl);
      this.steps = List.of();
      this.index = 0;
      this.stepTicks = 0;
      this.breakSubIndex = 0;
      this.parkourLaunched = false;
      this.bridgePlaced = false;
      this.pillarPlaced = false;
      this.activelySwimmingHorizontally = false;
      this.climbingWaterfall = false;
      this.swimModeTicks = 0;
      this.stalledTicks = 0;
      if (!this.girl.isInWater() && (this.girl.isSwimming() || this.girl.getPose() == Pose.SWIMMING)) {
         this.girl.setSwimming(false);
         this.girl.setPose(Pose.STANDING);
      }
      this.context.setActivePathLookTarget(null);
      this.context.setPathingBusy(false);
   }

   public boolean isWaterNavControlled() {
      return this.hasActiveRoute() && this.currentStep().type() == MoveType.SWIM;
   }

   public boolean isActivelySwimmingHorizontally() {
      return this.activelySwimmingHorizontally && this.hasActiveRoute() && this.currentStep().type() == MoveType.SWIM;
   }

   public boolean isClimbingWaterfall() {
      return this.climbingWaterfall && this.hasActiveRoute() && this.currentStep().type() == MoveType.SWIM;
   }

   private boolean hasMoreHorizontalSwimAhead() {
      if (this.steps == null) {
         return false;
      }
      int end = Math.min(this.steps.size(), this.index + 3);
      int count = 0;
      for (int i = this.index; i < end; i++) {
         PathStep s = this.steps.get(i);
         if (s.type() == MoveType.SWIM && s.to().getY() == s.from().getY()) {
            count++;
         } else {
            break;
         }
      }
      return count >= 2;
   }

   private void exitSwimStateIfNeeded() {
      this.activelySwimmingHorizontally = false;
      this.climbingWaterfall = false;
      this.swimModeTicks = 0;
      if (this.girl.isSwimming() || this.girl.getPose() == Pose.SWIMMING) {
         this.girl.setSwimming(false);
         this.girl.setPose(Pose.STANDING);
      }
   }

   public Status tick(ServerLevel level, double speedMultiplier) {
      return this.tick(level, speedMultiplier, true);
   }

   public Status tick(ServerLevel level, double speedMultiplier, boolean allowDistanceSprintHop) {
      if (!this.hasActiveRoute()) {
         this.exitSwimStateIfNeeded();
         return Status.IDLE;
      }

      PathStep step = this.steps.get(this.index);
      if (step.type() != MoveType.SWIM) {
         this.exitSwimStateIfNeeded();
      }
      this.stepTicks++;
      // Pure-pursuit horizon gaze: look 4.5-6.0 blocks ahead along the path at EXACT eye level
      // (never down at the immediate block center or floor!)
      Vec3 gazeAhead = this.computePathGazeTarget();
      this.context.setActivePathLookTarget(gazeAhead);

      GirlMoveControl moveControl = (GirlMoveControl)this.girl.getMoveControl();

      if (step.type() != MoveType.MINE_THROUGH) {
         if (this.girl.position().distanceToSqr(this.lastProgressPos) > 0.03) {
            this.lastProgressPos = this.girl.position();
            this.stalledTicks = 0;
         } else if (++this.stalledTicks > 48) {
            this.context.blacklistEdge(step.from(), step.to(), level.getGameTime(), 180);
            this.clearRoute();
            return Status.STUCK_REPATH;
         }
      }

      switch (step.type()) {
         case SWIM -> {
            this.openPassableDoors(level, step.to());
            Vec3 target = Vec3.atBottomCenterOf(step.to());
            double horizSqr = horizDistSqr(this.girl.position(), target);

            boolean verticalUp = step.to().getY() > step.from().getY();
            boolean divingDown = step.to().getY() < step.from().getY();
            boolean toIsWater = level.getFluidState(step.to()).is(FluidTags.WATER);
            boolean toBelowIsWater = level.getFluidState(step.to().below()).is(FluidTags.WATER);
            boolean inWaterNow = this.girl.isInWater();

            if (verticalUp) {
               // Climb vertical water columns / waterfalls cleanly outside swim pose
               this.activelySwimmingHorizontally = false;
               this.climbingWaterfall = true;
               this.swimModeTicks = 0;
               this.girl.setSwimming(false);
               if (this.girl.getPose() == Pose.SWIMMING) {
                  this.girl.setPose(Pose.STANDING);
               }
               this.girl.setSprinting(false);
               if (inWaterNow) {
                  // A real upward impulse each tick: vanilla tunables and flowing-water currents used
                  // to cancel out the climb, leaving her bobbing at the bottom of the column.
                  this.girl.getJumpControl().jump();
                  Vec3 climb = this.girl.getDeltaMovement();
                  this.girl.setDeltaMovement(climb.x, Math.max(climb.y, 0.30), climb.z);
               }
               moveControl.steerWater(target.x, target.y, target.z, speedMultiplier, false, true);
            } else if (!divingDown && inWaterNow && (toIsWater || toBelowIsWater)) {
               boolean deepWater = toBelowIsWater || level.getFluidState(step.to().above()).is(FluidTags.WATER);
               boolean enterOrStaySwim = this.activelySwimmingHorizontally
                  || this.hasMoreHorizontalSwimAhead()
                  || this.girl.isUnderWater()
                  || deepWater;
               if (enterOrStaySwim) {
                  this.activelySwimmingHorizontally = true;
                  this.climbingWaterfall = false;
                  this.swimModeTicks++;
                  this.girl.setSprinting(true);
                  this.girl.setSwimming(true);
                  this.girl.setPose(Pose.SWIMMING);
                  double swimDepthY = toIsWater ? target.y + 0.05 : target.y - 0.55;
                  moveControl.steerWater(target.x, swimDepthY, target.z, speedMultiplier, true, false);
               } else {
                  this.exitSwimStateIfNeeded();
                  moveControl.steerWater(target.x, target.y, target.z, speedMultiplier, false, false);
               }
            } else {
               this.exitSwimStateIfNeeded();
               if (inWaterNow) {
                  if (!divingDown && !toIsWater && !toBelowIsWater) {
                     this.girl.getJumpControl().jump();
                  }
                  moveControl.steerWater(target.x, target.y, target.z, speedMultiplier, false, false);
               } else {
                  moveControl.steerToward(target.x, target.y, target.z, speedMultiplier, false);
               }
            }

            double yTol = verticalUp ? 0.85 : 1.15;
            if (horizSqr <= (verticalUp ? 0.64 : 0.52) && Math.abs(this.girl.getY() - step.to().getY()) <= yTol) {
               this.advanceStep();
            }
         }
         case WALK, STEP_UP, STEP_DOWN, CLIMB -> {
            this.openPassableDoors(level, step.to());
            Vec3 target = Vec3.atBottomCenterOf(step.to());
            double horizSqr = horizDistSqr(this.girl.position(), target);

            if (step.type() == MoveType.CLIMB) {
               if (step.to().getY() > this.girl.getBlockY()) {
                  this.girl.getJumpControl().jump();
                  if (this.girl.onClimbable()) {
                     Vec3 v = this.girl.getDeltaMovement();
                     this.girl.setDeltaMovement(v.x, 0.24, v.z);
                  }
               } else if (this.girl.onClimbable() && step.to().getY() < this.girl.getBlockY()) {
                  Vec3 v = this.girl.getDeltaMovement();
                  this.girl.setDeltaMovement(v.x, Math.min(v.y, -0.14), v.z);
               }
            } else if (step.type() == MoveType.STEP_UP && (this.girl.onGround() || this.girl.isInWater()) && horizSqr < 1.8 && this.girl.getY() < step.to().getY() - 0.1) {
               float stepYaw = (float)(Mth.atan2(target.z - this.girl.getZ(), target.x - this.girl.getX()) * (180.0 / Math.PI)) - 90.0F;
               if (Math.abs(Mth.wrapDegrees(stepYaw - this.girl.getYRot())) < 50.0F) {
                  this.girl.getJumpControl().jump();
               }
            }

            if (step.type() == MoveType.STEP_UP && this.girl.isInWater()) {
               moveControl.steerWater(target.x, target.y + 0.35, target.z, speedMultiplier, false, true);
            } else {
               boolean sprint = allowDistanceSprintHop && this.shouldSprintStep(level, step);
               // Pure-pursuit steering: for flat WALK sequences, aim smoothly along the path 2-3 blocks ahead
               // instead of whipping left/right into every individual 1-block grid center!
               Vec3 steerTarget = step.type() == MoveType.WALK ? this.computePurePursuitTarget(level, target, sprint) : target;
               moveControl.steerToward(steerTarget.x, steerTarget.y, steerTarget.z, speedMultiplier, sprint);
            }

            double yTol = step.type() == MoveType.CLIMB ? 0.35 : 0.90;
            // Generous pass-through radius on flat WALK eliminates overshoot whips when running/sprinting
            double advanceSq = step.type() == MoveType.WALK ? (this.girl.isSprinting() ? 0.72 : 0.56) : 0.36;
            if (horizSqr <= advanceSq && Math.abs(this.girl.getY() - step.to().getY()) <= yTol) {
               this.advanceStep();
            }
         }
         case PARKOUR_JUMP -> {
            Vec3 fromCenter = Vec3.atBottomCenterOf(step.from());
            Vec3 toCenter = Vec3.atBottomCenterOf(step.to());
            Vec3 dir = new Vec3(toCenter.x - fromCenter.x, 0.0, toCenter.z - fromCenter.z);
            double totalGap = dir.horizontalDistance();
            Vec3 normDir = totalGap > 1e-4 ? dir.scale(1.0 / totalGap) : new Vec3(0.0, 0.0, 1.0);

            if (!this.parkourLaunched) {
               // Look forward across the gap at eye level — NEVER straight down at the floor!
               this.context.setActivePathLookTarget(new Vec3(
                  this.girl.getX() + normDir.x * 5.0,
                  this.girl.getEyeY() - 0.06,
                  this.girl.getZ() + normDir.z * 5.0
               ));
               // Wait until right near the front edge of takeoff block so 3-block gaps clear cleanly
               Vec3 takeoffEdge = fromCenter.add(normDir.scale(0.36));
               double distToTakeoff = horizDistSqr(this.girl.position(), takeoffEdge);
               double progressAlongJump = (this.girl.getX() - fromCenter.x) * normDir.x + (this.girl.getZ() - fromCenter.z) * normDir.z;

               // Aim toward takeoff front edge first so we jump right near the lip (avoid premature sprint flicker after bridges)
               Vec3 steerPos = progressAlongJump < 0.25 ? takeoffEdge : toCenter;
               boolean approachSprint = totalGap >= 2.5 || this.girl.isSprinting();
               moveControl.steerToward(steerPos.x, steerPos.y, steerPos.z, Math.max(1.08, speedMultiplier), approachSprint);

               double minProgress = totalGap >= 2.5 ? 0.30 : 0.20;
               if (this.girl.onGround() && (progressAlongJump >= minProgress || (progressAlongJump >= 0.22 && distToTakeoff < 0.04))) {
                  float jumpYaw = (float)(Mth.atan2(normDir.z, normDir.x) * (180.0 / Math.PI)) - 90.0F;
                  this.girl.setYRot(jumpYaw);
                  moveControl.startParkourSprint();
                  if (this.girl.getJumpControl() instanceof GirlJumpControl jc) {
                     jc.clearJump();
                  }
                  this.girl.performImmediateJump();
                  if (totalGap >= 2.5) {
                     double v = Math.min(0.42, 0.31 + (totalGap - 2.0) * 0.055);
                     this.girl.setDeltaMovement(normDir.x * v, this.girl.getDeltaMovement().y, normDir.z * v);
                  }
                  this.parkourLaunched = true;
                  this.stepTicks = 0;
               }
            } else {
               moveControl.steerToward(toCenter.x, toCenter.y, toCenter.z, speedMultiplier, true);
               if (!this.girl.onGround()) {
                  Vec3 toDir = new Vec3(toCenter.x - this.girl.getX(), 0.0, toCenter.z - this.girl.getZ());
                  double rem = toDir.horizontalDistance();
                  if (rem > 0.45) {
                     Vec3 norm = toDir.scale(1.0 / rem);
                     Vec3 cur = this.girl.getDeltaMovement();
                     double minAir = totalGap >= 2.5 ? 0.36 : 0.26;
                     double airSpeed = Math.clamp(0.24 + rem * 0.08, minAir, 0.41);
                     this.girl.setDeltaMovement(
                        Mth.lerp(0.55, cur.x, norm.x * airSpeed),
                        cur.y,
                        Mth.lerp(0.55, cur.z, norm.z * airSpeed)
                     );
                  } else {
                     Vec3 cur = this.girl.getDeltaMovement();
                     this.girl.setDeltaMovement(cur.x * 0.55, cur.y, cur.z * 0.55);
                  }
               }
               if (this.stepTicks >= 3 && this.girl.onGround() && horizDistSqr(this.girl.position(), toCenter) <= 0.72 && Math.abs(this.girl.getY() - step.to().getY()) <= 0.90) {
                  this.advanceStep();
               } else if (this.stepTicks > 40) {
                  this.context.blacklistEdge(step.from(), step.to(), level.getGameTime(), 200);
                  this.clearRoute();
                  return Status.STUCK_REPATH;
               }
            }
         }
         case BRIDGE -> {
            BlockPos placePos = step.placeTarget();
            Vec3 fromCenter = Vec3.atBottomCenterOf(step.from());
            Vec3 toCenter = Vec3.atBottomCenterOf(step.to());

            if (!this.bridgePlaced && placePos != null) {
               this.context.setWorldTargetWithHold(placePos, 4);
               if (horizDistSqr(this.girl.position(), fromCenter) > 0.36) {
                  moveControl.steerToward(fromCenter.x, fromCenter.y, fromCenter.z, 0.85, false);
                  return Status.MOVING;
               }
               moveControl.stopMovement();
               if (this.stepTicks <= 3
                  && !GirlGazeDirector.isHeadAimedAt(this.girl, placePos.getX() + 0.5, placePos.getY() + 0.5, placePos.getZ() + 0.5, 36.0F, 90.0F)) {
                  return Status.MOVING;
               }
               if (!this.blockExecutor.placeCheapBlock(level, this.girl, this.inventory, this.context, placePos)) {
                  this.clearRoute();
                  return Status.NEED_CHEAP_BLOCKS;
               }
               this.bridgePlaced = true;
               this.stepTicks = 0;
            } else {
               moveControl.steerToward(toCenter.x, toCenter.y, toCenter.z, speedMultiplier, false);
               if (horizDistSqr(this.girl.position(), toCenter) <= 0.36) {
                  this.advanceStep();
               }
            }
         }
         case PILLAR_UP -> {
            BlockPos placePos = step.placeTarget();
            Vec3 center = Vec3.atBottomCenterOf(step.from());
            double horizSqr = horizDistSqr(this.girl.position(), center);

            if (!this.pillarPlaced && placePos != null) {
               this.context.setWorldTargetWithHold(placePos, 4);
               if (horizSqr > 0.16) {
                  moveControl.steerToward(center.x, center.y, center.z, 0.85, false);
                  return Status.MOVING;
               }
               moveControl.stopMovement();
               // Damp horizontal drift so pillar jump goes straight upward
               Vec3 vel = this.girl.getDeltaMovement();
               this.girl.setDeltaMovement(vel.x * 0.2, vel.y, vel.z * 0.2);

               if (this.girl.onGround()) {
                  if (this.inventory.countCheapBuildingBlocks() <= 0) {
                     this.context.requestCheapBlocks(GirlAiContext.DEFAULT_CHEAP_BLOCK_TARGET, level.getGameTime());
                     this.clearRoute();
                     return Status.NEED_CHEAP_BLOCKS;
                  }
                  if (this.stepTicks <= 4
                     && !GirlGazeDirector.isHeadAimedAt(this.girl, placePos.getX() + 0.5, placePos.getY() + 0.5, placePos.getZ() + 0.5, 42.0F, 90.0F)) {
                     return Status.MOVING;
                  }
                  this.girl.getJumpControl().jump();
               } else if (this.girl.getY() >= step.from().getY() + 1.03) {
                  if (!this.blockExecutor.placeCheapBlock(level, this.girl, this.inventory, this.context, placePos)) {
                     this.clearRoute();
                     return Status.NEED_CHEAP_BLOCKS;
                  }
                  this.pillarPlaced = true;
               }
            } else {
               if (this.girl.onGround() && this.girl.getBlockY() >= step.to().getY()) {
                  this.advanceStep();
               } else if (this.stepTicks > 40) {
                  this.context.blacklistBlock(step.from(), level.getGameTime(), 180);
                  this.clearRoute();
                  return Status.STUCK_REPATH;
               }
            }
         }
         case MINE_THROUGH -> {
            List<BlockPos> targets = step.breakTargets();
            if (this.breakSubIndex < targets.size()) {
               BlockPos target = targets.get(this.breakSubIndex);
               double targetDistSqr = this.girl.distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
               if (targetDistSqr > 16.0) {
                  Vec3 stand = Vec3.atBottomCenterOf(step.from());
                  moveControl.steerToward(stand.x, stand.y, stand.z, speedMultiplier, false);
                  return Status.MOVING;
               }
               moveControl.stopMovement();
               BlockActionExecutor.BreakResult res = this.blockExecutor.tickBreakBlock(
                  level, this.girl, this.inventory, this.context, target
               );
               if (res == BlockActionExecutor.BreakResult.BROKEN) {
                  this.breakSubIndex++;
                  this.stalledTicks = 0;
               } else if (res == BlockActionExecutor.BreakResult.ABORTED) {
                  this.context.blacklistBlock(target, level.getGameTime(), 300);
                  this.clearRoute();
                  return Status.STUCK_REPATH;
               }
            } else {
               Vec3 toCenter = Vec3.atBottomCenterOf(step.to());
               if (step.to().getY() > this.girl.getBlockY() && this.girl.onGround()) {
                  this.girl.getJumpControl().jump();
               }
               moveControl.steerToward(toCenter.x, toCenter.y, toCenter.z, speedMultiplier, false);
               if (horizDistSqr(this.girl.position(), toCenter) <= 0.36 && Math.abs(this.girl.getY() - step.to().getY()) <= 0.90) {
                  this.advanceStep();
               }
            }
         }
      }

      if (!this.hasActiveRoute()) {
         moveControl.stopMovement();
         this.context.releaseWorldTargetIfExpired();
         this.context.setActivePathLookTarget(null);
         this.context.setPathingBusy(false);
         return Status.ARRIVED;
      }

      return Status.MOVING;
   }

   private boolean shouldSprintStep(ServerLevel level, PathStep current) {
      int minSteps = this.girl.isSprinting() ? 3 : 5;
      double minDistSq = this.girl.isSprinting() ? 4.0 : 10.5;
      if (this.context.isCriticallyHungry() || this.steps == null || this.steps.size() - this.index < minSteps) {
         return false;
      }
      if (this.remainingDistanceSqr() < minDistSq) {
         return false;
      }
      if (!BunnyHopPolicy.isHeadroomClear(level, this.girl.blockPosition())) {
         return false;
      }
      // Do not sprint immediately before mining, bridging, pillaring, or upcoming curves
      int checkEnd = Math.min(this.steps.size(), this.index + 4);
      Vec3 prevVec = Vec3.atBottomCenterOf(current.to()).subtract(Vec3.atBottomCenterOf(current.from()));
      double prevLen = prevVec.horizontalDistance();
      if (prevLen < 1e-4) {
         return false;
      }
      for (int i = this.index; i < checkEnd; i++) {
         MoveType t = this.steps.get(i).type();
         if (t != MoveType.WALK && t != MoveType.STEP_UP && t != MoveType.PARKOUR_JUMP) {
            return false;
         }
         if (i > this.index) {
            PathStep next = this.steps.get(i);
            Vec3 nv = Vec3.atBottomCenterOf(next.to()).subtract(Vec3.atBottomCenterOf(next.from()));
            double nl = nv.horizontalDistance();
            if (nl > 1e-4) {
               double dot = (prevVec.x * nv.x + prevVec.z * nv.z) / (prevLen * nl);
               if (dot < 0.80) {
                  return false;
               }
            }
         }
      }
      return true;
   }

   /**
    * Smooth pure-pursuit target: averages/looks ahead up to 2.8 blocks along consecutive flat WALK
    * steps so the companion arcs gracefully around corners instead of zig-zagging cell by cell.
    */
   private Vec3 computePurePursuitTarget(ServerLevel level, Vec3 fallback, boolean sprinting) {
      if (this.steps == null || this.index >= this.steps.size()) {
         return fallback;
      }
      double maxLookDist = sprinting ? 3.0 : 2.1;
      int baseY = this.steps.get(this.index).to().getY();
      double sx = 0.0;
      double sz = 0.0;
      double weightSum = 0.0;
      int end = Math.min(this.steps.size(), this.index + 4);

      for (int i = this.index; i < end; i++) {
         PathStep s = this.steps.get(i);
         if (s.type() != MoveType.WALK || s.to().getY() != baseY) {
            break;
         }
         Vec3 pt = Vec3.atBottomCenterOf(s.to());
         if (i > this.index) {
            double dx = pt.x - this.girl.getX();
            double dz = pt.z - this.girl.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > maxLookDist) {
               break;
            }
            // Do not cut across solid walls/corners when blending around a 90-degree turn
            double mx = (this.girl.getX() + pt.x) * 0.5;
            double mz = (this.girl.getZ() + pt.z) * 0.5;
            BlockPos mid = BlockPos.containing(mx, baseY, mz);
            if (!level.getBlockState(mid).getCollisionShape(level, mid).isEmpty()
               || !level.getBlockState(mid.above()).getCollisionShape(level, mid.above()).isEmpty()) {
               break;
            }
         }
         double w = (i == this.index) ? 1.0 : 0.72 / (i - this.index);
         sx += pt.x * w;
         sz += pt.z * w;
         weightSum += w;
      }
      if (weightSum <= 1e-4) {
         return fallback;
      }
      return new Vec3(sx / weightSum, fallback.y, sz / weightSum);
   }

   /**
    * Computes a calm level-horizon gaze point 4.5-6.0 blocks ahead along the upcoming path at exact
    * eye height so walking, stepping down, and jumping never stare downward at the floor or whip left/right.
    */
   private Vec3 computePathGazeTarget() {
      Vec3 eye = this.girl.getEyePosition();
      if (this.steps == null || this.index >= this.steps.size()) {
         return eye.add(0.0, 0.0, 5.0);
      }
      double dirX = 0.0;
      double dirZ = 0.0;
      int end = Math.min(this.steps.size(), this.index + 5);
      for (int i = this.index; i < end; i++) {
         PathStep s = this.steps.get(i);
         double w = 1.0 / (1.0 + (i - this.index) * 0.45);
         dirX += (s.to().getX() - s.from().getX()) * w;
         dirZ += (s.to().getZ() - s.from().getZ()) * w;
      }
      double horizLen = Math.sqrt(dirX * dirX + dirZ * dirZ);
      if (horizLen < 1e-3) {
         PathStep cur = this.steps.get(this.index);
         dirX = (cur.to().getX() + 0.5) - this.girl.getX();
         dirZ = (cur.to().getZ() + 0.5) - this.girl.getZ();
         horizLen = Math.sqrt(dirX * dirX + dirZ * dirZ);
      }
      if (horizLen < 1e-3) {
         double yawRad = Math.toRadians(this.girl.yBodyRot);
         dirX = -Math.sin(yawRad);
         dirZ = Math.cos(yawRad);
      } else {
         dirX /= horizLen;
         dirZ /= horizLen;
      }
      double lookDist = 5.5;
      // Keep horizon level at eye height (slight gentle cue on step-up only, zero downward droop on walk/drop!)
      return new Vec3(eye.x + dirX * lookDist, eye.y, eye.z + dirZ * lookDist);
   }

   private void advanceStep() {
      if (this.steps != null && this.index < this.steps.size() && this.girl.level() instanceof ServerLevel serverLevel) {
         PathStep done = this.steps.get(this.index);
         this.context.recordObstacleCrossed(done.from(), done.to(), done.type(), serverLevel.getGameTime());
      }
      this.blockExecutor.resetBreak(this.girl);
      this.context.releaseWorldTargetIfExpired();
      this.index++;
      this.stepTicks = 0;
      this.breakSubIndex = 0;
      this.parkourLaunched = false;
      this.bridgePlaced = false;
      this.pillarPlaced = false;
      this.stalledTicks = 0;
      this.lastProgressPos = this.girl.position();
      this.context.consumeEnergy(0.015F);
   }

   private double remainingDistanceSqr() {
      if (!this.hasActiveRoute()) {
         return 0.0;
      }
      BlockPos last = this.steps.get(this.steps.size() - 1).to();
      return this.girl.distanceToSqr(last.getX() + 0.5, last.getY(), last.getZ() + 0.5);
   }

   private void openPassableDoors(Level level, BlockPos feetPos) {
      for (BlockPos p : new BlockPos[]{feetPos, feetPos.above()}) {
         BlockState state = level.getBlockState(p);
         if (state.getBlock() instanceof DoorBlock door && !door.isOpen(state)) {
            door.setOpen(this.girl, level, state, p, true);
         } else if (state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN)) {
            level.setBlock(p, state.setValue(FenceGateBlock.OPEN, true), 10);
         }
      }
   }

   private static double horizDistSqr(Vec3 a, Vec3 b) {
      double dx = a.x - b.x;
      double dz = a.z - b.z;
      return dx * dx + dz * dz;
   }

   public BlockActionExecutor blockExecutor() {
      return this.blockExecutor;
   }
}
