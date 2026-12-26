package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.client.ShaderCompat;
import java.nio.ByteBuffer;
import java.util.OptionalInt;
import org.lwjgl.system.MemoryUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * Offscreen quarter-resolution Dual-Kawase blur capture for selective glassmorphism panels.
 * Runs at the start of {@code GuiRenderer.render()} only during frames where a glass widget requests it.
 */
@Environment(EnvType.CLIENT)
public final class UiBackdropBlur {
   private static final int DOWNSAMPLE = 4;
   private static final float[] PASS_OFFSETS = {1.0F, 1.85F, 2.75F, 3.65F};
   private static final Matrix4f IDENTITY = new Matrix4f();
   private static final Vector3f ZERO_VEC = new Vector3f();

   private static TextureTarget targetA;
   private static TextureTarget targetB;
   private static GpuBuffer dummyVbo;
   private static boolean requestedThisFrame;
   private static boolean disabledAfterFailure;
   private static int cachedW;
   private static int cachedH;

   private UiBackdropBlur() {
   }

   public static TextureSetup requestAndGetSetup() {
      if (disabledAfterFailure || ShaderCompat.isShadersActive()) {
         return null;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.getMainRenderTarget() == null) {
         return null;
      }
      RenderTarget main = mc.getMainRenderTarget();
      if (main.width < 8 || main.height < 8) {
         return null;
      }
      try {
         ensureTargets(Math.max(4, main.width / DOWNSAMPLE), Math.max(4, main.height / DOWNSAMPLE));
         if (targetA == null || targetA.getColorTextureView() == null) {
            return null;
         }
         requestedThisFrame = true;
         return TextureSetup.singleTexture(targetA.getColorTextureView());
      } catch (Throwable t) {
         disableWithLog(t);
         return null;
      }
   }

   public static void captureIfRequested() {
      if (!requestedThisFrame) {
         return;
      }
      requestedThisFrame = false;
      if (disabledAfterFailure || ShaderCompat.isShadersActive()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null) {
         return;
      }
      RenderTarget main = mc.getMainRenderTarget();
      if (main == null || main.getColorTextureView() == null || targetA == null || targetB == null) {
         return;
      }

      try {
         int targetW = Math.max(4, main.width / DOWNSAMPLE);
         int targetH = Math.max(4, main.height / DOWNSAMPLE);
         if (targetW != cachedW || targetH != cachedH) {
            return;
         }
         CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
         runKawasePass(encoder, main.getColorTextureView(), targetA.getColorTextureView(), PASS_OFFSETS[0], "sexmod_ui_blur_down");

         GpuTextureView src = targetA.getColorTextureView();
         GpuTextureView dst = targetB.getColorTextureView();
         for (int i = 1; i < PASS_OFFSETS.length; i++) {
            runKawasePass(encoder, src, dst, PASS_OFFSETS[i], "sexmod_ui_blur_pass_" + i);
            GpuTextureView tmp = src;
            src = dst;
            dst = tmp;
         }
         if (src != targetA.getColorTextureView()) {
            runKawasePass(encoder, src, targetA.getColorTextureView(), 1.0F, "sexmod_ui_blur_final");
         }
      } catch (Throwable t) {
         disableWithLog(t);
      }
   }

   private static void runKawasePass(
      CommandEncoder encoder, GpuTextureView source, GpuTextureView dest, float offset, String label
   ) {
      GpuBufferSlice transform = RenderSystem.getDynamicUniforms()
         .writeTransform(IDENTITY, new Vector4f(offset, 0.0F, 0.0F, 1.0F), ZERO_VEC, IDENTITY, 0.0F);
      try (RenderPass pass = encoder.createRenderPass(
         () -> label,
         dest,
         OptionalInt.empty()
      )) {
         pass.setPipeline(UiPipelines.KAWASE_BLUR);
         pass.setUniform("DynamicTransforms", transform);
         if (dummyVbo != null) {
            pass.setVertexBuffer(0, dummyVbo);
         }
         pass.bindSampler("Sampler0", source);
         pass.draw(0, 3);
      }
   }

   private static void ensureTargets(int w, int h) {
      if (targetA != null && targetB != null && w == cachedW && h == cachedH) {
         return;
      }
      dispose();
      targetA = new TextureTarget("sexmod_ui_blur_a", w, h, false);
      targetB = new TextureTarget("sexmod_ui_blur_b", w, h, false);
      CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
      if (targetA.getColorTexture() != null) {
         enc.clearColorTexture(targetA.getColorTexture(), 0xFF0F0D17);
      }
      if (targetB.getColorTexture() != null) {
         enc.clearColorTexture(targetB.getColorTexture(), 0xFF0F0D17);
      }
      if (dummyVbo == null) {
         ByteBuffer empty = MemoryUtil.memCalloc(16);
         try {
            dummyVbo = RenderSystem.getDevice().createBuffer(() -> "sexmod_ui_blur_dummy", GpuBuffer.USAGE_VERTEX, empty);
         } finally {
            MemoryUtil.memFree(empty);
         }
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
      if (dummyVbo != null) {
         dummyVbo.close();
         dummyVbo = null;
      }
      cachedW = 0;
      cachedH = 0;
      requestedThisFrame = false;
   }
}
