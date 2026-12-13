package com.nxrtweetg.sexmod.girls.ai.core;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.allie.AllieEntity;
import com.nxrtweetg.sexmod.girls.bee.BeeEntity;
import com.nxrtweetg.sexmod.girls.slime.SlimeGirlEntity;

/**
 * Defines which subsystems of the smart AI apply to a given companion entity.
 */
public record GirlAiCapabilities(
   boolean humanLook,
   boolean fullAutonomousAi,
   boolean flyingCompanion,
   boolean blockManipulation,
   boolean inventoryEnabled
) {
   public static final GirlAiCapabilities HUMANOID_COMPANION = new GirlAiCapabilities(true, true, false, true, true);
   public static final GirlAiCapabilities FLYING_COMPANION = new GirlAiCapabilities(true, false, true, false, true);
   public static final GirlAiCapabilities SLIME_COMPANION = new GirlAiCapabilities(true, true, false, true, true);
   public static final GirlAiCapabilities SUMMONED_GENIE = new GirlAiCapabilities(true, false, false, false, false);

   public static GirlAiCapabilities forEntity(GirlEntity girl) {
      if (girl instanceof AllieEntity) {
         return SUMMONED_GENIE;
      }
      if (girl instanceof BeeEntity) {
         return FLYING_COMPANION;
      }
      if (girl instanceof SlimeGirlEntity) {
         return SLIME_COMPANION;
      }
      return HUMANOID_COMPANION;
   }
}
