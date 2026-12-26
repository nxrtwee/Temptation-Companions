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
import com.nxrtweetg.sexmod.home.GirlHomeRegion;
import com.nxrtweetg.sexmod.home.SexmodHomeData;
import com.nxrtweetg.sexmod.network.CompanionNotify;
import com.nxrtweetg.sexmod.network.CompanionToastPayload;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Autonomous storage task: walks to a chest/barrel inside the companion's assigned home region
 * (or nearest container within 20m if unassigned), deposits excess materials &amp; clutter while
 * keeping essential tools, weapons, armor, totems, safe food, arrows, fuel, seeds, and building blocks,
 * and reports the deposited total to the owner.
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
   private boolean depositedAny;
   private int totalDeposited;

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
      return 38;
   }

   @Override
   public boolean canStart() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return false;
      }
      if (this.context.chestCooldownTicks() > 0) {
         return false;
      }
      boolean atHome = this.girl.isStayingAtHome() && !this.girl.assignedHomeName().isEmpty();
      // When staying at home, proactively tidy up spare items; while following, wait until bag gets full
      int threshold = atHome ? 24 : 5;
      if (this.inventory.freeSlots() > threshold || !this.hasDepositableItems()) {
         return false;
      }
      if (!atHome && this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 22.0 * 22.0) {
         return false;
      }

      BlockEntity target = this.findTargetContainer(level);
      if (target == null) {
         return false;
      }
      this.chestPos = target.getBlockPos();
      return true;
   }

   @Override
   public boolean canContinue() {
      boolean atHome = this.girl.isStayingAtHome() && !this.girl.assignedHomeName().isEmpty();
      if (!atHome && this.girl.master() != null && this.girl.distanceToSqr(this.girl.master()) > 26.0 * 26.0) {
         return false;
      }
      return !this.done && this.chestPos != null && this.openTicks < 36;
   }

   @Override
   public void start() {
      this.repathCooldown = 0;
      this.openTicks = 0;
      this.chestOpened = false;
      this.done = false;
      this.depositedAny = false;
      this.totalDeposited = 0;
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
               level, this.girl.blockPosition(), this.chestPos, 4, this.inventory, this.context, level.getGameTime(), 2000, true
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
      if (this.girl.getMoveControl() instanceof GirlMoveControl move) {
         move.stopMovement();
      }
      this.context.setActiveWorldTarget(this.chestPos);

      if (!this.chestOpened) {
         level.blockEvent(this.chestPos, level.getBlockState(this.chestPos).getBlock(), 1, 1);
         this.chestOpened = true;
         this.girl.swing(InteractionHand.MAIN_HAND);
      }

      this.openTicks++;
      if (this.openTicks == 8) {
         int moved = this.depositExcessItems(container);
         if (moved > 0) {
            this.depositedAny = true;
            this.totalDeposited += moved;
         }
         // If more depositable items remain (chest filled up), try another chest next
         if (this.hasDepositableItems()) {
            this.context.blacklistBlock(this.chestPos, level.getGameTime(), 400);
            BlockEntity next = this.findTargetContainer(level);
            if (next != null && !next.getBlockPos().equals(this.chestPos)) {
               level.blockEvent(this.chestPos, level.getBlockState(this.chestPos).getBlock(), 1, 0);
               this.chestOpened = false;
               this.chestPos = next.getBlockPos();
               this.openTicks = 0;
               this.repathCooldown = 0;
               return;
            }
         }
      } else if (this.openTicks >= 16) {
         this.done = true;
      }
   }

   private BlockEntity findTargetContainer(ServerLevel level) {
      String homeName = this.girl.assignedHomeName();
      if (homeName != null && !homeName.isEmpty()) {
         GirlHomeRegion home = SexmodHomeData.get(level).getHome(homeName);
         if (home != null && home.dimension().equals(level.dimension().location().toString())) {
            BlockEntity homeChest = WorldScanner.findNearestStorageInHome(level, home, this.girl.blockPosition(), this.context);
            if (homeChest != null) {
               return homeChest;
            }
         }
      }
      return WorldScanner.findNearestStorageContainer(level, this.girl.blockPosition(), 20, this.context);
   }

   private boolean hasDepositableItems() {
      return this.simulateOrDeposit(null) > 0;
   }

   private int depositExcessItems(Container chest) {
      return this.simulateOrDeposit(chest);
   }

   /** When {@code chest == null}, counts depositable items without mutating inventory. */
   private int simulateOrDeposit(Container chest) {
      int moved = 0;
      int cheapBlocksKept = 0;
      int safeFoodKept = 0;
      boolean keptPick = false;
      boolean keptAxe = false;
      boolean keptShovel = false;
      boolean keptHoe = false;
      boolean keptSword = false;
      boolean keptBow = false;
      Map<Item, Integer> seedsKept = new HashMap<>();

      for (int i = 0; i < GirlInventoryManager.BACKPACK_SIZE; i++) {
         ItemStack stack = this.inventory.backpack().getItem(i);
         if (stack.isEmpty()) {
            continue;
         }
         if (stack.is(Items.TOTEM_OF_UNDYING)) {
            continue;
         }
         if (stack.is(Items.ARROW) && !this.girl.getOffhandItem().isEmpty()) {
            continue;
         }

         ItemValuation.ToolKind toolKind = ItemValuation.toolKind(stack);
         if (toolKind == ItemValuation.ToolKind.PICKAXE && !keptPick) { keptPick = true; continue; }
         if (toolKind == ItemValuation.ToolKind.AXE && !keptAxe) { keptAxe = true; continue; }
         if (toolKind == ItemValuation.ToolKind.SHOVEL && !keptShovel) { keptShovel = true; continue; }
         if (toolKind == ItemValuation.ToolKind.HOE && !keptHoe) { keptHoe = true; continue; }
         if (toolKind == ItemValuation.ToolKind.SWORD && !keptSword) { keptSword = true; continue; }
         if (toolKind == ItemValuation.ToolKind.BOW && !keptBow) { keptBow = true; continue; }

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
         if (isCropSeed(stack.getItem())) {
            int kept = seedsKept.getOrDefault(stack.getItem(), 0);
            if (kept < 16) {
               seedsKept.put(stack.getItem(), kept + stack.getCount());
               continue;
            }
         }

         if (chest == null) {
            moved += stack.getCount();
         } else {
            int before = stack.getCount();
            ItemStack leftover = insertIntoChest(chest, stack.copy());
            int delta = before - leftover.getCount();
            if (delta > 0) {
               this.inventory.backpack().setItem(i, leftover);
               moved += delta;
            }
         }
      }

      if (chest != null && moved > 0) {
         this.inventory.backpack().setChanged();
         chest.setChanged();
      }
      return moved;
   }

   private static boolean isCropSeed(Item item) {
      return item == Items.WHEAT_SEEDS
         || item == Items.BEETROOT_SEEDS
         || item == Items.TORCHFLOWER_SEEDS
         || item == Items.PITCHER_POD;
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
      if (this.girl.level() instanceof ServerLevel level) {
         if (this.chestOpened && this.chestPos != null && level.getBlockEntity(this.chestPos) instanceof Container container) {
            level.blockEvent(this.chestPos, level.getBlockState(this.chestPos).getBlock(), 1, 0);
         }
         if (this.depositedAny && this.totalDeposited > 0 && this.girl.hasOwner()) {
            if (level.getPlayerByUUID(this.girl.ownerId()) instanceof ServerPlayer owner) {
               CompanionNotify.toastKey(
                  owner, this.girl, "toast.sexmod.chest_deposited",
                  String.valueOf(this.totalDeposited), CompanionToastPayload.KIND_SUCCESS
               );
            }
         }
      }
      this.chestOpened = false;
      this.routeExecutor.clearRoute();
      this.context.setActiveWorldTarget(null);
      this.context.setChestCooldownTicks(this.depositedAny ? 120 : 200);
      this.chestPos = null;
   }
}
