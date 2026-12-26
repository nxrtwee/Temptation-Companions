package com.nxrtweetg.sexmod.girls.ai.look;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.visor.GirlVisor;
import com.nxrtweetg.sexmod.girls.ai.visor.VisorSnapshot;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Generates organic, context-aware gaze points (active blocks, path/jump look-ahead,
 * social glances with natural eye-contact breaks, and idle environmental curiosity).
 */
public final class GirlGazeDirector {
   private final GirlEntity girl;
   private final GirlAiContext context;
   private final GirlVisor visor;
   private Vec3 idleTarget;
   private int idleHoldTicks;
   private int socialBreakCooldown;
   private int suppressIdleTicks;
   private float idleSmoothTicks = 7.0F;
   private Vec3 reactionTarget;
   private int reactionTicks;
   private boolean reactionPauseMove;
   private float reactionSmoothTicks = 5.8F;

   public void suppressIdleGlances(int ticks) {
      this.suppressIdleTicks = Math.max(this.suppressIdleTicks, ticks);
      this.idleTarget = null;
   }

   /**
    * Directs the companion to pause briefly and turn her head smoothly toward a point of interest
    * (sunset horizon, village, flower, campfire, animal, or player). Automatically yields to combat,
    * scenes, menus, or active block work.
    */
   public void focusReaction(Vec3 target, int holdTicks, boolean pauseMovement) {
      if (target == null || this.girl.hasActiveScene() || this.girl.isDowned() || this.girl.getTarget() != null) {
         return;
      }
      this.reactionTarget = target;
      this.reactionTicks = Math.clamp(holdTicks, 20, 140);
      this.reactionPauseMove = pauseMovement;
      this.reactionSmoothTicks = 5.8F;
      if (pauseMovement) {
         this.girl.getNavigation().stop();
         this.context.setActivePathLookTarget(null);
      }
   }

   public void clearReaction() {
      this.reactionTicks = 0;
      this.reactionTarget = null;
      this.reactionPauseMove = false;
   }

   public boolean isReactionPausing() {
      if (this.reactionTicks <= 0 || !this.reactionPauseMove) {
         return false;
      }
      if (this.girl.hasActiveScene() || this.girl.isDowned() || this.girl.getTarget() != null || this.girl.isInteractingWithMenu()) {
         return false;
      }
      return this.girl.activity() == com.nxrtweetg.sexmod.girls.state.GirlActivity.NONE;
   }

   public GirlGazeDirector(GirlEntity girl, GirlAiContext context, GirlVisor visor) {
      this.girl = girl;
      this.context = context;
      this.visor = visor;
   }

