package com.nxrtweetg.sexmod.girls.ai.movement;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;

/**
 * Custom player-like move control without artificial teleport-speed multipliers or circling orbits.
 */
public final class GirlMoveControl extends MoveControl {
   private static final float MAX_NORMAL_TURN_DEG = 14.0F;
   private static final float MAX_SPRINT_TURN_DEG = 10.5F;
   private static final float MAX_ESCAPE_TURN_DEG = 24.0F;
   private static final float MAX_STRAFE_TURN_DEG = 16.0F;

   private final GirlEntity girl;
   private boolean sprinting;
   private int sprintCooldownTicks;
   private int activeSprintTicks;
   private boolean customSteer;
   private boolean combatStrafe;
   private boolean emergencyEscape;
   private boolean waterSteer;
   private boolean waterHorizontalSwim;
   private boolean waterVerticalClimb;
   private float strafeFwd;
   private float strafeSide;
   private double faceX;
   private double faceZ;

   public GirlMoveControl(GirlEntity girl) {
      super(girl);
      this.girl = girl;
   }

   public void steerToward(double x, double y, double z, double speedMultiplier, boolean sprint) {
      this.wantedX = x;
      this.wantedY = y;
      this.wantedZ = z;
      this.speedModifier = Math.clamp(speedMultiplier, 0.25, 1.35);
      this.sprinting = sprint;
      this.customSteer = true;
      this.combatStrafe = false;
      this.emergencyEscape = false;
      this.waterSteer = false;
      this.strafeFwd = 0.0F;
      this.strafeSide = 0.0F;
      this.operation = Operation.MOVE_TO;
   }

   public void steerEmergencyEscape(double x, double y, double z, double speedMultiplier) {
      this.wantedX = x;
      this.wantedY = y;
      this.wantedZ = z;
      this.speedModifier = Math.clamp(speedMultiplier, 0.5, 1.45);
      this.sprinting = true;
      this.customSteer = true;
      this.combatStrafe = false;
      this.emergencyEscape = true;
      this.waterSteer = false;
      this.strafeFwd = 0.0F;
      this.strafeSide = 0.0F;
      this.operation = Operation.MOVE_TO;
   }

   public void steerWater(double x, double y, double z, double speedMultiplier, boolean horizontalSwim, boolean verticalClimb) {
      this.wantedX = x;
      this.wantedY = y;
      this.wantedZ = z;
      this.speedModifier = Math.clamp(speedMultiplier, 0.35, 1.35);
      this.sprinting = horizontalSwim;
      this.customSteer = true;
      this.combatStrafe = false;
      this.emergencyEscape = false;
      this.waterSteer = true;
      this.waterHorizontalSwim = horizontalSwim;
      this.waterVerticalClimb = verticalClimb;
      this.strafeFwd = 0.0F;
      this.strafeSide = 0.0F;
      this.operation = Operation.MOVE_TO;
   }

   /**
    * Moves relative to a combat facing target (for dodging, spacing, and bow kiting) without
    * spinning the character's body backward away from the threat.
    */
   public void steerCombatStrafe(double faceX, double faceZ, float forwardInput, float sideInput, double speedMultiplier) {
      this.faceX = faceX;
      this.faceZ = faceZ;
      this.strafeFwd = Math.clamp(forwardInput, -1.0F, 1.0F);
      this.strafeSide = Math.clamp(sideInput, -1.0F, 1.0F);
      this.speedModifier = Math.clamp(speedMultiplier, 0.25, 1.25);
      this.sprinting = false;
      this.customSteer = true;
      this.combatStrafe = true;
      this.operation = Operation.MOVE_TO;
   }

   /** Starts a clean parkour sprint without fighting sprint-cooldown hysteresis. */
   public void startParkourSprint() {
      this.sprintCooldownTicks = 0;
      this.activeSprintTicks = 5;
      this.girl.setSprinting(true);
   }

