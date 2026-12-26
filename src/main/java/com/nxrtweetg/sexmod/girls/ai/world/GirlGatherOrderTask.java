package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.dialogue.DialogueLibrary;
import com.nxrtweetg.sexmod.girls.ai.inventory.BlockValuePolicy;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import com.nxrtweetg.sexmod.girls.ai.movement.BlockActionExecutor;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import com.nxrtweetg.sexmod.network.CompanionNotify;
import com.nxrtweetg.sexmod.network.CompanionToastPayload;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Snappy, human-like player-ordered gathering task supporting wood, stone, ore, plants, and food.
 *
 * <p>Lifecycle:
 * <ol>
 *   <li><b>ACKNOWLEDGE (~0.7s)</b>: Stops, turns warmly to the player, speaks a character-matched line.</li>
 *   <li><b>SEARCHING / SCOUTING</b>: Scans a wide radius (42–48 blocks). If nothing is spotted yet,
 *       actively walks to up to 3 expanding scout spots while looking left &amp; right to pretend searching
 *       (and naturally streaming nearby chunks!).</li>
 *   <li><b>MOVING → WORKING</b>: Gathers reachable resources with quick 0.3s breathing pauses, automatic
 *       drop collection, and <b>automatic crop replanting on farmland</b> with the matching seed type.</li>
 *   <li><b>RETURNING → DELIVERING</b>: Returns smoothly to the player, announces completion, and tosses
 *       ONLY newly gathered stacks with a brisk ~0.25–0.35s cadence per stack.</li>
 * </ol>
 */
public final class GirlGatherOrderTask implements GirlAiTask {
   public enum Kind {
      WOOD("gather_wood", 48),
      STONE("gather_stone", 42),
      ORE("gather_ore", 48),
      FLOWERS("gather_flowers", 48),
      CROPS("gather_crops", 48),
      FOOD("gather_food", 48);

      public final String id;
      public final int searchRadius;

      Kind(String id, int searchRadius) {
         this.id = id;
         this.searchRadius = searchRadius;
      }

      public static Kind fromCommandId(String cmd) {
         return switch (cmd) {
            case "cmd.sexmod.gather_wood" -> WOOD;
            case "cmd.sexmod.gather_stone" -> STONE;
            case "cmd.sexmod.gather_ore" -> ORE;
            case "cmd.sexmod.gather_flowers" -> FLOWERS;
            case "cmd.sexmod.gather_crops", "cmd.sexmod.gather_plants" -> CROPS;
            case "cmd.sexmod.gather_food" -> FOOD;
            default -> null;
         };
      }
   }

   private enum Phase {
      NONE,
      ACKNOWLEDGE,
      SEARCHING,
      SCOUTING,
      MOVING_TO_BLOCK,
      MINING_BLOCK,
      HUNTING_ANIMAL,
      PAUSE_BETWEEN,
      RETURNING,
      DELIVERING
   }

   private record ReplantSpot(BlockPos pos, Block cropBlock, Item seedItem) {
   }

   private static final int ACK_TICKS = 14;          // ~0.7s crisp acknowledgment
   private static final int PAUSE_TICKS = 6;         // ~0.3s quick pickup/replant breath
   private static final int MAX_SCOUT_SWEEPS = 3;
   private static final int INITIAL_DROP_DELAY = 5;  // ~0.25s
   private static final int SOFT_TIMER_MIN = 2400;   // 2:00
   private static final int SOFT_TIMER_EXTRA = 1201; // up to 3:00
   private static final int HARD_GRACE_TICKS = 600;  // +30s ceiling to finish last locked target
   private static final int MAX_CONSECUTIVE_FAILS = 5;

   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private Kind orderKind;
   private UUID requesterId;
   private Phase phase = Phase.NONE;
   private int phaseTicks;
   private int totalTicks;
   private int softTimerTicks = SOFT_TIMER_MIN;
   private boolean finishingLastTarget;
   private int consecutiveFails;
   private int actionsDone;
   private int scoutSweepsDone;
   private double scoutBaseAngle;
   private BlockPos scoutTarget;
   private int repathCooldown;
   private int dropDelayTicks;
   private int attackCooldown;
   private BlockPos targetBlock;
   private BlockState targetBlockSnapshot;
   private LivingEntity targetAnimal;
   private boolean sawHigherTierOre;
   private final Map<Item, Integer> baselineCounts = new HashMap<>();
   private final Deque<ItemStack> deliveryQueue = new ArrayDeque<>();
   private final List<ReplantSpot> pendingReplants = new ArrayList<>();
   private boolean deliveryAnnounced;

