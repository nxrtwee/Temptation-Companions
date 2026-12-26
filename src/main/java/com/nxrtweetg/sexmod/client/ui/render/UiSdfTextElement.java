package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2fc;

/**
 * Batched SDF text run rendered as a single GuiElementRenderState using POSITION_TEX_COLOR.
 * Each glyph is 4 vertices packed in the flat arrays (x0, y0, x1, y1, u0, v0, u1, v1).
 */
@Environment(EnvType.CLIENT)
public record UiSdfTextElement(
   TextureSetup textureSetup,
   Matrix3x2fc pose,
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
      ).transformMaxBounds(pose);
      if (scissorArea != null) {
         rect = scissorArea.intersection(rect);
      }
      return new UiSdfTextElement(textureSetup, pose, quads, glyphCount, color, scissorArea, rect);
   }

   @Override
   public RenderPipeline pipeline() {
      return UiPipelines.GUI_SDF_FONT;
   }

   @Override
   public void buildVertices(VertexConsumer consumer) {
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

         consumer.addVertexWith2DPose(this.pose, x0, y0).setUv(u0, v0).setColor(this.color);
         consumer.addVertexWith2DPose(this.pose, x0, y1).setUv(u0, v1).setColor(this.color);
         consumer.addVertexWith2DPose(this.pose, x1, y1).setUv(u1, v1).setColor(this.color);
         consumer.addVertexWith2DPose(this.pose, x1, y0).setUv(u1, v0).setColor(this.color);
      }
   }
}
