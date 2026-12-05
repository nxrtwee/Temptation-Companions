package com.nxrtweetg.sexmod.effect;

import com.nxrtweetg.sexmod.SexmodMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The one status effect the mod adds. The original registered it as
 * {@code new Potion("horny potion", false, 0xFF7B08, 0, 0)} - a beneficial effect with no icon of its
 * own - and gave it no tick behaviour at all: everything that reads it reads it from outside.
 */
public final class ModEffects {
   private static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, SexmodMod.MOD_ID);

   /** {@code co.java}'s colour, kept exactly so a brewed bottle looks the same as the original's. */
   public static final int HORNY_COLOR = 0xFF7B08;
   public static final DeferredHolder<MobEffect, MobEffect> HORNY = MOB_EFFECTS.register("horny", HornyEffect::new);

   private ModEffects() {
   }

   public static void register(IEventBus modEventBus) {
      MOB_EFFECTS.register(modEventBus);
      SexmodMod.LOGGER.info("Registered the horny effect");
   }
}
