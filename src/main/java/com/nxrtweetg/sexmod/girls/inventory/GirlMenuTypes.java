package com.nxrtweetg.sexmod.girls.inventory;

import com.nxrtweetg.sexmod.SexmodMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class GirlMenuTypes {
   private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, SexmodMod.MOD_ID);

   public static final DeferredHolder<MenuType<?>, MenuType<GirlInventoryMenu>> GIRL_INVENTORY = MENUS.register(
      "girl_inventory",
      () -> IMenuTypeExtension.create((containerId, inventory, buf) -> new GirlInventoryMenu(containerId, inventory, buf.readVarInt()))
   );

   private GirlMenuTypes() {
   }

   public static void register(IEventBus modEventBus) {
      MENUS.register(modEventBus);
   }
}
