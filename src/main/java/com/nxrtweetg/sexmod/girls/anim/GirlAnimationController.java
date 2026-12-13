package com.nxrtweetg.sexmod.girls.anim;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.processing.AnimationController;

/**
 * On GeckoLib 5.2 the transition source is the saved bone-snapshot of the pose that is on screen -
 * the GeckoLib 3 behaviour the original was written against - so the blend fix the 5.4+ builds carry
 * (handing the held pose back as the transition source) has nothing to do here and the controller is
 * only kept as the shared construction seam.
 */
public class GirlAnimationController<T extends GeoAnimatable> extends AnimationController<T> {
   private String beatTransitionAnim;

   public GirlAnimationController(String name, int transitionTicks, AnimationStateHandler<T> handler) {
      super(name, transitionTicks, handler);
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
