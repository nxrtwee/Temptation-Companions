package com.nxrtweetg.sexmod.mixin.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.loading.math.MathParser;
import software.bernie.geckolib.loading.math.Operator;

@OnlyIn(Dist.CLIENT)
@Mixin(value = MathParser.class, remap = false)
abstract class MathParserMixin {
   @Inject(method = "isLikelyVariable", at = @At("RETURN"), cancellable = true, remap = false)
   private static void sexmod$lenientVariableCheck(String string, CallbackInfoReturnable<Boolean> cir) {
      if (!cir.getReturnValue()
         && string != null
         && !string.isEmpty()
         && !MathParser.isNumeric(string)
         && !MathParser.isFunctionRegistered(string)
         && !Operator.isOperator(string)
         && !"?".equals(string)
         && !":".equals(string)) {
         cir.setReturnValue(true);
      }
   }
}
