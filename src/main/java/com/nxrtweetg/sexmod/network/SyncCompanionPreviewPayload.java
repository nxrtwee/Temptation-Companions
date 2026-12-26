package com.nxrtweetg.sexmod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * S2C response providing remote companion location &amp; telemetry for the unrestricted preview screen,
 * regardless of distance or loaded chunk radius.
 */
public record SyncCompanionPreviewPayload(
   boolean available,
   int entityId,
   String characterId,
   String dimensionId,
   double x,
   double y,
   double z,
   String ownerName,
   int usedSlots,
   int totalSlots,
   int totalItems,
   int equippedCount,
   String taskId,
   String activityId,
   String biomeKey,
   String assignedHome,
   boolean stayingAtHome,
   boolean following,
   float health,
   float maxHealth,
   float hunger
) implements CustomPacketPayload {
   public static final Type<SyncCompanionPreviewPayload> ID =
      new Type<>(ResourceLocation.fromNamespaceAndPath("sexmod", "sync_companion_preview"));

   public static final StreamCodec<FriendlyByteBuf, SyncCompanionPreviewPayload> CODEC =
      StreamCodec.of(SyncCompanionPreviewPayload::encode, SyncCompanionPreviewPayload::decode);

   private static void encode(FriendlyByteBuf buf, SyncCompanionPreviewPayload p) {
      buf.writeBoolean(p.available);
      buf.writeInt(p.entityId);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.characterId);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.dimensionId);
      buf.writeDouble(p.x);
      buf.writeDouble(p.y);
      buf.writeDouble(p.z);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.ownerName);
      buf.writeInt(p.usedSlots);
      buf.writeInt(p.totalSlots);
      buf.writeInt(p.totalItems);
      buf.writeInt(p.equippedCount);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.taskId);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.activityId);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.biomeKey);
      ByteBufCodecs.STRING_UTF8.encode(buf, p.assignedHome);
      buf.writeBoolean(p.stayingAtHome);
      buf.writeBoolean(p.following);
      buf.writeFloat(p.health);
      buf.writeFloat(p.maxHealth);
      buf.writeFloat(p.hunger);
   }

   private static SyncCompanionPreviewPayload decode(FriendlyByteBuf buf) {
      return new SyncCompanionPreviewPayload(
         buf.readBoolean(),
         buf.readInt(),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         buf.readDouble(),
         buf.readDouble(),
         buf.readDouble(),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         buf.readInt(),
         buf.readInt(),
         buf.readInt(),
         buf.readInt(),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         ByteBufCodecs.STRING_UTF8.decode(buf),
         buf.readBoolean(),
         buf.readBoolean(),
         buf.readFloat(),
         buf.readFloat(),
         buf.readFloat()
      );
   }

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
