package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.config.SexmodConfig;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.network.JennySceneInputPayload;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

@Environment(EnvType.CLIENT)
public final class GirlSceneInputController {
   private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("sexmod", "main"));
   private static final KeyMapping RESET_KEY = KeyMappingHelper.registerKeyMapping(
      new KeyMapping("key.sexmod.reset", Type.KEYBOARD, InputConstants.KEY_X, CATEGORY)
   );
   private static final KeyMapping CONTROL_SCREEN_KEY = KeyMappingHelper.registerKeyMapping(
      new KeyMapping("key.sexmod.scene_controls", Type.KEYBOARD, InputConstants.KEY_N, CATEGORY)
   );
   private static final KeyMapping SETTINGS_KEY = KeyMappingHelper.registerKeyMapping(
      new KeyMapping("key.sexmod.settings", Type.KEYBOARD, InputConstants.KEY_Z, CATEGORY)
   );
   private static final KeyMapping STATS_HUD_KEY = KeyMappingHelper.registerKeyMapping(
      new KeyMapping("key.sexmod.companion_stats", Type.KEYBOARD, InputConstants.KEY_V, CATEGORY)
   );
   // Fade editor: KP4/KP6 = fadeOut-/+, KP2/KP8 = blackHold-/+, KP1/KP3 = fadeIn-/+, KP5 = preview
   private static final KeyMapping FADE_OUT_DOWN  = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_out_down",   Type.KEYBOARD, InputConstants.KEY_NUMPAD4, CATEGORY));
   private static final KeyMapping FADE_OUT_UP    = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_out_up",     Type.KEYBOARD, InputConstants.KEY_NUMPAD6, CATEGORY));
   private static final KeyMapping FADE_HOLD_DOWN = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_hold_down",  Type.KEYBOARD, InputConstants.KEY_NUMPAD2, CATEGORY));
   private static final KeyMapping FADE_HOLD_UP   = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_hold_up",    Type.KEYBOARD, InputConstants.KEY_NUMPAD8, CATEGORY));
   private static final KeyMapping FADE_IN_DOWN   = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_in_down",    Type.KEYBOARD, InputConstants.KEY_NUMPAD1, CATEGORY));
   private static final KeyMapping FADE_IN_UP     = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_in_up",      Type.KEYBOARD, InputConstants.KEY_NUMPAD3, CATEGORY));
   private static final KeyMapping FADE_PREVIEW   = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.sexmod.fade_preview",    Type.KEYBOARD, InputConstants.KEY_NUMPAD5, CATEGORY));
   private static boolean thrustHeld;
   private static boolean climaxHeld;

   private GirlSceneInputController() {
   }

   public static void register() {
      ClientTickEvents.END_CLIENT_TICK
         .register(
            (EndTick)client -> {
               while (CONTROL_SCREEN_KEY.consumeClick()) {
                  if (client.gui.screen() instanceof GirlSceneControlScreen) {
                     client.gui.setScreen(null);
                  } else if (client.player != null && client.level != null && findOwnedGirl(client.player).isPresent()) {
                     client.gui.setScreen(new GirlSceneControlScreen());
                  }
               }

               while (SETTINGS_KEY.consumeClick()) {
                  if (client.gui.screen() instanceof GirlSettingsScreen) {
                     client.gui.setScreen(null);
                  } else if (client.player != null && client.level != null) {
                     client.gui.setScreen(new GirlSettingsScreen());
                  }
               }

               while (STATS_HUD_KEY.consumeClick()) {
                  if (client.gui.screen() instanceof com.nxrtweetg.sexmod.client.ui.screen.GirlStatusScreen status) {
                     status.onClose();
                  } else if (client.player != null && client.level != null) {
                     GirlEntity target = findNearestCompanion(client);
                     client.gui.setScreen(new com.nxrtweetg.sexmod.client.ui.screen.GirlStatusScreen(target, null));
                  }
               }

               // Fade editor — KP4/6 fadeOut, KP2/8 blackHold, KP1/3 fadeIn, KP5 preview
               while (FADE_OUT_DOWN.consumeClick())  { SexmodConfig.setFadeDurationTicks(SexmodConfig.getFadeDurationTicks() - 1); }
               while (FADE_OUT_UP.consumeClick())    { SexmodConfig.setFadeDurationTicks(SexmodConfig.getFadeDurationTicks() + 1); }
               while (FADE_HOLD_DOWN.consumeClick()) { SexmodConfig.setFadeLeadTicks(SexmodConfig.getFadeLeadTicks() - 1); }
               while (FADE_HOLD_UP.consumeClick())   { SexmodConfig.setFadeLeadTicks(SexmodConfig.getFadeLeadTicks() + 1); }
               while (FADE_IN_DOWN.consumeClick())   { SexmodConfig.setFadeDurationTicks(SexmodConfig.getFadeDurationTicks() - 1); }
               while (FADE_IN_UP.consumeClick())     { SexmodConfig.setFadeDurationTicks(SexmodConfig.getFadeDurationTicks() + 1); }
               while (FADE_PREVIEW.consumeClick())   { GirlSceneTransitionFade.trigger(); }

               if (client.player != null
                  && client.level != null
                  && !(client.gui.screen() instanceof GirlInteractionScreen)
                  && !(client.gui.screen() instanceof GirlSceneControlScreen)
                  && !(client.gui.screen() instanceof GirlSettingsScreen)
                  && !(client.gui.screen() instanceof com.nxrtweetg.sexmod.client.ui.screen.GirlStatusScreen)) {
                  Optional<SceneGirlEntity> optional = findOwnedGirl(client.player);
                  if (optional.isEmpty()) {
                     thrustHeld = false;
                     climaxHeld = false;
                  } else {
                     SceneGirlEntity girl = optional.get();
                     int i = girl.getId();
                     // A custom interaction (headpat, talk) is not a sex scene: it locks the player in
                     // place the way the original's d3.a(false) did, but sneak and jump stay off the
                     // scene controls. Only the abort key answers.
                     if (!girl.customActionId().isEmpty()) {
                        thrustHeld = false;
                        climaxHeld = false;

                        while (RESET_KEY.consumeClick()) {
                           ClientPlayNetworking.send(new JennySceneInputPayload(i, "reset"));
                        }

                        return;
                     }

                     if (girl.trackedScenePhase() == GirlScenePhase.WAITING
                        || girl.trackedScenePhase() == GirlScenePhase.APPROACH
                        || girl.trackedScenePhase() == GirlScenePhase.WALKING
                        || (girl.trackedScenePhase() == GirlScenePhase.POSITIONING && girl.waitsForPlayerApproachTracked())) {
                        // Jenny is walking over / heading to the bed; vanilla keys stay vanilla
                        thrustHeld = false;
                        climaxHeld = false;

                        while (RESET_KEY.consumeClick()) {
                           ClientPlayNetworking.send(new JennySceneInputPayload(i, "reset"));
                        }
                        return;
                     }

                     GirlScenePhase phase = girl.trackedScenePhase();
                     GirlSceneAction action = girl.trackedActiveAction().orElse(null);
                     boolean canAcceptThrust = phase == GirlScenePhase.ACTIVE
                        || (phase == GirlScenePhase.INTRO && (action == GirlSceneAction.PRONE_DOGGY || action == GirlSceneAction.SITTING_ALT));
                     if (!canAcceptThrust) {
                        thrustHeld = false;
                     } else {
                        // vanilla keys drive the scene, as in the original (d3_class161 on InputUpdateEvent)
                        boolean flag = client.options.keyShift.isDown();
                        if (flag && !thrustHeld) {
                           ClientPlayNetworking.send(new JennySceneInputPayload(i, "thrust"));
                        } else if (!flag && thrustHeld) {
                           ClientPlayNetworking.send(new JennySceneInputPayload(i, "thrust_release"));
                        }
                        thrustHeld = flag;
                     }
                     boolean flag1 = client.options.keyJump.isDown();
                     if (flag1 && !climaxHeld) {
                        // Space ONLY finishes the scene on a full meter (CLIMAX).
                        // Space MUST NOT reset or abort the scene! Only 'X' aborts.
                        if (GirlHornyMeter.isFull()) {
                           ClientPlayNetworking.send(new JennySceneInputPayload(i, "climax"));
                           GirlHornyMeter.markFinishing();
                        }
                     }

                     climaxHeld = flag1;

                     while (RESET_KEY.consumeClick()) {
                        ClientPlayNetworking.send(new JennySceneInputPayload(i, "reset"));
                     }
                  }
               } else {
                  thrustHeld = false;
                  climaxHeld = false;
               }
            }
         );
   }

   /**
    * The original swallows the entire movement input while a scene runs (d3_class161): sneak and
    * jump are scene controls, so they must not also crouch or jump the player.
    */
   public static boolean shouldSwallowMovementInput() {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || minecraft.level == null) {
         return false;
      }

      return findOwnedGirl(minecraft.player)
         .map(girl -> girl.trackedScenePhase() == GirlScenePhase.APPROACH || GirlSceneCameraController.girlHasEmbeddedPlayer(girl))
         .orElse(false);
   }

   public static boolean shouldBlockGameplayInput() {
      return shouldSwallowMovementInput();
   }

   public static boolean shouldHideFirstPersonHands() {
      return GirlSceneCameraController.shouldHidePlayer() || GirlPreviewCameraController.isWorldOrbitAvailable();
   }

   private static GirlEntity findNearestCompanion(Minecraft client) {
      if (client.crosshairPickEntity instanceof GirlEntity picked && picked.isAlive()) {
         return picked;
      }
      Player player = client.player;
      if (player == null || client.level == null) {
         return null;
      }
      // Search ALL streamed entities (no 24-block limit!) preferring the player's permanently bound companion
      GirlEntity bound = null;
      GirlEntity nearest = null;
      double bestDist = Double.MAX_VALUE;
      for (net.minecraft.world.entity.Entity e : client.level.entitiesForRendering()) {
         if (e instanceof GirlEntity g && g.isAlive()) {
            if (g.isOwner(player)) {
               bound = g;
               break;
            }
            double d = player.distanceToSqr(g);
            if (d < bestDist) {
               bestDist = d;
               nearest = g;
            }
         }
      }
      return bound != null ? bound : nearest;
   }

   static Optional<SceneGirlEntity> findOwnedGirl(Player player) {
      return player.level()
         .getEntitiesOfClass(SceneGirlEntity.class, player.getBoundingBox().inflate(24.0), entity -> entity.isAlive())
         .stream()
         .filter(entity -> entity.trackedActivePlayer().map(uuid -> uuid.equals(player.getUUID())).orElse(false))
         // a custom interaction owns her with the scene phase still IDLE, so it needs its own clause -
         // without it the player keeps full control while she walks over for a headpat
         .filter(
            entity -> entity.trackedScenePhase() != GirlScenePhase.IDLE
               || entity.shouldRenderPlayerTracked()
               || !entity.customActionId().isEmpty()
         )
         .min(Comparator.comparingDouble(player::distanceToSqr));
   }

   static void sendSceneTuneInput(Minecraft client, String inputId) {
      if (client.player != null) {
         findOwnedGirl(client.player).ifPresent(jenny -> ClientPlayNetworking.send(new JennySceneInputPayload(jenny.getId(), inputId)));
      }
   }

   static void sendSceneControlInput(Minecraft client, String inputId) {
      if (client.player != null) {
         findOwnedGirl(client.player).ifPresent(jenny -> ClientPlayNetworking.send(new JennySceneInputPayload(jenny.getId(), inputId)));
      }
   }
}
