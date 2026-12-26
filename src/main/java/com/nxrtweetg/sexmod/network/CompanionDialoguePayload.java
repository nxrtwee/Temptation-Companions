package com.nxrtweetg.sexmod.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server-to-client floating dialogue bubble rendered above the hotbar via {@code GirlDialogueHud}.
 * When {@code isKey} is true, the client resolves {@code text} as a translation key (passing
 * {@code arg0} if non-empty); otherwise {@code text} is rendered verbatim (e.g. from the JSON
 * ambient dialogue library resolved for the player's locale).
 */
public record CompanionDialoguePayload(
   int entityId,
   String speakerName,
   boolean isPlayer,
   String text,
   boolean isKey,
   String arg0,
   int durationTicks
) implements CustomPacketPayload {
   public static final Type<CompanionDialoguePayload> ID = new Type<>(
      ResourceLocation.fromNamespaceAndPath("sexmod", "companion_dialogue")
   );

   public static final StreamCodec<RegistryFriendlyByteBuf, CompanionDialoguePayload> CODEC = new StreamCodec<>() {
      @Override
      public CompanionDialoguePayload decode(RegistryFriendlyByteBuf buf) {
         return new CompanionDialoguePayload(
            ByteBufCodecs.INT.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.BOOL.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.BOOL.decode(buf),
            ByteBufCodecs.STRING_UTF8.decode(buf),
            ByteBufCodecs.INT.decode(buf)
         );
      }

      @Override
      public void encode(RegistryFriendlyByteBuf buf, CompanionDialoguePayload p) {
         ByteBufCodecs.INT.encode(buf, p.entityId());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.speakerName());
         ByteBufCodecs.BOOL.encode(buf, p.isPlayer());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.text());
         ByteBufCodecs.BOOL.encode(buf, p.isKey());
         ByteBufCodecs.STRING_UTF8.encode(buf, p.arg0());
         ByteBufCodecs.INT.encode(buf, p.durationTicks());
      }
   };

   @Override
   public Type<? extends CustomPacketPayload> type() {
      return ID;
   }
}
