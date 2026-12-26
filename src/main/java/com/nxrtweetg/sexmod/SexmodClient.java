package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.client.GirlClientBootstrap;
import com.nxrtweetg.sexmod.client.LegacyGeckoLibResourceCompat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SexmodMod.MOD_ID, dist = Dist.CLIENT)
public final class SexmodClient {
   public SexmodClient(IEventBus modEventBus) {
      SexmodMod.LOGGER.info("Initializing client hooks");
      LegacyGeckoLibResourceCompat.initialize(modEventBus);
      GirlClientBootstrap.initialize(modEventBus);
      com.nxrtweetg.sexmod.client.test.Universal14TestRunner.init();
      NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) ->
         com.nxrtweetg.sexmod.client.GirlPreviewCameraController.clearAll()
      );
   }
}
