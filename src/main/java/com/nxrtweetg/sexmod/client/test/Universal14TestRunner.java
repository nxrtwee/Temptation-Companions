package com.nxrtweetg.sexmod.client.test;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.client.GirlHornyMeter;
import com.nxrtweetg.sexmod.client.GirlHornyMeterHud;
import com.nxrtweetg.sexmod.client.GirlHomeSettingsScreen;
import com.nxrtweetg.sexmod.client.GirlInteractionScreen;
import com.nxrtweetg.sexmod.client.GirlSceneControlScreen;
import com.nxrtweetg.sexmod.client.GirlSettingsScreen;
import com.nxrtweetg.sexmod.client.packs.CustomPackRuntimeLoader;
import com.nxrtweetg.sexmod.client.packs.ResourcePackImportScreen;
import com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud;
import com.nxrtweetg.sexmod.client.ui.hud.GirlToastHud;
import com.nxrtweetg.sexmod.client.ui.screen.CompanionWelcomeScreen;
import com.nxrtweetg.sexmod.client.ui.screen.GirlStatusScreen;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.config.SexmodConfig;
import com.nxrtweetg.sexmod.data.CompanionOwnershipData;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.custom.CustomCompanionEntity;
import com.nxrtweetg.sexmod.girls.ai.dialogue.DialogueLibrary;
import com.nxrtweetg.sexmod.home.GirlHomeRegion;
import com.nxrtweetg.sexmod.home.SexmodHomeData;
import com.nxrtweetg.sexmod.network.CompanionToastPayload;
import com.nxrtweetg.sexmod.network.SpawnCustomCompanionPayload;
import com.nxrtweetg.sexmod.packs.CustomPackModels;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportMode;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackConfig;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackInspectionResult;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackKind;
import com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBinding;
import com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBindingMode;
import com.nxrtweetg.sexmod.packs.CustomPackStorage;
import com.nxrtweetg.sexmod.packs.PackZipInspector;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Reusable universal 1.4 verification suite (assertions + visual screenshots).
 * Strictly dormant unless {@code verify_14.flag} exists in the game run directory.
 */
@OnlyIn(Dist.CLIENT)
public final class Universal14TestRunner {
   private static int step = 0;
   private static int wait = 0;
   private static int busyTimeout = 0;
   private static int passed = 0;
   private static int failed = 0;
   private static boolean startedWorld = false;
   private static boolean forceHudOverlay = false;
   private static ResourcePackImportScreen importScreen;
   private static ImportedPackConfig imported2B;

   private Universal14TestRunner() {
   }

