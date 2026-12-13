package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneStateSpec;
import java.util.Optional;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Holds first-person camera state for an active embedded scene:
 * <ul>
 *   <li>Live {@code boyCam} (or {@code Head2} fallback when a clothed geo lacks {@code boyCam}) for
 *       {@code useBoyCam} scenes.</li>
 *   <li>Exact 1.12.2 per-state first-person camera eye anchor ({@code em.a(...)}) for
 *       non-{@code boyCam} scenes.</li>
 *   <li>Temporary per-scene, per-phase offsets from {@link GirlSceneCameraConfig}.</li>
 * </ul>
 * Only consumed in first-person; native F5 third-person camera orbits the physical player cleanly.
 */
@OnlyIn(Dist.CLIENT)
public final class GirlSceneCameraState {
   private static volatile int activeGirlEntityId = -1;
   private static volatile boolean sceneCameraEnabled;
   private static volatile boolean boyCamEnabled;
   private static volatile Vec3 boyCamWorldPos;

   private GirlSceneCameraState() {
   }

   public static void setActiveGirl(int entityId, boolean useSceneCamera, boolean useBoyCam) {
      if (activeGirlEntityId != entityId || !useSceneCamera || !useBoyCam) {
         boyCamWorldPos = null;
      }
      activeGirlEntityId = entityId;
      sceneCameraEnabled = useSceneCamera;
      boyCamEnabled = useBoyCam;
   }

   public static void updateBoyCamPos(int entityId, Vec3 worldPos) {
      if (entityId == activeGirlEntityId && sceneCameraEnabled && boyCamEnabled && worldPos != null) {
         boyCamWorldPos = worldPos;
      }
   }

   public static Optional<Vec3> activeFirstPersonPos(float partialTick) {
      if (!sceneCameraEnabled || activeGirlEntityId == -1) {
         return Optional.empty();
      }
      Minecraft client = Minecraft.getInstance();
      if (client.level == null || client.player == null) {
         return Optional.empty();
      }
      Entity entity = client.level.getEntity(activeGirlEntityId);
      if (!(entity instanceof SceneGirlEntity girl) || !girl.customActionId().isEmpty()) {
         return Optional.empty();
      }

      Optional<GirlSceneStateSpec.PlayerAnchor> anchor = girl.firstPersonSceneCameraAnchor(
         partialTick, client.player.getEyeHeight()
      );
      GirlSceneAction action = girl.trackedActiveAction().orElse(null);
      GirlScenePhase phase = girl.trackedScenePhase();
      boolean usingLiveBoyCam = boyCamEnabled && boyCamWorldPos != null;
      Vec3 basePos = usingLiveBoyCam ? boyCamWorldPos : anchor.map(GirlSceneStateSpec.PlayerAnchor::position).orElse(null);
      if (basePos == null) {
         return Optional.empty();
      }

      if (action == null || phase == GirlScenePhase.IDLE) {
         return Optional.of(basePos);
      }

      boolean cameraCue = girl.trackedCameraCueActive();
      float refYaw = anchor.map(GirlSceneStateSpec.PlayerAnchor::yaw)
         .orElse(Mth.wrapDegrees(girl.trackedSceneYaw() + 180.0F));
      if (usingLiveBoyCam) {
         Vec3 baseline = GirlSceneStateSpec.baselineCameraOffset(action, phase, cameraCue);
         basePos = GirlSceneStateSpec.applyCameraOffset(basePos, refYaw, baseline.x, baseline.y, baseline.z);
      }

      GirlScenePhase configPhase = (action == GirlSceneAction.BLOWJOB && phase == GirlScenePhase.INTRO && cameraCue)
         ? GirlScenePhase.ACTIVE
         : phase;
      double dist = GirlSceneCameraConfig.distanceOffset(action, configPhase);
      double height = GirlSceneCameraConfig.verticalOffset(action, configPhase);
      double side = GirlSceneCameraConfig.lateralOffset(action, configPhase);
      return Optional.of(GirlSceneStateSpec.applyCameraOffset(basePos, refYaw, dist, height, side));
   }

   public static void clear() {
      activeGirlEntityId = -1;
      sceneCameraEnabled = false;
      boyCamEnabled = false;
      boyCamWorldPos = null;
   }
}
