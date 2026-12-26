package com.nxrtweetg.sexmod.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.HolderLookup;

/**
 * Authoritative world-level registry enforcing:
 * <ul>
 *   <li>Strictly one permanently bound companion per player (independent of follow/stay state).</li>
 *   <li>Per-player onboarding completion tracking for the Welcome / Companion Selection screen.</li>
 *   <li>Last known dimension &amp; block coordinates for unrestricted remote preview &amp; chunk tickets.</li>
 * </ul>
 */
public final class CompanionOwnershipData extends SavedData {
   public static final class CompanionRecord {
      public static final Codec<CompanionRecord> CODEC = RecordCodecBuilder.create(instance ->
         instance.group(
            UUIDUtil.CODEC.fieldOf("playerId").forGetter(r -> r.playerId),
            UUIDUtil.CODEC.optionalFieldOf("companionId").forGetter(r -> Optional.ofNullable(r.companionId)),
            Codec.STRING.fieldOf("characterId").forGetter(r -> r.characterId),
            Codec.STRING.fieldOf("dimensionId").forGetter(r -> r.dimensionId),
            BlockPos.CODEC.fieldOf("lastPos").forGetter(r -> r.lastPos),
            Codec.STRING.fieldOf("ownerName").forGetter(r -> r.ownerName),
            Codec.BOOL.fieldOf("onboardingDone").forGetter(r -> r.onboardingDone)
         ).apply(instance, (pid, cidOpt, charId, dimId, pos, ownerName, done) ->
            new CompanionRecord(pid, cidOpt.orElse(null), charId, dimId, pos, ownerName, done)
         )
      );

      public final UUID playerId;
      public UUID companionId;
      public String characterId;
      public String dimensionId;
      public BlockPos lastPos;
      public String ownerName;
      public boolean onboardingDone;

      public CompanionRecord(
         UUID playerId, UUID companionId, String characterId, String dimensionId, BlockPos lastPos, String ownerName, boolean onboardingDone
      ) {
         this.playerId = playerId;
         this.companionId = companionId;
         this.characterId = characterId != null ? characterId : "";
         this.dimensionId = dimensionId != null ? dimensionId : "minecraft:overworld";
         this.lastPos = lastPos != null ? lastPos : BlockPos.ZERO;
         this.ownerName = ownerName != null ? ownerName : "";
         this.onboardingDone = onboardingDone;
      }
   }

   private record ChunkTicketKey(String dimensionId, ChunkPos chunkPos) {
   }

   private static final int PREVIEW_TICKET_RADIUS = 2;

   public static final Codec<CompanionOwnershipData> CODEC = RecordCodecBuilder.create(instance ->
      instance.group(
         CompanionRecord.CODEC.listOf().fieldOf("records").forGetter(CompanionOwnershipData::recordsList)
      ).apply(instance, CompanionOwnershipData::new)
   );

   public static final SavedData.Factory<CompanionOwnershipData> FACTORY = new SavedData.Factory<>(
      CompanionOwnershipData::new,
      CompanionOwnershipData::load,
      DataFixTypes.SAVED_DATA_STRUCTURE_FEATURE_INDICES
   );

