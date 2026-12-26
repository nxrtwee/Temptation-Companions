package com.nxrtweetg.sexmod.client.ui.widget;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Shared frosted-glass widgets used across Settings, Home Settings, Scene Controls, Status,
 * and future screens so every mod screen shares one cohesive visual language.
 */
@Environment(EnvType.CLIENT)
public final class UiGlassWidgets {
   private UiGlassWidgets() {
   }

   public static void pillButton(
      GuiGraphicsExtractor ctx, float x, float y, float w, float h, String label,
      boolean accent, boolean enabled, float alpha, float mx, float my
   ) {
      boolean hovered = enabled && Ui2D.isHovered(mx, my, x, y, w, h);
      float r = Math.min(h * 0.5F, 9.0F);
      if (hovered) {
         Ui2D.glow(ctx, x, y, w, h, r, 5.0F,
            UiTheme.withAlpha(accent ? UiTheme.GLOW_PINK : UiTheme.GLOW_VIOLET, alpha * 0.85F));
      }
      int top, bot, borderL, borderR, fg;
      if (!enabled) {
         top = 0x481B1624;
         bot = 0x5214101B;
         borderL = 0x26FFFFFF;
         borderR = 0x20C49AFF;
         fg = UiTheme.TEXT_MUTED;
      } else if (accent) {
         top = hovered ? UiTheme.TAB_PINK_TOP : UiTheme.withAlpha(UiTheme.TAB_PINK_TOP, 0.72F);
         bot = hovered ? UiTheme.TAB_PINK_BOTTOM : UiTheme.withAlpha(UiTheme.TAB_PINK_BOTTOM, 0.72F);
         borderL = hovered ? UiTheme.BORDER_PINK : 0xD0F4A4D0;
         borderR = hovered ? UiTheme.BORDER_LAVENDER : 0xB8C49AFF;
         fg = UiTheme.TEXT_PRIMARY;
      } else {
         top = hovered ? UiTheme.BUTTON_GLASS_HOVER_TOP : UiTheme.BUTTON_GLASS_TOP;
         bot = hovered ? UiTheme.BUTTON_GLASS_HOVER_BOTTOM : UiTheme.BUTTON_GLASS_BOTTOM;
         borderL = hovered ? UiTheme.BORDER_PINK : 0x50E8CEFA;
         borderR = hovered ? UiTheme.BORDER_LAVENDER : 0x42A684F0;
         fg = UiTheme.TEXT_PRIMARY;
      }

      Ui2D.roundedVerticalGradient(ctx, x, y, w, h, r, UiTheme.withAlpha(top, alpha), UiTheme.withAlpha(bot, alpha));
      Ui2D.roundedBorderHorizontal(ctx, x, y, w, h, r, hovered ? 1.1F : 0.8F,
         UiTheme.withAlpha(borderL, alpha), UiTheme.withAlpha(borderR, alpha));

      float fontSize = Math.min(7.8F, h * 0.43F);
      String fit = Ui2D.ellipsis(UiFontWeight.SEMIBOLD, label, fontSize, w - 10.0F);
      Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, fit, x + w * 0.5F,
         y + (h - fontSize) * 0.5F - 0.5F, fontSize, UiTheme.withAlpha(fg, alpha), enabled);
   }

   public static void togglePill(
      GuiGraphicsExtractor ctx, float x, float y, float w, float h, String label,
      boolean active, float alpha, float mx, float my
   ) {
      boolean hovered = Ui2D.isHovered(mx, my, x, y, w, h);
      float r = Math.min(h * 0.5F, 8.5F);
      if (hovered || active) {
         Ui2D.glow(ctx, x, y, w, h, r, hovered ? 5.0F : 3.5F,
            UiTheme.withAlpha(active ? UiTheme.GLOW_VIOLET : UiTheme.GLOW_PINK, alpha * (hovered ? 0.85F : 0.45F)));
      }
      int top = active
         ? (hovered ? UiTheme.TAB_VIOLET_TOP : UiTheme.withAlpha(UiTheme.TAB_VIOLET_TOP, 0.72F))
         : (hovered ? UiTheme.BUTTON_GLASS_HOVER_TOP : UiTheme.BUTTON_GLASS_TOP);
      int bot = active
         ? (hovered ? UiTheme.TAB_VIOLET_BOTTOM : UiTheme.withAlpha(UiTheme.TAB_VIOLET_BOTTOM, 0.72F))
         : (hovered ? UiTheme.BUTTON_GLASS_HOVER_BOTTOM : UiTheme.BUTTON_GLASS_BOTTOM);
      Ui2D.roundedVerticalGradient(ctx, x, y, w, h, r, UiTheme.withAlpha(top, alpha), UiTheme.withAlpha(bot, alpha));
      Ui2D.roundedBorderHorizontal(ctx, x, y, w, h, r, hovered ? 1.1F : 0.85F,
         UiTheme.withAlpha(active ? UiTheme.BORDER_PINK : (hovered ? UiTheme.BORDER_LAVENDER : 0x4CE8CEFA), alpha),
         UiTheme.withAlpha(active ? UiTheme.BORDER_LAVENDER : 0x3EA684F0, alpha));

      Ui2D.circle(ctx, x + 8.5F, y + h * 0.5F, 2.5F,
         UiTheme.withAlpha(active ? UiTheme.STATUS_ACTIVE : UiTheme.TEXT_MUTED, alpha));

      float fontSize = Math.min(7.5F, h * 0.42F);
      String fit = Ui2D.ellipsis(UiFontWeight.SEMIBOLD, label, fontSize, w - 20.0F);
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, fit, x + 14.5F, y + (h - fontSize) * 0.5F - 0.5F,
         fontSize, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), active);
   }

   public static void miniChip(
      GuiGraphicsExtractor ctx, float x, float y, float w, float h, String label,
      boolean enabled, float alpha, float mx, float my
   ) {
      boolean hovered = enabled && Ui2D.isHovered(mx, my, x, y, w, h);
      float r = 5.5F;
      int top = !enabled ? 0x3A191422 : (hovered ? 0xC05A4376 : 0x88281F36);
      int bot = !enabled ? 0x44130F1A : (hovered ? 0xD03B2A50 : 0x991C1527);
      Ui2D.roundedVerticalGradient(ctx, x, y, w, h, r, UiTheme.withAlpha(top, alpha), UiTheme.withAlpha(bot, alpha));
      Ui2D.roundedBorderHorizontal(ctx, x, y, w, h, r, hovered ? 1.0F : 0.7F,
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_PINK : (enabled ? 0x52C49AFF : 0x24FFFFFF), alpha),
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_LAVENDER : (enabled ? 0x42A684F0 : 0x1EFFFFFF), alpha));
      float fontSize = Math.min(7.0F, h * 0.44F);
      Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, label, x + w * 0.5F,
         y + (h - fontSize) * 0.5F - 0.4F, fontSize,
         UiTheme.withAlpha(enabled ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED, alpha), false);
   }

   public static void iconCircleButton(
      GuiGraphicsExtractor ctx, float cx, float cy, float r, Identifier iconId,
      boolean enabled, float alpha, float mx, float my
   ) {
      boolean hovered = enabled && circleHovered(mx, my, cx, cy, r + 1.5F);
      if (hovered) {
         Ui2D.glow(ctx, cx - r, cy - r, r * 2.0F, r * 2.0F, r, 6.0F, UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.85F));
      }
      Ui2D.circle(ctx, cx, cy, r, UiTheme.withAlpha(hovered ? 0xD0512F54 : (enabled ? 0xA0261D32 : 0x481B1624), alpha));
      Ui2D.circleRing(ctx, cx, cy, r, 0.9F,
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_PINK : (enabled ? 0x70FFFFFF : 0x28FFFFFF), alpha),
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_LAVENDER : (enabled ? 0x58E0D0FF : 0x20FFFFFF), alpha));
      float is = r * 0.82F;
      Ui2D.icon(ctx, iconId, cx - is * 0.5F, cy - is * 0.5F, is, is,
         UiTheme.withAlpha(enabled ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED, alpha));
   }

   public static void glassInputFrame(GuiGraphicsExtractor ctx, float x, float y, float w, float h, boolean focused, float alpha) {
      float r = 5.5F;
      if (focused) {
         Ui2D.glow(ctx, x, y, w, h, r, 3.5F, UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.45F));
      }
      Ui2D.roundedRect(ctx, x, y, w, h, r, UiTheme.withAlpha(focused ? 0xC81C1429 : 0xA0161020, alpha));
      Ui2D.roundedBorderHorizontal(ctx, x, y, w, h, r, focused ? 1.05F : 0.75F,
         UiTheme.withAlpha(focused ? UiTheme.BORDER_PINK : 0x48C49AFF, alpha),
         UiTheme.withAlpha(focused ? UiTheme.BORDER_LAVENDER : 0x38A684F0, alpha));
   }

   public static void sectionHeader(GuiGraphicsExtractor ctx, float x, float y, float w, String title, float alpha) {
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, title, x, y, 7.2F, UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha), false);
      float lineY = y + 10.0F;
      Ui2D.roundedHorizontalGradient(ctx, x, lineY, w, 0.8F, 0.4F,
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha * 0.55F),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, alpha * 0.08F));
   }

   public static boolean circleHovered(double mx, double my, float cx, float cy, float r) {
      double dx = mx - cx;
      double dy = my - cy;
      return dx * dx + dy * dy <= r * r;
   }
}
