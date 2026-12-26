package com.nxrtweetg.sexmod.client.ui.widget;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Central registry for crisp UI icons and optional portrait/scene preview art lookups. */
@OnlyIn(Dist.CLIENT)
public final class UiIcons {
   public static final ResourceLocation INTERACT = ui("icon_interact.png");
   public static final ResourceLocation COMMANDS = ui("icon_commands.png");
   public static final ResourceLocation SCENES = ui("icon_scenes.png");
   public static final ResourceLocation GRID_SMALL = ui("icon_grid_small.png");
   public static final ResourceLocation HEART = ui("icon_heart.png");
   public static final ResourceLocation CLOSE = ui("icon_close.png");
   public static final ResourceLocation CHEVRON_LEFT = ui("icon_chevron_left.png");
   public static final ResourceLocation CHEVRON_RIGHT = ui("icon_chevron_right.png");
   public static final ResourceLocation MOUSE_RMB = ui("icon_mouse_rmb.png");
   public static final ResourceLocation FOLLOW = ui("icon_follow.png");
   public static final ResourceLocation STOP = ui("icon_stop.png");
   public static final ResourceLocation HOME = ui("icon_home.png");
   public static final ResourceLocation GEAR = ui("icon_gear.png");
   public static final ResourceLocation BAG = ui("icon_bag.png");
   public static final ResourceLocation STATUS = ui("icon_status.png");
   public static final ResourceLocation SPARKLE = ui("icon_sparkle.png");
   public static final ResourceLocation LOCATION = ui("icon_location.png");
   public static final ResourceLocation LEAF = ui("icon_leaf.png");

   private static final Map<ResourceLocation, Boolean> EXISTS_CACHE = new ConcurrentHashMap<>();

   private UiIcons() {
   }

   private static ResourceLocation ui(String file) {
      return ResourceLocation.fromNamespaceAndPath("sexmod", "textures/gui/ui/" + file);
   }

   public static ResourceLocation optionalPortrait(String characterId) {
      if (characterId == null || characterId.isEmpty() || characterId.indexOf(':') >= 0) {
         return null;
      }
      String safe = characterId.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
      ResourceLocation id = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/gui/portraits/" + safe + ".png");
      return exists(id) ? id : null;
   }

   public static ResourceLocation optionalScenePreview(String actionId) {
      if (actionId == null || actionId.isEmpty() || actionId.startsWith("custom:") || actionId.indexOf(':') >= 0) {
         return null;
      }
      String safe = actionId.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
      ResourceLocation id = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/gui/scenes/" + safe + ".png");
      return exists(id) ? id : null;
   }

   public static void clearCache() {
      EXISTS_CACHE.clear();
   }

   private static boolean exists(ResourceLocation id) {
      return EXISTS_CACHE.computeIfAbsent(id, key -> {
         Minecraft mc = Minecraft.getInstance();
         return mc != null && mc.getResourceManager() != null && mc.getResourceManager().getResource(key).isPresent();
      });
   }
}
