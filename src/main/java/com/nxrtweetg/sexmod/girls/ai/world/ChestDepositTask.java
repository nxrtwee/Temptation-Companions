package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.BlockValuePolicy;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import com.nxrtweetg.sexmod.girls.ai.movement.GirlMoveControl;
import com.nxrtweetg.sexmod.girls.ai.movement.RouteExecutor;
import com.nxrtweetg.sexmod.girls.ai.navigation.PathResult;
import com.nxrtweetg.sexmod.girls.ai.navigation.SmartPathfinder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Walks to nearby chests/barrels to deposit unneeded valuables, excess materials, and clutter
 * while keeping essential tools, cooked food, and a 1-stack reserve of cheap building blocks.
 */
public final class ChestDepositTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;
   private final RouteExecutor routeExecutor;

   private BlockPos chestPos;
   private int repathCooldown;
   private int openTicks;
   private boolean chestOpened;
   private boolean done;

   public ChestDepositTask(
      GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context, RouteExecutor routeExecutor
   ) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
      this.routeExecutor = routeExecutor;
   }

   @Override
   public String id() {
      return "chest_deposit";
   }

   @Override
   public int priority() {
      return 25;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.context.chestCooldownTicks() > 0 || this.inventory.freeSlots() > 5) {
         return false;
      }
      if (this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 22.0 * 22.0) {
         return false;
      }
      BlockEntity be = WorldScanner.findNearestStorageContainer(level, this.girl.blockPosition(), 20, this.context);
      if (be == null) {
         return false;
      }
      this.chestPos = be.getBlockPos();
      return true;
   }

   @Override
   public boolean canContinue() {
      if (this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 26.0 * 26.0) {
         return false;
      }
      return !this.done && this.chestPos != null && this.openTicks < 35;
   }

   @Override
   public void start() {
      this.repathCooldown = 0;
      this.openTicks = 0;
      this.chestOpened = false;
      this.done = false;
      this.routeExecutor.clearRoute();
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level) || this.chestPos == null) {
         this.done = true;
         return;
      }

      BlockEntity be = level.getBlockEntity(this.chestPos);
      if (!(be instanceof Container container) || (!(be instanceof ChestBlockEntity) && !(be instanceof BarrelBlockEntity))) {
         this.done = true;
         return;
      }

      double distSqr = this.girl.distanceToSqr(this.chestPos.getX() + 0.5, this.chestPos.getY() + 0.5, this.chestPos.getZ() + 0.5);
      if (distSqr > 9.0) {
         if (!this.routeExecutor.hasActiveRoute() && --this.repathCooldown <= 0) {
            this.repathCooldown = 12;
            PathResult path = SmartPathfinder.findPath(
               level, this.girl.blockPosition(), this.chestPos, 4, this.inventory, this.context, level.getGameTime(), 1600, true
            );
            if (path.hasSteps()) {
               this.routeExecutor.setRoute(path);
            } else {
               this.context.blacklistBlock(this.chestPos, level.getGameTime(), 240);
               this.done = true;
            }
         }
         if (this.routeExecutor.hasActiveRoute()) {
            RouteExecutor.Status status = this.routeExecutor.tick(level, 1.0);
            if (status == RouteExecutor.Status.STUCK_REPATH) {
               this.context.blacklistBlock(this.chestPos, level.getGameTime(), 200);
               this.done = true;
            }
         }
         return;
      }

      this.routeExecutor.clearRoute();
      ((GirlMoveControl)this.girl.getMoveControl()).stopMovement();
      this.context.setActiveWorldTarget(this.chestPos);

      if (!this.chestOpened) {
         container.startOpen(this.girl);
         this.chestOpened = true;
         this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      }

      this.openTicks++;
      if (this.openTicks == 8) {
         this.depositExcessItems(container);
      } else if (this.openTicks >= 16) {
         this.done = true;
      }
   }

   private void depositExcessItems(Container chest) {
      int cheapBlocksKept = 0;
      int safeFoodKept = 0;
      boolean keptPick = false;
      boolean keptAxe = false;
      boolean keptShovel = false;

      for (int i = 0; i < GirlInventoryManager.BACKPACK_SIZE; i++) {
         ItemStack stack = this.inventory.backpack().getItem(i);
         if (stack.isEmpty()) {
            continue;
         }

         if (stack.is(Items.ARROW) && !this.girl.getOffhandItem().isEmpty()) {
            continue;
         }

         ItemValuation.ToolKind toolKind = ItemValuation.toolKind(stack);
         if (toolKind == ItemValuation.ToolKind.PICKAXE && !keptPick) {
            keptPick = true;
            continue;
         }
         if (toolKind == ItemValuation.ToolKind.AXE && !keptAxe) {
            keptAxe = true;
            continue;
         }
         if (toolKind == ItemValuation.ToolKind.SHOVEL && !keptShovel) {
            keptShovel = true;
            continue;
         }

         if (ItemValuation.classifyFood(stack) == ItemValuation.FoodSafety.SAFE_READY && safeFoodKept < 16) {
            safeFoodKept += stack.getCount();
            continue;
         }

         if (BlockValuePolicy.isCheapBuildingBlockItem(stack) && cheapBlocksKept < 64) {
            cheapBlocksKept += stack.getCount();
            continue;
         }

         if (this.inventory.hasRawFood() && ItemValuation.isFuel(stack)) {
            continue;
         }

         ItemStack leftover = insertIntoChest(chest, stack.copy());
         this.inventory.backpack().setItem(i, leftover);
      }

      this.inventory.backpack().setChanged();
      chest.setChanged();
   }

   private static ItemStack insertIntoChest(Container chest, ItemStack incoming) {
      ItemStack rem = incoming;
      for (int slot = 0; slot < chest.getContainerSize() && !rem.isEmpty(); slot++) {
         ItemStack cur = chest.getItem(slot);
         if (!cur.isEmpty() && ItemStack.isSameItemSameComponents(cur, rem)) {
            int space = Math.min(cur.getMaxStackSize(), chest.getMaxStackSize()) - cur.getCount();
            if (space > 0) {
               int move = Math.min(space, rem.getCount());
               cur.grow(move);
               rem.shrink(move);
            }
         }
      }
      for (int slot = 0; slot < chest.getContainerSize() && !rem.isEmpty(); slot++) {
         if (chest.getItem(slot).isEmpty()) {
            chest.setItem(slot, rem.split(Math.min(rem.getMaxStackSize(), rem.getCount())));
         }
      }
      return rem;
   }

   @Override
   public void stop() {
      if (this.chestOpened && this.chestPos != null && this.girl.level() instanceof ServerLevel level) {
         if (level.getBlockEntity(this.chestPos) instanceof Container container) {
            container.stopOpen(this.girl);
         }
      }
      this.chestOpened = false;
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
      this.context.setChestCooldownTicks(200);
      this.chestPos = null;
   }
}
