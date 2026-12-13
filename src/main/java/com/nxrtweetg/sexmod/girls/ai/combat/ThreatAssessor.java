package com.nxrtweetg.sexmod.girls.ai.combat;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import com.nxrtweetg.sexmod.girls.ai.navigation.WorldQueryCache;
import com.nxrtweetg.sexmod.girls.ai.visor.VisorSnapshot;
import com.nxrtweetg.sexmod.girls.inventory.GirlEquipmentSlot;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Evaluates combat danger, win probability, crowd pressure, ranged/skeleton hazards,
 * terrain slope knockback risk, and whether to engage (melee/ranged), retreat, or fortify.
 */
public final class ThreatAssessor {
   private static final double SCAN_RADIUS = 18.0;
   private static final double CLOSE_CROWD_RADIUS_SQ = 6.5 * 6.5;

   private ThreatAssessor() {
   }

   public static ThreatAssessment assess(
      ServerLevel level,
      GirlEntity girl,
      GirlInventoryManager inventory,
      GirlAiContext context,
      VisorSnapshot visor
   ) {
      long now = level.getGameTime();
      LivingEntity explicitTarget = girl.getTarget();
      if (explicitTarget != null
         && (!explicitTarget.isAlive()
            || explicitTarget instanceof GirlEntity
            || explicitTarget instanceof Player
            || context.isTargetBlacklisted(explicitTarget.getUUID(), now)
            || girl.distanceToSqr(explicitTarget) > 28.0 * 28.0)) {
         explicitTarget = null;
      }

      List<Monster> nearbyMonsters = level.getEntitiesOfClass(
         Monster.class,
         girl.getBoundingBox().inflate(SCAN_RADIUS, 6.0, SCAN_RADIUS),
         m -> m.isAlive() && !context.isTargetBlacklisted(m.getUUID(), now)
      );

      if (explicitTarget == null && nearbyMonsters.isEmpty()) {
         return ThreatAssessment.SAFE;
      }

      int nearbyCount = 0;
      int closeCount = 0;
      int rangedCount = 0;
      Monster nearestFusingCreeper = null;
      double nearestFusingDistSq = Double.MAX_VALUE;
      Monster nearestActiveThreat = null;
      double nearestThreatDistSq = Double.MAX_VALUE;
      Monster bestTacticalThreat = null;
      double bestTacticalScore = -Double.MAX_VALUE;
      double totalEnemyThreat = 0.0;

      double passiveNoticeRadius = context.hasActiveThreatMemory(now) ? 15.5 : 11.5;
      for (Monster mob : nearbyMonsters) {
         double dSq = girl.distanceToSqr(mob);
         boolean hasLos = girl.getSensing().hasLineOfSight(mob);
         boolean targetingUs = mob.getTarget() == girl;
         boolean nearUs = dSq <= passiveNoticeRadius * passiveNoticeRadius || targetingUs || mob == explicitTarget;

         boolean creeperSwelling = mob instanceof Creeper creeper
            && (creeper.getSwellDir() > 0 || creeper.isIgnited() || creeper.getSwelling(0.0F) > 0.05F);
         if (creeperSwelling && dSq <= 7.4 * 7.4 && dSq < nearestFusingDistSq) {
            nearestFusingDistSq = dSq;
            nearestFusingCreeper = mob;
         }

         // Only engage un-swelling creepers automatically when targeting us, explicit target, or close within 10m with LoS
         if (mob instanceof Creeper && !creeperSwelling && !targetingUs && mob != explicitTarget && (!hasLos || dSq > 10.0 * 10.0)) {
            continue;
         }

         if (nearUs && (hasLos || dSq <= 7.0 * 7.0)) {
            nearbyCount++;
            if (dSq <= CLOSE_CROWD_RADIUS_SQ) {
               closeCount++;
            }
            if (isRangedMob(mob) && hasLos && dSq <= 18.0 * 18.0) {
               rangedCount++;
            }
            double mobWeight = estimateMobThreat(mob, dSq);
            totalEnemyThreat += mobWeight;
            if (dSq < nearestThreatDistSq) {
               nearestThreatDistSq = dSq;
               nearestActiveThreat = mob;
            }
            double score = -Math.sqrt(dSq)
               + (mob == explicitTarget ? 1.8 : 0.0)
               + (targetingUs ? 1.2 : 0.0)
               - (creeperSwelling ? 5.0 : 0.0);
            if (score > bestTacticalScore) {
               bestTacticalScore = score;
               bestTacticalThreat = mob;
            }
         }
      }

      boolean creeperDanger = nearestFusingCreeper != null;
      LivingEntity primary = explicitTarget;
      if (bestTacticalThreat != null) {
         if (primary == null) {
            primary = bestTacticalThreat;
         } else if (bestTacticalThreat != primary) {
            double primaryDistSq = girl.distanceToSqr(primary);
            double bestDistSq = girl.distanceToSqr(bestTacticalThreat);
            boolean primarySwellingCreeper = primary instanceof Creeper c && (c.getSwellDir() > 0 || c.isIgnited());
            if ((primarySwellingCreeper && !(bestTacticalThreat instanceof Creeper c2 && c2.getSwellDir() > 0))
               || bestDistSq + 6.0 < primaryDistSq
               || bestDistSq <= 3.6 * 3.6 && primaryDistSq > 5.0 * 5.0) {
               primary = bestTacticalThreat;
            }
         }
      } else if (primary == null) {
         primary = nearestActiveThreat;
      }
      if (primary == null && nearestFusingCreeper != null) {
         primary = nearestFusingCreeper;
      }
      if (primary == null) {
         return ThreatAssessment.SAFE;
      }

      if ((nearestActiveThreat != null && (nearestActiveThreat.getTarget() == girl || nearestThreatDistSq <= 9.5 * 9.5))
         || rangedCount > 0
         || creeperDanger) {
         context.markActivelyChased(now + 30L);
      }

      // If we have an explicit target not in Monster list (e.g., hurtBy or masterHurtTarget), include its weight
      if (explicitTarget != null && !(explicitTarget instanceof Monster)) {
         nearbyCount = Math.max(1, nearbyCount);
         double dSq = girl.distanceToSqr(explicitTarget);
         if (dSq <= CLOSE_CROWD_RADIUS_SQ) {
            closeCount = Math.max(1, closeCount);
         }
         totalEnemyThreat = Math.max(totalEnemyThreat, estimateMobThreat(explicitTarget, dSq));
      }

      // If no explicit target is set, only proactively engage/react when a mob is genuinely threatening
      // (already attacking us, very close, ranged shooting, or creeper danger)
      if (explicitTarget == null && !creeperDanger) {
         boolean activelyHostileToUs = (nearestActiveThreat != null && nearestActiveThreat.getTarget() == girl)
            || nearestThreatDistSq <= 8.5 * 8.5
            || rangedCount > 0;
         if (!activelyHostileToUs) {
            return ThreatAssessment.SAFE;
         }
      }

      // Self power & survivability
      float health = girl.getHealth();
      float maxHealth = Math.max(1.0F, girl.getMaxHealth());
      float healthRatio = health / maxHealth;
      double armor = girl.getArmorValue();
      boolean hasShield = girl.getOffhandItem().is(Items.SHIELD) || girl.getMainHandItem().is(Items.SHIELD);
      boolean hasTotem = girl.getOffhandItem().is(Items.TOTEM_OF_UNDYING) || girl.getMainHandItem().is(Items.TOTEM_OF_UNDYING);
      double normalHit = estimateGirlMeleeHit(girl);
      boolean hasBow = hasBowEquipped(girl);
      boolean hasSafeFood = inventory.hasSafeFood();
      int cheapBlocks = inventory.countCheapBuildingBlocks();

      double selfPower = health * 1.15
         + armor * 0.85
         + normalHit * 2.1
         + (hasShield ? 4.5 : 0.0)
         + (hasTotem ? 8.0 : 0.0)
         + (hasBow ? 2.5 : 0.0);

      double targetDistSq = girl.distanceToSqr(primary);
      double primaryHp = primary.getHealth();
      boolean finishingBlow = primaryHp <= normalHit * 1.35 && health > 4.0F && closeCount <= 1 && !creeperDanger;

      WorldQueryCache world = new WorldQueryCache(level);
      BlockPos feet = girl.blockPosition();
      boolean onDangerousSlope = isDangerousSlope(world, feet, visor);

      // Win probability estimate (0..1)
      double ratio = selfPower / Math.max(1.0, selfPower + totalEnemyThreat * 1.6);
      if (nearbyCount >= 3) {
         ratio *= Math.max(0.35, 1.0 - (nearbyCount - 2) * 0.22);
      }
      if (healthRatio < 0.40F) {
         ratio *= 0.72;
      }
      if (onDangerousSlope && closeCount > 0) {
         ratio *= 0.85;
      }
      double winProb = Math.clamp(ratio, 0.05, 0.98);

      // Decide tactical posture (creepers are smart-kited inside ENGAGE_MELEE unless critically low HP / unarmored crowd)
      boolean criticallyLowHp = healthRatio <= 0.34F || health <= 5.0F;
      boolean lowHpVsHealthyTarget = healthRatio <= 0.42F && primaryHp > normalHit * 1.5;
      boolean wellArmedHealthy = armor >= 6.0 && normalHit >= 6.0 && healthRatio >= 0.60F;
      boolean outnumbered = (nearbyCount >= 5 && !hasTotem && healthRatio < 0.72F)
         || (nearbyCount >= 3 && !wellArmedHealthy && winProb < 0.44)
         || (closeCount >= 2 && healthRatio < 0.52F && !hasShield);

      if (!finishingBlow && (criticallyLowHp || lowHpVsHealthyTarget || outnumbered)) {
         boolean rangedThreatActive = rangedCount > 0
            || (isRangedMob(primary) && girl.distanceToSqr(primary) <= 18.0 * 18.0);
         boolean pinnedByArchersOrClose = rangedThreatActive || closeCount >= 1;
         boolean canFortify = (cheapBlocks >= 4 || (cheapBlocks >= 1 && canDigFoxholeHere(world, feet)))
            && pinnedByArchersOrClose
            && (hasSafeFood || rangedThreatActive || closeCount >= 2);
         if (criticallyLowHp && canFortify) {
            return new ThreatAssessment(
               ThreatAssessment.CombatPosture.FORTIFY_COVER,
               primary,
               nearbyCount,
               closeCount,
               rangedCount,
               creeperDanger,
               onDangerousSlope,
               winProb,
               totalEnemyThreat,
               false,
               rangedThreatActive ? "fortify_vs_archers" : "fortify_low_hp"
            );
         }
         return new ThreatAssessment(
            ThreatAssessment.CombatPosture.TACTICAL_RETREAT,
            primary,
            nearbyCount,
            closeCount,
            rangedCount,
            creeperDanger,
            onDangerousSlope,
            winProb,
            totalEnemyThreat,
            false,
            outnumbered ? "retreat_outnumbered" : "retreat_low_hp"
         );
      }

      boolean targetHasLos = girl.getSensing().hasLineOfSight(primary);
      boolean preferRanged = hasBow
         && targetHasLos
         && !creeperDanger
         && targetDistSq >= 5.5 * 5.5
         && targetDistSq <= 21.0 * 21.0
         && (targetDistSq >= 7.0 * 7.0 || onDangerousSlope || nearbyCount >= 2 || Math.abs(primary.getY() - girl.getY()) >= 2.0);

      if (preferRanged) {
         return new ThreatAssessment(
            ThreatAssessment.CombatPosture.ENGAGE_RANGED,
            primary,
            nearbyCount,
            closeCount,
            rangedCount,
            creeperDanger,
            onDangerousSlope,
            winProb,
            totalEnemyThreat,
            false,
            "ranged_advantage"
         );
      }

      boolean critAdvisable = !creeperDanger
         && isCritAdvisable(level, world, girl, primary, normalHit, closeCount, onDangerousSlope);

      return new ThreatAssessment(
         ThreatAssessment.CombatPosture.ENGAGE_MELEE,
         primary,
         nearbyCount,
         closeCount,
         rangedCount,
         creeperDanger,
         onDangerousSlope,
         winProb,
         totalEnemyThreat,
         critAdvisable,
         creeperDanger ? "engage_creeper_kite" : (critAdvisable ? "engage_melee_crit" : "engage_melee_clean")
      );
   }

