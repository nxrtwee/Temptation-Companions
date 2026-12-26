package com.nxrtweetg.sexmod.client.ui.render;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.font.UiFonts;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Backend-agnostic 2D drawing facade for all Temptation Companions screens &amp; HUDs.
 * Backed by {@link UiGlBackend} (OpenGL 3.3 Core) on Minecraft 1.21.4 / 1.21.1.
 */
@OnlyIn(Dist.CLIENT)
public final class Ui2D {
   public static final int CARET_UP = 0;
   public static final int CARET_DOWN = 1;
   public static final int CARET_LEFT = 2;
   public static final int CARET_RIGHT = 3;

   private Ui2D() {
   }

   public static void roundedRect(GuiGraphics ctx, float x, float y, float w, float h, float r, int color) {
      roundedGradient(ctx, x, y, w, h, r, color, color, color, color);
   }

   public static void roundedVerticalGradient(GuiGraphics ctx, float x, float y, float w, float h, float r, int topColor, int bottomColor) {
      roundedGradient(ctx, x, y, w, h, r, topColor, topColor, bottomColor, bottomColor);
   }

   public static void roundedHorizontalGradient(GuiGraphics ctx, float x, float y, float w, float h, float r, int leftColor, int rightColor) {
      roundedGradient(ctx, x, y, w, h, r, leftColor, rightColor, rightColor, leftColor);
   }

   public static void roundedGradient(GuiGraphics ctx, float x, float y, float w, float h, float r, int tl, int tr, int br, int bl) {
      UiGlBackend.drawSdfQuad(ctx, x, y, w, h, 1.5F, r, 0.0F, 1.0F, 0, 0.0F, tl, tr, br, bl, 0);
   }

   public static void roundedBorder(GuiGraphics ctx, float x, float y, float w, float h, float r, float thickness, int color) {
      roundedBorderGradient(ctx, x, y, w, h, r, thickness, color, color, color, color);
   }

   public static void roundedBorderHorizontal(GuiGraphics ctx, float x, float y, float w, float h, float r, float thickness, int leftColor, int rightColor) {
      roundedBorderGradient(ctx, x, y, w, h, r, thickness, leftColor, rightColor, rightColor, leftColor);
   }

   public static void roundedBorderGradient(GuiGraphics ctx, float x, float y, float w, float h, float r, float thickness, int tl, int tr, int br, int bl) {
      if (w <= 0.0F || h <= 0.0F || thickness <= 0.0F) return;
      UiGlBackend.drawSdfQuad(ctx, x, y, w, h, thickness + 1.5F, r, thickness, 1.0F, 1, 0.0F, tl, tr, br, bl, 0);
   }

   public static void glow(GuiGraphics ctx, float x, float y, float w, float h, float r, float spread, float power, int tl, int tr, int br, int bl) {
      if (w <= 0.0F || h <= 0.0F || spread <= 0.0F) return;
      UiGlBackend.drawSdfQuad(ctx, x, y, w, h, spread + 1.0F, r, 0.0F, spread, 2, power, tl, tr, br, bl, 0);
   }

   public static void glow(GuiGraphics ctx, float x, float y, float w, float h, float r, float spread, int color) {
      glow(ctx, x, y, w, h, r, spread, 2.2F, color, color, color, color);
   }

   public static void glassFill(GuiGraphics ctx, float x, float y, float w, float h, float r, int tintTop, int tintBottom, float sheen) {
      if (w <= 0.0F || h <= 0.0F) return;
      int backdropTex = UiBackdropBlur.captureAndGetTextureId();
      if (backdropTex > 0) {
         UiGlBackend.drawSdfQuad(ctx, x, y, w, h, 1.5F, r, 0.0F, 1.0F, 3, sheen, tintTop, tintTop, tintBottom, tintBottom, backdropTex);
      } else {
         roundedVerticalGradient(ctx, x, y, w, h, r,
            UiTheme.withAlpha(tintTop | 0x20000000, 1.18F),
            UiTheme.withAlpha(tintBottom | 0x20000000, 1.18F));
      }
   }

   public static void glassCard(
      GuiGraphics ctx, float x, float y, float w, float h, float r,
      int tintTop, int tintBottom, int borderLeft, int borderRight, int glowColor, float glowSpread, float borderWidth
   ) {
      if (glowSpread > 0.0F && ((glowColor >>> 24) & 0xFF) > 0) {
         glow(ctx, x, y, w, h, r, glowSpread, 2.1F,
            UiTheme.withAlpha(glowColor, 1.0F), UiTheme.withAlpha(glowColor, 0.9F),
            UiTheme.withAlpha(glowColor, 0.85F), UiTheme.withAlpha(glowColor, 0.9F));
      }
      glassFill(ctx, x, y, w, h, r, tintTop, tintBottom, 0.055F);
      roundedBorderHorizontal(ctx, x, y, w, h, r, borderWidth, borderLeft, borderRight);
   }

