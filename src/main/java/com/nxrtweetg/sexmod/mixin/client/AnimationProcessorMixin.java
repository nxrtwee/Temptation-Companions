package com.nxrtweetg.sexmod.mixin.client;

import java.util.Map;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationProcessor;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/**
 * Restores the clean-slate-per-frame contract in GeckoLib 4.8.5: resets every bone to its model
 * pose before tickAnimation writes the animated values (preventing exponential accumulation of
 * head rotation / scale across frames) and clamps negative transition blend progress at zero.
 */
@OnlyIn(Dist.CLIENT)
@Mixin(value = AnimationProcessor.class, remap = false)
public abstract class AnimationProcessorMixin {
   @Shadow(remap = false)
   private Map<String, GeoBone> bones;

   @Inject(method = "tickAnimation", at = @At("HEAD"), remap = false)
   private void sexmod$resetBonesToModelPose(
      GeoAnimatable animatable,
      GeoModel<?> model,
      AnimatableManager<?> animatableManager,
      double animTime,
      AnimationState<?> event,
      boolean crashWhenMissed,
      CallbackInfo ci
   ) {
      for (GeoBone bone : this.bones.values()) {
         BoneSnapshot initial = bone.getInitialSnapshot();
         if (initial == null) {
            continue;
         }
         bone.setPosX(initial.getOffsetX());
         bone.setPosY(initial.getOffsetY());
         bone.setPosZ(initial.getOffsetZ());
         bone.setRotX(initial.getRotX());
         bone.setRotY(initial.getRotY());
         bone.setRotZ(initial.getRotZ());
         bone.setScaleX(initial.getScaleX());
         bone.setScaleY(initial.getScaleY());
         bone.setScaleZ(initial.getScaleZ());
         bone.resetStateChanges();
      }
   }

   @Redirect(method = "tickAnimation", at = @At(value = "INVOKE", target = "Ljava/lang/Math;min(DD)D"), remap = false)
   private double sexmod$clampBlendProgress(double delta, double cap) {
      double progress = Math.min(delta, cap);
      return progress < 0.0 ? 0.0 : progress;
   }
}
