package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.LinkedHashMap;
import java.util.Map;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Offscreen FBO portrait renderer for Minecraft 1.21.4 / 1.21.1 (OpenGL 3.3 Core).
 * Renders a live 3D companion head or full body cleanly into a dedicated TextureTarget and
 * composites it through {@link UiGlBackend#drawTexSdfQuad} with a crisp circular/rounded SDF mask.
 */
@OnlyIn(Dist.CLIENT)
public final class UiPortraitRenderer {
   private static final int MAX_SLOTS = 24;
   private static final Map<Long, TextureTarget> SLOTS = new LinkedHashMap<>(16, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<Long, TextureTarget> eldest) {
         if (this.size() > MAX_SLOTS) {
            eldest.getValue().destroyBuffers();
            return true;
         }
         return false;
      }
   };

   private UiPortraitRenderer() {
   }

   public static void renderPortrait(
      GuiGraphics ctx, LivingEntity entity,
      int x, int y, int width, int height,
      float cornerRadius, float vignette,
      float scale, Vector3f translation, Quaternionf rot, Quaternionf cameraAngle
   ) {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || entity == null || width <= 2 || height <= 2) {
         return;
      }
      ctx.flush();

      int guiScale = Math.max(1, (int)mc.getWindow().getGuiScale());
      int texW = Math.max(16, width * guiScale);
      int texH = Math.max(16, height * guiScale);
      long key = (((long)x & 0xFFFFL) << 48) | (((long)y & 0xFFFFL) << 32)
         | (((long)texW & 0xFFFFL) << 16) | ((long)texH & 0xFFFFL);
      TextureTarget fbo = SLOTS.get(key);
      if (fbo == null || fbo.width != texW || fbo.height != texH) {
         if (fbo != null) fbo.destroyBuffers();
         fbo = new TextureTarget(texW, texH, true, Minecraft.ON_OSX);
         fbo.setFilterMode(GL11.GL_LINEAR);
         SLOTS.put(key, fbo);
      }

      int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
      int prevVp[] = new int[4];
      GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevVp);
      var main = mc.getMainRenderTarget();
      int prevMainFbo = main.frameBufferId;
      Matrix4f prevProj = new Matrix4f(RenderSystem.getProjectionMatrix());
      var prevVertexSorting = RenderSystem.getVertexSorting();
      boolean prevScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
      var mvStack = RenderSystem.getModelViewStack();
      mvStack.pushMatrix();
      mvStack.identity();
      RenderSystem.applyModelViewMatrix();

      try {
         GL11.glDisable(GL11.GL_SCISSOR_TEST);
         GL11.glColorMask(true, true, true, true);
         GL11.glDepthFunc(GL11.GL_LEQUAL);
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         RenderSystem.enableDepthTest();
         RenderSystem.depthMask(true);
         fbo.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
         fbo.clear(Minecraft.ON_OSX);
         fbo.bindWrite(true);
         // Redirect MAIN_TARGET lookups inside RenderType/GeckoLib layers into our offscreen portrait FBO
         main.frameBufferId = fbo.frameBufferId;

         Matrix4f ortho = new Matrix4f().setOrtho(0.0F, width, height, 0.0F, -1000.0F, 1000.0F);
         RenderSystem.setProjectionMatrix(ortho, com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);

         PoseStack ps = new PoseStack();
         ps.translate(width * 0.5F, height * 0.5F, 50.0F);
         ps.scale(scale, scale, -scale);
         ps.translate(translation.x, translation.y, translation.z);
         ps.mulPose(rot);

         Lighting.setupForEntityInInventory();
         EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
         if (cameraAngle != null) {
            dispatcher.overrideCameraOrientation(cameraAngle.conjugate(new Quaternionf()).rotateY((float)Math.PI));
         }
         dispatcher.setRenderShadow(false);

         float prevBody = entity.yBodyRot;
         float prevBodyO = entity.yBodyRotO;
         float prevY = entity.getYRot();
         float prevYO = entity.yRotO;
         float prevX = entity.getXRot();
         float prevXO = entity.xRotO;
         float prevHead = entity.yHeadRot;
         float prevHeadO = entity.yHeadRotO;
         try {
            entity.yBodyRot = 180.0F;
            entity.yBodyRotO = 180.0F;
            entity.setYRot(180.0F);
            entity.yRotO = 180.0F;
            entity.setXRot(0.0F);
            entity.xRotO = 0.0F;
            entity.yHeadRot = 180.0F;
            entity.yHeadRotO = 180.0F;
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            dispatcher.render(entity, 0.0, 0.0, 0.0, 0.0F, 1.0F, ps, buffers, 0x00F000F0);
            buffers.endBatch();
         } finally {
            entity.yBodyRot = prevBody;
            entity.yBodyRotO = prevBodyO;
            entity.setYRot(prevY);
            entity.yRotO = prevYO;
            entity.setXRot(prevX);
            entity.xRotO = prevXO;
            entity.yHeadRot = prevHead;
            entity.yHeadRotO = prevHeadO;
            dispatcher.setRenderShadow(true);
            Lighting.setupFor3DItems();
         }
      } finally {
         main.frameBufferId = prevMainFbo;
         mvStack.popMatrix();
         RenderSystem.applyModelViewMatrix();
         RenderSystem.setProjectionMatrix(prevProj, prevVertexSorting);
         // Always restore mainRenderTarget (prevFbo can be 0 when Blaze3D bound lazily via main)
         GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo > 0 ? prevFbo : prevMainFbo);
         GL11.glViewport(prevVp[0], prevVp[1], prevVp[2], prevVp[3]);
         if (prevScissor) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
      }

      UiGlBackend.drawTexSdfQuadScreen(
         ctx, fbo.getColorTextureId(), true,
         x, y, width, height,
         0.0F, 1.0F, 1.0F, 0.0F,
         cornerRadius, vignette, 0xFFFFFFFF
      );
   }

   public static void disposeAll() {
      for (TextureTarget fbo : SLOTS.values()) {
         fbo.destroyBuffers();
      }
      SLOTS.clear();
   }
}
