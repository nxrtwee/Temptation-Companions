package com.nxrtweetg.sexmod.girls.ai.test;

import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.world.CraftingPlanner;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * In-game test scenarios triggered via {@code /sexmod test <suite> [character]} for verifying
 * obstacle pathfinding, bunny-hop/edge-jumps, crafting, smelting, cheap-block gathering,
 * hold-mining, and dropped-item reaction.
 */
public final class GirlAiTestSuite {
   public static final String TEST_ENTITY_TAG = "sexmod_ai_test";
   public static final List<String> SUITE_NAMES = List.of(
      "obstacle", "bunnyhop", "craft", "smelt", "gather", "break", "pickup", "cleanup"
   );

   private GirlAiTestSuite() {
   }

   public static int run(ServerPlayer player, String suite, String character) {
      ServerLevel level = player.serverLevel();
      if ("cleanup".equals(suite)) {
         int removed = cleanupTestEntities(level, player);
         player.sendSystemMessage(Component.literal("[Test] Removed " + removed + " test companions."));
         return 1;
      }

      EntityType<? extends SceneGirlEntity> type = ModEntities.all().get(character);
      if (type == null) {
         player.sendSystemMessage(Component.literal("[Test] Unknown character: " + character));
         return 0;
      }

      Direction forward = Direction.fromYRot(player.getYRot());
      Direction right = forward.getClockWise();
      BlockPos base = player.blockPosition().relative(forward, 4);

      return switch (suite) {
         case "obstacle" -> runObstacleTest(player, level, type, base, forward, right);
         case "bunnyhop" -> runBunnyHopTest(player, level, type, base, forward, right);
         case "craft" -> runCraftTest(player, level, type, base);
         case "smelt" -> runSmeltTest(player, level, type, base, forward);
         case "gather" -> runGatherTest(player, level, type, base, forward, right);
         case "break" -> runBreakTest(player, level, type, base, forward);
         case "pickup" -> runPickupTest(player, level, type, base, forward);
         default -> {
            player.sendSystemMessage(Component.literal("[Test] Unknown suite '" + suite + "'. Available: " + String.join(", ", SUITE_NAMES)));
            yield 0;
         }
      };
   }

