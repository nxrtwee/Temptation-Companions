package com.nxrtweetg.sexmod.girls.ai.inventory;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.inventory.GirlEquipmentSlot;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Manages the companion's 27-slot backpack + 6 equipment slots:
 * item insertion, world drop pickup, best-gear auto-equip, tool picking, and obsolete junk pruning.
 */
public final class GirlInventoryManager {
   public static final int BACKPACK_SIZE = 27;
   private static final double AUTO_PICKUP_RADIUS = 2.65;

   private final GirlEntity girl;
   private final SimpleContainer backpack = new SimpleContainer(BACKPACK_SIZE);

   public GirlInventoryManager(GirlEntity girl) {
      this.girl = girl;
   }

   public SimpleContainer backpack() {
      return this.backpack;
   }

   public SimpleContainer equipment() {
      return this.girl.equipmentContainer();
   }

   public void tickMaintenance(ServerLevel level) {
      if (this.girl.tickCount % 6 == 0) {
         this.pickupNearbyDrops(level);
      }
      if (this.girl.tickCount % 20 == 0) {
         // Never swap the visible food item out of her hand mid-bite.
         if (!this.girl.isVisualEating()) {
            this.autoEquipBestGear();
         }
         if (this.freeSlots() <= 2) {
            this.pruneObsoleteJunk(level);
         }
      }
   }

   public void pickupNearbyDrops(ServerLevel level) {
      List<ItemEntity> drops = level.getEntitiesOfClass(
         ItemEntity.class,
         this.girl.getBoundingBox().inflate(AUTO_PICKUP_RADIUS, 1.5, AUTO_PICKUP_RADIUS),
         item -> item.isAlive()
            && !item.getItem().isEmpty()
            && (!item.hasPickUpDelay() || (item.getOwner() instanceof net.minecraft.world.entity.player.Player && item.getAge() >= 15))
      );
      boolean pickedUpAny = false;
      for (ItemEntity itemEntity : drops) {
         ItemStack stack = itemEntity.getItem().copy();
         ItemStack leftover = this.insertItem(stack);
         if (leftover.getCount() != itemEntity.getItem().getCount()) {
            pickedUpAny = true;
            this.girl.take(itemEntity, itemEntity.getItem().getCount() - leftover.getCount());
            level.playSound(null, this.girl.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.3F, 1.0F + this.girl.getRandom().nextFloat() * 0.4F);
            if (leftover.isEmpty()) {
               itemEntity.discard();
            } else {
               itemEntity.setItem(leftover);
            }
         }
      }
      if (pickedUpAny) {
         this.autoEquipBestGear();
      }
   }

   public ItemStack insertItem(ItemStack incoming) {
      if (incoming.isEmpty()) {
         return ItemStack.EMPTY;
      }
      ItemStack remaining = incoming.copy();

      // Try merging with existing stacks first
      for (int i = 0; i < BACKPACK_SIZE && !remaining.isEmpty(); i++) {
         ItemStack slot = this.backpack.getItem(i);
         if (!slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, remaining)) {
            int space = Math.min(slot.getMaxStackSize(), this.backpack.getMaxStackSize()) - slot.getCount();
            if (space > 0) {
               int move = Math.min(space, remaining.getCount());
               slot.grow(move);
               remaining.shrink(move);
               this.backpack.setChanged();
            }
         }
      }

      // Then fill empty slots
      for (int i = 0; i < BACKPACK_SIZE && !remaining.isEmpty(); i++) {
         if (this.backpack.getItem(i).isEmpty()) {
            int move = Math.min(remaining.getMaxStackSize(), remaining.getCount());
            this.backpack.setItem(i, remaining.split(move));
         }
      }

