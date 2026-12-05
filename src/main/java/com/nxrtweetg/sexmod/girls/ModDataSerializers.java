package com.nxrtweetg.sexmod.girls;

import com.nxrtweetg.sexmod.SexmodMod;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModDataSerializers {
   private static final DeferredRegister<EntityDataSerializer<?>> SERIALIZERS = DeferredRegister.create(
      NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, SexmodMod.MOD_ID
   );

   public static final EntityDataSerializer<Optional<UUID>> OPTIONAL_UUID = EntityDataSerializer.forValueType(
      ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC)
   );

   static {
      SERIALIZERS.register("optional_uuid", () -> OPTIONAL_UUID);
   }

   private ModDataSerializers() {
   }

   public static void register(IEventBus modEventBus) {
      SERIALIZERS.register(modEventBus);
   }
}
