package com.nxrtweetg.sexmod.packs;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedCharacter;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedGeoSlot;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedScene;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedTake;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportMode;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackConfig;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackManifest;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackInspectionResult;
import com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBinding;
import com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBindingMode;
import java.awt.image.BufferedImage;
import java.awt.image.IndexColorModel;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Manages local user-imported resource packs under {@code <gameDir>/config/temptation_companions/}:
 * <ul>
 *   <li>{@code packs/} — drop folder scanned automatically by the import UI.</li>
 *   <li>{@code imported/<packId>/} — normalized assets (BOM stripped, indexed PNGs converted to RGBA,
 *       nested legacy paths flattened) plus {@code meta.json}.</li>
 *   <li>{@code manifest.json} — enabled/disabled pack list, modes, custom names &amp; scene bindings.</li>
 * </ul>
 */
public final class CustomPackStorage {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
   private static final Path BASE_DIR = FabricLoader.getInstance().getConfigDir().resolve("temptation_companions");
   private static final Path DROP_DIR = BASE_DIR.resolve("packs");
   private static final Path IMPORTED_DIR = BASE_DIR.resolve("imported");
   private static final Path MANIFEST_FILE = BASE_DIR.resolve("manifest.json");

   private static final Map<String, ImportedPackConfig> PACKS = new LinkedHashMap<>();
   private static boolean loaded;

   private CustomPackStorage() {
   }

   public static Path baseDir() {
      return BASE_DIR;
   }

   public static Path dropDir() {
      try {
         Files.createDirectories(DROP_DIR);
      } catch (Exception ignored) {
      }
      return DROP_DIR;
   }

   public static Path importedDir(String packId) {
      return IMPORTED_DIR.resolve(packId);
   }

   public static synchronized void ensureLoaded() {
      if (loaded) {
         return;
      }
      loaded = true;
      reloadManifest();
   }

   public static synchronized void reloadManifest() {
      PACKS.clear();
      try {
         Files.createDirectories(DROP_DIR);
         Files.createDirectories(IMPORTED_DIR);
         if (!Files.exists(MANIFEST_FILE)) {
            return;
         }
         String json = Files.readString(MANIFEST_FILE, StandardCharsets.UTF_8);
         ImportedPackManifest manifest = GSON.fromJson(json, ImportedPackManifest.class);
         if (manifest != null && manifest.packs != null) {
            for (ImportedPackConfig cfg : manifest.packs) {
               if (cfg != null && cfg.packId != null && !cfg.packId.isEmpty()) {
                  PACKS.put(cfg.packId, cfg);
               }
            }
         }
         SexmodMod.LOGGER.info("CustomPackStorage: loaded {} imported packs", PACKS.size());
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackStorage: failed to load manifest", e);
      }
   }

   private static synchronized void saveManifest() {
      try {
         Files.createDirectories(BASE_DIR);
         ImportedPackManifest manifest = new ImportedPackManifest();
         manifest.packs.addAll(PACKS.values());
         Files.writeString(MANIFEST_FILE, GSON.toJson(manifest), StandardCharsets.UTF_8);
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackStorage: failed to save manifest", e);
      }
   }

   public static synchronized List<ImportedPackConfig> allPacks() {
      ensureLoaded();
      return new ArrayList<>(PACKS.values());
   }

   public static synchronized ImportedPackConfig getPack(String packId) {
      ensureLoaded();
      return packId != null ? PACKS.get(packId) : null;
   }

   public static synchronized List<ImportedPackConfig> standalonePacks() {
      ensureLoaded();
      List<ImportedPackConfig> out = new ArrayList<>();
      for (ImportedPackConfig cfg : PACKS.values()) {
         if (cfg.enabled && cfg.mode == ImportMode.STANDALONE_ENTITY && cfg.hasModels) {
            out.add(cfg);
         }
      }
      return out;
   }

   /** Returns the newest enabled PROFILE_REPLACE pack targeting {@code charId}, or null. */
   public static synchronized ImportedPackConfig activeProfileFor(String charId) {
      ensureLoaded();
      if (charId == null || charId.isEmpty()) {
         return null;
      }
      String norm = PackZipInspector.canonicalCharId(charId);
      ImportedPackConfig found = null;
      for (ImportedPackConfig cfg : PACKS.values()) {
         if (cfg.enabled && cfg.mode == ImportMode.PROFILE_REPLACE && cfg.hasModels
            && norm.equals(PackZipInspector.canonicalCharId(cfg.targetCharacter))) {
            found = cfg;
         }
      }
      return found;
   }

