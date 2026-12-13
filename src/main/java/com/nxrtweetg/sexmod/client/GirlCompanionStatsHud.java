package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Transient bottom-right HUD card displaying a nearby companion's HP and hunger.
 * Appears smoothly on keypress, holds for ~2.5s, and fades out without cluttering the screen.
 */
@OnlyIn(Dist.CLIENT)
public final class GirlCompanionStatsHud {
   private static final int FADE_IN_TICKS = 6;
   private static final int HOLD_TICKS = 50;
   private static final int FADE_OUT_TICKS = 12;
   private static final int TOTAL_TICKS = FADE_IN_TICKS + HOLD_TICKS + FADE_OUT_TICKS;

   private static UUID targetGirlId;
   private static int remainingTicks;
   private static int prevRemainingTicks;

   private GirlCompanionStatsHud() {
   }

   public static void trigger(Minecraft client) {
      if (client.player == null || client.level == null) {
         return;
      }
      GirlEntity girl = findTargetGirl(client);
      if (girl == null) {
         return;
      }
      targetGirlId = girl.getUUID();
      if (remainingTicks <= 0) {
         remainingTicks = TOTAL_TICKS;
         prevRemainingTicks = TOTAL_TICKS;
      } else {
         // Refresh hold timer smoothly while already visible
         remainingTicks = TOTAL_TICKS - FADE_IN_TICKS;
         prevRemainingTicks = remainingTicks;
      }
   }

   public static void tick() {
      prevRemainingTicks = remainingTicks;
      if (remainingTicks > 0) {
         remainingTicks--;
         if (remainingTicks == 0) {
            targetGirlId = null;
         }
      }
   }

   static void render(GuiGraphics context, DeltaTracker tickCounter) {
      if (remainingTicks <= 0 && prevRemainingTicks <= 0) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player == null || minecraft.level == null) {
         return;
      }
      GirlEntity girl = resolveTrackedGirl(minecraft);
      if (girl == null) {
         return;
      }

      float partial = tickCounter.getGameTimeDeltaPartialTick(false);
      float interpRemaining = Mth.lerp(partial, (float)prevRemainingTicks, (float)remainingTicks);
      float elapsed = TOTAL_TICKS - interpRemaining;
      float alpha;
      if (elapsed < FADE_IN_TICKS) {
         alpha = Mth.clamp(elapsed / FADE_IN_TICKS, 0.0F, 1.0F);
      } else if (interpRemaining <= FADE_OUT_TICKS) {
         alpha = Mth.clamp(interpRemaining / FADE_OUT_TICKS, 0.0F, 1.0F);
      } else {
         alpha = 1.0F;
      }

      // Smooth cubic ease
      alpha = alpha * alpha * (3.0F - 2.0F * alpha);
      int textAlpha = Math.round(alpha * 255.0F);
      if (textAlpha < 8) {
         return;
      }

      float hp = Mth.clamp(girl.getHealth(), 0.0F, Math.max(1.0F, girl.getMaxHealth()));
      float maxHp = Math.max(1.0F, girl.getMaxHealth());
      float hpFrac = Mth.clamp(hp / maxHp, 0.0F, 1.0F);

      float hunger = Mth.clamp(girl.trackedHunger(), 0.0F, 20.0F);
      float hungerFrac = Mth.clamp(hunger / 20.0F, 0.0F, 1.0F);

      int boxW = 144;
      int boxH = 48;
      int right = context.guiWidth() - 10;
      int bottom = context.guiHeight() - 10;
      int x = right - boxW;
      int y = bottom - boxH;

      int bgAlpha = Math.round(alpha * 170.0F);
      int borderAlpha = Math.round(alpha * 210.0F);
      int trackAlpha = Math.round(alpha * 180.0F);

      int bgColor = (bgAlpha << 24) | 0x14161D;
      int borderColor = (borderAlpha << 24) | 0x454D66;
      int trackColor = (trackAlpha << 24) | 0x252834;

      // Card background & 1px frame
      context.fill(x, y, right, bottom, bgColor);
      context.fill(x, y, right, y + 1, borderColor);
      context.fill(x, bottom - 1, right, bottom, borderColor);
      context.fill(x, y, x + 1, bottom, borderColor);
      context.fill(right - 1, y, right, bottom, borderColor);

      int padX = x + 7;
      int innerW = boxW - 14;

      String name = girl.getDisplayName().getString();
      Component title = Component.literal(name);
      context.drawString(minecraft.font, title, padX, y + 5, (textAlpha << 24) | 0xF2F4F8, false);

      // Health label & bar
      String hpLabel = String.format("HP %.1f/%.0f", hp, maxHp);
      int barY1 = y + 18;
      context.fill(padX, barY1, padX + innerW, barY1 + 7, trackColor);
      int hpFillW = Math.round(innerW * hpFrac);
      if (hpFillW > 0) {
         context.fill(padX, barY1, padX + hpFillW, barY1 + 7, (textAlpha << 24) | 0xD94555);
      }
      Component hpComp = Component.literal(hpLabel);
      context.drawString(minecraft.font, hpComp, right - 7 - minecraft.font.width(hpComp), y + 5, (textAlpha << 24) | 0xFF9EA8, false);

      // Hunger label & bar
      String foodLabel = String.format("Food %.0f/20", hunger);
      Component foodComp = Component.literal(foodLabel);
      context.drawString(minecraft.font, foodComp, padX, y + 29, (textAlpha << 24) | 0xF5C76B, false);
      int barY2 = y + 39;
      context.fill(padX, barY2, padX + innerW, barY2 + 5, trackColor);
      int foodFillW = Math.round(innerW * hungerFrac);
      if (foodFillW > 0) {
         context.fill(padX, barY2, padX + foodFillW, barY2 + 5, (textAlpha << 24) | 0xE59B34);
      }
   }

   private static GirlEntity resolveTrackedGirl(Minecraft client) {
      if (client.level == null) {
         return null;
      }
      if (targetGirlId != null) {
         for (Entity e : client.level.entitiesForRendering()) {
            if (e instanceof GirlEntity g && g.isAlive() && targetGirlId.equals(g.getUUID())) {
               return g;
            }
         }
      }
      return findTargetGirl(client);
   }

   private static GirlEntity findTargetGirl(Minecraft client) {
      if (client.crosshairPickEntity instanceof GirlEntity picked && picked.isAlive()) {
         return picked;
      }
      Player player = client.player;
      if (player == null || client.level == null) {
         return null;
      }
      List<GirlEntity> nearby = client.level.getEntitiesOfClass(
         GirlEntity.class,
         player.getBoundingBox().inflate(24.0),
         GirlEntity::isAlive
      );
      return nearby.stream()
         .filter(g -> g.isMasterOf(player))
         .min(Comparator.comparingDouble(player::distanceToSqr))
         .or(() -> nearby.stream().min(Comparator.comparingDouble(player::distanceToSqr)))
         .orElse(null);
   }
}
