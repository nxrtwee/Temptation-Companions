package com.nxrtweetg.sexmod.mixin.client;

import com.nxrtweetg.sexmod.client.ui.render.UiBackdropBlur;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.render.GuiRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Captures and blurs the crisp world framebuffer right before GUI elements draw,
 * enabling selective frosted glassmorphism strictly inside rounded cards and pills.
 */
@Environment(EnvType.CLIENT)
@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
   @Inject(method = "render", at = @At("HEAD"))
   private void sexmod$captureUiBackdropBlur(CallbackInfo ci) {
      UiBackdropBlur.captureIfRequested();
   }
}
