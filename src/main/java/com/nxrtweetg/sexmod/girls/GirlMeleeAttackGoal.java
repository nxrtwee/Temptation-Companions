package com.nxrtweetg.sexmod.girls;

import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.phys.Vec3;

/**
 * Melee half of the bodyguard behaviour with reliable player-style jump critical hits:
 * closes into real melee range first, executes a clean single jump, waits past apex,
 * and lands the strike reliably while descending without looping on missed jumps.
 */
public final class GirlMeleeAttackGoal extends MeleeAttackGoal {
   private static final double CHASE_SPEED = 0.92;

   private final GirlEntity girl;
   private int critJumpCooldown;
   private boolean pendingCritJump;
   private int pendingCritTicks;

   public GirlMeleeAttackGoal(GirlEntity girl) {
      super(girl, CHASE_SPEED, true);
      this.girl = girl;
   }

   @Override
   public boolean canUse() {
      return !this.girl.hasActiveScene() && !this.girl.isDowned() && super.canUse();
   }

   @Override
   public boolean canContinueToUse() {
      return !this.girl.hasActiveScene() && !this.girl.isDowned() && super.canContinueToUse();
   }

   @Override
   public void start() {
      super.start();
      this.critJumpCooldown = 0;
      this.pendingCritJump = false;
      this.pendingCritTicks = 0;
      this.girl.setActivity(GirlActivity.COMBAT_MELEE);
   }

   @Override
   public void stop() {
      super.stop();
      this.pendingCritJump = false;
      this.pendingCritTicks = 0;
      if (this.girl.activity() == GirlActivity.COMBAT_MELEE) {
         this.girl.setActivity(GirlActivity.NONE);
      }
   }

   @Override
   public void tick() {
      if (this.critJumpCooldown > 0) {
         this.critJumpCooldown--;
      }

      LivingEntity target = this.girl.getTarget();
      if (target != null && target.isAlive()) {
         double dx = target.getX() - this.girl.getX();
         double dz = target.getZ() - this.girl.getZ();
         double horizSqr = dx * dx + dz * dz;
         double dy = Math.abs(target.getY() - this.girl.getY());

         if (this.pendingCritJump) {
            this.pendingCritTicks++;
            this.girl.setSprinting(false);
            // Gently track horizontally in mid-air toward the target so moving mobs don't dodge the landing swing
            if (!this.girl.onGround() && horizSqr > 0.65 && horizSqr < 14.0) {
               double dist = Math.sqrt(horizSqr);
               Vec3 cur = this.girl.getDeltaMovement();
               double trackSpeed = Math.min(0.22, dist * 0.10);
               this.girl.setDeltaMovement(
                  (dx / dist) * trackSpeed,
                  cur.y,
                  (dz / dist) * trackSpeed
               );
            }
            if ((this.girl.onGround() && this.pendingCritTicks >= 4) || this.pendingCritTicks >= 16) {
               this.pendingCritJump = false;
               this.pendingCritTicks = 0;
            }
         } else if ((this.girl.isWithinMeleeAttackRange(target) || (horizSqr <= 7.2 && dy <= 1.6))
            && this.critJumpCooldown <= 0
            && this.getTicksUntilNextAttack() <= 7
            && this.girl.onGround()
            && !this.girl.isInWater()
            && !this.girl.isInLava()
            && !this.girl.onClimbable()) {
            // Principle: close in -> jump -> descend -> strike!
            this.girl.setSprinting(false);
            if (this.girl.performImmediateJump()) {
               if (horizSqr > 0.65) {
                  double dist = Math.sqrt(horizSqr);
                  Vec3 cur = this.girl.getDeltaMovement();
                  this.girl.setDeltaMovement((dx / dist) * 0.16, cur.y, (dz / dist) * 0.16);
               }
               this.pendingCritJump = true;
               this.pendingCritTicks = 0;
               this.critJumpCooldown = 22;
            }
         } else if (!this.girl.onGround() && horizSqr <= 10.0) {
            this.girl.setSprinting(false);
         }
      } else {
         this.pendingCritJump = false;
      }

      super.tick();
   }

   @Override
   protected void checkAndPerformAttack(LivingEntity target) {
      if (this.pendingCritJump && !this.girl.onGround() && this.girl.getDeltaMovement().y > 0.0 && this.pendingCritTicks < 7) {
         // Hold swing just for the brief rise so we hit cleanly on descent
         return;
      }

      boolean inReach = this.canPerformAttack(target);
      if (!inReach && !this.girl.onGround() && this.girl.getDeltaMovement().y < -0.01 && this.girl.getSensing().hasLineOfSight(target)) {
         // Account for vertical jump height above target so descending crit strikes don't whiff vertically
         double dx = target.getX() - this.girl.getX();
         double dz = target.getZ() - this.girl.getZ();
         double dy = Math.abs((this.girl.getY() - target.getY()));
         inReach = (dx * dx + dz * dz) <= 7.8 && dy <= 2.35;
      }

      if (this.isTimeToAttack() && inReach) {
         this.resetAttackCooldown();
         this.girl.swing(InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
         this.girl.doHurtTarget(getServerLevel(this.girl), target);
         this.girl.cycleAttackVariant();
         this.pendingCritJump = false;
         this.pendingCritTicks = 0;
      }
   }
}
