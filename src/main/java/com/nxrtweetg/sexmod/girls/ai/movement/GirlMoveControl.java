package com.nxrtweetg.sexmod.girls.ai.movement;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;

/**
 * Custom player-like move control without artificial teleport-speed multipliers or circling orbits.
 */
public final class GirlMoveControl extends MoveControl {
   private final GirlEntity girl;
   private boolean sprinting;
   private boolean customSteer;

   public GirlMoveControl(GirlEntity girl) {
      super(girl);
      this.girl = girl;
   }

   public void steerToward(double x, double y, double z, double speedMultiplier, boolean sprint) {
      this.wantedX = x;
      this.wantedY = y;
      this.wantedZ = z;
      this.speedModifier = Mth.clamp(speedMultiplier, 0.25, 1.35);
      this.sprinting = sprint;
      this.customSteer = true;
      this.operation = Operation.MOVE_TO;
   }

   public void stopMovement() {
      this.operation = Operation.WAIT;
      this.customSteer = false;
      this.sprinting = false;
      this.girl.setSprinting(false);
      this.girl.setZza(0.0F);
      this.girl.setXxa(0.0F);
      this.girl.setSpeed(0.0F);
   }

   @Override
   public void tick() {
      if (this.girl.isDowned() || this.girl.isInteractingWithMenu()) {
         this.stopMovement();
         return;
      }

      if (this.customSteer && this.operation == Operation.MOVE_TO) {
         this.customSteer = false;
         this.operation = Operation.WAIT;
         double dx = this.wantedX - this.girl.getX();
         double dz = this.wantedZ - this.girl.getZ();
         double dy = this.wantedY - this.girl.getY();
         double horizSqr = dx * dx + dz * dz;

         if (horizSqr < 0.008 && Math.abs(dy) < 0.3) {
            this.girl.setZza(0.0F);
            this.girl.setSprinting(false);
            return;
         }

         float targetYaw = horizSqr > 0.01
            ? (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F
            : this.girl.getYRot();
         float yawDiff = Math.abs(Mth.wrapDegrees(targetYaw - this.girl.getYRot()));
         this.girl.setYRot(this.rotlerp(this.girl.getYRot(), targetYaw, 90.0F));
         this.girl.setSprinting(this.sprinting && yawDiff < 35.0F);

         // Throttle forward speed on sharp turns so she pivots cleanly instead of orbiting in small circles
         float turnThrottle = yawDiff > 45.0F ? 0.25F : 1.0F;
         float baseSpeed = (float)this.girl.getAttributeValue(Attributes.MOVEMENT_SPEED);
         // GirlEntity base MOVEMENT_SPEED is 0.5 (player is 0.1), normalize to player-like walk/sprint speed
         float walkNormalized = 0.44F;
         float sprintFactor = (this.sprinting && yawDiff < 35.0F) ? 1.28F : 1.0F;
         float finalSpeed = (float)(this.speedModifier * baseSpeed * walkNormalized * sprintFactor * turnThrottle);
         this.girl.setSpeed(finalSpeed);
         return;
      }

      this.customSteer = false;
      this.girl.setSprinting(false);
      super.tick();
   }
}
