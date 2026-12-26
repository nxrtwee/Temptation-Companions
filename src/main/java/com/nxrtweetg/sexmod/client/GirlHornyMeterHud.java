package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import java.util.Locale;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

/**
 * Frosted-glass scene arousal meter and floating Shift / Space keycap prompts rendered via our
 * shared {@link Ui2D} + Inter SDF engine, matching Temptation Companions' visual language.
 * Preserves all fill, slide-in, finishing, and key-state behaviors of {@link GirlHornyMeter}.
 */
@Environment(EnvType.CLIENT)
public final class GirlHornyMeterHud {
   private static final float MARGIN_X = 10.0F;
   private static final float MARGIN_Y = 10.0F;
   private static final float CARD_W = 46.0F;
   private static final float CARD_H = 132.0F;
   private static final float CARD_RADIUS = 13.0F;

   private static final float TRACK_W = 14.0F;
   private static final float TRACK_H = 86.0F;
   private static final float TRACK_RADIUS = 7.0F;

   private static final float KEY_H = 19.0F;
   private static final float KEY_GAP = 6.0F;

   private static float pulseTime = 0.0F;
   private static float readyAnim = 0.0F;
   private static float shiftPressAnim = 0.0F;
   private static float spacePressAnim = 0.0F;

   private GirlHornyMeterHud() {
   }

   public static void render(GuiGraphicsExtractor ctx, DeltaTracker tickCounter) {
      if (!GirlHornyMeter.isVisible()) {
         GirlHornyMeter.resetAnimation();
         readyAnim = 0.0F;
         shiftPressAnim = 0.0F;
         spacePressAnim = 0.0F;
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      float dt = Math.min(1.5F, tickCounter.getGameTimeDeltaTicks());
      pulseTime += dt;

      // Smooth slide-in from the left & soft cubic easing
      float slide = Math.min(1.0F, GirlHornyMeter.slideIn() + dt / 18.0F);
      GirlHornyMeter.setSlideIn(slide);
      float slideEase = 1.0F - (float)Math.pow(1.0F - slide, 3.0);

      double targetFill = Math.clamp(GirlHornyMeter.fill(), 0.0, 1.0);
      double fill = Mth.lerp(Math.min(1.0, dt * 0.22), GirlHornyMeter.displayedFill(), targetFill);
      GirlHornyMeter.setDisplayedFill(fill);
      float fillF = (float)Math.clamp(fill, 0.0, 1.0);

      boolean finishing = GirlHornyMeter.isFinishing();
      boolean full = GirlHornyMeter.isFull();

      float finishAlpha = 1.0F;
      float finishOffsetY = 0.0F;
      if (finishing) {
         float rise = Math.min(1.0F, GirlHornyMeter.finishSlide() + dt / 14.0F);
         GirlHornyMeter.setFinishSlide(rise);
         float riseEase = rise * rise * (3.0F - 2.0F * rise);
         finishOffsetY = -riseEase * 24.0F;
         finishAlpha = Math.max(0.0F, 1.0F - riseEase);
      }

      float alpha = slideEase * finishAlpha;
      if (alpha <= 0.01F) {
         return;
      }

      readyAnim = full && !finishing
         ? Math.min(1.0F, readyAnim + dt / 7.0F)
         : Math.max(0.0F, readyAnim - dt / 6.0F);
      float readyEase = 1.0F - (float)Math.pow(1.0F - readyAnim, 3.0);

      boolean shiftDown = mc.options.keyShift.isDown();
      boolean spaceDown = mc.options.keyJump.isDown();
      shiftPressAnim = Mth.lerp(Math.min(1.0F, dt * 0.55F), shiftPressAnim, shiftDown ? 1.0F : 0.0F);
      spacePressAnim = Mth.lerp(Math.min(1.0F, dt * 0.55F), spacePressAnim, spaceDown ? 1.0F : 0.0F);

      float cardX = Mth.lerp(slideEase, -CARD_W - 14.0F, MARGIN_X);
      float cardY = MARGIN_Y + finishOffsetY;
      float pulse = 0.5F + 0.5F * (float)Math.sin(pulseTime * 0.24F);

      // Main frosted-glass meter card
      int glowCol = UiTheme.lerpColor(UiTheme.GLOW_VIOLET, UiTheme.GLOW_PINK, Math.max(fillF * 0.85F, readyEase));
      float glowSpread = 7.0F + readyEase * (3.0F + pulse * 3.0F);
      Ui2D.glassCard(
         ctx, cardX, cardY, CARD_W, CARD_H, CARD_RADIUS,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, alpha),
         UiTheme.withAlpha(full ? UiTheme.BORDER_PINK : UiTheme.lerpColor(0xA8C49AFF, UiTheme.BORDER_PINK, fillF), alpha),
         UiTheme.withAlpha(full ? UiTheme.BORDER_LAVENDER : UiTheme.BORDER_VIOLET, alpha),
         UiTheme.withAlpha(glowCol, alpha * (0.62F + readyEase * 0.35F)),
         glowSpread, 1.15F + readyEase * 0.35F
      );

      // Top heart icon (gently pulses when full)
      float heartSize = 11.0F + readyEase * (0.6F + pulse * 1.4F);
      float heartCx = cardX + CARD_W * 0.5F;
      float heartCy = cardY + 13.0F;
      if (readyEase > 0.05F || fillF > 0.5F) {
         Ui2D.glow(ctx, heartCx - 6.0F, heartCy - 6.0F, 12.0F, 12.0F, 6.0F, 4.5F,
            UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * Math.max(fillF * 0.55F, readyEase * (0.75F + pulse * 0.25F))));
      }
      int heartTint = UiTheme.lerpColor(UiTheme.TEXT_SECONDARY, UiTheme.ACCENT_PINK, 0.35F + fillF * 0.65F);
      Ui2D.icon(ctx, UiIcons.HEART, heartCx - heartSize * 0.5F, heartCy - heartSize * 0.5F, heartSize, heartSize,
         UiTheme.withAlpha(heartTint, alpha));

