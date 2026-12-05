package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.command.SexmodCommands;
import com.nxrtweetg.sexmod.effect.ModEffects;
import com.nxrtweetg.sexmod.girls.ModDataSerializers;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.inventory.GirlMenuTypes;
import com.nxrtweetg.sexmod.item.ModItems;
import com.nxrtweetg.sexmod.item.ModPotions;
import com.nxrtweetg.sexmod.network.SexmodNetworking;
import com.nxrtweetg.sexmod.worldgen.SexmodWorldGen;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SexmodMod implements ModInitializer {
   public static final String MOD_ID = "sexmod";
   public static final Logger LOGGER = LoggerFactory.getLogger("sexmod");

   @Override
   public void onInitialize() {
      LOGGER.info("Initializing {} Fabric 1.21.1 port", MOD_ID);
      com.nxrtweetg.sexmod.config.SexmodConfig.load();
      ModDataSerializers.register();
      ModEntities.register();
      ModEffects.register();
      ModItems.register();
      ModPotions.register();
      GirlMenuTypes.register();
      SexmodNetworking.register();
      SexmodWorldGen.register();
      SexmodCommands.register();
   }
}
