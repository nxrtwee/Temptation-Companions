package com.nxrtweetg.sexmod.girls.ai.dialogue;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.look.GirlGazeDirector;
import com.nxrtweetg.sexmod.girls.ai.visor.GirlVisor;
import com.nxrtweetg.sexmod.girls.ai.visor.TerrainFeature;
import com.nxrtweetg.sexmod.girls.ai.visor.VisorSnapshot;
import com.nxrtweetg.sexmod.network.CompanionNotify;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Smart Visor-driven contextual ambient dialogue & physical Stop-and-Look director.
 * Emulates lively, context-aware companion chatter without bundling a local LLM.
 *
 * Currently enabled for ambient chatter only on companions with a dedicated JSON pack
 * (i.e. {@code jenny}); command replies gracefully fall back to lang keys for everyone else.
 */
public final class GirlDialogueController {
   private static final int EVAL_INTERVAL_TICKS = 20;
   private static final int PROP_SCAN_INTERVAL_TICKS = 60;
   private static final double AUDIENCE_RANGE_SQR = 18.0 * 18.0;
   private static final long PARTY_AMBIENT_GAP_TICKS = 260L; // ~13s minimum gap across multiple companions
   private static final Map<java.util.UUID, Long> LAST_PARTY_AMBIENT_TICK = new java.util.concurrent.ConcurrentHashMap<>();

   private final GirlEntity girl;
   private final GirlAiContext context;
   private final GirlVisor visor;
   private final GirlGazeDirector gazeDirector;
   private final String characterId;
   private final boolean ambientEnabled;

   private final Map<String, Long> categoryCooldownUntil = new HashMap<>();
   private long globalCooldownUntil;
   private long nextEvalTick;
   private long nextPropScanTick;

   // State transition tracking
   private boolean wasRaining;
   private boolean wasThundering;
   private boolean wasInsideCave;
   private boolean wasInCombat;
   private String lastBiomeId = "";
   private String lastStructureKind = "";
   private long lastPlayerSeenTick = -10000L;
   private boolean initialized;

   public GirlDialogueController(GirlEntity girl, GirlAiContext context, GirlVisor visor, GirlGazeDirector gazeDirector) {
      this.girl = girl;
      this.context = context;
      this.visor = visor;
      this.gazeDirector = gazeDirector;
      this.characterId = BuiltInRegistries.ENTITY_TYPE.getKey(girl.getType()).getPath();
      this.ambientEnabled = DialogueLibrary.hasAmbientPack(this.characterId);
   }

   public String characterId() {
      return this.characterId;
   }

   /**
    * Speaks a varied command response from the character's JSON library when available,
    * falling back cleanly to the provided translation key for characters without a pack yet.
    */
   public void speakCommandReply(ServerPlayer player, String category, String fallbackKey, String fallbackArg) {
      if (player == null) {
         return;
      }
      if (this.ambientEnabled) {
         String line = DialogueLibrary.pickLine(
            this.characterId,
            CompanionNotify.playerLang(player),
            category,
            this.girl.getUUID(),
            player.getName().getString(),
            this.girl.getRandom()
         );
         if (line != null && !line.isEmpty()) {
            CompanionNotify.dialogueText(player, this.girl, line);
            this.globalCooldownUntil = Math.max(this.globalCooldownUntil, this.girl.level().getGameTime() + 180L);
            return;
         }
      }
      CompanionNotify.dialogueKey(player, this.girl, fallbackKey, fallbackArg != null ? fallbackArg : "");
   }

   /**
    * Explicitly triggers a contextual category line + Stop-and-Look gaze (useful for events and testing).
    */
   public boolean tryTriggerCategory(ServerLevel level, ServerPlayer player, String category, Vec3 lookTarget, boolean pauseMove, int holdTicks) {
      String line = DialogueLibrary.pickLine(
         this.characterId,
         CompanionNotify.playerLang(player),
         category,
         this.girl.getUUID(),
         player.getName().getString(),
         this.girl.getRandom()
      );
      if (line == null || line.isEmpty()) {
         return false;
      }
      CompanionNotify.dialogueText(player, this.girl, line);
      if (lookTarget != null) {
         this.gazeDirector.focusReaction(lookTarget, holdTicks, pauseMove);
      }
      long now = level.getGameTime();
      this.globalCooldownUntil = now + 520L + this.girl.getRandom().nextInt(320);
      this.categoryCooldownUntil.put(category, now + cooldownFor(category));
      return true;
   }

