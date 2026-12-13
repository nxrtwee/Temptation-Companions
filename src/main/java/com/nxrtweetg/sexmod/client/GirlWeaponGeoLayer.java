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
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws equipped mainhand/work items on the {@code weapon} bone and offhand items on
 * {@code offhand} (or {@code customHandL}).
 */
@Environment(EnvType.CLIENT)
public final class GirlWeaponGeoLayer extends GeoRenderLayer<SceneGirlEntity> {
   private static final String RIGHT_BONE = "weapon";
   private static final String OFFHAND_BONE = "offhand";
   private static final String OFFHAND_FALLBACK_BONE = "customHandL";

   private final ItemModelResolver itemModelResolver;

   public GirlWeaponGeoLayer(Context context, GeoRenderer<SceneGirlEntity> renderer) {
      super(renderer);
      this.itemModelResolver = context.getItemModelResolver();
   }

   @Override
   public void render(
      PoseStack poseStack, SceneGirlEntity animatable, BakedGeoModel model,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay, int renderColor
   ) {
      if (animatable.trackedScenePhase() != GirlScenePhase.IDLE) {
         return;
      }

      ItemStack weapon = GirlEntityRenderer.mainHandFor(animatable);
      if (!weapon.isEmpty()) {
         GeoBone bone = model.getBone(RIGHT_BONE).orElse(null);
         if (bone != null) {
            ItemStackRenderState stackState = new ItemStackRenderState();
            this.itemModelResolver.updateForTopItem(
               stackState, weapon, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false, Minecraft.getInstance().level, animatable, 0
            );
            poseStack.pushPose();
            GirlEntityRenderer.prepMatrixToBone(poseStack, bone);
            RenderUtil.translateToPivotPoint(poseStack, bone);
            stackState.render(poseStack, bufferSource, packedLight, OverlayTexture.NO_OVERLAY);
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
            ItemStackRenderState offhandState = new ItemStackRenderState();
            this.itemModelResolver.updateForTopItem(
               offhandState, offhand, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, false, Minecraft.getInstance().level, animatable, 0
            );
            poseStack.pushPose();
            GirlEntityRenderer.prepMatrixToBone(poseStack, offBone);
            RenderUtil.translateToPivotPoint(poseStack, offBone);
            offhandState.render(poseStack, bufferSource, packedLight, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
         }
      }
   }
}