      return remaining;
   }

   public void autoEquipBestGear() {
      this.upgradeEquipmentSlot(GirlEquipmentSlot.Kind.WEAPON, EquipmentSlot.MAINHAND);
      this.upgradeEquipmentSlot(GirlEquipmentSlot.Kind.BOW, EquipmentSlot.OFFHAND);
      this.upgradeEquipmentSlot(GirlEquipmentSlot.Kind.HELMET, EquipmentSlot.HEAD);
      this.upgradeEquipmentSlot(GirlEquipmentSlot.Kind.CHESTPLATE, EquipmentSlot.CHEST);
      this.upgradeEquipmentSlot(GirlEquipmentSlot.Kind.LEGGINGS, EquipmentSlot.LEGS);
      this.upgradeEquipmentSlot(GirlEquipmentSlot.Kind.BOOTS, EquipmentSlot.FEET);
   }

   public boolean hasProtectedOffhand() {
      ItemStack offhand = this.equipment().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      return offhand.is(Items.TOTEM_OF_UNDYING) || offhand.is(Items.SHIELD);
   }

   /**
    * Holds a cheap building block in the left hand while building, strictly preserving any
    * Totem of Undying or Shield equipped in the offhand.
    */
   public void tryShowBuildingBlockInOffhand(ItemStack singleBlock) {
      if (singleBlock.isEmpty() || this.hasProtectedOffhand()) {
         return;
      }
      ItemStack offhand = this.equipment().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      if (offhand.isEmpty()) {
         // Move a cheap building block stack from backpack if available so she visually holds it while building
         int slot = this.findBestBuildingBlockSlot();
         if (slot >= 0) {
            ItemStack inBag = this.backpack.getItem(slot);
            this.equipment().setItem(GirlEquipmentSlot.Kind.BOW.ordinal(), inBag.copy());
            this.backpack.setItem(slot, ItemStack.EMPTY);
            this.backpack.setChanged();
            this.equipment().setChanged();
         }
      }
   }

   private void upgradeEquipmentSlot(GirlEquipmentSlot.Kind kind, EquipmentSlot vanillaSlot) {
      ItemStack current = this.equipment().getItem(kind.ordinal());
      double currentScore = this.scoreForSlot(kind, current, vanillaSlot);

      int bestBackpackIndex = -1;
      double bestScore = currentScore;

      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack candidate = this.backpack.getItem(i);
         if (candidate.isEmpty() || !GirlEquipmentSlot.accepts(kind, candidate)) {
            continue;
         }
         // Never auto-equip blocks into mainhand/offhand during passive maintenance
         if ((kind == GirlEquipmentSlot.Kind.WEAPON || kind == GirlEquipmentSlot.Kind.BOW) && candidate.getItem() instanceof BlockItem) {
            continue;
         }
         double score = this.scoreForSlot(kind, candidate, vanillaSlot);
         // Only equip tools into WEAPON slot if WEAPON slot is currently empty or candidate is a better weapon
         if (kind == GirlEquipmentSlot.Kind.WEAPON && ItemValuation.toolKind(candidate) == ItemValuation.ToolKind.HOE && !current.isEmpty()) {
            continue;
         }
         if (score > bestScore + 0.25) {
            bestScore = score;
            bestBackpackIndex = i;
         }
      }

      if (bestBackpackIndex >= 0) {
         ItemStack chosen = this.backpack.getItem(bestBackpackIndex);
         this.backpack.setItem(bestBackpackIndex, current.copy());
         this.equipment().setItem(kind.ordinal(), chosen.copy());
         this.backpack.setChanged();
         this.equipment().setChanged();
      }
   }

   private double scoreForSlot(GirlEquipmentSlot.Kind kind, ItemStack stack, EquipmentSlot vanillaSlot) {
      if (stack.isEmpty()) {
         return 0.0;
      }
      return switch (kind) {
         case WEAPON -> {
            if (stack.is(Items.TOTEM_OF_UNDYING) || stack.is(Items.SHIELD) || stack.getItem() instanceof BlockItem) {
               yield 0.0;
            }
            yield ItemValuation.scoreMeleeWeapon(stack);
         }
         case BOW -> {
            // Offhand priority: Totem of Undying > Shield > Bow/Crossbow > Blocks (0 without building need)
            if (stack.is(Items.TOTEM_OF_UNDYING)) {
               yield 1000.0;
            }
            if (stack.is(Items.SHIELD)) {
               yield 500.0 + (stack.isDamageableItem() ? (1.0 - (double)stack.getDamageValue() / Math.max(1, stack.getMaxDamage())) : 1.0);
            }
            if (stack.getItem() instanceof BlockItem) {
               yield 0.0;
            }
            yield ItemValuation.scoreBow(stack);
         }
         case HELMET, CHESTPLATE, LEGGINGS, BOOTS -> ItemValuation.scoreArmor(stack, vanillaSlot);
      };
   }

   public void pruneObsoleteJunk(ServerLevel level) {
      // Find best score per tool kind and armor slot across equipment + backpack
      double bestPick = bestToolScoreOf(ItemValuation.ToolKind.PICKAXE);
      double bestAxe = bestToolScoreOf(ItemValuation.ToolKind.AXE);
      double bestShovel = bestToolScoreOf(ItemValuation.ToolKind.SHOVEL);
      double bestHoe = bestToolScoreOf(ItemValuation.ToolKind.HOE);
      double bestSword = bestToolScoreOf(ItemValuation.ToolKind.SWORD);
      double bestBow = bestToolScoreOf(ItemValuation.ToolKind.BOW);

      for (int i = 0; i < BACKPACK_SIZE; i++) {
         if (this.freeSlots() > 3) {
            return;
         }
         ItemStack stack = this.backpack.getItem(i);
         if (stack.isEmpty()) {
            continue;
         }
         if (ItemValuation.classifyFood(stack) == ItemValuation.FoodSafety.UNSAFE_POISONOUS) {
            this.dropSlot(level, i);
            continue;
         }
         ItemValuation.ToolKind kind = ItemValuation.toolKind(stack);
         if (kind != ItemValuation.ToolKind.NONE) {
            double score = kind == ItemValuation.ToolKind.SWORD
               ? ItemValuation.scoreMeleeWeapon(stack)
               : (kind == ItemValuation.ToolKind.BOW ? ItemValuation.scoreBow(stack) : ItemValuation.scoreToolGeneral(stack));
            double best = switch (kind) {
               case PICKAXE -> bestPick;
               case AXE -> bestAxe;
               case SHOVEL -> bestShovel;
               case HOE -> bestHoe;
               case SWORD -> bestSword;
               case BOW -> bestBow;
               default -> 0.0;
            };
            // Drop strictly inferior tools (e.g. wooden/stone when holding iron/diamond)
            if (best - score >= 4.0) {
               this.dropSlot(level, i);
               continue;
            }
         }
         // Also drop strictly inferior spare armor pieces if bag is cramped
         for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            double armorScore = ItemValuation.scoreArmor(stack, slot);
            if (armorScore > 0.0) {
               double equippedScore = ItemValuation.scoreArmor(this.girl.getItemBySlot(slot), slot);
               if (equippedScore - armorScore >= 4.0) {
                  this.dropSlot(level, i);
                  break;
               }
            }
         }
      }
   }

   private double bestToolScoreOf(ItemValuation.ToolKind kind) {
      double best = 0.0;
      for (int i = 0; i < this.equipment().getContainerSize(); i++) {
         ItemStack s = this.equipment().getItem(i);
         if (ItemValuation.toolKind(s) == kind) {
            double sc = kind == ItemValuation.ToolKind.SWORD
               ? ItemValuation.scoreMeleeWeapon(s)
               : (kind == ItemValuation.ToolKind.BOW ? ItemValuation.scoreBow(s) : ItemValuation.scoreToolGeneral(s));
            best = Math.max(best, sc);
         }
      }
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (ItemValuation.toolKind(s) == kind) {
            double sc = kind == ItemValuation.ToolKind.SWORD
               ? ItemValuation.scoreMeleeWeapon(s)
               : (kind == ItemValuation.ToolKind.BOW ? ItemValuation.scoreBow(s) : ItemValuation.scoreToolGeneral(s));
            best = Math.max(best, sc);
         }
      }
      return best;
   }

   private void dropSlot(ServerLevel level, int slotIndex) {
      ItemStack removed = this.backpack.removeItemNoUpdate(slotIndex);
      if (!removed.isEmpty()) {
         ItemEntity dropped = this.girl.spawnAtLocation(level, removed);
         if (dropped != null) {
            dropped.setPickUpDelay(120);
         }
         this.backpack.setChanged();
      }
   }

   public int freeSlots() {
      int empty = 0;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         if (this.backpack.getItem(i).isEmpty()) {
            empty++;
         }
      }
      return empty;
   }

   public int countCheapBuildingBlocks() {
      int total = 0;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (BlockValuePolicy.isCheapBuildingBlockItem(s)) {
            total += s.getCount();
         }
      }
      ItemStack offhand = this.equipment().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      if (BlockValuePolicy.isCheapBuildingBlockItem(offhand)) {
         total += offhand.getCount();
      }
      ItemStack mainhand = this.equipment().getItem(GirlEquipmentSlot.Kind.WEAPON.ordinal());
      if (BlockValuePolicy.isCheapBuildingBlockItem(mainhand)) {
         total += mainhand.getCount();
      }
      return total;
   }

   public int countNonDirtCheapBuildingBlocks() {
      int total = 0;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (BlockValuePolicy.isCheapBuildingBlockItem(s) && !BlockValuePolicy.isDirtVariantItem(s)) {
            total += s.getCount();
         }
      }
      ItemStack offhand = this.equipment().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      if (BlockValuePolicy.isCheapBuildingBlockItem(offhand) && !BlockValuePolicy.isDirtVariantItem(offhand)) {
         total += offhand.getCount();
      }
      ItemStack mainhand = this.equipment().getItem(GirlEquipmentSlot.Kind.WEAPON.ordinal());
      if (BlockValuePolicy.isCheapBuildingBlockItem(mainhand) && !BlockValuePolicy.isDirtVariantItem(mainhand)) {
         total += mainhand.getCount();
      }
      return total;
   }

   public boolean hasNonDirtCheapBuildingBlocks() {
      return this.countNonDirtCheapBuildingBlocks() > 0;
   }

   public int findBestBuildingBlockSlot() {
      int bestSlot = -1;
      int bestPref = -1;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack s = this.backpack.getItem(i);
         int pref = BlockValuePolicy.buildingBlockPreference(s);
         if (pref > bestPref) {
            bestPref = pref;
            bestSlot = i;
         }
      }
      return bestSlot;
   }

   public ItemStack consumeOneCheapBuildingBlock() {
      // If left hand already holds a cheap block (placed by player or building), consume from there first
      ItemStack offhand = this.equipment().getItem(GirlEquipmentSlot.Kind.BOW.ordinal());
      if (BlockValuePolicy.isCheapBuildingBlockItem(offhand)) {
         ItemStack single = offhand.split(1);
         if (offhand.isEmpty()) {
            this.equipment().setItem(GirlEquipmentSlot.Kind.BOW.ordinal(), ItemStack.EMPTY);
         }
         this.equipment().setChanged();
         return single;
      }

      int slot = this.findBestBuildingBlockSlot();
      if (slot >= 0) {
         ItemStack stack = this.backpack.getItem(slot);
         ItemStack single = stack.split(1);
         if (stack.isEmpty()) {
            this.backpack.setItem(slot, ItemStack.EMPTY);
         }
         this.backpack.setChanged();
         return single;
      }

      ItemStack mainhand = this.equipment().getItem(GirlEquipmentSlot.Kind.WEAPON.ordinal());
      if (BlockValuePolicy.isCheapBuildingBlockItem(mainhand)) {
         ItemStack single = mainhand.split(1);
         if (mainhand.isEmpty()) {
            this.equipment().setItem(GirlEquipmentSlot.Kind.WEAPON.ordinal(), ItemStack.EMPTY);
         }
         this.equipment().setChanged();
         return single;
      }
      return ItemStack.EMPTY;
   }

   /** Returns the best tool stack (from backpack or equipment) for breaking {@code state}. */
   public ItemStack bestToolFor(BlockState state) {
      ItemStack best = this.girl.getMainHandItem();
      double bestScore = toolEffectivenessScore(best, state);

      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack candidate = this.backpack.getItem(i);
         double score = toolEffectivenessScore(candidate, state);
         if (score > bestScore) {
            bestScore = score;
            best = candidate;
         }
      }
      return best;
   }

   private static double toolEffectivenessScore(ItemStack stack, BlockState state) {
      if (stack.isEmpty()) {
         return 1.0;
      }
      double speed = ItemValuation.miningSpeedFor(stack, state);
      boolean correct = ItemValuation.isCorrectToolFor(stack, state);
      return speed + (correct ? 5.0 : 0.0);
   }

   public int findBestSafeFoodSlot() {
      int bestSlot = -1;
      double bestScore = -1.0;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         double score = ItemValuation.scoreSafeFood(this.backpack.getItem(i));
         if (score > bestScore) {
            bestScore = score;
            bestSlot = i;
         }
      }
      return bestSlot;
   }

   public int findRawCookableFoodSlot() {
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         if (ItemValuation.classifyFood(this.backpack.getItem(i)) == ItemValuation.FoodSafety.RAW_COOKABLE) {
            return i;
         }
      }
      return -1;
   }

   public int findBestFuelSlot() {
      int bestSlot = -1;
      int bestPref = -1;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         int pref = ItemValuation.fuelPreferenceScore(this.backpack.getItem(i));
         if (pref > bestPref) {
            bestPref = pref;
            bestSlot = i;
         }
      }
      return bestSlot;
   }

   public int countItem(net.minecraft.world.item.Item item) {
      int count = 0;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (s.is(item)) {
            count += s.getCount();
         }
      }
      return count;
   }

   public int countTag(net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag) {
      int count = 0;
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (s.is(tag)) {
            count += s.getCount();
         }
      }
      return count;
   }

   public boolean consumeItem(net.minecraft.world.item.Item item, int amount) {
      if (this.countItem(item) < amount) {
         return false;
      }
      int remaining = amount;
      for (int i = 0; i < BACKPACK_SIZE && remaining > 0; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (s.is(item)) {
            int take = Math.min(remaining, s.getCount());
            s.shrink(take);
            remaining -= take;
            if (s.isEmpty()) {
               this.backpack.setItem(i, ItemStack.EMPTY);
            }
         }
      }
      this.backpack.setChanged();
      return true;
   }

   public boolean consumeTag(net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag, int amount) {
      if (this.countTag(tag) < amount) {
         return false;
      }
      int remaining = amount;
      for (int i = 0; i < BACKPACK_SIZE && remaining > 0; i++) {
         ItemStack s = this.backpack.getItem(i);
         if (s.is(tag)) {
            int take = Math.min(remaining, s.getCount());
            s.shrink(take);
            remaining -= take;
            if (s.isEmpty()) {
               this.backpack.setItem(i, ItemStack.EMPTY);
            }
         }
      }
      this.backpack.setChanged();
      return true;
   }

   public boolean hasToolKind(ItemValuation.ToolKind kind) {
      for (int i = 0; i < this.equipment().getContainerSize(); i++) {
         if (ItemValuation.toolKind(this.equipment().getItem(i)) == kind) {
            return true;
         }
      }
      for (int i = 0; i < BACKPACK_SIZE; i++) {
         if (ItemValuation.toolKind(this.backpack.getItem(i)) == kind) {
            return true;
         }
      }
      return false;
   }

   public boolean hasEmptyOrNearlyEmptySpace() {
      return this.freeSlots() >= 2;
   }

   public boolean hasSafeFood() {
      return this.findBestSafeFoodSlot() >= 0;
   }

   public boolean hasRawFood() {
      return this.findRawCookableFoodSlot() >= 0;
   }

   public boolean hasFuel() {
      return this.findBestFuelSlot() >= 0;
   }

   public boolean hasFurnaceItem() {
      return this.countItem(Items.FURNACE) > 0;
   }
}
