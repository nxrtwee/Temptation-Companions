package com.nxrtweetg.sexmod.girls.ai.movement;

import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ai.core.GirlAiContext;
import com.nxrtweetg.sexmod.girls.ai.inventory.BlockValuePolicy;
import com.nxrtweetg.sexmod.girls.ai.inventory.GirlInventoryManager;
import com.nxrtweetg.sexmod.girls.ai.look.GirlGazeDirector;
import com.nxrtweetg.sexmod.girls.ai.navigation.WorldQueryCache;
import com.nxrtweetg.sexmod.girls.state.GirlActivity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Executes continuous hold-to-mine block breaking (persistent progress, crack stage, sounds,
 * continuous hold animation, and real world drops) as well as safe cheap-block placement.
 */
public final class BlockActionExecutor {
   private BlockPos activeBreakPos;
   private int breakTicksElapsed;
   private int breakTicksTotal;
   private int aimSettleTicks;

   public enum BreakResult {
      IN_PROGRESS,
      BROKEN,
      ABORTED
   }

   public boolean isActivelyBreaking() {
      return this.activeBreakPos != null && this.breakTicksElapsed > 0;
   }

   public void resetBreak(GirlEntity girl) {
      if (this.activeBreakPos != null && girl.level() instanceof ServerLevel serverLevel) {
         serverLevel.destroyBlockProgress(girl.getId(), this.activeBreakPos, -1);
      }
      this.activeBreakPos = null;
      this.breakTicksElapsed = 0;
      this.breakTicksTotal = 0;
      this.aimSettleTicks = 0;
      if (girl.activity() == GirlActivity.WORKING) {
         girl.setActivity(GirlActivity.NONE);
      }
      girl.setWorkItem(ItemStack.EMPTY);
   }

   public BreakResult tickBreakBlock(
      ServerLevel level,
      GirlEntity girl,
      GirlInventoryManager inventory,
      GirlAiContext context,
      BlockPos target
   ) {
      BlockState state = level.getBlockState(target);
      if (state.isAir()) {
         this.resetBreak(girl);
         return BreakResult.BROKEN;
      }

      if (BlockValuePolicy.isProtectedFromMining(state) || state.getDestroySpeed(level, target) < 0.0F) {
         this.resetBreak(girl);
         return BreakResult.ABORTED;
      }

      if (girl.distanceToSqr(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5) > 25.0) {
         this.resetBreak(girl);
         return BreakResult.ABORTED;
      }

      if (!com.nxrtweetg.sexmod.girls.ai.world.WorldScanner.hasBlockLineOfSight(level, girl, target)) {
         this.resetBreak(girl);
         return BreakResult.ABORTED;
      }

      if (!target.equals(this.activeBreakPos)) {
         this.resetBreak(girl);
         this.activeBreakPos = target.immutable();
         this.breakTicksElapsed = 0;
         this.aimSettleTicks = 0;
         WorldQueryCache cache = new WorldQueryCache(level);
         this.breakTicksTotal = Math.max(4, cache.estimateBreakTicks(target, inventory));
      }

      ItemStack bestTool = inventory.bestToolFor(state);
      context.setWorldTargetWithHold(target, 4);
      girl.setActivity(GirlActivity.WORKING);
      girl.setWorkItem(bestTool);

      // Turn head naturally toward the block before starting the breaking swing
      if (this.breakTicksElapsed == 0
         && this.aimSettleTicks < 4
         && !GirlGazeDirector.isHeadAimedAt(girl, target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5, 32.0F, 32.0F)) {
         this.aimSettleTicks++;
         return BreakResult.IN_PROGRESS;
      }

      // Continuous LMB hold: keep swing & hit sounds running smoothly without resetting break progress
      if (this.breakTicksElapsed % 4 == 0) {
         girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      }
      if (this.breakTicksElapsed % 5 == 0) {
         BlockSoundSet sound = state.getSounds(level);
         sound.hitSound().ifPresent(
            event -> level.playSound(null, target, event.value(), SoundSource.BLOCKS, (sound.volume() + 1.0F) / 7.0F, sound.pitch() * 0.5F)
         );
      }

      this.breakTicksElapsed++;
      context.addExhaustion(0.005F);
      int stage = Math.min(9, (int)((this.breakTicksElapsed / (float)Math.max(1, this.breakTicksTotal)) * 10.0F));
      level.destroyBlockProgress(girl.getId(), target, stage);

      if (this.breakTicksElapsed >= this.breakTicksTotal) {
         level.destroyBlockProgress(girl.getId(), target, -1);
         level.levelEvent(2001, target, Block.getId(state));
         Block.dropResources(state, level, target, level.getBlockEntity(target), girl, bestTool);
         level.removeBlock(target, false);

         this.activeBreakPos = null;
         this.breakTicksElapsed = 0;
         this.breakTicksTotal = 0;
         if (girl.activity() == GirlActivity.WORKING) {
            girl.setActivity(GirlActivity.NONE);
         }
         girl.setWorkItem(ItemStack.EMPTY);
         return BreakResult.BROKEN;
      }

      return BreakResult.IN_PROGRESS;
   }

   public boolean placeCheapBlock(
      ServerLevel level,
      GirlEntity girl,
      GirlInventoryManager inventory,
      GirlAiContext context,
      BlockPos target
   ) {
      BlockState existing = level.getBlockState(target);
      if (!existing.isAir() && existing.getFluidState().isEmpty() && !existing.canBeReplaced()) {
         return false;
      }

      ItemStack blockStack = inventory.consumeOneCheapBuildingBlock();
      if (blockStack.isEmpty() || !(blockStack.getItem() instanceof BlockItem blockItem)) {
         context.requestCheapBlocks(GirlAiContext.DEFAULT_CHEAP_BLOCK_TARGET, level.getGameTime());
         return false;
      }

      // Show block in offhand briefly while building if offhand has no Totem or Shield
      inventory.tryShowBuildingBlockInOffhand(blockStack);

      BlockState toPlace = blockItem.getBlock().defaultBlockState();
      if (!level.setBlock(target, toPlace, 3)) {
         inventory.insertItem(blockStack);
         return false;
      }

      context.setWorldTargetWithHold(target, 6);
      girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      BlockSoundSet sound = toPlace.getSounds(level);
      sound.placeSound().ifPresent(
         event -> level.playSound(null, target, event.value(), SoundSource.BLOCKS, (sound.volume() + 1.0F) / 2.0F, sound.pitch() * 0.8F)
      );
      return true;
   }

   public boolean placeSpecificBlock(
      ServerLevel level,
      GirlEntity girl,
      GirlInventoryManager inventory,
      GirlAiContext context,
      BlockPos target,
      net.minecraft.world.item.Item item
   ) {
      BlockState existing = level.getBlockState(target);
      if (!existing.isAir() && !existing.canBeReplaced()) {
         return false;
      }
      if (!(item instanceof BlockItem blockItem) || !inventory.consumeItem(item, 1)) {
         return false;
      }
      BlockState toPlace = blockItem.getBlock().defaultBlockState();
      if (!level.setBlock(target, toPlace, 3)) {
         inventory.insertItem(new ItemStack(item, 1));
         return false;
      }
      context.setWorldTargetWithHold(target, 6);
      girl.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
      BlockSoundSet sound = toPlace.getSounds(level);
      sound.placeSound().ifPresent(
         event -> level.playSound(null, target, event.value(), SoundSource.BLOCKS, (sound.volume() + 1.0F) / 2.0F, sound.pitch() * 0.8F)
      );
      return true;
   }
}
