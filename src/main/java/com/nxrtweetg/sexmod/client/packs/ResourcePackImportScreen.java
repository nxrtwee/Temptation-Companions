package com.nxrtweetg.sexmod.client.packs;

import com.mojang.blaze3d.platform.InputConstants;
import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassEditBox;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassWidgets;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.config.SexmodConfig;
import com.nxrtweetg.sexmod.network.SpawnCustomCompanionPayload;
import com.nxrtweetg.sexmod.packs.CustomPackModels;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedCharacter;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedScene;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportMode;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackConfig;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackInspectionResult;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackKind;
import com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBinding;
import com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBindingMode;
import com.nxrtweetg.sexmod.packs.CustomPackStorage;
import com.nxrtweetg.sexmod.packs.PackZipInspector;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Hybrid local resource-pack importer and manager styled with the shared Ui2D frosted-glass engine
 * and Inter SDF font. Supports drop-folder scanning, async OS file picker, structural scene diff
 * binding, profile replacement, and zero-restart standalone custom companion entities.
 */
@Environment(EnvType.CLIENT)
public final class ResourcePackImportScreen extends Screen {
   private static final int PAD = 10;
   private static final int HEADER_H = 26;
   private static final int FOOTER_H = 26;
   private static final int GAP = 8;

   private final Screen parentScreen;

   private List<ImportedPackConfig> importedPacks = new ArrayList<>();
   private List<File> dropZips = new ArrayList<>();
   private Set<String> importedMd5s = Set.of();

   // Selection & async inspection state
   private boolean editingExisting = false;
   private String selectedExistingPackId = "";
   private File selectedZipFile = null;
   private PackInspectionResult currentInspection = null;
   private String selectedSourceCharId = "";
   private ImportedPackConfig workingConfig = null;
   private String statusMessage = "";
   private int statusColor = UiTheme.TEXT_SECONDARY;
   private boolean isBusy = false;
   private final AtomicBoolean fileDialogOpen = new AtomicBoolean(false);

   // Scrolling
   private float leftScroll = 0.0F;
   private float leftContentH = 0.0F;
   private float rightScroll = 0.0F;
   private float rightContentH = 0.0F;

   // Panel metrics (1:1 pixel coords so UiGlassEditBox hitboxes never drift!)
   private int panelX, panelY, panelW, panelH;
   private int leftX, leftY, leftW, leftH;
   private int rightX, rightY, rightW, rightH;
   private int rightViewTop, rightViewBottom;

   private float openAnim = 0.0F;
   private UiGlassEditBox nameBox;
   private float closeCx, closeCy, closeR = 9.0F;
   private final List<HitRect> globalHits = new ArrayList<>();
   private final List<HitRect> leftHits = new ArrayList<>();
   private final List<HitRect> rightHits = new ArrayList<>();

   public ResourcePackImportScreen(Screen parentScreen) {
      super(Component.literal("Resource Pack Importer"));
      this.parentScreen = parentScreen;
   }

   @Override
   protected void init() {
      this.clearWidgets();
      this.panelW = Math.min(520, Math.max(380, this.width - 14));
      this.panelH = Math.min(306, Math.max(216, this.height - 10));
      this.panelX = (this.width - this.panelW) / 2;
      this.panelY = (this.height - this.panelH) / 2;

      this.leftX = this.panelX + PAD;
      this.leftY = this.panelY + HEADER_H + 4;
      this.leftW = Math.round((this.panelW - PAD * 2 - GAP) * 0.37F);
      this.leftH = this.panelH - HEADER_H - 12;

      this.rightX = this.leftX + this.leftW + GAP;
      this.rightY = this.leftY;
      this.rightW = this.panelW - PAD * 2 - GAP - this.leftW;
      this.rightH = this.leftH;

      this.rightViewTop = this.rightY + 4;
      this.rightViewBottom = this.rightY + this.rightH - FOOTER_H - 4;

      String prevName = this.nameBox != null
         ? this.nameBox.getValue()
         : (this.workingConfig != null ? this.workingConfig.displayName : "");
      this.nameBox = new UiGlassEditBox(this.font, this.rightX + 8, this.rightY + 80, Math.max(80, this.rightW - 16), 17,
         Component.literal(I18n.get("gui.sexmod.packs.name_hint")), 7.4F);
      this.nameBox.setMaxLength(40);
      this.nameBox.setHint(Component.literal(I18n.get("gui.sexmod.packs.name_hint")));
      this.nameBox.setValue(prevName);
      this.nameBox.setResponder(v -> {
         if (this.workingConfig != null) {
            this.workingConfig.displayName = v;
         }
      });
      this.nameBox.setShown(false);
      this.addRenderableWidget(this.nameBox);

      this.refreshLists();
   }

   private void refreshLists() {
      CustomPackStorage.ensureLoaded();
      this.importedPacks = CustomPackStorage.allPacks();
      this.dropZips = CustomPackStorage.listDropFolderZips();
      this.importedMd5s = CustomPackStorage.existingMd5s();
   }

   private void setStatus(String text, int color) {
      this.statusMessage = text != null ? text : "";
      this.statusColor = color;
   }

   private void startInspectZip(File zipFile) {
      if (zipFile == null || !zipFile.isFile()) {
         return;
      }
      this.editingExisting = false;
      this.selectedExistingPackId = "";
      this.selectedZipFile = zipFile;
      this.currentInspection = null;
      this.workingConfig = null;
      this.rightScroll = 0.0F;
      this.isBusy = true;
      this.setStatus(I18n.get("gui.sexmod.packs.analyzing", zipFile.getName()), UiTheme.ACCENT_LAVENDER);

      Set<String> existing = CustomPackStorage.existingMd5s();
      CompletableFuture.supplyAsync(() -> PackZipInspector.inspect(zipFile, existing))
         .whenComplete((result, err) -> {
            if (this.minecraft == null) {
               return;
            }
            this.minecraft.execute(() -> {
               this.isBusy = false;
               if (err != null || result == null) {
                  this.setStatus(I18n.get("gui.sexmod.packs.inspect_failed", err != null ? err.getMessage() : "unknown"), UiTheme.STATUS_WARN);
                  return;
               }
               this.currentInspection = result;
               if (result.packIconPng() != null && result.packIconPng().length > 0) {
                  CustomPackRuntimeLoader.registerPreviewIcon("zip_" + result.md5(), result.packIconPng());
               }
               this.selectedSourceCharId = result.characters().isEmpty() ? "" : result.characters().get(0).sourceCharId();
               this.workingConfig = CustomPackStorage.defaultConfigFor(result, this.selectedSourceCharId);
               if (this.nameBox != null) {
                  this.nameBox.setValue(this.workingConfig.displayName);
               }
               this.rightScroll = 0.0F;
               this.setStatus(I18n.get("gui.sexmod.packs.ready_to_import", result.packTitle()), UiTheme.STATUS_ACTIVE);
            });
         });
   }

