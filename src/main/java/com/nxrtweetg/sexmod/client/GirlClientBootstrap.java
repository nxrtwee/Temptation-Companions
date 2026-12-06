package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.inventory.GirlMenuTypes;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import com.nxrtweetg.sexmod.home.ClientHomeManager;
import com.nxrtweetg.sexmod.network.SyncHomesPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;

@Environment(EnvType.CLIENT)
public final class GirlClientBootstrap {
   private GirlClientBootstrap() {
   }

   public static void initialize() {
      SexmodClientHookImpl.register();
      ClientPlayNetworking.registerGlobalReceiver(SyncHomesPayload.ID, (payload, context) ->
         context.client().execute(() -> ClientHomeManager.setHomes(payload.homes()))
      );
      GirlSceneCameraConfig.load();
      registerRenderers();
      MenuScreens.register(GirlMenuTypes.GIRL_INVENTORY, GirlInventoryScreen::new);
      GirlSceneInputController.registerKeyMappings();

      UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
         if (world.isClientSide()
            && hand == InteractionHand.MAIN_HAND
            && entity instanceof SceneGirlEntity girl
            && girl.hasInteractionMenu()
            && girl.trackedScenePhase() == GirlScenePhase.IDLE
            && !girl.defersInteractionToServer(player.getItemInHand(hand))
            && !GirlSceneInputController.shouldBlockGameplayInput()) {
            Minecraft.getInstance().setScreen(new GirlInteractionScreen(girl));
            return InteractionResult.SUCCESS;
         }
         return InteractionResult.PASS;
      });

      GirlSceneHud.register();
      // GirlDebugHud.register();
      GirlSceneInputController.register();
      GirlSceneCameraController.register();
      GirlSceneCameraTuner.register();
      AllieSummonClientTracker.register();
      GirlCustomMenuClientTracker.register();
   }

   private static void registerRenderers() {
      registerRenderer(ModEntities.JENNY, "jenny", "jennynude", "jennydressed");
      registerRenderer(ModEntities.ELLIE, "ellie", "nude", "dressed");
      registerRenderer(ModEntities.BIA, "bia", "bianude", "biadressed");
      registerRenderer(ModEntities.LUNA, "cat", "nude", "dressed");
      registerRenderer(ModEntities.SLIME, "slime", "nude", "dressed");
      registerRenderer(ModEntities.ALLIE, "allie", "allie", "armored");
      registerRenderer(ModEntities.BEE, "bee", "bee", "armored");
      registerRenderer(ModEntities.KOBOLD, "kobold", GirlModelSlotPolicy.ARMORED_WHEN_EQUIPPED, "kobold", "armored");
      registerRenderer(ModEntities.GOBLIN, "goblin", GirlModelSlotPolicy.ARMORED_WHEN_EQUIPPED, "goblin", "armored");
      registerRenderer(ModEntities.GALATH, "galath", "galath", "galath");
      registerRenderer(ModEntities.MANGLELIE, "manglelie", GirlModelSlotPolicy.MANGLELIE_POLICY, "manglelie", "manglelie", "galath/galath_con_mang");
      registerRenderer(ModEntities.HIKARI, "hikari", "hikari_nude", "hikari");
      registerRenderer(ModEntities.SORA, "sora", "sora_nude", "sora");
   }

   private static void registerRenderer(
      EntityType<? extends SceneGirlEntity> type,
      String character,
      String... modelSlots
   ) {
      registerRenderer(type, character, GirlModelSlotPolicy.DIRECT, modelSlots);
   }

   private static void registerRenderer(
      EntityType<? extends SceneGirlEntity> type,
      String character,
      GirlModelSlotPolicy slotPolicy,
      String... modelSlots
   ) {
      if (type == null) {
         return;
      }

      EntityRendererRegistry.register(type, context -> new GirlEntityRenderer(context, new GirlGeoModel(character, slotPolicy, modelSlots)));
   }
}
