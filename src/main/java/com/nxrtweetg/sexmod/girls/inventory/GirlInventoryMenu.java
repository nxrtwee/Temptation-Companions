package com.nxrtweetg.sexmod.girls.inventory;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Companion full inventory screen: 6 typed equipment slots, 27 backpack slots, and the player's inventory.
 */
public final class GirlInventoryMenu extends AbstractContainerMenu {
   private static final int[] EQUIPMENT_X = {31, 50, 72, 91, 110, 129};
   private static final int EQUIPMENT_Y = 8;
   private static final int BACKPACK_X = 8;
   private static final int BACKPACK_Y = 32;
   private static final int PLAYER_INVENTORY_X = 8;
   private static final int PLAYER_INVENTORY_Y = 91;
   private static final int HOTBAR_Y = 149;
   private static final double MAX_USE_DISTANCE = 12.0;

   private final Container equipment;
   private final Container backpack;
   private final GirlEntity girl;

   public GirlInventoryMenu(int containerId, Inventory playerInventory, GirlEntity girl) {
      this(containerId, playerInventory, girl, girl.equipmentContainer(), girl.backpackContainer());
   }

   /** Client side: resolves the entity by id, falling back to empty containers if unavailable. */
   public GirlInventoryMenu(int containerId, Inventory playerInventory, int entityId) {
      this(
         containerId,
         playerInventory,
         playerInventory.player.level().getEntity(entityId) instanceof GirlEntity girl ? girl : null,
         playerInventory.player.level().getEntity(entityId) instanceof GirlEntity girl
            ? girl.equipmentContainer()
            : new SimpleContainer(GirlEquipmentSlot.Kind.COUNT),
         playerInventory.player.level().getEntity(entityId) instanceof GirlEntity girl
            ? girl.backpackContainer()
            : new SimpleContainer(GirlInventoryManager.BACKPACK_SIZE)
      );
   }

   private GirlInventoryMenu(
      int containerId, Inventory playerInventory, GirlEntity girl, Container equipment, Container backpack
   ) {
      super(GirlMenuTypes.GIRL_INVENTORY, containerId);
      this.girl = girl;
      this.equipment = equipment;
      this.backpack = backpack;
      checkContainerSize(equipment, GirlEquipmentSlot.Kind.COUNT);
      checkContainerSize(backpack, GirlInventoryManager.BACKPACK_SIZE);
      equipment.startOpen(playerInventory.player);
      backpack.startOpen(playerInventory.player);

      for (GirlEquipmentSlot.Kind kind : GirlEquipmentSlot.Kind.values()) {
         this.addSlot(new GirlEquipmentSlot(equipment, kind, EQUIPMENT_X[kind.ordinal()], EQUIPMENT_Y));
      }

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.addSlot(
               new Slot(backpack, column + row * 9, BACKPACK_X + column * 18, BACKPACK_Y + row * 18, Slot.Section.CONTAINER)
            );
         }
      }

      for (int row = 0; row < 3; row++) {
         for (int column = 0; column < 9; column++) {
            this.addSlot(
               new Slot(playerInventory, column + row * 9 + 9, PLAYER_INVENTORY_X + column * 18, PLAYER_INVENTORY_Y + row * 18, Slot.Section.INVENTORY)
            );
         }
      }

      for (int column = 0; column < 9; column++) {
         this.addSlot(new Slot(playerInventory, column, PLAYER_INVENTORY_X + column * 18, HOTBAR_Y, Slot.Section.HOTBAR));
      }
   }

   @Override
   public ItemStack quickMoveStack(Player player, int slotIndex) {
      Slot slot = this.slots.get(slotIndex);
      if (slot == null || !slot.hasItem()) {
         return ItemStack.EMPTY;
      }

      ItemStack slotStack = slot.getItem();
      ItemStack original = slotStack.copy();
      int equipmentEnd = GirlEquipmentSlot.Kind.COUNT;
      int backpackEnd = equipmentEnd + GirlInventoryManager.BACKPACK_SIZE;

      if (slotIndex < equipmentEnd) {
         if (!this.moveItemStackTo(slotStack, backpackEnd, this.slots.size(), true)
            && !this.moveItemStackTo(slotStack, equipmentEnd, backpackEnd, false)) {
            return ItemStack.EMPTY;
         }
      } else if (slotIndex < backpackEnd) {
         if (!this.moveItemStackTo(slotStack, backpackEnd, this.slots.size(), true)) {
            return ItemStack.EMPTY;
         }
      } else {
         boolean isBlock = slotStack.getItem() instanceof net.minecraft.world.item.BlockItem;
         boolean moved = false;
         if (!isBlock) {
            moved = this.moveItemStackTo(slotStack, 0, equipmentEnd, false);
         }
         if (!moved) {
            moved = this.moveItemStackTo(slotStack, equipmentEnd, backpackEnd, false);
         }
         if (!moved && isBlock) {
            moved = this.moveItemStackTo(slotStack, 0, equipmentEnd, false);
         }
         if (!moved) {
            return ItemStack.EMPTY;
         }
      }

      if (slotStack.isEmpty()) {
         slot.setByPlayer(ItemStack.EMPTY);
      } else {
         slot.setChanged();
      }

      return original;
   }

   @Override
   public void removed(Player player) {
      super.removed(player);
      this.equipment.stopOpen(player);
      this.backpack.stopOpen(player);
   }

   @Override
   public boolean stillValid(Player player) {
      return this.girl != null && this.girl.isAlive() && this.girl.distanceToSqr(player) <= MAX_USE_DISTANCE * MAX_USE_DISTANCE;
   }
}
