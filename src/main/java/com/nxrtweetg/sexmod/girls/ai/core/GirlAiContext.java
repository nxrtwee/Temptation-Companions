package com.nxrtweetg.sexmod.girls.ai.core;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.navigation.MoveType;
import com.nxrtweetg.sexmod.girls.ai.visor.VisorSnapshot;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Per-companion AI blackboard, persistent hunger state, and situational spatial memory ("Context"):
 * remembers recently traversed obstacles (preventing backward backtracking), high-ground / mountain
 * locks (preventing cliff jumps without the player), and whether the master is currently moving or idle.
 */
public final class GirlAiContext {
   public record CrossedObstacle(BlockPos from, BlockPos to, MoveType moveType, long expireTick) {
   }

   public static final float MAX_HUNGER = 20.0F;
   public static final float HUNGRY_THRESHOLD = 14.0F;
   public static final float CRITICAL_HUNGER_THRESHOLD = 6.0F;
   public static final int DEFAULT_CHEAP_BLOCK_TARGET = 16;

   private float hunger = MAX_HUNGER;
   private float saturation = 5.0F;
   private float exhaustion;
   private int foodRegenTicks;
   private int starvationTicks;
   private boolean prevOnGround = true;
   private boolean visualEating;
   private int eatTicksRemaining;
   private int eatCooldownTicks;
   private int pendingCheapBlocksNeeded;
   private long cheapBlockRequestExpireTick;
   private BlockPos activeWorldTarget;
   private int activeWorldTargetHoldTicks;
   private Vec3 activePathLookTarget;
   private BlockPos activeFurnacePos;
   private int furnaceWaitTicks;
   private int chestCooldownTicks;
   private int craftCooldownTicks;
   private int gatherCooldownTicks;
   private int roamPauseTicks;
   private BlockPos currentRoamTarget;
   private String activeTaskId = "idle";
   private boolean pathingBusy;
   private BlockPos testMoveGoal;
   private java.util.UUID testReporterId;
   private long testExpireTick;
   private int testGoalToleranceSq = 2;
   private final java.util.ArrayDeque<BlockPos> testBreakQueue = new java.util.ArrayDeque<>();

   private final Map<BlockPos, Long> blacklistedBlocks = new HashMap<>();
   private final Map<Long, Long> blacklistedEdges = new HashMap<>();
   private final Map<java.util.UUID, Long> blacklistedCombatTargets = new HashMap<>();

   // Situational memory ("Context")
   private final Deque<CrossedObstacle> crossedObstacles = new ArrayDeque<>();
   private BlockPos postObstacleAnchor;
   private long postObstacleAnchorExpireTick;
   private boolean mountainProtected;
   private int mountainAnchorY = Integer.MIN_VALUE;
   private Vec3 lastObservedMasterPos;
   private int masterStillTicks;
   private String memoryFocus = "idle";
   private BlockPos recentThreatAnchor;
   private long threatMemoryExpireTick;
   private long activelyChasedUntilTick;

   public float hunger() {
      return this.hunger;
   }

   public void setHunger(float hunger) {
      this.hunger = Math.max(0.0F, Math.min(MAX_HUNGER, hunger));
   }

   public float saturation() {
      return this.saturation;
   }

   public void setSaturation(float saturation) {
      this.saturation = Math.max(0.0F, Math.min(MAX_HUNGER, saturation));
   }

   public void consumeEnergy(float amount) {
      if (this.saturation > 0.0F) {
         float fromSat = Math.min(this.saturation, amount);
         this.saturation -= fromSat;
         amount -= fromSat;
      }
      if (amount > 0.0F) {
         this.hunger = Math.max(0.0F, this.hunger - amount);
      }
   }

   public void addNutrition(int nutrition, float saturationModifier) {
      this.hunger = Math.min(MAX_HUNGER, this.hunger + nutrition);
      float addedSat = nutrition * saturationModifier * 2.0F;
      this.saturation = Math.min(this.hunger, this.saturation + addedSat);
   }

   public float exhaustion() {
      return this.exhaustion;
   }

