package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.inventory.GirlMenuTypes;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@OnlyIn(Dist.CLIENT)
public final class GirlClientBootstrap {
   private GirlClientBootstrap() {
   }

   public static void initialize(IEventBus modEventBus) {
      modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(GirlSceneCameraConfig::load));
      modEventBus.addListener(GirlClientBootstrap::registerRenderers);
      modEventBus.addListener((RegisterMenuScreensEvent event) ->
         event.register(GirlMenuTypes.GIRL_INVENTORY.get(), GirlInventoryScreen::new)
      );
      modEventBus.addListener(GirlSceneInputController::registerKeyMappings);

      NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
         if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            com.nxrtweetg.sexmod.client.ui.render.UiBackdropBlur.beginFrame();
         }
      });

      NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.EntityInteract event) -> {
         if (event.getLevel().isClientSide()
            && event.getHand() == InteractionHand.MAIN_HAND
            && !event.getEntity().isShiftKeyDown()
            && event.getTarget() instanceof SceneGirlEntity girl
            && girl.hasInteractionMenu()
            && girl.trackedScenePhase() == com.nxrtweetg.sexmod.girls.scene.GirlScenePhase.IDLE
            && !girl.defersInteractionToServer(event.getEntity().getItemInHand(event.getHand()))
            && !GirlSceneInputController.shouldBlockGameplayInput()) {
            Minecraft.getInstance().setScreen(new GirlInteractionScreen(girl));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
         }
      });

      GirlSceneHud.register(modEventBus);
      GirlSceneInputController.register();
      GirlSceneCameraController.register();
      GirlSceneCameraTuner.register();
      AllieSummonClientTracker.register();
      GirlCustomMenuClientTracker.register();
      com.nxrtweetg.sexmod.girls.scene.GirlSceneClientHooks.registerBlackScreenHandler(GirlSceneTransitionFade::trigger);
      com.nxrtweetg.sexmod.girls.scene.GirlSceneClientHooks.registerClientHandlers(
         (entityId, input) -> net.neoforged.neoforge.network.PacketDistributor.sendToServer(
            new com.nxrtweetg.sexmod.network.JennySceneInputPayload(entityId, input)
         ),
         visible -> {
            if (visible) {
               GirlHornyMeter.show(true);
            } else {
               GirlHornyMeter.hide();
            }
         },
         GirlHornyMeter::reset,
         GirlHornyMeter::add,
         uuid -> {
            net.minecraft.world.entity.player.Player p = Minecraft.getInstance().player;
            return p != null && uuid.equals(p.getUUID());
         },
         (girl, key) -> {
            net.minecraft.world.entity.player.Player p = Minecraft.getInstance().player;
            if (p != null && p.distanceToSqr(girl) <= 1600.0) {
               com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.push(
                  girl.getId(), girl.getName().getString(), false,
                  net.minecraft.client.resources.language.I18n.get(girl.dialogueKey(key)), 0
               );
            }
         },
         (girl, line) -> {
            net.minecraft.world.entity.player.Player p = Minecraft.getInstance().player;
            if (p != null) {
               com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.push(
                  girl.getId(), girl.getName().getString(), false, line, 0
               );
            }
         },
         (girl, key) -> {
            net.minecraft.world.entity.player.Player p = Minecraft.getInstance().player;
            if (p != null && p.distanceToSqr(girl) <= 1600.0) {
               com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.push(
                  p.getId(), p.getName().getString(), true,
                  net.minecraft.client.resources.language.I18n.get(girl.dialogueKey(key)), 0
               );
            }
         },
         AllieSummonClientTracker::queueOpen
      );
   }

   private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
      registerRenderer(event, ModEntities.JENNY, "jenny", "jennynude", "jennydressed");
      registerRenderer(event, ModEntities.ELLIE, "ellie", "nude", "dressed");
      registerRenderer(event, ModEntities.BIA, "bia", "bianude", "biadressed");
      registerRenderer(event, ModEntities.LUNA, "cat", "nude", "dressed");
      registerRenderer(event, ModEntities.SLIME, "slime", "nude", "dressed");
      registerRenderer(event, ModEntities.ALLIE, "allie", "allie", "armored");
      registerRenderer(event, ModEntities.BEE, "bee", "bee", "armored");
      registerRenderer(event, ModEntities.KOBOLD, "kobold", GirlModelSlotPolicy.ARMORED_WHEN_EQUIPPED, "kobold", "armored");
      registerRenderer(event, ModEntities.GOBLIN, "goblin", GirlModelSlotPolicy.ARMORED_WHEN_EQUIPPED, "goblin", "armored");
      registerRenderer(event, ModEntities.GALATH, "galath", "galath", "galath");
      registerRenderer(event, ModEntities.MANGLELIE, "manglelie", GirlModelSlotPolicy.MANGLELIE_POLICY, "manglelie", "manglelie", "galath/galath_con_mang");
      registerRenderer(event, ModEntities.HIKARI, "hikari", "hikari_nude", "hikari");
      registerRenderer(event, ModEntities.SORA, "sora", "sora_nude", "sora");
      registerRenderer(event, ModEntities.CUSTOM_COMPANION, "jenny", "jennynude", "jennydressed");
   }

   private static void registerRenderer(
      EntityRenderersEvent.RegisterRenderers event,
      Supplier<? extends EntityType<? extends SceneGirlEntity>> type,
      String character,
      String... modelSlots
   ) {
      registerRenderer(event, type, character, GirlModelSlotPolicy.DIRECT, modelSlots);
   }

   private static void registerRenderer(
      EntityRenderersEvent.RegisterRenderers event,
      Supplier<? extends EntityType<? extends SceneGirlEntity>> type,
      String character,
      GirlModelSlotPolicy slotPolicy,
      String... modelSlots
   ) {
      if (type == null) {
         return;
      }

      event.registerEntityRenderer(type.get(), context -> new GirlEntityRenderer(context, new GirlGeoModel(character, slotPolicy, modelSlots)));
   }
}
