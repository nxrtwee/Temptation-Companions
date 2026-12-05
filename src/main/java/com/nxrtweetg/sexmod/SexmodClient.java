package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.client.GirlClientBootstrap;
import com.nxrtweetg.sexmod.client.LegacyGeckoLibResourceCompat;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(value = SexmodMod.MOD_ID, dist = Dist.CLIENT)
public final class SexmodClient {
   public SexmodClient(IEventBus modEventBus) {
      SexmodMod.LOGGER.info("Initializing client hooks");
      LegacyGeckoLibResourceCompat.initialize(modEventBus);
      GirlClientBootstrap.initialize(modEventBus);
   }
}
