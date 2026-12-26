package com.nxrtweetg.sexmod.mixin.client;

import com.nxrtweetg.sexmod.client.ui.render.UiPortraitRenderer;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Registers {@link UiPortraitRenderer} with {@code GuiRenderer} so live 3D companion portraits
 * composite cleanly through our SDF circular/rounded mask shader.
 */
@Environment(EnvType.CLIENT)
@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
   @ModifyArg(
      method = "<init>",
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/gui/render/GuiRenderer;<init>(Lnet/minecraft/client/renderer/state/gui/GuiRenderState;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;Ljava/util/List;)V"
      ),
      index = 4
   )
   private List<PictureInPictureRenderer<?>> sexmod$registerUiPortraitRenderer(List<PictureInPictureRenderer<?>> renderers) {
      List<PictureInPictureRenderer<?>> expanded = new ArrayList<>(renderers);
      Minecraft mc = Minecraft.getInstance();
      expanded.add(new UiPortraitRenderer(mc.renderBuffers().bufferSource(), mc.getEntityRenderDispatcher()));
      return List.copyOf(expanded);
   }
}
