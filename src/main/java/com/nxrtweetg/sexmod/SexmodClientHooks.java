package com.nxrtweetg.sexmod;

import java.util.UUID;
import net.minecraft.world.entity.Entity;

/**
 * Bridge for client-only calls triggered from shared entities, items, or network handlers.
 * A real implementation is registered only on the client dist; on a dedicated server every
 * hook cleanly no-ops so shared classes never reference client-only bytecode.
 */
public final class SexmodClientHooks {
   public interface Handler {
      void showHornyMeter(boolean withThrustButton);

      void resetHornyMeter();

      void addHornyMeter(double amount);

      boolean isLocalPlayerUuid(UUID uuid);

      void displayLocalMessage(String message);

      void displayDialogueNear(Entity source, String speakerName, String translationKey);

      void displayPlayerDialogueNear(Entity source, String translationKey);

      void queueAllieAutoOpen();
   }

   private static final Handler NO_OP = new Handler() {
      @Override
      public void showHornyMeter(boolean withThrustButton) {
      }

      @Override
      public void resetHornyMeter() {
      }

      @Override
      public void addHornyMeter(double amount) {
      }

      @Override
      public boolean isLocalPlayerUuid(UUID uuid) {
         return false;
      }

      @Override
      public void displayLocalMessage(String message) {
      }

      @Override
      public void displayDialogueNear(Entity source, String speakerName, String translationKey) {
      }

      @Override
      public void displayPlayerDialogueNear(Entity source, String translationKey) {
      }

      @Override
      public void queueAllieAutoOpen() {
      }
   };

   private static volatile Handler handler = NO_OP;

   private SexmodClientHooks() {
   }

   public static void register(Handler clientHandler) {
      if (clientHandler != null) {
         handler = clientHandler;
      }
   }

   public static void showHornyMeter(boolean withThrustButton) {
      handler.showHornyMeter(withThrustButton);
   }

   public static void resetHornyMeter() {
      handler.resetHornyMeter();
   }

   public static void addHornyMeter(double amount) {
      handler.addHornyMeter(amount);
   }

   public static boolean isLocalPlayerUuid(UUID uuid) {
      return handler.isLocalPlayerUuid(uuid);
   }

   public static void displayLocalMessage(String message) {
      handler.displayLocalMessage(message);
   }

   public static void displayDialogueNear(Entity source, String speakerName, String translationKey) {
      handler.displayDialogueNear(source, speakerName, translationKey);
   }

   public static void displayPlayerDialogueNear(Entity source, String translationKey) {
      handler.displayPlayerDialogueNear(source, translationKey);
   }

   public static void queueAllieAutoOpen() {
      handler.queueAllieAutoOpen();
   }
}
