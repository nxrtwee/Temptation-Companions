package com.nxrtweetg.sexmod.girls.scene;

import java.util.Optional;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Exact 1.12.2 scene metadata and camera/player placement table extracted from {@code fp.java},
 * {@code em.java}, and the character entity classes ({@code ex}, {@code el}, {@code e0},
 * {@code eb}, {@code fn}, {@code fz}, {@code ev}, {@code ff}, {@code e3}).
 *
 * <p>Separates physical server-side {@code ServerPlayer} placement (clamped to never sink into the
 * floor or void, keeping native F5 third-person camera unobstructed) from exact first-person eye
 * framing used on the client.
 */
public final class GirlSceneStateSpec {
   private GirlSceneStateSpec() {
   }

   public record StateMeta(int transitionTicks, boolean hasPlayer, boolean useBoyCam, boolean hideNameTag) {
   }

   public record PlayerAnchor(Vec3 position, float yaw, float pitch) {
   }

   public static StateMeta meta(GirlSceneAction action, GirlScenePhase phase, boolean thrusting) {
      if (action == null || phase == null || phase == GirlScenePhase.IDLE) {
         return new StateMeta(0, false, false, false);
      }

      if (phase == GirlScenePhase.APPROACH || phase == GirlScenePhase.WALKING) {
         return new StateMeta(2, false, false, false);
      }

      if (phase == GirlScenePhase.PAYMENT) {
         return new StateMeta(5, true, false, false);
      }

      if (phase == GirlScenePhase.POSITIONING) {
         if (action == GirlSceneAction.ANAL || action == GirlSceneAction.ANAL_ALT) {
            return new StateMeta(5, false, false, false);
         }
         return new StateMeta(2, false, false, false);
      }

      if (phase == GirlScenePhase.WAITING) {
         return new StateMeta(0, false, false, false);
      }

      boolean climax = phase == GirlScenePhase.CLIMAX;
      boolean intro = phase == GirlScenePhase.INTRO;

      return switch (action) {
         case STRIP -> new StateMeta(5, false, false, false);
         case BLOWJOB, KOBOLD_BLOWJOB -> new StateMeta(climax ? 0 : 2, true, false, false);
         case DOGGY -> new StateMeta(intro ? 0 : 2, true, false, false);
         case PRONE_DOGGY -> new StateMeta(intro ? 0 : (!thrusting || climax ? 2 : 0), true, true, true);
         case COWGIRL -> new StateMeta(intro ? 0 : (climax ? 2 : 10), true, false, false);
         case REVERSE_COWGIRL -> new StateMeta(intro ? 0 : (!thrusting || climax ? 2 : 0), true, true, false);
         case MISSIONARY -> new StateMeta(intro ? 0 : 2, true, false, false);
         case MATING_PRESS -> new StateMeta(climax ? 2 : 0, true, false, false);
         case ANAL, ANAL_ALT -> new StateMeta(intro ? 0 : (!thrusting || climax ? 2 : 0), true, false, false);
         case KOBOLD_ANAL -> new StateMeta(climax ? 2 : 0, true, false, false);
         case BOOBJOB -> new StateMeta(0, true, false, true);
         case TOUCH_BOOBS -> new StateMeta(intro ? 0 : 2, true, false, false);
         case DEEPTHROAT -> new StateMeta(intro ? 0 : 2, true, true, false);
         case FACEFUCK -> new StateMeta(0, true, true, true);
         case SITTING -> new StateMeta(intro ? 0 : 5, true, false, false);
         case SITTING_ALT -> new StateMeta(intro ? 0 : 2, true, false, false);
         case BEE_SEX -> new StateMeta(climax ? 2 : 0, true, false, false);
         case NELSON -> new StateMeta(0, true, false, true);
         case THREESOME -> new StateMeta(0, true, false, true);
         case HEAD_PAT -> new StateMeta(0, true, false, false);
      };
   }

   public static StateMeta metaForCustom(String customActionId, boolean showsPartner, boolean usesBoyCam) {
      if (customActionId == null || customActionId.isEmpty()) {
         return new StateMeta(0, false, false, false);
      }
      return new StateMeta(2, showsPartner, usesBoyCam, usesBoyCam);
   }

