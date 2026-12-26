package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.font.UiFonts;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Backend-agnostic 2D drawing facade for all Temptation Companions screens & HUDs.
 * Isolates Minecraft 26.4.1 / RenderPearl specifics inside {@code client.ui.render} so backports
 * to 1.21.1–26.4 share identical layout code, typography, colors, and visual style.
 */
@Environment(EnvType.CLIENT)
public final class Ui2D {
   public static final int CARET_UP = 0;
   public static final int CARET_DOWN = 1;
   public static final int CARET_LEFT = 2;
   public static final int CARET_RIGHT = 3;

   @SuppressWarnings({"rawtypes", "unchecked"})
   private static EntityRenderState extractLivingState(EntityRenderDispatcher dispatcher, LivingEntity entity, float partial) {
      net.minecraft.client.renderer.entity.EntityRenderer renderer = dispatcher.getRenderer(entity);
      return renderer.createRenderState(entity, partial);
   }

   private Ui2D() {
   }

   public static void roundedRect(GuiGraphics ctx, float x, float y, float w, float h, float r, int color) {
      roundedGradient(ctx, x, y, w, h, r, color, color, color, color);
   }

   public static void roundedVerticalGradient(
      GuiGraphics ctx, float x, float y, float w, float h, float r, int topColor, int bottomColor
   ) {
      roundedGradient(ctx, x, y, w, h, r, topColor, topColor, bottomColor, bottomColor);
   }

   public static void roundedHorizontalGradient(
      GuiGraphics ctx, float x, float y, float w, float h, float r, int leftColor, int rightColor
   ) {
      roundedGradient(ctx, x, y, w, h, r, leftColor, rightColor, rightColor, leftColor);
   }

   public static void roundedGradient(
      GuiGraphics ctx, float x, float y, float w, float h, float r, int tl, int tr, int br, int bl
   ) {
      if (w <= 0.0F || h <= 0.0F) {
         return;
      }
      ctx.guiRenderState.submitGuiElement(UiSdfElement.create(
         UiPipelines.GUI_SDF_SOLID, TextureSetup.noTexture(), new Matrix3x2f(ctx.pose()),
         x, y, w, h, 1.5F, r, 0.0F, 1.0F, UiSdfElement.MODE_FILL, 0.0F,
         tl, tr, br, bl, ctx.scissorStack.peek()
      ));
   }

   public static void roundedBorder(
      GuiGraphics ctx, float x, float y, float w, float h, float r, float thickness, int color
   ) {
      roundedBorderGradient(ctx, x, y, w, h, r, thickness, color, color, color, color);
   }

   public static void roundedBorderHorizontal(
      GuiGraphics ctx, float x, float y, float w, float h, float r, float thickness, int leftColor, int rightColor
   ) {
      roundedBorderGradient(ctx, x, y, w, h, r, thickness, leftColor, rightColor, rightColor, leftColor);
   }

   public static void roundedBorderGradient(
      GuiGraphics ctx, float x, float y, float w, float h, float r, float thickness,
      int tl, int tr, int br, int bl
   ) {
      if (w <= 0.0F || h <= 0.0F || thickness <= 0.0F) {
         return;
      }
      ctx.guiRenderState.submitGuiElement(UiSdfElement.create(
         UiPipelines.GUI_SDF_SOLID, TextureSetup.noTexture(), new Matrix3x2f(ctx.pose()),
         x, y, w, h, thickness + 1.5F, r, thickness, 1.0F, UiSdfElement.MODE_BORDER, 0.0F,
         tl, tr, br, bl, ctx.scissorStack.peek()
      ));
   }

   public static void glow(
      GuiGraphics ctx, float x, float y, float w, float h, float r, float spread, float power,
      int tl, int tr, int br, int bl
   ) {
      if (w <= 0.0F || h <= 0.0F || spread <= 0.0F) {
         return;
      }
      ctx.guiRenderState.submitGuiElement(UiSdfElement.create(
         UiPipelines.GUI_SDF_SOLID, TextureSetup.noTexture(), new Matrix3x2f(ctx.pose()),
         x, y, w, h, spread + 1.0F, r, 0.0F, spread, UiSdfElement.MODE_GLOW, power,
         tl, tr, br, bl, ctx.scissorStack.peek()
      ));
   }

