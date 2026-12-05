package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.SexmodClientHooks;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public final class SexmodClientHookImpl implements SexmodClientHooks.Handler {
   private static final SexmodClientHookImpl INSTANCE = new SexmodClientHookImpl();

   private SexmodClientHookImpl() {
   }

   public static void register() {
      SexmodClientHooks.register(INSTANCE);
   }

   @Override
   public void showHornyMeter(boolean withThrustButton) {
      GirlHornyMeter.show(withThrustButton);
   }

   @Override
   public void resetHornyMeter() {
      GirlHornyMeter.reset();
   }

   @Override
   public void addHornyMeter(double amount) {
      GirlHornyMeter.add(amount);
   }

   @Override
   public boolean isLocalPlayerUuid(UUID uuid) {
      Player player = Minecraft.getInstance().player;
      return player != null && player.getUUID().equals(uuid);
   }

   @Override
   public void displayLocalMessage(String message) {
      Player player = Minecraft.getInstance().player;
      if (player != null) {
         player.displayClientMessage(Component.literal(message), false);
      }
   }

   @Override
   public void displayDialogueNear(Entity source, String speakerName, String translationKey) {
      Player player = Minecraft.getInstance().player;
      if (player != null && player.distanceToSqr(source) <= 1600.0) {
         player.displayClientMessage(Component.literal(String.format("<%s> %s", speakerName, I18n.get(translationKey))), false);
      }
   }

   @Override
   public void displayPlayerDialogueNear(Entity source, String translationKey) {
      Player player = Minecraft.getInstance().player;
      if (player != null && player.distanceToSqr(source) <= 1600.0) {
         player.displayClientMessage(
            Component.literal(String.format("<%s> %s", player.getName().getString(), I18n.get(translationKey))),
            false
         );
      }
   }

   @Override
   public void queueAllieAutoOpen() {
      AllieSummonClientTracker.queueOpen();
   }
}