   public void tick(ServerLevel level) {
      if (!this.ambientEnabled || this.girl.hasActiveScene() || this.girl.isDowned() || this.girl.isInteractingWithMenu()) {
         return;
      }
      long now = level.getGameTime();
      if (now < this.nextEvalTick) {
         return;
      }
      this.nextEvalTick = now + EVAL_INTERVAL_TICKS;

      ServerPlayer player = findAudience(level);
      if (player == null) {
         return;
      }

      VisorSnapshot snap = this.visor.snapshot();
      boolean raining = level.isRaining();
      boolean thundering = level.isThundering();
      boolean insideCave = snap.insideCave();
      boolean inCombat = this.girl.getTarget() != null && this.girl.getTarget().isAlive();

      if (!this.initialized) {
         this.wasRaining = raining;
         this.wasThundering = thundering;
         this.wasInsideCave = insideCave;
         this.wasInCombat = inCombat;
         this.lastBiomeId = snap.biomeId();
         this.lastStructureKind = snap.environmentKind().name();
         this.lastPlayerSeenTick = now;
         this.initialized = true;
         // Allow quick welcoming first impression after spawning near player
         this.globalCooldownUntil = now + 80L;
         return;
      }

      // --- 1. Urgent / Combat reactions (bypass global ambient cooldown, respect own cooldown) ---
      float hpRatio = this.girl.getMaxHealth() > 0.0F ? this.girl.getHealth() / this.girl.getMaxHealth() : 1.0F;
      if (hpRatio <= 0.42F && this.isCategoryReady("low_hp", now)) {
         this.tryTriggerCategory(level, player, "low_hp", player.getEyePosition(), false, 40);
         this.recordPrevStates(raining, thundering, insideCave, inCombat, snap, now);
         return;
      }

      if (snap.hasHostilesInSight() && this.isCategoryReady("hostile_spotted", now)) {
         Vec3 threatPos = firstHostileEye(snap);
         this.tryTriggerCategory(level, player, "hostile_spotted", threatPos, false, 35);
         this.recordPrevStates(raining, thundering, insideCave, inCombat, snap, now);
         return;
      }

      if (this.wasInCombat && !inCombat && !snap.hasHostilesInSight() && this.isCategoryReady("combat_victory", now)) {
         this.tryTriggerCategory(level, player, "combat_victory", player.getEyePosition(), true, 55);
         this.recordPrevStates(raining, thundering, insideCave, inCombat, snap, now);
         return;
      }

      // --- 2. Standard ambient reactions gated by global & shared party cooldown ---
      long lastParty = LAST_PARTY_AMBIENT_TICK.getOrDefault(player.getUUID(), -10000L);
      if (now >= this.globalCooldownUntil && (now - lastParty >= PARTY_AMBIENT_GAP_TICKS) && !inCombat) {
         boolean spoke = this.evaluateAmbient(level, player, snap, raining, thundering, insideCave, now);
         if (spoke) {
            LAST_PARTY_AMBIENT_TICK.put(player.getUUID(), now);
         } else if (now >= this.nextPropScanTick) {
            this.nextPropScanTick = now + PROP_SCAN_INTERVAL_TICKS;
            this.evaluateNearbyPropsAndLife(level, player, now);
         }
      }

      this.recordPrevStates(raining, thundering, insideCave, inCombat, snap, now);
   }

