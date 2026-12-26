package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneLayoutConfig;
import java.util.Comparator;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

@Environment(EnvType.CLIENT)
public final class GirlSceneHud {
   private GirlSceneHud() {
   }

   public static void register() {
      HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("sexmod", "scene_hud"), GirlSceneHud::render);
   }

   private static void render(GuiGraphicsExtractor context) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && !minecraft.gui.hud.isHidden()) {
         DeltaTracker tickCounter = context.deltaTracker();
         GirlHornyMeterHud.render(context, tickCounter);
         com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.render(context, tickCounter);
         com.nxrtweetg.sexmod.client.ui.hud.GirlToastHud.render(context, tickCounter);

         // Плавное затемнение при смене фаз — использует субтиковую интерполяцию для 60+ FPS плавности
         float fadeAlpha = GirlSceneTransitionFade.getAlpha(tickCounter.getGameTimeDeltaPartialTick(false));
         if (fadeAlpha > 0.0F) {
            int alpha = (int)(fadeAlpha * 255.0F);
            int color = (alpha << 24); // чёрный с вычисленной прозрачностью
            context.fill(0, 0, context.guiWidth(), context.guiHeight(), color);
         }

         Optional<SceneGirlEntity> optional = findOwnedGirl(minecraft.player);
         if (!optional.isEmpty()) {
            SceneGirlEntity girl = optional.get();
            if (girl.isSceneFrozenTracked()) {
               String label = net.minecraft.client.resources.language.I18n.get("gui.sexmod.scene_ctrl.state_frozen");
               float fontSize = 6.8F;
               float pw = com.nxrtweetg.sexmod.client.ui.render.Ui2D.textWidth(
                  com.nxrtweetg.sexmod.client.ui.font.UiFontWeight.SEMIBOLD, label, fontSize) + 21.0F;
               float ph = 15.0F;
               float px = context.guiWidth() - pw - 6.0F;
               float py = 6.0F;
               com.nxrtweetg.sexmod.client.ui.render.Ui2D.glassCard(
                  context, px, py, pw, ph, ph * 0.5F,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.GLASS_BG_DARK_TOP,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.GLASS_BG_DARK_BOTTOM,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.BORDER_LAVENDER,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.BORDER_PINK,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.GLOW_VIOLET,
                  5.0F, 0.9F
               );
               com.nxrtweetg.sexmod.client.ui.render.Ui2D.icon(
                  context, com.nxrtweetg.sexmod.client.ui.widget.UiIcons.STOP,
                  px + 5.5F, py + 3.5F, 8.0F, 8.0F,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.ACCENT_LAVENDER
               );
               com.nxrtweetg.sexmod.client.ui.render.Ui2D.text(
                  context, com.nxrtweetg.sexmod.client.ui.font.UiFontWeight.SEMIBOLD, label,
                  px + 15.5F, py + 3.8F, fontSize,
                  com.nxrtweetg.sexmod.client.ui.render.UiTheme.TEXT_PRIMARY, false
               );
            }
         }
      }
   }

   static Optional<SceneGirlEntity> findOwnedGirl(Player player) {
      return player.level()
         .getEntitiesOfClass(SceneGirlEntity.class, player.getBoundingBox().inflate(24.0), entity -> entity.isAlive())
         .stream()
         .filter(entity -> entity.trackedActivePlayer().map(uuid -> uuid.equals(player.getUUID())).orElse(false))
         .min(Comparator.comparingDouble(player::distanceToSqr));
   }

   private static GirlScenePhase cameraConfigPhase(GirlScenePhase phase) {
      return switch (phase) {
         case PAYMENT -> GirlScenePhase.PAYMENT;
         case INTRO -> GirlScenePhase.INTRO;
         default -> GirlScenePhase.ACTIVE;
      };
   }

   private static GirlScenePhase sceneConfigPhase(GirlScenePhase phase) {
      return switch (phase) {
         case PAYMENT -> GirlScenePhase.PAYMENT;
         case INTRO -> GirlScenePhase.INTRO;
         default -> GirlScenePhase.ACTIVE;
      };
   }

   private static String phaseLabel(GirlScenePhase phase) {
      return switch (phase) {
         case PAYMENT -> "Payment";
         case INTRO -> "Intro";
         default -> "Main";
      };
   }
}