   public void addExhaustion(float amount) {
      if (amount > 0.0F) {
         this.exhaustion = Math.min(40.0F, this.exhaustion + amount);
      }
   }

   public boolean isVisualEating() {
      return this.visualEating;
   }

   public void setVisualEating(boolean visualEating) {
      this.visualEating = visualEating;
   }

   /**
    * Vanilla player food simulation (FoodData.tick): actions add exhaustion, every 4 exhaustion
    * drains one saturation point (or one hunger point when saturation is empty). Health only
    * regenerates while hunger is high enough: fast regeneration on a full bar with saturation,
    * slow regeneration at 18+, and starvation damage when the bar is empty.
    */
   public void tickFood(ServerLevel level, GirlEntity girl) {
      // --- Action-based exhaustion, matching FoodConstants rates ---
      double dx = girl.getX() - girl.xo;
      double dz = girl.getZ() - girl.zo;
      double moved = Math.sqrt(dx * dx + dz * dz);
      if (moved > 1.0E-4) {
         if (girl.isSwimming() || girl.isInWater()) {
            this.addExhaustion((float)(moved * 0.01));
         } else if (girl.isSprinting()) {
            this.addExhaustion((float)(moved * 0.1));
         }
      }
      boolean onGround = girl.onGround();
      if (this.prevOnGround && !onGround && girl.getDeltaMovement().y > 0.05 && !girl.isInWater()) {
         this.addExhaustion(girl.isSprinting() ? 0.2F : 0.05F);
      }
      this.prevOnGround = onGround;

      // --- Exhaustion drop: each 4.0 points consumes saturation first, then hunger ---
      if (this.exhaustion > 4.0F) {
         this.exhaustion -= 4.0F;
         if (this.saturation > 0.0F) {
            this.saturation = Math.max(0.0F, this.saturation - 1.0F);
         } else {
            this.hunger = Math.max(0.0F, this.hunger - 1.0F);
         }
      }

      // --- Health regeneration exactly like a player ---
      boolean injured = girl.getHealth() < girl.getMaxHealth();
      if (injured) {
         if (this.saturation > 0.0F && this.hunger >= MAX_HUNGER) {
            this.foodRegenTicks++;
            if (this.foodRegenTicks >= 10) {
               float healAmount = Math.min(this.saturation, 6.0F);
               girl.heal(healAmount / 6.0F);
               this.addExhaustion(healAmount);
               this.spawnRegenParticle(level, girl);
               this.foodRegenTicks = 0;
            }
         } else if (this.hunger >= 18.0F) {
            this.foodRegenTicks++;
            if (this.foodRegenTicks >= 80) {
               girl.heal(1.0F);
               this.addExhaustion(6.0F);
               this.spawnRegenParticle(level, girl);
               this.foodRegenTicks = 0;
            }
         } else {
            this.foodRegenTicks = 0;
         }
      } else {
         this.foodRegenTicks = 0;
      }

      // --- Starvation: empty bar slowly damages, but never kills the companion outright ---
      if (this.hunger <= 0.0F) {
         this.starvationTicks++;
         if (this.starvationTicks >= 80) {
            if (girl.getHealth() > 1.0F) {
               girl.hurtServer(level, level.damageSources().starve(), 1.0F);
            }
            this.starvationTicks = 0;
         }
      } else {
         this.starvationTicks = 0;
      }
   }

   private void spawnRegenParticle(ServerLevel level, GirlEntity girl) {
      level.sendParticles(
         ParticleTypes.HEART,
         girl.getX(),
         girl.getY() + 1.0 + girl.getRandom().nextDouble(),
         girl.getZ(),
         1,
         0.6,
         0.6,
         0.6,
          girl.getRandom().nextGaussian()
      );
   }

   public boolean isHungry() {
      return this.hunger <= HUNGRY_THRESHOLD;
   }

   public boolean isCriticallyHungry() {
      return this.hunger <= CRITICAL_HUNGER_THRESHOLD;
   }

   public int eatTicksRemaining() {
      return this.eatTicksRemaining;
   }

   public void setEatTicksRemaining(int eatTicksRemaining) {
      this.eatTicksRemaining = Math.max(0, eatTicksRemaining);
   }

