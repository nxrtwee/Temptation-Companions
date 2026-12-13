package com.nxrtweetg.sexmod.client;

import software.bernie.geckolib.cache.model.GeoBone;
import software.bernie.geckolib.renderer.base.GeoRenderer;
import software.bernie.geckolib.renderer.base.PerBoneRender;
import software.bernie.geckolib.renderer.base.RenderPassInfo;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import java.util.function.BiConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the companion's held right-hand item/tool/block on {@code weapon} and offhand item
 * (totem, shield, bow, or building block) on {@code offhand} / {@code customHandL}.
 */
@Environment(EnvType.CLIENT)
public final class GirlWeaponGeoLayer extends GeoRenderLayer<SceneGirlEntity, Void, LivingEntityRenderState> {
   private static final String RIGHT_BONE = "weapon";
   private static final String OFFHAND_BONE = "offhand";
   private static final String OFFHAND_FALLBACK_BONE = "customHandL";

   private final ItemModelResolver itemModelResolver;

   public GirlWeaponGeoLayer(Context context, GeoRenderer<SceneGirlEntity, Void, LivingEntityRenderState> renderer) {
      super(renderer);
      this.itemModelResolver = context.getItemModelResolver();
   }

   @Override
   public void addRenderData(SceneGirlEntity animatable, Void relatedObject, LivingEntityRenderState renderState, float partialTick) {
      if (animatable.trackedScenePhase() != GirlScenePhase.IDLE) {
         return;
      }

      ItemStack main = mainHandFor(animatable);
      if (!main.isEmpty()) {
         ItemStackRenderState stackState = new ItemStackRenderState();
         this.itemModelResolver
            .updateForTopItem(stackState, main, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, animatable.level(), animatable, 0);
         renderState.addGeckolibData(GirlRenderData.WEAPON_STACK_STATE, stackState);
      }

      ItemStack offhand = animatable.getItemBySlot(EquipmentSlot.OFFHAND);
      if (!offhand.isEmpty()) {
         ItemStackRenderState offhandState = new ItemStackRenderState();
         this.itemModelResolver
            .updateForTopItem(offhandState, offhand, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, animatable.level(), animatable, 0);
         renderState.addGeckolibData(GirlRenderData.OFFHAND_STACK_STATE, offhandState);
      }
   }

   @Override
   public void addPerBoneRender(RenderPassInfo<LivingEntityRenderState> renderPassInfo, BiConsumer<GeoBone, PerBoneRender<LivingEntityRenderState>> consumer) {
      if (!renderPassInfo.willRender()) {
         return;
      }

      LivingEntityRenderState renderState = renderPassInfo.renderState();
      ItemStackRenderState mainState = renderState.getGeckolibData(GirlRenderData.WEAPON_STACK_STATE);
      if (mainState != null) {
         renderPassInfo.model()
            .getBone(RIGHT_BONE)
            .ifPresent(bone -> consumer.accept(bone, (pass, renderedBone, renderTasks) -> {
               PoseStack poseStack = pass.poseStack();
               poseStack.pushPose();
               mainState.submit(poseStack, renderTasks, pass.packedLight(), OverlayTexture.NO_OVERLAY, renderState.outlineColor);
               poseStack.popPose();
            }));
      }

      ItemStackRenderState offState = renderState.getGeckolibData(GirlRenderData.OFFHAND_STACK_STATE);
      if (offState != null) {
         var offBone = renderPassInfo.model().getBone(OFFHAND_BONE);
         if (offBone.isEmpty()) {
            offBone = renderPassInfo.model().getBone(OFFHAND_FALLBACK_BONE);
         }
         offBone.ifPresent(bone -> consumer.accept(bone, (pass, renderedBone, renderTasks) -> {
            PoseStack poseStack = pass.poseStack();
            poseStack.pushPose();
            offState.submit(poseStack, renderTasks, pass.packedLight(), OverlayTexture.NO_OVERLAY, renderState.outlineColor);
            poseStack.popPose();
         }));
      }
   }

   private static ItemStack mainHandFor(SceneGirlEntity girl) {
      if (girl.resolvedActivity() == GirlActivity.WORKING) {
         ItemStack work = girl.trackedWorkItem();
         if (!work.isEmpty()) {
            return work;
         }
      }
      if (girl.resolvedActivity() == GirlActivity.COMBAT_BOW) {
         return ItemStack.EMPTY;
      }
      return girl.getItemBySlot(EquipmentSlot.MAINHAND);
   }
}
