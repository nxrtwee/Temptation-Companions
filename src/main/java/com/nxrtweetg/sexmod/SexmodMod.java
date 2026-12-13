package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.command.SexmodCommands;
import com.nxrtweetg.sexmod.effect.ModEffects;
import com.nxrtweetg.sexmod.girls.ModDataSerializers;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.inventory.GirlMenuTypes;
import com.nxrtweetg.sexmod.item.ModItems;
import com.nxrtweetg.sexmod.item.ModPotions;
import com.nxrtweetg.sexmod.network.SexmodNetworking;
import com.nxrtweetg.sexmod.worldgen.SexmodWorldGen;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(SexmodMod.MOD_ID)
public final class SexmodMod {
   public static final String MOD_ID = "sexmod";
   public static final Logger LOGGER = LoggerFactory.getLogger("sexmod");

   public SexmodMod(IEventBus modEventBus) {
      LOGGER.info("Initializing {} NeoForge port", MOD_ID);
      com.nxrtweetg.sexmod.config.SexmodConfig.load();
      ModDataSerializers.register(modEventBus);
      ModEntities.register(modEventBus);
      ModEffects.register(modEventBus);
      ModItems.register(modEventBus);
      ModPotions.register(modEventBus);
      GirlMenuTypes.register(modEventBus);
      SexmodNetworking.register(modEventBus);
      SexmodWorldGen.register();
      SexmodCommands.register();
      NeoForge.EVENT_BUS.addListener((BlockEvent.BreakEvent event) -> {
         if (!(event.getState().getBlock() instanceof BedBlock) || !(event.getLevel() instanceof Level world)) {
            return;
         }
         AABB box = new AABB(event.getPos()).inflate(32.0);
         for (SceneGirlEntity girl : world.getEntitiesOfClass(SceneGirlEntity.class, box)) {
            if (girl.isAlive() && girl.isProtectingBedAt(event.getPos(), event.getState())) {
               event.setCanceled(true);
               return;
            }
         }
      });
      com.nxrtweetg.sexmod.girls.ai.test.GirlServerAutotestRunner.registerIfEnabled();
      com.nxrtweetg.sexmod.girls.ai.test.GirlServerAuditScenario.registerIfEnabled();
   }
}
