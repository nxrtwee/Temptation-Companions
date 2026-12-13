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
import com.nxrtweetg.sexmod.girls.state.GirlPaymentItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Renders the offered payment as a real item on the {@code itemRenderer} bone, the way the 1.12.2
 * original did ({@code GirlRenderer.b}).
 */
@OnlyIn(Dist.CLIENT)
public final class GirlPaymentGeoLayer extends GeoRenderLayer<SceneGirlEntity> {
   private static final String BONE = "itemRenderer";
   /** The original rendered the payment at 1:1 bone scale ({@code GirlEntity.n} defaults to 1.0f). */
   private static final float SCALE = 1.0F;

   public GirlPaymentGeoLayer(GeoRenderer<SceneGirlEntity> renderer) {
      super(renderer);
   }

   @Override
   public void render(
      PoseStack poseStack, SceneGirlEntity animatable, BakedGeoModel model,
      RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
      float partialTick, int packedLight, int packedOverlay
   ) {
      int amount = animatable.trackedPaymentAmount();
      if (amount <= 0) {
         return;
      }

      // The tracked amount stays positive until the whole scene resets, but the offer is only on
      // the table during the payment phase - afterwards the item would keep floating at the bone's
      // parked position for the rest of the scene.
      if (animatable.trackedScenePhase() != GirlScenePhase.PAYMENT) {
         return;
      }

      GirlPaymentItem payment = animatable.trackedPaymentItem();
      GeoBone bone = model.getBone(BONE).orElse(null);
      if (bone == null) {
         return;
      }

      ItemStack stack = new ItemStack(payment.item());
      poseStack.pushPose();
      GirlEntityRenderer.prepMatrixToBone(poseStack, bone);
      RenderUtil.translateToPivotPoint(poseStack, bone);
      for (int i = 0; i < amount; i++) {
         poseStack.pushPose();
         // fan the coins apart so a stack of three reads as three items, as in the original
         poseStack.translate(0.0F, 0.0F, (i - (amount - 1) / 2.0F) * 0.025F);
         poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees((i - (amount - 1) / 2.0F) * -15.0F));
         poseStack.scale(SCALE, SCALE, SCALE);
         Minecraft.getInstance().getItemRenderer().renderStatic(
            animatable, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, false,
            poseStack, bufferSource, animatable.level(), packedLight, OverlayTexture.NO_OVERLAY, 0
         );
         poseStack.popPose();
      }
      poseStack.popPose();
   }
}