   private void selectExistingPack(ImportedPackConfig cfg) {
      this.editingExisting = true;
      this.selectedExistingPackId = cfg.packId;
      this.selectedZipFile = null;
      this.currentInspection = null;
      this.workingConfig = copyConfig(cfg);
      this.rightScroll = 0.0F;
      if (this.nameBox != null) {
         this.nameBox.setValue(this.workingConfig.displayName);
      }
      this.setStatus(I18n.get("gui.sexmod.packs.editing", cfg.displayName), UiTheme.ACCENT_PINK);
   }

   private void switchInspectionCharacter(String sourceCharId) {
      if (this.currentInspection == null || sourceCharId == null || sourceCharId.equalsIgnoreCase(this.selectedSourceCharId)) {
         return;
      }
      this.selectedSourceCharId = sourceCharId;
      this.workingConfig = CustomPackStorage.defaultConfigFor(this.currentInspection, sourceCharId);
      if (this.nameBox != null) {
         this.nameBox.setValue(this.workingConfig.displayName);
      }
      this.rightScroll = 0.0F;
   }

   private void commitSaveOrImport(boolean spawnAfter) {
      if (this.workingConfig == null || this.isBusy) {
         return;
      }
      String trimmedName = this.nameBox != null ? this.nameBox.getValue().trim() : this.workingConfig.displayName.trim();
      if (!trimmedName.isEmpty()) {
         this.workingConfig.displayName = trimmedName;
      }

      if (this.editingExisting) {
         CustomPackStorage.savePackConfig(this.workingConfig);
         CustomPackRuntimeLoader.reloadAll();
         this.refreshLists();
         this.setStatus(I18n.get("gui.sexmod.packs.saved", this.workingConfig.displayName), UiTheme.STATUS_ACTIVE);
         if (spawnAfter && this.workingConfig.mode == ImportMode.STANDALONE_ENTITY) {
            this.sendSpawn(this.workingConfig.packId);
         }
         return;
      }

      if (this.selectedZipFile == null || this.currentInspection == null) {
         return;
      }
      // Make unique packId if user imports multiple characters from a multi-bundle or duplicates intentionally
      ImportedPackConfig cfg = this.workingConfig;
      if (CustomPackStorage.getPack(cfg.packId) != null) {
         cfg.packId = CustomPackStorage.sanitizeId(cfg.displayName) + "_" + Long.toHexString(System.currentTimeMillis() & 0xFFFFL);
         for (SceneBinding sb : cfg.sceneBindings) {
            sb.id = cfg.packId + ":" + sb.sceneGroup;
         }
      }
      File zip = this.selectedZipFile;
      PackInspectionResult insp = this.currentInspection;
      this.isBusy = true;
      this.setStatus(I18n.get("gui.sexmod.packs.importing", cfg.displayName), UiTheme.ACCENT_LAVENDER);

      CompletableFuture.supplyAsync(() -> {
         try {
            return CustomPackStorage.importFromZip(zip, insp, cfg);
         } catch (Exception e) {
            throw new RuntimeException(e);
         }
      }).whenComplete((imported, err) -> {
         if (this.minecraft == null) {
            return;
         }
         this.minecraft.execute(() -> {
            this.isBusy = false;
            if (err != null || imported == null) {
               this.setStatus(I18n.get("gui.sexmod.packs.import_failed", err != null ? err.getMessage() : "unknown"), UiTheme.STATUS_WARN);
               return;
            }
            CustomPackRuntimeLoader.reloadAll();
            this.refreshLists();
            this.editingExisting = true;
            this.selectedExistingPackId = imported.packId;
            this.workingConfig = copyConfig(imported);
            this.setStatus(I18n.get("gui.sexmod.packs.imported_ok", imported.displayName), UiTheme.STATUS_ACTIVE);
            if (spawnAfter && imported.mode == ImportMode.STANDALONE_ENTITY) {
               this.sendSpawn(imported.packId);
            }
         });
      });
   }

   private void sendSpawn(String packId) {
      if (this.minecraft != null && this.minecraft.player != null) {
         ClientPlayNetworking.send(new SpawnCustomCompanionPayload(packId, true));
         this.onClose();
      }
   }

