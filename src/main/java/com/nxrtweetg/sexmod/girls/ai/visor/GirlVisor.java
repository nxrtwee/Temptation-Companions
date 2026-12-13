package com.nxrtweetg.sexmod.girls.ai.visor;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.navigation.WorldQueryCache;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Environmental perception system ("Visor"):
 * combines server biome &amp; structure metadata with radial terrain mapping and forward-cone
 * raycasts so the companion understands hills, cliff edges, cave mouths, villages, outposts,
 * visible entities, master line-of-sight, and safe downhill descent routes.
 */
public final class GirlVisor {
   private static final int FULL_SCAN_INTERVAL_TICKS = 14;
   private static final int STRUCTURE_SCAN_INTERVAL_TICKS = 70;
   private static final double ENTITY_SIGHT_RADIUS = 16.0;

   private final GirlEntity girl;
   private VisorSnapshot snapshot = VisorSnapshot.EMPTY;
   private long lastScanTick = -100L;
   private long lastStructureTick = -100L;

   private String cachedBiomeId = "minecraft:plains";
   private String cachedStructureId = "";
   private BlockPos cachedStructurePos;

   public GirlVisor(GirlEntity girl) {
      this.girl = girl;
   }

   public VisorSnapshot snapshot() {
      return this.snapshot;
   }

   public void forceRefresh(ServerLevel level) {
      this.lastScanTick = -100L;
      this.lastStructureTick = -100L;
      this.tick(level);
   }

   public void tick(ServerLevel level) {
      long now = level.getGameTime();
      if (now - this.lastScanTick < FULL_SCAN_INTERVAL_TICKS && this.snapshot != VisorSnapshot.EMPTY) {
         return;
      }
      this.lastScanTick = now;

      BlockPos origin = this.girl.blockPosition();
      WorldQueryCache world = new WorldQueryCache(level);

      // 1. Server biome & structure awareness (refreshed periodically with zero chunk-gen stall)
      if (now - this.lastStructureTick >= STRUCTURE_SCAN_INTERVAL_TICKS) {
         this.lastStructureTick = now;
         this.updateBiomeAndStructures(level, origin);
      }

      // 2. Radial topography scan (detects hills, peaks, valleys, cliffs, caves, villages visually)
      int minY = origin.getY();
      int maxY = origin.getY();
      int cliffDropDirs = 0;
      int villageCues = 0;
      int outpostCues = 0;
      int caveRoofHits = 0;
      List<TerrainFeature.LandmarkSpot> landmarks = new ArrayList<>();

      for (int dirIdx = 0; dirIdx < 8; dirIdx++) {
         double ang = dirIdx * (Math.PI / 4.0);
         int dx1 = (int)Math.round(Math.cos(ang));
         int dz1 = (int)Math.round(Math.sin(ang));
         BlockPos nearPos = origin.offset(dx1, 0, dz1);
         if (world.isLoaded(nearPos)) {
            int dropDepth = measureDropDepth(world, nearPos, 5);
            if (dropDepth >= 4) {
               cliffDropDirs++;
            }
         }

         for (int r : new int[]{2, 4, 7}) {
            int sx = origin.getX() + (int)Math.round(Math.cos(ang) * r);
            int sz = origin.getZ() + (int)Math.round(Math.sin(ang) * r);
            BlockPos probe = new BlockPos(sx, origin.getY(), sz);
            if (!world.isLoaded(probe)) {
               continue;
            }
            int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sx, sz);
            if (surfY > -64 && surfY < 320) {
               minY = Math.min(minY, surfY);
               maxY = Math.max(maxY, surfY);
            }

            BlockPos surfPos = new BlockPos(sx, Math.max(level.getMinY() + 1, surfY - 1), sz);
            BlockState surfState = world.state(surfPos);
            BlockState aboveSurf = world.state(surfPos.above());
            if (isVillageVisualCue(surfState) || isVillageVisualCue(aboveSurf)) {
               villageCues++;
               if (landmarks.size() < 6) {
                  landmarks.add(new TerrainFeature.LandmarkSpot(
                     surfPos.above(),
                     TerrainFeature.EnvironmentKind.VILLAGE,
                     Vec3.atCenterOf(surfPos.above()),
                     "village_feature"
                  ));
               }
            }
            if (aboveSurf.is(Blocks.DARK_OAK_FENCE) || aboveSurf.is(Blocks.IRON_BARS) && surfState.is(Blocks.COBBLESTONE)) {
               outpostCues++;
            }

            // Detect cave mouth / stone ceiling along radial ring (supports 2-high tunnels and wider caverns)
            BlockPos eyeBand = new BlockPos(sx, origin.getY() + 1, sz);
            if (!level.canSeeSky(eyeBand) && r <= 7) {
               boolean hasStoneRoof = world.state(eyeBand.above()).is(BlockTags.BASE_STONE_OVERWORLD)
                  || world.state(eyeBand.above(2)).is(BlockTags.BASE_STONE_OVERWORLD)
                  || world.state(eyeBand).is(BlockTags.BASE_STONE_OVERWORLD);
               if (hasStoneRoof) {
                  caveRoofHits++;
                  if (world.isPassable(eyeBand) && r >= 4 && level.canSeeSky(origin.above()) && landmarks.size() < 6) {
                     landmarks.add(new TerrainFeature.LandmarkSpot(
                        eyeBand,
                        TerrainFeature.EnvironmentKind.CAVE_MOUTH,
                        Vec3.atCenterOf(eyeBand),
                        "cave_mouth"
                     ));
                  }
               }
            }
         }
      }

