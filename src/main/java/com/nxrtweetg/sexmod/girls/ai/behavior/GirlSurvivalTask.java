package com.nxrtweetg.sexmod.girls.ai.behavior;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.navigation.WorldQueryCache;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/**
 * Escapes immediate block hazards (lava, fire, magma, cactus, sweet berry bush, powder snow).
 */
public final class GirlSurvivalTask implements GirlAiTask {
   private final GirlEntity girl;
   private BlockPos escapeTarget;

   public GirlSurvivalTask(GirlEntity girl) {
      this.girl = girl;
   }

   @Override
   public String id() {
      return "survival_escape";
   }

   @Override
   public int priority() {
      return 90;
   }

   @Override
   public boolean canStart() {
      WorldQueryCache world = new WorldQueryCache(this.girl.level());
      BlockPos feet = this.girl.blockPosition();
      boolean touchingHazard = world.isHazardous(feet) || this.girl.isInLava();
      // Only treat feet.below() as a hazard when actually standing on it, never mid-jump over a lava gap!
      boolean standingOnHazard = this.girl.onGround() && world.isHazardous(feet.below());
      if (!touchingHazard && !standingOnHazard) {
         return false;
      }
      this.escapeTarget = findSafeEscape(world, feet);
      return this.escapeTarget != null || this.girl.isInLava();
   }

   @Override
   public boolean canContinue() {
      WorldQueryCache world = new WorldQueryCache(this.girl.level());
      BlockPos feet = this.girl.blockPosition();
      boolean touchingHazard = world.isHazardous(feet) || this.girl.isInLava();
      boolean standingOnHazard = this.girl.onGround() && world.isHazardous(feet.below());
      if (touchingHazard || standingOnHazard) {
         return true;
      }
      if (this.escapeTarget != null && !world.isHazardous(this.escapeTarget)) {
         return this.girl.position().distanceToSqr(Vec3.atBottomCenterOf(this.escapeTarget)) > 0.64;
      }
      return false;
   }

   @Override
   public void start() {
   }

   @Override
   public void tick() {
      WorldQueryCache world = new WorldQueryCache(this.girl.level());
      if (this.girl.isInLava() || this.girl.isInWater()) {
         this.girl.getJumpControl().jump();
      }
      if (this.escapeTarget == null || world.isHazardous(this.escapeTarget) || world.hasHazardNearby(this.escapeTarget)) {
         BlockPos better = findSafeEscape(world, this.girl.blockPosition());
         if (better != null) {
            this.escapeTarget = better;
         }
      }
      if (this.escapeTarget != null) {
         Vec3 center = Vec3.atBottomCenterOf(this.escapeTarget);
         if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
            move.steerToward(center.x, center.y, center.z, 1.35, true);
         }
         if (this.girl.isInLava()) {
            // Scramble urgently out of viscous lava so she doesn't stall before reaching dry bank
            Vec3 toSafe = center.subtract(this.girl.position());
            Vec3 horiz = new Vec3(toSafe.x, 0.0, toSafe.z);
            if (horiz.lengthSqr() > 1e-4) {
               Vec3 push = horiz.normalize().scale(0.11);
               Vec3 vel = this.girl.getDeltaMovement();
               this.girl.setDeltaMovement(vel.x * 0.5 + push.x, Math.max(vel.y, 0.22), vel.z * 0.5 + push.z);
            }
         } else if (this.escapeTarget.getY() > this.girl.getBlockY() && this.girl.onGround()) {
            this.girl.getJumpControl().jump();
         }
      }
   }

   @Override
   public void stop() {
      this.escapeTarget = null;
   }

   private static BlockPos findSafeEscape(WorldQueryCache world, BlockPos origin) {
      // Prefer radius 2..3 with no adjacent hazards so flowing lava won't overtake the safe tile
      for (int r : new int[]{2, 3, 1}) {
         for (Direction dir : Direction.Plane.HORIZONTAL) {
            for (int dy = 1; dy >= -1; dy--) {
               BlockPos candidate = origin.relative(dir, r).above(dy);
               if (!world.isHazardous(candidate)
                  && !world.isHazardous(candidate.below())
                  && !world.hasHazardNearby(candidate)
                  && world.isPassable(candidate)
                  && world.isPassable(candidate.above())
                  && world.isSolidSupport(candidate.below())) {
                  return candidate;
               }
            }
         }
      }
      for (int r = 1; r <= 3; r++) {
         for (Direction dir : Direction.Plane.HORIZONTAL) {
            for (int dy = 1; dy >= -1; dy--) {
               BlockPos candidate = origin.relative(dir, r).above(dy);
               if (!world.isHazardous(candidate)
                  && !world.isHazardous(candidate.below())
                  && world.isPassable(candidate)
                  && world.isPassable(candidate.above())
                  && world.isSolidSupport(candidate.below())) {
                  return candidate;
               }
            }
         }
      }
      return null;
   }
}
