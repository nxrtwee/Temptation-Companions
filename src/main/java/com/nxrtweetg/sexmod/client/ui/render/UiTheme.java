package com.nxrtweetg.sexmod.client.ui.render;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Shared visual tokens matching the Temptation Companions 1.4 reference style.
 * Screens reference these constants so every version port stays visually identical.
 */
@OnlyIn(Dist.CLIENT)
public final class UiTheme {
   private UiTheme() {
   }

   // Core frosted glass surfaces (tint RGB + overlay opacity over blurred backdrop)
   public static final int GLASS_BG_TOP = 0x9C2B2238;
   public static final int GLASS_BG_BOTTOM = 0xB81D1727;
   public static final int GLASS_BG_DARK_TOP = 0xB4241C30;
   public static final int GLASS_BG_DARK_BOTTOM = 0xC816111F;
   public static final int PILL_DARK_BG = 0xB81C1726;
   public static final int CARD_BG_FALLBACK_TOP = 0xFF3A2C4D;
   public static final int CARD_BG_FALLBACK_BOTTOM = 0xFF1D1628;

   // Pastel pink -> lavender -> violet accent palette from reference
   public static final int ACCENT_PINK = 0xFFF49ACD;
   public static final int ACCENT_PINK_SOFT = 0xFFEC84BA;
   public static final int ACCENT_LAVENDER = 0xFFC59BFF;
   public static final int ACCENT_VIOLET = 0xFF946CF0;
   public static final int ACCENT_VIOLET_SOFT = 0xFFA980F5;

   // Active tab fills (translucent pastel gradients)
   public static final int TAB_PINK_TOP = 0xD8F2A3CF;
   public static final int TAB_PINK_BOTTOM = 0xB8B86A9C;
   public static final int TAB_VIOLET_TOP = 0xD8BE9AFF;
   public static final int TAB_VIOLET_BOTTOM = 0xB87E5EC7;
   public static final int TAB_INTERACT_TOP = 0xD89AC5FF;
   public static final int TAB_INTERACT_BOTTOM = 0xB86A7FC7;

   // Borders & outer glow
   public static final int BORDER_SOFT_LIGHT = 0x80F4DEFA;
   public static final int BORDER_PINK = 0xE6F7A8D3;
   public static final int BORDER_LAVENDER = 0xE6C49AFF;
   public static final int BORDER_VIOLET = 0xCCA684F0;
   public static final int GLOW_PINK = 0x66F08BC4;
   public static final int GLOW_VIOLET = 0x66A879F8;
   public static final int GLOW_BLUE = 0x5584A8FF;
   public static final int PLAYER_BLUE = 0xFF7DBBFF;
   public static final int PLAYER_BLUE_BORDER = 0xE67BB8FF;
   public static final int PLAYER_BLUE_LAVENDER = 0xDDA89BFF;
   public static final int PLAYER_BLUE_GLOW = 0x665B9EFF;
   public static final int SHADOW_SOFT = 0x66090512;

   // Text
   public static final int TEXT_PRIMARY = 0xFFF6F2FA;
   public static final int TEXT_SECONDARY = 0xFFCFC6DE;
   public static final int TEXT_MUTED = 0xFF9C91B0;
   public static final int TEXT_SHADOW = 0x880B0612;

   // Status dots & semantic colors
   public static final int STATUS_IDLE = 0xFFC59BFF;
   public static final int STATUS_ACTIVE = 0xFF7CE8A6;
   public static final int STATUS_WARN = 0xFFF6C26B;
   public static final int STATUS_DANGER = 0xFFFF7A90;
   public static final int HP_BAR_LEFT = 0xFFFF6F91;
   public static final int HP_BAR_RIGHT = 0xFFFF9BB0;
   public static final int HUNGER_BAR_LEFT = 0xFFF2A44D;
   public static final int HUNGER_BAR_RIGHT = 0xFFF7CD6F;

   // Hover / interactive highlights
   public static final int ROW_HOVER_LEFT = 0x42F4A4D0;
   public static final int ROW_HOVER_RIGHT = 0x2AB992FF;
   public static final int BUTTON_GLASS_TOP = 0x7A392E4A;
   public static final int BUTTON_GLASS_BOTTOM = 0x88241D31;
   public static final int BUTTON_GLASS_HOVER_TOP = 0xAA56406E;
   public static final int BUTTON_GLASS_HOVER_BOTTOM = 0xB839294C;

   // Radii
   public static final float RADIUS_PANEL = 14.0F;
   public static final float RADIUS_CARD = 8.0F;
   public static final float RADIUS_ROW = 7.0F;
   public static final float RADIUS_PILL = 999.0F;

   public static int withAlpha(int argb, float alphaMultiplier) {
      int a = Math.clamp(Math.round(((argb >>> 24) & 0xFF) * alphaMultiplier), 0, 255);
      return (a << 24) | (argb & 0x00FFFFFF);
   }

   public static int setAlpha(int rgb, float alpha) {
      int a = Math.clamp(Math.round(alpha * 255.0F), 0, 255);
      return (a << 24) | (rgb & 0x00FFFFFF);
   }

   public static int lerpColor(int a, int b, float t) {
      t = Math.clamp(t, 0.0F, 1.0F);
      int aa = (a >>> 24) & 0xFF, ar = (a >>> 16) & 0xFF, ag = (a >>> 8) & 0xFF, ab = a & 0xFF;
      int ba = (b >>> 24) & 0xFF, br = (b >>> 16) & 0xFF, bg = (b >>> 8) & 0xFF, bb = b & 0xFF;
      int ca = Math.round(aa + (ba - aa) * t);
      int cr = Math.round(ar + (br - ar) * t);
      int cg = Math.round(ag + (bg - ag) * t);
      int cb = Math.round(ab + (bb - ab) * t);
      return (ca << 24) | (cr << 16) | (cg << 8) | cb;
   }
}
