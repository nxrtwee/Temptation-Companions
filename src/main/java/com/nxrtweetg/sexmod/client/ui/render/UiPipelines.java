package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

/**
 * RenderPearl / GLSL 330 pipelines for the reusable 2D UI renderer on Minecraft 26.4.1.
 * All Vulkan-compatible shader compilation flows through RenderSystem automatically.
 */
@Environment(EnvType.CLIENT)
public final class UiPipelines {
   public static final VertexFormat SDF_FORMAT = VertexFormat.builder(0)
      .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
      .addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
      .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
      .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
      .addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
      .addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
      .addAttribute(DefaultVertexFormat.LINE_WIDTH_SEMANTIC_NAME, GpuFormat.R32_FLOAT)
      .build();

   public static final VertexFormat TEX_SDF_FORMAT = VertexFormat.builder(0)
      .addAttribute(DefaultVertexFormat.POSITION_SEMANTIC_NAME, GpuFormat.RGB32_FLOAT)
      .addAttribute(DefaultVertexFormat.COLOR_SEMANTIC_NAME, GpuFormat.RGBA8_UNORM)
      .addAttribute(DefaultVertexFormat.UV0_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
      .addAttribute(DefaultVertexFormat.UV1_SEMANTIC_NAME, GpuFormat.RG16_SINT)
      .addAttribute(DefaultVertexFormat.UV2_SEMANTIC_NAME, GpuFormat.RG16_SINT)
      .addAttribute(DefaultVertexFormat.UV3_SEMANTIC_NAME, GpuFormat.RG32_FLOAT)
      .build();

   private static final Identifier UI_SDF_VSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_sdf");
   private static final Identifier UI_SDF_FSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_sdf");
   private static final Identifier UI_TEX_SDF_VSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_tex_sdf");
   private static final Identifier UI_TEX_SDF_FSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_tex_sdf");
   private static final Identifier UI_FONT_VSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_sdf_font");
   private static final Identifier UI_FONT_FSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_sdf_font");
   private static final Identifier SCREENTRIANGLE_VSH = Identifier.withDefaultNamespace("core/screentriangle");
   private static final Identifier KAWASE_FSH = Identifier.fromNamespaceAndPath("sexmod", "core/ui_kawase_blur");

   public static final RenderPipeline SDF_SOLID = RenderPipeline.builder()
      .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/ui_sdf_solid"))
      .withVertexShader(UI_SDF_VSH)
      .withFragmentShader(UI_SDF_FSH)
      .withBindGroupLayout(BindGroupLayouts.PROJECTION)
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.GLOBALS)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .withDepthStencilState(Optional.empty())
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withVertexBinding(0, SDF_FORMAT)
      .build();

   public static final RenderPipeline SDF_GLASS = RenderPipeline.builder()
      .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/ui_sdf_glass"))
      .withVertexShader(UI_SDF_VSH)
      .withFragmentShader(UI_SDF_FSH)
      .withShaderDefine("USE_BACKDROP")
      .withBindGroupLayout(BindGroupLayouts.PROJECTION)
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.GLOBALS)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .withDepthStencilState(Optional.empty())
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withVertexBinding(0, SDF_FORMAT)
      .build();

   public static final RenderPipeline TEX_SDF = RenderPipeline.builder()
      .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/ui_tex_sdf"))
      .withVertexShader(UI_TEX_SDF_VSH)
      .withFragmentShader(UI_TEX_SDF_FSH)
      .withBindGroupLayout(BindGroupLayouts.PROJECTION)
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .withDepthStencilState(Optional.empty())
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withVertexBinding(0, TEX_SDF_FORMAT)
      .build();

   public static final RenderPipeline TEX_SDF_PREMULTIPLIED = RenderPipeline.builder()
      .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/ui_tex_sdf_premul"))
      .withVertexShader(UI_TEX_SDF_VSH)
      .withFragmentShader(UI_TEX_SDF_FSH)
      .withShaderDefine("PREMULTIPLIED_ALPHA")
      .withBindGroupLayout(BindGroupLayouts.PROJECTION)
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA))
      .withDepthStencilState(Optional.empty())
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withVertexBinding(0, TEX_SDF_FORMAT)
      .build();

   public static final RenderPipeline SDF_FONT = RenderPipeline.builder()
      .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/ui_sdf_font"))
      .withVertexShader(UI_FONT_VSH)
      .withFragmentShader(UI_FONT_FSH)
      .withBindGroupLayout(BindGroupLayouts.PROJECTION)
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
      .withDepthStencilState(Optional.empty())
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.QUADS)
      .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
      .build();

   public static final RenderPipeline KAWASE_BLUR = RenderPipeline.builder()
      .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/ui_kawase_blur"))
      .withVertexShader(SCREENTRIANGLE_VSH)
      .withFragmentShader(KAWASE_FSH)
      .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
      .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
      .withColorTargetState(ColorTargetState.DEFAULT)
      .withDepthStencilState(Optional.empty())
      .withCull(false)
      .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
      .build();

   public static final GuiPipeline GUI_SDF_SOLID = GuiPipeline.of(() -> SDF_SOLID);
   public static final GuiPipeline GUI_SDF_GLASS = GuiPipeline.of(() -> SDF_GLASS);
   public static final GuiPipeline GUI_TEX_SDF = GuiPipeline.of(() -> TEX_SDF);
   public static final GuiPipeline GUI_TEX_SDF_PREMULTIPLIED = GuiPipeline.of(() -> TEX_SDF_PREMULTIPLIED);
   public static final GuiPipeline GUI_SDF_FONT = GuiPipeline.of(() -> SDF_FONT);

   private UiPipelines() {
   }
}
