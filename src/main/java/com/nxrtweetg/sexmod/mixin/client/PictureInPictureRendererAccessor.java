package com.nxrtweetg.sexmod.mixin.client;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Environment(EnvType.CLIENT)
@Mixin(PictureInPictureRenderer.class)
public interface PictureInPictureRendererAccessor {
   @Accessor("texture")
   GpuTexture sexmod$getTexture();

   @Accessor("texture")
   void sexmod$setTexture(GpuTexture texture);

   @Accessor("textureView")
   GpuTextureView sexmod$getTextureView();

   @Accessor("textureView")
   void sexmod$setTextureView(GpuTextureView textureView);

   @Accessor("depthTexture")
   GpuTexture sexmod$getDepthTexture();

   @Accessor("depthTexture")
   void sexmod$setDepthTexture(GpuTexture depthTexture);

   @Accessor("depthTextureView")
   GpuTextureView sexmod$getDepthTextureView();

   @Accessor("depthTextureView")
   void sexmod$setDepthTextureView(GpuTextureView depthTextureView);
}