   public static void glow(GuiGraphics ctx, float x, float y, float w, float h, float r, float spread, int color) {
      glow(ctx, x, y, w, h, r, spread, 2.2F, color, color, color, color);
   }

   /** Selective frosted glass fill strictly clipped to the rounded shape. Falls back gracefully if blur unavailable. */
   public static void glassFill(
      GuiGraphics ctx, float x, float y, float w, float h, float r, int tintTop, int tintBottom, float sheen
   ) {
      if (w <= 0.0F || h <= 0.0F) {
         return;
      }
      TextureSetup backdrop = UiBackdropBlur.requestAndGetSetup();
      if (backdrop != null) {
         ctx.guiRenderState.submitGuiElement(UiSdfElement.create(
            UiPipelines.GUI_SDF_GLASS, backdrop, new Matrix3x2f(ctx.pose()),
            x, y, w, h, 1.5F, r, 0.0F, 1.0F, UiSdfElement.MODE_GLASS, sheen,
            tintTop, tintTop, tintBottom, tintBottom, ctx.scissorStack.peek()
         ));
      } else {
         roundedVerticalGradient(ctx, x, y, w, h, r,
            UiTheme.withAlpha(tintTop | 0x20000000, 1.18F),
            UiTheme.withAlpha(tintBottom | 0x20000000, 1.18F));
      }
   }

   /** Complete glassmorphism card matching the reference: soft outer glow + frosted glass + gradient border. */
   public static void glassCard(
      GuiGraphics ctx, float x, float y, float w, float h, float r,
      int tintTop, int tintBottom, int borderLeft, int borderRight, int glowColor, float glowSpread, float borderWidth
   ) {
      if (glowSpread > 0.0F && ((glowColor >>> 24) & 0xFF) > 0) {
         glow(ctx, x, y, w, h, r, glowSpread, 2.1F,
            UiTheme.withAlpha(glowColor, 1.0F),
            UiTheme.withAlpha(glowColor, 0.9F),
            UiTheme.withAlpha(glowColor, 0.85F),
            UiTheme.withAlpha(glowColor, 0.9F));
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
         9.0F,
         1.15F
      );
   }

   public static void circle(GuiGraphics ctx, float cx, float cy, float radius, int color) {
      roundedRect(ctx, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius, color);
   }

   public static void circleRing(
      GuiGraphics ctx, float cx, float cy, float radius, float thickness, int leftColor, int rightColor
   ) {
      roundedBorderHorizontal(ctx, cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius, thickness, leftColor, rightColor);
   }

   public static void triangleCaret(GuiGraphics ctx, float cx, float cy, float width, float height, int direction, int color) {
      ctx.guiRenderState.submitGuiElement(UiSdfElement.create(
         UiPipelines.GUI_SDF_SOLID, TextureSetup.noTexture(), new Matrix3x2f(ctx.pose()),
         cx - width * 0.5F, cy - height * 0.5F, width, height, 1.5F, 0.45F, 0.0F, 1.0F,
         UiSdfElement.MODE_TRIANGLE, direction, color, color, color, color, ctx.scissorStack.peek()
      ));
   }

   public static void sparkle(GuiGraphics ctx, float cx, float cy, float radius, int color) {
      ctx.guiRenderState.submitGuiElement(UiSdfElement.create(
         UiPipelines.GUI_SDF_SOLID, TextureSetup.noTexture(), new Matrix3x2f(ctx.pose()),
         cx - radius, cy - radius, radius * 2.0F, radius * 2.0F, radius * 0.4F, 0.0F, 0.0F, 1.0F,
         UiSdfElement.MODE_SPARKLE, 0.0F, color, color, color, color, ctx.scissorStack.peek()
      ));
   }

   public static void icon(GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, int tint) {
      AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
      if (tex == null || tex.getTextureView() == null) {
         return;
      }
      TextureSetup setup = TextureSetup.singleTexture(tex.getTextureView());
      ctx.guiRenderState.submitGuiElement(UiTexSdfElement.create(
         UiPipelines.GUI_TEX_SDF, setup, new Matrix3x2f(ctx.pose()),
         x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, 0.0F, 0.0F,
         tint, tint, tint, tint, ctx.scissorStack.peek()
      ));
   }