   @Override
   public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
      CODEC.encodeStart(NbtOps.INSTANCE, this).result().ifPresent(n -> {
         if (n instanceof CompoundTag ct) tag.merge(ct);
      });
      return tag;
   }

   public static CompanionOwnershipData load(CompoundTag tag, HolderLookup.Provider registries) {
      return CODEC.parse(NbtOps.INSTANCE, tag).result().orElseGet(CompanionOwnershipData::new);
   }

   private final Map<UUID, CompanionRecord> records = new LinkedHashMap<>();
   // Per-player active preview tickets & ref counts (runtime only, never persisted)
   private final Map<UUID, ChunkTicketKey> activePreviewTickets = new HashMap<>();
   private final Map<ChunkTicketKey, Integer> ticketRefCounts = new HashMap<>();

   public CompanionOwnershipData() {
   }

   public CompanionOwnershipData(List<CompanionRecord> list) {
      for (CompanionRecord r : list) {
         this.records.put(r.playerId, r);
      }
   }

   public static CompanionOwnershipData get(MinecraftServer server) {
      return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "sexmod_companion_ownership");
   }

   public static CompanionOwnershipData get(ServerLevel level) {
      return get(level.getServer());
   }

   public synchronized List<CompanionRecord> recordsList() {
      return new ArrayList<>(this.records.values());
   }

   public synchronized CompanionRecord getRecord(UUID playerId) {
      return playerId != null ? this.records.get(playerId) : null;
   }

   public synchronized boolean hasCompletedOnboarding(UUID playerId) {
      CompanionRecord r = this.records.get(playerId);
      return r != null && r.onboardingDone;
   }

   public synchronized boolean hasBoundCompanion(UUID playerId) {
      CompanionRecord r = this.records.get(playerId);
      return r != null && r.companionId != null;
   }

   public synchronized boolean isCompanionBoundToOther(UUID companionId, UUID playerId) {
      if (companionId == null) {
         return false;
      }
      for (CompanionRecord r : this.records.values()) {
         if (companionId.equals(r.companionId) && !r.playerId.equals(playerId)) {
            return true;
         }
      }
      return false;
   }

   public synchronized void bindCompanion(ServerPlayer player, GirlEntity girl) {
      if (player == null || girl == null) {
         return;
      }
      UUID pid = player.getUUID();
      String ownerName = player.getName().getString();
      String dimId = girl.level().dimension().location().toString();
      String charId = girl.getType().builtInRegistryHolder().key().location().getPath();
      BlockPos pos = girl.blockPosition();

      CompanionRecord rec = this.records.get(pid);
      if (rec == null) {
         rec = new CompanionRecord(pid, girl.getUUID(), charId, dimId, pos, ownerName, true);
         this.records.put(pid, rec);
      } else {
         rec.companionId = girl.getUUID();
         rec.characterId = charId;
         rec.dimensionId = dimId;
         rec.lastPos = pos;
         rec.ownerName = ownerName;
         rec.onboardingDone = true;
      }
      girl.bindOwner(pid, ownerName);
      this.setDirty();
   }

   public synchronized void markOnboardingDone(UUID playerId, String ownerName) {
      CompanionRecord rec = this.records.get(playerId);
      if (rec == null) {
         this.records.put(playerId, new CompanionRecord(playerId, null, "", "minecraft:overworld", BlockPos.ZERO, ownerName, true));
      } else {
         rec.onboardingDone = true;
         if (ownerName != null && !ownerName.isEmpty()) {
            rec.ownerName = ownerName;
         }
      }
      this.setDirty();
   }

   public synchronized void updateCompanionLocation(UUID ownerId, GirlEntity girl) {
      if (ownerId == null || girl == null) {
         return;
      }
      CompanionRecord rec = this.records.get(ownerId);
      if (rec == null) {
         rec = new CompanionRecord(
            ownerId,
            girl.getUUID(),
            girl.getType().builtInRegistryHolder().key().location().getPath(),
            girl.level().dimension().location().toString(),
            girl.blockPosition(),
            girl.ownerName(),
            true
         );
         this.records.put(ownerId, rec);
         this.setDirty();
         return;
      }
      if (rec.companionId == null) {
         rec.companionId = girl.getUUID();
         this.setDirty();
      }
      if (!girl.getUUID().equals(rec.companionId)) {
         return;
      }
      String dimNow = girl.level().dimension().location().toString();
      BlockPos posNow = girl.blockPosition();
      if (!dimNow.equals(rec.dimensionId) || posNow.distSqr(rec.lastPos) >= 4.0) {
         rec.dimensionId = dimNow;
         rec.lastPos = posNow;
         rec.characterId = girl.getType().builtInRegistryHolder().key().location().getPath();
         this.setDirty();
      }
   }

   /** Finds the player's bound companion if currently loaded in any server dimension. */
   public GirlEntity findLoadedCompanion(MinecraftServer server, UUID playerId) {
      CompanionRecord rec = this.getRecord(playerId);
      if (rec == null || rec.companionId == null) {
         return null;
      }
      for (ServerLevel lvl : server.getAllLevels()) {
         Entity e = lvl.getEntity(rec.companionId);
         if (e instanceof GirlEntity girl && girl.isAlive()) {
            return girl;
         }
      }
      // Fallback: scan loaded companions by ownerId in case record UUID wasn't matched
      for (ServerLevel lvl : server.getAllLevels()) {
         for (Entity e : lvl.getAllEntities()) {
            if (e instanceof GirlEntity girl && girl.isAlive() && playerId.equals(girl.ownerId())) {
               this.updateCompanionLocation(playerId, girl);
               return girl;
            }
         }
      }
      return null;
   }

   /** Ensures the companion's last known chunk is force-loaded for this player's live preview session. */
   public synchronized GirlEntity ensurePreviewLoaded(MinecraftServer server, UUID playerId) {
      GirlEntity loaded = this.findLoadedCompanion(server, playerId);
      CompanionRecord rec = this.getRecord(playerId);
      if (rec == null) {
         return loaded;
      }
      String dimId = loaded != null ? loaded.level().dimension().location().toString() : rec.dimensionId;
      BlockPos pos = loaded != null ? loaded.blockPosition() : rec.lastPos;
      ChunkTicketKey desired = new ChunkTicketKey(dimId, new ChunkPos(pos));

      ChunkTicketKey prev = this.activePreviewTickets.get(playerId);
      if (prev != null && !prev.equals(desired)) {
         this.releaseKey(server, prev);
         this.activePreviewTickets.remove(playerId);
      }
      if (!desired.equals(this.activePreviewTickets.get(playerId))) {
         ServerLevel targetLevel = levelByDimensionId(server, desired.dimensionId);
         if (targetLevel != null) {
            int refs = this.ticketRefCounts.getOrDefault(desired, 0);
            if (refs == 0) {
               targetLevel.getChunkSource().addRegionTicket(TicketType.FORCED, desired.chunkPos, PREVIEW_TICKET_RADIUS, desired.chunkPos);
            }
            this.ticketRefCounts.put(desired, refs + 1);
            this.activePreviewTickets.put(playerId, desired);
         }
      }
      return this.findLoadedCompanion(server, playerId);
   }

   public synchronized void releasePreviewTicket(MinecraftServer server, UUID playerId) {
      ChunkTicketKey key = this.activePreviewTickets.remove(playerId);
      if (key != null) {
         this.releaseKey(server, key);
      }
   }

   private void releaseKey(MinecraftServer server, ChunkTicketKey key) {
      int refs = this.ticketRefCounts.getOrDefault(key, 0);
      if (refs <= 1) {
         this.ticketRefCounts.remove(key);
         ServerLevel lvl = levelByDimensionId(server, key.dimensionId);
         if (lvl != null) {
            lvl.getChunkSource().removeRegionTicket(TicketType.FORCED, key.chunkPos, PREVIEW_TICKET_RADIUS, key.chunkPos);
         }
      } else {
         this.ticketRefCounts.put(key, refs - 1);
      }
   }

   public synchronized boolean hasActivePreview(UUID playerId) {
      return this.activePreviewTickets.containsKey(playerId);
   }

   public synchronized List<UUID> activePreviewPlayers() {
      return new ArrayList<>(this.activePreviewTickets.keySet());
   }

   public static ServerLevel levelByDimensionId(MinecraftServer server, String dimId) {
      if (dimId == null || dimId.isEmpty()) {
         return server.overworld();
      }
      ResourceLocation id = ResourceLocation.tryParse(dimId);
      if (id == null) {
         return server.overworld();
      }
      ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
      ServerLevel lvl = server.getLevel(key);
      return lvl != null ? lvl : server.overworld();
   }
}