   public int eatCooldownTicks() {
      return this.eatCooldownTicks;
   }

   public void setEatCooldownTicks(int eatCooldownTicks) {
      this.eatCooldownTicks = Math.max(0, eatCooldownTicks);
   }

   public void requestCheapBlocks(int count, long gameTime) {
      this.pendingCheapBlocksNeeded = Math.max(this.pendingCheapBlocksNeeded, count);
      this.cheapBlockRequestExpireTick = gameTime + 320L;
   }

   public int pendingCheapBlocksNeeded(long gameTime) {
      if (gameTime > this.cheapBlockRequestExpireTick) {
         this.pendingCheapBlocksNeeded = 0;
      }
      return this.pendingCheapBlocksNeeded;
   }

   public void clearCheapBlockRequest() {
      this.pendingCheapBlocksNeeded = 0;
   }

   public BlockPos activeWorldTarget() {
      return this.activeWorldTarget;
   }

   public void setActiveWorldTarget(BlockPos pos) {
      this.activeWorldTarget = pos;
      this.activeWorldTargetHoldTicks = pos != null ? Math.max(this.activeWorldTargetHoldTicks, 2) : 0;
   }

   public void setWorldTargetWithHold(BlockPos pos, int holdTicks) {
      this.activeWorldTarget = pos != null ? pos.immutable() : null;
      this.activeWorldTargetHoldTicks = pos != null ? Math.max(1, holdTicks) : 0;
   }

   public void releaseWorldTargetIfExpired() {
      if (this.activeWorldTargetHoldTicks <= 0) {
         this.activeWorldTarget = null;
      }
   }

   public Vec3 activePathLookTarget() {
      return this.activePathLookTarget;
   }

   public void setActivePathLookTarget(Vec3 target) {
      this.activePathLookTarget = target;
   }

   public BlockPos activeFurnacePos() {
      return this.activeFurnacePos;
   }

   public void setActiveFurnacePos(BlockPos activeFurnacePos) {
      this.activeFurnacePos = activeFurnacePos;
   }

   public int furnaceWaitTicks() {
      return this.furnaceWaitTicks;
   }

   public void setFurnaceWaitTicks(int furnaceWaitTicks) {
      this.furnaceWaitTicks = Math.max(0, furnaceWaitTicks);
   }

   public int chestCooldownTicks() {
      return this.chestCooldownTicks;
   }

   public void setChestCooldownTicks(int ticks) {
      this.chestCooldownTicks = Math.max(0, ticks);
   }

   public int craftCooldownTicks() {
      return this.craftCooldownTicks;
   }

   public void setCraftCooldownTicks(int ticks) {
      this.craftCooldownTicks = Math.max(0, ticks);
   }

   public int gatherCooldownTicks() {
      return this.gatherCooldownTicks;
   }

   public void setGatherCooldownTicks(int ticks) {
      this.gatherCooldownTicks = Math.max(0, ticks);
   }

   public int roamPauseTicks() {
      return this.roamPauseTicks;
   }

   public void setRoamPauseTicks(int ticks) {
      this.roamPauseTicks = Math.max(0, ticks);
   }

   public BlockPos currentRoamTarget() {
      return this.currentRoamTarget;
   }

   public void setCurrentRoamTarget(BlockPos pos) {
      this.currentRoamTarget = pos;
   }

   public String activeTaskId() {
      return this.activeTaskId;
   }

   public void setActiveTaskId(String activeTaskId) {
      this.activeTaskId = activeTaskId == null ? "idle" : activeTaskId;
   }

   public boolean isPathingBusy() {
      return this.pathingBusy;
   }

   public void setPathingBusy(boolean pathingBusy) {
      this.pathingBusy = pathingBusy;
   }

   public void startTestMoveGoal(BlockPos goal, int toleranceSq, java.util.UUID reporterId, long expireTick) {
      this.testMoveGoal = goal;
      this.testGoalToleranceSq = toleranceSq;
      this.testReporterId = reporterId;
      this.testExpireTick = expireTick;
      this.testBreakQueue.clear();
   }

