package com.nxrtweetg.sexmod.girls.inventory;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Sends the girl's entity id along with the screen, so the client binds to the right container. */
public record GirlEquipmentMenuProvider(GirlEntity girl) implements MenuProvider {
   @Override
   public Component getDisplayName() {
      return this.girl.getName();
   }

   @Override
   public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
      return new GirlInventoryMenu(containerId, inventory, this.girl);
   }
}