   private boolean evaluateAmbient(
      ServerLevel level, ServerPlayer player, VisorSnapshot snap,
      boolean raining, boolean thundering, boolean insideCave, long now
   ) {
      // Greeting after being apart for > 2.5 min
      if (now - this.lastPlayerSeenTick > 3000L && this.girl.distanceToSqr(player) <= 36.0 && this.isCategoryReady("greeting", now)) {
         return this.tryTriggerCategory(level, player, "greeting", player.getEyePosition(), true, 60);
      }

      // Weather transitions (gentle horizon glances so head pitch stays natural for rig geometry)
      if (thundering && !this.wasThundering && this.isCategoryReady("storm_start", now)) {
         return this.tryTriggerCategory(level, player, "storm_start", skyLook(this.girl, 8.0, 2.4, 20.0), true, 65);
      }
      if (raining && !this.wasRaining && !thundering && this.isCategoryReady("rain_start", now)) {
         return this.tryTriggerCategory(level, player, "rain_start", skyLook(this.girl, 6.0, 2.0, 20.0), true, 60);
      }
      if (!raining && this.wasRaining && level.canSeeSky(this.girl.blockPosition()) && this.isCategoryReady("clear_after_rain", now)) {
         return this.tryTriggerCategory(level, player, "clear_after_rain", skyLook(this.girl, 16.0, 2.2, 16.0), true, 65);
      }

      // Cave transitions
      if (insideCave && !this.wasInsideCave && this.isCategoryReady("cave_enter", now)) {
         return this.tryTriggerCategory(level, player, "cave_enter", forwardLook(this.girl, 12.0, -0.2), true, 65);
      }
      if (!insideCave && this.wasInsideCave && this.isCategoryReady("cave_exit", now)) {
         return this.tryTriggerCategory(level, player, "cave_exit", skyLook(this.girl, 16.0, 1.8, 0.0), true, 65);
      }

      // Structure / Village discovery (physically stops and looks at village/ruin!)
      String structKind = snap.environmentKind().name();
      if (!structKind.equals(this.lastStructureKind)) {
         if (snap.environmentKind() == TerrainFeature.EnvironmentKind.VILLAGE && this.isCategoryReady("village", now)) {
            Vec3 target = snap.nearestStructurePos() != null
               ? Vec3.atCenterOf(snap.nearestStructurePos()).add(0, 2.0, 0)
               : snap.interestLookPoint();
            return this.tryTriggerCategory(level, player, "village", target, true, 75);
         }
         if ((snap.environmentKind() == TerrainFeature.EnvironmentKind.OUTPOST
            || snap.environmentKind() == TerrainFeature.EnvironmentKind.RUIN)
            && this.isCategoryReady("structure_danger", now)) {
            Vec3 target = snap.nearestStructurePos() != null
               ? Vec3.atCenterOf(snap.nearestStructurePos()).add(0, 2.0, 0)
               : snap.interestLookPoint();
            return this.tryTriggerCategory(level, player, "structure_danger", target, true, 70);
         }
      }

      // Scenic Sunset / Sunrise / Night / Morning / Noon (subtle horizon glances <= ~8 deg up!)
      boolean outdoors = !insideCave && level.canSeeSky(this.girl.blockPosition());
      if (outdoors && !raining) {
         long tod = level.getOverworldClockTime() % 24000L;
         if (tod >= 11900L && tod <= 13700L && this.isCategoryReady("sunset", now)) {
            return this.tryTriggerCategory(level, player, "sunset", this.girl.getEyePosition().add(-26.0, 2.8, 0.0), true, 80);
         }
         if ((tod >= 22700L || tod <= 1150L) && this.isCategoryReady("sunrise", now)) {
            return this.tryTriggerCategory(level, player, "sunrise", this.girl.getEyePosition().add(26.0, 2.8, 0.0), true, 75);
         }
         if (tod >= 14000L && tod <= 22000L && this.isCategoryReady("night", now)) {
            return this.tryTriggerCategory(level, player, "night", this.girl.getEyePosition().add(10.0, 3.0, 22.0), true, 65);
         }
         if (tod > 1150L && tod <= 4800L && this.isCategoryReady("morning", now)) {
            return this.tryTriggerCategory(level, player, "morning", this.girl.getEyePosition().add(22.0, 2.4, 8.0), true, 60);
         }
         if (tod >= 5200L && tod <= 7600L && this.isCategoryReady("noon", now)) {
            return this.tryTriggerCategory(level, player, "noon", forwardLook(this.girl, 20.0, 1.8), false, 50);
         }
      }

      // High ground / mountain vista
      if ((snap.highGround() || snap.cliffEdge()) && outdoors && this.isCategoryReady("mountain_vista", now)) {
         Vec3 vista = snap.safeDescentPos() != null
            ? Vec3.atCenterOf(snap.safeDescentPos()).add(0, 1.0, 0)
            : forwardLook(this.girl, 18.0, -1.5);
         return this.tryTriggerCategory(level, player, "mountain_vista", vista, true, 72);
      }

      // Biome entry remark
      String biomeCat = mapBiomeCategory(snap.biomeId());
      if (biomeCat != null && !snap.biomeId().equals(this.lastBiomeId) && this.isCategoryReady(biomeCat, now)) {
         return this.tryTriggerCategory(level, player, biomeCat, snap.interestLookPoint(), true, 65);
      }

      // Companion hunger
      if (this.context.isHungry() && this.isCategoryReady("hungry", now)) {
         return this.tryTriggerCategory(level, player, "hungry", player.getEyePosition(), true, 55);
      }

      // Idle together with player
      if (this.context.masterStillTicks() > 420 && this.girl.distanceToSqr(player) <= 49.0 && this.isCategoryReady("idle_player", now)) {
         return this.tryTriggerCategory(level, player, "idle_player", player.getEyePosition(), true, 65);
      }

      return false;
   }