   private static SceneGirlEntity spawnTestGirl(
      ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos pos, float yaw
   ) {
      SceneGirlEntity girl = type.create(level, EntitySpawnReason.COMMAND);
      if (girl == null) {
         return null;
      }
      girl.addTag(TEST_ENTITY_TAG);
      girl.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0F);
      level.addFreshEntity(girl);
      return girl;
   }

   private static void clearArenaBox(ServerLevel level, BlockPos origin, Direction forward, Direction right, int len, int halfWidth, int height) {
      for (int f = -1; f <= len + 2; f++) {
         for (int r = -halfWidth; r <= halfWidth; r++) {
            BlockPos col = origin.relative(forward, f).relative(right, r);
            level.setBlock(col.below(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            for (int y = 0; y <= height; y++) {
               level.setBlock(col.above(y), Blocks.AIR.defaultBlockState(), 3);
            }
         }
      }
   }

   private static int runObstacleTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base, Direction forward, Direction right
   ) {
      clearArenaBox(level, base, forward, right, 22, 2, 7);

      // 1) 2-block empty pit at f = 3..4
      for (int f = 3; f <= 4; f++) {
         for (int r = -2; r <= 2; r++) {
            BlockPos p = base.relative(forward, f).relative(right, r);
            level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p.below(2), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p.below(3), Blocks.COBBLESTONE.defaultBlockState(), 3);
         }
      }

      // 2) 2-block lava pit at f = 7..8 (parkour jump over lava)
      for (int f = 7; f <= 8; f++) {
         for (int r = -2; r <= 2; r++) {
            BlockPos p = base.relative(forward, f).relative(right, r);
            level.setBlock(p.below(), Blocks.LAVA.defaultBlockState(), 3);
            level.setBlock(p.below(2), Blocks.OBSIDIAN.defaultBlockState(), 3);
         }
      }

      // 3) 4-block wide air/lava gap at f = 11..14 (requires bridging!)
      for (int f = 11; f <= 14; f++) {
         for (int r = -2; r <= 2; r++) {
            BlockPos p = base.relative(forward, f).relative(right, r);
            level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p.below(2), Blocks.LAVA.defaultBlockState(), 3);
            level.setBlock(p.below(3), Blocks.OBSIDIAN.defaultBlockState(), 3);
         }
      }

      // 4) 2-block wall obstacle at f = 17 (requires mine-through!)
      for (int r = -2; r <= 2; r++) {
         BlockPos wall = base.relative(forward, 17).relative(right, r);
         level.setBlock(wall, Blocks.DIRT.defaultBlockState(), 3);
         level.setBlock(wall.above(), Blocks.STONE.defaultBlockState(), 3);
      }

      // 5) Raised emerald goal platform (+2 up) at f = 20..21 (requires pillar-up / step-up!)
      for (int f = 20; f <= 21; f++) {
         for (int r = -2; r <= 2; r++) {
            BlockPos p = base.relative(forward, f).relative(right, r);
            level.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 3);
            level.setBlock(p.above(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
         }
      }
      BlockPos goalStand = base.relative(forward, 21).above(2);
      level.setBlock(goalStand.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      GirlInventoryManager inv = girl.aiBrain().inventory();
      inv.insertItem(new ItemStack(Items.DIRT, 32));
      inv.insertItem(new ItemStack(Items.IRON_PICKAXE, 1));
      inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
      inv.autoEquipBestGear();

      girl.aiBrain().context().startTestMoveGoal(goalStand, 2, player.getUUID(), level.getGameTime() + 900L);
      player.sendSystemMessage(Component.literal(
         "[Test: obstacle] Spawned " + girl.getName().getString() + ". Course: 2-pit + 2-lava + 4-bridge + wall-mine + 2-pillar -> " + goalStand.toShortString()
      ));
      return 1;
   }

   private static int runBunnyHopTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base, Direction forward, Direction right
   ) {
      clearArenaBox(level, base, forward, right, 30, 2, 6);
      // Safe 2-block step-down at f = 14..30
      for (int f = 14; f <= 30; f++) {
         for (int r = -2; r <= 2; r++) {
            BlockPos p = base.relative(forward, f).relative(right, r);
            level.setBlock(p.below(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p.below(2), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(p.below(3), Blocks.MOSS_BLOCK.defaultBlockState(), 3);
         }
      }
      // Unsafe 6-block drop off to the right side at f = 10..13 (must NOT jump off it)
      for (int f = 10; f <= 13; f++) {
         BlockPos cliff = base.relative(forward, f).relative(right, 2);
         for (int d = 1; d <= 6; d++) {
            level.setBlock(cliff.below(d), Blocks.AIR.defaultBlockState(), 3);
         }
      }

      BlockPos goalStand = base.relative(forward, 28).below(2);
      level.setBlock(goalStand.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      girl.aiBrain().context().startTestMoveGoal(goalStand, 2, player.getUUID(), level.getGameTime() + 600L);
      player.sendSystemMessage(Component.literal(
         "[Test: bunnyhop] Running 28 blocks with safe 2-block edge drop -> " + goalStand.toShortString() + " (watch edge jump & sparse long-distance hop)."
      ));
      return 1;
   }

   private static int runCraftTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base
   ) {
      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      GirlInventoryManager inv = girl.aiBrain().inventory();
      inv.insertItem(new ItemStack(Items.OAK_LOG, 4));
      inv.insertItem(new ItemStack(Items.COBBLESTONE, 12));
      inv.insertItem(new ItemStack(Items.IRON_INGOT, 3));

      boolean furnaceOk = CraftingPlanner.tryCraftFurnace(level, inv);
      boolean tableOk = CraftingPlanner.tryCraftCraftingTable(level, inv);
      boolean toolsOk = CraftingPlanner.tryCraftMissingBasicTools(level, inv, true);
      inv.autoEquipBestGear();

      player.sendSystemMessage(Component.literal(
         "[Test: craft] furnace=" + furnaceOk + ", table=" + tableOk + ", tools=" + toolsOk
            + " | Mainhand=" + girl.getItemBySlot(EquipmentSlot.MAINHAND).getHoverName().getString()
      ));
      return 1;
   }

   private static int runSmeltTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base, Direction forward
   ) {
      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      GirlInventoryManager inv = girl.aiBrain().inventory();
      inv.insertItem(new ItemStack(Items.BEEF, 4));
      inv.insertItem(new ItemStack(Items.COAL, 4));
      inv.insertItem(new ItemStack(Items.COBBLESTONE, 8));
      girl.aiBrain().context().setHunger(6.0F);
      girl.aiBrain().context().setSaturation(0.0F);

      player.sendSystemMessage(Component.literal(
         "[Test: smelt] Spawned " + girl.getName().getString()
            + " hungry (6/20) with raw beef + coal + cobble. Watch her craft/place furnace, cook steak, and eat!"
      ));
      return 1;
   }

   private static int runGatherTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base, Direction forward, Direction right
   ) {
      clearArenaBox(level, base, forward, right, 12, 3, 6);
      // Place natural dirt patch nearby on the left so she can mine cheap blocks
      for (int f = 1; f <= 3; f++) {
         BlockPos dirtPatch = base.relative(forward, f).relative(right, -2);
         level.setBlock(dirtPatch, Blocks.DIRT.defaultBlockState(), 3);
         level.setBlock(dirtPatch.above(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
      }
      // 3-block raised emerald platform at f = 6..8
      for (int f = 6; f <= 8; f++) {
         for (int r = -2; r <= 2; r++) {
            BlockPos p = base.relative(forward, f).relative(right, r);
            level.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 3);
            level.setBlock(p.above(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            level.setBlock(p.above(2), Blocks.STONE_BRICKS.defaultBlockState(), 3);
         }
      }
      BlockPos goalStand = base.relative(forward, 7).above(3);
      level.setBlock(goalStand.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      GirlInventoryManager inv = girl.aiBrain().inventory();
      inv.insertItem(new ItemStack(Items.DIAMOND_BLOCK, 64));
      inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));

      girl.aiBrain().context().startTestMoveGoal(goalStand, 2, player.getUUID(), level.getGameTime() + 900L);
      player.sendSystemMessage(Component.literal(
         "[Test: gather] Given ONLY 64 Diamond Blocks (0 dirt). Watch her refuse diamond blocks, mine nearby dirt, and pillar up!"
      ));
      return 1;
   }

   private static int runBreakTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base, Direction forward
   ) {
      BlockPos b1 = base.relative(forward, 2);
      BlockPos b2 = base.relative(forward, 3);
      BlockPos b3 = base.relative(forward, 4);
      level.setBlock(b1, Blocks.DIRT.defaultBlockState(), 3);
      level.setBlock(b2, Blocks.OAK_LOG.defaultBlockState(), 3);
      level.setBlock(b3, Blocks.STONE.defaultBlockState(), 3);

      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      GirlInventoryManager inv = girl.aiBrain().inventory();
      inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
      inv.insertItem(new ItemStack(Items.IRON_AXE, 1));
      inv.insertItem(new ItemStack(Items.IRON_PICKAXE, 1));
      inv.autoEquipBestGear();

      girl.aiBrain().context().startTestBreakQueue(List.of(b1, b2, b3), player.getUUID(), level.getGameTime() + 600L);
      player.sendSystemMessage(Component.literal(
         "[Test: break] Testing continuous hold-mining on Dirt, Oak Log, Stone with real drops."
      ));
      return 1;
   }

   private static int runPickupTest(
      ServerPlayer player, ServerLevel level, EntityType<? extends SceneGirlEntity> type, BlockPos base, Direction forward
   ) {
      SceneGirlEntity girl = spawnTestGirl(level, type, base, player.getYRot());
      if (girl == null) {
         return 0;
      }
      BlockPos dropPos = base.relative(forward, 5);
      List<ItemStack> drops = List.of(
         new ItemStack(Items.COBBLESTONE, 16),
         new ItemStack(Items.COOKED_BEEF, 4),
         new ItemStack(Items.DIAMOND_CHESTPLATE, 1),
         new ItemStack(Items.SHIELD, 1),
         new ItemStack(Items.TOTEM_OF_UNDYING, 1)
      );
      for (ItemStack stack : drops) {
         ItemEntity item = new ItemEntity(level, dropPos.getX() + 0.5, dropPos.getY() + 0.5, dropPos.getZ() + 0.5, stack);
         item.setDefaultPickUpDelay();
         item.setThrower(player);
         level.addFreshEntity(item);
      }
      player.sendSystemMessage(Component.literal(
         "[Test: pickup] Dropped cobble, steak, chestplate, shield, and totem 5 blocks away. Watch her notice, collect, and prioritize Totem > Shield in offhand!"
      ));
      return 1;
   }

   private static int cleanupTestEntities(ServerLevel level, ServerPlayer player) {
      List<Entity> found = new ArrayList<>(level.getEntities(player, player.getBoundingBox().inflate(128.0), e -> e.getTags().contains(TEST_ENTITY_TAG)));
      for (Entity e : found) {
         e.discard();
      }
      return found.size();
   }
}
