package com.nxrtweetg.sexmod.packs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Shared metadata &amp; configuration models for the hybrid local resource-pack importer.
 * Zero client-only imports so both client UI and dedicated/integrated server can share configs and
 * duration overrides cleanly.
 */
public final class CustomPackModels {
   private CustomPackModels() {
   }

   public enum ImportMode {
      PROFILE_REPLACE,
      STANDALONE_ENTITY
   }

   public enum SceneBindingMode {
      IGNORE,
      REPLACE,
      ADD_SEPARATE
   }

   public enum TakeStatus {
      NEW,
      REWORKED,
      MINOR,
      IDENTICAL
   }

   public enum PackKind {
      SKIN_ONLY,
      MODEL_AND_SCENES,
      SCENES_ONLY,
      MULTI_BUNDLE,
      SOUNDS_ONLY
   }

   /** Warning codes mapped to localized UI chips in ResourcePackImportScreen. */
   public static final String WARN_OBFUSCATED_ZIP = "obfuscated_zip";
   public static final String WARN_MISSING_NUDE = "missing_nude";
   public static final String WARN_IDENTICAL_DRESSED_NUDE = "identical_dressed_nude";
   public static final String WARN_UV_TEX_4096 = "uv_tex_4096";
   public static final String WARN_DUPLICATE_PACK = "duplicate_pack";
   public static final String WARN_NESTED_PATH_FIXED = "nested_path_fixed";
   public static final String WARN_PALETTE_PNG = "palette_png";
   public static final String WARN_GEO_ID_MISMATCH = "geo_id_mismatch";
   public static final String WARN_LEGACY_GUI_IGNORED = "legacy_gui_ignored";
   public static final String WARN_LEGACY_LANG_IGNORED = "legacy_lang_ignored";
   public static final String WARN_STRUCTURES_IGNORED = "structures_ignored";
   public static final String WARN_JUNK_IGNORED = "junk_ignored";
   public static final String WARN_BOM_STRIPPED = "bom_stripped";
   public static final String WARN_PARSE_ERROR = "parse_error";

   public record DetectedGeoSlot(
      String characterId,
      String role,
      String zipPath,
      String fileName,
      String identifier,
      int texWidth,
      int texHeight,
      int boneCount,
      int cubeCount,
      boolean identicalToOtherSlot,
      List<String> warnings
   ) {
   }

   public record DetectedCharacter(
      String sourceCharId,
      String displayNameGuess,
      List<DetectedGeoSlot> geoSlots,
      String primaryTextureZipPath,
      List<String> extraTextureZipPaths,
      boolean hasDressed,
      boolean hasNude,
      boolean identicalDressedNude,
      List<String> warnings
   ) {
   }

   public record DetectedTake(
      String animKey,
      String namespace,
      String suffix,
      String sceneGroup,
      float durationSec,
      float builtinDurationSec,
      float maxPoseDelta,
      int keyBonesChanged,
      int timingChanged,
      int boneSetDiff,
      int sfxCount,
      int builtinSfxCount,
      TakeStatus status
   ) {
   }

   public record DetectedScene(
      String sceneGroup,
      String ownerNamespace,
      String matchedBaseAction,
      List<DetectedTake> takes,
      int newCount,
      int reworkedCount,
      int minorCount,
      float maxPoseDelta,
      float maxDurationDeltaSec,
      boolean coreAnimation
   ) {
      public boolean hasNotableChange() {
         return this.newCount > 0 || this.reworkedCount > 0;
      }

      public boolean hasAnyChange() {
         return this.newCount > 0 || this.reworkedCount > 0 || this.minorCount > 0;
      }
   }

   public record PackInspectionResult(
      String sourcePath,
      String fileName,
      String md5,
      String packTitle,
      String packDescription,
      int packFormat,
      PackKind kind,
      boolean obfuscatedZipHeaders,
      List<DetectedCharacter> characters,
      List<DetectedScene> scenes,
      List<String> animationZipPaths,
      List<String> soundZipPaths,
      boolean hasSoundsJson,
      List<String> ignoredFiles,
      List<String> warnings,
      byte[] packIconPng
   ) {
      public List<DetectedScene> notableScenes() {
         List<DetectedScene> out = new ArrayList<>();
         for (DetectedScene s : this.scenes) {
            if (!s.coreAnimation() && s.hasAnyChange()) {
               out.add(s);
            }
         }
         return out;
      }
   }

   public static final class SceneBinding {
      public String id = "";
      public String sceneGroup = "";
      public String sourceNamespace = "";
      public String matchedActionId = "";
      public SceneBindingMode mode = SceneBindingMode.IGNORE;
      /** Specific character id, or "all" for All Scenes for All Girls. */
      public String targetCharacter = "";
      public String displayName = "";
      public Map<String, Float> takeDurationsSec = new LinkedHashMap<>();
      public List<String> takeKeys = new ArrayList<>();

      public SceneBinding() {
      }

      public SceneBinding(
         String id,
         String sceneGroup,
         String sourceNamespace,
         String matchedActionId,
         SceneBindingMode mode,
         String targetCharacter,
         String displayName,
         Map<String, Float> takeDurationsSec,
         List<String> takeKeys
      ) {
         this.id = id != null ? id : "";
         this.sceneGroup = sceneGroup != null ? sceneGroup : "";
         this.sourceNamespace = sourceNamespace != null ? sourceNamespace : "";
         this.matchedActionId = matchedActionId != null ? matchedActionId : "";
         this.mode = mode != null ? mode : SceneBindingMode.IGNORE;
         this.targetCharacter = targetCharacter != null ? targetCharacter : "";
         this.displayName = displayName != null ? displayName : "";
         if (takeDurationsSec != null) {
            this.takeDurationsSec.putAll(takeDurationsSec);
         }
         if (takeKeys != null) {
            this.takeKeys.addAll(takeKeys);
         }
      }
   }

   public static final class ImportedPackConfig {
      public String packId = "";
      public String displayName = "";
      public String sourceMd5 = "";
      public String sourceFileName = "";
      public String sourceCharacterId = "";
      public ImportMode mode = ImportMode.PROFILE_REPLACE;
      /** For PROFILE_REPLACE: which built-in character to replace; for STANDALONE_ENTITY: base archetype/rig/voice. */
      public String targetCharacter = "jenny";
      /** Base animation namespace fallback chosen by user ("jenny", "ellie", "bia", "luna", etc.). */
      public String baseAnimArchetype = "jenny";
      public boolean hasModels = false;
      public boolean hasDressed = false;
      public boolean hasNude = false;
      public boolean hasCustomTexture = false;
      public boolean hasCustomAnims = false;
      public boolean hasCustomSounds = false;
      public boolean hasPackIcon = false;
      public boolean enabled = true;
      public List<String> modelSlotFiles = new ArrayList<>();
      public String dressedModelFile = "";
      public String nudeModelFile = "";
      public String textureFile = "";
      public String animationFile = "";
      public String animationNamespace = "";
      public List<String> warnings = new ArrayList<>();
      public List<SceneBinding> sceneBindings = new ArrayList<>();
      public long importedAtEpochMs = 0L;

      public ImportedPackConfig() {
      }
   }

   public static final class ImportedPackManifest {
      public int version = 1;
      public List<ImportedPackConfig> packs = new ArrayList<>();

      public ImportedPackManifest() {
      }
   }
}