   public void startTestBreakQueue(java.util.List<BlockPos> targets, java.util.UUID reporterId, long expireTick) {
      this.testBreakQueue.clear();
      this.testBreakQueue.addAll(targets);
      this.testMoveGoal = null;
      this.testReporterId = reporterId;
      this.testExpireTick = expireTick;
   }

   public BlockPos testMoveGoal(long currentTick) {
      if (this.testMoveGoal != null && currentTick > this.testExpireTick) {
         this.clearTestDirective();
      }
      return this.testMoveGoal;
   }

   public int testGoalToleranceSq() {
      return this.testGoalToleranceSq;
   }

   public java.util.ArrayDeque<BlockPos> testBreakQueue(long currentTick) {
      if (!this.testBreakQueue.isEmpty() && currentTick > this.testExpireTick) {
         this.clearTestDirective();
      }
      return this.testBreakQueue;
   }

   public java.util.UUID testReporterId() {
      return this.testReporterId;
   }

   public void clearTestDirective() {
      this.testMoveGoal = null;
      this.testBreakQueue.clear();
      this.testReporterId = null;
      this.testExpireTick = 0L;
   }

   public void blacklistBlock(BlockPos pos, long currentTick, int durationTicks) {
      if (pos != null) {
         this.blacklistedBlocks.put(pos.immutable(), currentTick + durationTicks);
      }
   }

   public boolean isBlockBlacklisted(BlockPos pos, long currentTick) {
      Long until = this.blacklistedBlocks.get(pos);
      if (until == null) {
         return false;
      }
      if (currentTick >= until) {
         this.blacklistedBlocks.remove(pos);
         return false;
      }
      return true;
   }

   public void blacklistEdge(BlockPos from, BlockPos to, long currentTick, int durationTicks) {
      long key = edgeKey(from, to);
      this.blacklistedEdges.put(key, currentTick + durationTicks);
   }

   public boolean isEdgeBlacklisted(BlockPos from, BlockPos to, long currentTick) {
      long key = edgeKey(from, to);
      Long until = this.blacklistedEdges.get(key);
      if (until == null) {
         return false;
      }
      if (currentTick >= until) {
         this.blacklistedEdges.remove(key);
         return false;
      }
      return true;
   }

   public void blacklistTarget(java.util.UUID targetId, long currentTick, int durationTicks) {
      if (targetId != null) {
         this.blacklistedCombatTargets.put(targetId, currentTick + durationTicks);
      }
   }

   public boolean isTargetBlacklisted(java.util.UUID targetId, long currentTick) {
      if (targetId == null) {
         return false;
      }
      Long until = this.blacklistedCombatTargets.get(targetId);
      if (until == null) {
         return false;
      }
      if (currentTick >= until) {
         this.blacklistedCombatTargets.remove(targetId);
         return false;
      }
      return true;
   }

   public void tickCooldowns(long currentTick) {
      if (this.activeWorldTargetHoldTicks > 0) {
         this.activeWorldTargetHoldTicks--;
         if (this.activeWorldTargetHoldTicks == 0) {
            this.activeWorldTarget = null;
         }
      }
      if (this.eatCooldownTicks > 0) {
         this.eatCooldownTicks--;
      }
      if (this.chestCooldownTicks > 0) {
         this.chestCooldownTicks--;
      }
      if (this.craftCooldownTicks > 0) {
         this.craftCooldownTicks--;
      }
      if (this.gatherCooldownTicks > 0) {
         this.gatherCooldownTicks--;
      }
      if (this.roamPauseTicks > 0) {
         this.roamPauseTicks--;
      }
      if (currentTick % 100L == 0L) {
         pruneExpired(this.blacklistedBlocks, currentTick);
         pruneExpired(this.blacklistedEdges, currentTick);
         pruneExpired(this.blacklistedCombatTargets, currentTick);
         while (!this.crossedObstacles.isEmpty() && currentTick >= this.crossedObstacles.peekFirst().expireTick()) {
            this.crossedObstacles.pollFirst();
         }
         if (currentTick >= this.postObstacleAnchorExpireTick) {
            this.postObstacleAnchor = null;
         }
      }
   }

