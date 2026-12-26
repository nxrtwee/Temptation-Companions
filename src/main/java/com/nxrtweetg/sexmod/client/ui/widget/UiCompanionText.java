package com.nxrtweetg.sexmod.client.ui.widget;

import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;

/** Formats real companion activity, AI task IDs, and biome keys into clean localized UI text. */
@OnlyIn(Dist.CLIENT)
public final class UiCompanionText {
   private UiCompanionText() {
   }

   public static boolean isMultiplayerSession() {
      net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
      if (!mc.hasSingleplayerServer()) {
         return true;
      }
      var srv = mc.getSingleplayerServer();
      return srv != null && srv.isPublished();
   }

   public static String statusLabel(GirlEntity girl) {
      if (girl == null) {
         return I18n.get("gui.sexmod.status.idle");
      }
      GirlActivity act = girl.resolvedActivity();
      if (act == GirlActivity.DOWNED) {
         return I18n.get("gui.sexmod.status.downed");
      }
      if (act == GirlActivity.WORKING) {
         return I18n.get("gui.sexmod.status.working");
      }
      if (act == GirlActivity.COMBAT_MELEE || act == GirlActivity.COMBAT_BOW) {
         return I18n.get("gui.sexmod.status.combat");
      }
      if (girl.isStayingAtHome()) {
         return I18n.get("gui.sexmod.status.at_home");
      }
      if (girl.trackedHasMaster()) {
         return I18n.get("gui.sexmod.status.following");
      }
      return I18n.get("gui.sexmod.status.waiting");
   }

   public static int statusColor(GirlEntity girl) {
      if (girl == null) {
         return UiTheme.STATUS_IDLE;
      }
      GirlActivity act = girl.resolvedActivity();
      if (act == GirlActivity.DOWNED || act == GirlActivity.COMBAT_MELEE || act == GirlActivity.COMBAT_BOW) {
         return UiTheme.STATUS_DANGER;
      }
      if (act == GirlActivity.WORKING || act == GirlActivity.PEARL) {
         return UiTheme.STATUS_WARN;
      }
      if (girl.trackedHasMaster() || girl.isStayingAtHome()) {
         return UiTheme.STATUS_ACTIVE;
      }
      return UiTheme.STATUS_IDLE;
   }

   public static String taskLabel(String taskId) {
      if (taskId == null || taskId.isEmpty() || "idle".equalsIgnoreCase(taskId)) {
         return I18n.get("gui.sexmod.task.none");
      }
      String key = "gui.sexmod.task." + taskId.toLowerCase();
      if (Language.getInstance().has(key)) {
         return I18n.get(key);
      }
      // Humanize fallback task identifier without raw underscores
      String clean = taskId.replace('_', ' ');
      return Character.toUpperCase(clean.charAt(0)) + clean.substring(1);
   }

   public static String biomeLabel(String biomeKey) {
      if (biomeKey == null || biomeKey.isEmpty()) {
         return I18n.get("gui.sexmod.status.unknown");
      }
      String[] parts = biomeKey.split(":", 2);
      if (parts.length == 2) {
         String trKey = "biome." + parts[0] + "." + parts[1];
         if (Language.getInstance().has(trKey)) {
            return I18n.get(trKey);
         }
         String name = parts[1].replace('_', ' ');
         return Character.toUpperCase(name.charAt(0)) + name.substring(1);
      }
      return biomeKey;
   }
}
