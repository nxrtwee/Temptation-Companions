package com.nxrtweetg.sexmod.network;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side helpers to deliver companion/player dialogue bubbles and compact toast notifications
 * directly to the custom 2D HUD instead of polluting Minecraft's chat log.
 */
public final class CompanionNotify {
   private CompanionNotify() {
   }

   public static void dialogueKey(ServerPlayer player, GirlEntity girl, String key) {
      dialogueKey(player, girl.getId(), speakerToken(girl), false, key, "");
   }

   public static void dialogueKey(ServerPlayer player, GirlEntity girl, String key, String arg0) {
      dialogueKey(player, girl.getId(), speakerToken(girl), false, key, arg0);
   }

   public static void dialogueKey(ServerPlayer player, int entityId, String speakerName, boolean isPlayer, String key, String arg0) {
      if (player == null) {
         return;
      }
      PacketDistributor.sendToPlayer(player, new CompanionDialoguePayload(
         entityId,
         speakerName != null ? speakerName : "",
         isPlayer,
         key != null ? key : "",
         true,
         arg0 != null ? arg0 : "",
         0
      ));
   }

   public static void dialogueText(ServerPlayer player, GirlEntity girl, String text) {
      dialogueText(player, girl != null ? girl.getId() : -1, speakerToken(girl), false, text, 0);
   }

   public static void dialogueText(ServerPlayer player, int entityId, String speakerName, boolean isPlayer, String text, int durationTicks) {
      if (player == null || text == null || text.isBlank()) {
         return;
      }
      PacketDistributor.sendToPlayer(player, new CompanionDialoguePayload(
         entityId,
         speakerName != null ? speakerName : "",
         isPlayer,
         text,
         false,
         "",
         durationTicks
      ));
   }

   public static void playerDialogueText(ServerPlayer player, String text) {
      if (player == null || text == null || text.isBlank()) {
         return;
      }
      PacketDistributor.sendToPlayer(player, new CompanionDialoguePayload(
         player.getId(),
         player.getName().getString(),
         true,
         text,
         false,
         "",
         0
      ));
   }

   public static void toastKey(ServerPlayer player, int entityId, String title, String key, String arg0, int kind) {
      if (player == null) {
         return;
      }
      PacketDistributor.sendToPlayer(player, new CompanionToastPayload(
         entityId,
         title != null ? title : "",
         key != null ? key : "",
         true,
         arg0 != null ? arg0 : "",
         kind
      ));
   }

   public static void toastKey(ServerPlayer player, GirlEntity girl, String key, String arg0, int kind) {
      toastKey(player, girl != null ? girl.getId() : -1, speakerToken(girl), key, arg0, kind);
   }

   private static String speakerToken(GirlEntity girl) {
      if (girl == null) {
         return "";
      }
      String descId = girl.getType().getDescriptionId();
      if (!girl.hasCustomName()) {
         return descId;
      }
      String custom = girl.getCustomName().getString();
      String registryPath = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(girl.getType()).getPath();
      String defaultName = girl.getType().getDescription().getString();
      if (custom.equalsIgnoreCase(defaultName) || custom.equalsIgnoreCase(registryPath)) {
         return descId;
      }
      return custom;
   }

   public static void toastText(ServerPlayer player, int entityId, String title, String text, int kind) {
      if (player == null || text == null || text.isBlank()) {
         return;
      }
      PacketDistributor.sendToPlayer(player, new CompanionToastPayload(
         entityId,
         title != null ? title : "",
         text,
         false,
         "",
         kind
      ));
   }

   /** Extracts short locale code ("ru" or "en") for classpath dialogue JSON lookup. */
   public static String playerLang(ServerPlayer player) {
      if (player == null) {
         return "en";
      }
      try {
         String lang = player.clientInformation().language();
         if (lang != null && lang.toLowerCase(java.util.Locale.ROOT).startsWith("ru")) {
            return "ru";
         }
      } catch (Throwable ignored) {
      }
      return "en";
   }
}
