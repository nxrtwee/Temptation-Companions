package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.nxrtweetg.sexmod.mixin.client.RenderTypeInvoker;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.ShaderDefines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

/**
 * The girls' render type for 1.21.11, with the cardinal diffuse lighting taken back out of it.
 *
 * <p>Clones {@link RenderPipelines#ENTITY_CUTOUT} with {@code NO_CARDINAL_LIGHTING} swapped in for
 * {@code PER_FACE_LIGHTING} via 1.21.11's {@link RenderPipeline.Builder} API, matching the 1.12.2
 * and 26.x flat-lit appearance so intersecting/rounded polygons do not shade unevenly.
 */
@Environment(EnvType.CLIENT)
public final class GirlFlatLitRenderType {
   private static final String PER_FACE_LIGHTING = "PER_FACE_LIGHTING";
   private static final String NO_CARDINAL_LIGHTING = "NO_CARDINAL_LIGHTING";
   private static final RenderPipeline PIPELINE = flatLit(RenderPipelines.ENTITY_CUTOUT);
   private static final Map<Identifier, RenderType> CACHE = new ConcurrentHashMap<>();

   private GirlFlatLitRenderType() {
   }

   public static RenderType get(Identifier texture) {
      return CACHE.computeIfAbsent(texture, GirlFlatLitRenderType::create);
   }

   private static RenderType create(Identifier texture) {
      RenderSetup setup = RenderSetup.builder(PIPELINE)
         .withTexture("Sampler0", texture)
         .useLightmap()
         .useOverlay()
         .affectsCrumbling()
         .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
         .createRenderSetup();
      return RenderTypeInvoker.sexmod$create("sexmod_entity_flat_lit", setup);
   }

   private static RenderPipeline flatLit(RenderPipeline source) {
      RenderPipeline.Builder builder = RenderPipeline.builder()
         .withLocation(Identifier.fromNamespaceAndPath("sexmod", "pipeline/entity_flat_lit"))
         .withDepthTestFunction(source.getDepthTestFunction())
         .withPolygonMode(source.getPolygonMode())
         .withCull(source.isCull())
         .withColorLogic(source.getColorLogic())
         .withColorWrite(source.isWriteColor(), source.isWriteAlpha())
         .withDepthWrite(source.isWriteDepth())
         .withDepthBias(source.getDepthBiasScaleFactor(), source.getDepthBiasConstant())
         .withVertexFormat(source.getVertexFormat(), source.getVertexFormatMode());

      source.getBlendFunction().ifPresentOrElse(builder::withBlend, builder::withoutBlend);

      Identifier vertexShader = source.getVertexShader();
      if (vertexShader != null) {
         builder.withVertexShader(vertexShader);
      }
      Identifier fragmentShader = source.getFragmentShader();
      if (fragmentShader != null) {
         builder.withFragmentShader(fragmentShader);
      }

      for (String sampler : source.getSamplers()) {
         builder.withSampler(sampler);
      }

      for (RenderPipeline.UniformDescription uniform : source.getUniforms()) {
         if (uniform.textureFormat() != null) {
            builder.withUniform(uniform.name(), uniform.type(), uniform.textureFormat());
         } else {
            builder.withUniform(uniform.name(), uniform.type());
         }
      }

      ShaderDefines defines = source.getShaderDefines();
      defines.values().forEach((key, value) -> copyDefine(builder, key, value));
      for (String flag : defines.flags()) {
         if (!PER_FACE_LIGHTING.equals(flag)) {
            builder.withShaderDefine(flag);
         }
      }

      builder.withShaderDefine(NO_CARDINAL_LIGHTING);
      return builder.build();
   }

   private static void copyDefine(RenderPipeline.Builder builder, String key, String value) {
      try {
         builder.withShaderDefine(key, Integer.parseInt(value));
         return;
      } catch (NumberFormatException notAnInt) {
         // falls through to the float form, which is what ALPHA_CUTOUT is
      }

      try {
         builder.withShaderDefine(key, Float.parseFloat(value));
      } catch (NumberFormatException notANumber) {
         throw new IllegalStateException(
            String.format(Locale.ROOT, "entity pipeline define %s=%s cannot be rebuilt through the public builder", key, value)
         );
      }
   }
}