   /** Returns all active scene bindings (REPLACE or ADD_SEPARATE) applicable to {@code charId} or {@code customPackId}. */
   public static synchronized List<SceneBinding> activeSceneBindingsFor(String charId, boolean includeAllGirls) {
      return activeSceneBindingsFor(charId, "", includeAllGirls);
   }

   /** Returns all active scene bindings applicable to {@code charId} (and any owned by {@code customPackId}). */
   public static synchronized List<SceneBinding> activeSceneBindingsFor(String charId, String customPackId, boolean includeAllGirls) {
      ensureLoaded();
      String norm = PackZipInspector.canonicalCharId(charId);
      List<SceneBinding> out = new ArrayList<>();
      for (ImportedPackConfig cfg : PACKS.values()) {
         if (!cfg.enabled) {
            continue;
         }
         boolean ownsPack = customPackId != null && !customPackId.isEmpty() && customPackId.equals(cfg.packId);
         for (SceneBinding sb : cfg.sceneBindings) {
            if (sb.mode == SceneBindingMode.IGNORE) {
               continue;
            }
            boolean isAll = "all".equalsIgnoreCase(sb.targetCharacter);
            boolean matchesChar = norm.equals(PackZipInspector.canonicalCharId(sb.targetCharacter));
            if (ownsPack || matchesChar || (includeAllGirls && isAll)) {
               out.add(sb);
            }
         }
      }
      return out;
   }

   /** Finds an enabled {@link SceneBinding} by its unique ID across all imported packs. */
   public static synchronized SceneBinding findEnabledSceneBinding(String bindingId) {
      ensureLoaded();
      if (bindingId == null || bindingId.isEmpty()) {
         return null;
      }
      for (ImportedPackConfig cfg : PACKS.values()) {
         if (!cfg.enabled) {
            continue;
         }
         for (SceneBinding sb : cfg.sceneBindings) {
            if (sb.mode != SceneBindingMode.IGNORE && bindingId.equals(sb.id)) {
               return sb;
            }
         }
      }
      return null;
   }

   /**
    * Finds the imported pack's animation duration override in ticks (for scene timer sync!).
    * Checks standalone pack first (when {@code customPackId} is non-empty), then active profile
    * or scene replacement bindings targeting {@code charId}.
    */
   public static synchronized Integer overrideDurationTicks(String charId, String customPackId, String suffix) {
      ensureLoaded();
      if (suffix == null || suffix.isEmpty()) {
         return null;
      }
      String lowSuffix = suffix.toLowerCase(Locale.ROOT);
      if (customPackId != null && !customPackId.isEmpty()) {
         ImportedPackConfig direct = PACKS.get(customPackId);
         Integer t = lookupDurationInPack(direct, lowSuffix);
         if (t != null) {
            return t;
         }
      }
      ImportedPackConfig prof = activeProfileFor(charId);
      Integer t = lookupDurationInPack(prof, lowSuffix);
      if (t != null) {
         return t;
      }
      String norm = PackZipInspector.canonicalCharId(charId);
      for (ImportedPackConfig cfg : PACKS.values()) {
         if (!cfg.enabled) {
            continue;
         }
         for (SceneBinding sb : cfg.sceneBindings) {
            if (sb.mode == SceneBindingMode.IGNORE) {
               continue;
            }
            if (norm.equals(PackZipInspector.canonicalCharId(sb.targetCharacter)) || "all".equalsIgnoreCase(sb.targetCharacter)) {
               for (Map.Entry<String, Float> de : sb.takeDurationsSec.entrySet()) {
                  String key = de.getKey().toLowerCase(Locale.ROOT);
                  if ((key.equals(lowSuffix) || key.endsWith("." + lowSuffix)) && de.getValue() != null && de.getValue() > 0.0F) {
                     return Math.max(1, Math.round(de.getValue() * 20.0F));
                  }
               }
            }
         }
      }
      return null;
   }

