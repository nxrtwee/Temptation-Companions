package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;

/**
 * OpenGL 3.3 / GLSL 330 pipelines for the reusable 2D UI renderer on Minecraft 1.21.11.
 */
@Environment(EnvType.CLIENT)
public final class UiPipelines {
   public static final VertexFormat SDF_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("UV0", VertexFormatElement.UV0)
      .add("UV1", VertexFormatElement.UV1)
      .add("UV2", VertexFormatElement.UV2)
      .add("Normal", VertexFormatElement.NORMAL)
      .padding(1)
      .build();

   public static final VertexFormat TEX_SDF_FORMAT = VertexFormat.builder()
      .add("Position", VertexFormatElement.POSITION)
      .add("Color", VertexFormatElement.COLOR)
      .add("UV0", VertexFormatElement.UV0)
      .add("UV1", VertexFormatElement.UV1)
      .add("UV2", VertexFormatElement.UV2)
      .add("Normal", VertexFormatElement.NORMAL)
      .padding(1)
      .build();

   private static final ResourceLocation UI_SDF_VSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_sdf");
   private static final ResourceLocation UI_SDF_FSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_sdf");
   private static final ResourceLocation UI_TEX_SDF_VSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_tex_sdf");
   private static final ResourceLocation UI_TEX_SDF_FSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_tex_sdf");
   private static final ResourceLocation UI_FONT_VSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_sdf_font");
   private static final ResourceLocation UI_FONT_FSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_sdf_font");
   private static final ResourceLocation KAWASE_VSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_kawase_blur");
   private static final ResourceLocation KAWASE_FSH = ResourceLocation.fromNamespaceAndPath("sexmod", "core/ui_kawase_blur");

   public static final RenderPipeline SDF_SOLID = RenderPipeline.builder()
      .withLocation(ResourceLocation.fromNamespaceAndPath("sexmod", "pipeline/ui_sdf_solid"))
      .withVertexShader(UI_SDF_VSH)
      .withFragmentShader(UI_SDF_FSH)
      .withUniform("Projection", UniformType.UNIFORM_BUFFER)
      .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
      .withUniform("Globals", UniformType.UNIFORM_BUFFER)
      .withBlend(BlendFunction.TRANSLUCENT)
      .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
      .withDepthWrite(false)
      .withCull(false)
      .withVertexFormat(SDF_FORMAT, VertexFormat.Mode.QUADS)
      .build();

   public static final RenderPipeline SDF_GLASS = RenderPipeline.builder()
      .withLocation(ResourceLocation.fromNamespaceAndPath("sexmod", "pipeline/ui_sdf_glass"))
      .withVertexShader(UI_SDF_VSH)
      .withFragmentShader(UI_SDF_FSH)
      .withShaderDefine("USE_BACKDROP")
      .withUniform("Projection", UniformType.UNIFORM_BUFFER)
      .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
      .withUniform("Globals", UniformType.UNIFORM_BUFFER)
      .withSampler("Sampler0")
      .withBlend(BlendFunction.TRANSLUCENT)
      .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
      .withDepthWrite(false)
      .withCull(false)
      .withVertexFormat(SDF_FORMAT, VertexFormat.Mode.QUADS)
      .build();

   public static final RenderPipeline TEX_SDF = RenderPipeline.builder()
      .withLocation(ResourceLocation.fromNamespaceAndPath("sexmod", "pipeline/ui_tex_sdf"))
      .withVertexShader(UI_TEX_SDF_VSH)
      .withFragmentShader(UI_TEX_SDF_FSH)
      .withUniform("Projection", UniformType.UNIFORM_BUFFER)
      .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
      .withSampler("Sampler0")
      .withBlend(BlendFunction.TRANSLUCENT)
      .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
      .withDepthWrite(false)
      .withCull(false)
      .withVertexFormat(TEX_SDF_FORMAT, VertexFormat.Mode.QUADS)
      .build();

   public static final RenderPipeline TEX_SDF_PREMULTIPLIED = RenderPipeline.builder()
      .withLocation(ResourceLocation.fromNamespaceAndPath("sexmod", "pipeline/ui_tex_sdf_premul"))
      .withVertexShader(UI_TEX_SDF_VSH)
      .withFragmentShader(UI_TEX_SDF_FSH)
      .withShaderDefine("PREMULTIPLIED_ALPHA")
      .withUniform("Projection", UniformType.UNIFORM_BUFFER)
      .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
      .withSampler("Sampler0")
      .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
      .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
      .withDepthWrite(false)
      .withCull(false)
      .withVertexFormat(TEX_SDF_FORMAT, VertexFormat.Mode.QUADS)
      .build();

   public static final RenderPipeline SDF_FONT = RenderPipeline.builder()
      .withLocation(ResourceLocation.fromNamespaceAndPath("sexmod", "pipeline/ui_sdf_font"))
      .withVertexShader(UI_FONT_VSH)
      .withFragmentShader(UI_FONT_FSH)
      .withUniform("Projection", UniformType.UNIFORM_BUFFER)
      .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
      .withSampler("Sampler0")
      .withBlend(BlendFunction.TRANSLUCENT)
      .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
      .withDepthWrite(false)
      .withCull(false)
      .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
      .build();

   public static final RenderPipeline KAWASE_BLUR = RenderPipeline.builder()
      .withLocation(ResourceLocation.fromNamespaceAndPath("sexmod", "pipeline/ui_kawase_blur"))
      .withVertexShader(KAWASE_VSH)
      .withFragmentShader(KAWASE_FSH)
      .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
      .withSampler("Sampler0")
      .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
      .withDepthWrite(false)
      .withCull(false)
      .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
      .build();

   public static final RenderPipeline GUI_SDF_SOLID = SDF_SOLID;
   public static final RenderPipeline GUI_SDF_GLASS = SDF_GLASS;
   public static final RenderPipeline GUI_TEX_SDF = TEX_SDF;
   public static final RenderPipeline GUI_TEX_SDF_PREMULTIPLIED = TEX_SDF_PREMULTIPLIED;
   public static final RenderPipeline GUI_SDF_FONT = SDF_FONT;

   private UiPipelines() {
   }
}
