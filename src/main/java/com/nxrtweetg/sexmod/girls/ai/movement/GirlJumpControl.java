package com.nxrtweetg.sexmod.girls.ai.movement;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.JumpControl;

/**
 * Explicit jump control allowing smart parkour, bunny-hop, and pillar timing.
 */
public final class GirlJumpControl extends JumpControl {
   public GirlJumpControl(Mob mob) {
      super(mob);
   }

   public boolean isJumpQueued() {
      return this.jump;
   }

   public void clearJump() {
      this.jump = false;
   }
}
