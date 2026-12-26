package com.nxrtweetg.sexmod.client.ui.widget;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Central registry for crisp UI icons and optional portrait/scene preview art lookups. */
@Environment(EnvType.CLIENT)
public final class UiIcons {
   public static final Identifier INTERACT = ui("icon_interact.png");
   public static final Identifier COMMANDS = ui("icon_commands.png");
   public static final Identifier SCENES = ui("icon_scenes.png");
   public static final Identifier GRID_SMALL = ui("icon_grid_small.png");
   public static final Identifier HEART = ui("icon_heart.png");
   public static final Identifier CLOSE = ui("icon_close.png");
   public static final Identifier CHEVRON_LEFT = ui("icon_chevron_left.png");
   public static final Identifier CHEVRON_RIGHT = ui("icon_chevron_right.png");
   public static final Identifier MOUSE_RMB = ui("icon_mouse_rmb.png");
   public static final Identifier FOLLOW = ui("icon_follow.png");
   public static final Identifier STOP = ui("icon_stop.png");
   public static final Identifier HOME = ui("icon_home.png");
   public static final Identifier GEAR = ui("icon_gear.png");
   public static final Identifier BAG = ui("icon_bag.png");
   public static final Identifier STATUS = ui("icon_status.png");
   public static final Identifier SPARKLE = ui("icon_sparkle.png");
   public static final Identifier LOCATION = ui("icon_location.png");
   public static final Identifier LEAF = ui("icon_leaf.png");

   private static final Map<Identifier, Boolean> EXISTS_CACHE = new ConcurrentHashMap<>();

   private UiIcons() {
   }

   private static Identifier ui(String file) {
      return Identifier.fromNamespaceAndPath("sexmod", "textures/gui/ui/" + file);
   }

   public static Identifier optionalPortrait(String characterId) {
      if (characterId == null || characterId.isEmpty() || characterId.indexOf(':') >= 0) {
         return null;
      }
      String safe = characterId.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
      Identifier id = Identifier.fromNamespaceAndPath("sexmod", "textures/gui/portraits/" + safe + ".png");
      return exists(id) ? id : null;
   }

   public static Identifier optionalScenePreview(String actionId) {
      if (actionId == null || actionId.isEmpty() || actionId.startsWith("custom:") || actionId.indexOf(':') >= 0) {
         return null;
      }
      String safe = actionId.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
      Identifier id = Identifier.fromNamespaceAndPath("sexmod", "textures/gui/scenes/" + safe + ".png");
      return exists(id) ? id : null;
   }

   public static void clearCache() {
      EXISTS_CACHE.clear();
   }

   private static boolean exists(Identifier id) {
      return EXISTS_CACHE.computeIfAbsent(id, key -> {
         Minecraft mc = Minecraft.getInstance();
         return mc != null && mc.getResourceManager() != null && mc.getResourceManager().getResource(key).isPresent();
      });
   }
}
