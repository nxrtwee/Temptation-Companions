package com.nxrtweetg.sexmod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server-authoritative live companion telemetry rendered in {@code GirlStatusScreen}. */
public record SyncCompanionStatusPayload(
   int entityId,
   int usedBackpackSlots,
   int totalBackpackSlots,
   int totalBackpackItems,
   int equippedCount,
   String taskId,
   String activityId,
   String biomeKey,
   int posX,
   int posY,
   int posZ,
   String assignedHome,
   boolean stayingAtHome,
   boolean hasMaster,
   float health,
   float maxHealth,
   float hunger
) implements CustomPacketPayload {
   public static final Type<SyncCompanionStatusPayload> ID = new Type<>(
      ResourceLocation.fromNamespaceAndPath("sexmod", "sync_companion_status")
   );

   public static final StreamCodec<RegistryFriendlyByteBuf, SyncCompanionStatusPayload> CODEC = new StreamCodec<>() {
      @Override
      public SyncCompanionStatusPayload decode(RegistryFriendlyByteBuf buf) {
         return new SyncCompanionStatusPayload(
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.BOOL.decode(buf),
            ByteBufCodecs.BOOL.decode(buf),
            ByteBufCodecs.FLOAT.decode(buf),
            ByteBufCodecs.FLOAT.decode(buf),
            ByteBufCodecs.FLOAT.decode(buf)
         );
      }

      @Override
      public void encode(RegistryFriendlyByteBuf buf, SyncCompanionStatusPayload p) {
         ByteBufCodecs.INT.encode(buf, p.entityId());
         ByteBufCodecs.INT.encode(buf, p.usedBackpackSlots());
         ByteBufCodecs.INT.encode(buf, p.totalBackpackSlots());
         ByteBufCodecs.INT.encode(buf, p.totalBackpackItems());
         ByteBufCodecs.INT.encode(buf, p.equippedCount());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.taskId());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.activityId());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.biomeKey());
         ByteBufCodecs.INT.encode(buf, p.posX());
         ByteBufCodecs.INT.encode(buf, p.posY());
         ByteBufCodecs.INT.encode(buf, p.posZ());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.assignedHome());
         ByteBufCodecs.BOOL.encode(buf, p.stayingAtHome());
         ByteBufCodecs.BOOL.encode(buf, p.hasMaster());
         ByteBufCodecs.FLOAT.encode(buf, p.health());
         ByteBufCodecs.FLOAT.encode(buf, p.maxHealth());
         ByteBufCodecs.FLOAT.encode(buf, p.hunger());
      }
   };

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
