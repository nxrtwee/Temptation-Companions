package com.nxrtweetg.sexmod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** C2S choice submitted from the Welcome / Companion Selection screen. */
public record SelectCompanionPayload(String characterId) implements CustomPacketPayload {
   public static final Type<SelectCompanionPayload> ID =
      new Type<>(ResourceLocation.fromNamespaceAndPath("sexmod", "select_companion"));
   public static final StreamCodec<FriendlyByteBuf, SelectCompanionPayload> CODEC =
      StreamCodec.composite(ByteBufCodecs.STRING_UTF8, SelectCompanionPayload::characterId, SelectCompanionPayload::new);

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
