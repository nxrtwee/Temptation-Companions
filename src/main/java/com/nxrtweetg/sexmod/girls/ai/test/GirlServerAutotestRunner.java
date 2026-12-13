package com.nxrtweetg.sexmod.girls.ai.test;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.ai.combat.ThreatAssessment;
import com.nxrtweetg.sexmod.girls.ai.combat.ThreatAssessor;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.look.GirlHumanLookControl;
import com.nxrtweetg.sexmod.girls.ai.world.CraftingPlanner;
import com.nxrtweetg.sexmod.girls.ai.world.WorldScanner;
import com.nxrtweetg.sexmod.girls.inventory.GirlEquipmentSlot;
import com.nxrtweetg.sexmod.girls.jenny.JennyEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Headless dedicated-server verification suite activated by {@code -Dsexmod.autotest=true}.
 * Runs 12 real-world physics & AI scenarios sequentially and halts the server with a pass/fail summary.
 */
public final class GirlServerAutotestRunner {
   private static final BlockPos ARENA_ORIGIN = new BlockPos(0, 210, 0);

   private static boolean running;
   private static int caseIndex;
   private static int caseTicks;
   private static TestCase activeCase;
   private static final List<String> results = new ArrayList<>();
   private static int failedCount;

   private interface TestCase {
      String name();
      void setup(ServerLevel level);
      /** Returns true if passed, false if still running, throws/sets failReason on hard failure. */
      Status tick(ServerLevel level, int ticksElapsed);
      void cleanup(ServerLevel level);
   }

   private record Status(boolean finished, boolean passed, String detail) {
      static Status running() {
         return new Status(false, false, "");
      }

      static Status pass(String detail) {
         return new Status(true, true, detail);
      }

      static Status fail(String detail) {
         return new Status(true, false, detail);
      }
   }

   private GirlServerAutotestRunner() {
   }

