package com.nxrtweetg.sexmod.client.ui;

import com.nxrtweetg.sexmod.network.SyncCompanionStatusPayload;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class ClientCompanionStatusCache {
   private static final Int2ObjectMap<SyncCompanionStatusPayload> SNAPSHOTS = new Int2ObjectOpenHashMap<>();

   private ClientCompanionStatusCache() {
   }

   public static void put(SyncCompanionStatusPayload payload) {
      SNAPSHOTS.put(payload.entityId(), payload);
   }

   public static SyncCompanionStatusPayload get(int entityId) {
      return SNAPSHOTS.get(entityId);
   }

   public static void clear() {
      SNAPSHOTS.clear();
   }
}