   public void tick(GirlHumanLookControl lookControl) {
      if (this.girl.hasActiveScene() || this.girl.isDowned()) {
         return;
      }

      if (this.socialBreakCooldown > 0) {
         this.socialBreakCooldown--;
      }
      if (this.suppressIdleTicks > 0) {
         this.suppressIdleTicks--;
      }
      if (this.reactionTicks > 0) {
         this.reactionTicks--;
         if (this.reactionTicks == 0) {
            this.reactionTarget = null;
            this.reactionPauseMove = false;
         }
      }

      // 1. Interacting with menu: turn briskly & warmly toward the player (never creepily slow)
      if (this.girl.isInteractingWithMenu()) {
         Player interactor = this.girl.interactingPlayer();
         if (interactor != null) {
            lookControl.setHumanGaze(interactor.getX(), clampGazeY(interactor.getEyeY() - 0.04), interactor.getZ(), 2.4F, 20.0F, true);
            return;
         }
      }

      // 2. Active block manipulation (mining, placing, building cover, furnace, chest)
      BlockPos actionPos = this.context.activeWorldTarget();
      if (actionPos != null) {
         lookControl.setHumanGaze(actionPos.getX() + 0.5, actionPos.getY() + 0.5, actionPos.getZ() + 0.5, 3.2F, 14.0F, false);
         return;
      }

      // 2.5. Stop-and-look scenic/dialogue reaction (sunset, village, flower, campfire, animal, player)
      // Placed above stale path look-ahead so scenic admiration reliably turns head away from travel vector
      LivingEntity combatTarget = this.girl.getTarget();
      if (this.reactionTicks > 0 && this.reactionTarget != null && (combatTarget == null || !combatTarget.isAlive())) {
         lookControl.setHumanGaze(this.reactionTarget.x, clampGazeY(this.reactionTarget.y), this.reactionTarget.z,
            this.reactionSmoothTicks, 8.5F, true);
         return;
      }

      // 3. Active path movement / tactical escape look-ahead: calm level-horizon forward gaze
      Vec3 pathLook = this.context.activePathLookTarget();
      if (pathLook != null && this.girl.activity() == com.nxrtweetg.sexmod.girls.state.GirlActivity.NONE) {
         lookControl.setHumanGaze(pathLook.x, clampGazeY(pathLook.y), pathLook.z, 5.8F, 7.5F, false);
         return;
      }

      // 4. Combat target
      if (combatTarget != null && combatTarget.isAlive() && this.girl.distanceToSqr(combatTarget) < 28.0 * 28.0) {
         this.clearReaction();
         lookControl.setHumanGaze(combatTarget.getX(), clampGazeY(combatTarget.getEyeY()), combatTarget.getZ(), 3.2F, 14.0F, false);
         return;
      }

      if (pathLook != null) {
         lookControl.setHumanGaze(pathLook.x, clampGazeY(pathLook.y), pathLook.z, 5.8F, 7.5F, false);
         return;
      }

      // 5. Fallback moving along vanilla/other nav: look straight ahead at eye level (never down!)
      Vec3 delta = this.girl.getDeltaMovement();
      if (delta.horizontalDistanceSqr() > 0.004) {
         Vec3 horiz = new Vec3(delta.x, 0.0, delta.z).normalize().scale(5.5);
         lookControl.setHumanGaze(
            this.girl.getX() + horiz.x,
            this.girl.getEyeY(),
            this.girl.getZ() + horiz.z,
            5.8F,
            7.0F,
            false
         );
         return;
      }

      // 6. Idle / relaxed social & environmental curiosity
      if (this.suppressIdleTicks > 0) {
         return;
      }
      if (--this.idleHoldTicks <= 0 || this.idleTarget == null) {
         this.pickNextIdleGaze();
      }

      if (this.idleTarget != null) {
         lookControl.setHumanGaze(this.idleTarget.x, clampGazeY(this.idleTarget.y), this.idleTarget.z,
            this.idleSmoothTicks, 6.5F, true);
      }
   }

   private double clampGazeY(double targetY) {
      double eyeY = this.girl.getEyeY();
      return Math.clamp(targetY, eyeY - 0.55, eyeY + 0.65);
   }

