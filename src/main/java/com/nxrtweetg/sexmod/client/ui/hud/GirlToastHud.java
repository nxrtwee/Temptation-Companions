package com.nxrtweetg.sexmod.client.ui.hud;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.network.CompanionToastPayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;

/**
 * Compact frosted-glass toast notifications rendered in the top-right corner via {@link Ui2D}.
 * Used for companion events, order confirmations, warnings, and system notices instead of chat spam.
 */
@Environment(EnvType.CLIENT)
public final class GirlToastHud {
   private static final int MAX_TOASTS = 3;
   private static final float DURATION_TICKS = 88.0F;
   private static final float FADE_IN_TICKS = 6.0F;
   private static final float FADE_OUT_TICKS = 14.0F;
   private static final float TOAST_GAP = 4.0F;
   private static final float MARGIN_RIGHT = 6.0F;
   private static final float MARGIN_TOP = 6.0F;
   private static final float TITLE_SIZE = 6.6F;
   private static final float BODY_SIZE = 6.8F;
   private static final float LINE_H = 8.8F;

   private static final List<Toast> TOASTS = new ArrayList<>();

   private GirlToastHud() {
   }

   public static void pushResolved(String title, String rawText, boolean isKey, String arg0, int kind) {
      String text = rawText;
      if (isKey) {
         if (arg0 != null && !arg0.isEmpty()) {
            String resolvedArg = Language.getInstance().has(arg0) ? I18n.get(arg0) : arg0;
            text = I18n.get(rawText, resolvedArg);
         } else {
            text = I18n.get(rawText);
         }
      }
      String resolvedTitle = (title != null && Language.getInstance().has(title))
         ? I18n.get(title)
         : title;
      push(resolvedTitle, text, kind);
   }

   public static void push(String title, String text, int kind) {
      if (text == null || text.isBlank()) {
         return;
      }
      TOASTS.add(new Toast(title != null ? title : "", text.trim(), kind));
      while (TOASTS.size() > MAX_TOASTS) {
         TOASTS.remove(0);
      }
   }

   public static void clear() {
      TOASTS.clear();
   }

   public static void render(GuiGraphicsExtractor ctx, DeltaTracker tickCounter) {
      if (TOASTS.isEmpty()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == null || mc.gui.screen() != null) {
         return;
      }

      float dt = Math.min(1.5F, tickCounter.getGameTimeDeltaTicks());
      for (int i = TOASTS.size() - 1; i >= 0; i--) {
         Toast t = TOASTS.get(i);
         t.ageTicks += dt;
         if (t.ageTicks >= DURATION_TICKS) {
            TOASTS.remove(i);
         }
      }
      if (TOASTS.isEmpty()) {
         return;
      }

      float guiW = ctx.guiWidth();
      float maxW = Math.min(168.0F, guiW * 0.34F);
      float minW = 94.0F;
      float cursorY = MARGIN_TOP;

      for (Toast t : TOASTS) {
         List<String> lines = GirlDialogueHud.wrapText(UiFontWeight.MEDIUM, t.text, BODY_SIZE, maxW - 24.0F);
         if (lines.isEmpty()) {
            continue;
         }

         boolean hasTitle = !t.title.isEmpty();
         float widest = hasTitle ? Ui2D.textWidth(UiFontWeight.SEMIBOLD, t.title, TITLE_SIZE) + 10.0F : 0.0F;
         for (String line : lines) {
            widest = Math.max(widest, Ui2D.textWidth(UiFontWeight.MEDIUM, line, BODY_SIZE));
         }
         float w = Math.clamp(widest + 22.0F, minW, maxW);
         float h = 9.5F + (hasTitle ? 8.5F : 0.0F) + lines.size() * LINE_H;

         float fadeIn = Math.min(1.0F, t.ageTicks / FADE_IN_TICKS);
         float easeIn = 1.0F - (float)Math.pow(1.0F - fadeIn, 3.0);
         float fadeOut = t.ageTicks > DURATION_TICKS - FADE_OUT_TICKS
            ? Math.max(0.0F, (DURATION_TICKS - t.ageTicks) / FADE_OUT_TICKS)
            : 1.0F;
         float alpha = easeIn * fadeOut;

         float targetX = guiW - MARGIN_RIGHT - w;
         float drawX = targetX + (1.0F - easeIn) * 18.0F;
         if (!t.yInit) {
            t.smoothY = cursorY;
            t.yInit = true;
         } else {
            t.smoothY += (cursorY - t.smoothY) * Math.min(1.0F, dt * 0.42F);
         }

         if (alpha > 0.01F) {
            int accent = accentFor(t.kind);
            int glow = UiTheme.setAlpha(accent & 0x00FFFFFF, 0.32F * alpha);
            Ui2D.glassCard(
               ctx, drawX, t.smoothY, w, h, 8.5F,
               UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, alpha),
               UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, alpha),
               UiTheme.withAlpha(accent, alpha * 0.85F),
               UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha * 0.72F),
               glow,
               5.5F,
               1.0F
            );

            // Colored left pill indicator
            Ui2D.roundedRect(ctx, drawX + 5.0F, t.smoothY + 6.5F, 2.2F, h - 13.0F, 1.1F,
               UiTheme.withAlpha(accent, alpha * 0.95F));

            float ty = t.smoothY + 5.0F;
            float tx = drawX + 11.5F;
            if (hasTitle) {
               Ui2D.text(ctx, UiFontWeight.SEMIBOLD, t.title, tx, ty, TITLE_SIZE,
                  UiTheme.withAlpha(accent, alpha), false);
               ty += 8.5F;
            }
            for (String line : lines) {
               Ui2D.text(ctx, UiFontWeight.MEDIUM, line, tx, ty, BODY_SIZE,
                  UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);
               ty += LINE_H;
            }
         }

         cursorY += h + TOAST_GAP;
      }
   }

   private static int accentFor(int kind) {
      return switch (kind) {
         case CompanionToastPayload.KIND_SUCCESS -> UiTheme.STATUS_ACTIVE;
         case CompanionToastPayload.KIND_WARN -> UiTheme.STATUS_WARN;
         case CompanionToastPayload.KIND_DANGER -> UiTheme.STATUS_DANGER;
         default -> UiTheme.ACCENT_LAVENDER;
      };
   }

   private static final class Toast {
      final String title;
      final String text;
      final int kind;
      float ageTicks;
      float smoothY;
      boolean yInit;

      Toast(String title, String text, int kind) {
         this.title = title;
         this.text = text;
         this.kind = kind;
      }
   }
}