   public static void init() {
      if (!new File("verify_14.flag").exists()) {
         return;
      }
      SexmodMod.LOGGER.info("[AUTO14] Universal 1.4 verification suite ARMED!");
      NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick(Minecraft.getInstance()));
      NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post event) -> {
         if (!forceHudOverlay) {
            return;
         }
         try {
            setPrivateStatic(GirlHornyMeterHud.class, "readyAnim", 1.0F);
            setPrivateStatic(GirlHornyMeterHud.class, "shiftPressAnim", 1.0F);
            setPrivateStatic(GirlHornyMeterHud.class, "spacePressAnim", 0.0F);
         } catch (Exception ignored) {
         }
         GirlHornyMeter.show(true);
         GirlHornyMeter.setSlideIn(1.0F);
         GirlHornyMeter.reset();
         GirlHornyMeter.add(1.0);
         GirlHornyMeter.setDisplayedFill(1.0);
         GirlHornyMeterHud.render(event.getGuiGraphics(), event.getPartialTick());
      });
   }

   private static void check(String name, boolean cond, String detail) {
      if (cond) {
         passed++;
         SexmodMod.LOGGER.info("[AUTO14] PASS: {} ({})", name, detail);
      } else {
         failed++;
         SexmodMod.LOGGER.error("[AUTO14] FAIL: {} ({})", name, detail);
      }
   }

   private static void tick(Minecraft mc) {
      if (!startedWorld && mc.screen instanceof TitleScreen title) {
         startedWorld = true;
         String ver = net.minecraft.SharedConstants.getCurrentVersion().getName().replaceAll("[^a-zA-Z0-9_]", "_");
         String worldName = "auto14_" + ver;
         File saves = new File(mc.gameDirectory, "saves");
         if (new File(saves, worldName).isDirectory()) {
            SexmodMod.LOGGER.info("[AUTO14] Opening existing version world '{}'...", worldName);
            mc.createWorldOpenFlows().openWorld(worldName, () -> {});
         } else {
            SexmodMod.LOGGER.info("[AUTO14] Creating fresh flat test world '{}'...", worldName);
            var settings = new net.minecraft.world.level.LevelSettings(
               worldName,
               net.minecraft.world.level.GameType.CREATIVE,
               false,
               net.minecraft.world.Difficulty.PEACEFUL,
               true,
               new net.minecraft.world.level.GameRules(),
               net.minecraft.world.level.WorldDataConfiguration.DEFAULT
            );
            mc.createWorldOpenFlows().createFreshLevel(
               worldName,
               settings,
               net.minecraft.world.level.levelgen.WorldOptions.defaultWithRandomSeed(),
               registries -> {
                  var flatHolder = registries.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                     .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT);
                  return flatHolder.value().createWorldDimensions();
               },
               title
            );
         }
         return;
      }
      if (mc.level == null || mc.player == null) {
         return;
      }
      if (wait > 0) {
         wait--;
         return;
      }
      if (importScreen != null && isBusy(importScreen) && busyTimeout > 0) {
         busyTimeout--;
         return;
      }

      try {
         switch (step) {
            case 0 -> {
               runStaticAssertions();
               runServerAssertions(mc);
               importTestPacks();
               mc.setScreen(new CompanionWelcomeScreen());
               wait = 18;
               step = 1;
            }
            case 1 -> {
               snap(mc, "u14_01_welcome.png");
               mc.setScreen(new GirlSettingsScreen());
               wait = 10;
               step = 2;
            }
            case 2 -> {
               snap(mc, "u14_02_settings.png");
               mc.setScreen(new GirlHomeSettingsScreen(null, null));
               wait = 10;
               step = 3;
            }
            case 3 -> {
               snap(mc, "u14_03_home_settings.png");
               mc.setScreen(new GirlSceneControlScreen());
               wait = 10;
               step = 4;
            }
            case 4 -> {
               snap(mc, "u14_07_scene_ctrl.png");
               importScreen = new ResourcePackImportScreen(null);
               mc.setScreen(importScreen);
               File mika = new File(rpDir(), "Hatsune Mika.zip");
               if (mika.isFile()) {
                  callInspect(importScreen, mika);
                  busyTimeout = 100;
               }
               wait = 14;
               step = 5;
            }
            case 5 -> {
               snap(mc, "u14_08_packs_mika.png");
               File nier = new File(rpDir(), "nier_automata_2.zip");
               if (nier.isFile()) {
                  callInspect(importScreen, nier);
                  busyTimeout = 260;
               }
               wait = 14;
               step = 6;
            }
            case 6 -> {
               snap(mc, "u14_09_packs_nier.png");
               importScreen = null;
               mc.setScreen(null);
               if (imported2B != null) {
                  PacketDistributor.sendToServer(new SpawnCustomCompanionPayload(imported2B.packId, true));
               }
               wait = 20;
               step = 7;
            }
            case 7 -> {
               CustomCompanionEntity cc = findOwnedCustom(mc);
               check("custom_companion_spawn", cc != null && "2B".equals(cc.getName().getString()),
                  cc != null ? ("name=" + cc.getName().getString() + ", packId=" + cc.customPackId()) : "not found");
               if (cc != null) {
                  double yawRad = Math.toRadians(cc.getYRot());
                  double px = cc.getX() - Math.sin(yawRad) * 2.4;
                  double pz = cc.getZ() + Math.cos(yawRad) * 2.4;
                  mc.player.setPos(px, cc.getY(), pz);
                  mc.player.setYRot((float)(Math.toDegrees(Math.atan2(cc.getZ() - pz, cc.getX() - px)) - 90.0));
                  mc.player.setXRot(-2.0F);
               }
               wait = 10;
               step = 8;
            }
            case 8 -> {
               snap(mc, "u14_11_2b_world.png");
               CustomCompanionEntity cc = findOwnedCustom(mc);
               if (cc != null) {
                  mc.setScreen(new GirlInteractionScreen(cc));
               }
               wait = 10;
               step = 9;
            }
            case 9 -> {
               snap(mc, "u14_04_interaction_closed.png");
               CustomCompanionEntity cc = findOwnedCustom(mc);
               if (cc != null) {
                  SexmodConfig.setAllScenesEnabled(true);
                  GirlInteractionScreen gis = new GirlInteractionScreen(cc);
                  mc.setScreen(gis);
                  Method sw = GirlInteractionScreen.class.getDeclaredMethod("switchTab", Class.forName(GirlInteractionScreen.class.getName() + "$Tab"));
                  sw.setAccessible(true);
                  Class<?> tabCls = Class.forName(GirlInteractionScreen.class.getName() + "$Tab");
                  sw.invoke(gis, Enum.valueOf((Class<Enum>)tabCls, "SCENES"));
                  Field pg = GirlInteractionScreen.class.getDeclaredField("scenePage");
                  pg.setAccessible(true);
                  pg.setInt(gis, 99);
               }
               wait = 12;
               step = 10;
            }
            case 10 -> {
               snap(mc, "u14_05_interaction_scenes_custom.png");
               SexmodConfig.setAllScenesEnabled(false);
               CustomCompanionEntity cc = findOwnedCustom(mc);
               if (cc != null) {
                  mc.setScreen(new GirlStatusScreen(cc, null));
               }
               wait = 10;
               step = 11;
            }
            case 11 -> {
               snap(mc, "u14_06_status.png");
               mc.setScreen(null);
               forceHudOverlay = true;
               GirlDialogueHud.push(1, "2B", false, "Готова к проверке всех систем!", 200);
               GirlDialogueHud.push(0, mc.player.getName().getString(), true, "Отлично, смотрим HUD!", 200);
               GirlToastHud.push("2B", "Тестовое уведомление 1.4", CompanionToastPayload.KIND_SUCCESS);
               wait = 16;
               step = 12;
            }
            case 12 -> {
               snap(mc, "u14_10_hud_combo.png");
               forceHudOverlay = false;
               GirlHornyMeter.hide();
               GirlDialogueHud.clear();
               GirlToastHud.clear();
               SexmodMod.LOGGER.info("[AUTO14] SUMMARY: {}/{} PASSED, {} FAILED", passed, passed + failed, failed);
               wait = 4;
               step = 13;
            }
            case 13 -> {
               step = 99;
               mc.stop();
            }
         }
      } catch (Throwable t) {
         failed++;
         SexmodMod.LOGGER.error("[AUTO14] EXCEPTION at step " + step, t);
         SexmodMod.LOGGER.info("[AUTO14] SUMMARY: {}/{} PASSED, {} FAILED", passed, passed + failed, failed);
         step = 99;
         mc.stop();
      }
   }

   private static void runStaticAssertions() {
      // 1. All 13 dialogue banks exist
      int banksOk = 0;
      for (String ch : SexmodConfig.ALL_CHARACTERS) {
         if (DialogueLibrary.hasAmbientPack(ch)) {
            banksOk++;
         }
      }
      check("dialogue_banks_13", banksOk == 13, banksOk + "/13");

      // 2. Localization keys present
      Language lang = Language.getInstance();
      String[] keys = {
         "gui.sexmod.hud.shift_hint", "gui.sexmod.hud.space_hint",
         "gui.sexmod.packs.title", "gui.sexmod.scene_ctrl.title",
         "gui.sexmod.welcome.title", "settings.sexmod.import_packs"
      };
      int keysOk = 0;
      for (String k : keys) {
         if (lang.has(k)) {
            keysOk++;
         }
      }
      check("lang_keys_core", keysOk == keys.length, keysOk + "/" + keys.length);

      // 3. UiIcons colon safety (prevents IdentifierException on ADD_SEPARATE custom scenes!)
      check("uiicons_custom_safe", UiIcons.optionalScenePreview("custom:wheelbarrow:sitting") == null, "null safe");

      // 4. PackZipInspector on all 20 RP/ archives if present
      File rp = rpDir();
      if (rp.isDirectory()) {
         File[] zips = rp.listFiles((d, n) -> n.toLowerCase().endsWith(".zip"));
         if (zips != null && zips.length > 0) {
            Arrays.sort(zips, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            Set<String> seen = new HashSet<>();
            int ok = 0, obf = 0;
            boolean wbOk = false, nierOk = false, dupOk = false, missingNudeOk = false;
            for (File z : zips) {
               PackInspectionResult r = PackZipInspector.inspect(z, seen);
               seen.add(r.md5());
               if (!r.warnings().contains(CustomPackModels.WARN_PARSE_ERROR)) {
                  ok++;
               }
               if (r.obfuscatedZipHeaders()) {
                  obf++;
               }
               if (z.getName().equalsIgnoreCase("Wheelbarrow.zip")) {
                  wbOk = r.kind() == PackKind.SCENES_ONLY
                     && r.warnings().contains(CustomPackModels.WARN_BOM_STRIPPED)
                     && r.warnings().contains(CustomPackModels.WARN_NESTED_PATH_FIXED);
               }
               if (z.getName().equalsIgnoreCase("nier_automata_2.zip")) {
                  nierOk = r.kind() == PackKind.MULTI_BUNDLE && r.characters().size() == 4;
                  if (r.packIconPng() != null) {
                     byte[] safe = CustomPackStorage.ensureRgbaPng(r.packIconPng());
                     check("nier_icon_rgba_png", safe != null && CustomPackStorage.isValidPngSignature(safe),
                        safe != null ? (safe.length + "B") : "null");
                  }
               }
               if (r.warnings().contains(CustomPackModels.WARN_DUPLICATE_PACK)) {
                  dupOk = true;
               }
               if (z.getName().equalsIgnoreCase("Jenny_Shirt_and_Short.zip")) {
                  missingNudeOk = r.warnings().contains(CustomPackModels.WARN_MISSING_NUDE);
               }
            }
            check("rp_20_parse_ok", ok == zips.length, ok + "/" + zips.length + ", obf=" + obf);
            check("rp_edge_cases", wbOk && nierOk && dupOk && missingNudeOk,
               "wb=" + wbOk + " nier=" + nierOk + " dup=" + dupOk + " noNude=" + missingNudeOk);
         }
      }
   }

   private static void runServerAssertions(Minecraft mc) {
      MinecraftServer server = mc.getSingleplayerServer();
      if (server == null) {
         check("integrated_server", false, "null");
         return;
      }
      server.execute(() -> {
         try {
            ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
            if (sp == null) {
               return;
            }
            ServerLevel lvl = sp.serverLevel();
            // Spawn temp Jenny to test ownership, follow/stop-follow persistence, and strip state
            GirlEntity girl = ModEntities.JENNY.get().create(lvl);
            if (girl == null) {
               check("spawn_temp_jenny", false, "create null");
               return;
            }
            girl.moveTo(sp.getX() + 6.0, sp.getY(), sp.getZ(), 0.0F, 0.0F);
            lvl.addFreshEntity(girl);
            CompanionOwnershipData ownership = CompanionOwnershipData.get(server);
            ownership.bindCompanion(sp, girl);
            check("ownership_bound", girl.hasOwner() && girl.isOwner(sp) && ownership.hasCompletedOnboarding(sp.getUUID()),
               "owner=" + girl.ownerName());

            girl.startFollowing(sp);
            girl.stopFollowing();
            check("stop_follow_keeps_owner", girl.hasOwner() && girl.isOwner(sp), "still bound after stopFollowing");

            // Home storage setup sanity check
            BlockPos chestPos = sp.blockPosition().offset(4, 0, 4);
            lvl.setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
            ChestBlockEntity chest = lvl.getBlockEntity(chestPos) instanceof ChestBlockEntity c ? c : null;
            GirlHomeRegion reg = GirlHomeRegion.create("auto14_home", lvl.dimension().location().toString(),
               chestPos.offset(-2, -2, -2), chestPos.offset(2, 2, 2));
            SexmodHomeData.get(lvl).addHome(reg);
            girl.setAssignedHomeName("auto14_home");
            girl.backpackContainer().setItem(0, new ItemStack(Items.OAK_LOG, 32));
            girl.backpackContainer().setItem(1, new ItemStack(Items.IRON_PICKAXE, 1));
            var foundChest = com.nxrtweetg.sexmod.girls.ai.world.WorldScanner.findNearestStorageInHome(lvl, reg, girl.blockPosition(), girl.aiBrain().context());
            check("home_storage_scan", chest != null && foundChest != null,
               foundChest != null ? foundChest.getBlockPos().toShortString() : "null");
            // Cleanup temp home, chest, and temp girl
            SexmodHomeData.get(lvl).removeHome("auto14_home");
            lvl.setBlockAndUpdate(chestPos, Blocks.AIR.defaultBlockState());
            girl.discard();
         } catch (Throwable t) {
            check("server_assertions", false, t.toString());
         }
      });
   }

   private static void importTestPacks() {
      File rp = rpDir();
      File f2b = new File(rp, "2B.zip");
      File fwb = new File(rp, "Wheelbarrow.zip");
      if (!f2b.isFile() || !fwb.isFile()) {
         return;
      }
      try {
         PackInspectionResult r2b = PackZipInspector.inspect(f2b, Set.of());
         ImportedPackConfig c2b = CustomPackStorage.defaultConfigFor(r2b, "jenny");
         c2b.mode = ImportMode.STANDALONE_ENTITY;
         c2b.displayName = "2B";
         c2b.baseAnimArchetype = "jenny";
         imported2B = CustomPackStorage.importFromZip(f2b, r2b, c2b);

         PackInspectionResult rwb = PackZipInspector.inspect(fwb, Set.of());
         ImportedPackConfig cwb = CustomPackStorage.defaultConfigFor(rwb, "");
         cwb.displayName = "Wheelbarrow";
         for (SceneBinding sb : cwb.sceneBindings) {
            if (sb.sceneGroup.contains("sitting")) {
               sb.mode = SceneBindingMode.ADD_SEPARATE;
               sb.targetCharacter = "all";
               sb.displayName = "Wheelbarrow";
            }
         }
         CustomPackStorage.importFromZip(fwb, rwb, cwb);
         CustomPackRuntimeLoader.reloadAll();
         Integer wbDur = CustomPackStorage.overrideDurationTicks("jenny", imported2B.packId, "sitting_fast");
         check("pack_duration_sync", wbDur != null && wbDur == 29, "sitting_fast=" + wbDur + "t");
      } catch (Throwable t) {
         check("pack_import", false, t.toString());
      }
   }

   private static File rpDir() {
      File local = new File("../RP");
      return local.isDirectory() ? local : new File("RP");
   }

   private static String findTestWorld(Minecraft mc) {
      File saves = new File(mc.gameDirectory, "saves");
      if (new File(saves, "TestWorld").isDirectory()) {
         return "TestWorld";
      }
      File[] dirs = saves.listFiles(File::isDirectory);
      return (dirs != null && dirs.length > 0) ? dirs[0].getName() : "TestWorld";
   }

   private static CustomCompanionEntity findOwnedCustom(Minecraft mc) {
      for (Entity e : mc.level.entitiesForRendering()) {
         if (e instanceof CustomCompanionEntity cc && cc.isOwner(mc.player)) {
            return cc;
         }
      }
      return null;
   }

   private static boolean isBusy(ResourcePackImportScreen screen) {
      try {
         Field f = ResourcePackImportScreen.class.getDeclaredField("isBusy");
         f.setAccessible(true);
         return f.getBoolean(screen);
      } catch (Exception e) {
         return false;
      }
   }

   private static void setPrivateStatic(Class<?> cls, String name, float val) throws Exception {
      Field f = cls.getDeclaredField(name);
      f.setAccessible(true);
      f.setFloat(null, val);
   }

   private static void callInspect(ResourcePackImportScreen screen, File f) throws Exception {
      Method m = ResourcePackImportScreen.class.getDeclaredMethod("startInspectZip", File.class);
      m.setAccessible(true);
      m.invoke(screen, f);
   }

   private static void snap(Minecraft mc, String fileName) {
      Screenshot.grab(mc.gameDirectory, fileName, mc.getMainRenderTarget(), msg ->
         SexmodMod.LOGGER.info("[AUTO14] Captured {}", fileName));
   }
}
