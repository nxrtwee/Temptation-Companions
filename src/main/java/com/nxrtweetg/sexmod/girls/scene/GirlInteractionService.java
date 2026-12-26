package com.nxrtweetg.sexmod.girls.scene;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.network.CompanionNotify;
import com.nxrtweetg.sexmod.network.CompanionToastPayload;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class GirlInteractionService {
   private GirlInteractionService() {
   }

   public static Optional<SceneGirlEntity> findNearestGirl(ServerPlayer player, double radius) {
      ServerLevel serverlevel = player.serverLevel();
      // one who has no menu is not a candidate: she would otherwise shadow the girl the command meant
      List<SceneGirlEntity> list = serverlevel.getEntitiesOfClass(
         SceneGirlEntity.class, player.getBoundingBox().inflate(radius), entity -> entity.isAlive() && entity.hasInteractionMenu()
      );
      return list.stream().min(Comparator.comparingDouble(player::distanceToSqr));
   }

   public static boolean tryBeginInteraction(ServerPlayer player, GirlSceneAction action) {
      Optional<SceneGirlEntity> optional = findNearestGirl(player, 8.0);
      if (optional.isEmpty()) {
         CompanionNotify.toastKey(player, -1, "", "toast.sexmod.no_girl_nearby", "", CompanionToastPayload.KIND_WARN);
         return false;
      } else {
         return tryBeginInteraction(player, optional.get(), action);
      }
   }

   public static boolean tryBeginInteraction(ServerPlayer player, SceneGirlEntity girl, GirlSceneAction action) {
      if (!action.enabled()) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.scene_unavailable", "", CompanionToastPayload.KIND_WARN);
         return false;
      }

      // A girl who sells nothing cannot be asked for anything: the original gives her no interaction
      // handler at all, and her scenes start from her own tick.
      if (!girl.hasInteractionMenu()) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.does_not_interact", girl.getName().getString(), CompanionToastPayload.KIND_WARN);
         return false;
      }

      if (girl.hasOwner() && !girl.isOwner(player)) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.not_owner", girl.ownerName(), CompanionToastPayload.KIND_WARN);
         return false;
      }

      if (!canInteract(player, girl)) {
         return false;
      }

      String name = girl.getName().getString();
      Optional<GirlBedTable.Variant> variant = girl.requiresBed(action) ? GirlBedTable.variantFor(action) : Optional.empty();
      if (variant.isPresent()) {
         Optional<GirlBedTable.Anchor> anchor = GirlBedTable.find(girl, variant.get());
         if (anchor.isEmpty()) {
            CompanionNotify.dialogueKey(player, girl, girl.dialogueKey(variant.get().failureDialogueKey()));
            return false;
         }

         girl.setSceneBedAnchor(anchor.get());
      } else {
         girl.clearSceneBedAnchor();
      }

      // Dressing back up (nude -> dressed) is always free across all companions
      boolean freeDressUp = action == GirlSceneAction.STRIP && girl.isNudeModel();
      int paymentAmount = (!freeDressUp && girl.hasPaymentPhase(action)) ? girl.paymentAmountFor(action) : 0;
      if (paymentAmount > 0 && !GirlPayment.charge(player, new net.minecraft.world.item.ItemStack(girl.paymentItemFor(action).item(), paymentAmount))) {
         CompanionNotify.dialogueKey(player, girl, girl.dialogueKey("cannotafford"));
         return false;
      }

      girl.beginInteraction(player, action);
      return true;
   }

   public static boolean canInteract(ServerPlayer player, SceneGirlEntity girl) {
      String name = girl.getName().getString();
      if (!girl.isAlive()) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.companion_unavailable", "", CompanionToastPayload.KIND_WARN);
         return false;
      }

      if (girl.coreState().activePlayerId() != null && player.level().getPlayerByUUID(girl.coreState().activePlayerId()) == null) {
         girl.resetScene();
      }

      if (girl.coreState().activePlayerId() != null && !girl.coreState().activePlayerId().equals(player.getUUID())) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.already_busy", name, CompanionToastPayload.KIND_INFO);
         return false;
      }

      if (girl.coreState().activePlayerId() != null && girl.coreState().activePlayerId().equals(player.getUUID()) && girl.hasActiveScene()) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.finish_scene_first", "", CompanionToastPayload.KIND_WARN);
         return false;
      }

      if (player.distanceToSqr(girl) > 64.0) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.too_far", name, CompanionToastPayload.KIND_WARN);
         return false;
      }
      return true;
   }
}
