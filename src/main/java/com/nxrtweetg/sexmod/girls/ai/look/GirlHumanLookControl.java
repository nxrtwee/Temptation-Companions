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
   private final GirlEntity girl;
   private float smoothYaw;
   private float smoothPitch;
   private float yawVelocity;
   private float pitchVelocity;
   private float desiredSmoothTicks = 4.2F;
   private float maxTickStep = 18.0F;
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
      this.desiredSmoothTicks = Math.clamp(smoothTicks, 1.5F, 12.0F);
      this.maxTickStep = Math.clamp(maxStepDeg, 4.0F, 36.0F);
      this.allowMicroDrift = microDrift;
      this.lookAtCooldown = 4;
      this.yMaxRotSpeed = this.maxTickStep;
      this.xMaxRotAngle = this.maxTickStep;
   }

   @Override
   public void setLookAt(Entity entity, float maxYawSpeed, float maxPitchSpeed) {
      this.setHumanGaze(entity.getX(), entity.getEyeY(), entity.getZ(), 3.2F, Math.max(10.0F, maxYawSpeed), false);
   }

   @Override
   public void setLookAt(double x, double y, double z, float maxYawSpeed, float maxPitchSpeed) {
      this.setHumanGaze(x, y, z, 3.2F, Math.max(10.0F, maxYawSpeed), false);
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
         targetYaw += (float)(Math.sin(t * 0.055) * 0.65 + Math.sin(t * 0.023) * 0.35);
         targetPitch += (float)(Math.cos(t * 0.047) * 0.45);
      }

      targetPitch = Math.clamp(targetPitch, -72.0F, 72.0F);

      StepResult yawStep = smoothDampAngle(this.smoothYaw, targetYaw, this.yawVelocity, this.desiredSmoothTicks, this.maxTickStep);
      StepResult pitchStep = smoothDampLinear(this.smoothPitch, targetPitch, this.pitchVelocity, this.desiredSmoothTicks, this.maxTickStep);

      this.smoothYaw = Mth.wrapDegrees(yawStep.value);
      this.yawVelocity = yawStep.velocity;
      this.smoothPitch = Math.clamp(pitchStep.value, -75.0F, 75.0F);
      this.pitchVelocity = pitchStep.velocity;

      this.mob.yHeadRot = this.smoothYaw;
      this.mob.setXRot(this.smoothPitch);
   }

   public void syncFromEntity() {
      this.smoothYaw = Mth.wrapDegrees(this.mob.yHeadRot);
      this.smoothPitch = Math.clamp(this.mob.getXRot(), -75.0F, 75.0F);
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