   public void recordObstacleCrossed(BlockPos from, BlockPos to, MoveType moveType, long currentTick) {
      if (from == null || to == null || moveType == null) {
         return;
      }
      if (moveType == MoveType.PARKOUR_JUMP
         || moveType == MoveType.BRIDGE
         || moveType == MoveType.PILLAR_UP
         || moveType == MoveType.MINE_THROUGH
         || moveType == MoveType.CLIMB) {
         if (this.crossedObstacles.size() >= 8) {
            this.crossedObstacles.pollFirst();
         }
         this.crossedObstacles.addLast(new CrossedObstacle(from.immutable(), to.immutable(), moveType, currentTick + 500L));
         this.postObstacleAnchor = to.immutable();
         this.postObstacleAnchorExpireTick = currentTick + 500L;
         this.memoryFocus = "crossed_" + moveType.name().toLowerCase();
      }
   }

   public BlockPos postObstacleAnchor(long currentTick) {
      if (this.postObstacleAnchor != null && currentTick >= this.postObstacleAnchorExpireTick) {
         this.postObstacleAnchor = null;
      }
      return this.postObstacleAnchor;
   }

   public boolean wouldBacktrackOverCrossedObstacle(BlockPos candidate, Player master, long currentTick) {
      if (candidate == null || this.crossedObstacles.isEmpty()) {
         return false;
      }
      for (CrossedObstacle obs : this.crossedObstacles) {
         if (currentTick >= obs.expireTick()) {
            continue;
         }
         // If master is already back on the 'from' side, allow crossing back to follow master
         if (master != null && master.blockPosition().distSqr(obs.from()) + 4.0 < master.blockPosition().distSqr(obs.to())) {
            continue;
         }
         double distFromTo = obs.from().distSqr(obs.to());
         if (distFromTo < 2.0) {
            continue;
         }
         // Reject roam candidates clearly on the previous side of a recently cleared barrier
         double dCandFrom = candidate.distSqr(obs.from());
         double dCandTo = candidate.distSqr(obs.to());
         if (dCandFrom < dCandTo && candidate.distSqr(obs.to()) <= 28.0 * 28.0) {
            return true;
         }
      }
      return false;
   }

   public void updateElevationAndMasterMemory(int girlY, Player master, VisorSnapshot visor) {
      if (master != null && master.isAlive()) {
         Vec3 mPos = master.position();
         if (this.lastObservedMasterPos != null && this.lastObservedMasterPos.distanceToSqr(mPos) < 0.025) {
            this.masterStillTicks = Math.min(1200, this.masterStillTicks + 1);
         } else {
            this.masterStillTicks = 0;
         }
         this.lastObservedMasterPos = mPos;

         int masterY = master.getBlockY();
         if (visor != null && (visor.highGround() || visor.cliffEdge()) && Math.abs(girlY - masterY) <= 4) {
            this.mountainProtected = true;
            this.mountainAnchorY = Math.max(this.mountainAnchorY, Math.min(girlY, masterY) - 2);
            this.memoryFocus = "high_ground_with_master";
         } else if (this.mountainProtected && masterY < this.mountainAnchorY - 2) {
            // Master genuinely descended from the mountain; release elevation lock smoothly
            this.mountainProtected = false;
            this.mountainAnchorY = Integer.MIN_VALUE;
         }
      } else {
         this.masterStillTicks = 0;
         if (visor != null && visor.highGround()) {
            this.mountainProtected = true;
            this.mountainAnchorY = Math.max(this.mountainAnchorY, girlY - 2);
         } else if (visor != null && !visor.highGround() && !visor.cliffEdge()) {
            this.mountainProtected = false;
            this.mountainAnchorY = Integer.MIN_VALUE;
         }
      }
   }

