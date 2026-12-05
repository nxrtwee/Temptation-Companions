package com.nxrtweetg.sexmod.item;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.effect.ModEffects;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Horny Potion. Brewed from an awkward potion plus a dandelion.
 */
public final class ModPotions {
   private static final DeferredRegister<Potion> POTIONS = DeferredRegister.create(Registries.POTION, SexmodMod.MOD_ID);

   /** 3 minutes duration. */
   public static final int HORNY_DURATION = 3600;

   public static final DeferredHolder<Potion, Potion> HORNY = POTIONS.register(
      "horny_potion",
      () -> new Potion(
         "horny_potion",
         new MobEffectInstance(ModEffects.HORNY, HORNY_DURATION)
      )
   );

   private ModPotions() {
   }

   public static void register(IEventBus modEventBus) {
      POTIONS.register(modEventBus);
      NeoForge.EVENT_BUS.addListener((RegisterBrewingRecipesEvent event) ->
         event.getBuilder().addMix(Potions.AWKWARD, Items.DANDELION, HORNY)
      );
      SexmodMod.LOGGER.info("Registered the horny potion");
   }
}