   public static void roundedImage(
      GuiGraphics ctx, ResourceLocation texture, float x, float y, float w, float h, float r, float vignette, int tint
   ) {
      AbstractTexture tex = Minecraft.getInstance().getTextureManager().getTexture(texture);
      if (tex == null || tex.getTextureView() == null) {
         return;
      }
      TextureSetup setup = TextureSetup.singleTexture(tex.getTextureView());
      ctx.guiRenderState.submitGuiElement(UiTexSdfElement.create(
         UiPipelines.GUI_TEX_SDF, setup, new Matrix3x2f(ctx.pose()),
         x, y, w, h, 0.0F, 0.0F, 1.0F, 1.0F, r, vignette,
         tint, tint, tint, tint, ctx.scissorStack.peek()
      ));
   }

   /** Renders a live animated 3D companion portrait clipped cleanly to a circle (or rounded rect). */
   public static void entityPortrait(
      GuiGraphics ctx,
      LivingEntity entity,
      int x,
      int y,
      int size,
      float cornerRadius,
      float vignette,
      float yawDeg,
      float pitchDeg,
      float scaleMultiplier,
      float headOffsetY
   ) {
      if (entity == null || size <= 2) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      EntityRenderState rawState = extractLivingState(dispatcher, entity, partial);
      if (rawState instanceof LivingEntityRenderState livingState) {
         livingState.bodyRot = 180.0F + yawDeg;
         livingState.yRot = 0.0F;
         livingState.xRot = pitchDeg;
         livingState.nameTag = null;
      }
      if (rawState instanceof software.bernie.geckolib.renderer.base.GeoRenderState grs) {
         grs.addGeckolibData(software.bernie.geckolib.constant.DataTickets.ENTITY_BODY_YAW, 180.0F + yawDeg);
         grs.addGeckolibData(software.bernie.geckolib.constant.DataTickets.ENTITY_YAW, 180.0F + yawDeg);
         grs.addGeckolibData(software.bernie.geckolib.constant.DataTickets.ENTITY_PITCH, pitchDeg);
      }

      float headSpan = Math.max(0.32F, scaleMultiplier);
      float fitScale = (size * 0.68F) / headSpan;

      Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI).rotateY((float)Math.toRadians(yawDeg));
      Quaternionf cameraAngle = new Quaternionf().rotateX((float)Math.toRadians(-pitchDeg * 0.5F));
      Vector3f translation = new Vector3f(0.0F, headOffsetY, 0.0F);

      ctx.guiRenderState.submitPicturesInPictureState(UiPortraitRenderState.create(
         rawState, translation, rot, cameraAngle,
         x, y, x + size, y + size,
         fitScale, cornerRadius, vignette, ctx.scissorStack.peek()
      ));
   }

   /** Renders a live animated full-body companion inside a card (for Status screen). */
   public static void entityFullBody(
      GuiGraphics ctx,
      LivingEntity entity,
      int x,
      int y,
      int width,
      int height,
      float mouseX,
      float mouseY
   ) {
      if (entity == null || width <= 4 || height <= 4) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
      float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
      EntityRenderState rawState = extractLivingState(dispatcher, entity, partial);

      float cx = x + width * 0.5F;
      float cy = y + height * 0.45F;
      float relX = (float)Math.atan((cx - mouseX) / 65.0F);
      float relY = (float)Math.atan((cy - mouseY) / 65.0F);

      Quaternionf rot = new Quaternionf().rotateZ((float)Math.PI);
      Quaternionf cameraRot = new Quaternionf().rotateX(relY * 0.25F);
      rot.mul(cameraRot);

      if (rawState instanceof LivingEntityRenderState livingState) {
         
         livingState.bodyRot = 180.0F + relX * 22.0F;
         livingState.yRot = relX * 18.0F;
         livingState.xRot = -relY * 14.0F;
         livingState.nameTag = null;
      }

      float entityH = Math.max(1.2F, entity.getBbHeight());
      float fitScale = (height * 0.78F) / entityH;
      Vector3f translation = new Vector3f(0.0F, entityH * 0.5F, 0.0F);

      ctx.guiRenderState.submitPicturesInPictureState(UiPortraitRenderState.create(
         rawState, translation, rot, cameraRot,
         x, y, x + width, y + height,
         fitScale, 10.0F, 0.0F, ctx.scissorStack.peek()
      ));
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
