package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

@OnlyIn(Dist.CLIENT)
public final class GirlSceneHud {
   private GirlSceneHud() {
   }

   public static void register(IEventBus modEventBus) {
      modEventBus.addListener((RegisterGuiLayersEvent event) -> event.registerAboveAll(
         ResourceLocation.fromNamespaceAndPath(SexmodMod.MOD_ID, "scene_fade"),
         GirlSceneHud::renderFade
      ));
      NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> render(event.getGuiGraphics(), event.getPartialTick()));
   }

   private static void renderFade(GuiGraphics context, DeltaTracker tickCounter) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || minecraft.level == null || minecraft.options.hideGui) {
         return;
      }

      float fadeAlpha = GirlSceneTransitionFade.getAlpha(tickCounter.getGameTimeDeltaPartialTick(false));
      if (fadeAlpha > 0.0F) {
         int alpha = (int)(fadeAlpha * 255.0F);
         int color = (alpha << 24);
         context.flush();
         RenderSystem.disableDepthTest();
         RenderSystem.enableBlend();
         context.pose().pushPose();
         context.pose().translate(0.0F, 0.0F, 4000.0F);
         context.fill(0, 0, context.guiWidth(), context.guiHeight(), color);
         context.flush();
         context.pose().popPose();
         RenderSystem.enableDepthTest();
      }
   }

   private static void render(GuiGraphics context, DeltaTracker tickCounter) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui) {
         GirlHornyMeterHud.render(context, tickCounter);
         com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.render(context, tickCounter);
         com.nxrtweetg.sexmod.client.ui.hud.GirlToastHud.render(context, tickCounter);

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
}