   /**
    * Gates {@link net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal} so companions
    * do not blindly aggro into crowds or lethal cliffs while injured.
    */
   public static boolean isSafeToAcquireTarget(GirlEntity girl, LivingEntity candidate) {
      if (!(girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (girl.aiBrain().context().isTargetBlacklisted(candidate.getUUID(), level.getGameTime())) {
         return false;
      }
      if (girl.getHealth() / Math.max(1.0F, girl.getMaxHealth()) < 0.45F) {
         return false;
      }
      List<Monster> nearby = level.getEntitiesOfClass(
         Monster.class,
         candidate.getBoundingBox().inflate(7.0, 4.0, 7.0),
         LivingEntity::isAlive
      );
      if (nearby.size() >= 3 && girl.getArmorValue() < 8) {
         return false;
      }
      return true;
   }

   public static boolean isRangedMob(LivingEntity entity) {
      return entity instanceof AbstractSkeleton
         || entity instanceof Pillager
         || entity instanceof Blaze
         || entity instanceof Witch;
   }

   public static double estimateGirlMeleeHit(GirlEntity girl) {
      double base = girl.getAttributeValue(Attributes.ATTACK_DAMAGE);
      ItemStack weapon = girl.getMainHandItem();
      double weaponBonus = ItemValuation.scoreMeleeWeapon(weapon);
      return Math.max(1.5, base + (weaponBonus > 0.0 ? Math.min(8.0, weaponBonus * 0.75) : 0.0));
   }

   public static boolean hasBowEquipped(GirlEntity girl) {
      ItemStack bow = girl.equipmentContainer().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      return bow.is(Items.BOW) || bow.is(Items.CROSSBOW);
   }

   public static boolean isCritAdvisable(
      ServerLevel level,
      WorldQueryCache world,
      GirlEntity girl,
      LivingEntity target,
      double normalHit,
      int closeCount,
      boolean onDangerousSlope
   ) {
      if (!girl.onGround() || girl.isInWater() || girl.isInLava() || girl.onClimbable()) {
         return false;
      }
      if (onDangerousSlope || target instanceof Creeper) {
         return false;
      }
      BlockPos feet = girl.blockPosition();
      // Never jump under a 2-high ceiling (prevents head bonk & movement jitter)
      if (!world.isPassable(feet.above(2))) {
         return false;
      }
      // Don't waste airtime on a 1-hit finisher
      if (target.getHealth() <= normalHit * 1.15) {
         return false;
      }
      // Avoid jumping inside a close mob pack where multiple mobs juggle us mid-air
      if (closeCount >= 2 && girl.getHealth() < girl.getMaxHealth() * 0.70F) {
         return false;
      }
      double distSq = girl.distanceToSqr(target);
      if (distSq > 3.6 * 3.6) {
         return false;
      }
      // If very close and low health while mob isn't stunned, prefer quick strike + spacing over jumping
      if (distSq < 2.0 * 2.0 && target.hurtTime == 0 && girl.getHealth() < 7.5F) {
         return false;
      }
      return true;
   }

   private static double estimateMobThreat(LivingEntity mob, double distSq) {
      double hpFactor = Math.max(4.0, mob.getHealth()) * 0.45;
      double armorFactor = mob.getArmorValue() * 0.6;
      double rangedBonus = isRangedMob(mob) ? 4.5 : 0.0;
      double weaponBonus = mob.getMainHandItem().isEmpty() ? 0.0 : 3.0;
      double distWeight = distSq <= 64.0 ? 1.0 : 0.65;
      return (hpFactor + armorFactor + rangedBonus + weaponBonus) * distWeight;
   }

   private static boolean isDangerousSlope(WorldQueryCache world, BlockPos feet, VisorSnapshot visor) {
      if (visor != null && visor.cliffEdge()) {
         return true;
      }
      int steepDropDirs = 0;
      for (Direction dir : Direction.Plane.HORIZONTAL) {
         BlockPos edge = feet.relative(dir);
         if (world.isLoaded(edge) && world.isPassable(edge) && world.isPassable(edge.above())) {
            boolean hasFloor = false;
            for (int d = 1; d <= 2; d++) {
               if (world.isSolidSupport(edge.below(d))) {
                  hasFloor = true;
                  break;
               }
            }
            if (!hasFloor) {
               steepDropDirs++;
            }
         }
      }
      return steepDropDirs >= 1;
   }

   private static boolean canDigFoxholeHere(WorldQueryCache world, BlockPos feet) {
      return world.canBreakSafely(feet.below())
         && world.canBreakSafely(feet.below(2))
         && world.isSolidSupport(feet.below(3));
   }
}
