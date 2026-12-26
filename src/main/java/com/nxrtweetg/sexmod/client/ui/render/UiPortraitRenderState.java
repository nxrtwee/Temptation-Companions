package com.nxrtweetg.sexmod.client.ui.render;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.joml.Matrix3x2f;
import org.joml.Quaternionfc;
import org.joml.Vector3fc;

/**
 * Picture-in-picture state for rendering a live animated 3D companion portrait
 * clipped cleanly through the SDF circular mask (zero rectangular corner bleed).
 */
@Environment(EnvType.CLIENT)
public record UiPortraitRenderState(
   EntityRenderState renderState,
   Vector3fc translation,
   Quaternionfc rotation,
   Quaternionfc overrideCameraAngle,
   int x0,
   int y0,
   int x1,
   int y1,
   float scale,
   float cornerRadius,
   float vignetteStrength,
   ScreenRectangle scissorArea,
   ScreenRectangle bounds
) implements PictureInPictureRenderState {
   private static final Matrix3x2f IDENTITY_POSE = new Matrix3x2f();

   public static UiPortraitRenderState create(
      EntityRenderState renderState,
      Vector3fc translation,
      Quaternionfc rotation,
      Quaternionfc overrideCameraAngle,
      int x0,
      int y0,
      int x1,
      int y1,
      float scale,
      float cornerRadius,
      float vignetteStrength,
      ScreenRectangle scissorArea
   ) {
      ScreenRectangle rect = PictureInPictureRenderState.getBounds(x0, y0, x1, y1, scissorArea);
      return new UiPortraitRenderState(
         renderState, translation, rotation, overrideCameraAngle,
         x0, y0, x1, y1, scale, cornerRadius, vignetteStrength, scissorArea, rect
      );
   }

   @Override
   public Matrix3x2f pose() {
      return IDENTITY_POSE;
   }
}
