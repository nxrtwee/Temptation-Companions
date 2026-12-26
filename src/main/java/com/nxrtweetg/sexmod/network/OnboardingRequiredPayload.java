package com.nxrtweetg.sexmod.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** S2C signal opening the Welcome &amp; Companion Selection screen on first join. */
public record OnboardingRequiredPayload() implements CustomPacketPayload {
   public static final Type<OnboardingRequiredPayload> ID =
      new Type<>(ResourceLocation.fromNamespaceAndPath("sexmod", "onboarding_required"));
   public static final StreamCodec<FriendlyByteBuf, OnboardingRequiredPayload> CODEC =
      StreamCodec.unit(new OnboardingRequiredPayload());

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
