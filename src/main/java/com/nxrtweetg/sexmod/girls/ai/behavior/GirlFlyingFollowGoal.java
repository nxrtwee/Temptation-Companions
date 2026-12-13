package com.nxrtweetg.sexmod.girls.ai.behavior;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/**
 * Flying follow goal for aerial companions (Bee) with 30-block roam freedom and zero teleporting
 * or artificial speed boosts.
 */
public final class GirlFlyingFollowGoal extends Goal {
   private static final double CATCHUP_DISTANCE = 20.0;
   private static final double STOP_DISTANCE = 8.0;
   private static final int REPATH_INTERVAL = 12;

   private final GirlEntity girl;
   private Player master;
   private int repathCooldown;

   public GirlFlyingFollowGoal(GirlEntity girl) {
      this.girl = girl;
      this.setFlags(EnumSet.of(Goal.Flag.MOVE));
   }

   @Override
   public boolean canUse() {
      if (this.girl.hasActiveInteraction() || this.girl.isInteractingWithMenu() || !this.girl.coreState().hasMaster() || this.girl.coreState().isGoingHome() || this.girl.isStayingAtHome()) {
         return false;
      }
      Player player = this.girl.master();
      if (player == null || player.isSpectator()) {
         return false;
      }
      if (this.girl.distanceToSqr(player) <= CATCHUP_DISTANCE * CATCHUP_DISTANCE) {
         return false;
      }
      this.master = player;
      return true;
   }

   @Override
   public boolean canContinueToUse() {
      return this.master != null
         && this.master.isAlive()
         && !this.girl.hasActiveInteraction()
         && !this.girl.isInteractingWithMenu()
         && this.girl.coreState().hasMaster()
         && !this.girl.coreState().isGoingHome()
         && !this.girl.isStayingAtHome()
         && this.girl.distanceToSqr(this.master) > STOP_DISTANCE * STOP_DISTANCE;
   }

   @Override
   public void stop() {
      this.master = null;
      this.girl.getNavigation().stop();
   }

   @Override
   public void tick() {
      if (this.master == null) {
         return;
      }
      if (--this.repathCooldown > 0) {
         return;
      }
      this.repathCooldown = REPATH_INTERVAL;
      this.girl.getNavigation().moveTo(this.master, 1.15);
   }
}
