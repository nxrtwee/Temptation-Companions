package com.nxrtweetg.sexmod.girls.ai.combat;

import net.minecraft.world.entity.LivingEntity;

/**
 * Immutable tactical threat & danger evaluation snapshot produced by {@link ThreatAssessor}.
 */
public record ThreatAssessment(
   CombatPosture posture,
   LivingEntity primaryTarget,
   int nearbyHostilesCount,
   int closeHostilesCount,
   int rangedThreatsCount,
   boolean creeperDanger,
   boolean onDangerousSlope,
   double winProbability,
   double threatScore,
   boolean critAdvisable,
   String reason
) {
   public enum CombatPosture {
      NONE,
      ENGAGE_MELEE,
      ENGAGE_RANGED,
      TACTICAL_RETREAT,
      FORTIFY_COVER
   }

   public static final ThreatAssessment SAFE = new ThreatAssessment(
      CombatPosture.NONE,
      null,
      0,
      0,
      0,
      false,
      false,
      1.0,
      0.0,
      false,
      "no_threat"
   );

   public boolean hasThreat() {
      return this.posture != CombatPosture.NONE && this.primaryTarget != null;
   }
}
