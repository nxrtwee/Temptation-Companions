package com.nxrtweetg.sexmod.mixin.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.loading.json.typeadapter.BakedAnimationsAdapter;
import software.bernie.geckolib.loading.math.MathValue;
import software.bernie.geckolib.loading.math.value.Constant;

/**
 * GeckoLib 5.2.2 leaves non-Constant static math expressions (such as {@code Calculation} or
 * {@code Negative} from Molang strings like {@code "12.5-9"}) in degrees without X/Y rotation
 * negation inside {@code buildKeyframeStack}, and then {@code compressMathValue} replaces any
 * immutable expression with a {@link Constant} holding raw degrees. At runtime,
 * {@code AnimationController.getAnimationPointAtTick} skips radian conversion and X/Y negation
 * whenever the keyframe endpoint is a {@link Constant}, feeding raw degrees as radians.
 * Keeping non-Constant values un-interned preserves runtime conversion and axis negation.
 */
@Environment(EnvType.CLIENT)
@Mixin(value = BakedAnimationsAdapter.class, remap = false)
public abstract class BakedAnimationsAdapterMixin {
   @Inject(method = "compressMathValue", at = @At("HEAD"), cancellable = true, remap = false)
   private void sexmod$skipCompressionForNonConstant(MathValue value, CallbackInfoReturnable<MathValue> cir) {
      if (!(value instanceof Constant)) {
         cir.setReturnValue(value);
      }
   }
}
