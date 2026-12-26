package com.nxrtweetg.sexmod.girls.ai.look;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.BodyRotationControl;

/**
 * Human-like torso orientation controller.
 *
 * <p>Replaces vanilla's robotic 10-tick delayed snap ({@code rotateHeadTowardsFront}) with a natural
 * neck comfort deadzone while standing still, and smooth movement-vector alignment while walking or
 * actively swinging/interacting.
 */
public final class GirlBodyRotationControl extends BodyRotationControl {
   private static final float STANDING_NECK_DEADZONE_DEG = 38.0F;
   private static final float MOVING_NECK_LIMIT_DEG = 46.0F;
   private static final float ACTION_NECK_LIMIT_DEG = 16.0F;
   private static final float STANDING_TURN_FACTOR = 0.16F;
   private static final float STANDING_MAX_STEP_DEG = 6.5F;
   private static final float MOVING_TURN_FACTOR = 0.22F;
   private static final float MOVING_MAX_STEP_DEG = 9.5F;

   private final GirlEntity girl;

   public GirlBodyRotationControl(GirlEntity girl) {
      super(girl);
      this.girl = girl;
   }

   @Override
   public void clientTick() {
      if (this.girl instanceof com.nxrtweetg.sexmod.girls.SceneGirlEntity sceneGirl) {
         if (sceneGirl.hasActiveScene() && !sceneGirl.isWalkingScenePhase()) {
            return;
         }
      } else if (this.girl.hasActiveScene()) {
         return;
      }
      if (this.girl.activity() == GirlActivity.DOWNED || this.girl.activity() == GirlActivity.PEARL) {
         return;
      }

      double dx = this.girl.getX() - this.girl.xo;
      double dz = this.girl.getZ() - this.girl.zo;
      double horizSqr = dx * dx + dz * dz;

      boolean inActiveAction = this.girl.isSwinging()
         || this.girl.activity() == GirlActivity.COMBAT_MELEE
         || this.girl.activity() == GirlActivity.COMBAT_BOW
         || this.girl.activity() == GirlActivity.WORKING
         || this.girl.aiBrain().context().activeWorldTarget() != null;

      if (horizSqr > 0.00045) {
         float moveYaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
         float moveVsHead = Math.abs(Mth.wrapDegrees(moveYaw - this.girl.yHeadRot));
         // When backpedaling or strafing during combat/work, keep torso facing the threat/target
         // instead of spinning the back toward the enemy and flipping back on the next swing.
         if (inActiveAction && moveVsHead > 80.0F) {
            this.enforceNeckLimit(ACTION_NECK_LIMIT_DEG, 0.28F, 16.0F);
         } else {
            this.turnBodyToward(moveYaw, MOVING_TURN_FACTOR, MOVING_MAX_STEP_DEG);
            this.enforceNeckLimit(MOVING_NECK_LIMIT_DEG, 0.35F, 18.0F);
         }
         return;
      }

      if (inActiveAction) {
         this.enforceNeckLimit(ACTION_NECK_LIMIT_DEG, 0.25F, 14.0F);
         return;
      }

      // While interacting with a player menu (or receiving/delivering an order), pivot shoulders warmly
      // toward the player so she doesn't stand awkwardly sideways or crane her neck
      if (this.girl.isInteractingWithMenu()) {
         var interactor = this.girl.interactingPlayer();
         if (interactor != null) {
            float wantYaw = (float)(Mth.atan2(interactor.getZ() - this.girl.getZ(), interactor.getX() - this.girl.getX()) * (180.0 / Math.PI)) - 90.0F;
            this.turnBodyToward(wantYaw, 0.28F, 16.0F);
            return;
         }
      }

      // Standing relaxed: keep torso planted inside comfort deadzone; only pivot when neck turns past limit
      this.enforceNeckLimit(STANDING_NECK_DEADZONE_DEG, STANDING_TURN_FACTOR, STANDING_MAX_STEP_DEG);
   }

   private void turnBodyToward(float targetBodyYaw, float factor, float maxStep) {
      float diff = Mth.wrapDegrees(targetBodyYaw - this.girl.yBodyRot);
      float step = Math.clamp(diff * factor, -maxStep, maxStep);
      this.girl.yBodyRot = Mth.wrapDegrees(this.girl.yBodyRot + step);
   }

   private void enforceNeckLimit(float maxNeckOffsetDeg, float factor, float maxStep) {
      float neckOffset = Mth.wrapDegrees(this.girl.yHeadRot - this.girl.yBodyRot);
      if (Math.abs(neckOffset) <= maxNeckOffsetDeg) {
         return;
      }
      float desiredBody = Mth.wrapDegrees(this.girl.yHeadRot - Math.copySign(maxNeckOffsetDeg - 2.0F, neckOffset));
      this.turnBodyToward(desiredBody, factor, maxStep);
   }
}
