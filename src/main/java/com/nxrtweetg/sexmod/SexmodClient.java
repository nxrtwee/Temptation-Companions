package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.client.GirlClientBootstrap;
import com.nxrtweetg.sexmod.client.LegacyGeckoLibResourceCompat;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class SexmodClient implements ClientModInitializer {
   public void onInitializeClient() {
      SexmodMod.LOGGER.info("Initializing client hooks");
      LegacyGeckoLibResourceCompat.initialize();
      GirlClientBootstrap.initialize();
      com.nxrtweetg.sexmod.client.test.Universal14TestRunner.init();
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
         com.nxrtweetg.sexmod.network.SyncHomesPayload.ID,
         (payload, context) -> context.client().execute(() -> com.nxrtweetg.sexmod.home.ClientHomeManager.setHomes(payload.homes()))
      );
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
         com.nxrtweetg.sexmod.network.SyncCompanionStatusPayload.ID,
         (payload, context) -> context.client().execute(() -> com.nxrtweetg.sexmod.client.ui.ClientCompanionStatusCache.put(payload))
      );
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
         com.nxrtweetg.sexmod.network.CompanionDialoguePayload.ID,
         (payload, context) -> context.client().execute(() -> com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.pushResolved(
            payload.entityId(), payload.speakerName(), payload.isPlayer(),
            payload.text(), payload.isKey(), payload.arg0(), payload.durationTicks()
         ))
      );
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
         com.nxrtweetg.sexmod.network.CompanionToastPayload.ID,
         (payload, context) -> context.client().execute(() -> com.nxrtweetg.sexmod.client.ui.hud.GirlToastHud.pushResolved(
            payload.title(), payload.text(), payload.isKey(), payload.arg0(), payload.kind()
         ))
      );
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
         com.nxrtweetg.sexmod.network.OnboardingRequiredPayload.ID,
         (payload, context) -> context.client().execute(() -> {
            if (!(context.client().gui.screen() instanceof com.nxrtweetg.sexmod.client.ui.screen.CompanionWelcomeScreen)) {
               context.client().gui.setScreen(new com.nxrtweetg.sexmod.client.ui.screen.CompanionWelcomeScreen());
            }
         })
      );
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.registerGlobalReceiver(
         com.nxrtweetg.sexmod.network.SyncCompanionPreviewPayload.ID,
         (payload, context) -> context.client().execute(() ->
            com.nxrtweetg.sexmod.client.GirlPreviewCameraController.updateFromServer(payload)
         )
      );
      net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
         com.nxrtweetg.sexmod.client.GirlPreviewCameraController.clearAll()
      );
   }
}
