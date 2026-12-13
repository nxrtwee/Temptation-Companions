package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneStateSpec;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.EndTick;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;

/**
 * Coordinates player visibility, physics pin during embedded scenes, and locked partner skin
 * lookup without modifying {@code Player.isInvisible()} or blocking native F5 perspective switching.
 */
@Environment(EnvType.CLIENT)
public final class GirlSceneCameraController {
   private static UUID lockedSkinSceneGirl;
   private static Identifier lockedPartnerSkin;
   private static boolean lockedPartnerSlim;
   private static boolean managingPlayerNoPhysics;
   private static int lastSeenFadeSignal = -1;

   private GirlSceneCameraController() {
   }

   public static void register() {
      ClientTickEvents.END_CLIENT_TICK.register((EndTick) GirlSceneCameraController::tickClient);
      ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onDisconnect(client));
   }

   public static Identifier getLockedPartnerSkin() {
      return lockedPartnerSkin;
   }

   public static boolean isLockedPartnerSlim() {
      return lockedPartnerSlim;
   }

   /**
    * Mirrors 1.12.2 {@code l.a(RenderPlayerEvent$Pre)}: hides the player entity (never via
    * {@code setInvisible(true)}) whenever a live scene binds that player and {@code hasPlayer} is true.
    */
   public static boolean shouldHidePlayerEntity(Player player) {
      if (player == null || player.level() == null) {
         return false;
      }

      UUID playerId = player.getUUID();
      for (SceneGirlEntity girl : player.level().getEntitiesOfClass(SceneGirlEntity.class, player.getBoundingBox().inflate(32.0))) {
         if (girl.isRemoved()) {
            continue;
         }
         UUID bound = girl.trackedActivePlayer().orElse(null);
         if (bound == null || !bound.equals(playerId)) {
            continue;
         }
         if (girlHasEmbeddedPlayer(girl)) {
            return true;
         }
      }

      return false;
   }

   public static boolean shouldHidePlayer() {
      Minecraft client = Minecraft.getInstance();
      return client.player != null && shouldHidePlayerEntity(client.player);
   }

   public static boolean usesBoyCam(SceneGirlEntity girl) {
      if (girl == null) {
         return false;
      }
      String customId = girl.customActionId();
      if (!customId.isEmpty()) {
         return GirlSceneStateSpec.metaForCustom(
            customId,
            girl.shouldRenderPlayerTracked(),
            girl.customUsesBoyCam()
         ).useBoyCam();
      }
      GirlSceneAction action = girl.trackedActiveAction().orElse(null);
      GirlScenePhase phase = girl.trackedScenePhase();
      boolean thrusting = girl.isThrustingTracked();
      return GirlSceneStateSpec.meta(action, phase, thrusting).useBoyCam();
   }

   public static boolean girlHasEmbeddedPlayer(SceneGirlEntity girl) {
      if (girl == null) {
         return false;
      }
      if (!girl.customActionId().isEmpty()) {
         return girl.shouldRenderPlayerTracked();
      }
      GirlSceneAction action = girl.trackedActiveAction().orElse(null);
      GirlScenePhase phase = girl.trackedScenePhase();
      if (action != null && phase != GirlScenePhase.IDLE) {
         return GirlSceneStateSpec.meta(action, phase, girl.isThrustingTracked()).hasPlayer();
      }
      return girl.shouldRenderPlayerTracked();
   }

   private static void tickClient(Minecraft client) {
      GirlSceneTransitionFade.tick();

      if (client.player == null || client.level == null) {
         lockedSkinSceneGirl = null;
         lockedPartnerSkin = null;
         lockedPartnerSlim = false;
         managingPlayerNoPhysics = false;
         lastSeenFadeSignal = -1;
         GirlSceneCameraState.clear();
         GirlHornyMeter.hide();
         GirlSceneTransitionFade.reset();
         return;
      }

      Optional<SceneGirlEntity> owned = GirlSceneInputController.findOwnedGirl(client.player);
      if (owned.isEmpty()) {
         lockedSkinSceneGirl = null;
         lockedPartnerSkin = null;
         lockedPartnerSlim = false;
         if (managingPlayerNoPhysics && !client.player.isSpectator()) {
            client.player.noPhysics = false;
         }
         managingPlayerNoPhysics = false;
         lastSeenFadeSignal = -1;
         GirlSceneCameraState.clear();
         GirlHornyMeter.hide();
         return;
      }

      SceneGirlEntity girl = owned.get();
      int fadeSignal = girl.trackedFadeSignal();
      if (lastSeenFadeSignal < 0) {
         lastSeenFadeSignal = fadeSignal;
      } else if (fadeSignal > lastSeenFadeSignal) {
         lastSeenFadeSignal = fadeSignal;
         GirlSceneTransitionFade.trigger();
      }
      if (!girl.getUUID().equals(lockedSkinSceneGirl)) {
         lockedSkinSceneGirl = girl.getUUID();
         PlayerInfo entry = client.getConnection() != null
            ? client.getConnection().getPlayerInfo(client.player.getUUID())
            : null;
         lockedPartnerSkin = entry != null ? entry.getSkin().body().texturePath() : client.player.getSkin().body().texturePath();
         lockedPartnerSlim = (entry != null ? entry.getSkin().model() : client.player.getSkin().model()) == PlayerModelType.SLIM;
      }

      boolean embedded = girlHasEmbeddedPlayer(girl);
      boolean activeScriptedScene = embedded && girl.customActionId().isEmpty();
      if (embedded && !client.player.isSpectator()) {
         client.player.noPhysics = true;
         client.player.setDeltaMovement(Vec3.ZERO);
         managingPlayerNoPhysics = true;
      } else {
         if (managingPlayerNoPhysics && !client.player.isSpectator()) {
            client.player.noPhysics = false;
         }
         managingPlayerNoPhysics = false;
      }

      if (activeScriptedScene) {
         GirlSceneAction activeAction = girl.trackedActiveAction().orElse(null);
         if (girl.trackedScenePhase() == GirlScenePhase.ACTIVE
            && activeAction != null
            && activeAction != GirlSceneAction.STRIP
            && activeAction != GirlSceneAction.HEAD_PAT) {
            GirlHornyMeter.show(true);
         }
         GirlHornyMeter.tickAutoFill(girl, client.getDeltaTracker().getGameTimeDeltaTicks());
      } else {
         GirlHornyMeter.hide();
      }

      GirlSceneCameraState.setActiveGirl(girl.getId(), activeScriptedScene, usesBoyCam(girl));
   }

   private static void onDisconnect(Minecraft client) {
      lockedSkinSceneGirl = null;
      lockedPartnerSkin = null;
      lockedPartnerSlim = false;
      if (client.player != null && managingPlayerNoPhysics && !client.player.isSpectator()) {
         client.player.noPhysics = false;
      }
      managingPlayerNoPhysics = false;
      lastSeenFadeSignal = -1;
      GirlSceneCameraState.clear();
      GirlHornyMeter.hide();
      GirlSceneTransitionFade.reset();
   }
}
