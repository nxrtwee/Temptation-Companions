package com.nxrtweetg.sexmod.girls.anim;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationController.AnimationStateHandler;

/**
 * Shared animation controller seam for GeckoLib 4.8.5 with pose-preserving beat rewind and
 * transition latching so frame-2 transitionLength updates do not cut off beat blends.
 */
public class GirlAnimationController<T extends GeoAnimatable> extends AnimationController<T> {
   private String beatTransitionAnim;

   public GirlAnimationController(T animatable, String name, int transitionTicks, AnimationStateHandler<T> handler) {
      super(animatable, name, transitionTicks, handler);
   }

   public boolean hasTransitionSource() {
      return this.currentAnimation != null || this.currentRawAnimation != null;
   }

   public void rewindPreservingPose() {
      this.shouldResetTick = true;
      this.currentRawAnimation = null;
      this.needsAnimationReload = true;
   }

   public void latchBeatTransition(String animationName) {
      this.beatTransitionAnim = animationName;
   }

   public boolean isBeatTransitionActive(String animationName) {
      if (this.beatTransitionAnim != null
         && this.animationState == State.TRANSITIONING
         && this.beatTransitionAnim.equals(animationName)) {
         return true;
      }
      this.beatTransitionAnim = null;
      return false;
   }

   public int getTransitionTicks() {
      return (int)this.transitionLength;
   }

   public void setTransitionTicks(int ticks) {
      this.transitionLength(ticks);
   }
}
