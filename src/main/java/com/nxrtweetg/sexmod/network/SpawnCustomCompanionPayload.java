package com.nxrtweetg.sexmod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Requests spawning a standalone companion entity backed by an imported custom pack config. */
public record SpawnCustomCompanionPayload(String packId, boolean replaceExisting) implements CustomPacketPayload {
   public static final Type<SpawnCustomCompanionPayload> ID = new Type<>(
      ResourceLocation.fromNamespaceAndPath("sexmod", "spawn_custom_companion")
   );
   public static final StreamCodec<RegistryFriendlyByteBuf, SpawnCustomCompanionPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.STRING_UTF8, SpawnCustomCompanionPayload::packId,
      ByteBufCodecs.BOOL, SpawnCustomCompanionPayload::replaceExisting,
      SpawnCustomCompanionPayload::new
   );

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
