package com.nxrtweetg.sexmod;

import com.nxrtweetg.sexmod.command.SexmodCommands;
import com.nxrtweetg.sexmod.effect.ModEffects;
import com.nxrtweetg.sexmod.girls.ModDataSerializers;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.inventory.GirlMenuTypes;
import com.nxrtweetg.sexmod.item.ModItems;
import com.nxrtweetg.sexmod.item.ModPotions;
import com.nxrtweetg.sexmod.network.SexmodNetworking;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.worldgen.SexmodWorldGen;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SexmodMod implements ModInitializer {
   public static final String MOD_ID = "sexmod";
   public static final Logger LOGGER = LoggerFactory.getLogger("sexmod");

   public void onInitialize() {
      LOGGER.info("Initializing {} port scaffold", "sexmod");
      com.nxrtweetg.sexmod.config.SexmodConfig.load();
      ModDataSerializers.register();
      ModEntities.register();
      ModEffects.register();
      ModItems.register();
      ModPotions.register();
      SexmodWorldGen.register();
      GirlMenuTypes.register();
      SexmodNetworking.register();
      SexmodCommands.register();
      PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
         if (!(state.getBlock() instanceof BedBlock)) {
            return true;
         }
         AABB box = new AABB(pos).inflate(32.0);
         for (SceneGirlEntity girl : world.getEntitiesOfClass(SceneGirlEntity.class, box)) {
            if (girl.isAlive() && girl.isProtectingBedAt(pos, state)) {
               return false;
            }
         }
         return true;
      });
      com.nxrtweetg.sexmod.girls.ai.test.GirlServerAutotestRunner.registerIfEnabled();
      com.nxrtweetg.sexmod.girls.ai.test.GirlServerAuditScenario.registerIfEnabled();
   }
}
