package com.nxrtweetg.sexmod.mixin.client;

import com.nxrtweetg.sexmod.client.GirlPreviewCameraController;
import com.nxrtweetg.sexmod.client.GirlSceneCameraState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Environment(EnvType.CLIENT)
@Mixin({Camera.class})
public abstract class CameraMixin {
   @Shadow
   protected abstract void setPosition(Vec3 pos);

   @Shadow
   protected abstract void setRotation(float yaw, float pitch);

   // Inject strictly before getViewRotationMatrix/prepareCullFrustum so world frustum culling uses
   // the overridden camera position computed after alignWithEntity().
   @Inject(
      method = {"update"},
      at = {@At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getViewRotationMatrix(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;", shift = Shift.BEFORE)}
   )
   private void sexmod$applyCustomCameras(DeltaTracker deltaTracker, CallbackInfo ci) {
      float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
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