   private void evaluateNearbyPropsAndLife(ServerLevel level, ServerPlayer player, long now) {
      BlockPos origin = this.girl.blockPosition();

      // Campfire warmth remark
      if (this.isCategoryReady("campfire", now)) {
         BlockPos fire = findNearbyBlock(level, origin, 7, 3, state ->
            (state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE))
               && state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT));
         if (fire != null) {
            if (this.tryTriggerCategory(level, player, "campfire", Vec3.atCenterOf(fire).add(0, 0.35, 0), true, 70)) {
               LAST_PARTY_AMBIENT_TICK.put(player.getUUID(), now);
            }
            return;
         }
      }

      // Nearby friendly animals
      if (this.isCategoryReady("animals", now)) {
         List<Animal> animals = level.getEntitiesOfClass(Animal.class, this.girl.getBoundingBox().inflate(9.0, 3.0, 9.0), Animal::isAlive);
         if (!animals.isEmpty()) {
            Animal a = animals.get(this.girl.getRandom().nextInt(animals.size()));
            if (this.tryTriggerCategory(level, player, "animals", a.getEyePosition(), true, 65)) {
               LAST_PARTY_AMBIENT_TICK.put(player.getUUID(), now);
            }
            return;
         }
      }

      // Nearby flowers
      if (this.isCategoryReady("flowers", now)) {
         BlockPos flower = findNearbyBlock(level, origin, 6, 2, state -> state.is(BlockTags.FLOWERS));
         if (flower != null) {
            if (this.tryTriggerCategory(level, player, "flowers", Vec3.atCenterOf(flower), true, 65)) {
               LAST_PARTY_AMBIENT_TICK.put(player.getUUID(), now);
            }
            return;
         }
      }

      // Nearby villagers (even outside generated village center bounds)
      if (this.isCategoryReady("village", now)) {
         List<Villager> villagers = level.getEntitiesOfClass(Villager.class, this.girl.getBoundingBox().inflate(12.0, 4.0, 12.0), LivingEntity::isAlive);
         if (!villagers.isEmpty()) {
            if (this.tryTriggerCategory(level, player, "village", villagers.get(0).getEyePosition(), true, 70)) {
               LAST_PARTY_AMBIENT_TICK.put(player.getUUID(), now);
            }
         }
      }
   }

   private void recordPrevStates(boolean raining, boolean thundering, boolean insideCave, boolean inCombat, VisorSnapshot snap, long now) {
      this.wasRaining = raining;
      this.wasThundering = thundering;
      this.wasInsideCave = insideCave;
      this.wasInCombat = inCombat;
      this.lastBiomeId = snap.biomeId();
      this.lastStructureKind = snap.environmentKind().name();
      this.lastPlayerSeenTick = now;
   }

   private boolean isCategoryReady(String category, long now) {
      return now >= this.categoryCooldownUntil.getOrDefault(category, 0L);
   }

   private ServerPlayer findAudience(ServerLevel level) {
      if (this.girl.master() instanceof ServerPlayer sp && sp.level() == level && sp.distanceToSqr(this.girl) <= AUDIENCE_RANGE_SQR) {
         return sp;
      }
      ServerPlayer closest = null;
      double bestSq = AUDIENCE_RANGE_SQR;
      for (ServerPlayer p : level.players()) {
         if (p.isSpectator()) {
            continue;
         }
         double dSq = p.distanceToSqr(this.girl);
         if (dSq < bestSq) {
            bestSq = dSq;
            closest = p;
         }
      }
      return closest;
   }

   private static Vec3 firstHostileEye(VisorSnapshot snap) {
      for (TerrainFeature.VisibleEntity e : snap.visibleEntities()) {
         if (e.hostile() && e.clearLineOfSight() && e.entity().isAlive()) {
            return e.entity().getEyePosition();
         }
      }
      return null;
   }

   private static Vec3 skyLook(GirlEntity girl, double dx, double dy, double dz) {
      return girl.getEyePosition().add(dx, dy, dz);
   }

   private static Vec3 forwardLook(GirlEntity girl, double dist, double dy) {
      double rad = Math.toRadians(girl.yBodyRot);
      return girl.getEyePosition().add(-Math.sin(rad) * dist, dy, Math.cos(rad) * dist);
   }

   private static BlockPos findNearbyBlock(ServerLevel level, BlockPos origin, int rXZ, int rY, java.util.function.Predicate<BlockState> match) {
      BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();
      BlockPos best = null;
      double bestSq = Double.MAX_VALUE;
      for (int dx = -rXZ; dx <= rXZ; dx += 2) {
         for (int dz = -rXZ; dz <= rXZ; dz += 2) {
            for (int dy = -rY; dy <= rY; dy++) {
               mut.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
               if (!level.isLoaded(mut)) {
                  continue;
               }
               if (match.test(level.getBlockState(mut))) {
                  double dSq = dx * dx + dy * dy + dz * dz;
                  if (dSq < bestSq) {
                     bestSq = dSq;
                     best = mut.immutable();
                  }
               }
            }
         }
      }
      return best;
   }

   private static String mapBiomeCategory(String biomeId) {
      if (biomeId == null || biomeId.isEmpty()) {
         return null;
      }
      String b = biomeId.toLowerCase(Locale.ROOT);
      if (b.contains("cherry")) return "biome_cherry";
      if (b.contains("nether") || b.contains("crimson") || b.contains("warped") || b.contains("basalt") || b.contains("soul_sand")) return "biome_nether";
      if (b.contains("snow") || b.contains("frozen") || b.contains("ice") || b.contains("grove") || b.contains("peaks")) return "biome_snow";
      if (b.contains("desert") || b.contains("badlands")) return "biome_desert";
      if (b.contains("jungle") || b.contains("bamboo")) return "biome_jungle";
      if (b.contains("swamp") || b.contains("mangrove")) return "biome_swamp";
      if (b.contains("ocean") || b.contains("beach") || b.contains("river")) return "biome_ocean";
      if (b.contains("mountain") || b.contains("meadow") || b.contains("windswept") || b.contains("stony")) return "biome_mountain";
      if (b.contains("forest") || b.contains("taiga") || b.contains("birch")) return "biome_forest";
      if (b.contains("plains") || b.contains("savanna") || b.contains("sunflower")) return "biome_plains";
      return null;
   }

   private static long cooldownFor(String category) {
      return switch (category) {
         case "sunset", "sunrise", "morning", "noon", "night" -> 12000L;
         case "rain_start", "storm_start", "clear_after_rain" -> 6000L;
         case "village", "structure_danger" -> 8400L;
         case "cave_enter", "cave_exit", "mountain_vista" -> 6000L;
         case "low_hp" -> 1400L;
         case "hostile_spotted" -> 2200L;
         case "combat_victory" -> 2600L;
         case "hungry" -> 3200L;
         case "greeting" -> 4000L;
         case "idle_player" -> 4200L;
         case "flowers", "campfire", "animals" -> 5200L;
         default -> 7200L; // biomes
      };
   }
}