   private void openFileChooserAsync() {
      if (!this.fileDialogOpen.compareAndSet(false, true)) {
         return;
      }
      String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
      if (!os.contains("win")) {
         this.fileDialogOpen.set(false);
         this.openDropFolder();
         this.setStatus(I18n.get("gui.sexmod.packs.picker_fallback"), UiTheme.ACCENT_LAVENDER);
         return;
      }
      this.setStatus(I18n.get("gui.sexmod.packs.picker_waiting"), UiTheme.ACCENT_LAVENDER);
      CompletableFuture.runAsync(() -> {
         String selectedPath = null;
         try {
            String psScript = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8; "
               + "Add-Type -AssemblyName System.Windows.Forms; "
               + "$f=New-Object System.Windows.Forms.OpenFileDialog; "
               + "$f.Filter='Resource Packs (*.zip)|*.zip|All Files (*.*)|*.*'; "
               + "$f.Title='Select Resource Pack ZIP'; "
               + "$f.TopMost=$true; "
               + "if($f.ShowDialog() -eq 'OK'){Write-Output $f.FileName}";
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-STA", "-Command", psScript)
               .redirectErrorStream(true)
               .start();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
               String line;
               while ((line = br.readLine()) != null) {
                  String t = line.trim();
                  if (!t.isEmpty()) {
                     selectedPath = t;
                  }
               }
            }
            p.waitFor();
         } catch (Exception ignored) {
         } finally {
            this.fileDialogOpen.set(false);
         }
         String finalPath = selectedPath;
         if (this.minecraft != null) {
            this.minecraft.execute(() -> {
               if (finalPath != null && !finalPath.isEmpty()) {
                  File chosen = new File(finalPath);
                  if (chosen.isFile()) {
                     this.startInspectZip(chosen);
                  }
               } else {
                  this.setStatus(I18n.get("gui.sexmod.packs.picker_cancelled"), UiTheme.TEXT_MUTED);
               }
            });
         }
      });
   }

   private void openDropFolder() {
      Path dir = CustomPackStorage.dropDir();
      try {
         String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
         if (os.contains("win")) {
            new ProcessBuilder("explorer.exe", dir.toAbsolutePath().toString()).start();
         } else if (os.contains("mac")) {
            new ProcessBuilder("open", dir.toAbsolutePath().toString()).start();
         } else {
            new ProcessBuilder("xdg-open", dir.toAbsolutePath().toString()).start();
         }
      } catch (Exception ignored) {
      }
   }

   @Override
   public void extractTransparentBackground(GuiGraphicsExtractor context) {
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      float delta = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      this.openAnim = Math.min(1.0F, this.openAnim + delta / 5.0F);
      float ease = 1.0F - (float)Math.pow(1.0F - this.openAnim, 3.0);

      int dimAlpha = Math.round(ease * 74.0F);
      ctx.fill(0, 0, this.width, this.height, (dimAlpha << 24) | 0x0A0612);

      float mx = mouseX;
      float my = mouseY;
      this.globalHits.clear();
      this.leftHits.clear();
      this.rightHits.clear();
      if (this.nameBox != null) {
         this.nameBox.setShown(false);
         this.nameBox.setRenderAlpha(ease);
      }

      Ui2D.glassCard(
         ctx, this.panelX, this.panelY, this.panelW, this.panelH, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, ease),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, ease),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, ease),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, ease),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, ease * 0.72F),
         10.0F, 1.2F
      );

      this.drawHeader(ctx, ease, mx, my);
      this.drawLeftColumn(ctx, ease, mx, my);
      this.drawRightColumn(ctx, ease, mx, my);

      super.extractRenderState(ctx, mouseX, mouseY, partialTick);
   }

   private void drawHeader(GuiGraphicsExtractor ctx, float alpha, float mx, float my) {
      float hx = this.panelX + PAD;
      float hy = this.panelY + 7.5F;

      Ui2D.icon(ctx, UiIcons.GRID_SMALL, hx, hy + 1.5F, 11.0F, 11.0F, UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha));
      Ui2D.text(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.packs.title"),
         hx + 15.0F, hy + 0.8F, 9.8F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

      // Right action pills
      this.closeCx = this.panelX + this.panelW - PAD - 8.5F;
      this.closeCy = hy + 7.0F;
      UiGlassWidgets.iconCircleButton(ctx, this.closeCx, this.closeCy, 8.5F, UiIcons.CLOSE, true, alpha, mx, my);

      float rx = this.closeCx - 14.0F;
      float refreshW = 54.0F;
      rx -= refreshW;
      UiGlassWidgets.pillButton(ctx, rx, hy - 0.5F, refreshW, 15.5F, I18n.get("gui.sexmod.packs.refresh"), false, true, alpha, mx, my);
      this.globalHits.add(new HitRect(rx, hy - 0.5F, refreshW, 15.5F, () -> {
         this.refreshLists();
         this.setStatus(I18n.get("gui.sexmod.packs.refreshed", this.dropZips.size()), UiTheme.TEXT_SECONDARY);
      }));

      float folderW = 46.0F;
      rx -= folderW + 4.0F;
      UiGlassWidgets.pillButton(ctx, rx, hy - 0.5F, folderW, 15.5F, I18n.get("gui.sexmod.packs.folder"), false, true, alpha, mx, my);
      this.globalHits.add(new HitRect(rx, hy - 0.5F, folderW, 15.5F, this::openDropFolder));

      float pickW = 82.0F;
      rx -= pickW + 4.0F;
      UiGlassWidgets.pillButton(ctx, rx, hy - 0.5F, pickW, 15.5F, I18n.get("gui.sexmod.packs.choose_file"), true, !this.isBusy, alpha, mx, my);
      this.globalHits.add(new HitRect(rx, hy - 0.5F, pickW, 15.5F, this::openFileChooserAsync));

      // Header divider line
      Ui2D.roundedHorizontalGradient(ctx, this.panelX + PAD, this.panelY + HEADER_H, this.panelW - PAD * 2, 0.8F, 0.4F,
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha * 0.45F),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, alpha * 0.25F));
   }

   private void drawLeftColumn(GuiGraphicsExtractor ctx, float alpha, float mx, float my) {
      Ui2D.roundedRect(ctx, this.leftX, this.leftY, this.leftW, this.leftH, 8.0F, UiTheme.withAlpha(0x46150F20, alpha));
      Ui2D.roundedBorder(ctx, this.leftX, this.leftY, this.leftW, this.leftH, 8.0F, 0.7F, UiTheme.withAlpha(0x32C49AFF, alpha));

      float innerX = this.leftX + 5.0F;
      float innerW = this.leftW - 10.0F;
      int sx0 = this.leftX + 2;
      int sy0 = this.leftY + 2;
      int sx1 = this.leftX + this.leftW - 2;
      int sy1 = this.leftY + this.leftH - 2;

      float maxScroll = Math.max(0.0F, this.leftContentH - (this.leftH - 8.0F));
      this.leftScroll = Math.clamp(this.leftScroll, 0.0F, maxScroll);

      ctx.enableScissor(sx0, sy0, sx1, sy1);
      float curY = this.leftY + 6.0F - this.leftScroll;
      float startY = curY;

      // Section 1: Imported packs
      UiGlassWidgets.sectionHeader(ctx, innerX + 1.0F, curY, innerW - 2.0F,
         I18n.get("gui.sexmod.packs.imported_section", this.importedPacks.size()), alpha);
      curY += 13.5F;

      if (this.importedPacks.isEmpty()) {
         Ui2D.text(ctx, UiFontWeight.REGULAR, I18n.get("gui.sexmod.packs.none_imported"),
            innerX + 2.0F, curY, 6.5F, UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);
         curY += 13.0F;
      } else {
         for (ImportedPackConfig cfg : this.importedPacks) {
            float cardH = 31.0F;
            boolean selected = this.editingExisting && cfg.packId.equals(this.selectedExistingPackId);
            boolean hov = Ui2D.isHovered(mx, my, innerX, curY, innerW, cardH) && my >= sy0 && my <= sy1;
            Ui2D.roundedRect(ctx, innerX, curY, innerW, cardH, 6.0F,
               UiTheme.withAlpha(selected ? 0xA83D2450 : (hov ? 0x802C1E3A : 0x581D1529), alpha));
            Ui2D.roundedBorderHorizontal(ctx, innerX, curY, innerW, cardH, 6.0F, selected ? 1.0F : 0.65F,
               UiTheme.withAlpha(selected ? UiTheme.BORDER_PINK : (hov ? UiTheme.BORDER_LAVENDER : 0x2EC49AFF), alpha),
               UiTheme.withAlpha(selected ? UiTheme.BORDER_LAVENDER : 0x24A684F0, alpha));

            // Thumbnail icon
            CustomPackRuntimeLoader.LoadedPackAssets assets = CustomPackRuntimeLoader.assetsFor(cfg.packId);
            float tx = innerX + 4.0F;
            float ty = curY + 4.5F;
            if (assets != null && assets.iconTextureId() != null) {
               Ui2D.roundedImage(ctx, assets.iconTextureId(), tx, ty, 22.0F, 22.0F, 4.5F, 0.0F, UiTheme.withAlpha(0xFFFFFFFF, alpha));
            } else {
               Ui2D.roundedRect(ctx, tx, ty, 22.0F, 22.0F, 4.5F, UiTheme.withAlpha(0x902D1E3E, alpha));
               Ui2D.icon(ctx, UiIcons.SPARKLE, tx + 5.0F, ty + 5.0F, 12.0F, 12.0F,
                  UiTheme.withAlpha(cfg.enabled ? UiTheme.ACCENT_PINK : UiTheme.TEXT_MUTED, alpha));
            }

            float textX = tx + 26.0F;
            float nameMaxW = innerW - 32.0F - 30.0F;
            String fitName = Ui2D.ellipsis(UiFontWeight.SEMIBOLD, cfg.displayName, 7.1F, Math.max(20.0F, nameMaxW));
            Ui2D.text(ctx, UiFontWeight.SEMIBOLD, fitName, textX, curY + 4.0F, 7.1F,
               UiTheme.withAlpha(cfg.enabled ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED, alpha), false);

            String modeTag = cfg.mode == ImportMode.STANDALONE_ENTITY
               ? I18n.get("gui.sexmod.packs.tag_entity")
               : (cfg.hasModels ? I18n.get("gui.sexmod.packs.tag_profile") : I18n.get("gui.sexmod.packs.tag_scenes"));
            String sub = modeTag + " · " + prettyChar(cfg.targetCharacter);
            Ui2D.text(ctx, UiFontWeight.REGULAR, Ui2D.ellipsis(UiFontWeight.REGULAR, sub, 5.9F, innerW - 36.0F),
               textX, curY + 13.5F, 5.9F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha * 0.9F), false);

            // Mini toggle & delete chips on right top/bottom
            float toggleW = 24.0F;
            float toggleX = innerX + innerW - toggleW - 3.5F;
            float toggleY = curY + 3.5F;
            Ui2D.roundedRect(ctx, toggleX, toggleY, toggleW, 10.5F, 5.25F,
               UiTheme.withAlpha(cfg.enabled ? 0xC83A7A5E : 0xA03B2630, alpha));
            Ui2D.centeredText(ctx, UiFontWeight.BOLD, cfg.enabled ? "ON" : "OFF",
               toggleX + toggleW * 0.5F, toggleY + 2.0F, 5.4F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
            ImportedPackConfig ref = cfg;
            this.leftHits.add(new HitRect(toggleX, toggleY, toggleW, 10.5F, () -> {
               ref.enabled = !ref.enabled;
               CustomPackStorage.savePackConfig(ref);
               CustomPackRuntimeLoader.reloadAll();
               this.refreshLists();
               if (this.editingExisting && ref.packId.equals(this.selectedExistingPackId) && this.workingConfig != null) {
                  this.workingConfig.enabled = ref.enabled;
               }
            }));

            // Delete chip
            float delX = innerX + innerW - 14.0F;
            float delY = curY + 17.0F;
            boolean delHov = Ui2D.isHovered(mx, my, delX, delY, 10.5F, 10.5F) && my >= sy0 && my <= sy1;
            Ui2D.roundedRect(ctx, delX, delY, 10.5F, 10.5F, 5.25F,
               UiTheme.withAlpha(delHov ? 0xD07D2D46 : 0x70261924, alpha));
            Ui2D.icon(ctx, UiIcons.CLOSE, delX + 2.6F, delY + 2.6F, 5.3F, 5.3F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));
            this.leftHits.add(new HitRect(delX, delY, 10.5F, 10.5F, () -> {
               CustomPackStorage.deletePack(ref.packId);
               CustomPackRuntimeLoader.reloadAll();
               if (this.editingExisting && ref.packId.equals(this.selectedExistingPackId)) {
                  this.editingExisting = false;
                  this.workingConfig = null;
               }
               this.refreshLists();
               this.setStatus(I18n.get("gui.sexmod.packs.deleted", ref.displayName), UiTheme.TEXT_SECONDARY);
            }));

            // Quick Spawn chip for standalone entities
            if (cfg.mode == ImportMode.STANDALONE_ENTITY && cfg.enabled) {
               float spW = 28.0F;
               float spX = delX - spW - 2.5F;
               float spY = curY + 17.0F;
               Ui2D.roundedRect(ctx, spX, spY, spW, 10.5F, 5.25F, UiTheme.withAlpha(0xB85F3478, alpha));
               Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, I18n.get("gui.sexmod.packs.spawn_short"),
                  spX + spW * 0.5F, spY + 2.0F, 5.3F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
               this.leftHits.add(new HitRect(spX, spY, spW, 10.5F, () -> this.sendSpawn(ref.packId)));
            }

            // Card click -> edit
            this.leftHits.add(new HitRect(innerX, curY, innerW - 28.0F, cardH, () -> this.selectExistingPack(ref)));
            curY += cardH + 3.5F;
         }
      }

      curY += 5.0F;
      // Section 2: Available ZIPs in config/temptation_companions/packs/
      UiGlassWidgets.sectionHeader(ctx, innerX + 1.0F, curY, innerW - 2.0F,
         I18n.get("gui.sexmod.packs.folder_section", this.dropZips.size()), alpha);
      curY += 13.5F;

      if (this.dropZips.isEmpty()) {
         Ui2D.text(ctx, UiFontWeight.REGULAR, I18n.get("gui.sexmod.packs.folder_empty"),
            innerX + 2.0F, curY, 6.2F, UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);
         curY += 14.0F;
      } else {
         for (File zip : this.dropZips) {
            float rowH = 19.0F;
            boolean sel = !this.editingExisting && this.selectedZipFile != null && zip.equals(this.selectedZipFile);
            boolean hov = Ui2D.isHovered(mx, my, innerX, curY, innerW, rowH) && my >= sy0 && my <= sy1;
            Ui2D.roundedRect(ctx, innerX, curY, innerW, rowH, 5.0F,
               UiTheme.withAlpha(sel ? 0x9C3D2450 : (hov ? 0x762A1E38 : 0x481B1424), alpha));
            Ui2D.roundedBorder(ctx, innerX, curY, innerW, rowH, 5.0F, 0.65F,
               UiTheme.withAlpha(sel ? UiTheme.BORDER_PINK : (hov ? 0x60C49AFF : 0x24FFFFFF), alpha));
            String display = zip.getName();
            boolean already = this.importedMd5s.contains(fileMd5Quick(zip));
            // Reserve space if already imported badge is shown (simple name/filename match fallback handled cleanly below)
            String fit = Ui2D.ellipsis(UiFontWeight.MEDIUM, display, 6.6F, innerW - (already ? 34.0F : 14.0F));
            Ui2D.text(ctx, UiFontWeight.MEDIUM, fit, innerX + 6.0F, curY + 5.6F, 6.6F,
               UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
            if (already) {
               drawChip(ctx, innerX + innerW - 24.0F, curY + 4.2F, "✓", 0xA82E6650, alpha);
            }
            File ref = zip;
            this.leftHits.add(new HitRect(innerX, curY, innerW, rowH, () -> this.startInspectZip(ref)));
            curY += rowH + 3.0F;
         }
      }

      this.leftContentH = curY - startY + 8.0F;
      ctx.disableScissor();
      drawScrollbar(ctx, this.leftX + this.leftW - 3.0F, this.leftY + 4.0F, this.leftH - 8.0F, this.leftScroll, this.leftContentH, alpha);
   }

   private void drawRightColumn(GuiGraphicsExtractor ctx, float alpha, float mx, float my) {
      Ui2D.roundedRect(ctx, this.rightX, this.rightY, this.rightW, this.rightH, 8.0F, UiTheme.withAlpha(0x46150F20, alpha));
      Ui2D.roundedBorder(ctx, this.rightX, this.rightY, this.rightW, this.rightH, 8.0F, 0.7F, UiTheme.withAlpha(0x32C49AFF, alpha));

      float innerX = this.rightX + 8.0F;
      float innerW = this.rightW - 16.0F;

      if (this.isBusy) {
         Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, this.statusMessage,
            this.rightX + this.rightW * 0.5F, this.rightY + this.rightH * 0.5F - 6.0F, 8.0F,
            UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha), true);
         return;
      }

      if (this.workingConfig == null) {
         float cy = this.rightY + this.rightH * 0.5F - 14.0F;
         Ui2D.icon(ctx, UiIcons.GRID_SMALL, this.rightX + this.rightW * 0.5F - 10.0F, cy - 16.0F, 20.0F, 20.0F,
            UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha * 0.65F));
         Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, I18n.get("gui.sexmod.packs.empty_title"),
            this.rightX + this.rightW * 0.5F, cy + 8.0F, 8.2F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);
         String hint = I18n.get("gui.sexmod.packs.empty_hint");
         Ui2D.centeredText(ctx, UiFontWeight.REGULAR, Ui2D.ellipsis(UiFontWeight.REGULAR, hint, 6.6F, innerW - 8.0F),
            this.rightX + this.rightW * 0.5F, cy + 21.0F, 6.6F, UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);
         this.drawFooterBar(ctx, alpha, mx, my);
         return;
      }

      float viewH = Math.max(40.0F, this.rightViewBottom - this.rightViewTop);
      float maxScroll = Math.max(0.0F, this.rightContentH - viewH);
      this.rightScroll = Math.clamp(this.rightScroll, 0.0F, maxScroll);

      ctx.enableScissor(this.rightX + 2, this.rightViewTop, this.rightX + this.rightW - 2, this.rightViewBottom);
      float curY = this.rightViewTop + 4.0F - this.rightScroll;
      float startY = curY;

      ImportedPackConfig cfg = this.workingConfig;

      // 1. Top summary card with pack.png thumbnail (compact so scene rows peek cleanly on 854x480)
      float sumH = 38.0F;
      Ui2D.roundedRect(ctx, innerX, curY, innerW, sumH, 6.5F, UiTheme.withAlpha(0x6C211730, alpha));
      Ui2D.roundedBorderHorizontal(ctx, innerX, curY, innerW, sumH, 6.5F, 0.75F,
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha * 0.45F),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha * 0.4F));

      Identifier iconTex = null;
      if (this.editingExisting) {
         CustomPackRuntimeLoader.LoadedPackAssets assets = CustomPackRuntimeLoader.assetsFor(cfg.packId);
         if (assets != null) {
            iconTex = assets.iconTextureId();
         }
      } else if (this.currentInspection != null && this.currentInspection.packIconPng() != null) {
         iconTex = CustomPackRuntimeLoader.registerPreviewIcon("zip_" + this.currentInspection.md5(), this.currentInspection.packIconPng());
      }
      if (iconTex != null) {
         Ui2D.roundedImage(ctx, iconTex, innerX + 5.0F, curY + 4.5F, 29.0F, 29.0F, 5.5F, 0.0F, UiTheme.withAlpha(0xFFFFFFFF, alpha));
      } else {
         Ui2D.roundedRect(ctx, innerX + 5.0F, curY + 4.5F, 29.0F, 29.0F, 5.5F, UiTheme.withAlpha(0x902D1E3E, alpha));
         Ui2D.icon(ctx, UiIcons.SPARKLE, innerX + 12.0F, curY + 11.5F, 15.0F, 15.0F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, alpha));
      }

      float tx = innerX + 40.0F;
      float tw = innerW - 45.0F;
      String title = this.currentInspection != null ? this.currentInspection.packTitle() : cfg.displayName;
      Ui2D.text(ctx, UiFontWeight.BOLD, Ui2D.ellipsis(UiFontWeight.BOLD, title, 8.2F, tw - 56.0F),
         tx, curY + 4.0F, 8.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

      String kindLabel = this.currentInspection != null
         ? kindLabel(this.currentInspection.kind())
         : (cfg.mode == ImportMode.STANDALONE_ENTITY ? I18n.get("gui.sexmod.packs.tag_entity") : I18n.get("gui.sexmod.packs.tag_profile"));
      float kw = Ui2D.textWidth(UiFontWeight.BOLD, kindLabel, 5.4F) + 8.0F;
      Ui2D.roundedRect(ctx, innerX + innerW - kw - 5.0F, curY + 4.0F, kw, 10.5F, 5.25F, UiTheme.withAlpha(0xB8472A66, alpha));
      Ui2D.centeredText(ctx, UiFontWeight.BOLD, kindLabel, innerX + innerW - kw * 0.5F - 5.0F, curY + 6.0F, 5.4F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);

      Ui2D.text(ctx, UiFontWeight.REGULAR, Ui2D.ellipsis(UiFontWeight.REGULAR, cfg.sourceFileName, 5.8F, tw),
         tx, curY + 14.5F, 5.8F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);

      // Feature micro-chips
      float fx = tx;
      float fy = curY + 23.5F;
      if (cfg.hasModels) {
         fx += drawChip(ctx, fx, fy, cfg.hasNude && cfg.hasDressed ? "GEO D+N" : "GEO", 0x90462D60, alpha) + 3.0F;
      }
      if (cfg.hasCustomTexture) {
         fx += drawChip(ctx, fx, fy, "TEX", 0x90315268, alpha) + 3.0F;
      }
      if (cfg.hasCustomAnims) {
         fx += drawChip(ctx, fx, fy, "ANIM", 0x905F3256, alpha) + 3.0F;
      }
      if (cfg.hasCustomSounds) {
         fx += drawChip(ctx, fx, fy, "SFX", 0x904D482A, alpha) + 3.0F;
      }
      curY += sumH + 4.0F;

      // 2. Warnings chips (wrapping)
      if (!cfg.warnings.isEmpty()) {
         float wx = innerX;
         for (String warn : cfg.warnings) {
            String label = warningLabel(warn);
            float cw = Ui2D.textWidth(UiFontWeight.SEMIBOLD, label, 5.5F) + 8.0F;
            if (wx + cw > innerX + innerW && wx > innerX) {
               wx = innerX;
               curY += 12.5F;
            }
            int bg = CustomPackModels.WARN_OBFUSCATED_ZIP.equals(warn) || CustomPackModels.WARN_NESTED_PATH_FIXED.equals(warn)
               ? 0xA0304F62 : 0xA86B3A26;
            drawChip(ctx, wx, curY, label, bg, alpha);
            wx += cw + 3.0F;
         }
         curY += 14.5F;
      }

      // 3. Multi-character selector (only when inspecting a bundle with >1 characters)
      if (!this.editingExisting && this.currentInspection != null && this.currentInspection.characters().size() > 1) {
         Ui2D.text(ctx, UiFontWeight.SEMIBOLD, I18n.get("gui.sexmod.packs.bundle_chars"),
            innerX, curY, 6.4F, UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha), false);
         curY += 9.5F;
         float cx = innerX;
         for (DetectedCharacter dc : this.currentInspection.characters()) {
            String label = prettyChar(dc.sourceCharId());
            float bw = Math.max(40.0F, Ui2D.textWidth(UiFontWeight.SEMIBOLD, label, 6.4F) + 18.0F);
            if (cx + bw > innerX + innerW && cx > innerX) {
               cx = innerX;
               curY += 17.5F;
            }
            boolean active = dc.sourceCharId().equalsIgnoreCase(this.selectedSourceCharId);
            UiGlassWidgets.togglePill(ctx, cx, curY, bw, 15.0F, label, active, alpha, mx, my);
            String id = dc.sourceCharId();
            this.rightHits.add(new HitRect(cx, curY, bw, 15.0F, () -> this.switchInspectionCharacter(id)));
            cx += bw + 4.0F;
         }
         curY += 19.0F;
      }

      // 4. Hybrid mode toggle (PROFILE_REPLACE vs STANDALONE_ENTITY)
      if (cfg.hasModels) {
         float halfW = (innerW - 5.0F) * 0.5F;
         UiGlassWidgets.togglePill(ctx, innerX, curY, halfW, 17.0F,
            I18n.get("gui.sexmod.packs.mode_profile"), cfg.mode == ImportMode.PROFILE_REPLACE, alpha, mx, my);
         this.rightHits.add(new HitRect(innerX, curY, halfW, 17.0F, () -> cfg.mode = ImportMode.PROFILE_REPLACE));

         UiGlassWidgets.togglePill(ctx, innerX + halfW + 5.0F, curY, halfW, 17.0F,
            I18n.get("gui.sexmod.packs.mode_entity"), cfg.mode == ImportMode.STANDALONE_ENTITY, alpha, mx, my);
         this.rightHits.add(new HitRect(innerX + halfW + 5.0F, curY, halfW, 17.0F, () -> cfg.mode = ImportMode.STANDALONE_ENTITY));
         curY += 21.0F;
      }

      // 5. Display name EditBox (compact inline row so more scenes fit above the fold!)
      float nameLabelW = Math.min(82.0F, innerW * 0.34F);
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, Ui2D.ellipsis(UiFontWeight.SEMIBOLD, I18n.get("gui.sexmod.packs.name_label"), 6.2F, nameLabelW),
         innerX, curY + 4.5F, 6.2F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);
      if (this.nameBox != null) {
         boolean boxVisible = curY >= this.rightViewTop - 2 && curY + 16 <= this.rightViewBottom + 2;
         this.nameBox.setX(Math.round(innerX + nameLabelW + 4.0F));
         this.nameBox.setY(Math.round(curY));
         this.nameBox.setWidth(Math.round(innerW - nameLabelW - 4.0F));
         this.nameBox.setHeight(16);
         this.nameBox.setShown(boxVisible);
      }
      curY += 19.5F;

      // 6. Target character / Base animation archetype selector
      String targetTitle = cfg.mode == ImportMode.STANDALONE_ENTITY
         ? I18n.get("gui.sexmod.packs.base_archetype")
         : I18n.get("gui.sexmod.packs.target_char");
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, targetTitle,
         innerX, curY + 4.0F, 6.5F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);

      float ctrlW = Math.min(126.0F, innerW * 0.56F);
      float ctrlX = innerX + innerW - ctrlW;
      String curChar = cfg.mode == ImportMode.STANDALONE_ENTITY ? cfg.baseAnimArchetype : cfg.targetCharacter;
      UiGlassWidgets.miniChip(ctx, ctrlX, curY, 18.0F, 16.0F, "<", true, alpha, mx, my);
      this.rightHits.add(new HitRect(ctrlX, curY, 18.0F, 16.0F, () -> this.cycleChar(cfg, -1)));
      UiGlassWidgets.pillButton(ctx, ctrlX + 20.0F, curY, ctrlW - 40.0F, 16.0F, prettyChar(curChar), false, true, alpha, mx, my);
      this.rightHits.add(new HitRect(ctrlX + 20.0F, curY, ctrlW - 40.0F, 16.0F, () -> this.cycleChar(cfg, 1)));
      UiGlassWidgets.miniChip(ctx, ctrlX + ctrlW - 18.0F, curY, 18.0F, 16.0F, ">", true, alpha, mx, my);
      this.rightHits.add(new HitRect(ctrlX + ctrlW - 18.0F, curY, 18.0F, 16.0F, () -> this.cycleChar(cfg, 1)));
      curY += 22.0F;

      // 7. Structural Scene Detection List
      UiGlassWidgets.sectionHeader(ctx, innerX, curY, innerW,
         I18n.get("gui.sexmod.packs.scenes_section", cfg.sceneBindings.size()), alpha);
      curY += 13.5F;

      if (cfg.sceneBindings.isEmpty()) {
         Ui2D.text(ctx, UiFontWeight.REGULAR, I18n.get("gui.sexmod.packs.no_scenes"),
            innerX + 2.0F, curY, 6.4F, UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);
         curY += 14.0F;
      } else {
         for (SceneBinding sb : cfg.sceneBindings) {
            float rowH = 27.0F;
            Ui2D.roundedRect(ctx, innerX, curY, innerW, rowH, 5.5F, UiTheme.withAlpha(0x5A1C1528, alpha));
            Ui2D.roundedBorder(ctx, innerX, curY, innerW, rowH, 5.5F, 0.65F,
               UiTheme.withAlpha(sb.mode == SceneBindingMode.IGNORE ? 0x24FFFFFF : 0x56C49AFF, alpha));

            DetectedScene ds = this.findDetectedScene(sb.sceneGroup);
            String badge = ds == null
               ? I18n.get("gui.sexmod.packs.scene_custom")
               : (ds.newCount() > 0 ? I18n.get("gui.sexmod.packs.scene_new")
                  : (ds.reworkedCount() > 0 ? I18n.get("gui.sexmod.packs.scene_reworked")
                     : I18n.get("gui.sexmod.packs.scene_minor")));
            int badgeCol = ds != null && ds.newCount() > 0 ? 0xB830685A
               : (ds != null && ds.reworkedCount() > 0 ? 0xB86A3B7A : 0xA03B3D5E);

            float bw = drawChip(ctx, innerX + 4.5F, curY + 4.0F, badge, badgeCol, alpha);
            String titleFit = Ui2D.ellipsis(UiFontWeight.SEMIBOLD, sb.displayName, 6.8F, innerW - bw - 102.0F);
            Ui2D.text(ctx, UiFontWeight.SEMIBOLD, titleFit, innerX + 8.0F + bw, curY + 4.2F, 6.8F,
               UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);

            // Structural metrics (Δpose° and duration timer sync)
            String meta = sb.sourceNamespace + "." + sb.sceneGroup;
            if (ds != null && (ds.maxPoseDelta() > 0.0F || ds.maxDurationDeltaSec() > 0.0F)) {
               meta += String.format(Locale.ROOT, " · Δ%.0f° · Δ%.2fs", ds.maxPoseDelta(), ds.maxDurationDeltaSec());
            }
            Ui2D.text(ctx, UiFontWeight.REGULAR, Ui2D.ellipsis(UiFontWeight.REGULAR, meta, 5.6F, innerW - 102.0F),
               innerX + 5.0F, curY + 15.8F, 5.6F, UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);

            // Mode cycle chip: IGNORE / REPLACE / ADD_SEPARATE
            float mW = 46.0F;
            float tW = 42.0F;
            float mX = innerX + innerW - mW - tW - 7.5F;
            float tX = innerX + innerW - tW - 4.0F;
            String mLabel = switch (sb.mode) {
               case IGNORE -> I18n.get("gui.sexmod.packs.bind_ignore");
               case REPLACE -> I18n.get("gui.sexmod.packs.bind_replace");
               case ADD_SEPARATE -> I18n.get("gui.sexmod.packs.bind_separate");
            };
            UiGlassWidgets.miniChip(ctx, mX, curY + 5.5F, mW, 16.0F, mLabel, true, alpha, mx, my);
            this.rightHits.add(new HitRect(mX, curY + 5.5F, mW, 16.0F, () -> {
               SceneBindingMode[] vals = SceneBindingMode.values();
               sb.mode = vals[(sb.mode.ordinal() + 1) % vals.length];
            }));

            // Target chip: specific char OR "all" (All Scenes for All Girls)
            String tLabel = "all".equalsIgnoreCase(sb.targetCharacter)
               ? I18n.get("gui.sexmod.packs.target_all")
               : prettyChar(sb.targetCharacter);
            UiGlassWidgets.miniChip(ctx, tX, curY + 5.5F, tW, 16.0F,
               Ui2D.ellipsis(UiFontWeight.SEMIBOLD, tLabel, 5.8F, tW - 6.0F), sb.mode != SceneBindingMode.IGNORE, alpha, mx, my);
            this.rightHits.add(new HitRect(tX, curY + 5.5F, tW, 16.0F, () -> this.cycleSceneTarget(sb)));

            curY += rowH + 3.5F;
         }
      }

      this.rightContentH = curY - startY + 6.0F;
      ctx.disableScissor();
      drawScrollbar(ctx, this.rightX + this.rightW - 3.0F, this.rightViewTop, viewH, this.rightScroll, this.rightContentH, alpha);
      this.drawFooterBar(ctx, alpha, mx, my);
   }

   private void drawFooterBar(GuiGraphicsExtractor ctx, float alpha, float mx, float my) {
      if (this.workingConfig == null && this.statusMessage.isEmpty()) {
         return;
      }
      float fy = this.rightY + this.rightH - FOOTER_H;
      Ui2D.roundedHorizontalGradient(ctx, this.rightX + 8.0F, fy, this.rightW - 16.0F, 0.8F, 0.4F,
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha * 0.4F),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, alpha * 0.2F));

      float btnY = fy + 5.0F;
      float btnH = 16.5F;
      float rx = this.rightX + this.rightW - 8.0F;

      if (this.workingConfig != null) {
         String primary = this.editingExisting ? I18n.get("gui.sexmod.packs.save") : I18n.get("gui.sexmod.packs.import_btn");
         float pw = 76.0F;
         rx -= pw;
         UiGlassWidgets.pillButton(ctx, rx, btnY, pw, btnH, primary, true, !this.isBusy, alpha, mx, my);
         this.globalHits.add(new HitRect(rx, btnY, pw, btnH, () -> this.commitSaveOrImport(false)));

         if (this.workingConfig.mode == ImportMode.STANDALONE_ENTITY) {
            float sw = 68.0F;
            rx -= sw + 5.0F;
            UiGlassWidgets.pillButton(ctx, rx, btnY, sw, btnH,
               this.editingExisting ? I18n.get("gui.sexmod.packs.spawn_btn") : I18n.get("gui.sexmod.packs.import_spawn"),
               false, !this.isBusy, alpha, mx, my);
            this.globalHits.add(new HitRect(rx, btnY, sw, btnH, () -> this.commitSaveOrImport(true)));
         }
      }

      if (!this.statusMessage.isEmpty()) {
         float maxMsgW = Math.max(40.0F, rx - (this.rightX + 12.0F));
         String fit = Ui2D.ellipsis(UiFontWeight.MEDIUM, this.statusMessage, 6.2F, maxMsgW);
         Ui2D.text(ctx, UiFontWeight.MEDIUM, fit, this.rightX + 9.0F, btnY + 4.5F, 6.2F,
            UiTheme.withAlpha(this.statusColor, alpha), false);
      }
   }

   private void cycleChar(ImportedPackConfig cfg, int delta) {
      List<String> chars = SexmodConfig.ALL_CHARACTERS;
      String cur = cfg.mode == ImportMode.STANDALONE_ENTITY ? cfg.baseAnimArchetype : cfg.targetCharacter;
      int idx = chars.indexOf(PackZipInspector.canonicalCharId(cur));
      if (idx < 0) {
         idx = 0;
      }
      String next = chars.get(Math.floorMod(idx + delta, chars.size()));
      if (cfg.mode == ImportMode.STANDALONE_ENTITY) {
         cfg.baseAnimArchetype = next;
      } else {
         cfg.targetCharacter = next;
      }
   }

   private void cycleSceneTarget(SceneBinding sb) {
      List<String> options = new ArrayList<>();
      options.add("all");
      options.addAll(SexmodConfig.ALL_CHARACTERS);
      int idx = options.indexOf(sb.targetCharacter.toLowerCase(Locale.ROOT));
      if (idx < 0) {
         idx = 0;
      }
      sb.targetCharacter = options.get((idx + 1) % options.size());
   }

   private DetectedScene findDetectedScene(String sceneGroup) {
      if (this.currentInspection == null) {
         return null;
      }
      for (DetectedScene ds : this.currentInspection.scenes()) {
         if (ds.sceneGroup().equals(sceneGroup)) {
            return ds;
         }
      }
      return null;
   }

   private String fileMd5Quick(File zip) {
      String name = zip.getName();
      for (ImportedPackConfig cfg : this.importedPacks) {
         if (name.equalsIgnoreCase(cfg.sourceFileName) && cfg.sourceMd5 != null && !cfg.sourceMd5.isEmpty()) {
            return cfg.sourceMd5;
         }
      }
      return "";
   }

   private static float drawChip(GuiGraphicsExtractor ctx, float x, float y, String text, int bg, float alpha) {
      float w = Ui2D.textWidth(UiFontWeight.SEMIBOLD, text, 5.5F) + 8.0F;
      Ui2D.roundedRect(ctx, x, y, w, 10.5F, 5.25F, UiTheme.withAlpha(bg, alpha));
      Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, text, x + w * 0.5F, y + 2.0F, 5.5F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
      return w;
   }

   private static void drawScrollbar(GuiGraphicsExtractor ctx, float x, float y, float viewH, float scroll, float contentH, float alpha) {
      if (contentH <= viewH + 1.0F) {
         return;
      }
      float thumbH = Math.max(14.0F, viewH * (viewH / contentH));
      float ratio = scroll / Math.max(1.0F, contentH - viewH);
      float thumbY = y + ratio * (viewH - thumbH);
      Ui2D.roundedRect(ctx, x, thumbY, 2.0F, thumbH, 1.0F, UiTheme.withAlpha(0x88C49AFF, alpha));
   }

   private static String prettyChar(String id) {
      if (id == null || id.isEmpty()) {
         return "Jenny";
      }
      if ("all".equalsIgnoreCase(id)) {
         return I18n.get("gui.sexmod.packs.target_all");
      }
      String norm = PackZipInspector.canonicalCharId(id);
      return Character.toUpperCase(norm.charAt(0)) + norm.substring(1);
   }

   private static String kindLabel(PackKind kind) {
      return switch (kind) {
         case SKIN_ONLY -> I18n.get("gui.sexmod.packs.kind_skin");
         case MODEL_AND_SCENES -> I18n.get("gui.sexmod.packs.kind_model_scenes");
         case SCENES_ONLY -> I18n.get("gui.sexmod.packs.kind_scenes");
         case MULTI_BUNDLE -> I18n.get("gui.sexmod.packs.kind_bundle");
         case SOUNDS_ONLY -> I18n.get("gui.sexmod.packs.kind_sounds");
      };
   }

   private static String warningLabel(String code) {
      String key = "gui.sexmod.packs.warn." + code;
      return net.minecraft.locale.Language.getInstance().has(key) ? I18n.get(key) : code;
   }

   private static ImportedPackConfig copyConfig(ImportedPackConfig src) {
      ImportedPackConfig c = new ImportedPackConfig();
      c.packId = src.packId;
      c.displayName = src.displayName;
      c.sourceMd5 = src.sourceMd5;
      c.sourceFileName = src.sourceFileName;
      c.sourceCharacterId = src.sourceCharacterId;
      c.mode = src.mode;
      c.targetCharacter = src.targetCharacter;
      c.baseAnimArchetype = src.baseAnimArchetype;
      c.hasModels = src.hasModels;
      c.hasDressed = src.hasDressed;
      c.hasNude = src.hasNude;
      c.hasCustomTexture = src.hasCustomTexture;
      c.hasCustomAnims = src.hasCustomAnims;
      c.hasCustomSounds = src.hasCustomSounds;
      c.hasPackIcon = src.hasPackIcon;
      c.enabled = src.enabled;
      c.modelSlotFiles = new ArrayList<>(src.modelSlotFiles);
      c.dressedModelFile = src.dressedModelFile;
      c.nudeModelFile = src.nudeModelFile;
      c.textureFile = src.textureFile;
      c.animationFile = src.animationFile;
      c.animationNamespace = src.animationNamespace;
      c.warnings = new ArrayList<>(src.warnings);
      c.importedAtEpochMs = src.importedAtEpochMs;
      for (SceneBinding sb : src.sceneBindings) {
         c.sceneBindings.add(new SceneBinding(
            sb.id, sb.sceneGroup, sb.sourceNamespace, sb.matchedActionId, sb.mode,
            sb.targetCharacter, sb.displayName, sb.takeDurationsSec, sb.takeKeys
         ));
      }
      return c;
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (!(event.button() == 0)) {
         return super.mouseClicked(event, doubleClick);
      }
      double mx = event.x();
      double my = event.y();

      if (UiGlassWidgets.circleHovered(mx, my, this.closeCx, this.closeCy, this.closeR)) {
         this.onClose();
         return true;
      }

      // Let EditBox handle clicks directly first when visible
      if (this.nameBox != null && this.nameBox.isShown() && this.nameBox.isMouseOver(mx, my)) {
         this.setFocused(this.nameBox);
         return super.mouseClicked(event, doubleClick);
      }

      for (HitRect h : this.globalHits) {
         if (Ui2D.isHovered(mx, my, h.x, h.y, h.w, h.h)) {
            h.onClick.run();
            return true;
         }
      }
      if (Ui2D.isHovered(mx, my, this.leftX, this.leftY, this.leftW, this.leftH)) {
         for (HitRect h : this.leftHits) {
            if (Ui2D.isHovered(mx, my, h.x, h.y, h.w, h.h)) {
               h.onClick.run();
               return true;
            }
         }
      }
      if (Ui2D.isHovered(mx, my, this.rightX, this.rightViewTop, this.rightW, this.rightViewBottom - this.rightViewTop)) {
         for (HitRect h : this.rightHits) {
            if (Ui2D.isHovered(mx, my, h.x, h.y, h.w, h.h)) {
               h.onClick.run();
               return true;
            }
         }
      }
      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (verticalAmount != 0.0) {
         float step = (float)(-verticalAmount * 20.0);
         if (Ui2D.isHovered(mouseX, mouseY, this.leftX, this.leftY, this.leftW, this.leftH)) {
            this.leftScroll = Math.clamp(this.leftScroll + step, 0.0F, Math.max(0.0F, this.leftContentH - (this.leftH - 8.0F)));
            return true;
         }
         if (Ui2D.isHovered(mouseX, mouseY, this.rightX, this.rightY, this.rightW, this.rightH)) {
            float viewH = Math.max(40.0F, this.rightViewBottom - this.rightViewTop);
            this.rightScroll = Math.clamp(this.rightScroll + step, 0.0F, Math.max(0.0F, this.rightContentH - viewH));
            return true;
         }
      }
      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == InputConstants.KEY_ESCAPE) {
         this.onClose();
         return true;
      }
      return super.keyPressed(event);
   }

   @Override
   public void onClose() {
      if (this.minecraft != null) {
         this.minecraft.gui.setScreen(this.parentScreen);
      }
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public boolean isInGameUi() {
      return true;
   }

   private record HitRect(float x, float y, float w, float h, Runnable onClick) {
   }
}
