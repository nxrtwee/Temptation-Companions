package com.nxrtweetg.sexmod.item;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.effect.ModEffects;
import net.fabricmc.fabric.api.registry.FabricBrewingRecipeRegistryBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.Potions;

/**
 * The Horny Potion. Brewed from an awkward potion plus a dandelion.
 */
public final class ModPotions {
   /** 3 minutes duration. */
   public static final int HORNY_DURATION = 3600;

   public static final Holder<Potion> HORNY = Registry.registerForHolder(
      BuiltInRegistries.POTION,
      ResourceLocation.fromNamespaceAndPath(SexmodMod.MOD_ID, "horny_potion"),
      new Potion("horny_potion", new MobEffectInstance(ModEffects.HORNY, HORNY_DURATION))
   );

   private ModPotions() {
   }

   public static void register() {
      FabricBrewingRecipeRegistryBuilder.BUILD.register(builder -> builder.addMix(Potions.AWKWARD, Items.DANDELION, HORNY));
      SexmodMod.LOGGER.info("Registered the horny potion");
   }
}