      // 3. Forward gaze cone raycasts: inspect what lies in front of the companion's view
      Vec3 eyePos = this.girl.getEyePosition();
      Vec3 forwardInteresting = null;
      double yawRad = Math.toRadians(this.girl.getYHeadRot() + 90.0F);
      for (double offsetDeg : new double[]{0.0, -24.0, 24.0}) {
         double rayAngle = yawRad + Math.toRadians(offsetDeg);
         Vec3 rayDir = new Vec3(Math.cos(rayAngle), -0.05, Math.sin(rayAngle)).normalize();
         Vec3 end = eyePos.add(rayDir.scale(11.0));
         BlockHitResult hit = level.clip(new ClipContext(eyePos, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, this.girl));
         if (hit.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = hit.getBlockPos();
            BlockState hitState = level.getBlockState(hitPos);
            if (isVillageVisualCue(hitState)) {
               villageCues += 2;
               if (forwardInteresting == null) {
                  forwardInteresting = Vec3.atCenterOf(hitPos);
               }
            } else if (hitState.is(Blocks.CHEST) || hitState.getBlock() instanceof DoorBlock) {
               if (forwardInteresting == null) {
                  forwardInteresting = Vec3.atCenterOf(hitPos);
               }
            }
         }
      }

      // 4. Topography & cave state
      boolean skyVisible = level.canSeeSky(origin.above());
      boolean insideCave = !skyVisible && caveRoofHits >= 3;
      boolean nearCaveMouth = (skyVisible && caveRoofHits >= 2) || (!skyVisible && hasNearbySkyOpening(level, origin));
      boolean highGround = (origin.getY() >= minY + 4 && (maxY - minY) >= 4) || this.cachedBiomeId.contains("mountain") || this.cachedBiomeId.contains("peak") || this.cachedBiomeId.contains("cliff");
      boolean cliffEdge = cliffDropDirs >= 2 || (highGround && cliffDropDirs >= 1);

      TerrainFeature.EnvironmentKind envKind = classifyEnvironment(
         this.cachedBiomeId,
         this.cachedStructureId,
         villageCues,
         outpostCues,
         insideCave,
         nearCaveMouth,
         highGround,
         maxY - minY,
         level,
         origin
      );

      // 5. Find a gentle safe descent step when on cliffs/mountains
      BlockPos safeDescent = (highGround || cliffEdge) ? findSafeDescentStep(level, world, origin) : null;

      // 6. Entity awareness with Visor line-of-sight
      Player master = this.girl.master();
      List<TerrainFeature.VisibleEntity> visible = new ArrayList<>();
      for (LivingEntity e : level.getEntitiesOfClass(
         LivingEntity.class,
         this.girl.getBoundingBox().inflate(ENTITY_SIGHT_RADIUS, 6.0, ENTITY_SIGHT_RADIUS),
         ent -> ent != this.girl && ent.isAlive()
      )) {
         double dSq = this.girl.distanceToSqr(e);
         boolean los = hasEntityLineOfSight(level, this.girl, e);
         boolean hostile = e instanceof Monster;
         boolean villager = e instanceof Villager;
         boolean isMaster = master != null && e.getUUID().equals(master.getUUID());
         visible.add(new TerrainFeature.VisibleEntity(e, hostile, villager, isMaster, dSq, los));
         if (forwardInteresting == null && los && (villager || (hostile && dSq < 12.0 * 12.0)) && this.girl.getRandom().nextFloat() < 0.4F) {
            forwardInteresting = e.getEyePosition();
         }
      }