   public static void glassCard(GuiGraphics ctx, float x, float y, float w, float h, float r, float alpha) {
      glassCard(
         ctx, x, y, w, h, r,
         UiTheme.withAlpha(UiTheme.GLASS_BG_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_BOTTOM, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, alpha),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, alpha * 0.85F),
         9.0F, 1.15F
      );
   }

   public static void circle(GuiGraphics ctx, float cx, float cy, float radius, int color) {
      roundedRect(ctx, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius, color);
   }

   public static void circleRing(GuiGraphics ctx, float cx, float cy, float radius, float thickness, int leftColor, int rightColor) {
      roundedBorderHorizontal(ctx, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius, thickness, leftColor, rightColor);
   }

   public static void triangleCaret(GuiGraphics ctx, float cx, float cy, float width, float height, int direction, int color) {
      UiGlBackend.drawSdfQuad(ctx, cx - width * 0.5F, cy - height * 0.5F, width, height, 1.5F, 0.45F, 0.0F, 1.0F, 4, direction, color, color, color, color, 0);
   }

   public static void sparkle(GuiGraphics ctx, float cx, float cy, float radius, int color) {
      UiGlBackend.drawSdfQuad(ctx, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius * 0.4F, 0.0F, 0.0F, 1.0F, 5, 0.0F, color, color, color, color, 0);
   }

   public static void icon(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, int tint) {
      AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
      if (tex == null || tex.getId() <= 0) return;
      UiGlBackend.drawTexSdfQuad(ctx, tex.getId(), false, x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F, tint);
   }

   public static void roundedImage(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, float r, float vignette, int tint) {
      AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
      if (tex == null || tex.getId() <= 0) return;
      UiGlBackend.drawTexSdfQuad(ctx, tex.getId(), false, x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, r, vignette, tint);
   }

   public static void entityPortrait(
      GuiGraphics ctx, LivingEntity entity, int x, int y, int size,
      float cornerRadius, float vignette, float yawDeg, float pitchDeg, float scaleMultiplier, float headOffsetY
   ) {
      if (entity == null || size <= 2) return;
      float headSpan = Math.max(0.32F, scaleMultiplier);
      float fitScale = (size * 0.68F) / headSpan;
      Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI).rotateY((float)Math.toRadians(yawDeg));
      Quaternionf camAngle = new Quaternionf().rotateX((float)Math.toRadians(-pitchDeg * 0.5F));
      UiPortraitRenderer.renderPortrait(ctx, entity, x, y, size, size, cornerRadius, vignette,
         fitScale, new Vector3f(0.0F, headOffsetY, 0.0F), rot, camAngle);
   }

   public static void entityFullBody(
      GuiGraphics ctx, LivingEntity entity, int x, int y, int width, int height, float mouseX, float mouseY
   ) {
      if (entity == null || width <= 4 || height <= 4) return;
      float cy = y + height * 0.45F;
      float relY = (float)Math.atan((cy - mouseY) / 65.0F);
      Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI);
      Quaternionf camRot = new Quaternionf().rotateX(relY * 0.25F);
      rot.mul(camRot);
      float entityH = Math.max(1.2F, entity.getBbHeight());
      float fitScale = (height * 0.78F) / entityH;
      UiPortraitRenderer.renderPortrait(ctx, entity, x, y, width, height, 10.0F, 0.0F,
         fitScale, new Vector3f(0.0F, entityH * 0.5F, 0.0F), rot, camRot);
   }

   public static void text(GuiGraphics ctx, UiFontWeight weight, String text, float x, float y, float size, int color, boolean shadow) {
      UiFonts.get(weight).draw(ctx, text, x, y, size, color, shadow);
   }

   public static void text(GuiGraphics ctx, String text, float x, float y, float size, int color) {
      UiFonts.regular().draw(ctx, text, x, y, size, color, true);
   }

   public static void centeredText(GuiGraphics ctx, UiFontWeight weight, String text, float cx, float y, float size, int color, boolean shadow) {
      float w = UiFonts.get(weight).width(text, size);
      UiFonts.get(weight).draw(ctx, text, cx - w * 0.5F, y, size, color, shadow);
   }

   public static void rightText(GuiGraphics ctx, UiFontWeight weight, String text, float rightX, float y, float size, int color, boolean shadow) {
      float w = UiFonts.get(weight).width(text, size);
      UiFonts.get(weight).draw(ctx, text, rightX - w, y, size, color, shadow);
   }

   public static float textWidth(UiFontWeight weight, String text, float size) {
      return UiFonts.get(weight).width(text, size);
   }

   public static float lineHeight(UiFontWeight weight, float size) {
      return UiFonts.get(weight).lineHeight(size);
   }

   public static String ellipsis(UiFontWeight weight, String text, float size, float maxWidth) {
      return UiFonts.get(weight).ellipsis(text, size, maxWidth);
   }

   public static boolean isHovered(double mx, double my, float x, float y, float w, float h) {
      return mx >= x && mx <= x + w && my >= y && my <= y + h;
   }
}