      // Sleek recessed vertical glass track
      float trackX = cardX + (CARD_W - TRACK_W) * 0.5F;
      float trackY = cardY + 24.5F;
      Ui2D.roundedRect(ctx, trackX, trackY, TRACK_W, TRACK_H, TRACK_RADIUS, UiTheme.withAlpha(0xA8120C1B, alpha));
      Ui2D.roundedBorder(ctx, trackX, trackY, TRACK_W, TRACK_H, TRACK_RADIUS, 0.75F,
         UiTheme.withAlpha(0x38D5B8FF, alpha));

      // Subtle quarter tick marks inside the track for crisp readability
      for (int i = 1; i <= 3; i++) {
         float ty = trackY + TRACK_H * (i / 4.0F);
         Ui2D.roundedRect(ctx, trackX + 3.0F, ty - 0.3F, TRACK_W - 6.0F, 0.6F, 0.3F, UiTheme.withAlpha(0x28FFFFFF, alpha));
      }

      // Luminous gradient progress fill rising from bottom
      float innerPad = 2.0F;
      float maxFillH = TRACK_H - innerPad * 2.0F;
      float fillH = Math.max(0.0F, maxFillH * fillF);
      if (fillH > 0.5F) {
         float fw = TRACK_W - innerPad * 2.0F;
         float fx = trackX + innerPad;
         float fy = trackY + innerPad + (maxFillH - fillH);
         float fr = Math.min(fw * 0.5F, fillH * 0.5F);

         // Soft inner halo behind rising fluid
         Ui2D.glow(ctx, fx, fy, fw, fillH, fr, 3.5F + readyEase * 2.5F,
            UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * (0.45F + fillF * 0.4F + readyEase * pulse * 0.25F)));

