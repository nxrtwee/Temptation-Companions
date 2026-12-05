package com.nxrtweetg.sexmod.client;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the partner's body (steve subtree) in passes:
 *
 * <p><b>Jenny</b>: single pass with JENNY_ATLAS covering the full subtree including genitals
 * (all UVs repacked into her atlas by the original mod). Player skin is not used.
 *
 * <p><b>All other characters</b>: two passes -
 * <ol>
 *   <li>Player's real skin - full steve subtree, genital bones hidden.</li>
 *   <li>Hardcoded {@code steve.png} - only genital bones. {@code steve.png} has flesh-coloured
 *       pixels at the UV coords the degenerate genital cubes sample.</li>
 * </ol>
 */
@OnlyIn(Dist.CLIENT)
public final class GirlSteveGeoLayer extends GeoRenderLayer<SceneGirlEntity> {
   private static final String BONE_STEVE = "steve";

   private static final ResourceLocation JENNY_ATLAS = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/entity/jenny/jenny.png");
   private static final ResourceLocation PLAYER_SKIN = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/player/steve.png");

   /** Genital root bones under Torso2 - hidden from player-skin pass, shown only in the genital pass. */
   private static final String[] GENITAL_BONES = {"cock", "ballL", "ballR"};

   /**
    * Body bones hidden in the genital pass (self + all children).
    * Torso2 is handled separately via a mesh-only hide (cubes skipped, children still walked).
    */
   private static final String[] BODY_BONES_TO_HIDE = {"Head2", "LeftArm", "RightArm", "LeftLeg", "RightLeg", "blocks"};

   private final GirlEntityRenderer girlRenderer;

   public GirlSteveGeoLayer(GirlEntityRenderer renderer) {
      super(renderer);
      this.girlRenderer = renderer;
   }

   private ResourceLocation resolveTexture(SceneGirlEntity animatable) {
      // All characters (including jenny after UV repack) use standard player skin layout.
      ResourceLocation playerSkin = GirlSceneCameraController.getLockedPartnerSkin();
      return playerSkin != null ? playerSkin : PLAYER_SKIN;
   }

   @Override
   public void render(
      PoseStack poseStack, SceneGirlEntity animatable, BakedGeoModel model,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay
   ) {
      if (!animatable.shouldRenderPlayerTracked()) {
         return;
      }

      GeoBone steve = model.getBone(BONE_STEVE).orElse(null);
      if (steve == null) {
         return;
      }

      boolean partnerIsSlim = GirlSceneCameraController.isLockedPartnerSlim();

      // GirlEntityRenderer hides steve so the girl's own texture pass skips it; reveal it for
      // our passes and restore afterwards.
      steve.setHidden(false);
      steve.setChildrenHidden(false);
      try {
         // Pass 1: player skin - full body, genital bones hidden and the wrong arm variant hidden.
         RenderType skinType = this.renderer.getRenderType(animatable, this.resolveTexture(animatable), bufferSource, partialTick);
         if (skinType != null) {
            VertexConsumer skinBuffer = bufferSource.getBuffer(skinType);
            setGenitalsHidden(model, true);
            GirlEntityRenderer.applyPartnerArmModel(model, partnerIsSlim);
            renderSubtree(poseStack, animatable, steve, bufferSource, skinBuffer, partialTick, packedLight, packedOverlay);
            setGenitalsHidden(model, false);
         }

         // Pass 2: steve.png - only genitals (all characters including jenny).
         RenderType steveType = this.renderer.getRenderType(animatable, PLAYER_SKIN, bufferSource, partialTick);
         if (steveType != null) {
            VertexConsumer steveBuffer = bufferSource.getBuffer(steveType);
            setGenitalsHidden(model, false);
            setMeshOnly(model, "Torso2", true);
            setBonesHidden(model, BODY_BONES_TO_HIDE, true);
            renderSubtree(poseStack, animatable, steve, bufferSource, steveBuffer, partialTick, packedLight, packedOverlay);
            setBonesHidden(model, BODY_BONES_TO_HIDE, false);
            setMeshOnly(model, "Torso2", false);
            setGenitalsHidden(model, false);
         }
      } finally {
         steve.setHidden(true);
         steve.setChildrenHidden(true);
      }
   }

   /**
    * The subtree is walked by hand: cubes of visible bones, children of bones that are not hiding
    * them - which is what the mesh-only hide of Torso2 needs.
    */
   private void renderSubtree(
      PoseStack poseStack, SceneGirlEntity animatable, GeoBone bone, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay
   ) {
      poseStack.pushPose();
      RenderUtil.prepMatrixForBone(poseStack, bone);

      // Head2/boyCam hang off the steve subtree, which the main recursion skips while steve is hidden.
      this.girlRenderer.captureCameraAnchor(animatable, poseStack, bone, partialTick);

      if (!bone.isHidden()) {
         this.renderer.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, -1);
      }

      if (!bone.isHidingChildren()) {
         for (GeoBone child : bone.getChildBones()) {
            renderSubtree(poseStack, animatable, child, bufferSource, buffer, partialTick, packedLight, packedOverlay);
         }
      }

      poseStack.popPose();
   }

   private static void setGenitalsHidden(BakedGeoModel model, boolean hidden) {
      for (String rootName : GENITAL_BONES) {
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
         // GeckoLib 4's setHidden(true) also sets childrenHidden(true); clear it so children
         // (cock, ballL, ballR) are still walked when Torso2's own chest mesh is skipped.
         bone.setChildrenHidden(false);
      });
   }
}