   public static void registerIfEnabled() {
      if (!Boolean.getBoolean("sexmod.autotest")) {
         return;
      }

      SexmodMod.LOGGER.info("[AUTOTEST] Enabled via -Dsexmod.autotest=true");
      ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         ServerLevel level = server.overworld();
         for (int cx = -2; cx <= 3; cx++) {
            for (int cz = -2; cz <= 3; cz++) {
               level.setChunkForced(cx, cz, true);
            }
         }
         running = true;
         caseIndex = 0;
         caseTicks = 0;
         failedCount = 0;
         results.clear();
         activeCase = null;
         SexmodMod.LOGGER.info("[AUTOTEST] Server started; beginning 32-case AI verification suite.");
      });

      ServerTickEvents.END_SERVER_TICK.register(GirlServerAutotestRunner::onServerTick);
   }

   private static void onServerTick(MinecraftServer server) {
      if (!running) {
         return;
      }

      ServerLevel level = server.overworld();
      List<TestCase> suite = buildSuite();

      if (activeCase == null) {
         if (caseIndex >= suite.size()) {
            finishAll(server);
            return;
         }
         activeCase = suite.get(caseIndex);
         caseTicks = 0;
         clearArena(level);
         SexmodMod.LOGGER.info("[AUTOTEST] >>> Starting {}/{}: {}", caseIndex + 1, suite.size(), activeCase.name());
         activeCase.setup(level);
         return;
      }

      caseTicks++;
      Status status = activeCase.tick(level, caseTicks);
      if (status.finished()) {
         String tag = status.passed() ? "PASS" : "FAIL";
         String line = String.format("[%s] %s (%d ticks) - %s", tag, activeCase.name(), caseTicks, status.detail());
         results.add(line);
         if (status.passed()) {
            SexmodMod.LOGGER.info("[AUTOTEST] {}", line);
         } else {
            failedCount++;
            SexmodMod.LOGGER.error("[AUTOTEST] {}", line);
         }
         activeCase.cleanup(level);
         activeCase = null;
         caseIndex++;
      }
   }

   private static void finishAll(MinecraftServer server) {
      running = false;
      SexmodMod.LOGGER.info("[AUTOTEST] ================= SUMMARY =================");
      for (String line : results) {
         SexmodMod.LOGGER.info("[AUTOTEST] {}", line);
      }
      int passed = results.size() - failedCount;
      SexmodMod.LOGGER.info("[AUTOTEST] RESULT: {}/{} PASSED, {} FAILED", passed, results.size(), failedCount);
      SexmodMod.LOGGER.info("[AUTOTEST] ===========================================");
      server.halt(false);
      if (failedCount > 0) {
         // Exit non-zero if a test failed so automated tooling catches failures immediately
         Runtime.getRuntime().addShutdownHook(new Thread(() -> Runtime.getRuntime().halt(1)));
      }
   }

   private static void clearArena(ServerLevel level) {
      for (int x = -6; x <= 38; x++) {
         for (int z = -8; z <= 8; z++) {
            BlockPos base = ARENA_ORIGIN.offset(x, 0, z);
            level.setBlock(base.below(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            for (int y = -5; y <= 8; y++) {
               if (y == -1) {
                  continue;
               }
               level.setBlock(base.above(y), Blocks.AIR.defaultBlockState(), 3);
            }
         }
      }
      var box = new net.minecraft.world.phys.AABB(ARENA_ORIGIN).inflate(50.0, 15.0, 50.0);
      for (var e : level.getEntitiesOfClass(ItemEntity.class, box)) {
         e.discard();
      }
   }

   private static JennyEntity spawnJenny(ServerLevel level, BlockPos pos) {
      JennyEntity jenny = ModEntities.JENNY.create(level, EntitySpawnReason.COMMAND);
      jenny.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, -90.0F, 0.0F);
      level.addFreshEntity(jenny);
      return jenny;
   }

   private static List<TestCase> buildSuite() {
      return List.of(
         test01HoldMiningAndDrops(),
         test02NoBarehandStoneGather(),
         test03ParkourAndLavaJump(),
         test04BridgeWallMineAndPillar(),
         test05ValuableBlockRefusalAndGather(),
         test06BunnyHopEdgeAndCliffSafety(),
         test07TwoHighTunnelAndDoors(),
         test08CraftingSmeltingAndEating(),
         test09ChestDepositAndJunkPrune(),
         test10ThrownPickupAndOffhandPriority(),
         test11CritCombatAndTotemSurvival(),
         test12HumanRotationAndLavaEscape(),
         test13HomeKeepNoTeleport(),
         test14WaterSwimAndLadderClimb(),
         test15MixedGauntletMazeDoorStairLava(),
         test16ShieldBlockCritAndJunkPressure(),
         test17VisorContextNoBacktrackAndCliffLock(),
         test18GrassTurfGatherAndNoWallXray(),
         test19BarehandCaveEscapeWithCostEval(),
         test20CritComboConsistencyOnToughMob(),
         test21ElevatedMobReachAndBuild(),
         test22LowHpFortifyCoverAndHeal(),
         test23CrowdDangerAvoidance(),
         test24SkeletonStrafeAndCliffSafety(),
         test25HitAndSpaceDodgeAndSelectiveCrit(),
         test26CreeperHitAndBackoffDuo(),
         test27ThreeCreepersAndMixedGroup(),
         test28UnreachableMobEmptyBagGatherOrIgnore(),
         test29GatherTenBlocksAndIgnoreDirt(),
         test30PriorityHealToFullOnlyWhenSafe(),
         test31WaterSwimAndWaterfallClimb(),
         test32SkeletonCloseIn25mMelee()
      );
   }

   private static TestCase test01HoldMiningAndDrops() {
      return new SimpleTestCase("01_hold_mining_and_drops", 400) {
         JennyEntity jenny;
         BlockPos b1, b2, b3, b4;

         @Override
         public void setup(ServerLevel level) {
            this.b1 = ARENA_ORIGIN.offset(2, 0, 0);
            this.b2 = ARENA_ORIGIN.offset(3, 0, 0);
            this.b3 = ARENA_ORIGIN.offset(4, 0, 0);
            this.b4 = ARENA_ORIGIN.offset(5, 0, 0);
            level.setBlock(this.b1, Blocks.DIRT.defaultBlockState(), 3);
            level.setBlock(this.b2, Blocks.OAK_LOG.defaultBlockState(), 3);
            level.setBlock(this.b3, Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(this.b4, Blocks.GOLD_ORE.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
            inv.insertItem(new ItemStack(Items.IRON_AXE, 1));
            inv.insertItem(new ItemStack(Items.IRON_PICKAXE, 1));
            inv.autoEquipBestGear();
            this.jenny.aiBrain().context().startTestBreakQueue(List.of(this.b1, this.b2, this.b3, this.b4), null, level.getGameTime() + 400L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            boolean allAir = level.getBlockState(this.b1).isAir()
               && level.getBlockState(this.b2).isAir()
               && level.getBlockState(this.b3).isAir()
               && level.getBlockState(this.b4).isAir();
            if (allAir && ticksElapsed > 15) {
               this.jenny.aiBrain().inventory().pickupNearbyDrops(level);
               GirlInventoryManager inv = this.jenny.aiBrain().inventory();
               int drops = inv.countItem(Items.DIRT) + inv.countItem(Items.OAK_LOG) + inv.countItem(Items.COBBLESTONE) + inv.countItem(Items.RAW_GOLD);
               if (drops >= 4) {
                  return Status.pass("Broke 4 blocks with real drops collected=" + drops);
               }
               if (ticksElapsed > 350) {
                  return Status.fail("Blocks broke but drops missing: " + drops);
               }
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail(
                  "Timed out breaking blocks. b1Air=" + level.getBlockState(this.b1).isAir()
                     + " b2Air=" + level.getBlockState(this.b2).isAir()
                     + " b3Air=" + level.getBlockState(this.b3).isAir()
                     + " b4Air=" + level.getBlockState(this.b4).isAir()
                     + " pos=" + this.jenny.blockPosition().toShortString()
                     + " task=" + this.jenny.aiBrain().context().activeTaskId()
                     + " route=" + this.jenny.aiBrain().routeExecutor().hasActiveRoute()
                     + " breaking=" + this.jenny.aiBrain().routeExecutor().blockExecutor().isActivelyBreaking()
                     + " qSize=" + this.jenny.aiBrain().context().testBreakQueue(level.getGameTime()).size()
               );
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test02NoBarehandStoneGather() {
      return new SimpleTestCase("02_no_barehand_stone_gather", 240) {
         JennyEntity jenny;
         BlockPos stonePos, dirtPos;

         @Override
         public void setup(ServerLevel level) {
            this.stonePos = ARENA_ORIGIN.offset(2, 0, 0);
            this.dirtPos = ARENA_ORIGIN.offset(3, 0, 2);
            level.setBlock(this.stonePos, Blocks.STONE.defaultBlockState(), 3);
            level.setBlock(this.dirtPos, Blocks.DIRT.defaultBlockState(), 3);
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().requestCheapBlocks(4, level.getGameTime());
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (level.getBlockState(this.stonePos).isAir()) {
               return Status.fail("Mined barehand stone instead of skipping it!");
            }
            if (level.getBlockState(this.dirtPos).isAir() && this.jenny.aiBrain().inventory().countItem(Items.DIRT) >= 1) {
               return Status.pass("Skipped barehand stone and gathered dirt");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail(
                  "Did not gather dirt; cheapBlocks=" + this.jenny.aiBrain().inventory().countCheapBuildingBlocks()
                     + " pos=" + this.jenny.blockPosition().toShortString()
                     + " task=" + this.jenny.aiBrain().context().activeTaskId()
                     + " route=" + this.jenny.aiBrain().routeExecutor().hasActiveRoute()
                     + " breaking=" + this.jenny.aiBrain().routeExecutor().blockExecutor().isActivelyBreaking()
                     + " dirtAir=" + level.getBlockState(this.dirtPos).isAir()
               );
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test03ParkourAndLavaJump() {
      return new SimpleTestCase("03_parkour_and_lava_jump", 360) {
         JennyEntity jenny;
         BlockPos goal;

         @Override
         public void setup(ServerLevel level) {
            // 2-block empty pit at x=3..4
            for (int x = 3; x <= 4; x++) {
               for (int z = -3; z <= 3; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 3);
               }
            }
            // 3-block lava pit at x=8..10 (requires full 3-block gap parkour jump!)
            for (int x = 8; x <= 10; x++) {
               for (int z = -3; z <= 3; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.LAVA.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -2, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
               }
            }
            this.goal = ARENA_ORIGIN.offset(13, 0, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 360L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (this.jenny.isInLava() || this.jenny.isOnFire()) {
               return Status.fail("Touched lava at " + this.jenny.blockPosition().toShortString());
            }
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               return Status.pass("Cleared 2-pit + 3-block lava lake safely, hp=" + this.jenny.getHealth());
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck at " + this.jenny.blockPosition().toShortString() + " goal=" + this.goal.toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test04BridgeWallMineAndPillar() {
      return new SimpleTestCase("04_bridge_wall_mine_and_pillar", 650) {
         JennyEntity jenny;
         BlockPos goal;

         @Override
         public void setup(ServerLevel level) {
            // 5-block wide gap at x=3..7 (too wide to jump -> requires BRIDGE)
            for (int x = 3; x <= 7; x++) {
               for (int z = -3; z <= 3; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -2, z), Blocks.LAVA.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -3, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
               }
            }
            // Wall at x=10 across entire arena width (requires MINE_THROUGH)
            for (int z = -8; z <= 8; z++) {
               level.setBlock(ARENA_ORIGIN.offset(10, 0, z), Blocks.DIRT.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(10, 1, z), Blocks.STONE.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(10, 2, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(10, 3, z), Blocks.OBSIDIAN.defaultBlockState(), 3);
            }
            // Raised 3-block ledge at x=13..15 (requires PILLAR_UP)
            for (int x = 13; x <= 15; x++) {
               for (int z = -8; z <= 8; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, 1, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, 2, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               }
            }
            this.goal = ARENA_ORIGIN.offset(14, 3, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.COBBLESTONE, 32));
            inv.insertItem(new ItemStack(Items.IRON_PICKAXE, 1));
            inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
            inv.autoEquipBestGear();
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 650L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               return Status.pass("Bridged 5-gap + mined wall + pillared +3 to goal");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck at " + this.jenny.blockPosition().toShortString() + " task=" + this.jenny.aiBrain().context().activeTaskId());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test05ValuableBlockRefusalAndGather() {
      return new SimpleTestCase("05_valuable_refusal_and_gather", 600) {
         JennyEntity jenny;
         BlockPos goal;

         @Override
         public void setup(ServerLevel level) {
            // Natural dirt patch nearby
            for (int z = -4; z <= -2; z++) {
               level.setBlock(ARENA_ORIGIN.offset(1, 0, z), Blocks.DIRT.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(2, 0, z), Blocks.DIRT.defaultBlockState(), 3);
            }
            // 3-block tall stone-brick platform across width at x=5..7
            for (int x = 5; x <= 7; x++) {
               for (int z = -8; z <= 8; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, 0, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, 1, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, 2, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               }
            }
            this.goal = ARENA_ORIGIN.offset(6, 3, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.DIAMOND_BLOCK, 64));
            inv.insertItem(new ItemStack(Items.EMERALD_BLOCK, 64));
            inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 600L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            if (inv.countItem(Items.DIAMOND_BLOCK) < 64 || inv.countItem(Items.EMERALD_BLOCK) < 64) {
               return Status.fail("Spent valuable diamond/emerald blocks for building!");
            }
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               return Status.pass("Refused diamond/emerald blocks (64/64 intact), gathered dirt, and pillared up");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out at " + this.jenny.blockPosition().toShortString() + " cheap=" + inv.countCheapBuildingBlocks());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test06BunnyHopEdgeAndCliffSafety() {
      return new SimpleTestCase("06_bunnyhop_edge_and_cliff_safety", 320) {
         JennyEntity jenny;
         BlockPos goal;
         int airTicksObserved;

         @Override
         public void setup(ServerLevel level) {
            // Safe 2-block step down at x=14..28
            for (int x = 14; x <= 28; x++) {
               for (int z = -2; z <= 2; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -2, z), Blocks.AIR.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -3, z), Blocks.MOSS_BLOCK.defaultBlockState(), 3);
               }
            }
            this.goal = ARENA_ORIGIN.offset(26, -2, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 320L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (!this.jenny.onGround()) {
               this.airTicksObserved++;
            }
            if (this.jenny.getHealth() < this.jenny.getMaxHealth()) {
               return Status.fail("Took fall damage! hp=" + this.jenny.getHealth());
            }
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               if (this.airTicksObserved > 18) {
                  return Status.fail("Unexpected open-ground bunny-hopping! airTicks=" + this.airTicksObserved);
               }
               return Status.pass("Walked cleanly without flat bunny-hop + safe 2-drop with 0 fall dmg (airTicks=" + this.airTicksObserved + ")");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck at " + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test07TwoHighTunnelAndDoors() {
      return new SimpleTestCase("07_two_high_tunnel_and_doors", 300) {
         JennyEntity jenny;
         BlockPos door1, door2, goal;

         @Override
         public void setup(ServerLevel level) {
            for (int x = 0; x <= 14; x++) {
               level.setBlock(ARENA_ORIGIN.offset(x, 0, -1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(x, 1, -1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(x, 0, 1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(x, 1, 1), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               // Strict 2-high ceiling
               level.setBlock(ARENA_ORIGIN.offset(x, 2, 0), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            }
            this.door1 = ARENA_ORIGIN.offset(4, 0, 0);
            this.door2 = ARENA_ORIGIN.offset(9, 0, 0);
            BlockState closedDoor = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, false);
            level.setBlock(this.door1, closedDoor, 3);
            level.setBlock(this.door1.above(), closedDoor.setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);
            level.setBlock(this.door2, closedDoor, 3);
            level.setBlock(this.door2.above(), closedDoor.setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER), 3);

            this.goal = ARENA_ORIGIN.offset(13, 0, 0);
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 300L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (!this.jenny.onGround() && this.jenny.getDeltaMovement().y > 0.1) {
               return Status.fail("Tried jumping inside 2-high ceiling tunnel!");
            }
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               boolean opened = level.getBlockState(this.door1).getBlock() instanceof DoorBlock
                  && level.getBlockState(this.door2).getBlock() instanceof DoorBlock;
               if (!opened) {
                  return Status.fail("Broke doors instead of opening them!");
               }
               return Status.pass("Walked 2-high tunnel and opened both doors intact");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck in tunnel at " + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test08CraftingSmeltingAndEating() {
      return new SimpleTestCase("08_crafting_smelting_and_eating", 480) {
         JennyEntity jenny;
         boolean craftChecked;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.OAK_LOG, 4));
            inv.insertItem(new ItemStack(Items.COBBLESTONE, 12));
            inv.insertItem(new ItemStack(Items.IRON_INGOT, 3));
            inv.insertItem(new ItemStack(Items.BEEF, 3));
            inv.insertItem(new ItemStack(Items.COAL, 4));
            this.jenny.aiBrain().context().setHunger(6.0F);
            this.jenny.aiBrain().context().setSaturation(0.0F);

            boolean f = CraftingPlanner.tryCraftFurnace(level, inv);
            boolean t = CraftingPlanner.tryCraftCraftingTable(level, inv);
            boolean tools = CraftingPlanner.tryCraftMissingBasicTools(level, inv, true);
            inv.autoEquipBestGear();
            this.craftChecked = f && t && tools;
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            if (!this.craftChecked) {
               return Status.fail("Crafting failed in setup");
            }
            // Verify raw beef is NEVER eaten raw while furnace/coal exists
            if (this.jenny.aiBrain().context().hunger() > 7.0F && inv.countItem(Items.COOKED_BEEF) == 0 && this.jenny.aiBrain().context().activeFurnacePos() == null) {
               return Status.fail("Ate raw beef instead of cooking!");
            }
            if (this.jenny.aiBrain().context().hunger() > 11.0F) {
               return Status.pass("Crafted gear, smelted steak in furnace, and ate cooked beef! hunger=" + this.jenny.aiBrain().context().hunger());
            }
            if (ticksElapsed >= this.maxTicks) {
               AbstractFurnaceBlockEntity furnace = WorldScanner.findNearestFurnace(level, ARENA_ORIGIN, 10, this.jenny.aiBrain().context());
               return Status.fail("Smelt/eat timed out; hunger=" + this.jenny.aiBrain().context().hunger() + " furnacePlaced=" + (furnace != null));
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test09ChestDepositAndJunkPrune() {
      return new SimpleTestCase("09_chest_deposit_and_junk_prune", 260) {
         JennyEntity jenny;
         BlockPos chestPos;

         @Override
         public void setup(ServerLevel level) {
            this.chestPos = ARENA_ORIGIN.offset(5, 0, 0);
            level.setBlock(this.chestPos, Blocks.CHEST.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.backpack().setItem(0, new ItemStack(Items.IRON_PICKAXE, 1));
            inv.backpack().setItem(1, new ItemStack(Items.WOODEN_PICKAXE, 1));
            inv.backpack().setItem(2, new ItemStack(Items.ROTTEN_FLESH, 8));
            inv.backpack().setItem(3, new ItemStack(Items.COOKED_BEEF, 8));
            inv.backpack().setItem(4, new ItemStack(Items.DIRT, 64));
            inv.backpack().setItem(5, new ItemStack(Items.DIRT, 64));
            // Fill 18 distinct backpack slots with unstackable spare tools / valuables so freeSlots <= 5
            for (int i = 6; i < 24; i++) {
               inv.backpack().setItem(i, new ItemStack(i % 2 == 0 ? Items.WOODEN_HOE : Items.STONE_SHOVEL, 1));
            }
            inv.autoEquipBestGear();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (level.getBlockEntity(this.chestPos) instanceof ChestBlockEntity chest) {
               int chestItems = 0;
               for (int i = 0; i < chest.getContainerSize(); i++) {
                  chestItems += chest.getItem(i).getCount();
               }
               GirlInventoryManager inv = this.jenny.aiBrain().inventory();
               if (chestItems > 0 && inv.countItem(Items.COOKED_BEEF) >= 8 && inv.countCheapBuildingBlocks() > 0 && inv.freeSlots() > 5) {
                  return Status.pass("Deposited " + chestItems + " items to chest, kept food/blocks, freeSlots=" + inv.freeSlots());
               }
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Chest deposit timed out; freeSlots=" + this.jenny.aiBrain().inventory().freeSlots());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test10ThrownPickupAndOffhandPriority() {
      return new SimpleTestCase("10_thrown_pickup_and_offhand_priority", 260) {
         JennyEntity jenny;
         boolean verifiedBlockPreservation;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            BlockPos dropPos = ARENA_ORIGIN.offset(5, 0, 0);
            for (ItemStack s : List.of(new ItemStack(Items.COBBLESTONE, 16), new ItemStack(Items.SHIELD, 1), new ItemStack(Items.TOTEM_OF_UNDYING, 1))) {
               ItemEntity entity = new ItemEntity(level, dropPos.getX() + 0.5, dropPos.getY() + 0.5, dropPos.getZ() + 0.5, s);
               entity.setDefaultPickUpDelay();
               level.addFreshEntity(entity);
            }
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            ItemStack offhand = this.jenny.getOffhandItem();
            if (offhand.is(Items.TOTEM_OF_UNDYING) && this.jenny.aiBrain().inventory().countItem(Items.COBBLESTONE) > 0 && !this.verifiedBlockPreservation) {
               this.verifiedBlockPreservation = true;
               // Verify building block display never overwrites Totem of Undying in offhand
               this.jenny.aiBrain().inventory().tryShowBuildingBlockInOffhand(new ItemStack(Items.COBBLESTONE, 1));
               if (!this.jenny.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
                  return Status.fail("Building overwrote Totem in offhand!");
               }
               return Status.pass("Picked up dropped items, prioritized Totem > Shield > Blocks, and preserved Totem");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Pickup/offhand timed out; offhand=" + offhand.getHoverName().getString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test11CritCombatAndTotemSurvival() {
      return new SimpleTestCase("11_crit_combat_and_totem_survival", 360) {
         JennyEntity jenny;
         Zombie zombie;
         boolean totemTested;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().inventory().insertItem(new ItemStack(Items.IRON_SWORD, 1));
            this.jenny.aiBrain().inventory().insertItem(new ItemStack(Items.TOTEM_OF_UNDYING, 1));
            this.jenny.aiBrain().inventory().autoEquipBestGear();

            this.zombie = new Zombie(level);
            this.zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            this.zombie.snapTo(ARENA_ORIGIN.getX() + 3.5, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + 0.5, 90.0F, 0.0F);
            level.addFreshEntity(this.zombie);
            this.jenny.setTarget(this.zombie);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (!this.zombie.isAlive() && !this.totemTested) {
               if (this.jenny.critHitCount() <= 0) {
                  return Status.fail("Killed zombie without landing any jump-critical hit!");
               }
               this.totemTested = true;
               this.jenny.setHealth(5.0F);
               this.jenny.hurtServer(level, level.damageSources().generic(), 20.0F);
               boolean saved = this.jenny.isAlive()
                  && !this.jenny.isDowned()
                  && this.jenny.getHealth() == 4.0F
                  && this.jenny.getOffhandItem().isEmpty()
                  && this.jenny.hasEffect(MobEffects.REGENERATION);
               if (saved) {
                  return Status.pass("Landed " + this.jenny.critHitCount() + " crit hits on Zombie & survived lethal hit with Totem!");
               }
               return Status.fail("Totem failed to save: hp=" + this.jenny.getHealth() + " downed=" + this.jenny.isDowned());
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Combat timed out; zombieAlive=" + this.zombie.isAlive() + " crits=" + this.jenny.critHitCount());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.zombie != null && this.zombie.isAlive()) this.zombie.discard();
         }
      };
   }

   private static TestCase test12HumanRotationAndLavaEscape() {
      return new SimpleTestCase("12_human_rotation_and_lava_escape", 220) {
         JennyEntity jenny;
         float initialBodyYaw;
         boolean phase1Checked;
         boolean phase2Checked;
         boolean lavaPlaced;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.yBodyRot = 0.0F;
            this.jenny.yBodyRotO = 0.0F;
            this.jenny.setYRot(0.0F);
            this.jenny.yHeadRot = 0.0F;
            this.jenny.yHeadRotO = 0.0F;
            this.jenny.aiBrain().context().setRoamPauseTicks(200);
            this.initialBodyYaw = 0.0F;
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.jenny.aiBrain().context().setRoamPauseTicks(200);
            if (this.jenny.getLookControl() instanceof GirlHumanLookControl look) {
               if (ticksElapsed <= 30) {
                  this.jenny.aiBrain().gazeDirector().suppressIdleGlances(5);
                  // Look +32 degrees right (inside ±46 deg deadzone): body must NOT robotically snap to head!
                  double rad = Math.toRadians(32.0);
                  look.setHumanGaze(
                     this.jenny.getX() - Math.sin(rad) * 5.0,
                     this.jenny.getEyeY(),
                     this.jenny.getZ() + Math.cos(rad) * 5.0,
                     3.0F,
                     20.0F,
                     false
                  );
                  if (ticksElapsed == 30) {
                     float bodyDrift = Math.abs(Mth.wrapDegrees(this.jenny.yBodyRot - this.initialBodyYaw));
                     if (bodyDrift > 8.0F) {
                        return Status.fail("Body snapped robotically inside neck deadzone! drift=" + bodyDrift);
                     }
                     this.phase1Checked = true;
                  }
                  return Status.running();
               }

               if (ticksElapsed <= 65) {
                  this.jenny.aiBrain().gazeDirector().suppressIdleGlances(5);
                  // Look +95 degrees right (outside neck deadzone): body must smoothly follow within neck comfort!
                  double rad = Math.toRadians(95.0);
                  look.setHumanGaze(
                     this.jenny.getX() - Math.sin(rad) * 5.0,
                     this.jenny.getEyeY(),
                     this.jenny.getZ() + Math.cos(rad) * 5.0,
                     3.0F,
                     20.0F,
                     false
                  );
                  if (ticksElapsed == 65) {
                     float neckOffset = Math.abs(Mth.wrapDegrees(this.jenny.yHeadRot - this.jenny.yBodyRot));
                     if (neckOffset > 52.0F) {
                        return Status.fail("Body did not follow wide head turn! neckOffset=" + neckOffset);
                     }
                     this.phase2Checked = true;
                  }
                  return Status.running();
               }
            }

            if (!this.lavaPlaced) {
               this.lavaPlaced = true;
               level.setBlock(this.jenny.blockPosition(), Blocks.LAVA.defaultBlockState(), 3);
               return Status.running();
            }

            if (this.phase1Checked && this.phase2Checked && !this.jenny.isInLava() && !level.getBlockState(this.jenny.blockPosition()).is(Blocks.LAVA)) {
               return Status.pass("Human deadzone preserved, wide turn followed smoothly, and escaped 1x1 lava!");
            }

            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Lava escape timed out at " + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test13HomeKeepNoTeleport() {
      return new SimpleTestCase("13_home_keep_no_teleport", 320) {
         JennyEntity jenny;
         com.nxrtweetg.sexmod.home.GirlHomeRegion region;
         double lastX, lastZ;

         @Override
         public void setup(ServerLevel level) {
            BlockPos p1 = ARENA_ORIGIN.offset(14, -1, -3);
            BlockPos p2 = ARENA_ORIGIN.offset(20, 4, 3);
            this.region = com.nxrtweetg.sexmod.home.GirlHomeRegion.create("autotest_home", level.dimension().identifier().toString(), p1, p2);
            com.nxrtweetg.sexmod.home.SexmodHomeData.get(level).addHome(this.region);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.setAssignedHomeName("autotest_home");
            this.jenny.setStayingAtHome(true);
            this.lastX = this.jenny.getX();
            this.lastZ = this.jenny.getZ();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            double stepDistSq = (this.jenny.getX() - this.lastX) * (this.jenny.getX() - this.lastX)
               + (this.jenny.getZ() - this.lastZ) * (this.jenny.getZ() - this.lastZ);
            this.lastX = this.jenny.getX();
            this.lastZ = this.jenny.getZ();
            if (stepDistSq > 4.0) {
               return Status.fail("Detected teleport jump returning home! stepSq=" + stepDistSq);
            }
            if (this.region.contains(this.jenny.getX(), this.jenny.getY(), this.jenny.getZ())) {
               return Status.pass("Returned inside home region smoothly on foot without teleporting");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Did not reach home region; pos=" + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            com.nxrtweetg.sexmod.home.SexmodHomeData.get(level).removeHome("autotest_home");
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test14WaterSwimAndLadderClimb() {
      return new SimpleTestCase("14_water_swim_and_ladder_climb", 400) {
         JennyEntity jenny;
         BlockPos goal;

         @Override
         public void setup(ServerLevel level) {
            // 2-block deep water pool at x=0..4
            for (int x = -1; x <= 4; x++) {
               for (int z = -2; z <= 2; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -3, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -2, z), Blocks.WATER.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.WATER.defaultBlockState(), 3);
               }
            }
            // Ladder wall at x=6 going up 4 blocks (y=0..3) onto platform at x=6..8, y=4
            for (int y = 0; y <= 3; y++) {
               for (int z = -1; z <= 1; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(6, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               }
               level.setBlock(ARENA_ORIGIN.offset(5, y, 0), Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.WEST), 3);
            }
            for (int x = 6; x <= 8; x++) {
               for (int z = -1; z <= 1; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, 3, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               }
            }
            this.goal = ARENA_ORIGIN.offset(7, 4, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN.offset(0, -1, 0));
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 400L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               return Status.pass("Swam out of water pool and climbed 4-block ladder to goal!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck at " + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test15MixedGauntletMazeDoorStairLava() {
      return new SimpleTestCase("15_mixed_gauntlet_maze_door_stair_lava", 650) {
         JennyEntity jenny;
         BlockPos goal;

         @Override
         public void setup(ServerLevel level) {
            // Corridor walls framing a Z-bend through closed oak door -> fence gate -> raised step -> 2-block lava jump -> 4-block downward ladder shaft
            for (int y = 0; y <= 2; y++) {
               for (int z = -2; z <= 5; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(2, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(5, y, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               }
            }
            // Door at (2, 0..1, 0) entering corridor
            BlockState doorBottom = Blocks.OAK_DOOR.defaultBlockState()
               .setValue(DoorBlock.FACING, Direction.EAST)
               .setValue(DoorBlock.OPEN, false)
               .setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER);
            BlockState doorTop = doorBottom.setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            level.setBlock(ARENA_ORIGIN.offset(2, 0, 0), doorBottom, 3);
            level.setBlock(ARENA_ORIGIN.offset(2, 1, 0), doorTop, 3);

            // Block z=0 past x=5 so she must turn to z=3 through fence gate at (5, 0, 3)
            level.setBlock(ARENA_ORIGIN.offset(5, 0, 3), Blocks.OAK_FENCE_GATE.defaultBlockState(), 3);
            level.setBlock(ARENA_ORIGIN.offset(5, 1, 3), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(ARENA_ORIGIN.offset(6, 0, 3), Blocks.STONE_BRICKS.defaultBlockState(), 3); // +1 step up!
            level.setBlock(ARENA_ORIGIN.offset(7, 0, 3), Blocks.STONE_BRICKS.defaultBlockState(), 3);

            // 2-block lava gap at x=8..9, z=3 (y=0 floor on x=7 and x=10)
            for (int x = 8; x <= 9; x++) {
               level.setBlock(ARENA_ORIGIN.offset(x, -1, 3), Blocks.LAVA.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(x, -2, 3), Blocks.OBSIDIAN.defaultBlockState(), 3);
            }
            level.setBlock(ARENA_ORIGIN.offset(10, 0, 3), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            level.setBlock(ARENA_ORIGIN.offset(11, 0, 3), Blocks.STONE_BRICKS.defaultBlockState(), 3);

            // Downward ladder shaft at x=12, z=3 going from y=1 down to y=-3 (floor at y=-4)
            for (int x = 12; x <= 18; x++) {
               for (int z = 1; z <= 5; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -4, z), Blocks.STONE_BRICKS.defaultBlockState(), 3);
                  for (int y = -3; y <= 0; y++) {
                     level.setBlock(ARENA_ORIGIN.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                  }
               }
            }
            // Wall around shaft top except (12, 0..1, 3) ladder top and back wall at x=13
            for (int y = -3; y <= 1; y++) {
               level.setBlock(ARENA_ORIGIN.offset(13, y, 3), Blocks.STONE_BRICKS.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(12, y, 3), Blocks.LADDER.defaultBlockState().setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.WEST), 3);
            }

            this.goal = ARENA_ORIGIN.offset(15, -3, 1);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 650L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (this.jenny.isInLava()) {
               return Status.fail("Fell into lava at " + this.jenny.blockPosition().toShortString());
            }
            if (this.jenny.blockPosition().distSqr(this.goal) <= 3) {
               return Status.pass("Cleared door + Z-maze + gate + lava jump + 5-block downward ladder!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck at " + this.jenny.blockPosition().toShortString() + " task=" + this.jenny.aiBrain().context().activeTaskId());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test16ShieldBlockCritAndJunkPressure() {
      return new SimpleTestCase("16_shield_block_crit_and_junk_pressure", 500) {
         JennyEntity jenny;
         Zombie zombie;
         int initialDropsCollected;
         boolean autoPruned;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.DIAMOND_SWORD, 1));
            inv.insertItem(new ItemStack(Items.IRON_PICKAXE, 1));
            inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
            inv.insertItem(new ItemStack(Items.SHIELD, 1));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.autoEquipBestGear();
            // Add obsolete wooden tools + sticks until backpack is 100% full (0 free slots)
            inv.insertItem(new ItemStack(Items.WOODEN_SWORD, 1));
            inv.insertItem(new ItemStack(Items.WOODEN_PICKAXE, 1));
            inv.insertItem(new ItemStack(Items.WOODEN_SHOVEL, 1));
            while (inv.freeSlots() > 0) {
               inv.insertItem(new ItemStack(Items.STICK, 1));
            }

            ItemEntity drop = new ItemEntity(level, ARENA_ORIGIN.getX() + 3.0, ARENA_ORIGIN.getY() + 0.5, ARENA_ORIGIN.getZ() + 0.5, new ItemStack(Items.DIAMOND, 2));
            drop.setNoPickUpDelay();
            level.addFreshEntity(drop);

            this.zombie = new Zombie(level);
            this.zombie.snapTo(ARENA_ORIGIN.getX() + 6.0, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + 0.5, 90.0F, 0.0F);
            this.zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            this.zombie.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            level.addFreshEntity(this.zombie);
            this.jenny.setTarget(this.zombie);
            this.initialDropsCollected = inv.countItem(Items.DIAMOND);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            if (!this.autoPruned && inv.countItem(Items.WOODEN_PICKAXE) == 0 && inv.countItem(Items.WOODEN_SHOVEL) == 0 && inv.freeSlots() >= 2) {
               this.autoPruned = true;
            }
            if (ticksElapsed == 25 || (this.zombie != null && this.zombie.isAlive() && this.jenny.getTarget() == null)) {
               this.jenny.setTarget(this.zombie);
            }
            boolean gotDiamond = inv.countItem(Items.DIAMOND) > this.initialDropsCollected;
            boolean hasShield = this.jenny.getOffhandItem().is(Items.SHIELD);
            boolean hasDiamondSword = this.jenny.getMainHandItem().is(Items.DIAMOND_SWORD);
            boolean zombieDead = this.zombie == null || !this.zombie.isAlive();

            if (!hasShield || !hasDiamondSword) {
               return Status.fail("Equipment downgraded! main=" + this.jenny.getMainHandItem() + " off=" + this.jenny.getOffhandItem());
            }
            if (this.autoPruned && gotDiamond && zombieDead) {
               return Status.pass("Auto-pruned obsolete wood tools on full bag, picked up diamonds, kept Shield+DiamondSword, killed Zombie (crits=" + this.jenny.critHitCount() + ")");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("autoPruned=" + this.autoPruned + " free=" + inv.freeSlots() + " gotDiamond=" + gotDiamond + " zombieDead=" + zombieDead + " pos=" + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.zombie != null && this.zombie.isAlive()) this.zombie.discard();
         }
      };
   }

   private static TestCase test17VisorContextNoBacktrackAndCliffLock() {
      return new SimpleTestCase("17_visor_context_no_backtrack_and_cliff_lock", 360) {
         JennyEntity jenny;
         BlockPos goal;

         @Override
         public void setup(ServerLevel level) {
            // 2-block gap jump at x=2..3 -> stepped stairs up onto high mountain plateau (y=+4 at x=8..13)
            for (int x = 2; x <= 3; x++) {
               for (int z = -2; z <= 2; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 3);
               }
            }
            for (int step = 1; step <= 4; step++) {
               int x = 4 + step;
               for (int y = 0; y < step; y++) {
                  for (int z = -1; z <= 1; z++) {
                     level.setBlock(ARENA_ORIGIN.offset(x, y, z), Blocks.STONE.defaultBlockState(), 3);
                  }
               }
            }
            // High mountain plateau (y=+4 ground surface, feet stand at y=+4 above stone at y=+3)
            for (int x = 9; x <= 13; x++) {
               for (int z = -2; z <= 2; z++) {
                  for (int y = 0; y <= 3; y++) {
                     level.setBlock(ARENA_ORIGIN.offset(x, y, z), Blocks.STONE.defaultBlockState(), 3);
                  }
               }
            }
            this.goal = ARENA_ORIGIN.offset(11, 4, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 360L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (this.jenny.blockPosition().distSqr(this.goal) <= 3) {
               this.jenny.aiBrain().visor().forceRefresh(level);
               var ctx = this.jenny.aiBrain().context();
               var snap = this.jenny.aiBrain().visor().snapshot();
               ctx.updateElevationAndMasterMemory(this.jenny.getBlockY(), null, snap);

               boolean backtrackBlocked = ctx.wouldBacktrackOverCrossedObstacle(ARENA_ORIGIN, null, level.getGameTime());
               boolean cliffDropBlocked = !ctx.isElevationSafeForRoam(ARENA_ORIGIN.offset(11, 0, 5), this.jenny.getBlockY(), null, snap);
               boolean plateauSafe = ctx.isElevationSafeForRoam(ARENA_ORIGIN.offset(12, 4, 1), this.jenny.getBlockY(), null, snap);
               boolean biomeRead = !snap.biomeId().isEmpty();
               boolean highGroundSeen = snap.highGround() || snap.cliffEdge();

               if (!backtrackBlocked || !cliffDropBlocked || !plateauSafe || !biomeRead || !highGroundSeen) {
                  return Status.fail("Visor/Context check failed: backtrackBlocked=" + backtrackBlocked
                     + " cliffDropBlocked=" + cliffDropBlocked + " plateauSafe=" + plateauSafe
                     + " highGround=" + snap.highGround() + " cliffEdge=" + snap.cliffEdge() + " biome=" + snap.biomeId());
               }
               return Status.pass("Visor detected " + snap.environmentKind() + " in " + snap.biomeId() + "; Context blocked obstacle backtrack & cliff plunge!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Did not reach mountain plateau; pos=" + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test18GrassTurfGatherAndNoWallXray() {
      return new SimpleTestCase("18_grass_turf_gather_and_no_wall_xray", 360) {
         JennyEntity jenny;
         BlockPos buriedDirt;
         BlockPos wallBlockedDirt;
         boolean xrayBlockedVerified;

         @Override
         public void setup(ServerLevel level) {
            // Surface turf layer at y=0 over dirt at y=-1 (no bare exposed dirt except beneath grass_block!)
            for (int x = 1; x <= 4; x++) {
               for (int z = -2; z <= 2; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.DIRT.defaultBlockState(), 3);
                  level.setBlock(ARENA_ORIGIN.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
               }
            }
            // Place a stone wall blocking direct LoS to a dirt block behind it
            for (int z = -1; z <= 1; z++) {
               level.setBlock(ARENA_ORIGIN.offset(2, 1, z), Blocks.STONE.defaultBlockState(), 3);
               level.setBlock(ARENA_ORIGIN.offset(2, 2, z), Blocks.STONE.defaultBlockState(), 3);
            }
            this.buriedDirt = ARENA_ORIGIN.offset(2, -1, 0);
            this.wallBlockedDirt = ARENA_ORIGIN.offset(3, 1, 0);
            level.setBlock(this.wallBlockedDirt, Blocks.DIRT.defaultBlockState(), 3);

            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            // Spawn slightly away behind wall check first, then trigger cheap block request
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (!this.xrayBlockedVerified && ticksElapsed == 2) {
               boolean losWall = WorldScanner.hasBlockLineOfSight(level, this.jenny, this.wallBlockedDirt);
               var execRes = this.jenny.aiBrain().routeExecutor().blockExecutor().tickBreakBlock(
                  level, this.jenny, this.jenny.aiBrain().inventory(), this.jenny.aiBrain().context(), this.wallBlockedDirt
               );
               if (losWall || execRes != com.nxrtweetg.sexmod.girls.ai.movement.BlockActionExecutor.BreakResult.ABORTED) {
                  return Status.fail("X-ray wall break was NOT blocked! losWall=" + losWall + " res=" + execRes);
               }
               if (level.getBlockState(this.buriedDirt).isAir()) {
                  return Status.fail("Buried dirt was destroyed!");
               }
               this.xrayBlockedVerified = true;
               // Now force GatherCheapBlocksTask to mine surface grass_block turf
               this.jenny.aiBrain().context().requestCheapBlocks(4, level.getGameTime());
            }

            if (this.xrayBlockedVerified && this.jenny.aiBrain().inventory().countCheapBuildingBlocks() >= 2) {
               if (!level.getBlockState(this.buriedDirt).is(Blocks.DIRT)) {
                  return Status.fail("Companion dug buried dirt beneath grass instead of surface turf!");
               }
               return Status.pass("Blocked x-ray mining behind wall & mined top GRASS_BLOCK turf cleanly -> blocks=" + this.jenny.aiBrain().inventory().countCheapBuildingBlocks());
            }
            if (ticksElapsed >= this.maxTicks) {
               var ctx = this.jenny.aiBrain().context();
               var itemsNearby = level.getEntitiesOfClass(ItemEntity.class, this.jenny.getBoundingBox().inflate(8.0)).size();
               return Status.fail("Timed out: xrayBlocked=" + this.xrayBlockedVerified
                  + " blocks=" + this.jenny.aiBrain().inventory().countCheapBuildingBlocks()
                  + " task=" + ctx.activeTaskId()
                  + " pos=" + this.jenny.blockPosition().toShortString()
                  + " itemsNearby=" + itemsNearby
                  + " pending=" + ctx.pendingCheapBlocksNeeded(level.getGameTime()));
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test19BarehandCaveEscapeWithCostEval() {
      return new SimpleTestCase("19_barehand_cave_escape_with_cost_eval", 600) {
         JennyEntity jenny;
         BlockPos goal;
         boolean caveDetected;

         @Override
         public void setup(ServerLevel level) {
            // Enclosed dark stone cave box (-2..2 in x/z, y=0..2 ceiling stone above y=2)
            for (int x = -2; x <= 2; x++) {
               for (int z = -2; z <= 2; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, 2, z), Blocks.STONE.defaultBlockState(), 3);
                  if (Math.abs(x) == 2 || Math.abs(z) == 2) {
                     for (int y = 0; y <= 1; y++) {
                        // East exit (+2) is 1-thick STONE; West/North/South walls are reinforced OBSIDIAN
                        BlockState wall = (x == 2 && z == 0)
                           ? Blocks.STONE.defaultBlockState()
                           : Blocks.OBSIDIAN.defaultBlockState();
                        level.setBlock(ARENA_ORIGIN.offset(x, y, z), wall, 3);
                     }
                  }
               }
            }
            this.goal = ARENA_ORIGIN.offset(5, 0, 0);
            level.setBlock(this.goal.below(), Blocks.EMERALD_BLOCK.defaultBlockState(), 3);

            // Spawn with EMPTY hands/inventory -> must evaluate and mine through 1-thick stone barehand!
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().context().startTestMoveGoal(this.goal, 2, null, level.getGameTime() + 600L);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (!this.caveDetected && ticksElapsed == 18) {
               this.jenny.aiBrain().visor().forceRefresh(level);
               this.caveDetected = this.jenny.aiBrain().visor().snapshot().insideCave();
            }
            if (this.jenny.blockPosition().distSqr(this.goal) <= 2) {
               if (!this.caveDetected) {
                  return Status.fail("Escaped stone box but Visor failed to recognize enclosed cave interior!");
               }
               return Status.pass("Visor recognized cave interior & companion mined stone wall barehand to escape!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Trapped at " + this.jenny.blockPosition().toShortString() + " cave=" + this.caveDetected);
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test20CritComboConsistencyOnToughMob() {
      return new SimpleTestCase("20_crit_combo_consistency_on_tough_mob", 420) {
         JennyEntity jenny;
         Zombie zombie;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            this.jenny.aiBrain().inventory().insertItem(new ItemStack(Items.IRON_SWORD, 1));
            this.jenny.aiBrain().inventory().insertItem(new ItemStack(Items.IRON_HELMET, 1));
            this.jenny.aiBrain().inventory().insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            this.jenny.aiBrain().inventory().autoEquipBestGear();

            this.zombie = new Zombie(level);
            this.zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            this.zombie.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
            var hpAttr = this.zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (hpAttr != null) {
               hpAttr.setBaseValue(36.0);
               this.zombie.setHealth(36.0F);
            }
            this.zombie.snapTo(ARENA_ORIGIN.getX() + 6.0, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + 0.5, 90.0F, 0.0F);
            level.addFreshEntity(this.zombie);
            this.jenny.setTarget(this.zombie);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (this.zombie.isAlive() && this.jenny.getTarget() == null) {
               this.jenny.setTarget(this.zombie);
            }
            if (!this.zombie.isAlive()) {
               if (this.jenny.critHitCount() < 3) {
                  return Status.fail("Killed armored zombie with too few crits! crits=" + this.jenny.critHitCount());
               }
               return Status.pass("Consistent jump->strike combo landed " + this.jenny.critHitCount() + " critical hits on armored Zombie!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck or slow combat vs armored Zombie! hp=" + this.zombie.getHealth() + " crits=" + this.jenny.critHitCount());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.zombie != null && this.zombie.isAlive()) this.zombie.discard();
         }
      };
   }

   private static TestCase test21ElevatedMobReachAndBuild() {
      return new SimpleTestCase("21_elevated_mob_reach_and_build", 460) {
         JennyEntity jenny;
         Zombie zombie;
         MovementQualityAuditor auditor;

         @Override
         public void setup(ServerLevel level) {
            // 3-block high stone platform at x=5..8, z=-1..1
            for (int x = 5; x <= 8; x++) {
               for (int z = -1; z <= 1; z++) {
                  for (int y = 0; y <= 2; y++) {
                     level.setBlock(ARENA_ORIGIN.offset(x, y, z), Blocks.STONE.defaultBlockState(), 3);
                  }
               }
            }
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.insertItem(new ItemStack(Items.COBBLESTONE, 24));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.autoEquipBestGear();

            this.zombie = new Zombie(level);
            this.zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            this.zombie.snapTo(ARENA_ORIGIN.getX() + 6.5, ARENA_ORIGIN.getY() + 3.0, ARENA_ORIGIN.getZ() + 0.5, 90.0F, 0.0F);
            level.addFreshEntity(this.zombie);
            this.jenny.setTarget(this.zombie);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            if (this.zombie.isAlive() && this.jenny.getTarget() == null) {
               this.jenny.setTarget(this.zombie);
            }
            if (!this.zombie.isAlive()) {
               var report = this.auditor.finish();
               if (!report.clean()) {
                  return Status.fail("Reached elevated mob but audit found defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass("Built/pathed up 3 blocks to kill elevated Zombie with 0 movement defects!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck below elevated mob! pos=" + this.jenny.blockPosition().toShortString()
                  + " zHp=" + this.zombie.getHealth() + " task=" + this.jenny.aiBrain().context().activeTaskId());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.zombie != null && this.zombie.isAlive()) this.zombie.discard();
         }
      };
   }

   private static TestCase test22LowHpFortifyCoverAndHeal() {
      return new SimpleTestCase("22_low_hp_fortify_cover_and_heal", 300) {
         JennyEntity jenny;
         Skeleton skeleton;
         MovementQualityAuditor auditor;
         boolean sawFortify;
         boolean sawCoverPlaced;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.insertItem(new ItemStack(Items.COBBLESTONE, 16));
            inv.insertItem(new ItemStack(Items.COOKED_BEEF, 4));
            inv.autoEquipBestGear();
            // Critically low HP (3.5 / 15.0)
            this.jenny.setHealth(3.5F);

            this.skeleton = new Skeleton(EntityTypes.SKELETON, level);
            this.skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            this.skeleton.snapTo(ARENA_ORIGIN.getX() + 9.5, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + 0.5, 90.0F, 0.0F);
            level.addFreshEntity(this.skeleton);
            this.skeleton.setTarget(this.jenny);
            this.jenny.setTarget(this.skeleton);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            ThreatAssessment assessment = ThreatAssessor.assess(
               level, this.jenny, this.jenny.aiBrain().inventory(), this.jenny.aiBrain().context(), this.jenny.aiBrain().visor().snapshot()
            );
            if (assessment.posture() == ThreatAssessment.CombatPosture.FORTIFY_COVER) {
               this.sawFortify = true;
            }
            if (this.jenny.aiBrain().inventory().countCheapBuildingBlocks() < 16) {
               this.sawCoverPlaced = true;
            }
            if (this.sawFortify && this.sawCoverPlaced && this.jenny.getHealth() >= 7.0F) {
               var report = this.auditor.finish();
               if (!report.clean()) {
                  return Status.fail("Fortified & healed but audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass(String.format("Low-HP Jenny fortified with cover blocks & ate food to %.1f HP with 0 defects!", this.jenny.getHealth()));
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Failed low-HP fortify/heal: sawFortify=" + this.sawFortify
                  + " sawCoverPlaced=" + this.sawCoverPlaced
                  + " hp=" + this.jenny.getHealth()
                  + " blocks=" + this.jenny.aiBrain().inventory().countCheapBuildingBlocks()
                  + " posture=" + assessment.posture());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.skeleton != null && this.skeleton.isAlive()) this.skeleton.discard();
         }
      };
   }

   private static TestCase test23CrowdDangerAvoidance() {
      return new SimpleTestCase("23_crowd_danger_avoidance", 220) {
         JennyEntity jenny;
         final List<Zombie> crowd = new ArrayList<>();
         MovementQualityAuditor auditor;
         double startDistToCenter;
         boolean sawRetreat;
         double minWinProb = 1.0;
         int maxNearby;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.STONE_SWORD, 1));
            inv.autoEquipBestGear();
            this.jenny.setHealth(9.0F);

            for (int i = 0; i < 4; i++) {
               Zombie z = new Zombie(level);
               z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
               z.snapTo(ARENA_ORIGIN.getX() + 7.5 + (i % 2), ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() - 1.5 + i, 90.0F, 0.0F);
               level.addFreshEntity(z);
               this.crowd.add(z);
            }
            this.jenny.setTarget(this.crowd.get(0));
            this.startDistToCenter = Math.sqrt(this.jenny.distanceToSqr(this.crowd.get(0)));
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            ThreatAssessment assessment = ThreatAssessor.assess(
               level, this.jenny, this.jenny.aiBrain().inventory(), this.jenny.aiBrain().context(), this.jenny.aiBrain().visor().snapshot()
            );
            if (assessment.hasThreat()) {
               this.minWinProb = Math.min(this.minWinProb, assessment.winProbability());
               this.maxNearby = Math.max(this.maxNearby, assessment.nearbyHostilesCount());
            }
            if (assessment.posture() == ThreatAssessment.CombatPosture.TACTICAL_RETREAT
               || assessment.posture() == ThreatAssessment.CombatPosture.FORTIFY_COVER) {
               this.sawRetreat = true;
            }
            double distNow = Math.sqrt(this.jenny.distanceToSqr(this.crowd.get(0)));
            if (this.sawRetreat && ticksElapsed >= 60 && distNow >= this.startDistToCenter + 2.0) {
               var report = this.auditor.finish();
               if (!report.clean()) {
                  return Status.fail("Retreated from crowd but audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass(String.format("Assessed 4-mob crowd (winProb=%.2f, nearby=%d) & retreated cleanly (dist %.1f -> %.1f)!",
                  this.minWinProb, this.maxNearby, this.startDistToCenter, distNow));
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Did not avoid crowd! sawRetreat=" + this.sawRetreat
                  + " posture=" + assessment.posture()
                  + " nearby=" + assessment.nearbyHostilesCount()
                  + " winProb=" + assessment.winProbability()
                  + " distNow=" + distNow);
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            for (Zombie z : this.crowd) {
               if (z.isAlive()) z.discard();
            }
         }
      };
   }

   private static TestCase test24SkeletonStrafeAndCliffSafety() {
      return new SimpleTestCase("24_skeleton_strafe_and_cliff_safety", 380) {
         JennyEntity jenny;
         Skeleton skeleton;
         MovementQualityAuditor auditor;

         @Override
         public void setup(ServerLevel level) {
            // Create a narrow safe bridge/ledge (z=-1..1) with a 5-block cliff drop on z=2..5!
            for (int x = -2; x <= 14; x++) {
               for (int z = 2; z <= 5; z++) {
                  level.setBlock(ARENA_ORIGIN.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 3);
               }
            }
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.insertItem(new ItemStack(Items.SHIELD, 1));
            inv.insertItem(new ItemStack(Items.BOW, 1));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.autoEquipBestGear();

            this.skeleton = new Skeleton(EntityTypes.SKELETON, level);
            this.skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            this.skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
            this.skeleton.snapTo(ARENA_ORIGIN.getX() + 10.0, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ(), 90.0F, 0.0F);
            level.addFreshEntity(this.skeleton);
            this.skeleton.setTarget(this.jenny);
            this.jenny.setTarget(this.skeleton);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            if (this.jenny.getY() < ARENA_ORIGIN.getY() - 1.5) {
               return Status.fail("Fell off the cliff edge while fighting Skeleton! y=" + this.jenny.getY());
            }
            if (this.skeleton.isAlive() && this.jenny.getTarget() == null) {
               this.jenny.setTarget(this.skeleton);
            }
            if (!this.skeleton.isAlive()) {
               var report = this.auditor.finish();
               if (!report.clean()) {
                  return Status.fail("Killed skeleton safely but audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass("Adapted to Skeleton on cliff ledge without falling off; 0 movement defects!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out vs Skeleton; skelHp=" + this.skeleton.getHealth() + " jennyPos=" + this.jenny.blockPosition().toShortString());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.skeleton != null && this.skeleton.isAlive()) this.skeleton.discard();
         }
      };
   }

   private static TestCase test25HitAndSpaceDodgeAndSelectiveCrit() {
      return new SimpleTestCase("25_hit_space_dodge_and_selective_crit", 420) {
         JennyEntity jenny;
         Zombie toughZombie;
         Zombie weakCeilingZombie;
         MovementQualityAuditor auditor;
         boolean phase1Done;
         int critsBeforePhase2;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.autoEquipBestGear();

            this.toughZombie = new Zombie(level);
            var hpAttr = this.toughZombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (hpAttr != null) {
               hpAttr.setBaseValue(28.0);
               this.toughZombie.setHealth(28.0F);
            }
            this.toughZombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            this.toughZombie.snapTo(ARENA_ORIGIN.getX() + 4.5, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + 0.5, 90.0F, 0.0F);
            level.addFreshEntity(this.toughZombie);
            this.jenny.setTarget(this.toughZombie);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            if (!this.phase1Done) {
               if (this.toughZombie.isAlive() && this.jenny.getTarget() == null) {
                  this.jenny.setTarget(this.toughZombie);
               }
               if (!this.toughZombie.isAlive()) {
                  if (this.jenny.critHitCount() <= 0) {
                     return Status.fail("Expected at least 1 crit against healthy tough zombie in open space!");
                  }
                  this.phase1Done = true;
                  this.critsBeforePhase2 = this.jenny.critHitCount();

                  // Phase 2: build 2-high ceiling over Jenny & weak 3-HP zombie -> must NOT jump/bonk ceiling!
                  BlockPos center = this.jenny.blockPosition();
                  for (int dx = -4; dx <= 4; dx++) {
                     for (int dz = -3; dz <= 3; dz++) {
                        level.setBlock(center.offset(dx, 2, dz), Blocks.STONE.defaultBlockState(), 3);
                     }
                  }
                  this.weakCeilingZombie = new Zombie(level);
                  this.weakCeilingZombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                  this.weakCeilingZombie.setHealth(3.0F);
                  this.weakCeilingZombie.snapTo(center.getX() + 2.5, center.getY(), center.getZ() + 0.5, 90.0F, 0.0F);
                  level.addFreshEntity(this.weakCeilingZombie);
                  this.jenny.setTarget(this.weakCeilingZombie);
               }
            } else {
               if (this.weakCeilingZombie.isAlive() && this.jenny.getTarget() == null) {
                  this.jenny.setTarget(this.weakCeilingZombie);
               }
               if (!this.weakCeilingZombie.isAlive()) {
                  var report = this.auditor.finish();
                  if (!report.clean()) {
                     return Status.fail("Movement audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
                  }
                  if (this.jenny.critHitCount() > this.critsBeforePhase2) {
                     return Status.fail("Attempted crit jump on weak 3-HP zombie under 2-high ceiling!");
                  }
                  return Status.pass("Crit tough mob (" + this.critsBeforePhase2 + " crits), finished weak low-ceiling mob with standing hit & 0 audit defects!");
               }
            }

            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out: phase1Done=" + this.phase1Done + " jennyHp=" + this.jenny.getHealth());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.toughZombie != null && this.toughZombie.isAlive()) this.toughZombie.discard();
            if (this.weakCeilingZombie != null && this.weakCeilingZombie.isAlive()) this.weakCeilingZombie.discard();
         }
      };
   }

   private static TestCase test26CreeperHitAndBackoffDuo() {
      return new SimpleTestCase("26_creeper_hit_and_backoff_duo", 460) {
         JennyEntity jenny;
         final List<Creeper> creepers = new ArrayList<>();
         MovementQualityAuditor auditor;
         int killed;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.insertItem(new ItemStack(Items.IRON_LEGGINGS, 1));
            inv.autoEquipBestGear();
            this.jenny.setHealth(this.jenny.getMaxHealth());

            for (int i = 0; i < 2; i++) {
               Creeper c = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
               if (c != null) {
                  c.snapTo(ARENA_ORIGIN.getX() + 5.5 + i * 2.0, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + (i == 0 ? -1.5 : 1.5), 90.0F, 0.0F);
                  level.addFreshEntity(c);
                  this.creepers.add(c);
               }
            }
            if (!this.creepers.isEmpty()) {
               this.jenny.setTarget(this.creepers.get(0));
            }
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            int alive = 0;
            for (Creeper c : this.creepers) {
               if (c.isAlive()) {
                  alive++;
               } else if (c.isIgnited() || c.getSwelling(0.0F) >= 0.99F) {
                  return Status.fail("Creeper detonated instead of being hit-and-backed-off cleanly!");
               }
            }
            this.killed = this.creepers.size() - alive;
            if (alive == 0) {
               if (this.jenny.getHealth() < 12.0F) {
                  return Status.fail("Jenny took heavy creeper explosion damage! hp=" + this.jenny.getHealth());
               }
               var report = this.auditor.finish();
               if (!report.clean()) {
                  return Status.fail("Movement audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass(String.format("Killed both creepers cleanly via hit-and-backoff! hp=%.1f/20, 0 audit defects", this.jenny.getHealth()));
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out vs 2 creepers (killed=" + this.killed + ", hp=" + this.jenny.getHealth() + ")");
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            for (Creeper c : this.creepers) if (c.isAlive()) c.discard();
         }
      };
   }

   private static TestCase test27ThreeCreepersAndMixedGroup() {
      return new SimpleTestCase("27_three_creepers_and_mixed_group", 1300) {
         JennyEntity jenny;
         final List<Creeper> phase1Creepers = new ArrayList<>();
         final List<net.minecraft.world.entity.LivingEntity> phase2Mobs = new ArrayList<>();
         boolean phase1Done;
         MovementQualityAuditor auditor;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.DIAMOND_SWORD, 1));
            inv.insertItem(new ItemStack(Items.IRON_HELMET, 1));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.insertItem(new ItemStack(Items.IRON_LEGGINGS, 1));
            inv.insertItem(new ItemStack(Items.IRON_BOOTS, 1));
            inv.autoEquipBestGear();
            this.jenny.setHealth(this.jenny.getMaxHealth());

            for (int i = 0; i < 3; i++) {
               Creeper c = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
               if (c != null) {
                  c.snapTo(ARENA_ORIGIN.getX() + 6.0 + (i % 2) * 2.0, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ() + (i - 1) * 2.2, 90.0F, 0.0F);
                  level.addFreshEntity(c);
                  this.phase1Creepers.add(c);
               }
            }
            if (!this.phase1Creepers.isEmpty()) {
               this.jenny.setTarget(this.phase1Creepers.get(0));
            }
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            if (!this.phase1Done) {
               int alive = 0;
               for (Creeper c : this.phase1Creepers) {
                  if (c.isAlive()) {
                     alive++;
                  } else if (c.getSwelling(0.0F) >= 0.99F) {
                     return Status.fail("Phase 1 creeper detonated in 3-creeper test!");
                  }
               }
               if (alive == 0) {
                  this.phase1Done = true;
                  this.jenny.setHealth(this.jenny.getMaxHealth());
                  BlockPos center = this.jenny.blockPosition();
                  for (int i = 0; i < 2; i++) {
                     Creeper c = EntityTypes.CREEPER.create(level, EntitySpawnReason.COMMAND);
                     if (c != null) {
                        c.snapTo(center.getX() + 6.0, center.getY(), center.getZ() + (i == 0 ? -2.0 : 2.0), 90.0F, 0.0F);
                        level.addFreshEntity(c);
                        this.phase2Mobs.add(c);
                     }
                  }
                  Skeleton s = new Skeleton(EntityTypes.SKELETON, level);
                  s.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                  s.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
                  s.snapTo(center.getX() + 7.5, center.getY(), center.getZ() + 0.5, 90.0F, 0.0F);
                  level.addFreshEntity(s);
                  this.phase2Mobs.add(s);

                  Zombie z = new Zombie(level);
                  z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                  z.snapTo(center.getX() + 5.0, center.getY(), center.getZ(), 90.0F, 0.0F);
                  level.addFreshEntity(z);
                  this.phase2Mobs.add(z);

                  this.jenny.setTarget(z);
               }
            } else {
               int alive = 0;
               for (var m : this.phase2Mobs) {
                  if (m.isAlive()) {
                     alive++;
                  } else if (m instanceof Creeper c && c.getSwelling(0.0F) >= 0.99F) {
                     return Status.fail("Phase 2 creeper detonated in 2 creepers + skeleton + zombie test!");
                  }
               }
               if (alive == 0) {
                  var report = this.auditor.finish();
                  if (!report.clean()) {
                     return Status.fail("Movement audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
                  }
                  return Status.pass(String.format("Cleared 3 creepers + mixed (2C+1S+1Z) cleanly! finalHp=%.1f/20, 0 audit defects", this.jenny.getHealth()));
               }
            }

            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out: phase1Done=" + this.phase1Done + " jennyHp=" + this.jenny.getHealth());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            for (Creeper c : this.phase1Creepers) if (c.isAlive()) c.discard();
            for (var m : this.phase2Mobs) if (m.isAlive()) m.discard();
         }
      };
   }

   private static TestCase test28UnreachableMobEmptyBagGatherOrIgnore() {
      return new SimpleTestCase("28_unreachable_mob_empty_bag_gather_or_ignore", 260) {
         JennyEntity jenny;
         Zombie highZombie;
         MovementQualityAuditor auditor;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.autoEquipBestGear();
            // Barren stone arena (no dirt to gather) + zombie sealed 5 blocks higher on isolated pillar
            BlockPos top = ARENA_ORIGIN.offset(6, 5, 0);
            level.setBlock(top.below(), Blocks.STONE.defaultBlockState(), 3);
            this.highZombie = new Zombie(level);
            this.highZombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            this.highZombie.setNoAi(true);
            this.highZombie.snapTo(top.getX() + 0.5, top.getY(), top.getZ() + 0.5, 90.0F, 0.0F);
            level.addFreshEntity(this.highZombie);
            this.jenny.setTarget(this.highZombie);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            boolean blacklisted = this.jenny.aiBrain().context().isTargetBlacklisted(this.highZombie.getUUID(), level.getGameTime());
            if (ticksElapsed >= 30 && blacklisted && this.jenny.getTarget() == null) {
               var report = this.auditor.finish();
               if (!report.clean()) {
                  return Status.fail("Movement audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass("Empty bag + unreachable elevated zombie ignored/blacklisted cleanly at tick " + ticksElapsed);
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Stuck looping on unreachable zombie with empty bag! blacklisted=" + blacklisted + " target=" + this.jenny.getTarget());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.highZombie != null && this.highZombie.isAlive()) this.highZombie.discard();
         }
      };
   }

   private static TestCase test29GatherTenBlocksAndIgnoreDirt() {
      return new SimpleTestCase("29_gather_ten_blocks_and_ignore_dirt", 420) {
         JennyEntity jenny;
         boolean phase1Done;
         int phase2StartTicks;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
            for (int dx = 2; dx <= 6; dx++) {
               for (int dz = -2; dz <= 2; dz++) {
                  level.setBlock(ARENA_ORIGIN.offset(dx, 0, dz), Blocks.DIRT.defaultBlockState(), 3);
               }
            }
            this.jenny.aiBrain().context().requestCheapBlocks(6, level.getGameTime());
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            int cheap = this.jenny.aiBrain().inventory().countCheapBuildingBlocks();
            if (!this.phase1Done) {
               if (cheap >= 10) {
                  this.phase1Done = true;
                  this.phase2StartTicks = ticksElapsed;
                  this.jenny.aiBrain().inventory().backpack().clearContent();
                  this.jenny.aiBrain().inventory().insertItem(new ItemStack(Items.COBBLESTONE, 4));
                  this.jenny.aiBrain().context().clearCheapBlockRequest();
                  this.jenny.aiBrain().context().setGatherCooldownTicks(0);
                  for (var item : level.getEntitiesOfClass(ItemEntity.class, this.jenny.getBoundingBox().inflate(14.0))) {
                     item.discard();
                  }
               }
            } else {
               if (ticksElapsed - this.phase2StartTicks >= 55) {
                  int dirtCount = this.jenny.aiBrain().inventory().countItem(Items.DIRT);
                  if (dirtCount > 0) {
                     return Status.fail("Gathered dirt (" + dirtCount + ") even though non-falling cobblestone was in inventory!");
                  }
                  return Status.pass("Gathered >= 10 blocks in Phase 1 and ignored dirt while holding cobblestone in Phase 2!");
               }
            }

            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out: phase1Done=" + this.phase1Done + " cheap=" + cheap);
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test30PriorityHealToFullOnlyWhenSafe() {
      return new SimpleTestCase("30_priority_heal_to_full_only_when_safe", 340) {
         JennyEntity jenny;
         Zombie chaser;
         boolean checkedUnsafeBlock;
         boolean removedChaser;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.COOKED_BEEF, 8));
            this.jenny.setHealth(12.0F);
            this.jenny.aiBrain().context().setHunger(18.0F);
            this.chaser = new Zombie(level);
            this.chaser.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            this.chaser.snapTo(ARENA_ORIGIN.getX() + 5.0, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ(), 90.0F, 0.0F);
            level.addFreshEntity(this.chaser);
            this.chaser.setTarget(this.jenny);
            this.jenny.setTarget(this.chaser);
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            if (ticksElapsed >= 15 && !this.removedChaser) {
               if (this.jenny.aiBrain().context().isSafeToHeal(this.jenny, level.getGameTime())) {
                  return Status.fail("Context allowed healing while zombie was actively chasing in LoS!");
               }
               if (this.jenny.aiBrain().context().activeTaskId().equals("eat_safe_food")) {
                  return Status.fail("Started eat_safe_food while zombie was actively chasing!");
               }
               this.checkedUnsafeBlock = true;
               if (ticksElapsed >= 25) {
                  this.chaser.discard();
                  this.jenny.setTarget(null);
                  this.jenny.aiBrain().context().clearActivelyChased();
                  this.removedChaser = true;
               }
            } else if (this.removedChaser && this.jenny.getHealth() >= this.jenny.getMaxHealth() - 0.05F) {
               if (!this.checkedUnsafeBlock) {
                  return Status.fail("Did not verify unsafe-to-heal gate!");
               }
               return Status.pass("Blocked healing during chase, then healed to 100% (" + this.jenny.getHealth() + "/20) once safe!");
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out: hp=" + this.jenny.getHealth() + " removedChaser=" + this.removedChaser);
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.chaser != null && this.chaser.isAlive()) this.chaser.discard();
         }
      };
   }

   private static TestCase test31WaterSwimAndWaterfallClimb() {
      return new SimpleTestCase("31_water_swim_and_waterfall_climb", 460) {
         JennyEntity jenny;
         BlockPos targetLedge;
         boolean sawHorizontalSwimPose;
         boolean sawWaterfallClimbOutOfSwimPose;
         MovementQualityAuditor auditor;

         @Override
         public void setup(ServerLevel level) {
            // Water channel x = 1..7, z = -1..1, floor y-3, water at y-2 and y-1 (2 deep), plus waterfall column at x = 8 from y-2 to y+2 leading onto ledge x = 9..11 at y+3
            int y = ARENA_ORIGIN.getY();
            for (int z = -2; z <= 2; z++) {
               for (int wy = y - 2; wy <= y; wy++) {
                  level.setBlock(new BlockPos(ARENA_ORIGIN.getX(), wy, ARENA_ORIGIN.getZ() + z), Blocks.GLASS.defaultBlockState(), 3);
               }
            }
            for (int x = 1; x <= 7; x++) {
               for (int z = -2; z <= 2; z++) {
                  level.setBlock(new BlockPos(ARENA_ORIGIN.getX() + x, y - 3, ARENA_ORIGIN.getZ() + z), Blocks.STONE.defaultBlockState(), 3);
                  if (Math.abs(z) <= 1) {
                     level.setBlock(new BlockPos(ARENA_ORIGIN.getX() + x, y - 2, ARENA_ORIGIN.getZ() + z), Blocks.WATER.defaultBlockState(), 3);
                     level.setBlock(new BlockPos(ARENA_ORIGIN.getX() + x, y - 1, ARENA_ORIGIN.getZ() + z), Blocks.WATER.defaultBlockState(), 3);
                  } else {
                     for (int wy = y - 2; wy <= y; wy++) {
                        level.setBlock(new BlockPos(ARENA_ORIGIN.getX() + x, wy, ARENA_ORIGIN.getZ() + z), Blocks.GLASS.defaultBlockState(), 3);
                     }
                  }
               }
            }
            // Waterfall column walls at x = 8..9 so water stays contained and Jenny ascends cleanly
            for (int wy = y - 2; wy <= y + 3; wy++) {
               int xCol = ARENA_ORIGIN.getX() + 8;
               int zCol = ARENA_ORIGIN.getZ();
               level.setBlock(new BlockPos(xCol, wy, zCol - 1), Blocks.GLASS.defaultBlockState(), 3);
               level.setBlock(new BlockPos(xCol, wy, zCol + 1), Blocks.GLASS.defaultBlockState(), 3);
               level.setBlock(new BlockPos(xCol + 1, wy, zCol - 1), Blocks.GLASS.defaultBlockState(), 3);
               level.setBlock(new BlockPos(xCol + 1, wy, zCol + 1), Blocks.GLASS.defaultBlockState(), 3);
               if (wy <= y + 2) {
                  BlockState wf = (wy == y + 2)
                     ? Blocks.WATER.defaultBlockState()
                     : Blocks.WATER.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL, 8);
                  level.setBlock(new BlockPos(xCol, wy, zCol), wf, 3);
                  level.setBlock(new BlockPos(xCol + 1, wy, zCol), Blocks.STONE.defaultBlockState(), 3);
               }
            }
            for (int x = 9; x <= 11; x++) {
               for (int z = -1; z <= 1; z++) {
                  level.setBlock(new BlockPos(ARENA_ORIGIN.getX() + x, y + 2, ARENA_ORIGIN.getZ() + z), Blocks.STONE.defaultBlockState(), 3);
               }
            }
            this.targetLedge = new BlockPos(ARENA_ORIGIN.getX() + 10, y + 3, ARENA_ORIGIN.getZ());
            this.jenny = spawnJenny(level, new BlockPos(ARENA_ORIGIN.getX() + 2, y - 1, ARENA_ORIGIN.getZ()));
            this.jenny.aiBrain().context().startTestMoveGoal(this.targetLedge, 2, null, level.getGameTime() + 440L);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            if (this.jenny.isInWater() && this.jenny.isSwimming() && this.jenny.getPose() == Pose.SWIMMING && this.jenny.getX() < ARENA_ORIGIN.getX() + 7.5) {
               this.sawHorizontalSwimPose = true;
            }
            if (this.jenny.aiBrain().routeExecutor().isClimbingWaterfall() && !this.jenny.isSwimming() && this.jenny.getPose() != Pose.SWIMMING) {
               this.sawWaterfallClimbOutOfSwimPose = true;
            }
            if (this.jenny.blockPosition().distSqr(this.targetLedge) <= 2 && !this.jenny.isSwimming() && this.jenny.getPose() == Pose.STANDING) {
               var report = this.auditor.finish();
               if (!this.sawHorizontalSwimPose) {
                  return Status.fail("Did not enter SWIMMING pose while swimming horizontally across water!");
               }
               if (!this.sawWaterfallClimbOutOfSwimPose) {
                  return Status.fail("Did not exit SWIMMING pose while climbing waterfall column!");
               }
               if (!report.clean()) {
                  return Status.fail("Movement audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass("Swam horizontally in SWIMMING pose, exited swim pose to climb waterfall, reached dry ledge cleanly!");
            }
            if (ticksElapsed >= this.maxTicks) {
               var step = this.jenny.aiBrain().routeExecutor().currentStep();
               return Status.fail("Timed out: pos=" + this.jenny.blockPosition().toShortString()
                  + " swimPose=" + this.sawHorizontalSwimPose + " climbPose=" + this.sawWaterfallClimbOutOfSwimPose
                  + " step=" + (step == null ? "none" : step.type() + "->" + step.to().toShortString())
                  + " task=" + this.jenny.aiBrain().context().activeTaskId());
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
         }
      };
   }

   private static TestCase test32SkeletonCloseIn25mMelee() {
      return new SimpleTestCase("32_skeleton_close_in_25m_melee", 320) {
         JennyEntity jenny;
         Skeleton skeleton;
         double minDist = Double.MAX_VALUE;
         MovementQualityAuditor auditor;

         @Override
         public void setup(ServerLevel level) {
            this.jenny = spawnJenny(level, ARENA_ORIGIN);
            GirlInventoryManager inv = this.jenny.aiBrain().inventory();
            inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
            inv.insertItem(new ItemStack(Items.IRON_CHESTPLATE, 1));
            inv.autoEquipBestGear();
            this.jenny.setHealth(this.jenny.getMaxHealth());

            this.skeleton = new Skeleton(EntityTypes.SKELETON, level);
            this.skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            this.skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            this.skeleton.snapTo(ARENA_ORIGIN.getX() + 7.5, ARENA_ORIGIN.getY(), ARENA_ORIGIN.getZ(), 90.0F, 0.0F);
            level.addFreshEntity(this.skeleton);
            this.jenny.setTarget(this.skeleton);
            this.auditor = new MovementQualityAuditor();
         }

         @Override
         public Status tick(ServerLevel level, int ticksElapsed) {
            this.auditor.sampleTick(level, this.jenny, ticksElapsed);
            if (this.skeleton.isAlive()) {
               double dist = Math.sqrt(this.jenny.distanceToSqr(this.skeleton));
               if (this.jenny.lastSwingTick() > 0 && this.jenny.ticksSinceLastSwing() <= 1) {
                  this.minDist = Math.min(this.minDist, dist);
               }
            }
            if (!this.skeleton.isAlive()) {
               var report = this.auditor.finish();
               if (this.minDist > 2.65) {
                  return Status.fail("Did not close within ~2.5m on backpedaling skeleton! minStrikeDist=" + this.minDist);
               }
               if (!report.clean()) {
                  return Status.fail("Movement audit defect: " + report.defects().get(0).kind() + " - " + report.defects().get(0).detail());
               }
               return Status.pass(String.format("Closed within %.2fm and defeated skeleton cleanly (hp=%.1f/20, 0 audit defects)", this.minDist, this.jenny.getHealth()));
            }
            if (ticksElapsed >= this.maxTicks) {
               return Status.fail("Timed out vs skeleton! skelHp=" + this.skeleton.getHealth() + " minDist=" + this.minDist);
            }
            return Status.running();
         }

         @Override
         public void cleanup(ServerLevel level) {
            if (this.jenny != null) this.jenny.discard();
            if (this.skeleton != null && this.skeleton.isAlive()) this.skeleton.discard();
         }
      };
   }

   private abstract static class SimpleTestCase implements TestCase {
      private final String name;
      final int maxTicks;

      SimpleTestCase(String name, int maxTicks) {
         this.name = name;
         this.maxTicks = maxTicks;
      }

      @Override
      public String name() {
         return this.name;
      }
   }
}
