package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.network.SyncCompanionPreviewPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Coordinates the unrestricted companion preview state and rotatable orbiting world camera
 * rendered behind {@code GirlStatusScreen}. Works cleanly alongside multiplayer because each
 * client orbits its own bound companion locally while the server ref-counts chunk tickets.
 */
@OnlyIn(Dist.CLIENT)
public final class GirlPreviewCameraController {
   public record CameraPose(Vec3 pos, float yaw, float pitch) {
   }

   private static boolean active;
   private static int targetEntityId = -1;
   private static Vec3 fallbackPos;
   private static String fallbackDimension = "";
   private static SyncCompanionPreviewPayload latestPayload;

   private static float orbitYaw = 35.0F;
   private static float orbitPitch = 22.0F;
   private static float orbitDist = 3.4F;
   private static float smoothYaw = 35.0F;
   private static float smoothPitch = 22.0F;
   private static float smoothDist = 3.4F;

   private GirlPreviewCameraController() {
   }

   public static void activate(int entityId) {
      active = true;
      targetEntityId = entityId;
      orbitPitch = 22.0F;
      orbitDist = 3.4F;
      smoothPitch = orbitPitch;
      smoothDist = orbitDist;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level != null && entityId >= 0 && mc.level.getEntity(entityId) instanceof GirlEntity g) {
         orbitYaw = Mth.wrapDegrees(g.yBodyRot + 180.0F + 28.0F);
         smoothYaw = orbitYaw;
         fallbackPos = g.position();
         fallbackDimension = mc.level.dimension().location().toString();
      }
   }

   public static void updateFromServer(SyncCompanionPreviewPayload payload) {
      latestPayload = payload;
      if (payload == null || !payload.available()) {
         return;
      }
      // Keep an explicitly targeted non-owned companion if the player inspected one via crosshair
      Minecraft mc = Minecraft.getInstance();
      if (targetEntityId >= 0 && mc.level != null && mc.player != null
         && mc.level.getEntity(targetEntityId) instanceof GirlEntity cur
         && cur.hasOwner() && !cur.isOwner(mc.player)) {
         return;
      }
      if (payload.entityId() >= 0) {
         targetEntityId = payload.entityId();
      }
      fallbackPos = new Vec3(payload.x(), payload.y(), payload.z());
      fallbackDimension = payload.dimensionId();
   }

   public static SyncCompanionPreviewPayload latestPayload() {
      return latestPayload;
   }

   public static void deactivate() {
      active = false;
      targetEntityId = -1;
   }

   public static void clearAll() {
      active = false;
      targetEntityId = -1;
      latestPayload = null;
      fallbackPos = null;
      fallbackDimension = "";
   }

   public static boolean isActive() {
      return active;
   }

   public static void dragOrbit(double dx, double dy) {
      orbitYaw = Mth.wrapDegrees(orbitYaw - (float)(dx * 0.45));
      orbitPitch = Math.clamp(orbitPitch + (float)(dy * 0.35), -10.0F, 72.0F);
   }

   public static void zoom(double scrollY) {
      orbitDist = Math.clamp(orbitDist - (float)(scrollY * 0.45), 2.0F, 11.0F);
   }

   /** Returns the live client entity if streamed into the local player's current dimension. */
   public static GirlEntity resolveStreamedCompanion() {
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         return null;
      }
      if (targetEntityId >= 0 && mc.level.getEntity(targetEntityId) instanceof GirlEntity g && g.isAlive()) {
         return g;
      }
      if (mc.player != null) {
         for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof GirlEntity g && g.isAlive() && g.isOwner(mc.player)) {
               targetEntityId = g.getId();
               return g;
            }
         }
      }
      return null;
   }

   /** True when the companion is rendered live in the client world so the orbit camera shows her directly. */
   public static boolean isWorldOrbitAvailable() {
      return active && resolveStreamedCompanion() != null;
   }

   public static CameraPose computeOrbitPose(float partialTick) {
      if (!active) {
         return null;
      }
      GirlEntity girl = resolveStreamedCompanion();
      if (girl == null) {
         return null;
      }
      smoothYaw = Mth.rotLerp(0.22F, smoothYaw, orbitYaw);
      smoothPitch = Mth.lerp(0.22F, smoothPitch, orbitPitch);
      smoothDist = Mth.lerp(0.22F, smoothDist, orbitDist);

      double fx = Mth.lerp(partialTick, girl.xo, girl.getX());
      double fy = Mth.lerp(partialTick, girl.yo, girl.getY()) + girl.getBbHeight() * 0.56;
      double fz = Mth.lerp(partialTick, girl.zo, girl.getZ());
      Vec3 focus = new Vec3(fx, fy, fz);

      // Offset focus slightly right along camera's right vector so the companion stands cleanly left of the HUD card
      double yawRad = Math.toRadians(smoothYaw);
      double pitchRad = Math.toRadians(smoothPitch);
      double cosP = Math.cos(pitchRad);

      double offsetX = Math.sin(yawRad) * cosP * smoothDist;
      double offsetY = Math.sin(pitchRad) * smoothDist;
      double offsetZ = Math.cos(yawRad) * cosP * smoothDist;

      // Shift look target rightward relative to camera view so companion sits cleanly centered in open left viewport
      double rightX = Math.cos(yawRad) * 0.95;
      double rightZ = -Math.sin(yawRad) * 0.95;
      Vec3 camPos = focus.add(offsetX + rightX, offsetY, offsetZ + rightZ);
      Vec3 lookAt = focus.add(rightX, 0.0, rightZ);

      double dx = lookAt.x - camPos.x;
      double dy = lookAt.y - camPos.y;
      double dz = lookAt.z - camPos.z;
      double horiz = Math.sqrt(dx * dx + dz * dz);
      float camYaw = (float)(Math.toDegrees(Math.atan2(dz, dx)) - 90.0);
      float camPitch = (float)(-Math.toDegrees(Math.atan2(dy, horiz)));

      return new CameraPose(camPos, camYaw, camPitch);
   }
}
