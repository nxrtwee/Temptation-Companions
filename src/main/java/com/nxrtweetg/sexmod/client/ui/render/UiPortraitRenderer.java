package com.nxrtweetg.sexmod.client.ui.render;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.nxrtweetg.sexmod.mixin.client.PictureInPictureRendererAccessor;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/**
 * Renders live companion portraits into an offscreen texture and composites them through
 * {@link UiTexSdfElement} with a smooth anti-aliased circular / rounded-rectangle SDF mask.
 */
@Environment(EnvType.CLIENT)
public final class UiPortraitRenderer extends PictureInPictureRenderer<UiPortraitRenderState> {
   private static final Matrix3x2f IDENTITY_POSE = new Matrix3x2f();
   private static final int MAX_SLOTS = 24;

   private static final class PortraitSlot {
      GpuTexture texture;
      GpuTextureView textureView;
      GpuTexture depthTexture;
      GpuTextureView depthTextureView;

      void close() {
         if (this.textureView != null) { this.textureView.close(); this.textureView = null; }
         if (this.texture != null) { this.texture.close(); this.texture = null; }
         if (this.depthTextureView != null) { this.depthTextureView.close(); this.depthTextureView = null; }
         if (this.depthTexture != null) { this.depthTexture.close(); this.depthTexture = null; }
      }
   }

   private final EntityRenderDispatcher entityRenderDispatcher;
   private final Map<Long, PortraitSlot> slots = new LinkedHashMap<>(16, 0.75F, true) {
      @Override
      protected boolean removeEldestEntry(Map.Entry<Long, PortraitSlot> eldest) {
         if (this.size() > MAX_SLOTS) {
            eldest.getValue().close();
            return true;
         }
         return false;
      }
   };

   public UiPortraitRenderer(EntityRenderDispatcher entityRenderDispatcher) {
      this.entityRenderDispatcher = entityRenderDispatcher;
   }

   @Override
   public void prepare(
      UiPortraitRenderState state,
      GuiRenderState guiRenderState,
      FeatureRenderDispatcher featureRenderDispatcher,
      int guiScale
   ) {
      // Give every portrait position its own GPU texture so multiple portraits drawn in the same
      // frame (e.g. the 13-companion selection grid) never overwrite one another's texture!
      long key = (((long)state.x0() & 0xFFFFL) << 48)
         | (((long)state.y0() & 0xFFFFL) << 32)
         | (((long)state.x1() & 0xFFFFL) << 16)
         | ((long)state.y1() & 0xFFFFL);
      PortraitSlot slot = this.slots.computeIfAbsent(key, k -> new PortraitSlot());
      PictureInPictureRendererAccessor acc = (PictureInPictureRendererAccessor)(Object)this;

      acc.sexmod$setTexture(slot.texture);
      acc.sexmod$setTextureView(slot.textureView);
      acc.sexmod$setDepthTexture(slot.depthTexture);
      acc.sexmod$setDepthTextureView(slot.depthTextureView);
      try {
         super.prepare(state, guiRenderState, featureRenderDispatcher, guiScale);
      } finally {
         slot.texture = acc.sexmod$getTexture();
         slot.textureView = acc.sexmod$getTextureView();
         slot.depthTexture = acc.sexmod$getDepthTexture();
         slot.depthTextureView = acc.sexmod$getDepthTextureView();
      }
   }

   @Override
   public void close() {
      PictureInPictureRendererAccessor acc = (PictureInPictureRendererAccessor)(Object)this;
      acc.sexmod$setTexture(null);
      acc.sexmod$setTextureView(null);
      acc.sexmod$setDepthTexture(null);
      acc.sexmod$setDepthTextureView(null);
      for (PortraitSlot slot : this.slots.values()) {
         slot.close();
      }
      this.slots.clear();
      super.close();
   }

   @Override
   public Class<UiPortraitRenderState> getRenderStateClass() {
      return UiPortraitRenderState.class;
   }

   @Override
   protected void renderToTexture(UiPortraitRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
      Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
      Vector3fc t = state.translation();
      poseStack.translate(t.x(), t.y(), t.z());
      poseStack.rotate(state.rotation());

      CameraRenderState camera = new CameraRenderState();
      Quaternionfc overrideAngle = state.overrideCameraAngle();
      if (overrideAngle != null) {
         camera.orientation = overrideAngle.conjugate(new Quaternionf()).rotateY((float)Math.PI);
      }

      this.entityRenderDispatcher.submit(state.renderState(), camera, 0.0, 0.0, 0.0, poseStack, collector);
   }

   @Override
   protected void blitTexture(UiPortraitRenderState state, GuiRenderState guiRenderState) {
      GpuTextureView view = ((PictureInPictureRendererAccessor)(Object)this).sexmod$getTextureView();
      if (view == null) {
         return;
      }
      GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      TextureSetup setup = TextureSetup.singleTexture(view, linear);
      float w = state.x1() - state.x0();
      float h = state.y1() - state.y0();
      guiRenderState.addGuiElement(UiTexSdfElement.create(
         UiPipelines.GUI_TEX_SDF_PREMULTIPLIED,
         setup,
         IDENTITY_POSE,
         state.x0(),
         state.y0(),
         w,
         h,
         0.0F,
         1.0F,
         1.0F,
         0.0F,
         state.cornerRadius(),
         state.vignetteStrength(),
         0xFFFFFFFF,
         0xFFFFFFFF,
         0xFFFFFFFF,
         0xFFFFFFFF,
         state.scissorArea()
      ));
   }

   @Override
   protected float getTranslateY(int height, int guiScale) {
      return height / 2.0F;
   }

   @Override
   protected String getTextureLabel() {
      return "sexmod_ui_portrait";
   }
}
