package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.client.GirlClientBootstrap;
import com.nxrtweetg.sexmod.client.LegacyGeckoLibResourceCompat;
import net.fabricmc.api.ClientModInitializer;

public final class SexmodClient implements ClientModInitializer {
   @Override
   public void onInitializeClient() {
      SexmodMod.LOGGER.info("Initializing client hooks");
      LegacyGeckoLibResourceCompat.initialize();
      GirlClientBootstrap.initialize();
   }
}
