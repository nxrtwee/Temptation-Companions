package com.nxrtweetg.sexmod.girls.ai.test;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.jenny.JennyEntity;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Standalone simple {@code runServer} telemetry &amp; perception audit scenario activated by
 * {@code -Dsexmod.audit=true}.
 *
 * <p>Exercises everyday companion actions (walking over a step and 1-block bridge gap, breaking a
 * block, fighting a 1v1 zombie, and relaxed idle observation) while running
 * {@link MovementQualityAuditor} on every single tick to inspect sprint, jump, spin/flip-flop,
 * velocity smoothness, and head-aim alignment.
 */
public final class GirlServerAuditScenario {
   private static final BlockPos AUDIT_ORIGIN = new BlockPos(120, 210, 0);

   private enum Stage {
      SETUP,
      WALK_AND_BRIDGE,
      BREAK_BLOCK,
      COMBAT_1V1,
      IDLE_OBSERVE,
      DONE
   }

   private static boolean running;
   private static Stage stage = Stage.SETUP;
   private static int tickCounter;
   private static int stageTicks;
   private static JennyEntity jenny;
   private static Zombie zombie;
   private static BlockPos moveGoal;
   private static BlockPos breakTarget;
   private static MovementQualityAuditor auditor;

   private GirlServerAuditScenario() {
   }

   public static void registerIfEnabled() {
      if (!Boolean.getBoolean("sexmod.audit")) {
         return;
      }

      SexmodMod.LOGGER.info("[AUDIT] Standalone server perception audit enabled via -Dsexmod.audit=true");
      ServerLifecycleEvents.SERVER_STARTED.register(server -> {
         ServerLevel level = server.overworld();
         for (int cx = 6; cx <= 9; cx++) {
            for (int cz = -2; cz <= 2; cz++) {
               level.setChunkForced(cx, cz, true);
            }
         }
         running = true;
         stage = Stage.SETUP;
         tickCounter = 0;
         stageTicks = 0;
         auditor = new MovementQualityAuditor();
         SexmodMod.LOGGER.info("[AUDIT] Server started; running standalone movement & gaze perception scenario.");
      });

      ServerTickEvents.END_SERVER_TICK.register(GirlServerAuditScenario::onServerTick);
   }

   private static void onServerTick(MinecraftServer server) {
      if (!running) {
         return;
      }
      ServerLevel level = server.overworld();

      if (stage == Stage.SETUP) {
         clearArena(level);
         // 1-block step at x=4 and wide 4-block chasm at x=6..9 across z=-5..5 so she bridges cleanly
         for (int z = -5; z <= 5; z++) {
            level.setBlock(AUDIT_ORIGIN.offset(4, 0, z), Blocks.STONE.defaultBlockState(), 3);
            for (int x = 6; x <= 9; x++) {
               level.setBlock(AUDIT_ORIGIN.offset(x, -1, z), Blocks.AIR.defaultBlockState(), 3);
            }
         }
         moveGoal = AUDIT_ORIGIN.offset(11, 0, 0);
         breakTarget = AUDIT_ORIGIN.offset(13, 0, 0);
         level.setBlock(breakTarget, Blocks.DIRT.defaultBlockState(), 3);

         jenny = ModEntities.JENNY.create(level, EntitySpawnReason.COMMAND);
         jenny.snapTo(AUDIT_ORIGIN.getX() + 0.5, AUDIT_ORIGIN.getY(), AUDIT_ORIGIN.getZ() + 0.5, -90.0F, 0.0F);
         level.addFreshEntity(jenny);

         GirlInventoryManager inv = jenny.aiBrain().inventory();
         inv.insertItem(new ItemStack(Items.IRON_SWORD, 1));
         inv.insertItem(new ItemStack(Items.IRON_SHOVEL, 1));
         inv.insertItem(new ItemStack(Items.SHIELD, 1));
         inv.insertItem(new ItemStack(Items.COBBLESTONE, 12));
         inv.autoEquipBestGear();

         jenny.aiBrain().context().startTestMoveGoal(moveGoal, 2, null, level.getGameTime() + 220L);
         stage = Stage.WALK_AND_BRIDGE;
         stageTicks = 0;
         SexmodMod.LOGGER.info("[AUDIT] Stage 1/4: WALK_AND_BRIDGE -> {}", moveGoal.toShortString());
         return;
      }

      tickCounter++;
      stageTicks++;
      auditor.sampleTick(level, jenny, tickCounter);

      switch (stage) {
         case WALK_AND_BRIDGE -> {
            if (jenny.blockPosition().distSqr(moveGoal) <= 3 || stageTicks >= 200) {
               SexmodMod.LOGGER.info("[AUDIT] Stage 1 finished in {} ticks at {}", stageTicks, jenny.blockPosition().toShortString());
               jenny.aiBrain().context().startTestBreakQueue(List.of(breakTarget), null, level.getGameTime() + 140L);
               stage = Stage.BREAK_BLOCK;
               stageTicks = 0;
               SexmodMod.LOGGER.info("[AUDIT] Stage 2/4: BREAK_BLOCK -> {}", breakTarget.toShortString());
            }
         }
         case BREAK_BLOCK -> {
            if (level.getBlockState(breakTarget).isAir() && stageTicks > 8) {
               SexmodMod.LOGGER.info("[AUDIT] Stage 2 finished in {} ticks (dirt broken)", stageTicks);
               zombie = new Zombie(level);
               zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
               zombie.snapTo(jenny.getX() + 5.0, jenny.getY(), jenny.getZ(), 90.0F, 0.0F);
               level.addFreshEntity(zombie);
               jenny.setTarget(zombie);
               stage = Stage.COMBAT_1V1;
               stageTicks = 0;
               SexmodMod.LOGGER.info("[AUDIT] Stage 3/4: COMBAT_1V1 vs Zombie");
            } else if (stageTicks >= 140) {
               SexmodMod.LOGGER.warn("[AUDIT] Stage 2 timed out breaking dirt at {}", breakTarget.toShortString());
               finishAudit(server, false, "Stage 2 timed out");
            }
         }
         case COMBAT_1V1 -> {
            if (zombie != null && zombie.isAlive() && jenny.getTarget() == null && stageTicks < 220) {
               // Keep target if still healthy enough; if retreating intentionally, don't force
               if (jenny.getHealth() > 7.0F) {
                  jenny.setTarget(zombie);
               }
            }
            if (zombie == null || !zombie.isAlive()) {
               SexmodMod.LOGGER.info("[AUDIT] Stage 3 finished in {} ticks (crits={}, hp={})",
                  stageTicks, jenny.critHitCount(), jenny.getHealth());
               stage = Stage.IDLE_OBSERVE;
               stageTicks = 0;
               ItemEntity apple = new ItemEntity(level, jenny.getX() + 2.0, jenny.getY() + 0.5, jenny.getZ() + 1.0, new ItemStack(Items.APPLE, 1));
               level.addFreshEntity(apple);
               SexmodMod.LOGGER.info("[AUDIT] Stage 4/4: IDLE_OBSERVE");
            } else if (stageTicks >= 260) {
               finishAudit(server, false, "Stage 3 combat timed out (zombieHp=" + zombie.getHealth() + ")");
            }
         }
         case IDLE_OBSERVE -> {
            if (stageTicks >= 60) {
               finishAudit(server, true, "All 4 audit stages completed");
            }
         }
         default -> {
         }
      }
   }

