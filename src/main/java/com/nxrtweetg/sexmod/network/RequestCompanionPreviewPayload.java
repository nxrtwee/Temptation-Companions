package com.nxrtweetg.sexmod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C2S toggle for unrestricted remote companion preview (V key). */
public record RequestCompanionPreviewPayload(boolean open) implements CustomPacketPayload {
   public static final Type<RequestCompanionPreviewPayload> ID =
      new Type<>(ResourceLocation.fromNamespaceAndPath("sexmod", "request_companion_preview"));
   public static final StreamCodec<FriendlyByteBuf, RequestCompanionPreviewPayload> CODEC =
      StreamCodec.composite(ByteBufCodecs.BOOL, RequestCompanionPreviewPayload::open, RequestCompanionPreviewPayload::new);

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