   /**
    * Exact {@code em.a(side, up, forward, yawOffset, pitch)} offset formula from 1.12.2 {@code em.java}.
    */
   public static Vec3 applyEmOffset(Vec3 origin, float refYaw, double side, double up, double forward) {
      double yawRad = Math.toRadians(refYaw);
      double sideRad = Math.toRadians(refYaw + 90.0F);
      return new Vec3(
         origin.x - Math.sin(sideRad) * side - Math.sin(yawRad) * forward,
         origin.y + up,
         origin.z + Math.cos(sideRad) * side + Math.cos(yawRad) * forward
      );
   }

   /**
    * Exact {@code ck.a(Vec3d, yaw)} horizontal rotation from 1.12.2 ({@code em.a} / {@code ck}).
    */
   public static Vec3 rotateLocal(Vec3 local, float yaw) {
      double rad = Math.toRadians(yaw);
      double cos = Math.cos(rad);
      double sin = Math.sin(rad);
      return new Vec3(
         -cos * local.x - sin * local.z,
         local.y,
         -sin * local.x + cos * local.z
      );
   }

   /**
    * Computes the safe physical feet anchor for {@code ServerPlayer} so the entity is never sunk below
    * floor level (preventing void/air checks and allowing F5 third-person camera to orbit cleanly).
    */
   public static Optional<PlayerAnchor> playerAnchor(
      String character,
      GirlSceneAction action,
      GirlScenePhase phase,
      boolean thrusting,
      boolean cameraCueActive,
      boolean hasBedAnchor,
      Vec3 girlTargetPos,
      float girlTargetYaw,
      double playerEyeHeight
   ) {
      Optional<PlayerAnchor> eyeAnchor = firstPersonCameraAnchor(
         character, action, phase, thrusting, cameraCueActive, hasBedAnchor, girlTargetPos, girlTargetYaw, playerEyeHeight
      );
      if (eyeAnchor.isEmpty()) {
         return Optional.empty();
      }
      PlayerAnchor eye = eyeAnchor.get();
      double feetY = Math.max(girlTargetPos.y, eye.position().y - playerEyeHeight);
      return Optional.of(new PlayerAnchor(new Vec3(eye.position().x, feetY, eye.position().z), eye.yaw(), eye.pitch()));
   }

   /**
    * Computes the exact 1.12.2 first-person camera eye world position and initial look angles for the
    * given scene state, including keyframe-gated camera switches ({@code boobjob_camera}) and
    * mattress-top bed origin compensation.
    */
   public static Optional<PlayerAnchor> firstPersonCameraAnchor(
      String character,
      GirlSceneAction action,
      GirlScenePhase phase,
      boolean thrusting,
      boolean cameraCueActive,
      boolean hasBedAnchor,
      Vec3 girlTargetPos,
      float girlTargetYaw,
      double playerEyeHeight
   ) {
      Optional<PlayerAnchor> raw = rawFirstPersonCameraAnchor(
         character, action, phase, thrusting, cameraCueActive, hasBedAnchor, girlTargetPos, girlTargetYaw, playerEyeHeight
      );
      if (raw.isEmpty()) {
         return Optional.empty();
      }
      Vec3 offset = baselineCameraOffset(action, phase, cameraCueActive);
      if (offset.equals(Vec3.ZERO)) {
         return raw;
      }
      PlayerAnchor anchor = raw.get();
      return Optional.of(new PlayerAnchor(applyCameraOffset(anchor.position(), anchor.yaw(), offset.x, offset.y, offset.z), anchor.yaw(), anchor.pitch()));
   }

   public static Vec3 applyCameraOffset(Vec3 basePos, float refYaw, double distance, double height, double side) {
      if (distance == 0.0 && height == 0.0 && side == 0.0) {
         return basePos;
      }
      double rad = Math.toRadians(refYaw);
      Vec3 away = new Vec3(Math.sin(rad), 0.0, -Math.cos(rad));
      Vec3 right = new Vec3(-Math.cos(rad), 0.0, -Math.sin(rad));
      return basePos.add(away.scale(distance)).add(right.scale(side)).add(0.0, height, 0.0);
   }