   private static void finishAudit(MinecraftServer server, boolean stagesCompleted, String note) {
      running = false;
      stage = Stage.DONE;
      MovementQualityAuditor.AuditReport report = auditor.finish();

      SexmodMod.LOGGER.info("[AUDIT] ================= PERCEPTION REPORT =================");
      SexmodMod.LOGGER.info("[AUDIT] Outcome: {} ({})", stagesCompleted ? "COMPLETED" : "ABORTED", note);
      SexmodMod.LOGGER.info(String.format(
         "[AUDIT] Stats: ticks=%d, sprintTicks=%d, jumps=%d, swings=%d, maxSpeed=%.3f b/t, maxHeadStep=%.1f deg, maxBodyStep=%.1f deg, avgActionAimErr=%.1f deg (%d samples)",
         report.totalTicks(),
         report.sprintTicks(),
         report.jumpCount(),
         report.swingCount(),
         report.maxHorizSpeed(),
         report.maxHeadYawStepDeg(),
         report.maxBodyYawStepDeg(),
         report.avgActionAimErrorDeg(),
         report.actionAimSamples()
      ));
      for (String sample : report.timelineSamples()) {
         SexmodMod.LOGGER.info("[AUDIT][TIMELINE] {}", sample);
      }
      if (report.defects().isEmpty()) {
         SexmodMod.LOGGER.info("[AUDIT] DEFECTS: 0 (CLEAN MOVEMENT & HEAD GAZE)");
      } else {
         SexmodMod.LOGGER.error("[AUDIT] DEFECTS FOUND: {}", report.defects().size());
         for (MovementQualityAuditor.Defect d : report.defects()) {
            SexmodMod.LOGGER.error("[AUDIT][DEFECT] t={} [{}] {}", d.tick(), d.kind(), d.detail());
         }
      }
      SexmodMod.LOGGER.info("[AUDIT] ====================================================");

      if (jenny != null) {
         jenny.discard();
      }
      if (zombie != null && zombie.isAlive()) {
         zombie.discard();
      }

      boolean ok = stagesCompleted && report.clean();
      server.halt(false);
      if (!ok) {
         Runtime.getRuntime().addShutdownHook(new Thread(() -> Runtime.getRuntime().halt(1)));
      }
   }

   private static void clearArena(ServerLevel level) {
      for (int x = -4; x <= 20; x++) {
         for (int z = -5; z <= 5; z++) {
            BlockPos base = AUDIT_ORIGIN.offset(x, 0, z);
            level.setBlock(base.below(), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            for (int y = -4; y <= 6; y++) {
               if (y == -1) {
                  continue;
               }
               level.setBlock(base.above(y), Blocks.AIR.defaultBlockState(), 3);
            }
         }
      }
      var box = new net.minecraft.world.phys.AABB(AUDIT_ORIGIN).inflate(30.0, 12.0, 30.0);
      for (var e : level.getEntitiesOfClass(ItemEntity.class, box)) {
         e.discard();
      }
   }
}