   private void pickNextIdleGaze() {
      RandomSource rand = this.girl.getRandom();
      Player nearestPlayer = this.girl.level().getNearestPlayer(this.girl, 10.0);

      // Occasionally glance at a nearby player, but break eye contact naturally so she doesn't stare like a turret
      if (nearestPlayer != null && !nearestPlayer.isSpectator() && this.socialBreakCooldown <= 0 && rand.nextFloat() < 0.45F) {
         this.idleTarget = new Vec3(
            nearestPlayer.getX() + (rand.nextDouble() - 0.5) * 0.18,
            nearestPlayer.getEyeY() - 0.04 + (rand.nextDouble() - 0.5) * 0.12,
            nearestPlayer.getZ() + (rand.nextDouble() - 0.5) * 0.18
         );
         this.idleHoldTicks = 28 + rand.nextInt(38);
         this.idleSmoothTicks = 4.0F + rand.nextFloat() * 1.5F;
         // After looking at player once, take a short natural gaze break next time
         this.socialBreakCooldown = 50 + rand.nextInt(70);
         return;
      }

      // Glance at nearby dropped items (especially freshly thrown ones) or living entities
      List<ItemEntity> freshItems = this.girl.level().getEntitiesOfClass(
         ItemEntity.class,
         this.girl.getBoundingBox().inflate(8.0, 3.0, 8.0),
         item -> item.isAlive() && item.getAge() < 100
      );
      if (!freshItems.isEmpty()) {
         ItemEntity item = freshItems.get(0);
         this.idleTarget = new Vec3(item.getX(), item.getY() + 0.25, item.getZ());
         this.idleHoldTicks = 20 + rand.nextInt(20);
         this.idleSmoothTicks = 3.2F;
         return;
      }

      if (rand.nextFloat() < 0.35F) {
         List<Entity> nearby = this.girl.level().getEntities(
            this.girl,
            this.girl.getBoundingBox().inflate(7.0, 3.0, 7.0),
            e -> e != this.girl && e.isAlive() && (e instanceof LivingEntity || e instanceof ItemEntity)
         );
         if (!nearby.isEmpty()) {
            Entity chosen = nearby.get(rand.nextInt(nearby.size()));
            this.idleTarget = new Vec3(chosen.getX(), chosen.getEyeY(), chosen.getZ());
            this.idleHoldTicks = 24 + rand.nextInt(34);
            this.idleSmoothTicks = 4.2F + rand.nextFloat() * 2.0F;
            return;
         }
      }

      // Inspect environmental landmarks spotted by Visor (village features, cave mouths, entities)
      VisorSnapshot snap = this.visor != null ? this.visor.snapshot() : VisorSnapshot.EMPTY;
      if (snap.interestLookPoint() != null && rand.nextFloat() < 0.55F) {
         this.idleTarget = snap.interestLookPoint();
         this.idleHoldTicks = 28 + rand.nextInt(36);
         this.idleSmoothTicks = 4.6F + rand.nextFloat() * 2.0F;
         return;
      }

      // Natural ambient glance around body facing (inside comfortable ±32° neck zone, gentle ±7° pitch)
      float baseYaw = this.girl.yBodyRot;
      float yawOffset = (rand.nextFloat() - 0.5F) * 64.0F;
      float pitch = (rand.nextFloat() - 0.55F) * 13.0F;
      double yawRad = Math.toRadians(baseYaw + yawOffset);
      double pitchRad = Math.toRadians(pitch);
      double cosPitch = Math.cos(pitchRad);
      double dist = 6.0;
      double tx = this.girl.getX() + (-Math.sin(yawRad) * cosPitch) * dist;
      double ty = this.girl.getEyeY() + (-Math.sin(pitchRad)) * dist;
      double tz = this.girl.getZ() + (Math.cos(yawRad) * cosPitch) * dist;

      this.idleTarget = new Vec3(tx, ty, tz);
      this.idleHoldTicks = 44 + rand.nextInt(60);
      this.idleSmoothTicks = 6.5F + rand.nextFloat() * 2.5F;
   }

   /**
    * Checks whether the companion's head orientation is currently aligned toward {@code (tx, ty, tz)}
    * within the given yaw and pitch tolerances.
    */
   public static boolean isHeadAimedAt(GirlEntity girl, double tx, double ty, double tz, float maxYawDeg, float maxPitchDeg) {
      Vec3 eye = girl.getEyePosition();
      double dx = tx - eye.x;
      double dy = ty - eye.y;
      double dz = tz - eye.z;
      double horiz = Math.sqrt(dx * dx + dz * dz);
      if (horiz < 1e-4 && Math.abs(dy) < 1e-4) {
         return true;
      }
      float desiredYaw = (float)(Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0F;
      float desiredPitch = (float)(-(Mth.atan2(dy, horiz) * (180.0 / Math.PI)));
      float yawErr = Math.abs(Mth.wrapDegrees(desiredYaw - girl.yHeadRot));
      float pitchErr = Math.abs(desiredPitch - girl.getXRot());
      return yawErr <= maxYawDeg && pitchErr <= maxPitchDeg;
   }
}
