package com.nxrtweetg.sexmod.network;

import com.nxrtweetg.sexmod.data.CompanionOwnershipData;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlInteractionService;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class SexmodNetworking {
   private SexmodNetworking() {
   }

   private static int previewTickCounter;

   public static void register(IEventBus modEventBus) {
      modEventBus.addListener((RegisterPayloadHandlersEvent event) -> {
         PayloadRegistrar registrar = event.registrar("1");
         registrar.playToServer(JennyStartInteractionPayload.ID, JennyStartInteractionPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleStartInteraction(serverplayer, payload));
            }
         });
         registrar.playToServer(JennySceneInputPayload.ID, JennySceneInputPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleSceneInput(serverplayer, payload));
            }
         });
         registrar.playToServer(GirlCommandPayload.ID, GirlCommandPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleGirlCommand(serverplayer, payload));
            }
         });
         registrar.playToServer(HomeActionPayload.ID, HomeActionPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleHomeAction(serverplayer, payload));
            }
         });
         registrar.playToServer(RequestCompanionStatusPayload.ID, RequestCompanionStatusPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleRequestCompanionStatus(serverplayer, payload));
            }
         });
         registrar.playToServer(SelectCompanionPayload.ID, SelectCompanionPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleSelectCompanion(serverplayer, payload));
            }
         });
         registrar.playToServer(RequestCompanionPreviewPayload.ID, RequestCompanionPreviewPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleRequestCompanionPreview(serverplayer, payload));
            }
         });
         registrar.playToServer(SpawnCustomCompanionPayload.ID, SpawnCustomCompanionPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer serverplayer) {
               context.enqueueWork(() -> handleSpawnCustomCompanion(serverplayer, payload));
            }
         });

         registrar.playToClient(SyncHomesPayload.ID, SyncHomesPayload.CODEC, (payload, context) ->
            context.enqueueWork(() -> com.nxrtweetg.sexmod.home.ClientHomeManager.setHomes(payload.homes()))
         );
         registrar.playToClient(SyncCompanionStatusPayload.ID, SyncCompanionStatusPayload.CODEC, (payload, context) ->
            context.enqueueWork(() -> com.nxrtweetg.sexmod.client.ui.ClientCompanionStatusCache.put(payload))
         );
         registrar.playToClient(CompanionDialoguePayload.ID, CompanionDialoguePayload.CODEC, (payload, context) ->
            context.enqueueWork(() -> com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.pushResolved(
               payload.entityId(), payload.speakerName(), payload.isPlayer(),
               payload.text(), payload.isKey(), payload.arg0(), payload.durationTicks()
            ))
         );
         registrar.playToClient(CompanionToastPayload.ID, CompanionToastPayload.CODEC, (payload, context) ->
            context.enqueueWork(() -> com.nxrtweetg.sexmod.client.ui.hud.GirlToastHud.pushResolved(
               payload.title(), payload.text(), payload.isKey(), payload.arg0(), payload.kind()
            ))
         );
         registrar.playToClient(OnboardingRequiredPayload.ID, OnboardingRequiredPayload.CODEC, (payload, context) ->
            context.enqueueWork(() -> {
               net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
               if (!(mc.screen instanceof com.nxrtweetg.sexmod.client.ui.screen.CompanionWelcomeScreen)) {
                  mc.setScreen(new com.nxrtweetg.sexmod.client.ui.screen.CompanionWelcomeScreen());
               }
            })
         );
         registrar.playToClient(SyncCompanionPreviewPayload.ID, SyncCompanionPreviewPayload.CODEC, (payload, context) ->
            context.enqueueWork(() -> com.nxrtweetg.sexmod.client.GirlPreviewCameraController.updateFromServer(payload))
         );
      });
   }

   public static void registerEvents() {
      NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
         if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
         }
         MinecraftServer server = player.server;
         server.execute(() -> {
            CompanionOwnershipData ownership = CompanionOwnershipData.get(server);
            if (ownership.hasCompletedOnboarding(player.getUUID()) || ownership.hasBoundCompanion(player.getUUID())) {
               return;
            }
            for (ServerLevel lvl : server.getAllLevels()) {
               for (Entity e : lvl.getAllEntities()) {
                  if (e instanceof GirlEntity girl && girl.isAlive() && player.getUUID().equals(girl.ownerId())) {
                     ownership.bindCompanion(player, girl);
                     return;
                  }
               }
            }
            PacketDistributor.sendToPlayer(player, new OnboardingRequiredPayload());
         });
      });

      NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
         if (event.getEntity() instanceof ServerPlayer player) {
            CompanionOwnershipData.get(player.server).releasePreviewTicket(player.server, player.getUUID());
         }
      });

      NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
         if (++previewTickCounter < 10) {
            return;
         }
         previewTickCounter = 0;
         MinecraftServer server = event.getServer();
         CompanionOwnershipData ownership = CompanionOwnershipData.get(server);
         for (java.util.UUID pid : ownership.activePreviewPlayers()) {
            ServerPlayer sp = server.getPlayerList().getPlayer(pid);
            if (sp == null) {
               ownership.releasePreviewTicket(server, pid);
               continue;
            }
            sendPreviewSnapshot(server, sp, true);
         }
      });
   }

   private static void handleSelectCompanion(ServerPlayer player, SelectCompanionPayload payload) {
      MinecraftServer server = player.level().getServer();
      CompanionOwnershipData ownership = CompanionOwnershipData.get(server);
      if (ownership.hasBoundCompanion(player.getUUID()) && ownership.findLoadedCompanion(server, player.getUUID()) != null) {
         CompanionNotify.toastKey(player, -1, "", "toast.sexmod.one_companion_limit", "", CompanionToastPayload.KIND_WARN);
         return;
      }

      String charId = payload.characterId() != null ? payload.characterId().toLowerCase(java.util.Locale.ROOT).trim() : "jenny";
      var holder = ModEntities.all().get(charId);
      EntityType<? extends SceneGirlEntity> type = holder != null ? holder.get() : ModEntities.JENNY.get();

      ServerLevel level = player.serverLevel();
      SceneGirlEntity girl = type.create(level);
      if (girl == null) {
         return;
      }

      float yawRad = player.getYRot() * ((float)Math.PI / 180.0F);
      double sx = player.getX() - Mth.sin(yawRad) * 2.2;
      double sz = player.getZ() + Mth.cos(yawRad) * 2.2;
      double sy = player.getY();
      float facePlayerYaw = Mth.wrapDegrees(player.getYRot() + 180.0F);
      girl.moveTo(sx, sy, sz, facePlayerYaw, 0.0F);
      girl.setYBodyRot(facePlayerYaw);
      girl.setYHeadRot(facePlayerYaw);
      girl.setPersistenceRequired();
      level.addFreshEntity(girl);

      ownership.bindCompanion(player, girl);
      girl.startFollowing(player);
      girl.aiBrain().dialogueController().speakCommandReply(player, "command_follow", girl.commandDialogueKey("followme"), player.getName().getString());
      CompanionNotify.toastKey(player, girl, "toast.sexmod.companion_chosen", girl.getName().getString(), CompanionToastPayload.KIND_SUCCESS);
   }

   private static void handleRequestCompanionPreview(ServerPlayer player, RequestCompanionPreviewPayload payload) {
      MinecraftServer server = player.level().getServer();
      if (!payload.open()) {
         CompanionOwnershipData.get(server).releasePreviewTicket(server, player.getUUID());
         return;
      }
      sendPreviewSnapshot(server, player, true);
   }

   private static void sendPreviewSnapshot(MinecraftServer server, ServerPlayer player, boolean ensureTicket) {
      CompanionOwnershipData ownership = CompanionOwnershipData.get(server);
      GirlEntity girl = ensureTicket
         ? ownership.ensurePreviewLoaded(server, player.getUUID())
         : ownership.findLoadedCompanion(server, player.getUUID());
      CompanionOwnershipData.CompanionRecord rec = ownership.getRecord(player.getUUID());

      if (girl == null) {
         if (rec == null || rec.companionId == null) {
            PacketDistributor.sendToPlayer(player, new SyncCompanionPreviewPayload(
               false, -1, "", "", 0.0, 0.0, 0.0, "", 0, 27, 0, 0, "idle", "none", "", "", false, false, 0.0F, 20.0F, 20.0F
            ));
         } else {
            PacketDistributor.sendToPlayer(player, new SyncCompanionPreviewPayload(
               true, -1, rec.characterId, rec.dimensionId,
               rec.lastPos.getX() + 0.5, rec.lastPos.getY(), rec.lastPos.getZ() + 0.5,
               rec.ownerName, 0, 27, 0, 0, "idle", "none", "", "", false, false, 20.0F, 20.0F, 20.0F
            ));
         }
         return;
      }

      ServerLevel lvl = (ServerLevel)girl.level();
      ownership.updateCompanionLocation(player.getUUID(), girl);
      var backpack = girl.backpackContainer();
      int totalSlots = backpack.getContainerSize();
      int usedSlots = 0;
      int totalItems = 0;
      for (int i = 0; i < totalSlots; i++) {
         var stack = backpack.getItem(i);
         if (!stack.isEmpty()) {
            usedSlots++;
            totalItems += stack.getCount();
         }
      }
      var equip = girl.equipmentContainer();
      int equippedCount = 0;
      for (int i = 0; i < equip.getContainerSize(); i++) {
         if (!equip.getItem(i).isEmpty()) {
            equippedCount++;
         }
      }
      String biomeKey = lvl.getBiome(girl.blockPosition()).unwrapKey().map(k -> k.location().toString()).orElse("");
      String charId = girl.getType().builtInRegistryHolder().key().location().getPath();
      String dimId = lvl.dimension().location().toString();

      PacketDistributor.sendToPlayer(player, new SyncCompanionPreviewPayload(
         true, girl.getId(), charId, dimId,
         girl.getX(), girl.getY(), girl.getZ(),
         girl.ownerName(),
         usedSlots, totalSlots, totalItems, equippedCount,
         girl.aiBrain().context().activeTaskId(),
         girl.resolvedActivity().id(),
         biomeKey,
         girl.assignedHomeName(),
         girl.isStayingAtHome(),
         girl.trackedHasMaster(),
         girl.getHealth(),
         girl.getMaxHealth(),
         girl.trackedHunger()
      ));
   }

   private static void handleGirlCommand(ServerPlayer player, GirlCommandPayload payload) {
      if (!(player.level().getEntity(payload.entityId()) instanceof GirlEntity girl)) {
         CompanionNotify.toastKey(player, -1, "", "toast.sexmod.companion_unavailable", "", CompanionToastPayload.KIND_WARN);
         return;
      }

      if (girl.distanceToSqr(player) > 144.0) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.too_far", girl.getName().getString(), CompanionToastPayload.KIND_WARN);
         return;
      }

      boolean isMenuSignal = "menu_open".equals(payload.commandId()) || "menu_close".equals(payload.commandId());
      if (!isMenuSignal && girl.hasOwner() && !girl.isOwner(player)) {
         CompanionNotify.toastKey(player, girl, "toast.sexmod.not_owner", girl.ownerName(), CompanionToastPayload.KIND_WARN);
         return;
      }

      switch (payload.commandId()) {
         case "action.names.followme":
            if (girl.aiBrain().gatherOrderTask() != null) {
               girl.aiBrain().gatherOrderTask().cancelOrder();
            }
            if (girl.isStayingAtHome()) {
               girl.setStayingAtHome(false);
            }
            girl.startFollowing(player);
            girl.aiBrain().dialogueController().speakCommandReply(player, "command_follow", girl.commandDialogueKey("followme"), player.getName().getString());
            break;
         case "action.names.stopfollowme":
            if (girl.aiBrain().gatherOrderTask() != null) {
               girl.aiBrain().gatherOrderTask().cancelOrder();
            }
            girl.stopFollowing();
            girl.aiBrain().dialogueController().speakCommandReply(player, "command_stop", girl.commandDialogueKey("bye"), "");
            break;
         case "action.names.gohome":
            if (girl.aiBrain().gatherOrderTask() != null) {
               girl.aiBrain().gatherOrderTask().cancelOrder();
            }
            girl.setStayingAtHome(true);
            if (!girl.assignedHomeName().isEmpty()) {
               com.nxrtweetg.sexmod.home.GirlHomeRegion region = com.nxrtweetg.sexmod.home.SexmodHomeData.get(player.serverLevel()).getHome(girl.assignedHomeName());
               if (region != null) {
                  girl.coreState().setHomePos(region.center());
               }
            }
            if (girl.coreState().homePos() == null) {
               girl.aiBrain().dialogueController().speakCommandReply(player, "command_nohome", girl.commandDialogueKey("nohome"), "");
            } else {
               girl.sendHome();
               girl.aiBrain().dialogueController().speakCommandReply(player, "command_home", girl.commandDialogueKey("bye2"), "");
            }
            break;
         case "action.names.stayhome":
            if (girl.aiBrain().gatherOrderTask() != null) {
               girl.aiBrain().gatherOrderTask().cancelOrder();
            }
            boolean staying = !girl.isStayingAtHome();
            girl.setStayingAtHome(staying);
            if (staying) {
               girl.stopFollowing();
               girl.aiBrain().dialogueController().speakCommandReply(player, "command_stay_on", "chat.sexmod.home.staying", "");
            } else {
               girl.aiBrain().dialogueController().speakCommandReply(player, "command_stay_off", "chat.sexmod.home.not_staying", "");
            }
            break;
         case "action.names.setnewhome":
            girl.setHomeHere();
            girl.aiBrain().dialogueController().speakCommandReply(player, "command_home_set", girl.commandDialogueKey("hihi"), "");
            break;
         case "action.names.equipment":
            girl.openEquipmentScreen(player);
            break;
         case "menu_open":
            girl.setInteractingPlayer(player);
            break;
         case "menu_close":
            girl.clearInteractingPlayer(player);
            break;
         case "allie_dismiss_free":
            if (girl instanceof com.nxrtweetg.sexmod.girls.allie.AllieEntity allie) {
               allie.startDismissal(false);
            }
            break;
         case "cmd.sexmod.gather_wood":
         case "cmd.sexmod.gather_stone":
         case "cmd.sexmod.gather_ore":
         case "cmd.sexmod.gather_plants":
         case "cmd.sexmod.gather_flowers":
         case "cmd.sexmod.gather_crops":
         case "cmd.sexmod.gather_food":
            com.nxrtweetg.sexmod.girls.ai.world.GirlGatherOrderTask task = girl.aiBrain().gatherOrderTask();
            com.nxrtweetg.sexmod.girls.ai.world.GirlGatherOrderTask.Kind orderKind =
               com.nxrtweetg.sexmod.girls.ai.world.GirlGatherOrderTask.Kind.fromCommandId(payload.commandId());
            if (task != null && orderKind != null) {
               task.assignOrder(player, orderKind);
            } else {
               String labelKey = payload.commandId().replace("cmd.sexmod.", "gui.sexmod.cmd.");
               girl.aiBrain().dialogueController().speakCommandReply(player, "task_staged", "chat.sexmod.cmd.staged", labelKey);
               CompanionNotify.toastKey(player, girl, "chat.sexmod.cmd.staged", labelKey, CompanionToastPayload.KIND_INFO);
            }
            break;
         default:
            CompanionNotify.toastKey(player, -1, "", "toast.sexmod.unknown_command", "", CompanionToastPayload.KIND_WARN);
      }
   }

   private static void handleRequestCompanionStatus(ServerPlayer player, RequestCompanionStatusPayload payload) {
      ServerLevel level = player.serverLevel();
      GirlEntity girl = level.getEntity(payload.entityId()) instanceof GirlEntity g ? g : null;
      if (girl == null) {
         girl = CompanionOwnershipData.get(level.getServer()).findLoadedCompanion(level.getServer(), player.getUUID());
      }
      if (girl == null) {
         return;
      }
      // Owner has unrestricted remote status access; non-owners stay range-limited
      if (!girl.isOwner(player) && (girl.level() != level || girl.distanceToSqr(player) > 4096.0)) {
         return;
      }
      level = (ServerLevel)girl.level();

      var backpack = girl.backpackContainer();
      int totalSlots = backpack.getContainerSize();
      int usedSlots = 0;
      int totalItems = 0;
      for (int i = 0; i < totalSlots; i++) {
         var stack = backpack.getItem(i);
         if (!stack.isEmpty()) {
            usedSlots++;
            totalItems += stack.getCount();
         }
      }

      var equip = girl.equipmentContainer();
      int equippedCount = 0;
      for (int i = 0; i < equip.getContainerSize(); i++) {
         if (!equip.getItem(i).isEmpty()) {
            equippedCount++;
         }
      }

      String biomeKey = level.getBiome(girl.blockPosition()).unwrapKey()
         .map(k -> k.location().toString())
         .orElse("");

      PacketDistributor.sendToPlayer(player, new SyncCompanionStatusPayload(
         girl.getId(),
         usedSlots,
         totalSlots,
         totalItems,
         equippedCount,
         girl.aiBrain().context().activeTaskId(),
         girl.resolvedActivity().id(),
         biomeKey,
         girl.getBlockX(),
         girl.getBlockY(),
         girl.getBlockZ(),
         girl.assignedHomeName(),
         girl.isStayingAtHome(),
         girl.trackedHasMaster(),
         girl.getHealth(),
         girl.getMaxHealth(),
         girl.trackedHunger()
      ));
   }

   private static void handleHomeAction(ServerPlayer player, HomeActionPayload payload) {
      ServerLevel level = player.serverLevel();
      com.nxrtweetg.sexmod.home.SexmodHomeData homeData = com.nxrtweetg.sexmod.home.SexmodHomeData.get(level);

      switch (payload.action()) {
         case "query" -> {
            PacketDistributor.sendToPlayer(player, new SyncHomesPayload(homeData.getHomesList()));
         }
         case "create" -> {
            if (payload.homeName().isBlank()) {
               CompanionNotify.toastKey(player, -1, "", "chat.sexmod.home.invalid_name", "", CompanionToastPayload.KIND_WARN);
               return;
            }
            com.nxrtweetg.sexmod.home.GirlHomeRegion region = com.nxrtweetg.sexmod.home.GirlHomeRegion.create(
               payload.homeName(),
               level.dimension().location().toString(),
               new net.minecraft.core.BlockPos(payload.x1(), payload.y1(), payload.z1()),
               new net.minecraft.core.BlockPos(payload.x2(), payload.y2(), payload.z2())
            );
            homeData.addHome(region);
            spawnHomeBoundaryParticles(level, region);
            broadcastHomes(level.getServer());
            CompanionNotify.toastKey(player, -1, "", "chat.sexmod.home.created", region.name(), CompanionToastPayload.KIND_SUCCESS);
         }
         case "delete" -> {
            boolean removed = homeData.removeHome(payload.homeName());
            if (removed) {
               broadcastHomes(level.getServer());
               CompanionNotify.toastKey(player, -1, "", "chat.sexmod.home.deleted", payload.homeName(), CompanionToastPayload.KIND_INFO);
            } else {
               CompanionNotify.toastKey(player, -1, "", "chat.sexmod.home.not_found", payload.homeName(), CompanionToastPayload.KIND_WARN);
            }
         }
         case "assign" -> {
            if (level.getEntity(payload.entityId()) instanceof GirlEntity girl) {
               if (girl.hasOwner() && !girl.isOwner(player)) {
                  CompanionNotify.toastKey(player, girl, "toast.sexmod.not_owner", girl.ownerName(), CompanionToastPayload.KIND_WARN);
                  return;
               }
               com.nxrtweetg.sexmod.home.GirlHomeRegion region = homeData.getHome(payload.homeName());
               if (region != null) {
                  girl.setAssignedHomeName(region.name());
                  girl.coreState().setHomePos(region.center());
                  CompanionNotify.dialogueKey(player, girl, "chat.sexmod.home.assigned", region.name());
                  CompanionNotify.toastKey(player, girl, "chat.sexmod.home.assigned", region.name(), CompanionToastPayload.KIND_SUCCESS);
               }
            }
         }
         case "stay" -> {
            if (level.getEntity(payload.entityId()) instanceof GirlEntity girl) {
               if (girl.hasOwner() && !girl.isOwner(player)) {
                  CompanionNotify.toastKey(player, girl, "toast.sexmod.not_owner", girl.ownerName(), CompanionToastPayload.KIND_WARN);
                  return;
               }
               boolean staying = !girl.isStayingAtHome();
               girl.setStayingAtHome(staying);
               if (staying) {
                  girl.stopFollowing();
                  CompanionNotify.dialogueKey(player, girl, "chat.sexmod.home.staying");
               } else {
                  CompanionNotify.dialogueKey(player, girl, "chat.sexmod.home.not_staying");
               }
            }
         }
         case "show_boundary" -> {
            com.nxrtweetg.sexmod.home.GirlHomeRegion region = homeData.getHome(payload.homeName());
            if (region != null) {
               spawnHomeBoundaryParticles(level, region);
            }
         }
         default -> CompanionNotify.toastKey(player, -1, "", "toast.sexmod.unknown_command", "", CompanionToastPayload.KIND_WARN);
      }
   }

   public static void broadcastHomes(net.minecraft.server.MinecraftServer server) {
      java.util.List<com.nxrtweetg.sexmod.home.GirlHomeRegion> homes = com.nxrtweetg.sexmod.home.SexmodHomeData.get(server.overworld()).getHomesList();
      SyncHomesPayload payload = new SyncHomesPayload(homes);
      for (ServerPlayer p : server.getPlayerList().getPlayers()) {
         PacketDistributor.sendToPlayer(p, payload);
      }
   }

   public static void spawnHomeBoundaryParticles(ServerLevel level, com.nxrtweetg.sexmod.home.GirlHomeRegion r) {
      int minX = r.minX();
      int minY = r.minY();
      int minZ = r.minZ();
      int maxX = r.maxX() + 1;
      int maxY = r.maxY() + 1;
      int maxZ = r.maxZ() + 1;

      for (double x = minX; x <= maxX; x += 1.0) {
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x, minY, minZ, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x, minY, maxZ, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x, maxY, minZ, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, x, maxY, maxZ, 1, 0, 0, 0, 0);
      }
      for (double z = minZ; z <= maxZ; z += 1.0) {
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, minX, minY, z, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, maxX, minY, z, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, minX, maxY, z, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, maxX, maxY, z, 1, 0, 0, 0, 0);
      }
      for (double y = minY; y <= maxY; y += 1.0) {
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, minX, y, minZ, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, maxX, y, minZ, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, minX, y, maxZ, 1, 0, 0, 0, 0);
         level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, maxX, y, maxZ, 1, 0, 0, 0, 0);
      }
   }

   /** Kept minimal so callers route through {@link CompanionNotify} HUD bubbles instead of chat. */
   private static void handleStartInteraction(ServerPlayer player, JennyStartInteractionPayload payload) {
      if (player.level().getEntity(payload.entityId()) instanceof SceneGirlEntity girl) {
         if (girl.hasOwner() && !girl.isOwner(player)) {
            CompanionNotify.toastKey(player, girl, "toast.sexmod.not_owner", girl.ownerName(), CompanionToastPayload.KIND_WARN);
            return;
         }
         GirlSceneAction girlsceneaction = GirlSceneAction.fromLegacyId(payload.actionId()).orElse(null);
         if (girlsceneaction == null) {
            if (!girl.tryBeginCustomInteraction(player, payload.actionId())) {
               CompanionNotify.toastKey(player, girl, "toast.sexmod.scene_unavailable", "", CompanionToastPayload.KIND_WARN);
            }
         } else if (!girl.interceptSceneChoice(player, girlsceneaction)) {
            // she is free to answer for herself first: Bia's talk ends in a menu of scenes, and the
            // ordinary path would turn that choice down because the talk still counts as busy
            GirlInteractionService.tryBeginInteraction(player, girl, girlsceneaction);
         }
      } else {
         CompanionNotify.toastKey(player, -1, "", "toast.sexmod.companion_unavailable", "", CompanionToastPayload.KIND_WARN);
      }
   }

   private static void handleSpawnCustomCompanion(ServerPlayer player, SpawnCustomCompanionPayload payload) {
      com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackConfig cfg =
         com.nxrtweetg.sexmod.packs.CustomPackStorage.getPack(payload.packId());
      if (cfg == null || !cfg.enabled || cfg.mode != com.nxrtweetg.sexmod.packs.CustomPackModels.ImportMode.STANDALONE_ENTITY) {
         CompanionNotify.toastKey(player, -1, "", "toast.sexmod.pack_spawn_failed", "", CompanionToastPayload.KIND_WARN);
         return;
      }
      ServerLevel level = (ServerLevel)player.level();
      CompanionOwnershipData ownership = CompanionOwnershipData.get(level);
      if (ownership.hasBoundCompanion(player.getUUID())) {
         if (!payload.replaceExisting()) {
            CompanionNotify.toastKey(player, -1, "", "toast.sexmod.pack_already_has_companion", "", CompanionToastPayload.KIND_WARN);
            return;
         }
         GirlEntity existing = ownership.findLoadedCompanion(level.getServer(), player.getUUID());
         if (existing != null) {
            existing.discard();
         }
      }
      com.nxrtweetg.sexmod.girls.custom.CustomCompanionEntity entity =
         ModEntities.CUSTOM_COMPANION.get().create(level);
      if (entity == null) {
         CompanionNotify.toastKey(player, -1, "", "toast.sexmod.pack_spawn_failed", "", CompanionToastPayload.KIND_WARN);
         return;
      }
      double yawRad = Math.toRadians(player.getYRot());
      double sx = player.getX() - Math.sin(yawRad) * 2.2;
      double sz = player.getZ() + Math.cos(yawRad) * 2.2;
      entity.setPos(sx, player.getY(), sz);
      entity.setYRot(Mth.wrapDegrees(player.getYRot() + 180.0F));
      entity.setYBodyRot(entity.getYRot());
      entity.setYHeadRot(entity.getYRot());
      entity.configureFromPack(cfg);
      level.addFreshEntity(entity);
      ownership.bindCompanion(player, entity);
      CompanionNotify.toastKey(player, entity, "toast.sexmod.pack_spawned", cfg.displayName, CompanionToastPayload.KIND_SUCCESS);
   }

   private static void handleSceneInput(ServerPlayer player, JennySceneInputPayload payload) {
      if (player.level().getEntity(payload.entityId()) instanceof SceneGirlEntity girl) {
         if (girl.hasOwner() && !girl.isOwner(player)) {
            return;
         }
         switch (payload.inputId()) {
            case "thrust":
               girl.applySceneInput(player, false);
               break;
            case "thrust_release":
               girl.applyPaceRelease(player);
               break;
            case "climax":
               girl.applySceneInput(player, true);
               break;
            case "reset":
               girl.forceResetFromOwner(player);
               break;
            case "toggle_freeze":
               girl.toggleSceneFreeze(player);
               break;
            case "scene_forward":
            case "scene_back":
            case "scene_left":
            case "scene_right":
            case "scene_up":
            case "scene_down":
               girl.applySceneTuneInput(player, payload.inputId());
               break;
            default:
               // typed values from the editor arrive as "scene_set:<axis>:<value>"
               if (payload.inputId().startsWith("scene_set:")) {
                  girl.applySceneTuneInput(player, payload.inputId());
               } else if (payload.inputId().startsWith(SceneGirlEntity.KEYFRAME_INPUT_PREFIX)) {
                  // the owning client reporting that its animation reached a structural keyframe;
                  // keyframes only fire client-side, so this is the server's cue to advance the beat
                  girl.applySceneKeyframe(player, payload.inputId().substring(SceneGirlEntity.KEYFRAME_INPUT_PREFIX.length()));
               } else {
                  CompanionNotify.toastKey(player, girl, "toast.sexmod.unknown_command", "", CompanionToastPayload.KIND_WARN);
               }
         }
      }
   }
}
