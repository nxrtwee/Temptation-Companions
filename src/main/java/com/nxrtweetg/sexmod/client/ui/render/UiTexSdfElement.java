package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

/**
 * Rounded-rectangle or circular masked textured quad with optional bottom dark vignette.
 * Supports both straight alpha and premultiplied alpha (for live PictureInPicture entity portraits).
 */
@Environment(EnvType.CLIENT)
public record UiTexSdfElement(
   RenderPipeline pipeline,
   TextureSetup textureSetup,
   Matrix3x2fc pose,
   float x,
   float y,
   float width,
   float height,
   float u0,
   float v0,
   float u1,
   float v1,
   float radius,
   float vignetteStrength,
   int colorTL,
   int colorTR,
   int colorBR,
   int colorBL,
   ScreenRectangle scissorArea,
   ScreenRectangle bounds
) implements GuiElementRenderState {
   public static UiTexSdfElement create(
      RenderPipeline pipeline,
      TextureSetup textureSetup,
      Matrix3x2fc pose,
      float x,
      float y,
      float width,
      float height,
      float u0,
      float v0,
      float u1,
      float v1,
      float radius,
      float vignetteStrength,
      int colorTL,
      int colorTR,
      int colorBR,
      int colorBL,
      ScreenRectangle scissorArea
   ) {
      ScreenRectangle rect = new ScreenRectangle(
         (int)Math.floor(x), (int)Math.floor(y),
         Math.max(1, (int)Math.ceil(width)), Math.max(1, (int)Math.ceil(height))
      ).transformMaxBounds(pose);
      if (scissorArea != null) {
         rect = scissorArea.intersection(rect);
      }
      return new UiTexSdfElement(
         pipeline, textureSetup, pose, x, y, width, height, u0, v0, u1, v1,
         radius, vignetteStrength, colorTL, colorTR, colorBR, colorBL, scissorArea, rect
      );
   }

   @Override
   public void buildVertices(VertexConsumer consumer) {
      float hw = this.width * 0.5F;
      float hh = this.height * 0.5F;
      int hw16 = clampShort(Math.round(hw * 16.0F));
      int hh16 = clampShort(Math.round(hh * 16.0F));
      int r16 = clampShort(Math.round(this.radius * 16.0F));
      int vig = Math.clamp(Math.round(this.vignetteStrength * 255.0F), 0, 255);

      float x1 = this.x + this.width;
      float y1 = this.y + this.height;

      emit(consumer, this.x, this.y, this.colorTL, this.u0, this.v0, -1.0F, -1.0F, hw16, hh16, r16, vig);
      emit(consumer, this.x, y1, this.colorBL, this.u0, this.v1, -1.0F, 1.0F, hw16, hh16, r16, vig);
      emit(consumer, x1, y1, this.colorBR, this.u1, this.v1, 1.0F, 1.0F, hw16, hh16, r16, vig);
      emit(consumer, x1, this.y, this.colorTR, this.u1, this.v0, 1.0F, -1.0F, hw16, hh16, r16, vig);
   }

   private void emit(
      VertexConsumer c, float px, float py, int color, float u, float v,
      float sx, float sy, int hw16, int hh16, int r16, int vig
   ) {
      c.addVertexWith2DPose(this.pose, px, py)
         .setColor(color)
         .setUv(u, v)
         .setUv1(hw16, hh16)
         .setUv2(r16, vig)
         .setNormal(sx, sy, 0.0F);
   }

   private static int clampShort(int value) {
      return Math.clamp(value, Short.MIN_VALUE, Short.MAX_VALUE);
   }
}
