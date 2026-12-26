package com.nxrtweetg.sexmod.mixin.client;

import com.nxrtweetg.sexmod.client.GirlPreviewCameraController;
import com.nxrtweetg.sexmod.client.GirlSceneCameraState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@OnlyIn(Dist.CLIENT)
@Mixin({Camera.class})
public abstract class CameraMixin {
   @Shadow
   protected abstract void setPosition(Vec3 pos);

   @Shadow
   protected abstract void setRotation(float yaw, float pitch);

   @Inject(method = "setup", at = @At("TAIL"))
   private void sexmod$applyCustomCameras(
      BlockGetter level, Entity focused, boolean detached, boolean thirdPerson, float partialTick, CallbackInfo ci
   ) {
      GirlPreviewCameraController.CameraPose preview = GirlPreviewCameraController.computeOrbitPose(partialTick);
      if (preview != null) {
         this.setPosition(preview.pos());
         this.setRotation(preview.yaw(), preview.pitch());
         return;
      }

      if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
         return;
      }

      GirlSceneCameraState.activeFirstPersonPos(partialTick).ifPresent(this::setPosition);
   }
}