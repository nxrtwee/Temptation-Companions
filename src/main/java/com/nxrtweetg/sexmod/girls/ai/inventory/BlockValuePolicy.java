package com.nxrtweetg.sexmod.girls.ai.inventory;

import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Classifies blocks and block items by economic value and structural safety so companions
 * never pillar/bridge with valuable blocks or falling blocks, and never mine protected containers.
 */
public final class BlockValuePolicy {
   public enum BlockTier {
      CHEAP_BUILDING,
      FALLING_CHEAP,
      WOOD_BUILDING,
      VALUABLE,
      PROTECTED_STATION,
      UNBREAKABLE
   }

   private BlockValuePolicy() {
   }

   public static BlockTier classifyState(BlockState state) {
      if (state == null || state.isAir()) {
         return BlockTier.CHEAP_BUILDING;
      }

      Block block = state.getBlock();
      if (block == Blocks.BEDROCK
         || block == Blocks.BARRIER
         || block == Blocks.COMMAND_BLOCK
         || block == Blocks.CHAIN_COMMAND_BLOCK
         || block == Blocks.REPEATING_COMMAND_BLOCK
         || block == Blocks.END_PORTAL_FRAME
         || block == Blocks.END_PORTAL
         || block == Blocks.NETHER_PORTAL
         || block == Blocks.REINFORCED_DEEPSLATE) {
         return BlockTier.UNBREAKABLE;
      }

      if (block instanceof ChestBlock
         || block instanceof BarrelBlock
         || block instanceof ShulkerBoxBlock
         || block instanceof AbstractFurnaceBlock
         || block instanceof CraftingTableBlock
         || block instanceof BedBlock
         || block == Blocks.ENCHANTING_TABLE
         || block == Blocks.ANVIL
         || block == Blocks.CHIPPED_ANVIL
         || block == Blocks.DAMAGED_ANVIL
         || block == Blocks.BEACON
         || block == Blocks.BREWING_STAND
         || block == Blocks.ENDER_CHEST
         || block == Blocks.SPAWNER
         || block == Blocks.TRIAL_SPAWNER
         || block == Blocks.VAULT
         || block == Blocks.HOPPER
         || block == Blocks.DISPENSER
         || block == Blocks.DROPPER
         || block == Blocks.JUKEBOX
         || block == Blocks.LECTERN
         || block == Blocks.BELL
         || block == Blocks.RESPAWN_ANCHOR
         || block == Blocks.LODESTONE) {
         return BlockTier.PROTECTED_STATION;
      }

      if (isValuableBlock(block, state)) {
         return BlockTier.VALUABLE;
      }

      if (block instanceof FallingBlock) {
         return BlockTier.FALLING_CHEAP;
      }

      if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS)) {
         return BlockTier.WOOD_BUILDING;
      }

      if (isCheapTerrainBlock(block, state)) {
         return BlockTier.CHEAP_BUILDING;
      }

      return BlockTier.VALUABLE;
   }

   public static boolean isProtectedFromMining(BlockState state) {
      BlockTier tier = classifyState(state);
      if (tier == BlockTier.UNBREAKABLE || tier == BlockTier.PROTECTED_STATION) {
         return true;
      }
      Block b = state.getBlock();
      return b instanceof DoorBlock
         || b instanceof TrapDoorBlock
         || b == Blocks.OBSIDIAN
         || b == Blocks.CRYING_OBSIDIAN
         || b == Blocks.ANCIENT_DEBRIS
         || b == Blocks.NETHERITE_BLOCK
         || b == Blocks.TNT;
   }

   public static boolean isSafeNaturalGatherTarget(BlockState state) {
      if (state == null || state.isAir() || !state.getFluidState().isEmpty()) {
         return false;
      }
      BlockTier tier = classifyState(state);
      if (tier == BlockTier.CHEAP_BUILDING) {
         return isCheapTerrainBlock(state.getBlock(), state);
      }
      return state.is(BlockTags.LOGS);
   }

   /**
    * Preference score for spending a block item in scaffolding/pillaring/bridging.
    * Returns &lt; 0 if the item MUST NOT be used for building.
    */
   public static int buildingBlockPreference(ItemStack stack) {
      if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
         return -1;
      }

      Block block = blockItem.getBlock();
      BlockState state = block.defaultBlockState();
      BlockTier tier = classifyState(state);

      if (tier == BlockTier.VALUABLE || tier == BlockTier.PROTECTED_STATION || tier == BlockTier.UNBREAKABLE || tier == BlockTier.FALLING_CHEAP) {
         return -1;
      }

      if (block == Blocks.DIRT || block == Blocks.COARSE_DIRT || block == Blocks.COBBLESTONE || block == Blocks.COBBLED_DEEPSLATE || block == Blocks.NETHERRACK) {
         return 100;
      }
      if (block == Blocks.GRASS_BLOCK || block == Blocks.STONE || block == Blocks.DEEPSLATE || block == Blocks.ANDESITE || block == Blocks.DIORITE || block == Blocks.GRANITE || block == Blocks.TUFF || block == Blocks.BLACKSTONE || block == Blocks.BASALT || block == Blocks.MUD) {
         return 85;
      }
      if (block == Blocks.SANDSTONE || block == Blocks.RED_SANDSTONE || block == Blocks.END_STONE || block == Blocks.MOSS_BLOCK || block == Blocks.CLAY || state.is(BlockTags.TERRACOTTA)) {
         return 65;
      }
      if (stack.is(ItemTags.PLANKS)) {
         return 30;
      }
      return -1;
   }

   public static boolean isCheapBuildingBlockItem(ItemStack stack) {
      return buildingBlockPreference(stack) > 0;
   }

   public static boolean isDirtVariantState(BlockState state) {
      Block block = state.getBlock();
      return state.is(BlockTags.DIRT)
         || block == Blocks.GRASS_BLOCK
         || block == Blocks.PODZOL
         || block == Blocks.MYCELIUM
         || block == Blocks.DIRT_PATH
         || block == Blocks.MUD;
   }

   public static boolean isDirtVariantItem(ItemStack stack) {
      if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
         return false;
      }
      return isDirtVariantState(blockItem.getBlock().defaultBlockState());
   }

   public static boolean isValuableBlockItem(ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      }
      Item item = stack.getItem();
      if (item instanceof BlockItem blockItem) {
         BlockTier tier = classifyState(blockItem.getBlock().defaultBlockState());
         return tier == BlockTier.VALUABLE || tier == BlockTier.PROTECTED_STATION || tier == BlockTier.UNBREAKABLE;
      }
      return item == Items.DIAMOND
         || item == Items.EMERALD
         || item == Items.GOLD_INGOT
         || item == Items.IRON_INGOT
         || item == Items.NETHERITE_INGOT
         || item == Items.NETHERITE_SCRAP
         || item == Items.ANCIENT_DEBRIS
         || item == Items.LAPIS_LAZULI
         || item == Items.REDSTONE
         || item == Items.AMETHYST_SHARD
         || item == Items.NETHER_STAR
         || item == Items.TOTEM_OF_UNDYING
         || item == Items.ENCHANTED_GOLDEN_APPLE
         || item == Items.GOLDEN_APPLE;
   }

   private static boolean isCheapTerrainBlock(Block block, BlockState state) {
      return state.is(BlockTags.DIRT)
         || block == Blocks.GRASS_BLOCK
         || block == Blocks.PODZOL
         || block == Blocks.MYCELIUM
         || block == Blocks.DIRT_PATH
         || state.is(BlockTags.BASE_STONE_OVERWORLD)
         || state.is(BlockTags.BASE_STONE_NETHER)
         || state.is(BlockTags.TERRACOTTA)
         || block == Blocks.COBBLESTONE
         || block == Blocks.COBBLED_DEEPSLATE
         || block == Blocks.MOSSY_COBBLESTONE
         || block == Blocks.SANDSTONE
         || block == Blocks.RED_SANDSTONE
         || block == Blocks.BLACKSTONE
         || block == Blocks.BASALT
         || block == Blocks.SMOOTH_BASALT
         || block == Blocks.END_STONE
         || block == Blocks.CLAY
         || block == Blocks.MUD
         || block == Blocks.PACKED_MUD
         || block == Blocks.SNOW_BLOCK;
   }

   private static boolean isValuableBlock(Block block, BlockState state) {
      return state.is(BlockTags.GOLD_ORES)
         || state.is(BlockTags.IRON_ORES)
         || state.is(BlockTags.COPPER_ORES)
         || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getPath().endsWith("_ore")
         || block instanceof net.minecraft.world.level.block.WeatheringCopper
         || block == Blocks.ANCIENT_DEBRIS
         || block == Blocks.GILDED_BLACKSTONE
         || block == Blocks.DIAMOND_BLOCK
         || block == Blocks.EMERALD_BLOCK
         || block == Blocks.GOLD_BLOCK
         || block == Blocks.IRON_BLOCK
         || block == Blocks.LAPIS_BLOCK
         || block == Blocks.REDSTONE_BLOCK
         || block == Blocks.COAL_BLOCK
         || block == Blocks.NETHERITE_BLOCK
         || block == Blocks.QUARTZ_BLOCK
         || block == Blocks.AMETHYST_BLOCK
         || block == Blocks.BUDDING_AMETHYST
         || block == Blocks.RAW_IRON_BLOCK
         || block == Blocks.RAW_GOLD_BLOCK
         || block == Blocks.RAW_COPPER_BLOCK
         || block == Blocks.OBSIDIAN
         || block == Blocks.CRYING_OBSIDIAN
         || block == Blocks.GLOWSTONE
         || block == Blocks.SEA_LANTERN
         || block == Blocks.BOOKSHELF
         || block == Blocks.TNT
         || block == Blocks.SPONGE
         || block == Blocks.WET_SPONGE;
   }
}
