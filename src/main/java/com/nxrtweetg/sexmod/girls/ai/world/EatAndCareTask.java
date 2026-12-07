package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * Handles eating safe/cooked food when hungry or injured, strictly avoiding raw or unsafe foods.
 */
public final class EatAndCareTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;

   private int foodSlot = -1;
   private int chewTicks;

   public EatAndCareTask(GirlEntity girl, GirlInventoryManager inventory, GirlAiContext context) {
      this.girl = girl;
      this.inventory = inventory;
      this.context = context;
   }

   @Override
   public String id() {
      return "eat_safe_food";
   }

   @Override
   public int priority() {
      return 60;
   }

   @Override
   public boolean canStart() {
      if (this.context.eatCooldownTicks() > 0) {
         return false;
      }
      boolean needsFood = this.context.isHungry() || this.girl.getHealth() < this.girl.getMaxHealth() - 2.0F;
      if (!needsFood) {
         return false;
      }
      this.foodSlot = this.inventory.findBestSafeFoodSlot();
      return this.foodSlot >= 0;
   }

   @Override
   public boolean canContinue() {
      return this.foodSlot >= 0 && this.chewTicks > 0 && ItemValuation.classifyFood(this.inventory.backpack().getItem(this.foodSlot)) == ItemValuation.FoodSafety.SAFE_READY;
   }

   @Override
   public void start() {
      this.chewTicks = 24;
   }

   @Override
   public void tick() {
      if (!(this.girl.level() instanceof ServerLevel level)) {
         return;
      }
      if (this.foodSlot < 0) {
         return;
      }
      ItemStack stack = this.inventory.backpack().getItem(this.foodSlot);
      if (ItemValuation.classifyFood(stack) != ItemValuation.FoodSafety.SAFE_READY) {
         this.chewTicks = 0;
         return;
      }

      if (this.chewTicks % 5 == 0) {
         this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
         level.playSound(null, this.girl.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.55F, 0.9F + this.girl.getRandom().nextFloat() * 0.2F);
      }

      this.chewTicks--;
      if (this.chewTicks <= 0) {
         FoodProperties props = stack.get(DataComponents.FOOD);
         if (props != null) {
            this.context.addNutrition(props.nutrition(), props.saturation());
            this.girl.heal(Math.min(6.0F, Math.max(1.5F, props.nutrition() * 0.5F)));
         }
         stack.shrink(1);
         if (stack.isEmpty()) {
            this.inventory.backpack().setItem(this.foodSlot, ItemStack.EMPTY);
         }
         this.inventory.backpack().setChanged();
         level.playSound(null, this.girl.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.45F, 1.0F);
         this.context.setEatCooldownTicks(40);
      }
   }

   @Override
   public void stop() {
      this.foodSlot = -1;
      this.chewTicks = 0;
   }
}