   /**
    * Hardcoded per-scene/per-phase camera offsets tuned in-game (stored in {@code (distance, height, side)}
    * relative to the active camera facing yaw). When {@code BLOWJOB} cuts to side-view on {@code bjiMSG10}
    * during {@code INTRO}, it immediately adopts {@code ACTIVE}'s framing.
    */
   public static Vec3 baselineCameraOffset(GirlSceneAction action, GirlScenePhase phase, boolean cameraCueActive) {
      if (action == null || phase == null) {
         return Vec3.ZERO;
      }
      if (phase == GirlScenePhase.PAYMENT) {
         return switch (action) {
            case BLOWJOB, KOBOLD_BLOWJOB, BOOBJOB, TOUCH_BOOBS, DOGGY, KOBOLD_ANAL, SITTING -> new Vec3(-0.2, 0.0, 0.0);
            default -> Vec3.ZERO;
         };
      }
      if (action == GirlSceneAction.BLOWJOB) {
         if (phase == GirlScenePhase.CLIMAX) {
            return new Vec3(-0.2, 0.0, 0.0);
         }
         boolean sideView = cameraCueActive || phase == GirlScenePhase.ACTIVE;
         return sideView ? new Vec3(-0.2, 0.0, -0.4) : new Vec3(-0.45, 0.0, 0.0);
      }
      if (action == GirlSceneAction.SITTING && (phase == GirlScenePhase.INTRO || phase == GirlScenePhase.ACTIVE || phase == GirlScenePhase.CLIMAX)) {
         return new Vec3(0.15, -0.6, 0.0);
      }
      if (phase != GirlScenePhase.INTRO && phase != GirlScenePhase.ACTIVE) {
         return Vec3.ZERO;
      }
      return switch (action) {
         case PRONE_DOGGY -> new Vec3(-0.2, -0.1, 0.0);
         case ANAL -> new Vec3(-1.0, 0.0, 0.3);
         case ANAL_ALT -> new Vec3(-1.0, -0.15, 0.3);
         case SITTING_ALT -> new Vec3(0.3, -1.1, 0.0);
         case BEE_SEX -> new Vec3(1.15, 0.0, 0.0);
         default -> Vec3.ZERO;
      };
   }