   public GirlGatherOrderTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return this.orderKind != null ? this.orderKind.id : "gather_order";
   }

   @Override
   public int priority() {
      // Above follow_catchup (50) and home_keep (55), below eat_and_care (65) and combat (80) / survival (100)
      return 58;
   }

   public boolean hasActiveOrder() {
      return this.orderKind != null && this.phase != Phase.NONE;
   }

   public void assignOrder(ServerPlayer player, Kind kind) {
      if (player == null || kind == null) {
         return;
      }
      this.cancelOrder();
      this.orderKind = kind;
      this.requesterId = player.getUUID();
      this.phase = Phase.ACKNOWLEDGE;
      this.phaseTicks = 0;
      this.totalTicks = 0;
      this.softTimerTicks = SOFT_TIMER_MIN + this.girl.getRandom().nextInt(SOFT_TIMER_EXTRA);
      this.finishingLastTarget = false;
      this.consecutiveFails = 0;
      this.actionsDone = 0;
      this.scoutSweepsDone = 0;
      this.sawHigherTierOre = false;
      this.scoutBaseAngle = this.girl.getRandom().nextDouble() * Math.PI * 2.0;
      this.scoutTarget = null;
      this.repathCooldown = 0;
      this.dropDelayTicks = 0;
      this.attackCooldown = 0;
      this.deliveryAnnounced = false;
      this.targetBlock = null;
      this.targetBlockSnapshot = null;
      this.targetAnimal = null;
      this.deliveryQueue.clear();
      this.pendingReplants.clear();
      this.snapshotBaselineInventory();

      // Ensure stale menu lock clears immediately once a player issues a gathering order
      this.girl.clearInteractingPlayer(player);
      this.context.setActiveTaskId(kind.id);
      // Immediately look warmly at the player before heading out (task manages its own stop during ACK)
      this.girl.getNavigation().stop();
      this.girl.aiBrain().gazeDirector().focusReaction(player.getEyePosition(), 20, false);
      this.turnBodyWarmlyToward(player);

      String charId = BuiltInRegistries.ENTITY_TYPE.getKey(this.girl.getType()).getPath();
      String line = pickDialogue(player, charId, "gather_start_" + kind.name().toLowerCase(java.util.Locale.ROOT));
      if (line == null && (kind == Kind.FLOWERS || kind == Kind.CROPS)) {
         line = pickDialogue(player, charId, "gather_start_plants");
      }
      if (line == null) {
         line = pickDialogue(player, charId, "gather_start");
      }
      if (line != null) {
         CompanionNotify.dialogueText(player, this.girl, line);
      }
      String labelKey = "gui.sexmod.cmd." + kind.id;
      CompanionNotify.toastKey(player, this.girl, "toast.sexmod.order_accepted", labelKey, CompanionToastPayload.KIND_INFO);
   }

   public void cancelOrder() {
      this.routeExecutor.clearRoute();
      this.orderKind = null;
      this.requesterId = null;
      this.phase = Phase.NONE;
      this.scoutTarget = null;
      this.targetBlock = null;
      this.targetBlockSnapshot = null;
      this.targetAnimal = null;
      this.deliveryQueue.clear();
      this.pendingReplants.clear();
      this.baselineCounts.clear();
      this.context.setActiveWorldTarget(null);
      this.context.setActivePathLookTarget(null);
   }

   @Override
   public boolean canStart() {
      return this.hasActiveOrder() && this.findRequester() != null;
   }

   @Override
   public boolean canContinue() {
      return this.hasActiveOrder() && this.findRequester() != null;
   }

   @Override
   public void start() {
      this.repathCooldown = 0;
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level) || this.orderKind == null) {
         return;
      }
      ServerPlayer player = this.findRequester();
      if (player == null) {
         this.cancelOrder();
         return;
      }

      this.totalTicks++;
      this.phaseTicks++;
      if (this.attackCooldown > 0) {
         this.attackCooldown--;
      }

      // Soft 2–3 minute timer with graceful target completion:
      // if she already locked a target (block or animal), finish it before returning!
      if (this.phase != Phase.RETURNING && this.phase != Phase.DELIVERING && this.phase != Phase.ACKNOWLEDGE) {
         boolean hardExpired = this.totalTicks >= this.softTimerTicks + HARD_GRACE_TICKS;
         boolean softExpired = this.totalTicks >= this.softTimerTicks;
         boolean hasLockedTarget = this.phase == Phase.MOVING_TO_BLOCK
            || this.phase == Phase.MINING_BLOCK
            || this.phase == Phase.HUNTING_ANIMAL;
         if (hardExpired) {
            this.transitionToReturn(level, player);
            return;
         }
         if (softExpired) {
            if (hasLockedTarget) {
               this.finishingLastTarget = true;
            } else {
               this.transitionToReturn(level, player);
               return;
            }
         }
      }

      switch (this.phase) {
         case ACKNOWLEDGE -> this.tickAcknowledge(level, player);
         case SEARCHING -> this.tickSearching(level, player);
         case SCOUTING -> this.tickScouting(level, player);
         case MOVING_TO_BLOCK -> this.tickMovingToBlock(level, player);
         case MINING_BLOCK -> this.tickMiningBlock(level, player);
         case HUNTING_ANIMAL -> this.tickHuntingAnimal(level, player);
         case PAUSE_BETWEEN -> this.tickPauseBetween(level, player);
         case RETURNING -> this.tickReturning(level, player);
         case DELIVERING -> this.tickDelivering(level, player);
         case NONE -> this.cancelOrder();
      }
   }

   private void tickAcknowledge(ServerLevel level, ServerPlayer player) {
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      this.turnBodyWarmlyToward(player);
      this.girl.aiBrain().gazeDirector().focusReaction(player.getEyePosition(), 20, false);
      if (this.phaseTicks >= ACK_TICKS) {
         if ((this.orderKind == Kind.STONE || this.orderKind == Kind.ORE) && !this.hasPickaxe()) {
            this.speakCategory(player, "gather_no_tool", CompanionToastPayload.KIND_WARN);
            this.cancelOrder();
            return;
         }
         this.snapshotBaselineInventory();
         this.phase = Phase.SEARCHING;
         this.phaseTicks = 0;
      }
   }

   private void tickSearching(ServerLevel level, ServerPlayer player) {
      this.inventory.pickupNearbyDrops(level);
      this.tryReplantPending(level);

      if (this.finishingLastTarget) {
         this.transitionToReturn(level, player);
         return;
      }
      if (this.inventory.freeSlots() <= 0) {
         this.speakCategory(player, "gather_full", CompanionToastPayload.KIND_WARN);
         this.transitionToReturn(level, player);
         return;
      }

      if (this.consecutiveFails < MAX_CONSECUTIVE_FAILS && this.tryLockOntoTarget(level)) {
         return;
      }
      this.consecutiveFails = 0;

      // Nothing reachable in current spot: actively scout/roam outward while looking around
      // (loads nearby chunks naturally instead of standing frozen!)
      if (this.scoutSweepsDone < MAX_SCOUT_SWEEPS) {
         BlockPos wp = this.pickScoutWaypoint(level, player);
         if (wp != null) {
            this.scoutSweepsDone++;
            this.scoutTarget = wp;
            this.phase = Phase.SCOUTING;
            this.phaseTicks = 0;
            this.repathCooldown = 0;
            return;
         }
      }

      // All scout sweeps exhausted without spotting a reachable resource
      if (this.hasCollectedAnything()) {
         this.transitionToReturn(level, player);
      } else if (this.orderKind == Kind.ORE && this.sawHigherTierOre) {
         this.speakCategory(player, "gather_no_tool", CompanionToastPayload.KIND_WARN);
         this.cancelOrder();
      } else {
         this.speakCategory(player, "gather_empty", CompanionToastPayload.KIND_INFO);
         this.cancelOrder();
      }
   }

   private void tickScouting(ServerLevel level, ServerPlayer player) {
      this.inventory.pickupNearbyDrops(level);
      this.tryReplantPending(level);

      // Re-scan every 18 ticks while walking so she locks on the instant a resource comes in range
      if (this.phaseTicks % 18 == 0 && this.tryLockOntoTarget(level)) {
         return;
      }

      // Natural left/right searching head sweep while walking through terrain
      if (this.phaseTicks % 22 == 6) {
         double sweepSign = ((this.phaseTicks / 22) % 2 == 0) ? 1.0 : -1.0;
         double yawRad = Math.toRadians(this.girl.yBodyRot + sweepSign * 34.0);
         Vec3 scanLook = this.girl.getEyePosition().add(-Math.sin(yawRad) * 9.0, 0.0, Math.cos(yawRad) * 9.0);
         this.girl.aiBrain().gazeDirector().focusReaction(scanLook, 18, false);
      }

      if (this.scoutTarget == null || this.girl.blockPosition().distSqr(this.scoutTarget) <= 12.0 || this.phaseTicks > 150) {
         this.routeExecutor.clearRoute();
         this.scoutTarget = null;
         this.phase = Phase.SEARCHING;
         this.phaseTicks = 0;
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 12;
         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), this.scoutTarget, 6, this.inventory, this.context, level.getGameTime(), 2000, false
         );
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         } else {
            this.scoutTarget = null;
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
            return;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status st = this.routeExecutor.tick(level, 1.05);
         if (st == RouteExecutor.Status.ARRIVED || st == RouteExecutor.Status.STUCK_REPATH) {
            this.scoutTarget = null;
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
         }
      }
   }

   private boolean tryLockOntoTarget(ServerLevel level) {
      if (this.orderKind == Kind.FOOD) {
         LivingEntity animal = this.findNearestFoodAnimal(level);
         if (animal != null) {
            this.routeExecutor.clearRoute();
            this.scoutTarget = null;
            this.targetAnimal = animal;
            this.phase = Phase.HUNTING_ANIMAL;
            this.phaseTicks = 0;
            this.repathCooldown = 0;
            return true;
         }
      }

      BlockPos found = this.findNearestOrderBlock(level);
      if (found != null) {
         this.routeExecutor.clearRoute();
         this.scoutTarget = null;
         this.targetBlock = found;
         this.targetBlockSnapshot = level.getBlockState(found);
         this.phase = Phase.MOVING_TO_BLOCK;
         this.phaseTicks = 0;
         this.repathCooldown = 0;
         return true;
      }
      return false;
   }

   private BlockPos pickScoutWaypoint(ServerLevel level, ServerPlayer player) {
      double angle = this.scoutBaseAngle + this.scoutSweepsDone * 2.15;
      double dist = 20.0 + this.scoutSweepsDone * 8.0;
      int baseX = this.girl.getBlockX();
      int baseZ = this.girl.getBlockZ();
      int tx = baseX + (int)Math.round(Math.cos(angle) * dist);
      int tz = baseZ + (int)Math.round(Math.sin(angle) * dist);
      // Avoid straying absurdly far from requester while still streaming fresh ground
      int rx = player.getBlockX();
      int rz = player.getBlockZ();
      if ((tx - rx) * (tx - rx) + (tz - rz) * (tz - rz) > 58 * 58) {
         tx = rx + (int)Math.round(Math.cos(angle) * 28.0);
         tz = rz + (int)Math.round(Math.sin(angle) * 28.0);
      }
      int ty = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, tx, tz);
      if (ty <= level.getMinY() + 2) {
         ty = this.girl.getBlockY();
      }
      return new BlockPos(tx, ty, tz);
   }

   private void tickMovingToBlock(ServerLevel level, ServerPlayer player) {
      if (this.targetBlock == null || !this.matchesOrderBlock(level, this.targetBlock)) {
         this.routeExecutor.clearRoute();
         this.targetBlock = null;
         this.targetBlockSnapshot = null;
         this.phase = Phase.SEARCHING;
         this.phaseTicks = 0;
         return;
      }

      double distSq = this.girl.distanceToSqr(this.targetBlock.getX() + 0.5, this.targetBlock.getY() + 0.5, this.targetBlock.getZ() + 0.5);
      boolean hasLos = WorldScanner.hasBlockLineOfSight(level, this.girl, this.targetBlock);
      if (distSq <= 10.5 && hasLos) {
         this.routeExecutor.clearRoute();
         this.targetBlockSnapshot = level.getBlockState(this.targetBlock);
         this.phase = Phase.MINING_BLOCK;
         this.phaseTicks = 0;
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 12;
         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), this.targetBlock, 3, this.inventory, this.context, level.getGameTime(), 2400, false
         );
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         } else {
            this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 600);
            this.consecutiveFails++;
            this.targetBlock = null;
            this.targetBlockSnapshot = null;
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
            return;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status st = this.routeExecutor.tick(level, 1.08);
         if (st == RouteExecutor.Status.STUCK_REPATH) {
            this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 600);
            this.consecutiveFails++;
            this.targetBlock = null;
            this.targetBlockSnapshot = null;
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
         }
      } else if (this.phaseTicks > 80) {
         this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 600);
         this.consecutiveFails++;
         this.targetBlock = null;
         this.targetBlockSnapshot = null;
         this.phase = Phase.SEARCHING;
         this.phaseTicks = 0;
      }
   }

   private void tickMiningBlock(ServerLevel level, ServerPlayer player) {
      if (this.targetBlock == null || !this.matchesOrderBlock(level, this.targetBlock)) {
         this.targetBlock = null;
         this.targetBlockSnapshot = null;
         this.phase = Phase.PAUSE_BETWEEN;
         this.phaseTicks = 0;
         return;
      }
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      BlockActionExecutor.BreakResult res = this.routeExecutor.blockExecutor().tickBreakBlock(
         level, this.girl, this.inventory, this.context, this.targetBlock
      );
      if (res == BlockActionExecutor.BreakResult.BROKEN) {
         // Schedule automatic replanting if this was a mature farmland crop (wheat/carrot/potato/beetroot)
         this.recordReplantIfCrop(level, this.targetBlock, this.targetBlockSnapshot);
         this.actionsDone++;
         this.scoutSweepsDone = 0;
         this.consecutiveFails = 0;
         this.targetBlock = null;
         this.targetBlockSnapshot = null;
         this.phase = Phase.PAUSE_BETWEEN;
         this.phaseTicks = 0;
      } else if (res == BlockActionExecutor.BreakResult.ABORTED) {
         this.context.blacklistBlock(this.targetBlock, level.getGameTime(), 600);
         this.consecutiveFails++;
         this.targetBlock = null;
         this.targetBlockSnapshot = null;
         this.phase = Phase.SEARCHING;
         this.phaseTicks = 0;
      }
   }

   private void recordReplantIfCrop(ServerLevel level, BlockPos pos, BlockState brokenState) {
      if (brokenState == null || !(brokenState.getBlock() instanceof CropBlock crop)) {
         return;
      }
      if (!level.getBlockState(pos.below()).is(Blocks.FARMLAND)) {
         return;
      }
      Item seed = seedItemFor(crop);
      if (seed != null && seed != Items.AIR) {
         this.pendingReplants.add(new ReplantSpot(pos.immutable(), crop, seed));
      }
   }

   private void tryReplantPending(ServerLevel level) {
      if (this.pendingReplants.isEmpty()) {
         return;
      }
      for (int i = this.pendingReplants.size() - 1; i >= 0; i--) {
         ReplantSpot spot = this.pendingReplants.get(i);
         if (this.girl.distanceToSqr(spot.pos.getX() + 0.5, spot.pos.getY(), spot.pos.getZ() + 0.5) > 25.0) {
            continue;
         }
         BlockState cur = level.getBlockState(spot.pos);
         if (!cur.isAir() || !level.getBlockState(spot.pos.below()).is(Blocks.FARMLAND)) {
            this.pendingReplants.remove(i);
            continue;
         }
         if (this.inventory.consumeItem(spot.seedItem, 1)) {
            level.setBlock(spot.pos, spot.cropBlock.defaultBlockState(), 3);
            this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            level.playSound(null, spot.pos, SoundEvents.CROP_PLANTED, SoundSource.BLOCKS, 0.85F, 1.0F);
            this.pendingReplants.remove(i);
         }
      }
   }

   private static Item seedItemFor(Block cropBlock) {
      if (cropBlock == Blocks.WHEAT) return Items.WHEAT_SEEDS;
      if (cropBlock == Blocks.CARROTS) return Items.CARROT;
      if (cropBlock == Blocks.POTATOES) return Items.POTATO;
      if (cropBlock == Blocks.BEETROOTS) return Items.BEETROOT_SEEDS;
      if (cropBlock == Blocks.TORCHFLOWER_CROP) return Items.TORCHFLOWER_SEEDS;
      if (cropBlock == Blocks.PITCHER_CROP) return Items.PITCHER_POD;
      return cropBlock.asItem();
   }

   private void tickHuntingAnimal(ServerLevel level, ServerPlayer player) {
      if (this.targetAnimal == null || !this.targetAnimal.isAlive()) {
         this.actionsDone++;
         this.scoutSweepsDone = 0;
         this.consecutiveFails = 0;
         this.targetAnimal = null;
         this.routeExecutor.clearRoute();
         this.phase = Phase.PAUSE_BETWEEN;
         this.phaseTicks = 0;
         return;
      }

      double distSq = this.girl.distanceToSqr(this.targetAnimal);
      this.context.setActivePathLookTarget(this.targetAnimal.getEyePosition());
      if (distSq <= 7.2) {
         this.routeExecutor.clearRoute();
         this.turnBodyWarmlyToward(this.targetAnimal);
         if (this.attackCooldown <= 0) {
            this.attackCooldown = 12;
            this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            this.girl.doHurtTarget(level, this.targetAnimal);
         }
         return;
      }

      if ((!this.routeExecutor.hasActiveRoute() || this.phaseTicks % 24 == 0) && --this.repathCooldown <= 0) {
         this.repathCooldown = 10;
         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), this.targetAnimal.blockPosition(), 2, this.inventory, this.context, level.getGameTime(), 2000, false
         );
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         } else {
            this.targetAnimal = null;
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
            return;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status st = this.routeExecutor.tick(level, 1.12);
         if (st == RouteExecutor.Status.STUCK_REPATH) {
            this.targetAnimal = null;
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
         }
      }
      if (this.phaseTicks > 240) {
         this.targetAnimal = null;
         this.phase = Phase.SEARCHING;
         this.phaseTicks = 0;
      }
   }

   private void tickPauseBetween(ServerLevel level, ServerPlayer player) {
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      this.inventory.pickupNearbyDrops(level);
      this.tryReplantPending(level);
      if (this.phaseTicks >= PAUSE_TICKS) {
         if (this.finishingLastTarget) {
            this.transitionToReturn(level, player);
         } else {
            this.phase = Phase.SEARCHING;
            this.phaseTicks = 0;
         }
      }
   }

   private void transitionToReturn(ServerLevel level, ServerPlayer player) {
      this.routeExecutor.clearRoute();
      this.targetBlock = null;
      this.targetBlockSnapshot = null;
      this.targetAnimal = null;
      this.scoutTarget = null;
      this.inventory.pickupNearbyDrops(level);
      this.tryReplantPending(level);
      this.phase = Phase.RETURNING;
      this.phaseTicks = 0;
      this.repathCooldown = 0;
   }

   private void tickReturning(ServerLevel level, ServerPlayer player) {
      this.inventory.pickupNearbyDrops(level);
      double distSq = this.girl.distanceToSqr(player);
      if (distSq <= 8.5) {
         this.routeExecutor.clearRoute();
         if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
            move.stopMovement();
         }
         this.buildDeliveryQueue();
         this.phase = Phase.DELIVERING;
         this.phaseTicks = 0;
         this.dropDelayTicks = INITIAL_DROP_DELAY;
         this.deliveryAnnounced = false;
         this.turnBodyWarmlyToward(player);
         this.girl.aiBrain().gazeDirector().focusReaction(player.getEyePosition(), 45, false);
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 12;
         PathResult path = SmartPathfinder.findPath(
            level, this.girl.blockPosition(), player.blockPosition(), 3, this.inventory, this.context, level.getGameTime(), 2400, true
         );
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         }
      }
      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status st = this.routeExecutor.tick(level, 1.10);
         if (st == RouteExecutor.Status.STUCK_REPATH) {
            this.repathCooldown = 10;
         }
      }
      if (this.phaseTicks > 500) {
         this.buildDeliveryQueue();
         this.phase = Phase.DELIVERING;
         this.phaseTicks = 0;
         this.dropDelayTicks = INITIAL_DROP_DELAY;
      }
   }

   private void tickDelivering(ServerLevel level, ServerPlayer player) {
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      this.turnBodyWarmlyToward(player);
      this.girl.aiBrain().gazeDirector().focusReaction(player.getEyePosition(), 20, false);

      if (!this.deliveryAnnounced) {
         this.deliveryAnnounced = true;
         if (!this.deliveryQueue.isEmpty()) {
            this.speakCategory(player, "gather_done", CompanionToastPayload.KIND_SUCCESS);
         } else {
            this.speakCategory(player, "gather_empty", CompanionToastPayload.KIND_INFO);
         }
      }

      if (this.deliveryQueue.isEmpty()) {
         if (this.phaseTicks >= 10) {
            this.cancelOrder();
         }
         return;
      }

      if (--this.dropDelayTicks <= 0) {
         ItemStack stack = this.deliveryQueue.pollFirst();
         if (stack != null && !stack.isEmpty()) {
            this.tossStackToPlayer(level, player, stack);
         }
         // Brisk lively cadence between stacks (~0.25 - 0.35s)
         this.dropDelayTicks = 5 + this.girl.getRandom().nextInt(3);
      }
   }

   private void tossStackToPlayer(ServerLevel level, ServerPlayer player, ItemStack toDrop) {
      if (!this.inventory.consumeItem(toDrop.getItem(), toDrop.getCount())) {
         return;
      }
      this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      Vec3 spawn = new Vec3(this.girl.getX(), this.girl.getEyeY() - 0.35, this.girl.getZ());
      Vec3 dir = player.position().add(0.0, 0.8, 0.0).subtract(spawn);
      double len = Math.max(0.01, dir.length());
      Vec3 vel = dir.scale(0.24 / len).add(0.0, 0.14, 0.0);

      ItemEntity drop = new ItemEntity(level, spawn.x, spawn.y, spawn.z, toDrop.copy());
      drop.setDeltaMovement(vel);
      drop.setPickUpDelay(8);
      drop.setThrower(this.girl);
      level.addFreshEntity(drop);
      level.playSound(null, this.girl.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.45F, 0.88F + this.girl.getRandom().nextFloat() * 0.2F);
   }

   private void snapshotBaselineInventory() {
      this.baselineCounts.clear();
      SimpleContainer bag = this.inventory.backpack();
      for (int i = 0; i < bag.getContainerSize(); i++) {
         ItemStack s = bag.getItem(i);
         if (!s.isEmpty()) {
            this.baselineCounts.merge(s.getItem(), s.getCount(), Integer::sum);
         }
      }
   }

   private boolean hasCollectedAnything() {
      Map<Item, Integer> now = this.currentBackpackCounts();
      for (Map.Entry<Item, Integer> e : now.entrySet()) {
         int prev = this.baselineCounts.getOrDefault(e.getKey(), 0);
         if (e.getValue() > prev) {
            return true;
         }
      }
      return false;
   }

   private void buildDeliveryQueue() {
      this.deliveryQueue.clear();
      Map<Item, Integer> now = this.currentBackpackCounts();
      for (Map.Entry<Item, Integer> e : now.entrySet()) {
         int delta = e.getValue() - this.baselineCounts.getOrDefault(e.getKey(), 0);
         if (delta <= 0) {
            continue;
         }
         Item item = e.getKey();
         int maxStack = Math.max(1, new ItemStack(item).getMaxStackSize());
         while (delta > 0) {
            int chunk = Math.min(maxStack, delta);
            this.deliveryQueue.addLast(new ItemStack(item, chunk));
            delta -= chunk;
         }
      }
   }

   private Map<Item, Integer> currentBackpackCounts() {
      Map<Item, Integer> map = new HashMap<>();
      SimpleContainer bag = this.inventory.backpack();
      for (int i = 0; i < bag.getContainerSize(); i++) {
         ItemStack s = bag.getItem(i);
         if (!s.isEmpty()) {
            map.merge(s.getItem(), s.getCount(), Integer::sum);
         }
      }
      return map;
   }

   private boolean hasPickaxe() {
      SimpleContainer bag = this.inventory.backpack();
      for (int i = 0; i < bag.getContainerSize(); i++) {
         ItemStack s = bag.getItem(i);
         if (!s.isEmpty() && ItemValuation.isCorrectToolFor(s, Blocks.STONE.defaultBlockState())) {
            return true;
         }
      }
      SimpleContainer equip = this.inventory.equipment();
      for (int i = 0; i < equip.getContainerSize(); i++) {
         ItemStack s = equip.getItem(i);
         if (!s.isEmpty() && ItemValuation.isCorrectToolFor(s, Blocks.STONE.defaultBlockState())) {
            return true;
         }
      }
      return false;
   }

   private BlockPos findNearestOrderBlock(ServerLevel level) {
      BlockPos origin = this.girl.blockPosition();
      long now = level.getGameTime();
      int radius = this.orderKind.searchRadius;
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;
      int dyMin = this.orderKind == Kind.ORE ? -14 : (this.orderKind == Kind.STONE ? -8 : -6);
      int dyMax = this.orderKind == Kind.WOOD ? 12 : (this.orderKind == Kind.ORE ? 10 : (this.orderKind == Kind.STONE ? 8 : 6));
      int exactRing = (this.orderKind == Kind.ORE || this.orderKind == Kind.STONE) ? 20 : 14;

      // Scan shell-by-shell with exact step=1 inside exactRing so NO single ore/flower/crop block is ever skipped!
      for (int r = 1; r <= radius; ) {
         int step = r <= exactRing ? 1 : 2;
         for (int dx = -r; dx <= r; dx += step) {
            for (int dz = -r; dz <= r; dz += step) {
               if (Math.abs(dx) < r - step + 1 && Math.abs(dz) < r - step + 1) {
                  continue;
               }
               for (int dy = dyMin; dy <= dyMax; dy++) {
                  BlockPos cand = origin.offset(dx, dy, dz);
                  if (!level.isLoaded(cand) || this.context.isBlockBlacklisted(cand, now)) {
                     continue;
                  }
                  if (cand.equals(origin.below())) {
                     continue;
                  }
                  BlockState st = level.getBlockState(cand);
                  if (this.orderKind == Kind.ORE && isOreBlock(st) && !ItemValuation.isCorrectToolFor(this.inventory.bestToolFor(st), st)) {
                     this.sawHigherTierOre = true;
                     continue;
                  }
                  if (!this.matchesOrderState(st)) {
                     continue;
                  }
                  boolean exposed = hasAirNeighbor(level, cand);
                  if (this.orderKind == Kind.STONE && !exposed) {
                     // Ignore stone completely buried inside solid walls/ground to avoid unreachable loops
                     continue;
                  }
                  double score = cand.distSqr(origin);
                  if (!exposed) {
                     score += 180.0;
                  }
                  if (this.orderKind == Kind.WOOD) {
                     score += Math.max(0, dy) * 3.5;
                  }
                  if (score < bestScore) {
                     bestScore = score;
                     best = cand.immutable();
                  }
               }
            }
         }
         if (best != null && (r >= exactRing || bestScore < 64.0)) {
            break;
         }
         r += step;
      }
      return best;
   }

   private static boolean hasAirNeighbor(ServerLevel level, BlockPos pos) {
      for (Direction d : Direction.values()) {
         BlockPos n = pos.relative(d);
         if (level.isLoaded(n)) {
            BlockState ns = level.getBlockState(n);
            if (ns.isAir() || ns.canBeReplaced()) {
               return true;
            }
         }
      }
      return false;
   }

   private boolean matchesOrderBlock(ServerLevel level, BlockPos pos) {
      return this.matchesOrderState(level.getBlockState(pos));
   }

   private boolean matchesOrderState(BlockState state) {
      if (state.isAir() || BlockValuePolicy.isProtectedFromMining(state)) {
         return false;
      }
      return switch (this.orderKind) {
         case WOOD -> state.is(BlockTags.LOGS);
         case STONE -> (state.is(Blocks.STONE)
            || state.is(Blocks.COBBLESTONE)
            || state.is(Blocks.DEEPSLATE)
            || state.is(Blocks.COBBLED_DEEPSLATE)
            || state.is(Blocks.ANDESITE)
            || state.is(Blocks.DIORITE)
            || state.is(Blocks.GRANITE)
            || state.is(Blocks.TUFF))
            && ItemValuation.isCorrectToolFor(this.inventory.bestToolFor(state), state);
         case ORE -> isOreBlock(state)
            && ItemValuation.isCorrectToolFor(this.inventory.bestToolFor(state), state);
         case FLOWERS -> state.is(BlockTags.FLOWERS)
            || state.is(Blocks.SUNFLOWER)
            || state.is(Blocks.LILAC)
            || state.is(Blocks.ROSE_BUSH)
            || state.is(Blocks.PEONY)
            || state.is(Blocks.PITCHER_PLANT);
         case CROPS -> (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state))
            || (state.getBlock() instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= 2)
            || state.is(Blocks.SUGAR_CANE)
            || state.is(Blocks.PUMPKIN)
            || state.is(Blocks.MELON);
         case FOOD -> (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state))
            || (state.getBlock() instanceof SweetBerryBushBlock && state.getValue(SweetBerryBushBlock.AGE) >= 2);
      };
   }

   private static boolean isOreBlock(BlockState state) {
      Block b = state.getBlock();
      return b == Blocks.COAL_ORE || b == Blocks.DEEPSLATE_COAL_ORE
         || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE
         || b == Blocks.COPPER_ORE || b == Blocks.DEEPSLATE_COPPER_ORE
         || b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE
         || b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
         || b == Blocks.LAPIS_ORE || b == Blocks.DEEPSLATE_LAPIS_ORE
         || b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE
         || b == Blocks.EMERALD_ORE || b == Blocks.DEEPSLATE_EMERALD_ORE
         || b == Blocks.NETHER_QUARTZ_ORE || b == Blocks.NETHER_GOLD_ORE
         || b == Blocks.ANCIENT_DEBRIS;
   }

   private LivingEntity findNearestFoodAnimal(ServerLevel level) {
      List<Animal> animals = level.getEntitiesOfClass(
         Animal.class,
         this.girl.getBoundingBox().inflate(this.orderKind.searchRadius, 8.0, this.orderKind.searchRadius),
         a -> a.isAlive() && !a.isBaby()
            && (a instanceof Cow || a instanceof Pig || a instanceof Sheep || a instanceof Chicken || a instanceof Rabbit)
      );
      if (animals.isEmpty()) {
         return null;
      }
      animals.sort(Comparator.comparingDouble(this.girl::distanceToSqr));
      return animals.get(0);
   }

   private ServerPlayer findRequester() {
      if (this.requesterId != null && this.girl.level() instanceof ServerLevel lvl) {
         if (lvl.getPlayerByUUID(this.requesterId) instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator()) {
            return sp;
         }
      }
      return null;
   }

   private void turnBodyWarmlyToward(LivingEntity target) {
      float wantYaw = (float)(Mth.atan2(target.getZ() - this.girl.getZ(), target.getX() - this.girl.getX()) * (180.0 / Math.PI)) - 90.0F;
      float diff = Mth.wrapDegrees(wantYaw - this.girl.yBodyRot);
      this.girl.yBodyRot = Mth.wrapDegrees(this.girl.yBodyRot + Math.clamp(diff * 0.30F, -16.0F, 16.0F));
      this.girl.setYRot(this.girl.yBodyRot);
   }

   private void speakCategory(ServerPlayer player, String category, int toastKind) {
      String charId = BuiltInRegistries.ENTITY_TYPE.getKey(this.girl.getType()).getPath();
      String line = pickDialogue(player, charId, category);
      if (line != null) {
         CompanionNotify.dialogueText(player, this.girl, line);
         CompanionNotify.toastText(player, this.girl.getId(), this.girl.getType().getDescriptionId(), line, toastKind);
      }
   }

   private String pickDialogue(ServerPlayer player, String charId, String category) {
      return DialogueLibrary.pickLine(
         charId,
         CompanionNotify.playerLang(player),
         category,
         this.girl.getUUID(),
         player.getName().getString(),
         this.girl.getRandom()
      );
   }
}
