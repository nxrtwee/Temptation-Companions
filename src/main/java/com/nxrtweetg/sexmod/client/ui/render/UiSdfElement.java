package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

@Environment(EnvType.CLIENT)
public record UiSdfElement(
   RenderPipeline pipeline,
   TextureSetup textureSetup,
   Matrix3x2f pose,
   float x,
   float y,
   float width,
   float height,
   float pad,
   float radius,
   float borderWidth,
   float softness,
   int mode,
   float extra,
   int colorTL,
   int colorTR,
   int colorBR,
   int colorBL,
   ScreenRectangle scissorArea,
   ScreenRectangle bounds
) implements GuiElementRenderState {
   public static final int MODE_FILL = 0;
   public static final int MODE_BORDER = 1;
   public static final int MODE_GLOW = 2;
   public static final int MODE_GLASS = 3;
   public static final int MODE_TRIANGLE = 4;
   public static final int MODE_SPARKLE = 5;

   public static UiSdfElement create(
      RenderPipeline pipeline,
      TextureSetup textureSetup,
      Matrix3x2fc pose,
      float x,
      float y,
      float width,
      float height,
      float pad,
      float radius,
      float borderWidth,
      float softness,
      int mode,
      float extra,
      int colorTL,
      int colorTR,
      int colorBR,
      int colorBL,
      ScreenRectangle scissorArea
   ) {
      Matrix3x2f poseMut = pose instanceof Matrix3x2f m ? m : new Matrix3x2f(pose);
      int bx = (int)Math.floor(x - pad);
      int by = (int)Math.floor(y - pad);
      int bw = (int)Math.ceil(width + pad * 2.0F);
      int bh = (int)Math.ceil(height + pad * 2.0F);
      ScreenRectangle rect = new ScreenRectangle(bx, by, Math.max(1, bw), Math.max(1, bh)).transformMaxBounds(poseMut);
      if (scissorArea != null) {
         rect = scissorArea.intersection(rect);
      }
      return new UiSdfElement(
         pipeline, textureSetup, poseMut, x, y, width, height, pad, radius, borderWidth, softness, mode, extra,
         colorTL, colorTR, colorBR, colorBL, scissorArea, rect
      );
   }

   @Override
   public void buildVertices(VertexConsumer consumer, float depth) {
      float hw = this.width * 0.5F;
      float hh = this.height * 0.5F;
      float x0 = this.x - this.pad;
      float y0 = this.y - this.pad;
      float x1 = this.x + this.width + this.pad;
      float y1 = this.y + this.height + this.pad;
      float lx0 = -hw - this.pad;
      float ly0 = -hh - this.pad;
      float lx1 = hw + this.pad;
      float ly1 = hh + this.pad;

      int r16 = clampShort(Math.round(this.radius * 16.0F));
      int b16 = clampShort(Math.round(this.borderWidth * 16.0F));
      int s16 = clampShort(Math.round(this.softness * 16.0F));
      int pad16 = Math.clamp(Math.round(this.pad * 16.0F), 0, 2000);
      int modeAndPad = (pad16 << 4) | (this.mode & 0xF);
      float nx = Math.clamp(this.extra * 0.25F, -1.0F, 1.0F);
      float ny = Math.clamp(this.extra * 4.0F, -1.0F, 1.0F);

      emit(consumer, depth, x0, y0, this.colorTL, lx0, ly0, r16, b16, s16, modeAndPad, nx, ny);
      emit(consumer, depth, x0, y1, this.colorBL, lx0, ly1, r16, b16, s16, modeAndPad, nx, ny);
      emit(consumer, depth, x1, y1, this.colorBR, lx1, ly1, r16, b16, s16, modeAndPad, nx, ny);
      emit(consumer, depth, x1, y0, this.colorTR, lx1, ly0, r16, b16, s16, modeAndPad, nx, ny);
   }

   private void emit(
      VertexConsumer c, float depth, float px, float py, int color, float lx, float ly,
      int r16, int b16, int s16, int modeAndPad, float nx, float ny
   ) {
      c.addVertexWith2DPose(this.pose, px, py, depth)
         .setColor(color)
         .setUv(lx, ly)
         .setUv1(r16, b16)
         .setUv2(s16, modeAndPad)
         .setNormal(nx, ny, 0.0F);
   }

   private static int clampShort(int value) {
      return Math.clamp(value, Short.MIN_VALUE, Short.MAX_VALUE);
   }
}
