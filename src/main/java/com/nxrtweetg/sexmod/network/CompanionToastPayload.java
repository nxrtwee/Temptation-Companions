package com.nxrtweetg.sexmod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server-to-client compact frosted-glass toast notification shown at top-right via {@code GirlToastHud}.
 * {@code kind}: 0 = INFO, 1 = SUCCESS, 2 = WARN, 3 = DANGER.
 */
public record CompanionToastPayload(
   int entityId,
   String title,
   String text,
   boolean isKey,
   String arg0,
   int kind
) implements CustomPacketPayload {
   public static final int KIND_INFO = 0;
   public static final int KIND_SUCCESS = 1;
   public static final int KIND_WARN = 2;
   public static final int KIND_DANGER = 3;

   public static final Type<CompanionToastPayload> ID = new Type<>(
      ResourceLocation.fromNamespaceAndPath("sexmod", "companion_toast")
   );

   public static final StreamCodec<RegistryFriendlyByteBuf, CompanionToastPayload> CODEC = new StreamCodec<>() {
      @Override
      public CompanionToastPayload decode(RegistryFriendlyByteBuf buf) {
         return new CompanionToastPayload(
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.BOOL.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.INT.decode(buf)
         );
      }

      @Override
      public void encode(RegistryFriendlyByteBuf buf, CompanionToastPayload p) {
         ByteBufCodecs.INT.encode(buf, p.entityId());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.title());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.text());
         ByteBufCodecs.BOOL.encode(buf, p.isKey());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.arg0());
         ByteBufCodecs.INT.encode(buf, p.kind());
      }
   };

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
