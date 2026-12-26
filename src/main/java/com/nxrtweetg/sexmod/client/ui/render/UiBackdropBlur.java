package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.client.ShaderCompat;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Offscreen quarter-resolution Dual-Kawase blur capture for selective glassmorphism panels.
 * Runs at the start of {@code GuiRenderer.draw()} only during frames where a glass widget requests it.
 * Zero raw OpenGL calls — 100% RenderPearl/Vulkan compatible with automatic safe fallback.
 */
@Environment(EnvType.CLIENT)
public final class UiBackdropBlur {
   private static final int DOWNSAMPLE = 4;
   private static final float[] PASS_OFFSETS = {1.0F, 1.85F, 2.75F, 3.65F};
   private static final Matrix4f IDENTITY = new Matrix4f();

   private static TextureTarget targetA;
   private static TextureTarget targetB;
   private static boolean requestedThisFrame;
   private static boolean disabledAfterFailure;
   private static int cachedW;
   private static int cachedH;

   private UiBackdropBlur() {
   }

   /**
    * Marks the current frame as needing a blurred world backdrop and returns its TextureSetup.
    * Returns {@code null} when shaders/Iris are active or if the offscreen blur failed safely.
    */
   public static TextureSetup requestAndGetSetup() {
      if (disabledAfterFailure || ShaderCompat.isShadersActive()) {
         return null;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.gameRenderer == null || mc.gameRenderer.mainRenderTarget() == null) {
         return null;
      }
      RenderTarget main = mc.gameRenderer.mainRenderTarget();
      if (main.width < 8 || main.height < 8) {
         return null;
      }
      try {
         ensureTargets(Math.max(4, main.width / DOWNSAMPLE), Math.max(4, main.height / DOWNSAMPLE));
         if (targetA == null || targetA.getColorTextureView() == null) {
            return null;
         }
         requestedThisFrame = true;
         GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
         return TextureSetup.singleTexture(targetA.getColorTextureView(), sampler);
      } catch (Throwable t) {
         disableWithLog(t);
         return null;
      }
   }

   /** Called from GuiRendererMixin at HEAD of GuiRenderer.draw(), after the world rendered cleanly. */
   public static void captureIfRequested() {
      if (!requestedThisFrame) {
         return;
      }
      requestedThisFrame = false;
      if (disabledAfterFailure || ShaderCompat.isShadersActive()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.gameRenderer == null) {
         return;
      }
      RenderTarget main = mc.gameRenderer.mainRenderTarget();
      if (main == null || main.getColorTextureView() == null || targetA == null || targetB == null) {
         return;
      }

      try {
         int targetW = Math.max(4, main.width / DOWNSAMPLE);
         int targetH = Math.max(4, main.height / DOWNSAMPLE);
         if (targetW != cachedW || targetH != cachedH) {
            // Skip one frame on window resize so queued GuiElementRenderStates never reference freed views.
            return;
         }
         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
         GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);

         // Pass 0: downsample crisp mainRenderTarget -> targetA
         runKawasePass(encoder, linear, main.getColorTextureView(), targetA.getColorTextureView(), PASS_OFFSETS[0], "sexmod_ui_blur_down");

         // Ping-pong blur passes ending cleanly inside targetA
         GpuTextureView src = targetA.getColorTextureView();
         GpuTextureView dst = targetB.getColorTextureView();
         for (int i = 1; i < PASS_OFFSETS.length; i++) {
            runKawasePass(encoder, linear, src, dst, PASS_OFFSETS[i], "sexmod_ui_blur_pass_" + i);
            GpuTextureView tmp = src;
            src = dst;
            dst = tmp;
         }
         // Ensure final blurred result always lives in targetA
         if (src != targetA.getColorTextureView()) {
            runKawasePass(encoder, linear, src, targetA.getColorTextureView(), 1.0F, "sexmod_ui_blur_final");
         }
      } catch (Throwable t) {
         disableWithLog(t);
      }
   }

   private static void runKawasePass(
      CommandEncoder encoder, GpuSampler sampler, GpuTextureView source, GpuTextureView dest, float offset, String label
   ) {
      GpuBufferSlice transform = RenderSystem.getDynamicUniforms()
         .writeTransform(IDENTITY, new Vector4f(offset, 0.0F, 0.0F, 1.0F));
      try (RenderPass pass = encoder.createRenderPass(
         () -> label,
         dest,
         Optional.empty()
      )) {
         pass.setPipeline(UiPipelines.KAWASE_BLUR);
         pass.setUniform("DynamicTransforms", transform);
         pass.bindTexture("Sampler0", source, sampler);
         pass.draw(3, 1, 0, 0);
      }
   }

   private static void ensureTargets(int w, int h) {
      if (targetA != null && targetB != null && w == cachedW && h == cachedH) {
         return;
      }
      dispose();
      targetA = new TextureTarget("sexmod_ui_blur_a", w, h, false, GpuFormat.RGBA8_UNORM);
      targetB = new TextureTarget("sexmod_ui_blur_b", w, h, false, GpuFormat.RGBA8_UNORM);
      CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
      Vector4f clearCol = new Vector4f(0.06F, 0.05F, 0.09F, 1.0F);
      if (targetA.getColorTexture() != null) {
         enc.clearColorTexture(targetA.getColorTexture(), clearCol);
      }
      if (targetB.getColorTexture() != null) {
         enc.clearColorTexture(targetB.getColorTexture(), clearCol);
      }
      cachedW = w;
      cachedH = h;
   }

   private static void disableWithLog(Throwable t) {
      if (!disabledAfterFailure) {
         disabledAfterFailure = true;
         SexmodMod.LOGGER.warn("UI backdrop blur disabled due to GPU/pipeline error (falling back to tinted glass): {}", t.getMessage());
      }
   }

   public static void resetFailureFlag() {
      disabledAfterFailure = false;
   }

   public static void dispose() {
      if (targetA != null) {
         targetA.destroyBuffers();
         targetA = null;
      }
      if (targetB != null) {
         targetB.destroyBuffers();
         targetB = null;
      }
      cachedW = 0;
      cachedH = 0;
      requestedThisFrame = false;
   }
}
