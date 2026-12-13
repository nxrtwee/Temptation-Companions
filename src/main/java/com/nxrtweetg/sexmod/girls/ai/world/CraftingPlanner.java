package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;

/**
 * Queries real Minecraft 26.3 {@link RecipeType#CRAFTING} recipes to convert logs -> planks ->
 * sticks -> crafting tables, furnaces, chests, and basic tools/weapons from the companion's bag.
 */
public final class CraftingPlanner {
   private CraftingPlanner() {
   }

   public static boolean ensurePlanks(ServerLevel level, GirlInventoryManager inv, int neededPlanks) {
      if (inv.countTag(ItemTags.PLANKS) >= neededPlanks) {
         return true;
      }
      for (int i = 0; i < GirlInventoryManager.BACKPACK_SIZE; i++) {
         ItemStack s = inv.backpack().getItem(i);
         if (!s.isEmpty() && s.is(ItemTags.LOGS)) {
            CraftingInput input = CraftingInput.of(1, 1, List.of(s.copyWithCount(1)));
            Optional<RecipeHolder<CraftingRecipe>> holder = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
            if (holder.isPresent()) {
               ItemStack result = holder.get().value().assemble(input, level.registryAccess());
               if (!result.isEmpty()) {
                  s.shrink(1);
                  if (s.isEmpty()) {
                     inv.backpack().setItem(i, ItemStack.EMPTY);
                  }
                  inv.backpack().setChanged();
                  ItemStack leftover = inv.insertItem(result);
                  if (!leftover.isEmpty()) {
                     return false;
                  }
                  if (inv.countTag(ItemTags.PLANKS) >= neededPlanks) {
                     return true;
                  }
               }
            }
         }
      }
      return inv.countTag(ItemTags.PLANKS) >= neededPlanks;
   }

   public static boolean ensureSticks(ServerLevel level, GirlInventoryManager inv, int neededSticks) {
      if (inv.countItem(Items.STICK) >= neededSticks) {
         return true;
      }
      if (!ensurePlanks(level, inv, 2)) {
         return false;
      }
      ItemStack p1 = takeOneMatchingTag(inv, ItemTags.PLANKS);
      ItemStack p2 = takeOneMatchingTag(inv, ItemTags.PLANKS);
      if (p1.isEmpty() || p2.isEmpty()) {
         if (!p1.isEmpty()) {
            inv.insertItem(p1);
         }
         if (!p2.isEmpty()) {
            inv.insertItem(p2);
         }
         return false;
      }
      CraftingInput input = CraftingInput.of(1, 2, List.of(p1, p2));
      Optional<RecipeHolder<CraftingRecipe>> holder = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
      if (holder.isPresent()) {
         ItemStack result = holder.get().value().assemble(input, level.registryAccess());
         if (!result.isEmpty()) {
            inv.insertItem(result);
            return inv.countItem(Items.STICK) >= neededSticks;
         }
      }
      inv.insertItem(p1);
      inv.insertItem(p2);
      return false;
   }

   public static boolean tryCraftCraftingTable(ServerLevel level, GirlInventoryManager inv) {
      if (inv.countItem(Items.CRAFTING_TABLE) > 0) {
         return true;
      }
      if (!ensurePlanks(level, inv, 4)) {
         return false;
      }
      List<ItemStack> grid = new ArrayList<>(4);
      for (int i = 0; i < 4; i++) {
         ItemStack p = takeOneMatchingTag(inv, ItemTags.PLANKS);
         if (p.isEmpty()) {
            grid.forEach(inv::insertItem);
            return false;
         }
         grid.add(p);
      }
      CraftingInput input = CraftingInput.of(2, 2, grid);
      Optional<RecipeHolder<CraftingRecipe>> holder = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
      if (holder.isPresent()) {
         ItemStack result = holder.get().value().assemble(input, level.registryAccess());
         if (!result.isEmpty()) {
            inv.insertItem(result);
            return true;
         }
      }
      grid.forEach(inv::insertItem);
      return false;
   }

   public static boolean tryCraftFurnace(ServerLevel level, GirlInventoryManager inv) {
      if (inv.countItem(Items.FURNACE) > 0) {
         return true;
      }
      Item stoneItem = findFurnaceMaterial(inv);
      if (stoneItem == null) {
         return false;
      }
      return craftRing3x3(level, inv, stoneItem, Items.FURNACE);
   }

   public static boolean tryCraftChest(ServerLevel level, GirlInventoryManager inv) {
      if (inv.countItem(Items.CHEST) > 0) {
         return true;
      }
      if (!ensurePlanks(level, inv, 8)) {
         return false;
      }
      List<ItemStack> grid = new ArrayList<>(9);
      for (int i = 0; i < 9; i++) {
         if (i == 4) {
            grid.add(ItemStack.EMPTY);
         } else {
            ItemStack p = takeOneMatchingTag(inv, ItemTags.PLANKS);
            if (p.isEmpty()) {
               grid.forEach(inv::insertItem);
               return false;
            }
            grid.add(p);
         }
      }
      CraftingInput input = CraftingInput.of(3, 3, grid);
      Optional<RecipeHolder<CraftingRecipe>> holder = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
      if (holder.isPresent()) {
         ItemStack result = holder.get().value().assemble(input, level.registryAccess());
         if (!result.isEmpty()) {
            inv.insertItem(result);
            return true;
         }
      }
      grid.forEach(inv::insertItem);
      return false;
   }

