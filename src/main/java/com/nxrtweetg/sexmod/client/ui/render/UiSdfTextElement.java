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
public record UiSdfTextElement(
   TextureSetup textureSetup,
   Matrix3x2f pose,
   float[] quads,
   int glyphCount,
   int color,
   ScreenRectangle scissorArea,
   ScreenRectangle bounds
) implements GuiElementRenderState {
   public static final int FLOATS_PER_GLYPH = 8;

   public static UiSdfTextElement create(
      TextureSetup textureSetup,
      Matrix3x2fc pose,
      float[] quads,
      int glyphCount,
      int color,
      ScreenRectangle scissorArea
   ) {
      Matrix3x2f poseMut = pose instanceof Matrix3x2f m ? m : new Matrix3x2f(pose);
      float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
      float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
      for (int i = 0; i < glyphCount; i++) {
         int o = i * FLOATS_PER_GLYPH;
         minX = Math.min(minX, quads[o]);
         minY = Math.min(minY, quads[o + 1]);
         maxX = Math.max(maxX, quads[o + 2]);
         maxY = Math.max(maxY, quads[o + 3]);
      }
      ScreenRectangle rect = new ScreenRectangle(
         (int)Math.floor(minX), (int)Math.floor(minY),
         Math.max(1, (int)Math.ceil(maxX - minX)), Math.max(1, (int)Math.ceil(maxY - minY))
      ).transformMaxBounds(poseMut);
      if (scissorArea != null) {
         rect = scissorArea.intersection(rect);
      }
      return new UiSdfTextElement(textureSetup, poseMut, quads, glyphCount, color, scissorArea, rect);
   }

   @Override
   public RenderPipeline pipeline() {
      return UiPipelines.GUI_SDF_FONT;
   }

   @Override
   public void buildVertices(VertexConsumer consumer, float depth) {
      for (int i = 0; i < this.glyphCount; i++) {
         int o = i * FLOATS_PER_GLYPH;
         float x0 = this.quads[o];
         float y0 = this.quads[o + 1];
         float x1 = this.quads[o + 2];
         float y1 = this.quads[o + 3];
         float u0 = this.quads[o + 4];
         float v0 = this.quads[o + 5];
         float u1 = this.quads[o + 6];
         float v1 = this.quads[o + 7];

         consumer.addVertexWith2DPose(this.pose, x0, y0, depth).setUv(u0, v0).setColor(this.color);
         consumer.addVertexWith2DPose(this.pose, x0, y1, depth).setUv(u0, v1).setColor(this.color);
         consumer.addVertexWith2DPose(this.pose, x1, y1, depth).setUv(u1, v1).setColor(this.color);
         consumer.addVertexWith2DPose(this.pose, x1, y0, depth).setUv(u1, v0).setColor(this.color);
      }
   }
}
