package com.nxrtweetg.sexmod.girls.ai.core;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * Goal-selector bridge for {@link GirlAiBrain} so combat and go-home goals seamlessly
 * take priority over autonomous navigation via {@link Goal.Flag#MOVE}.
 */
public class GirlAiBrainGoal extends Goal {
   private final GirlEntity girl;

   public GirlAiBrainGoal(GirlEntity girl) {
      this.girl = girl;
      this.setFlags(EnumSet.of(Goal.Flag.MOVE));
   }

   @Override
   public boolean canUse() {
      return !this.girl.hasActiveScene()
         && !this.girl.isDowned()
         && !this.girl.isInteractingWithMenu()
         && !this.girl.coreState().isGoingHome()
         && this.girl.aiBrain().capabilities().fullAutonomousAi();
   }

   @Override
   public boolean canContinueToUse() {
      return this.canUse();
   }

   @Override
   public boolean requiresUpdateEveryTick() {
      return true;
   }

   @Override
   public void tick() {
      this.girl.aiBrain().tickMovementTasks();
   }

   @Override
   public void stop() {
      this.girl.aiBrain().stopActiveTask();
   }
}