   public boolean isElevationSafeForRoam(BlockPos candidate, int girlY, Player master, VisorSnapshot visor) {
      if (candidate == null) {
         return false;
      }
      int dropFromGirl = girlY - candidate.getY();
      if (this.mountainProtected && this.mountainAnchorY != Integer.MIN_VALUE && candidate.getY() < this.mountainAnchorY) {
         return false;
      }
      if (visor != null && (visor.highGround() || visor.cliffEdge()) && dropFromGirl > 2) {
         if (master == null || master.getBlockY() >= girlY - 2) {
            return false;
         }
      }
      return true;
   }

   public boolean isMountainProtected() {
      return this.mountainProtected;
   }

   public boolean isMasterIdle() {
      return this.masterStillTicks >= 25;
   }

   public int masterStillTicks() {
      return this.masterStillTicks;
   }

   public String memoryFocus() {
      return this.memoryFocus;
   }

   public void setMemoryFocus(String memoryFocus) {
      if (memoryFocus != null) {
         this.memoryFocus = memoryFocus;
      }
   }

   public void recordThreatZone(BlockPos pos, long expireTick) {
      if (pos != null) {
         this.recentThreatAnchor = pos.immutable();
         this.threatMemoryExpireTick = Math.max(this.threatMemoryExpireTick, expireTick);
      }
   }

   public boolean hasActiveThreatMemory(long currentTick) {
      return this.recentThreatAnchor != null && currentTick < this.threatMemoryExpireTick;
   }

   public boolean isNearRecentThreat(BlockPos candidate, long currentTick) {
      if (candidate == null || !this.hasActiveThreatMemory(currentTick)) {
         return false;
      }
      return candidate.distSqr(this.recentThreatAnchor) <= 14.0 * 14.0;
   }

   public void markActivelyChased(long expireTick) {
      this.activelyChasedUntilTick = Math.max(this.activelyChasedUntilTick, expireTick);
   }

   public void clearActivelyChased() {
      this.activelyChasedUntilTick = 0L;
   }

   public boolean isActivelyChased(long currentTick) {
      return currentTick < this.activelyChasedUntilTick;
   }

   public boolean isSafeToHeal(GirlEntity girl, long currentTick) {
      if (girl == null || this.isActivelyChased(currentTick)) {
         return false;
      }
      var target = girl.getTarget();
      if (target != null && target.isAlive() && girl.distanceToSqr(target) <= 12.0 * 12.0 && girl.getSensing().hasLineOfSight(target)) {
         return false;
      }
      if (girl.level() instanceof ServerLevel level) {
         List<Monster> nearby = level.getEntitiesOfClass(
            Monster.class,
            girl.getBoundingBox().inflate(10.0, 4.0, 10.0)
         );
         for (Monster mob : nearby) {
            if (!mob.isAlive() || mob.isRemoved()) {
               continue;
            }
            double d2 = girl.distanceToSqr(mob);
            boolean targetingHer = mob.getTarget() == girl;
            boolean closeDanger = d2 <= 6.5 * 6.5;
            if ((targetingHer || closeDanger) && d2 <= 10.5 * 10.5 && girl.getSensing().hasLineOfSight(mob)) {
               return false;
            }
         }
      }
      return true;
   }

   private static <K> void pruneExpired(Map<K, Long> map, long currentTick) {
      Iterator<Map.Entry<K, Long>> it = map.entrySet().iterator();
      while (it.hasNext()) {
         if (currentTick >= it.next().getValue()) {
            it.remove();
         }
      }
   }

   private static long edgeKey(BlockPos from, BlockPos to) {
      return (from.asLong() * 0x9E3779B97F4A7C15L) ^ Long.rotateLeft(to.asLong(), 27);
   }

   public void save(ValueOutput output) {
      output.putFloat("AiHunger", this.hunger);
      output.putFloat("AiSaturation", this.saturation);
      if (this.activeFurnacePos != null) {
         output.store("AiFurnacePos", BlockPos.CODEC, this.activeFurnacePos);
      }
   }

   public void load(ValueInput input) {
      this.setHunger(input.getFloatOr("AiHunger", MAX_HUNGER));
      this.setSaturation(input.getFloatOr("AiSaturation", 5.0F));
      this.activeFurnacePos = input.read("AiFurnacePos", BlockPos.CODEC).orElse(null);
   }
}
