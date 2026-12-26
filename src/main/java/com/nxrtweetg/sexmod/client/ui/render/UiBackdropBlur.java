package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.client.ShaderCompat;
import java.nio.IntBuffer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/**
 * OpenGL 3.3 quarter-resolution Dual-Kawase blur capture for selective frosted-glass panels
 * on Minecraft 1.21.4 / 1.21.1 (Fabric &amp; NeoForge).
 */
@OnlyIn(Dist.CLIENT)
public final class UiBackdropBlur {
   private static final int DOWNSAMPLE = 4;
   private static final float[] PASS_OFFSETS = {1.0F, 1.85F, 2.75F, 3.65F};

   private static TextureTarget targetA;
   private static TextureTarget targetB;
   private static boolean disabledAfterFailure;
   private static boolean capturedThisFrame;
   private static int cachedW;
   private static int cachedH;

   private UiBackdropBlur() {
   }

   /** Called once per frame right after the world renders so glass panels never blur each other. */
   public static void beginFrame() {
      capturedThisFrame = false;
   }

   /** Returns the GL texture ID of the blurred world backdrop, capturing it lazily once per frame. */
   public static int captureAndGetTextureId() {
      if (disabledAfterFailure || ShaderCompat.isShadersActive() || !UiGlBackend.ensureInit()) {
         return 0;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.getMainRenderTarget() == null) {
         return 0;
      }
      RenderTarget main = mc.getMainRenderTarget();
      if (main.width < 8 || main.height < 8 || main.getColorTextureId() <= 0) {
         return 0;
      }
      try {
         int tw = Math.max(4, main.width / DOWNSAMPLE);
         int th = Math.max(4, main.height / DOWNSAMPLE);
         ensureTargets(tw, th);
         if (capturedThisFrame) {
            return targetA.getColorTextureId();
         }
         capturedThisFrame = true;

         UiGlBackend.StateGuard guard = UiGlBackend.StateGuard.save();
         int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
         int[] prevVp = new int[4];
         try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer vp = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
            prevVp[0] = vp.get(0); prevVp[1] = vp.get(1); prevVp[2] = vp.get(2); prevVp[3] = vp.get(3);
         }
         boolean prevScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
         try {
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL20.glUseProgram(UiGlBackend.kawaseProg);
            GL30.glBindVertexArray(UiGlBackend.emptyVao);
            int uOff = GL20.glGetUniformLocation(UiGlBackend.kawaseProg, "uOffset");
            int uSam = GL20.glGetUniformLocation(UiGlBackend.kawaseProg, "Sampler0");
            GL20.glUniform1i(uSam, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glViewport(0, 0, tw, th);

            runPass(main.getColorTextureId(), targetA.frameBufferId, uOff, PASS_OFFSETS[0]);
            int srcTex = targetA.getColorTextureId();
            int dstFbo = targetB.frameBufferId;
            int dstTex = targetB.getColorTextureId();
            for (int i = 1; i < PASS_OFFSETS.length; i++) {
               runPass(srcTex, dstFbo, uOff, PASS_OFFSETS[i]);
               int tmpTex = srcTex;
               srcTex = dstTex;
               dstTex = tmpTex;
               dstFbo = (dstTex == targetA.getColorTextureId()) ? targetA.frameBufferId : targetB.frameBufferId;
            }
            if (srcTex != targetA.getColorTextureId()) {
               runPass(srcTex, targetA.frameBufferId, uOff, 1.0F);
            }
         } finally {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
            GL11.glViewport(prevVp[0], prevVp[1], prevVp[2], prevVp[3]);
            if (prevScissor) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
            guard.restore();
         }
         return targetA.getColorTextureId();
      } catch (Throwable t) {
         if (!disabledAfterFailure) {
            disabledAfterFailure = true;
            SexmodMod.LOGGER.warn("UI backdrop blur disabled: {}", t.getMessage());
         }
         return 0;
      }
   }

   private static void runPass(int sourceTexId, int destFboId, int uOffsetLoc, float offset) {
      GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, destFboId);
      GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexId);
      GL20.glUniform1f(uOffsetLoc, offset);
      GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
   }

   private static void ensureTargets(int w, int h) {
      if (targetA != null && targetB != null && w == cachedW && h == cachedH) {
         return;
      }
      dispose();
      targetA = new TextureTarget(w, h, false, Minecraft.ON_OSX);
      targetB = new TextureTarget(w, h, false, Minecraft.ON_OSX);
      targetA.setFilterMode(GL11.GL_LINEAR);
      targetB.setFilterMode(GL11.GL_LINEAR);
      cachedW = w;
      cachedH = h;
      capturedThisFrame = false;
   }

   public static void resetFailureFlag() {
      disabledAfterFailure = false;
   }

   public static void dispose() {
      if (targetA != null) { targetA.destroyBuffers(); targetA = null; }
      if (targetB != null) { targetB.destroyBuffers(); targetB = null; }
      cachedW = 0;
      cachedH = 0;
      capturedThisFrame = false;
   }
}
