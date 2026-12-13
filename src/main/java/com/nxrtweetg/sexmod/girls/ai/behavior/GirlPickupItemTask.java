package com.nxrtweetg.sexmod.girls.ai.behavior;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Notices blocks and items dropped nearby (especially those thrown by a player),
 * looks at them, walks over, waits briefly for pickup delay if needed, and equips upgrades.
 */
public final class GirlPickupItemTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private ItemEntity targetItem;
   private int repathCooldown;
   private int taskTicks;

   public GirlPickupItemTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "pickup_item";
   }

   @Override
   public int priority() {
      return 45;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (!this.inventory.hasEmptyOrNearlyEmptySpace() || this.girl.tickCount % 4 != 0) {
         return false;
      }
      Player master = this.girl.master();
      List<ItemEntity> items = level.getEntitiesOfClass(
         ItemEntity.class,
         this.girl.getBoundingBox().inflate(14.0, 5.0, 14.0),
         item -> item.isAlive()
            && !item.isInLava()
            && !(item.hasPickUpDelay() && item.getOwner() == null && item.getAge() < 10)
            && ItemValuation.classifyFood(item.getItem()) != ItemValuation.FoodSafety.UNSAFE_POISONOUS
            && (master == null || item.distanceToSqr(master) <= 28.0 * 28.0)
      );
      if (items.isEmpty()) {
         return false;
      }
      // Prioritize items thrown by a player first, then nearest
      items.sort(Comparator.<ItemEntity, Boolean>comparing(i -> !(i.getOwner() instanceof Player))
         .thenComparingDouble(this.girl::distanceToSqr));
      this.targetItem = items.get(0);
      return true;
   }

   @Override
   public boolean canContinue() {
      return this.targetItem != null
         && this.targetItem.isAlive()
         && !this.targetItem.isInLava()
         && this.taskTicks < 140
         && this.inventory.freeSlots() > 0;
   }

   @Override
   public void start() {
      this.taskTicks = 0;
      this.repathCooldown = 0;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level) || this.targetItem == null) {
         return;
      }
      this.taskTicks++;
      this.context.setActivePathLookTarget(this.targetItem.position().add(0.0, 0.25, 0.0));

      double distSqr = this.girl.distanceToSqr(this.targetItem);
      if (distSqr <= 4.0) {
         this.routeExecutor.clearRoute();
         if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
            move.stopMovement();
         }
         this.inventory.pickupNearbyDrops(level);
         if (!this.targetItem.isAlive()) {
            this.targetItem = null;
         }
         return;
      }

      if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
         this.repathCooldown = 10;
         PathResult path = SmartPathfinder.findPath(
            level,
            this.girl.blockPosition(),
            this.targetItem.blockPosition(),
            2,
            this.inventory,
            this.context,
            level.getGameTime(),
            1200,
            false
         );
         if (path.hasSteps()) {
            this.routeExecutor.setRoute(path);
         } else {
            this.targetItem = null;
            return;
         }
      }

      if (this.routeExecutor.hasActiveRoute()) {
         RouteExecutor.Status status = this.routeExecutor.tick(level, 1.05, false);
         if (status == RouteExecutor.Status.ARRIVED || status == RouteExecutor.Status.STUCK_REPATH) {
            this.inventory.pickupNearbyDrops(level);
            if (status == RouteExecutor.Status.STUCK_REPATH || !this.targetItem.isAlive()) {
               this.targetItem = null;
            }
         }
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.context.setActivePathLookTarget(null);
      this.targetItem = null;
   }
}
