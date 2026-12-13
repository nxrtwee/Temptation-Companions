package com.nxrtweetg.sexmod.client;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.RenderUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws equipped mainhand/work items on the {@code weapon} bone and offhand items on
 * {@code offhand} (or {@code customHandL}).
 */
@OnlyIn(Dist.CLIENT)
public final class GirlWeaponGeoLayer extends GeoRenderLayer<SceneGirlEntity> {
   private static final String RIGHT_BONE = "weapon";
   private static final String OFFHAND_BONE = "offhand";
   private static final String OFFHAND_FALLBACK_BONE = "customHandL";

   public GirlWeaponGeoLayer(GeoRenderer<SceneGirlEntity> renderer) {
      super(renderer);
   }

   @Override
   public void render(
      PoseStack poseStack, SceneGirlEntity animatable, BakedGeoModel model,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay
   ) {
      if (animatable.trackedScenePhase() != GirlScenePhase.IDLE) {
         return;
      }

      ItemStack weapon = GirlEntityRenderer.mainHandFor(animatable);
      if (!weapon.isEmpty()) {
         GeoBone bone = model.getBone(RIGHT_BONE).orElse(null);
         if (bone != null) {
            poseStack.pushPose();
            GirlEntityRenderer.prepMatrixToBone(poseStack, bone);
            RenderUtil.translateToPivotPoint(poseStack, bone);
            Minecraft.getInstance().getItemRenderer().renderStatic(
               animatable, weapon, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false,
               poseStack, bufferSource, animatable.level(), packedLight, OverlayTexture.NO_OVERLAY, 0
            );
            poseStack.popPose();
         }
      }

      ItemStack offhand = animatable.getItemBySlot(EquipmentSlot.OFFHAND);
      if (!offhand.isEmpty()) {
         GeoBone offBone = model.getBone(OFFHAND_BONE).orElse(null);
         if (offBone == null) {
            offBone = model.getBone(OFFHAND_FALLBACK_BONE).orElse(null);
         }
         if (offBone != null) {
            poseStack.pushPose();
            GirlEntityRenderer.prepMatrixToBone(poseStack, offBone);
            RenderUtil.translateToPivotPoint(poseStack, offBone);
            Minecraft.getInstance().getItemRenderer().renderStatic(
               animatable, offhand, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, false,
               poseStack, bufferSource, animatable.level(), packedLight, OverlayTexture.NO_OVERLAY, 0
            );
            poseStack.popPose();
         }
      }
   }
}