      boolean masterLos = false;
      boolean obstacleBetweenMaster = false;
      if (master != null && master.level() == level) {
         masterLos = hasEntityLineOfSight(level, this.girl, master);
         obstacleBetweenMaster = detectObstacleBetween(level, world, origin, master.blockPosition());
      }

      if (forwardInteresting == null && !landmarks.isEmpty()) {
         forwardInteresting = landmarks.get(0).lookPoint();
      }

      this.snapshot = new VisorSnapshot(
         now,
         this.cachedBiomeId,
         this.cachedStructureId,
         envKind,
         highGround,
         cliffEdge,
         insideCave,
         nearCaveMouth,
         minY,
         maxY,
         this.cachedStructurePos,
         safeDescent,
         forwardInteresting,
         masterLos,
         obstacleBetweenMaster,
         List.copyOf(visible),
         List.copyOf(landmarks)
      );
   }

   private void updateBiomeAndStructures(ServerLevel level, BlockPos origin) {
      Holder<Biome> biomeHolder = level.getBiome(origin);
      this.cachedBiomeId = biomeHolder.unwrapKey().map(k -> k.identifier().toString()).orElse("minecraft:unknown");

      Registry<Structure> structureRegistry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
      String foundId = "";
      BlockPos foundPos = null;

      // First check active structures intersecting exact block position
      Map<Structure, it.unimi.dsi.fastutil.longs.LongSet> atOrigin = level.structureManager().getAllStructuresAt(origin);
      for (Structure s : atOrigin.keySet()) {
         Identifier key = structureRegistry.getKey(s);
         if (key != null) {
            foundId = key.toString();
            StructureStart start = level.structureManager().getStructureAt(origin, s);
            if (start != null && !start.getPieces().isEmpty()) {
               foundPos = start.getBoundingBox().getCenter();
            } else {
               foundPos = origin;
            }
            break;
         }
      }

      // If not directly inside piece, inspect starts across nearby loaded chunks (radius 2 chunks)
      if (foundId.isEmpty()) {
         int cx0 = origin.getX() >> 4;
         int cz0 = origin.getZ() >> 4;
         double bestSq = Double.MAX_VALUE;
         for (int cx = cx0 - 2; cx <= cx0 + 2; cx++) {
            for (int cz = cz0 - 2; cz <= cz0 + 2; cz++) {
               if (!level.hasChunk(cx, cz)) {
                  continue;
               }
               LevelChunk chunk = level.getChunk(cx, cz);
               for (Map.Entry<Structure, StructureStart> entry : chunk.getAllStarts().entrySet()) {
                  StructureStart start = entry.getValue();
                  if (start == null || start.getPieces().isEmpty()) {
                     continue;
                  }
                  BlockPos center = start.getBoundingBox().getCenter();
                  double dSq = center.distSqr(origin);
                  if (dSq < bestSq && dSq <= 72.0 * 72.0) {
                     Identifier key = structureRegistry.getKey(entry.getKey());
                     if (key != null) {
                        bestSq = dSq;
                        foundId = key.toString();
                        foundPos = center;
                     }
                  }
               }
            }
         }
      }

      this.cachedStructureId = foundId;
      this.cachedStructurePos = foundPos;
   }

   private static TerrainFeature.EnvironmentKind classifyEnvironment(
      String biomeId,
      String structureId,
      int villageCues,
      int outpostCues,
      boolean insideCave,
      boolean nearCaveMouth,
      boolean highGround,
      int reliefSpan,
      ServerLevel level,
      BlockPos origin
   ) {
      if (structureId.contains("village") || villageCues >= 3) {
         return TerrainFeature.EnvironmentKind.VILLAGE;
      }
      if (structureId.contains("outpost") || outpostCues >= 3) {
         return TerrainFeature.EnvironmentKind.OUTPOST;
      }
      if (structureId.contains("ruin") || structureId.contains("monument") || structureId.contains("mansion") || structureId.contains("temple")) {
         return TerrainFeature.EnvironmentKind.RUIN;
      }
      if (insideCave) {
         return TerrainFeature.EnvironmentKind.CAVE_INTERIOR;
      }
      if (nearCaveMouth) {
         return TerrainFeature.EnvironmentKind.CAVE_MOUTH;
      }
      if (highGround && (reliefSpan >= 8 || biomeId.contains("peak") || biomeId.contains("mountain"))) {
         return TerrainFeature.EnvironmentKind.MOUNTAIN_PEAK;
      }
      if (reliefSpan >= 5 || biomeId.contains("hill") || biomeId.contains("windswept")) {
         return TerrainFeature.EnvironmentKind.HILLS;
      }
      if (biomeId.contains("river") || biomeId.contains("beach") || biomeId.contains("ocean")) {
         return TerrainFeature.EnvironmentKind.RIVER_SHORE;
      }
      if (biomeId.contains("forest") || biomeId.contains("taiga") || biomeId.contains("jungle")) {
         return TerrainFeature.EnvironmentKind.FOREST;
      }
      // Fallback check: nearby water shore
      for (Direction d : Direction.Plane.HORIZONTAL) {
         if (level.getFluidState(origin.relative(d, 3).below()).is(FluidTags.WATER)) {
            return TerrainFeature.EnvironmentKind.RIVER_SHORE;
         }
      }
      return TerrainFeature.EnvironmentKind.OPEN_PLAINS;
   }

   private static boolean isVillageVisualCue(BlockState state) {
      if (state.isAir()) {
         return false;
      }
      Block b = state.getBlock();
      return b instanceof BedBlock
         || b == Blocks.BELL
         || b == Blocks.DIRT_PATH
         || b == Blocks.FARMLAND
         || b == Blocks.COMPOSTER
         || b == Blocks.LECTERN
         || b == Blocks.SMOKER
         || b == Blocks.BLAST_FURNACE
         || b == Blocks.HAY_BLOCK;
   }

   private static int measureDropDepth(WorldQueryCache world, BlockPos pos, int maxCheck) {
      for (int d = 1; d <= maxCheck; d++) {
         BlockPos check = pos.below(d);
         if (world.isSolidSupport(check)) {
            return d - 1;
         }
      }
      return maxCheck;
   }

   private static boolean hasNearbySkyOpening(ServerLevel level, BlockPos origin) {
      for (Direction dir : Direction.Plane.HORIZONTAL) {
         if (level.canSeeSky(origin.relative(dir, 3).above())) {
            return true;
         }
      }
      return false;
   }

   private static BlockPos findSafeDescentStep(ServerLevel level, WorldQueryCache world, BlockPos origin) {
      BlockPos best = null;
      double bestScore = Double.MAX_VALUE;
      for (int r = 1; r <= 5; r++) {
         for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos candBase = origin.relative(dir, r);
            for (int dy = -2; dy <= -1; dy++) {
               BlockPos cand = candBase.above(dy);
               if (!world.isLoaded(cand)) {
                  continue;
               }
               if (world.isPassable(cand)
                  && world.isPassable(cand.above())
                  && world.isSolidSupport(cand.below())
                  && !world.hasHazardNearby(cand)) {
                  // Also check midpoint isn't a sheer drop
                  BlockPos mid = origin.relative(dir, Math.max(1, r / 2));
                  int dropMid = measureDropDepth(world, mid, 4);
                  if (dropMid <= 2) {
                     double score = r + (level.canSeeSky(cand) ? 0.0 : 1.5);
                     if (score < bestScore) {
                        bestScore = score;
                        best = cand.immutable();
                     }
                  }
               }
            }
         }
      }
      return best;
   }

   private static boolean detectObstacleBetween(ServerLevel level, WorldQueryCache world, BlockPos a, BlockPos b) {
      double dist = Math.sqrt(a.distSqr(b));
      if (dist < 3.0 || dist > 32.0) {
         return false;
      }
      int steps = Math.min(12, (int)Math.ceil(dist / 2.0));
      int prevY = a.getY();
      for (int i = 1; i < steps; i++) {
         double t = i / (double)steps;
         int x = (int)Math.round(Mth.lerp(t, a.getX(), b.getX()));
         int z = (int)Math.round(Mth.lerp(t, a.getZ(), b.getZ()));
         BlockPos probe = new BlockPos(x, prevY, z);
         if (!world.isLoaded(probe)) {
            continue;
         }
         int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
         if (Math.abs(surfY - prevY) >= 4) {
            return true;
         }
         if (world.isLava(new BlockPos(x, surfY - 1, z)) || world.isLava(new BlockPos(x, prevY - 1, z))) {
            return true;
         }
      }
      return false;
   }

   private static boolean hasEntityLineOfSight(ServerLevel level, GirlEntity observer, LivingEntity target) {
      Vec3 from = observer.getEyePosition();
      Vec3 to = target.getEyePosition();
      BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, observer));
      return hit.getType() == HitResult.Type.MISS;
   }
}
