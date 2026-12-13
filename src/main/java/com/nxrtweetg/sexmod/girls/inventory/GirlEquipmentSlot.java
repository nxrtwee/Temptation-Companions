package com.nxrtweetg.sexmod.girls.inventory;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * One equipment slot of the girl inventory.
 * Mainhand accepts melee weapons, all mining/utility tools, bows, shields, totems, and blocks.
 * Offhand accepts totems, shields, bows/crossbows, and blocks.
 */
public final class GirlEquipmentSlot extends Slot {
   private final GirlEquipmentSlot.Kind kind;

   public GirlEquipmentSlot(Container container, GirlEquipmentSlot.Kind kind, int x, int y) {
      super(container, kind.ordinal(), x, y, Slot.Section.EQUIPMENT);
      this.kind = kind;
   }

   @Override
   public boolean mayPlace(ItemStack itemStack) {
      return accepts(this.kind, itemStack);
   }

   @Override
   public int getMaxStackSize() {
      return this.kind == Kind.WEAPON || this.kind == Kind.BOW ? 64 : 1;
   }

   public static boolean accepts(GirlEquipmentSlot.Kind kind, ItemStack itemStack) {
      if (itemStack.isEmpty()) {
         return true;
      }

      return switch (kind) {
         case WEAPON -> itemStack.is(ItemTags.SWORDS)
            || itemStack.is(ItemTags.AXES)
            || itemStack.is(ItemTags.PICKAXES)
            || itemStack.is(ItemTags.SHOVELS)
            || itemStack.is(ItemTags.HOES)
            || itemStack.is(Items.BOW)
            || itemStack.is(Items.CROSSBOW)
            || itemStack.is(Items.SHIELD)
            || itemStack.is(Items.TOTEM_OF_UNDYING)
            || itemStack.getItem() instanceof BlockItem;
         case BOW -> itemStack.is(Items.TOTEM_OF_UNDYING)
            || itemStack.is(Items.SHIELD)
            || itemStack.is(Items.BOW)
            || itemStack.is(Items.CROSSBOW)
            || itemStack.getItem() instanceof BlockItem;
         case HELMET -> itemStack.is(ItemTags.HEAD_ARMOR);
         case CHESTPLATE -> itemStack.is(ItemTags.CHEST_ARMOR);
         case LEGGINGS -> itemStack.is(ItemTags.LEG_ARMOR);
         case BOOTS -> itemStack.is(ItemTags.FOOT_ARMOR);
      };
   }

   /** Slot order matches the original's inventory indices (fe_class305.b_inner307). */
   public enum Kind {
      WEAPON,
      BOW,
      HELMET,
      CHESTPLATE,
      LEGGINGS,
      BOOTS;

      public static final int COUNT = values().length;
   }
}
