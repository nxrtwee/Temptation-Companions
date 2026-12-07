package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * Crafts essential missing tools (pickaxe, sword, axe) using nearby crafting tables or crafting one
 * from wood in her backpack.
 */
public final class CraftUtilityTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private BlockPos tablePos;
   private int repathCooldown;
   private int craftTicks;
   private boolean finished;

   public CraftUtilityTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "craft_utility";
   }

   @Override
   public int priority() {
      return 22;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.context.craftCooldownTicks() > 0 || this.inventory.freeSlots() <= 1) {
         return false;
      }
      if (this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 20.0 * 20.0) {
         return false;
      }
      boolean needsPick = !this.inventory.hasToolKind(ItemValuation.ToolKind.PICKAXE);
      boolean needsSword = !this.inventory.hasToolKind(ItemValuation.ToolKind.SWORD);
      if (!needsPick && !needsSword) {
         return false;
      }
      boolean hasMat = this.inventory.countItem(Items.IRON_INGOT) >= 3
         || this.inventory.countItem(Items.COBBLESTONE) >= 3
         || this.inventory.countItem(Items.COBBLED_DEEPSLATE) >= 3
         || this.inventory.countItem(Items.BLACKSTONE) >= 3;
      boolean hasWoodForSticks = this.inventory.countItem(Items.STICK) >= 2
         || this.inventory.countTag(ItemTags.PLANKS) >= 2
         || this.inventory.countTag(ItemTags.LOGS) >= 1;
      if (!hasMat || !hasWoodForSticks) {
         return false;
      }
      this.tablePos = WorldScanner.findNearestCraftingTable(level, this.girl.blockPosition(), 12);
      if (this.tablePos != null) {
         return true;
      }
      return this.inventory.countItem(Items.CRAFTING_TABLE) > 0
         || this.inventory.countTag(ItemTags.PLANKS) >= 6
         || this.inventory.countTag(ItemTags.LOGS) >= 2;
   }

   @Override
   public boolean canContinue() {
      return !this.finished && this.craftTicks < 160;
   }

   @Override
   public void start() {
      this.craftTicks = 0;
      this.repathCooldown = 0;
      this.finished = false;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         this.finished = true;
         return;
      }
      this.craftTicks++;

      if (this.tablePos == null) {
         BlockPos nearby = WorldScanner.findNearestCraftingTable(level, this.girl.blockPosition(), 12);
         if (nearby != null) {
            this.tablePos = nearby;
         } else if (CraftingPlanner.tryCraftCraftingTable(level, this.inventory)) {
            BlockPos placeSpot = WorldScanner.findSafeStationPlacePos(level, this.girl.blockPosition());
            if (placeSpot != null && this.routeExecutor.blockExecutor().placeSpecificBlock(
               level, this.girl, this.inventory, this.context, placeSpot, Items.CRAFTING_TABLE
            )) {
               this.tablePos = placeSpot;
            } else {
               this.finished = true;
               return;
            }
         } else {
            this.finished = true;
            return;
         }
      }

      double distSqr = this.girl.distanceToSqr(this.tablePos.getX() + 0.5, this.tablePos.getY() + 0.5, this.tablePos.getZ() + 0.5);
      if (distSqr > 9.0) {
         if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
            this.repathCooldown = 12;
            PathResult path = SmartPathfinder.findPath(
               level, this.girl.blockPosition(), this.tablePos, 4, this.inventory, this.context, level.getGameTime(), 1400, true
            );
            if (path.hasSteps()) {
               this.routeExecutor.setRoute(path);
            } else {
               this.finished = true;
            }
         }
         if (this.routeExecutor.hasActiveRoute()) {
            if (this.routeExecutor.tick(level, 1.0) == RouteExecutor.Status.STUCK_REPATH) {
               this.finished = true;
            }
         }
         return;
      }

      this.routeExecutor.clearRoute();
      ((GirlMoveControl)this.girl.getMoveControl()).stopMovement();
      this.context.setActiveWorldTarget(this.tablePos);
      this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      CraftingPlanner.tryCraftMissingBasicTools(level, this.inventory, true);
      this.inventory.autoEquipBestGear();
      this.finished = true;
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
      this.context.setCraftCooldownTicks(200);
      this.tablePos = null;
   }
}