   public static boolean tryCraftMissingBasicTools(ServerLevel level, GirlInventoryManager inv, boolean nearTable) {
      boolean craftedAny = false;
      if (!inv.hasToolKind(ItemValuation.ToolKind.PICKAXE) && nearTable) {
         craftedAny |= tryCraftTool(level, inv, ToolShape.PICKAXE);
      }
      if (!inv.hasToolKind(ItemValuation.ToolKind.SWORD) && nearTable) {
         craftedAny |= tryCraftTool(level, inv, ToolShape.SWORD);
      }
      if (!inv.hasToolKind(ItemValuation.ToolKind.AXE) && nearTable) {
         craftedAny |= tryCraftTool(level, inv, ToolShape.AXE);
      }
      return craftedAny;
   }

   private enum ToolShape {
      PICKAXE,
      AXE,
      SWORD
   }

   private static boolean tryCraftTool(ServerLevel level, GirlInventoryManager inv, ToolShape shape) {
      int neededSticks = shape == ToolShape.SWORD ? 1 : 2;
      if (!ensureSticks(level, inv, neededSticks)) {
         return false;
      }
      Item material = pickToolMaterial(inv, shape == ToolShape.SWORD ? 2 : 3);
      if (material == null) {
         return false;
      }

      int matCost = shape == ToolShape.SWORD ? 2 : 3;
      if (!inv.consumeItem(material, matCost) || !inv.consumeItem(Items.STICK, neededSticks)) {
         return false;
      }

      List<ItemStack> grid = new ArrayList<>(9);
      for (int i = 0; i < 9; i++) {
         grid.add(ItemStack.EMPTY);
      }

      if (shape == ToolShape.PICKAXE) {
         grid.set(0, new ItemStack(material));
         grid.set(1, new ItemStack(material));
         grid.set(2, new ItemStack(material));
         grid.set(4, new ItemStack(Items.STICK));
         grid.set(7, new ItemStack(Items.STICK));
      } else if (shape == ToolShape.AXE) {
         grid.set(0, new ItemStack(material));
         grid.set(1, new ItemStack(material));
         grid.set(3, new ItemStack(material));
         grid.set(4, new ItemStack(Items.STICK));
         grid.set(7, new ItemStack(Items.STICK));
      } else {
         grid.set(1, new ItemStack(material));
         grid.set(4, new ItemStack(material));
         grid.set(7, new ItemStack(Items.STICK));
      }

      CraftingInput input = CraftingInput.of(3, 3, grid);
      Optional<RecipeHolder<CraftingRecipe>> holder = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
      if (holder.isPresent()) {
         ItemStack result = holder.get().value().assemble(input, level.registryAccess());
         if (!result.isEmpty()) {
            inv.insertItem(result);
            return true;
         }
      }

      inv.insertItem(new ItemStack(material, matCost));
      inv.insertItem(new ItemStack(Items.STICK, neededSticks));
      return false;
   }

   private static Item pickToolMaterial(GirlInventoryManager inv, int requiredCount) {
      if (inv.countItem(Items.IRON_INGOT) >= requiredCount) {
         return Items.IRON_INGOT;
      }
      if (inv.countItem(Items.COBBLESTONE) >= requiredCount) {
         return Items.COBBLESTONE;
      }
      if (inv.countItem(Items.COBBLED_DEEPSLATE) >= requiredCount) {
         return Items.COBBLED_DEEPSLATE;
      }
      if (inv.countItem(Items.BLACKSTONE) >= requiredCount) {
         return Items.BLACKSTONE;
      }
      return null;
   }

   private static Item findFurnaceMaterial(GirlInventoryManager inv) {
      if (inv.countItem(Items.COBBLESTONE) >= 8) {
         return Items.COBBLESTONE;
      }
      if (inv.countItem(Items.COBBLED_DEEPSLATE) >= 8) {
         return Items.COBBLED_DEEPSLATE;
      }
      if (inv.countItem(Items.BLACKSTONE) >= 8) {
         return Items.BLACKSTONE;
      }
      return null;
   }

   private static boolean craftRing3x3(ServerLevel level, GirlInventoryManager inv, Item mat, Item expected) {
      if (!inv.consumeItem(mat, 8)) {
         return false;
      }
      List<ItemStack> grid = new ArrayList<>(9);
      for (int i = 0; i < 9; i++) {
         grid.add(i == 4 ? ItemStack.EMPTY : new ItemStack(mat));
      }
      CraftingInput input = CraftingInput.of(3, 3, grid);
      Optional<RecipeHolder<CraftingRecipe>> holder = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
      if (holder.isPresent()) {
         ItemStack result = holder.get().value().assemble(input, level.registryAccess());
         if (!result.isEmpty() && result.is(expected)) {
            inv.insertItem(result);
            return true;
         }
      }
      inv.insertItem(new ItemStack(mat, 8));
      return false;
   }

   private static ItemStack takeOneMatchingTag(GirlInventoryManager inv, net.minecraft.tags.TagKey<Item> tag) {
      for (int i = 0; i < GirlInventoryManager.BACKPACK_SIZE; i++) {
         ItemStack s = inv.backpack().getItem(i);
         if (!s.isEmpty() && s.is(tag)) {
            ItemStack single = s.split(1);
            if (s.isEmpty()) {
               inv.backpack().setItem(i, ItemStack.EMPTY);
            }
            inv.backpack().setChanged();
            return single;
         }
      }
      return ItemStack.EMPTY;
   }
}
