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
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * Handles crafting/placing a furnace if needed, loading raw cookable food + fuel,
 * waiting briefly for cooking, and collecting the cooked food into the backpack.
 */
public final class FurnaceCookingTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private BlockPos furnacePos;
   private int repathCooldown;
   private int taskTicks;
   private boolean finishedCycle;

   public FurnaceCookingTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "furnace_cooking";
   }

   @Override
   public int priority() {
      return 30;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 22.0 * 22.0) {
         return false;
      }

      // Check remembered furnace first (e.g. cooked items waiting inside)
      if (this.context.activeFurnacePos() != null) {
         if (level.getBlockEntity(this.context.activeFurnacePos()) instanceof AbstractFurnaceBlockEntity furnace) {
            if (!furnace.getItem(2).isEmpty() || !furnace.getItem(0).isEmpty()) {
               this.furnacePos = this.context.activeFurnacePos();
               return true;
            }
         }
         this.context.setActiveFurnacePos(null);
      }

      if (!this.inventory.hasRawFood()) {
         return false;
      }

      boolean hasFuelOrLogs = this.inventory.hasFuel() || this.inventory.countTag(net.minecraft.tags.ItemTags.LOGS) > 0;
      if (!hasFuelOrLogs) {
         return false;
      }

      AbstractFurnaceBlockEntity nearby = WorldScanner.findNearestFurnace(level, this.girl.blockPosition(), 20, this.context);
      if (nearby != null) {
         this.furnacePos = nearby.getBlockPos();
         return true;
      }

      return this.inventory.hasFurnaceItem()
         || this.inventory.countItem(Items.COBBLESTONE) >= 8
         || this.inventory.countItem(Items.COBBLED_DEEPSLATE) >= 8
         || this.inventory.countItem(Items.BLACKSTONE) >= 8;
   }

   @Override
   public boolean canContinue() {
      if (!(this.girl.level() instanceof ServerLevel)) {
         return false;
      }
      if (this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 26.0 * 26.0) {
         return false;
      }
      return !this.finishedCycle && this.taskTicks < 320;
   }

   @Override
   public void start() {
      this.taskTicks = 0;
      this.repathCooldown = 0;
      this.finishedCycle = false;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return;
      }
      this.taskTicks++;

      // Craft & place furnace if none exists nearby
      if (this.furnacePos == null || !(level.getBlockEntity(this.furnacePos) instanceof AbstractFurnaceBlockEntity)) {
         AbstractFurnaceBlockEntity found = WorldScanner.findNearestFurnace(level, this.girl.blockPosition(), 20, this.context);
         if (found != null) {
            this.furnacePos = found.getBlockPos();
         } else {
            if (!this.inventory.hasFurnaceItem() && !CraftingPlanner.tryCraftFurnace(level, this.inventory)) {
               this.finishedCycle = true;
               return;
            }
            BlockPos placeSpot = WorldScanner.findSafeStationPlacePos(level, this.girl.blockPosition());
            if (placeSpot == null || !this.routeExecutor.blockExecutor().placeSpecificBlock(
               level, this.girl, this.inventory, this.context, placeSpot, Items.FURNACE
            )) {
               this.finishedCycle = true;
               return;
            }
            this.furnacePos = placeSpot;
         }
      }

      if (!(level.getBlockEntity(this.furnacePos) instanceof AbstractFurnaceBlockEntity furnace)) {
         this.finishedCycle = true;
         return;
      }

      double distSqr = this.girl.distanceToSqr(this.furnacePos.getX() + 0.5, this.furnacePos.getY() + 0.5, this.furnacePos.getZ() + 0.5);
      if (distSqr > 9.0) {
         if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
            this.repathCooldown = 12;
            PathResult path = SmartPathfinder.findPath(
               level, this.girl.blockPosition(), this.furnacePos, 4, this.inventory, this.context, level.getGameTime(), 1800, true
            );
            if (path.hasSteps()) {
               this.routeExecutor.setRoute(path);
            } else {
               this.context.blacklistBlock(this.furnacePos, level.getGameTime(), 240);
               this.finishedCycle = true;
               return;
            }
         }
         if (this.routeExecutor.hasActiveRoute()) {
            RouteExecutor.Status status = this.routeExecutor.tick(level, 1.0);
            if (status == RouteExecutor.Status.STUCK_REPATH) {
               this.context.blacklistBlock(this.furnacePos, level.getGameTime(), 200);
               this.finishedCycle = true;
            }
         }
         return;
      }

      this.routeExecutor.clearRoute();
      ((GirlMoveControl)this.girl.getMoveControl()).stopMovement();
      this.context.setActiveWorldTarget(this.furnacePos);
      this.context.setActiveFurnacePos(this.furnacePos);

      // 1. Collect any finished cooked output
      ItemStack result = furnace.getItem(2);
      if (!result.isEmpty()) {
         ItemStack leftover = this.inventory.insertItem(result.copy());
         furnace.setItem(2, leftover);
         furnace.setChanged();
         this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
         level.playSound(null, this.furnacePos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.0F);
      }

      // 2. Load raw food into input slot (0) if compatible
      int rawSlot = this.inventory.findRawCookableFoodSlot();
      if (rawSlot >= 0) {
         ItemStack rawStack = this.inventory.backpack().getItem(rawSlot);
         Optional<RecipeHolder<SmeltingRecipe>> recipe = level.recipeAccess()
            .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(rawStack.copyWithCount(1)), level);
         if (recipe.isPresent()) {
            ItemStack inSlot = furnace.getItem(0);
            if (inSlot.isEmpty() || (ItemStack.isSameItemSameComponents(inSlot, rawStack) && inSlot.getCount() < inSlot.getMaxStackSize())) {
               int space = inSlot.isEmpty() ? rawStack.getMaxStackSize() : inSlot.getMaxStackSize() - inSlot.getCount();
               int move = Math.min(space, rawStack.getCount());
               if (move > 0) {
                  ItemStack moved = rawStack.split(move);
                  if (inSlot.isEmpty()) {
                     furnace.setItem(0, moved);
                  } else {
                     inSlot.grow(move);
                  }
                  if (rawStack.isEmpty()) {
                     this.inventory.backpack().setItem(rawSlot, ItemStack.EMPTY);
                  }
                  this.inventory.backpack().setChanged();
                  furnace.setChanged();
                  this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
               }
            }
         }
      }

      // 3. Load fuel into fuel slot (1) if input is present and fuel slot is empty
      if (!furnace.getItem(0).isEmpty() && furnace.getItem(1).isEmpty()) {
         if (!this.inventory.hasFuel()) {
            CraftingPlanner.ensurePlanks(level, this.inventory, 2);
         }
         int fuelSlot = this.inventory.findBestFuelSlot();
         if (fuelSlot >= 0) {
            ItemStack fuelStack = this.inventory.backpack().getItem(fuelSlot);
            int toLoad = Math.min(4, fuelStack.getCount());
            ItemStack moved = fuelStack.split(toLoad);
            if (fuelStack.isEmpty()) {
               this.inventory.backpack().setItem(fuelSlot, ItemStack.EMPTY);
            }
            this.inventory.backpack().setChanged();
            furnace.setItem(1, moved);
            furnace.setChanged();
            this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
         }
      }

      // If nothing is in input and nothing in output, we are done
      if (furnace.getItem(0).isEmpty() && furnace.getItem(2).isEmpty()) {
         this.context.setActiveFurnacePos(null);
         this.finishedCycle = true;
      } else if (this.context.isHungry() && !this.inventory.hasSafeFood()) {
         // Wait near furnace so she can grab the cooked meal as soon as it finishes
         if (this.taskTicks > 240) {
            this.finishedCycle = true;
         }
      } else if (this.taskTicks > 40) {
         // Loaded furnace cleanly; she can come back for the cooked batch shortly
         this.finishedCycle = true;
      }
   }

   @Override
   public void stop() {
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
      this.furnacePos = null;
   }
}