   public void stopMovement() {
      this.operation = Operation.WAIT;
      this.customSteer = false;
      this.combatStrafe = false;
      this.emergencyEscape = false;
      this.waterSteer = false;
      this.waterHorizontalSwim = false;
      this.waterVerticalClimb = false;
      this.sprinting = false;
      this.activeSprintTicks = 0;
      this.strafeFwd = 0.0F;
      this.strafeSide = 0.0F;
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

         if (this.combatStrafe) {
            this.combatStrafe = false;
            double fdx = this.faceX - this.girl.getX();
            double fdz = this.faceZ - this.girl.getZ();
            if (fdx * fdx + fdz * fdz > 0.01) {
               float faceYaw = (float)(Mth.atan2(fdz, fdx) * (180.0 / Math.PI)) - 90.0F;
               this.girl.setYRot(this.rotlerp(this.girl.getYRot(), faceYaw, MAX_STRAFE_TURN_DEG));
            }
            this.girl.setSprinting(false);
            float len = Mth.sqrt(this.strafeFwd * this.strafeFwd + this.strafeSide * this.strafeSide);
            if (len < 1e-4F) {
               this.girl.setZza(0.0F);
               this.girl.setXxa(0.0F);
               this.girl.setSpeed(0.0F);
               return;
            }
            float normFwd = this.strafeFwd / Math.max(1.0F, len);
            float normSide = this.strafeSide / Math.max(1.0F, len);
            float baseSpeed = (float)this.girl.getAttributeValue(Attributes.MOVEMENT_SPEED);
            float walkNormalized = 0.44F;
            float finalSpeed = (float)(this.speedModifier * baseSpeed * walkNormalized);
            this.girl.setSpeed(finalSpeed);
            this.girl.setZza(normFwd * finalSpeed);
            this.girl.setXxa(normSide * finalSpeed);
            return;
         }

          this.girl.setXxa(0.0F);
          double dx = this.wantedX - this.girl.getX();
          double dz = this.wantedZ - this.girl.getZ();
          double dy = this.wantedY - this.girl.getY();
          double horizSqr = dx * dx + dz * dz;

          if (this.waterSteer) {
             this.waterSteer = false;
             float targetYaw = horizSqr > 0.008
                ? (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F
                : this.girl.getYRot();
             this.girl.setYRot(this.rotlerp(this.girl.getYRot(), targetYaw, MAX_NORMAL_TURN_DEG));
             this.girl.setSprinting(this.waterHorizontalSwim);
              float baseSpeed = (float)this.girl.getAttributeValue(Attributes.MOVEMENT_SPEED);
              float swimFactor = this.waterHorizontalSwim ? 1.25F : 1.0F;
              float finalSpeed = (float)(this.speedModifier * baseSpeed * 0.44F * swimFactor);
              this.girl.setSpeed(finalSpeed);
              this.girl.setZza(finalSpeed);
              var vel = this.girl.getDeltaMovement();
              double vx = vel.x;
              double vz = vel.z;
              if (horizSqr > 0.01) {
                 double dist = Math.sqrt(horizSqr);
                 double desiredSpeed = this.waterHorizontalSwim ? 0.24 : (this.waterVerticalClimb ? 0.20 : 0.17);
                 double targetVx = (dx / dist) * desiredSpeed;
                 double targetVz = (dz / dist) * desiredSpeed;
                 vx = Mth.lerp(0.45, vel.x, targetVx);
                 vz = Mth.lerp(0.45, vel.z, targetVz);
              }
              double vy = vel.y;
              if (this.girl.isInWater()) {
                 if (this.waterVerticalClimb) {
                    vy = Math.max(vel.y, Math.clamp((this.wantedY + 0.32 - this.girl.getY()) * 0.32, 0.22, 0.34));
                 } else if (this.waterHorizontalSwim) {
                    vy = Math.clamp((this.wantedY - this.girl.getY()) * 0.12, -0.10, 0.10);
                 } else {
                    vy = Math.clamp((this.wantedY - this.girl.getY()) * 0.14, -0.18, 0.14);
                 }
              }
              this.girl.setDeltaMovement(vx, vy, vz);
              return;
          }

         if (horizSqr < 0.008 && Math.abs(dy) < 0.3) {
            this.girl.setZza(0.0F);
            this.girl.setSprinting(false);
            return;
         }

         boolean allowEscapeStrafe = this.emergencyEscape;
         this.emergencyEscape = false;

         float targetYaw = horizSqr > 0.01
            ? (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F
            : this.girl.getYRot();
         float signedDiff = Mth.wrapDegrees(targetYaw - this.girl.getYRot());
         float yawDiff = Math.abs(signedDiff);
         float bodyYawDiff = Math.abs(Mth.wrapDegrees(targetYaw - this.girl.yBodyRot));

         float maxTurn = allowEscapeStrafe
            ? MAX_ESCAPE_TURN_DEG
            : (this.girl.isSprinting() ? MAX_SPRINT_TURN_DEG : MAX_NORMAL_TURN_DEG);
         // Smooth proportional steering eliminates bang-bang left/right oscillation while converging on a line
         float propTurn = Math.clamp(signedDiff * 0.36F, -maxTurn, maxTurn);
         if (yawDiff < 1.2F) {
            propTurn = signedDiff * 0.5F;
         }
         this.girl.setYRot(Mth.wrapDegrees(this.girl.getYRot() + propTurn));

         // Sprint hysteresis: avoid rapid sprint flicker and slow smoothly into sharp turns
         if (this.sprintCooldownTicks > 0) {
            this.sprintCooldownTicks--;
         }
         boolean wasSprinting = this.girl.isSprinting();
         if (wasSprinting) {
            this.activeSprintTicks++;
         } else {
            this.activeSprintTicks = 0;
         }
         boolean holdAirSprint = wasSprinting && !this.girl.onGround() && this.sprinting && yawDiff < 48.0F;
         boolean holdMinSprint = wasSprinting && this.activeSprintTicks < 5 && horizSqr > 0.04 && yawDiff < 38.0F && bodyYawDiff < 46.0F;
         boolean canSprint = (this.sprinting || holdMinSprint || holdAirSprint)
            && (holdAirSprint || horizSqr > 0.04)
            && yawDiff < (wasSprinting ? 42.0F : 20.0F)
            && bodyYawDiff < (wasSprinting ? 48.0F : 26.0F)
            && (wasSprinting || this.sprintCooldownTicks <= 0);
         if (wasSprinting && !canSprint) {
            this.sprintCooldownTicks = 10;
            this.activeSprintTicks = 0;
         }
         this.girl.setSprinting(canSprint);

         // Continuous smooth turn throttle curve instead of abrupt step-function braking
         float turnThrottle;
         if (allowEscapeStrafe) {
            turnThrottle = yawDiff > 60.0F ? 0.68F : Mth.lerp(Math.clamp(yawDiff / 60.0F, 0.0F, 1.0F), 1.0F, 0.72F);
         } else {
            turnThrottle = Mth.lerp(Math.clamp((yawDiff - 18.0F) / 52.0F, 0.0F, 1.0F), 1.0F, 0.42F);
         }
         float baseSpeed = (float)this.girl.getAttributeValue(Attributes.MOVEMENT_SPEED);
         // GirlEntity base MOVEMENT_SPEED is 0.5 (player is 0.1), normalize to player-like walk/sprint speed
         float walkNormalized = 0.44F;
         float sprintFactor = canSprint ? 1.28F : 1.0F;
         float finalSpeed = (float)(this.speedModifier * baseSpeed * walkNormalized * sprintFactor * turnThrottle);
         this.girl.setSpeed(finalSpeed);
         this.girl.setZza(finalSpeed);
         return;
      }

      this.customSteer = false;
      this.combatStrafe = false;
      this.waterSteer = false;
      this.girl.setXxa(0.0F);
      this.girl.setSprinting(false);
      super.tick();
   }
}
