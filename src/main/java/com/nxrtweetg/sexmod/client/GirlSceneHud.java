package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import java.util.Comparator;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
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
         GirlCompanionStatsHud.render(context, tickCounter);

         Optional<SceneGirlEntity> optional = findOwnedGirl(minecraft.player);
         if (!optional.isEmpty()) {
            SceneGirlEntity girl = optional.get();
            int right = context.guiWidth() - 4;
            int y = 4;

            if (girl.isSceneFrozenTracked()) {
               drawRight(context, minecraft, "[Frozen]", right, y, -2695449);
            }
         }
      }
   }

   private static void drawRight(GuiGraphics context, Minecraft minecraft, String text, int rightX, int y, int color) {
      context.drawString(minecraft.font, Component.literal(text), rightX - minecraft.font.width(text), y, color, true);
   }

   static Optional<SceneGirlEntity> findOwnedGirl(Player player) {
      return player.level()
         .getEntitiesOfClass(SceneGirlEntity.class, player.getBoundingBox().inflate(24.0), entity -> entity.isAlive())
         .stream()
         .filter(entity -> entity.trackedActivePlayer().map(uuid -> uuid.equals(player.getUUID())).orElse(false))
         .min(Comparator.comparingDouble(player::distanceToSqr));
   }
}
