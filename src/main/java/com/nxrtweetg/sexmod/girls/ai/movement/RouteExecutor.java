package com.nxrtweetg.sexmod.girls.ai.movement;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.navigation.MoveType;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathStep;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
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

   public void clearRoute() {
      this.blockExecutor.resetBreak(this.girl);
      this.steps = List.of();
      this.index = 0;
      this.stepTicks = 0;
      this.breakSubIndex = 0;
      this.parkourLaunched = false;
      this.bridgePlaced = false;
      this.pillarPlaced = false;
      this.stalledTicks = 0;
      this.context.setActivePathLookTarget(null);
      this.context.setPathingBusy(false);
   }

   public Status tick(ServerLevel level, double speedMultiplier) {
      return this.tick(level, speedMultiplier, true);
   }

   public Status tick(ServerLevel level, double speedMultiplier, boolean allowDistanceSprintHop) {
      if (!this.hasActiveRoute()) {
         return Status.IDLE;
      }

      PathStep step = this.steps.get(this.index);
      this.stepTicks++;
      this.context.setActivePathLookTarget(new Vec3(step.to().getX() + 0.5, step.to().getY() + this.girl.getEyeHeight() * 0.85, step.to().getZ() + 0.5));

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
         case WALK, STEP_UP, STEP_DOWN, SWIM, CLIMB -> {
            this.openPassableDoors(level, step.to());
            Vec3 target = Vec3.atBottomCenterOf(step.to());
            double horizSqr = horizDistSqr(this.girl.position(), target);

            if (step.type() == MoveType.SWIM && this.girl.isInWater()) {
               if (step.to().getY() >= this.girl.getBlockY()) {
                  this.girl.getJumpControl().jump();
               }
            } else if (step.type() == MoveType.CLIMB) {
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
            } else if (step.type() == MoveType.STEP_UP && this.girl.onGround() && horizSqr < 1.8 && this.girl.getY() < step.to().getY() - 0.1) {
               this.girl.getJumpControl().jump();
            }

            boolean sprint = allowDistanceSprintHop && (this.steps.size() - this.index >= 4);
            moveControl.steerToward(target.x, target.y, target.z, speedMultiplier, sprint);

            double yTol = step.type() == MoveType.CLIMB ? 0.35 : 0.90;
            if (horizSqr <= 0.36 && Math.abs(this.girl.getY() - step.to().getY()) <= yTol) {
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
               this.context.setActivePathLookTarget(new Vec3(toCenter.x, step.to().getY() + 0.15, toCenter.z));
               // Wait until right near the front edge of takeoff block so 3-block gaps clear cleanly
               Vec3 takeoffEdge = fromCenter.add(normDir.scale(0.36));
               double distToTakeoff = horizDistSqr(this.girl.position(), takeoffEdge);
               double progressAlongJump = (this.girl.getX() - fromCenter.x) * normDir.x + (this.girl.getZ() - fromCenter.z) * normDir.z;

               // Aim toward takeoff front edge first so we jump right near the lip (player-like 3-block jump timing)
               Vec3 steerPos = progressAlongJump < 0.25 ? takeoffEdge : toCenter;
               moveControl.steerToward(steerPos.x, steerPos.y, steerPos.z, Math.max(1.08, speedMultiplier), true);

               double minProgress = totalGap >= 2.5 ? 0.30 : 0.20;
               if (this.girl.onGround() && (progressAlongJump >= minProgress || (progressAlongJump >= 0.22 && distToTakeoff < 0.04))) {
                  float jumpYaw = (float)(Mth.atan2(normDir.z, normDir.x) * (180.0 / Math.PI)) - 90.0F;
                  this.girl.setYRot(jumpYaw);
                  this.girl.setSprinting(true);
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
                     double airSpeed = Mth.clamp(0.24 + rem * 0.08, minAir, 0.41);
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
               this.context.setActiveWorldTarget(placePos);
               if (horizDistSqr(this.girl.position(), fromCenter) > 0.36) {
                  moveControl.steerToward(fromCenter.x, fromCenter.y, fromCenter.z, 0.85, false);
                  return Status.MOVING;
               }
               moveControl.stopMovement();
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
               this.context.setActiveWorldTarget(placePos);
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
         this.context.setActiveWorldTarget(null);
         this.context.setActivePathLookTarget(null);
         this.context.setPathingBusy(false);
         return Status.ARRIVED;
      }

      return Status.MOVING;
   }

   private void advanceStep() {
      if (this.steps != null && this.index < this.steps.size() && this.girl.level() instanceof ServerLevel serverLevel) {
         PathStep done = this.steps.get(this.index);
         this.context.recordObstacleCrossed(done.from(), done.to(), done.type(), serverLevel.getGameTime());
      }
      this.blockExecutor.resetBreak(this.girl);
      this.context.setActiveWorldTarget(null);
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