         int topCol = full
            ? UiTheme.lerpColor(0xFFFFA8DC, 0xFFFFD8F0, pulse)
            : UiTheme.lerpColor(0xFFE09BFF, 0xFFFF9BD0, fillF);
         int botCol = full ? 0xFFBC74F8 : 0xFF8C5CE8;
         Ui2D.roundedVerticalGradient(ctx, fx, fy, fw, fillH, fr,
            UiTheme.withAlpha(topCol, alpha), UiTheme.withAlpha(botCol, alpha));

         // Crisp specular highlight strip along the left edge of the fill
         if (fillH > 8.0F) {
            Ui2D.roundedRect(ctx, fx + 1.8F, fy + 2.5F, 1.4F, fillH - 5.0F, 0.7F,
               UiTheme.withAlpha(0x55FFFFFF, alpha));
         }
      }

      // Twinkling sparkles when ready to climax
      if (readyEase > 0.05F) {
         float spAlpha = alpha * readyEase;
         Ui2D.sparkle(ctx, cardX + CARD_W - 6.0F, cardY + 18.0F, 2.6F + pulse * 0.9F,
            UiTheme.withAlpha(0xFFFFF4FA, spAlpha * (0.75F + pulse * 0.25F)));
         Ui2D.sparkle(ctx, cardX + 6.5F, trackY + 14.0F, 2.1F + (1.0F - pulse) * 0.8F,
            UiTheme.withAlpha(0xFFE5C4FF, spAlpha * 0.88F));
      }

      // Percentage readout at bottom of card
      int pct = Math.clamp(Math.round((float)(fill * 100.0)), 0, 100);
      String pctText = pct + "%";
      int pctColor = full
         ? UiTheme.lerpColor(UiTheme.ACCENT_PINK, 0xFFFFFFFF, pulse * 0.45F)
         : UiTheme.TEXT_PRIMARY;
      Ui2D.centeredText(ctx, UiFontWeight.BOLD, pctText, cardX + CARD_W * 0.5F, cardY + CARD_H - 15.5F, 7.2F,
         UiTheme.withAlpha(pctColor, alpha), true);

      // Floating SHIFT keycap prompt (below the meter card)
      if (GirlHornyMeter.showThrustButton() && !finishing) {
         String keyLabel = shortKeyName(mc.options.keyShift.getTranslatedKeyMessage().getString(), "SHIFT");
         String actionHint = I18n.get("gui.sexmod.hud.shift_hint");
         drawKeyPrompt(ctx, cardX, cardY + CARD_H + KEY_GAP, keyLabel, actionHint,
            shiftPressAnim, false, alpha, pulse);
      }

      // Floating SPACE keycap prompt (pops in beside the meter card when full!)
      if (readyEase > 0.01F && !finishing) {
         String keyLabel = shortKeyName(mc.options.keyJump.getTranslatedKeyMessage().getString(), "SPACE");
         String actionHint = I18n.get("gui.sexmod.hud.space_hint");
         float popX = cardX + CARD_W + 8.0F + (1.0F - readyEase) * -8.0F;
         float popY = cardY + 26.0F;
         drawKeyPrompt(ctx, popX, popY, keyLabel, actionHint,
            spacePressAnim, true, alpha * readyEase, pulse);
      }
   }

   private static void drawKeyPrompt(
      GuiGraphicsExtractor ctx,
      float x,
      float y,
      String keyLabel,
      String actionHint,
      float pressAnim,
      boolean accentPulse,
      float alpha,
      float pulse
   ) {
      float keyFont = 6.6F;
      float hintFont = 6.5F;
      float keyCapW = Math.max(28.0F, Ui2D.textWidth(UiFontWeight.BOLD, keyLabel, keyFont) + 12.0F);
      float hintW = actionHint != null && !actionHint.isEmpty()
         ? Ui2D.textWidth(UiFontWeight.MEDIUM, actionHint, hintFont) + 9.0F
         : 0.0F;
      float totalW = keyCapW + hintW + 6.0F;
      float r = 7.5F;

      // Outer glass pill container holding both keycap and compact action caption
      int borderL = accentPulse
         ? UiTheme.lerpColor(UiTheme.BORDER_PINK, 0xFFFFD8F0, pulse * 0.5F)
         : UiTheme.lerpColor(0x66D4B8FF, UiTheme.BORDER_PINK, pressAnim);
      int borderR = accentPulse ? UiTheme.BORDER_LAVENDER : UiTheme.BORDER_VIOLET;
      int glowCol = accentPulse
         ? UiTheme.GLOW_PINK
         : UiTheme.lerpColor(UiTheme.SHADOW_SOFT, UiTheme.GLOW_VIOLET, pressAnim);
      float glowSpread = accentPulse ? 5.5F + pulse * 3.0F : (3.5F + pressAnim * 3.0F);

      Ui2D.glassCard(
         ctx, x, y, totalW, KEY_H, r,
         UiTheme.withAlpha(accentPulse ? 0xCC281D36 : UiTheme.GLASS_BG_DARK_TOP, alpha),
         UiTheme.withAlpha(accentPulse ? 0xDC1A1226 : UiTheme.GLASS_BG_DARK_BOTTOM, alpha),
         UiTheme.withAlpha(borderL, alpha),
         UiTheme.withAlpha(borderR, alpha),
         UiTheme.withAlpha(glowCol, alpha * (accentPulse ? 0.78F + pulse * 0.22F : 0.65F)),
         glowSpread, 0.95F + pressAnim * 0.35F
      );

      // Physical tactile keycap inset inside left side of pill
      float capH = 13.0F;
      float capX = x + 3.0F;
      float capY = y + (KEY_H - capH) * 0.5F - 0.5F + pressAnim * 1.1F;
      float capR = 4.5F;

      // Subtle bevel bottom edge when unpressed
      if (pressAnim < 0.92F) {
         Ui2D.roundedRect(ctx, capX, capY + 1.4F, keyCapW, capH, capR,
            UiTheme.withAlpha(0x700B0612, alpha * (1.0F - pressAnim * 0.85F)));
      }

      int activeAmt = Math.round(Math.max(pressAnim, accentPulse ? pulse * 0.45F : 0.0F) * 100.0F);
      float activeF = activeAmt / 100.0F;
      int capTop = UiTheme.lerpColor(0xD83A2F4D, UiTheme.TAB_PINK_TOP, activeF);
      int capBot = UiTheme.lerpColor(0xE0251D33, UiTheme.TAB_VIOLET_BOTTOM, activeF);
      Ui2D.roundedVerticalGradient(ctx, capX, capY, keyCapW, capH, capR,
         UiTheme.withAlpha(capTop, alpha), UiTheme.withAlpha(capBot, alpha));
      Ui2D.roundedBorderHorizontal(ctx, capX, capY, keyCapW, capH, capR, 0.8F,
         UiTheme.withAlpha(UiTheme.lerpColor(0x88F0E0FF, 0xFFFFFFFF, activeF), alpha),
         UiTheme.withAlpha(UiTheme.lerpColor(0x66C49AFF, UiTheme.BORDER_PINK, activeF), alpha));

      Ui2D.centeredText(ctx, UiFontWeight.BOLD, keyLabel, capX + keyCapW * 0.5F,
         capY + (capH - keyFont) * 0.5F - 0.4F, keyFont,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), activeF > 0.2F);

      if (actionHint != null && !actionHint.isEmpty()) {
         Ui2D.text(ctx, UiFontWeight.MEDIUM, actionHint, capX + keyCapW + 5.0F,
            y + (KEY_H - hintFont) * 0.5F - 0.5F, hintFont,
            UiTheme.withAlpha(accentPulse ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY, alpha), accentPulse);
      }
   }

   private static String shortKeyName(String raw, String fallback) {
      if (raw == null || raw.isBlank()) {
         return fallback;
      }
      String clean = raw.trim().toUpperCase(Locale.ROOT);
      if (clean.contains("SHIFT") || clean.contains("СКРАД")) {
         return "SHIFT";
      }
      if (clean.contains("SPACE") || clean.contains("ПРОБЕЛ")) {
         return "SPACE";
      }
      return clean.length() > 7 ? clean.substring(0, 7) : clean;
   }
}
