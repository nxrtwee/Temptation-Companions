package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneBodyConfig;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

@OnlyIn(Dist.CLIENT)
public final class GirlSceneCameraTuner {
   private GirlSceneCameraTuner() {
   }

   public static void register() {
   }

   public static void updateDistance(Minecraft client, double delta) {
      adjustCameraField(client, GirlSceneCameraConfig.Field.DISTANCE, "camera dist", delta);
   }

   public static void updateVertical(Minecraft client, double delta) {
      adjustCameraField(client, GirlSceneCameraConfig.Field.VERTICAL, "camera height", delta);
   }

   public static void updateLateral(Minecraft client, double delta) {
      adjustCameraField(client, GirlSceneCameraConfig.Field.LATERAL, "camera side", delta);
   }

   public static void updateBreastScale(Minecraft client, double delta) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         double val = GirlSceneBodyConfig.adjustBreastScale(girl.characterId(), action, delta);
         if (client.player != null) {
            client.player.displayClientMessage(Component.literal(String.format("%s breasts: %.2f", action.legacyId(), val)), true);
         }
      }
   }

   public static void updateBootyScale(Minecraft client, double delta) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         double val = GirlSceneBodyConfig.adjustBootyScale(girl.characterId(), action, delta);
         if (client.player != null) {
            client.player.displayClientMessage(Component.literal(String.format("%s booty: %.2f", action.legacyId(), val)), true);
         }
      }
   }

   public static void resetScales(Minecraft client) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         GirlSceneBodyConfig.setBreastScale(girl.characterId(), action, 1.0);
         GirlSceneBodyConfig.setBootyScale(girl.characterId(), action, 1.0);
         if (client.player != null) {
            client.player.displayClientMessage(Component.literal("Size reset to 1.00"), true);
         }
      }
   }

   public static void resetCamera(Minecraft client) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         GirlScenePhase phase = activeCameraPhase(girl);
         GirlSceneCameraConfig.reset(action, phase);
         if (client.player != null) {
            client.player.displayClientMessage(
               Component.literal(String.format("%s %s camera reset to 0.00", action.legacyId(), phaseLabel(phase))), true
            );
         }
      }
   }

   public static void setCameraField(Minecraft client, GirlSceneCameraConfig.Field field, double value) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         GirlSceneCameraConfig.set(action, activeCameraPhase(girl), field, value);
      }
   }

   public static double cameraField(Minecraft client, GirlSceneCameraConfig.Field field) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      return action == null ? 0.0 : GirlSceneCameraConfig.get(action, activeCameraPhase(girl), field);
   }

   public static void setBreastScale(Minecraft client, double value) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         GirlSceneBodyConfig.setBreastScale(girl.characterId(), action, value);
      }
   }

   public static void setBootyScale(Minecraft client, double value) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         GirlSceneBodyConfig.setBootyScale(girl.characterId(), action, value);
      }
   }

   public static double breastScale(Minecraft client) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      return action == null ? 1.0 : GirlSceneBodyConfig.breastScale(girl.characterId(), action);
   }

   public static double bootyScale(Minecraft client) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      return action == null ? 1.0 : GirlSceneBodyConfig.bootyScale(girl.characterId(), action);
   }

   private static void adjustCameraField(Minecraft client, GirlSceneCameraConfig.Field field, String label, double delta) {
      SceneGirlEntity girl = currentGirl(client);
      GirlSceneAction action = girl == null ? null : girl.trackedActiveAction().orElse(null);
      if (action != null) {
         GirlScenePhase phase = activeCameraPhase(girl);
         double value = GirlSceneCameraConfig.adjust(action, phase, field, delta);
         if (client.player != null) {
            client.player.displayClientMessage(
               Component.literal(String.format("%s %s %s: %+.2f", action.legacyId(), phaseLabel(phase), label, value)), true
            );
         }
      }
   }

   private static SceneGirlEntity currentGirl(Minecraft client) {
      return client.player == null ? null : GirlSceneInputController.findOwnedGirl(client.player).orElse(null);
   }

   private static GirlScenePhase activeCameraPhase(SceneGirlEntity girl) {
      return GirlSceneCameraConfig.normalizePhase(girl.trackedScenePhase());
   }

   private static String phaseLabel(GirlScenePhase phase) {
      return phase.name().toLowerCase();
   }
}