   private static Integer lookupDurationInPack(ImportedPackConfig cfg, String lowSuffix) {
      if (cfg == null || !cfg.enabled) {
         return null;
      }
      for (SceneBinding sb : cfg.sceneBindings) {
         if (sb.mode == SceneBindingMode.IGNORE) {
            continue;
         }
         for (Map.Entry<String, Float> de : sb.takeDurationsSec.entrySet()) {
            String key = de.getKey().toLowerCase(Locale.ROOT);
            if ((key.equals(lowSuffix) || key.endsWith("." + lowSuffix)) && de.getValue() != null && de.getValue() > 0.0F) {
               return Math.max(1, Math.round(de.getValue() * 20.0F));
            }
         }
      }
      return null;
   }

   public static synchronized Set<String> existingMd5s() {
      ensureLoaded();
      Set<String> set = new LinkedHashSet<>();
      for (ImportedPackConfig cfg : PACKS.values()) {
         if (cfg.sourceMd5 != null && !cfg.sourceMd5.isEmpty()) {
            set.add(cfg.sourceMd5);
         }
      }
      return set;
   }

   public static List<File> listDropFolderZips() {
      List<File> out = new ArrayList<>();
      File dir = dropDir().toFile();
      File[] files = dir.listFiles((d, name) -> name.toLowerCase(Locale.ROOT).endsWith(".zip"));
      if (files != null) {
         java.util.Arrays.sort(files, java.util.Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
         java.util.Collections.addAll(out, files);
      }
      return out;
   }

   public static String sanitizeId(String raw) {
      String s = raw == null ? "pack" : raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", "");
      if (s.isEmpty()) {
         s = "pack";
      }
      return s.length() > 36 ? s.substring(0, 36) : s;
   }

   /**
    * Builds a clean default config from an inspection result for one selected character (or scene-only pack).
    */
   public static ImportedPackConfig defaultConfigFor(PackInspectionResult res, String selectedSourceCharId) {
      ImportedPackConfig cfg = new ImportedPackConfig();
      DetectedCharacter ch = null;
      if (selectedSourceCharId != null && !selectedSourceCharId.isEmpty()) {
         for (DetectedCharacter dc : res.characters()) {
            if (dc.sourceCharId().equalsIgnoreCase(selectedSourceCharId)) {
               ch = dc;
               break;
            }
         }
      }
      if (ch == null && !res.characters().isEmpty()) {
         ch = res.characters().get(0);
      }

      String baseName = ch != null
         ? (res.characters().size() > 1 ? humanizeScene(ch.sourceCharId()) + " · " + res.packTitle() : ch.displayNameGuess())
         : res.packTitle();
      cfg.displayName = baseName;
      String suffix = res.md5().length() >= 6 ? "_" + res.md5().substring(0, 6) : "";
      cfg.packId = sanitizeId(baseName + (ch != null ? "_" + ch.sourceCharId() : "")) + suffix;
      cfg.sourceMd5 = res.md5();
      cfg.sourceFileName = res.fileName();
      cfg.sourceCharacterId = ch != null ? ch.sourceCharId() : "";
      cfg.targetCharacter = ch != null ? ch.sourceCharId() : "all";
      cfg.baseAnimArchetype = ch != null ? ch.sourceCharId() : "jenny";
      cfg.mode = ImportMode.PROFILE_REPLACE;
      cfg.hasModels = ch != null && !ch.geoSlots().isEmpty();
      cfg.hasDressed = ch != null && ch.hasDressed();
      cfg.hasNude = ch != null && ch.hasNude();
      cfg.hasCustomTexture = ch != null && ch.primaryTextureZipPath() != null;
      cfg.hasCustomAnims = !res.animationZipPaths().isEmpty();
      cfg.hasCustomSounds = !res.soundZipPaths().isEmpty();
      cfg.hasPackIcon = res.packIconPng() != null && res.packIconPng().length > 0;
      cfg.warnings = new ArrayList<>(res.warnings());
      cfg.enabled = true;

      for (DetectedScene sc : res.notableScenes()) {
         String ownerChar = PackZipInspector.canonicalCharId(sc.ownerNamespace());
         if (ch != null && !ownerChar.equals(ch.sourceCharId()) && res.characters().size() > 1) {
            continue;
         }
         Map<String, Float> durs = new LinkedHashMap<>();
         List<String> keys = new ArrayList<>();
         for (DetectedTake t : sc.takes()) {
            keys.add(t.animKey());
            if (t.durationSec() > 0.0F) {
               durs.put(t.suffix(), t.durationSec());
            }
         }
         SceneBindingMode defaultMode = sc.hasNotableChange() ? SceneBindingMode.REPLACE : SceneBindingMode.IGNORE;
         String target = cfg.hasModels ? cfg.targetCharacter : ownerChar;
         cfg.sceneBindings.add(new SceneBinding(
            cfg.packId + ":" + sc.sceneGroup(),
            sc.sceneGroup(),
            sc.ownerNamespace(),
            sc.matchedBaseAction(),
            defaultMode,
            target,
            humanizeScene(sc.sceneGroup()),
            durs,
            keys
         ));
      }
      return cfg;
   }

   /** Extracts &amp; normalizes the selected character/scenes from {@code zipFile} into {@code imported/<packId>/}. */
   public static synchronized ImportedPackConfig importFromZip(File zipFile, PackInspectionResult inspection, ImportedPackConfig cfg) throws Exception {
      ensureLoaded();
      Path outRoot = importedDir(cfg.packId);
      deleteRecursively(outRoot);
      Files.createDirectories(outRoot);

      DetectedCharacter chosenChar = null;
      for (DetectedCharacter dc : inspection.characters()) {
         if (dc.sourceCharId().equalsIgnoreCase(cfg.sourceCharacterId)) {
            chosenChar = dc;
            break;
         }
      }
      if (chosenChar == null && !inspection.characters().isEmpty()) {
         chosenChar = inspection.characters().get(0);
      }

      try (ZipFile zf = new ZipFile(zipFile, StandardCharsets.UTF_8)) {
         // Pack icon (validated & re-encoded as real RGBA PNG so JPEG/WebP disguised as .png never crashes NativeImage)
         if (inspection.packIconPng() != null && inspection.packIconPng().length > 0) {
            byte[] safeIcon = ensureRgbaPng(inspection.packIconPng());
            if (safeIcon != null) {
               Files.write(outRoot.resolve("pack.png"), safeIcon);
               cfg.hasPackIcon = true;
            }
         }

         // Geo models
         cfg.modelSlotFiles.clear();
         if (chosenChar != null) {
            Path modelsDir = outRoot.resolve("models");
            Files.createDirectories(modelsDir);
            for (DetectedGeoSlot slot : chosenChar.geoSlots()) {
               if ("prop".equals(slot.role())) {
                  continue;
               }
               ZipEntry ze = zf.getEntry(slot.zipPath());
               if (ze == null) {
                  continue;
               }
               String outFile = slot.fileName();
               String text = PackZipInspector.stripBom(new String(zf.getInputStream(ze).readAllBytes(), StandardCharsets.UTF_8));
               Files.writeString(modelsDir.resolve(outFile), text, StandardCharsets.UTF_8);
               cfg.modelSlotFiles.add(outFile);
               if ("nude".equals(slot.role())) {
                  cfg.nudeModelFile = outFile;
                  cfg.hasNude = true;
               } else if ("dressed".equals(slot.role()) || "armored".equals(slot.role()) || "default".equals(slot.role())) {
                  if (cfg.dressedModelFile.isEmpty() || "dressed".equals(slot.role())) {
                     cfg.dressedModelFile = outFile;
                  }
                  cfg.hasDressed = true;
               }
            }
            cfg.hasModels = !cfg.modelSlotFiles.isEmpty();

            // Primary texture (convert indexed/palette PNGs to ARGB RGBA cleanly!)
            if (chosenChar.primaryTextureZipPath() != null) {
               ZipEntry te = zf.getEntry(chosenChar.primaryTextureZipPath());
               if (te != null) {
                  byte[] pngBytes = zf.getInputStream(te).readAllBytes();
                  byte[] safePng = ensureRgbaPng(pngBytes);
                  if (safePng != null) {
                     Files.write(outRoot.resolve("texture.png"), safePng);
                     cfg.textureFile = "texture.png";
                     cfg.hasCustomTexture = true;
                  }
               }
            }
         }

         // Animations (prefer the file matching chosen char namespace, else first animation file)
         String chosenAnimPath = null;
         String wantNs = PackZipInspector.animNamespaceForChar(cfg.sourceCharacterId.isEmpty() ? cfg.targetCharacter : cfg.sourceCharacterId);
         for (String ap : inspection.animationZipPaths()) {
            if (ap.toLowerCase(Locale.ROOT).contains("/" + wantNs + "/")) {
               chosenAnimPath = ap;
               break;
            }
         }
         if (chosenAnimPath == null && !inspection.animationZipPaths().isEmpty()) {
            chosenAnimPath = inspection.animationZipPaths().get(0);
         }
         if (chosenAnimPath != null) {
            ZipEntry ae = zf.getEntry(chosenAnimPath);
            if (ae != null) {
               String text = PackZipInspector.stripBom(new String(zf.getInputStream(ae).readAllBytes(), StandardCharsets.UTF_8));
               Files.writeString(outRoot.resolve("animations.animation.json"), text, StandardCharsets.UTF_8);
               cfg.animationFile = "animations.animation.json";
               cfg.animationNamespace = !cfg.sceneBindings.isEmpty() ? cfg.sceneBindings.get(0).sourceNamespace : wantNs;
               cfg.hasCustomAnims = true;
            }
         }

         // Optional sounds
         if (!inspection.soundZipPaths().isEmpty()) {
            Path soundsDir = outRoot.resolve("sounds");
            Files.createDirectories(soundsDir);
            for (String sp : inspection.soundZipPaths()) {
               ZipEntry se = zf.getEntry(sp);
               if (se == null) {
                  continue;
               }
               int idx = sp.toLowerCase(Locale.ROOT).indexOf("sounds/");
               String rel = idx >= 0 ? sp.substring(idx + 7) : sp;
               Path dest = soundsDir.resolve(rel).normalize();
               if (dest.startsWith(soundsDir)) {
                  Files.createDirectories(dest.getParent());
                  try (InputStream is = zf.getInputStream(se)) {
                     Files.write(dest, is.readAllBytes());
                  }
               }
            }
            cfg.hasCustomSounds = true;
         }
      }

      cfg.importedAtEpochMs = System.currentTimeMillis();
      Files.writeString(outRoot.resolve("meta.json"), GSON.toJson(cfg), StandardCharsets.UTF_8);
      PACKS.put(cfg.packId, cfg);
      saveManifest();
      SexmodMod.LOGGER.info("CustomPackStorage: imported pack '{}' ({}, mode={})", cfg.packId, cfg.displayName, cfg.mode);
      return cfg;
   }

   public static synchronized void savePackConfig(ImportedPackConfig cfg) {
      ensureLoaded();
      if (cfg == null || cfg.packId == null || cfg.packId.isEmpty()) {
         return;
      }
      PACKS.put(cfg.packId, cfg);
      try {
         Path outRoot = importedDir(cfg.packId);
         if (Files.isDirectory(outRoot)) {
            Files.writeString(outRoot.resolve("meta.json"), GSON.toJson(cfg), StandardCharsets.UTF_8);
         }
      } catch (Exception ignored) {
      }
      saveManifest();
   }

   public static synchronized void deletePack(String packId) {
      ensureLoaded();
      if (PACKS.remove(packId) != null) {
         deleteRecursively(importedDir(packId));
         saveManifest();
      }
   }

   public static byte[] ensureRgbaPng(byte[] raw) {
      if (raw == null || raw.length == 0) {
         return null;
      }
      try {
         BufferedImage img = ImageIO.read(new ByteArrayInputStream(raw));
         if (img == null) {
            return isValidPngSignature(raw) ? raw : null;
         }
         if (!isValidPngSignature(raw) || img.getColorModel() instanceof IndexColorModel || img.getType() != BufferedImage.TYPE_INT_ARGB) {
            BufferedImage rgba = new BufferedImage(img.getWidth(), img.getHeight(), BufferedImage.TYPE_INT_ARGB);
            var g = rgba.createGraphics();
            g.drawImage(img, 0, 0, null);
            g.dispose();
            java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            ImageIO.write(rgba, "png", baos);
            byte[] out = baos.toByteArray();
            return isValidPngSignature(out) ? out : null;
         }
         return raw;
      } catch (Exception ignored) {
         return isValidPngSignature(raw) ? raw : null;
      }
   }

   public static boolean isValidPngSignature(byte[] b) {
      return b != null && b.length >= 8
         && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
         && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
   }

   private static void deleteRecursively(Path path) {
      try {
         if (!Files.exists(path)) {
            return;
         }
         try (var walk = Files.walk(path)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
               try {
                  Files.deleteIfExists(p);
               } catch (Exception ignored) {
               }
            });
         }
      } catch (Exception ignored) {
      }
   }

   private static String humanizeScene(String group) {
      String s = group.replace('_', ' ').trim();
      return s.isEmpty() ? "Custom" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }
}
