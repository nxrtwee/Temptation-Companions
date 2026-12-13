package com.nxrtweetg.sexmod.client;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the partner's body (steve subtree) in passes:
 * <ol>
 *   <li>Player's real skin - full steve subtree, genital bones hidden.</li>
 *   <li>Hardcoded {@code steve.png} - only genital bones.</li>
 * </ol>
 */
@Environment(EnvType.CLIENT)
public final class GirlSteveGeoLayer extends GeoRenderLayer<SceneGirlEntity> {
   private static final String BONE_STEVE = "steve";
   private static final ResourceLocation PLAYER_SKIN = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/player/steve.png");
   private static final String[] GENITAL_ROOT_BONES = {"cock", "ballL", "ballR"};
   private static final String[] BODY_BONES_TO_HIDE = {"Head2", "LeftArm", "RightArm", "LeftLeg", "RightLeg", "blocks"};

   private final GirlEntityRenderer girlRenderer;

   public GirlSteveGeoLayer(GirlEntityRenderer renderer) {
      super(renderer);
      this.girlRenderer = renderer;
   }

   private ResourceLocation resolveTexture() {
      ResourceLocation playerSkin = GirlSceneCameraController.getLockedPartnerSkin();
      return playerSkin != null ? playerSkin : PLAYER_SKIN;
   }

   @Override
   public void render(
      PoseStack poseStack, SceneGirlEntity animatable, BakedGeoModel model,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay, int renderColor
   ) {
      if (!animatable.shouldRenderPlayerTracked()) {
         return;
      }

      GeoBone steve = model.getBone(BONE_STEVE).orElse(null);
      if (steve == null) {
         return;
      }

      boolean partnerIsSlim = GirlSceneCameraController.isLockedPartnerSlim();
      Minecraft mc = Minecraft.getInstance();
      boolean isLocalPartner = mc.player != null
         && animatable.trackedActivePlayer().map(uuid -> uuid.equals(mc.player.getUUID())).orElse(false);

      // The rig pass keeps this whole subtree hidden so the girl's own texture pass skips it; reveal
      // it for our passes and restore afterwards.
      steve.setHidden(false);
      steve.setChildrenHidden(false);
      poseStack.pushPose();
      if (steve.getParent() != null) {
         GirlEntityRenderer.prepMatrixToBone(poseStack, steve.getParent());
      }
      try {
         // Pass 1: player skin - full body, genital bones hidden and the wrong arm variant hidden.
         RenderType skinType = this.renderer.getRenderType(animatable, this.resolveTexture(), bufferSource, partialTick);
         if (skinType != null) {
            VertexConsumer skinBuffer = bufferSource.getBuffer(skinType);
            setGenitalsHidden(model, true);
            GirlEntityRenderer.applyPartnerArmModel(model, partnerIsSlim);
            boolean hideFirstPersonHead = isLocalPartner && mc.options.getCameraType().isFirstPerson();
            if (hideFirstPersonHead) {
               setMeshOnly(model, "Head2", true);
            }
            renderSubtree(animatable, poseStack, steve, bufferSource, skinBuffer, packedLight, packedOverlay, renderColor);
            if (hideFirstPersonHead) {
               setMeshOnly(model, "Head2", false);
            }
            setGenitalsHidden(model, false);
         }

         // Pass 2: steve.png - only genitals (all characters including jenny).
         RenderType steveType = this.renderer.getRenderType(animatable, PLAYER_SKIN, bufferSource, partialTick);
         if (steveType != null) {
            VertexConsumer steveBuffer = bufferSource.getBuffer(steveType);
            setGenitalsHidden(model, false);
            setMeshOnly(model, "Torso2", true);
            setBonesHidden(model, BODY_BONES_TO_HIDE, true);
            renderSubtree(animatable, poseStack, steve, bufferSource, steveBuffer, packedLight, packedOverlay, renderColor);
            setBonesHidden(model, BODY_BONES_TO_HIDE, false);
            setMeshOnly(model, "Torso2", false);
            setGenitalsHidden(model, false);
         }
      } finally {
         poseStack.popPose();
         steve.setHidden(true);
         steve.setChildrenHidden(true);
      }
   }

   private void renderSubtree(
      SceneGirlEntity animatable, PoseStack poseStack, GeoBone bone,
      MultiBufferSource bufferSource, VertexConsumer buffer,
      int packedLight, int packedOverlay, int renderColor
   ) {
      poseStack.pushPose();
      RenderUtil.prepMatrixForBone(poseStack, bone);

      this.girlRenderer.captureCameraAnchor(animatable, poseStack, bone);

      if (!bone.isHidden()) {
         this.renderer.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, renderColor);
      }

      if (!bone.isHidingChildren()) {
         for (GeoBone child : bone.getChildBones()) {
            renderSubtree(animatable, poseStack, child, bufferSource, buffer, packedLight, packedOverlay, renderColor);
         }
      }

      poseStack.popPose();
   }

   private static void setGenitalsHidden(BakedGeoModel model, boolean hidden) {
      for (String rootName : GENITAL_ROOT_BONES) {
         model.getBone(rootName).ifPresent(bone -> setTreeHidden(bone, hidden));
      }
   }

   private static void setTreeHidden(GeoBone bone, boolean hidden) {
      bone.setHidden(hidden);
      bone.setChildrenHidden(hidden);
      for (GeoBone child : bone.getChildBones()) {
         setTreeHidden(child, hidden);
      }
   }

   private static void setBonesHidden(BakedGeoModel model, String[] names, boolean hidden) {
      for (String name : names) {
         model.getBone(name).ifPresent(bone -> {
            bone.setHidden(hidden);
            bone.setChildrenHidden(hidden);
         });
      }
   }

   /** Hides only the mesh of a bone, leaving its children traversable (for Torso2). */
   private static void setMeshOnly(BakedGeoModel model, String name, boolean hidden) {
      model.getBone(name).ifPresent(bone -> {
         bone.setHidden(hidden);
         bone.setChildrenHidden(false);
      });
   }
}
