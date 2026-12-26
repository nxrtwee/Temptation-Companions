package com.nxrtweetg.sexmod.girls.ai.look;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.control.StandardLookControl;
import net.minecraft.world.phys.Vec3;

/**
 * Critically-damped smooth head-gaze controller producing organic human saccades and settle
 * instead of vanilla's constant-speed linear snapping.
 */
public final class GirlHumanLookControl extends StandardLookControl {
   // Rig-safe vertical head pitch limits so companion hair/neck geometry never clips or looks extreme
   public static final float MAX_PITCH_UP_DEG = 12.0F;   // negative xRot looks up
   public static final float MAX_PITCH_DOWN_DEG = 10.0F; // positive xRot looks down

   private final GirlEntity girl;
   private float smoothYaw;
   private float smoothPitch;
   private float yawVelocity;
   private float pitchVelocity;
   private float desiredSmoothTicks = 6.0F;
   private float maxTickStep = 8.5F;
   private boolean initialized;
   private boolean allowMicroDrift = true;

   public GirlHumanLookControl(GirlEntity girl) {
      super(girl);
      this.girl = girl;
   }

   public void setHumanGaze(Vec3 target, float smoothTicks, float maxStepDeg, boolean microDrift) {
      this.setHumanGaze(target.x, target.y, target.z, smoothTicks, maxStepDeg, microDrift);
   }

   public void setHumanGaze(double x, double y, double z, float smoothTicks, float maxStepDeg, boolean microDrift) {
      this.wantedX = x;
      this.wantedY = y;
      this.wantedZ = z;
      this.desiredSmoothTicks = Math.clamp(smoothTicks, 2.0F, 14.0F);
      this.maxTickStep = Math.clamp(maxStepDeg, 3.0F, 24.0F);
      this.allowMicroDrift = microDrift;
      this.lookAtCooldown = 4;
      this.yMaxRotSpeed = this.maxTickStep;
      this.xMaxRotAngle = this.maxTickStep;
   }

   @Override
   public void setLookAt(Entity entity, float maxYawSpeed, float maxPitchSpeed) {
      this.setHumanGaze(entity.getX(), entity.getEyeY(), entity.getZ(), 5.2F, Math.clamp(maxYawSpeed, 4.0F, 10.0F), false);
   }

   @Override
   public void setLookAt(double x, double y, double z, float maxYawSpeed, float maxPitchSpeed) {
      this.setHumanGaze(x, y, z, 5.2F, Math.clamp(maxYawSpeed, 4.0F, 10.0F), false);
   }

   @Override
   protected boolean resetXRotOnTick() {
      return false;
   }

   @Override
   public void tick() {
      if (this.girl.hasActiveScene() || this.girl.activity() == GirlActivity.DOWNED || this.girl.activity() == GirlActivity.PEARL) {
         this.syncFromEntity();
         return;
      }

      if (!this.initialized) {
         this.syncFromEntity();
      }

      float targetYaw;
      float targetPitch;

      if (this.lookAtCooldown > 0) {
         this.lookAtCooldown--;
         targetYaw = this.getYRotD().orElse(this.smoothYaw);
         targetPitch = this.getXRotD().orElse(0.0F);
      } else {
         // No active target: gently relax pitch toward horizon while keeping head yaw comfortable
         targetYaw = this.smoothYaw;
         targetPitch = 0.0F;
         this.desiredSmoothTicks = 6.5F;
         this.maxTickStep = 8.0F;
      }

      if (this.allowMicroDrift && this.lookAtCooldown > 0) {
         double t = this.girl.tickCount + (this.girl.getId() * 17);
         targetYaw += (float)(Math.sin(t * 0.045) * 0.45 + Math.sin(t * 0.019) * 0.25);
         targetPitch += (float)(Math.cos(t * 0.038) * 0.30);
      }

      targetPitch = Math.clamp(targetPitch, -MAX_PITCH_UP_DEG, MAX_PITCH_DOWN_DEG);

      StepResult yawStep = smoothDampAngle(this.smoothYaw, targetYaw, this.yawVelocity, this.desiredSmoothTicks, this.maxTickStep);
      StepResult pitchStep = smoothDampLinear(this.smoothPitch, targetPitch, this.pitchVelocity, this.desiredSmoothTicks, this.maxTickStep * 0.65F);

      this.smoothYaw = Mth.wrapDegrees(yawStep.value);
      this.yawVelocity = yawStep.velocity;
      this.smoothPitch = Math.clamp(pitchStep.value, -MAX_PITCH_UP_DEG, MAX_PITCH_DOWN_DEG);
      this.pitchVelocity = pitchStep.velocity;

      this.mob.yHeadRot = this.smoothYaw;
      this.mob.setXRot(this.smoothPitch);
   }

   public void syncFromEntity() {
      this.smoothYaw = Mth.wrapDegrees(this.mob.yHeadRot);
      this.smoothPitch = Math.clamp(this.mob.getXRot(), -MAX_PITCH_UP_DEG, MAX_PITCH_DOWN_DEG);
      this.yawVelocity = 0.0F;
      this.pitchVelocity = 0.0F;
      this.initialized = true;
   }

   private static StepResult smoothDampAngle(float current, float target, float currentVelocity, float smoothTime, float maxStep) {
      float diff = Mth.wrapDegrees(target - current);
      float clampedTarget = current + diff;
      return smoothDampLinear(current, clampedTarget, currentVelocity, smoothTime, maxStep);
   }

   private static StepResult smoothDampLinear(float current, float target, float currentVelocity, float smoothTime, float maxStep) {
      float omega = 2.0F / Math.max(1.0F, smoothTime);
      float x = omega;
      float exp = 1.0F / (1.0F + x + 0.48F * x * x + 0.235F * x * x * x);

      float change = current - target;
      float maxChange = maxStep * Math.max(1.2F, smoothTime * 0.85F);
      change = Math.clamp(change, -maxChange, maxChange);

      float adjustedTarget = current - change;
      float temp = currentVelocity + omega * change;
      float nextVelocity = (currentVelocity - omega * temp) * exp;
      float nextValue = adjustedTarget + (change + temp) * exp;

      // Guarantee per-tick step never exceeds maxStep
      float delta = nextValue - current;
      if (Math.abs(delta) > maxStep) {
         nextValue = current + Math.copySign(maxStep, delta);
         nextVelocity *= 0.6F;
      }

      if ((target - current > 0.0F) == (nextValue > target)) {
         nextValue = target;
         nextVelocity = 0.0F;
      }

      return new StepResult(nextValue, nextVelocity);
   }

   private record StepResult(float value, float velocity) {
   }
}
