package com.nxrtweetg.sexmod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Requests a fresh server-authoritative status snapshot for the companion status screen. */
public record RequestCompanionStatusPayload(int entityId) implements CustomPacketPayload {
   public static final Type<RequestCompanionStatusPayload> ID = new Type<>(
      ResourceLocation.fromNamespaceAndPath("sexmod", "request_companion_status")
   );
   public static final StreamCodec<RegistryFriendlyByteBuf, RequestCompanionStatusPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.INT, RequestCompanionStatusPayload::entityId, RequestCompanionStatusPayload::new
   );

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
