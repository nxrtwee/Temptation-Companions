package com.nxrtweetg.sexmod.girls.ai.inventory;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Evaluates items across tools, weapons, armor, food (raw vs cooked vs unsafe), fuel, and blocks.
 */
public final class ItemValuation {
   public enum FoodSafety {
      NOT_FOOD,
      SAFE_READY,
      RAW_COOKABLE,
      UNSAFE_POISONOUS
   }

   public enum ToolKind {
      NONE,
      SWORD,
      PICKAXE,
      AXE,
      SHOVEL,
      HOE,
      BOW
   }

   private static final Set<Item> RAW_COOKABLE_FOODS = Set.of(
      Items.BEEF,
      Items.PORKCHOP,
      Items.CHICKEN,
      Items.MUTTON,
      Items.RABBIT,
      Items.COD,
      Items.SALMON,
      Items.POTATO,
      Items.KELP
   );

   private static final Set<Item> UNSAFE_FOODS = Set.of(
      Items.ROTTEN_FLESH,
      Items.SPIDER_EYE,
      Items.PUFFERFISH,
      Items.POISONOUS_POTATO,
      Items.CHORUS_FRUIT,
      Items.SUSPICIOUS_STEW
   );

   private ItemValuation() {
   }

   public static FoodSafety classifyFood(ItemStack stack) {
      if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) {
         return FoodSafety.NOT_FOOD;
      }
      Item item = stack.getItem();
      if (UNSAFE_FOODS.contains(item)) {
         return FoodSafety.UNSAFE_POISONOUS;
      }
      if (RAW_COOKABLE_FOODS.contains(item)) {
         return FoodSafety.RAW_COOKABLE;
      }
      return FoodSafety.SAFE_READY;
   }

   public static double scoreSafeFood(ItemStack stack) {
      if (classifyFood(stack) != FoodSafety.SAFE_READY) {
         return -1.0;
      }
      FoodProperties props = stack.get(DataComponents.FOOD);
      if (props == null) {
         return -1.0;
      }
      double score = props.nutrition() * 2.0 + props.saturation() * 4.0;
      // Save enchanted/golden apples slightly behind normal steaks unless health is critical
      if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) {
         score -= 30.0;
      } else if (stack.is(Items.GOLDEN_APPLE)) {
         score -= 10.0;
      }
      return score;
   }

   public static ToolKind toolKind(ItemStack stack) {
      if (stack.isEmpty()) {
         return ToolKind.NONE;
      }
      if (stack.is(ItemTags.SWORDS)) {
         return ToolKind.SWORD;
      }
      if (stack.is(ItemTags.PICKAXES)) {
         return ToolKind.PICKAXE;
      }
      if (stack.is(ItemTags.AXES)) {
         return ToolKind.AXE;
      }
      if (stack.is(ItemTags.SHOVELS)) {
         return ToolKind.SHOVEL;
      }
      if (stack.is(ItemTags.HOES)) {
         return ToolKind.HOE;
      }
      if (stack.is(Items.BOW) || stack.is(Items.CROSSBOW)) {
         return ToolKind.BOW;
      }
      return ToolKind.NONE;
   }

   public static double scoreMeleeWeapon(ItemStack stack) {
      if (stack.isEmpty()) {
         return 0.0;
      }
      ToolKind kind = toolKind(stack);
      if (kind != ToolKind.SWORD && kind != ToolKind.AXE && kind != ToolKind.PICKAXE && kind != ToolKind.SHOVEL && kind != ToolKind.HOE) {
         return 0.0;
      }
      ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
      double damage = computeAttribute(mods, Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
      double speed = computeAttribute(mods, Attributes.ATTACK_SPEED, 4.0, EquipmentSlot.MAINHAND);
      double dps = damage * Math.max(0.5, speed);
      double bonus = kind == ToolKind.SWORD ? 6.0 : (kind == ToolKind.AXE ? 2.5 : 0.0);
      return dps + bonus + enchantmentScore(stack) + durabilityBonus(stack);
   }

   public static double scoreBow(ItemStack stack) {
      if (stack.isEmpty() || (!stack.is(Items.BOW) && !stack.is(Items.CROSSBOW))) {
         return 0.0;
      }
      double base = stack.is(Items.BOW) ? 12.0 : 11.0;
      return base + enchantmentScore(stack) + durabilityBonus(stack);
   }

   public static double scoreArmor(ItemStack stack, EquipmentSlot slot) {
      if (stack.isEmpty()) {
         return 0.0;
      }
      boolean valid = switch (slot) {
         case HEAD -> stack.is(ItemTags.HEAD_ARMOR);
         case CHEST -> stack.is(ItemTags.CHEST_ARMOR);
         case LEGS -> stack.is(ItemTags.LEG_ARMOR);
         case FEET -> stack.is(ItemTags.FOOT_ARMOR);
         default -> false;
      };
      if (!valid) {
         return 0.0;
      }
      ItemAttributeModifiers mods = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
      double armor = computeAttribute(mods, Attributes.ARMOR, 0.0, slot);
      double toughness = computeAttribute(mods, Attributes.ARMOR_TOUGHNESS, 0.0, slot);
      return armor * 4.0 + toughness * 2.5 + enchantmentScore(stack) + durabilityBonus(stack);
   }

   private static double computeAttribute(
      ItemAttributeModifiers mods,
      net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> target,
      double base,
      EquipmentSlot slot
   ) {
      final double[] add = {0.0};
      final double[] mulBase = {0.0};
      final double[] mulTotal = {1.0};
      mods.forEach(slot, (attr, mod) -> {
         if (attr.equals(target)) {
            switch (mod.operation()) {
               case ADD_VALUE -> add[0] += mod.amount();
               case ADD_MULTIPLIED_BASE -> mulBase[0] += mod.amount();
               case ADD_MULTIPLIED_TOTAL -> mulTotal[0] *= (1.0 + mod.amount());
            }
         }
      });
      double d = base + add[0];
      return (d + base * mulBase[0]) * mulTotal[0];
   }

   public static double scoreToolGeneral(ItemStack stack) {
      if (stack.isEmpty()) {
         return 0.0;
      }
      Tool tool = stack.get(DataComponents.TOOL);
      if (tool == null) {
         return 0.0;
      }
      double speed = tool.defaultMiningSpeed();
      double tierHint = 0.0;
      String id = stack.getItem().toString();
      if (id.contains("netherite")) {
         tierHint = 20.0;
      } else if (id.contains("diamond")) {
         tierHint = 15.0;
      } else if (id.contains("iron")) {
         tierHint = 10.0;
      } else if (id.contains("copper")) {
         tierHint = 8.0;
      } else if (id.contains("stone")) {
         tierHint = 5.0;
      } else if (id.contains("golden")) {
         tierHint = 4.0;
      } else if (id.contains("wooden")) {
         tierHint = 2.0;
      }
      return speed * 2.0 + tierHint + enchantmentScore(stack) + durabilityBonus(stack);
   }

   public static float miningSpeedFor(ItemStack stack, BlockState state) {
      if (stack.isEmpty()) {
         return 1.0F;
      }
      Tool tool = stack.get(DataComponents.TOOL);
      if (tool == null) {
         return 1.0F;
      }
      return Math.max(1.0F, tool.getMiningSpeed(state));
   }

   public static boolean isCorrectToolFor(ItemStack stack, BlockState state) {
      if (!state.requiresCorrectToolForDrops()) {
         return true;
      }
      if (stack.isEmpty()) {
         return false;
      }
      Tool tool = stack.get(DataComponents.TOOL);
      return tool != null && tool.isCorrectForDrops(state);
   }

   public static boolean isFuel(ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      }
      if (stack.is(Items.CRAFTING_TABLE) || stack.is(Items.CHEST) || stack.is(Items.BARREL) || toolKind(stack) != ToolKind.NONE) {
         return false;
      }
      return stack.is(ItemTags.COALS)
         || stack.is(ItemTags.PLANKS)
         || stack.is(ItemTags.LOGS_THAT_BURN)
         || stack.is(ItemTags.WOODEN_SLABS)
         || stack.is(Items.STICK)
         || stack.is(Items.BLAZE_ROD)
         || stack.is(Items.DRIED_KELP_BLOCK)
         || stack.is(Items.COAL_BLOCK)
         || stack.is(Items.LAVA_BUCKET)
         || stack.is(Items.BAMBOO);
   }

   public static int fuelPreferenceScore(ItemStack stack) {
      if (!isFuel(stack)) {
         return -1;
      }
      if (stack.is(Items.COAL) || stack.is(Items.CHARCOAL)) {
         return 100;
      }
      if (stack.is(Items.BLAZE_ROD) || stack.is(Items.DRIED_KELP_BLOCK)) {
         return 90;
      }
      if (stack.is(Items.STICK)) {
         return 60;
      }
      if (stack.is(ItemTags.PLANKS)) {
         return 45;
      }
      if (stack.is(ItemTags.LOGS_THAT_BURN)) {
         return 30;
      }
      if (stack.is(Items.COAL_BLOCK) || stack.is(Items.LAVA_BUCKET)) {
         return 10;
      }
      return 25;
   }

   public static double enchantmentScore(ItemStack stack) {
      ItemEnchantments ench = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
      if (ench.isEmpty()) {
         return 0.0;
      }
      double sum = 0.0;
      for (Object2IntMap.Entry<Holder<Enchantment>> entry : ench.entrySet()) {
         sum += entry.getIntValue() * 2.5;
      }
      return sum;
   }

   private static double durabilityBonus(ItemStack stack) {
      if (!stack.isDamageableItem() || stack.getMaxDamage() <= 0) {
         return 1.0;
      }
      double remaining = 1.0 - ((double)stack.getDamageValue() / stack.getMaxDamage());
      return remaining * 2.0;
   }
}