   private static Optional<PlayerAnchor> rawFirstPersonCameraAnchor(
      String character,
      GirlSceneAction action,
      GirlScenePhase phase,
      boolean thrusting,
      boolean cameraCueActive,
      boolean hasBedAnchor,
      Vec3 girlTargetPos,
      float girlTargetYaw,
      double playerEyeHeight
   ) {
      if (action == null || phase == null || girlTargetPos == null) {
         return Optional.empty();
      }
      StateMeta m = meta(action, phase, thrusting);
      if (!m.hasPlayer()) {
         return Optional.empty();
      }

      float faceGirlYaw = Mth.wrapDegrees(girlTargetYaw + 180.0F);

      if (phase == GirlScenePhase.PAYMENT) {
         // Original ex.func_70619_bc: player stands 1.0 block in front of girl at base without forward offset
         Vec3 base = girlTargetPos.add(horizontalForward(girlTargetYaw));
         Vec3 pos = applyEmOffset(base, faceGirlYaw, 0.0, playerEyeHeight, 0.0);
         return Optional.of(new PlayerAnchor(pos, faceGirlYaw, 20.0F));
      }

      return switch (action) {
         case BLOWJOB -> {
            Vec3 base = girlTargetPos.add(horizontalForward(girlTargetYaw));
            if (phase == GirlScenePhase.CLIMAX) {
               yield Optional.of(new PlayerAnchor(applyEmOffset(base, faceGirlYaw, 0.0, playerEyeHeight, 0.0), faceGirlYaw, 70.0F));
            }
            boolean sideView = cameraCueActive || phase == GirlScenePhase.ACTIVE;
            if (!sideView) {
               yield Optional.of(new PlayerAnchor(applyEmOffset(base, faceGirlYaw, 0.0, playerEyeHeight, -0.25), faceGirlYaw, 0.0F));
            }
            Vec3 pos = applyEmOffset(base, faceGirlYaw, -0.75, playerEyeHeight - 0.8, -0.55);
            yield Optional.of(new PlayerAnchor(pos, Mth.wrapDegrees(faceGirlYaw + 60.0F), -3.0F));
         }
         case KOBOLD_BLOWJOB -> {
            if (phase == GirlScenePhase.INTRO && cameraCueActive) {
               Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.5, 0.5, -0.6875), faceGirlYaw));
               yield Optional.of(new PlayerAnchor(pos, Mth.wrapDegrees(faceGirlYaw - 40.0F), 0.0F));
            }
            double forward = (phase == GirlScenePhase.ACTIVE && thrusting) ? -0.8 : -1.0;
            Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.0, 0.625, forward), faceGirlYaw));
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, 0.0F));
         }
         case BOOBJOB -> {
            Vec3 base = girlTargetPos.add(horizontalForward(girlTargetYaw));
            if ("goblin".equals(character)) {
               float pitch = (cameraCueActive || phase == GirlScenePhase.ACTIVE || phase == GirlScenePhase.CLIMAX) ? 70.0F : 0.0F;
               yield Optional.of(new PlayerAnchor(applyEmOffset(base, faceGirlYaw, 0.0, playerEyeHeight, 0.0), faceGirlYaw, pitch));
            }
            if (phase == GirlScenePhase.ACTIVE && thrusting) {
               yield Optional.of(new PlayerAnchor(applyEmOffset(base, faceGirlYaw, 0.0, playerEyeHeight, 0.2), faceGirlYaw, 70.0F));
            }
            boolean sideView = cameraCueActive || phase == GirlScenePhase.ACTIVE || phase == GirlScenePhase.CLIMAX;
            if (!sideView) {
               yield Optional.of(new PlayerAnchor(applyEmOffset(base, faceGirlYaw, 0.0, playerEyeHeight, 0.0), faceGirlYaw, 0.0F));
            }
            Vec3 pos = applyEmOffset(base, faceGirlYaw, -0.7, playerEyeHeight - 0.6, 0.2);
            yield Optional.of(new PlayerAnchor(pos, Mth.wrapDegrees(faceGirlYaw + 60.0F), -3.0F));
         }
         case TOUCH_BOOBS, THREESOME -> {
            Vec3 pos = girlTargetPos.add(horizontalForward(girlTargetYaw).scale(0.65)).add(0.0, playerEyeHeight, 0.0);
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, 15.0F));
         }
         case DEEPTHROAT -> {
            Vec3 pos = applyEmOffset(girlTargetPos, faceGirlYaw, 0.0, playerEyeHeight, 1.35);
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, 30.0F));
         }
         case FACEFUCK -> {
            Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.0, 2.5625, -0.3125), faceGirlYaw));
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, 0.0F));
         }
         case BEE_SEX -> {
            Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.0, playerEyeHeight, 0.2), faceGirlYaw));
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, 15.0F));
         }
         case NELSON -> {
            Vec3 local = phase == GirlScenePhase.INTRO
               ? new Vec3(0.0, playerEyeHeight - 0.15625, -0.8859375)
               : new Vec3(0.0, playerEyeHeight - 0.44375, -0.7875);
            yield Optional.of(new PlayerAnchor(girlTargetPos.add(rotateLocal(local, faceGirlYaw)), faceGirlYaw, 0.0F));
         }
         case DOGGY -> {
            if ("slime".equals(character) || !hasBedAnchor) {
               Vec3 slimeBase = girlTargetPos.add(0.0, 0.35, 0.0);
               Vec3 pos = applyEmOffset(slimeBase, girlTargetYaw, -0.4, playerEyeHeight - 0.8, -0.2);
               yield Optional.of(new PlayerAnchor(pos, Mth.wrapDegrees(girlTargetYaw + 60.0F), -3.0F));
            }
            // Exact 1.12.2 ex.func_70619_bc: player stands at girl standPos + em.a(0, 0, 0.4, 0, 60)
            Vec3 pos = applyEmOffset(girlTargetPos, girlTargetYaw, 0.0, playerEyeHeight, 0.4);
            yield Optional.of(new PlayerAnchor(pos, girlTargetYaw, 60.0F));
         }
         case PRONE_DOGGY -> {
            // Exact 1.12.2 e0.d(): after Bia advances +1.0 onto the bed (v5 = v4 + forward), player eyes sit
            // at v4 + (0, 1.1875, 0.5) = v5 + (0, 1.1875, -0.5) while waiting for first boyCam bone sample
            double forward = hasBedAnchor ? -0.5 : 0.5;
            Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.0, 1.1875, forward), girlTargetYaw));
            yield Optional.of(new PlayerAnchor(pos, girlTargetYaw, 60.0F));
         }
         case MISSIONARY -> {
            Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.0, playerEyeHeight, 0.1), girlTargetYaw));
            yield Optional.of(new PlayerAnchor(pos, girlTargetYaw, 35.0F));
         }
         case COWGIRL -> {
            Vec3 bedBase = girlTargetPos.add(0.0, hasBedAnchor ? 0.5625 : 0.0, 0.0);
            Vec3 pos = bedBase.add(rotateLocal(new Vec3(0.0, playerEyeHeight - 1.0, -1.8125), faceGirlYaw));
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, -15.0F));
         }
         case REVERSE_COWGIRL -> Optional.of(new PlayerAnchor(girlTargetPos.add(0.0, playerEyeHeight, 0.0), faceGirlYaw, 0.0F));
         case ANAL, ANAL_ALT -> {
            Vec3 bedBase = girlTargetPos.add(0.0, hasBedAnchor ? 0.5625 : 0.0, 0.0);
            Vec3 pos = bedBase.add(rotateLocal(new Vec3(-0.3, playerEyeHeight - 1.0, -0.5), faceGirlYaw));
            yield Optional.of(new PlayerAnchor(pos, faceGirlYaw, 10.0F));
         }
         case KOBOLD_ANAL -> {
            Vec3 pos = girlTargetPos.add(rotateLocal(new Vec3(0.0, 0.5625, 0.5625), faceGirlYaw));
            yield Optional.of(new PlayerAnchor(pos, girlTargetYaw, 0.0F));
         }
         case MATING_PRESS -> {
            Vec3 local = phase == GirlScenePhase.CLIMAX
               ? new Vec3(0.0, 1.1875, 0.125)
               : new Vec3(0.0, 0.4375, -0.6875);
            float pitch = phase == GirlScenePhase.CLIMAX ? 70.0F : 10.0F;
            yield Optional.of(new PlayerAnchor(girlTargetPos.add(rotateLocal(local, faceGirlYaw)), faceGirlYaw, pitch));
         }
         case SITTING, SITTING_ALT -> {
            Vec3 bedBase = girlTargetPos.add(0.0, hasBedAnchor ? 0.5625 : 0.0, 0.0);
            boolean sittingThrust = phase == GirlScenePhase.CLIMAX
               || (thrusting && !(action == GirlSceneAction.SITTING && "luna".equals(character)));
            Vec3 local = sittingThrust
               ? new Vec3(0.0, playerEyeHeight - 0.160625, -0.9925)
               : new Vec3(0.0, playerEyeHeight - 0.075, -0.7109375);
            yield Optional.of(new PlayerAnchor(bedBase.add(rotateLocal(local, faceGirlYaw)), faceGirlYaw, 0.0F));
         }
         default -> Optional.of(new PlayerAnchor(girlTargetPos.add(horizontalForward(girlTargetYaw)).add(0.0, playerEyeHeight, 0.0), faceGirlYaw, 0.0F));
      };
   }

   private static Vec3 horizontalForward(float yaw) {
      double rad = Math.toRadians(yaw);
      return new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
   }
}
