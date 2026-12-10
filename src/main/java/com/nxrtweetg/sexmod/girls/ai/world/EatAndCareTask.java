package com.nxrtweetg.sexmod.girls.ai.world;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiTask;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.inventory.ItemValuation;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;

/**
 * Handles eating safe/cooked food when hungry or injured, strictly avoiding raw or unsafe foods.
 *
 * <p>Food is a real, visible action: she pulls one unit into her main hand, chews for 24 ticks with
 * item particles and eating sounds, and only then consumes it. Nutrition feeds the player-like
 * hunger/saturation simulation; health regeneration is handled separately at vanilla player speed,
 * so eating never instantly heals her.
 */
public final class EatAndCareTask implements GirlAiTask {
   private final GirlEntity girl;
   private final GirlInventoryManager inventory;
   private final GirlAiContext context;

   private int foodSlot = -1;
   private int chewTicks;
   private ItemStack savedMainhand = ItemStack.EMPTY;
   private boolean handOverridden;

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
      return 65;
   }

   @Override
   public boolean canStart() {
      if (this.context.eatCooldownTicks() > 0) {
         return false;
      }
      if (!(this.girl.level() instanceof ServerLevel level) || !this.context.isSafeToHeal(this.girl, level.getGameTime())) {
         return false;
      }
      // Vanilla players cannot eat on a completely full bar.
      if (this.context.hunger() >= GirlAiContext.MAX_HUNGER - 0.01F) {
         return false;
      }
      boolean needsFood = this.context.isHungry() || this.girl.getHealth() < this.girl.getMaxHealth() - 0.05F;
      if (!needsFood) {
         return false;
      }
      this.foodSlot = this.inventory.findBestSafeFoodSlot();
      return this.foodSlot >= 0;
   }

   @Override
   public boolean canContinue() {
      return this.girl.level() instanceof ServerLevel level
         && this.context.isSafeToHeal(this.girl, level.getGameTime())
         && this.foodSlot >= 0
         && this.chewTicks > 0
         && ItemValuation.classifyFood(this.inventory.backpack().getItem(this.foodSlot)) == ItemValuation.FoodSafety.SAFE_READY;
   }

   @Override
   public void start() {
      ItemStack food = this.inventory.backpack().getItem(this.foodSlot);
      if (ItemValuation.classifyFood(food) != ItemValuation.FoodSafety.SAFE_READY) {
         this.chewTicks = 0;
         return;
      }
      this.chewTicks = 24;
      this.context.setVisualEating(true);
      this.girl.setActivity(GirlActivity.NONE);
      // Show exactly one unit of food in the main hand for the duration of the meal.
      this.savedMainhand = this.girl.getItemBySlot(EquipmentSlot.MAINHAND).copy();
      ItemStack shown = food.copy();
      shown.setCount(1);
      this.girl.setItemSlot(EquipmentSlot.MAINHAND, shown);
      this.handOverridden = true;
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

      if (this.chewTicks % 4 == 0) {
         // Item particles at the mouth, exactly like a player eating.
         level.sendParticles(
            new ItemParticleOption(ParticleTypes.ITEM, stack.getItem()),
            this.girl.getX(),
            this.girl.getEyeY() - 0.18,
            this.girl.getZ(),
            2,
            0.12,
            0.08,
            0.12,
            0.01
         );
      }
      if (this.chewTicks % 5 == 0) {
         this.girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
         level.playSound(
            null,
            this.girl.blockPosition(),
            SoundEvents.GENERIC_EAT.value(),
            SoundSource.NEUTRAL,
            0.55F,
            0.9F + this.girl.getRandom().nextFloat() * 0.2F
         );
      }

      this.chewTicks--;
      if (this.chewTicks <= 0) {
         FoodProperties props = stack.get(DataComponents.FOOD);
         if (props != null) {
            this.context.addNutrition(props.nutrition(), props.saturation());
         }
         stack.shrink(1);
         if (stack.isEmpty()) {
            this.inventory.backpack().setItem(this.foodSlot, ItemStack.EMPTY);
         }
         this.inventory.backpack().setChanged();
         level.playSound(null, this.girl.blockPosition(), SoundEvents.PLAYER_BURP, SoundSource.NEUTRAL, 0.45F, 1.0F);
         boolean stillNeedsFood = this.context.isHungry() || this.girl.getHealth() < this.girl.getMaxHealth() - 0.05F;
         this.context.setEatCooldownTicks(stillNeedsFood ? 12 : 40);
         this.restoreHand();
      }
   }

   @Override
   public void stop() {
      this.restoreHand();
      this.foodSlot = -1;
      this.chewTicks = 0;
   }

   private void restoreHand() {
      if (this.handOverridden) {
         this.girl.setItemSlot(EquipmentSlot.MAINHAND, this.savedMainhand);
         this.savedMainhand = ItemStack.EMPTY;
         this.handOverridden = false;
      }
      this.context.setVisualEating(false);
   }
}
