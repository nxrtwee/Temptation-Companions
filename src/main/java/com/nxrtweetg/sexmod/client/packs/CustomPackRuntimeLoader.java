package com.nxrtweetg.sexmod.client.packs;

import com.geckolib.cache.BakedAnimationCache;
import com.geckolib.cache.BakedModelCache;
import com.geckolib.cache.GeckoLibResources;
import com.geckolib.cache.animation.Animation;
import com.geckolib.cache.animation.BakedAnimations;
import com.geckolib.cache.model.BakedGeoModel;
import com.geckolib.loading.loader.GeckoLibGsonLoader;
import com.geckolib.loading.math.MathParser;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportMode;
import com.nxrtweetg.sexmod.packs.CustomPackModels.ImportedPackConfig;
import com.nxrtweetg.sexmod.packs.CustomPackStorage;
import com.nxrtweetg.sexmod.packs.PackZipInspector;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Live runtime loader that bakes imported custom pack geo models, animations, and PNG textures
 * directly into GeckoLib 5.6 caches and Minecraft 26.4.1's {@code TextureManager} with ZERO
 * game restarts required.
 *
 * <p>Called automatically after resource reloads (F3+T) and immediately after importing, toggling,
 * editing, or deleting a pack in {@link ResourcePackImportScreen}.
 */
@Environment(EnvType.CLIENT)
public final class CustomPackRuntimeLoader {
   public record LoadedPackAssets(
      String packId,
      Identifier dressedModelId,
      Identifier nudeModelId,
      Identifier textureId,
      Identifier animId,
      Identifier iconTextureId
   ) {
      public Identifier modelForVariant(int variant, Identifier fallback) {
         if (variant == 0 && this.nudeModelId != null) {
            return this.nudeModelId;
         }
         if (this.dressedModelId != null) {
            return this.dressedModelId;
         }
         return this.nudeModelId != null ? this.nudeModelId : fallback;
      }
   }

   private static final String[] BUILTIN_ANIM_NAMESPACES = {
      "jenny", "ellie", "bia", "cat", "slime", "bee", "allie", "kobold", "goblin", "galath", "manglelie", "hikari", "sora"
   };

   private static final Map<String, LoadedPackAssets> LOADED = new HashMap<>();
   private static final Map<String, Identifier> PREVIEW_ICONS = new HashMap<>();
   private static final Map<Identifier, BakedGeoModel> BAKED_MODELS = new LinkedHashMap<>();
   private static final Map<Identifier, BakedAnimations> BAKED_ANIMS = new LinkedHashMap<>();
   private static final Map<Identifier, BakedAnimations> BASE_BUILTIN_ANIMS = new HashMap<>();

   private CustomPackRuntimeLoader() {
   }

   public static LoadedPackAssets assetsFor(String packId) {
      return packId != null && !packId.isEmpty() ? LOADED.get(packId) : null;
   }

   public static LoadedPackAssets activeProfileAssetsFor(String characterId) {
      ImportedPackConfig cfg = CustomPackStorage.activeProfileFor(characterId);
      return cfg != null ? LOADED.get(cfg.packId) : null;
   }

   /** Returns a registered dynamic texture ID for a pack preview icon bytes (validated RGBA PNG, cached by key). */
   public static Identifier registerPreviewIcon(String cacheKey, byte[] pngBytes) {
      if (cacheKey == null || pngBytes == null || pngBytes.length == 0) {
         return null;
      }
      if (PREVIEW_ICONS.containsKey(cacheKey)) {
         return PREVIEW_ICONS.get(cacheKey);
      }
      byte[] safePng = CustomPackStorage.ensureRgbaPng(pngBytes);
      if (safePng == null) {
         PREVIEW_ICONS.put(cacheKey, null);
         return null;
      }
      String safe = CustomPackStorage.sanitizeId(cacheKey);
      Identifier id = Identifier.fromNamespaceAndPath("sexmod", "custom_icon/" + safe);
      registerFileOrBytesTexture(id, null, safePng);
      PREVIEW_ICONS.put(cacheKey, id);
      return id;
   }

   /** Rebakes all enabled imported packs into GeckoLib caches &amp; registers their textures live. */
   public static synchronized void reloadAll() {
      reloadAll(false);
   }

   /** Rebakes all enabled imported packs; passes {@code resetBaseSnapshots=true} after a resource reload (F3+T). */
   public static synchronized void reloadAll(boolean resetBaseSnapshots) {
      CustomPackStorage.ensureLoaded();
      if (resetBaseSnapshots || BASE_BUILTIN_ANIMS.isEmpty()) {
         BASE_BUILTIN_ANIMS.clear();
         Map<Identifier, BakedAnimations> live = GeckoLibResources.getBakedAnimations().cache();
         for (String ns : BUILTIN_ANIM_NAMESPACES) {
            Identifier cacheId = Identifier.fromNamespaceAndPath("sexmod", ns + "/" + ns);
            BakedAnimations ba = live.get(cacheId);
            if (ba != null) {
               BASE_BUILTIN_ANIMS.put(cacheId, ba);
            }
         }
      }
      LOADED.clear();
      BAKED_MODELS.clear();
      BAKED_ANIMS.clear();
      // Restore clean vanilla built-in animation snapshots before re-applying enabled overlays
      BAKED_ANIMS.putAll(BASE_BUILTIN_ANIMS);

      GeckoLibGsonLoader loader = new GeckoLibGsonLoader();
      MathParser mathParser = MathParser.createWithDeduplication();

      for (ImportedPackConfig cfg : CustomPackStorage.allPacks()) {
         if (!cfg.enabled) {
            continue;
         }
         Path root = CustomPackStorage.importedDir(cfg.packId);
         if (!Files.isDirectory(root)) {
            continue;
         }
         String safeId = CustomPackStorage.sanitizeId(cfg.packId);
         Identifier dressedId = null;
         Identifier nudeId = null;
         Identifier texId = null;
         Identifier animId = null;
         Identifier iconId = null;

         // Bake models
         if (cfg.hasModels) {
            if (cfg.dressedModelFile != null && !cfg.dressedModelFile.isEmpty()) {
               Path p = root.resolve("models").resolve(cfg.dressedModelFile);
               if (Files.exists(p)) {
                  Identifier mid = Identifier.fromNamespaceAndPath("sexmod", "custom/" + safeId + "/dressed");
                  if (bakeModel(loader, mid, p)) {
                     dressedId = mid;
                  }
               }
            }
            if (cfg.nudeModelFile != null && !cfg.nudeModelFile.isEmpty()) {
               Path p = root.resolve("models").resolve(cfg.nudeModelFile);
               if (Files.exists(p)) {
                  Identifier mid = Identifier.fromNamespaceAndPath("sexmod", "custom/" + safeId + "/nude");
                  if (bakeModel(loader, mid, p)) {
                     nudeId = mid;
                  }
               }
            }
         }

         // Register primary texture
         if (cfg.hasCustomTexture && cfg.textureFile != null && !cfg.textureFile.isEmpty()) {
            Path tp = root.resolve(cfg.textureFile);
            if (Files.exists(tp)) {
               texId = Identifier.fromNamespaceAndPath("sexmod", "textures/custom/" + safeId + "/texture.png");
               registerFileOrBytesTexture(texId, tp, null);
            }
         }

         // Register pack icon
         Path ip = root.resolve("pack.png");
         if (Files.exists(ip)) {
            iconId = Identifier.fromNamespaceAndPath("sexmod", "textures/custom/" + safeId + "/icon.png");
            registerFileOrBytesTexture(iconId, ip, null);
         }

         // Bake animations
         if (cfg.hasCustomAnims && cfg.animationFile != null && !cfg.animationFile.isEmpty()) {
            Path ap = root.resolve(cfg.animationFile);
            if (Files.exists(ap)) {
               Identifier aid = Identifier.fromNamespaceAndPath("sexmod", "custom/" + safeId + "/anim");
               if (bakeAnimations(loader, mathParser, aid, ap)) {
                  animId = aid;
                  if (!cfg.sceneBindings.isEmpty()) {
                     overlaySceneBindingsIntoBuiltinAnims(cfg, BAKED_ANIMS.get(aid));
                  }
               }
            }
         }

         LOADED.put(cfg.packId, new LoadedPackAssets(cfg.packId, dressedId, nudeId, texId, animId, iconId));
      }

      injectIntoGeckoLibCaches();
      SexmodMod.LOGGER.info("CustomPackRuntimeLoader: loaded {} custom packs ({} models, {} anim sets)",
         LOADED.size(), BAKED_MODELS.size(), BAKED_ANIMS.size());
   }

   private static boolean bakeModel(GeckoLibGsonLoader loader, Identifier id, Path file) {
      try {
         String raw = PackZipInspector.stripBom(Files.readString(file, StandardCharsets.UTF_8));
         JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
         BakedGeoModel model = loader.bakeGeckoLibModelFile(id, json);
         BAKED_MODELS.put(id, model);
         return true;
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to bake model {} from {}", id, file, e);
         return false;
      }
   }

   private static boolean bakeAnimations(GeckoLibGsonLoader loader, MathParser mathParser, Identifier id, Path file) {
      try {
         String raw = PackZipInspector.stripBom(Files.readString(file, StandardCharsets.UTF_8));
         JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
         BakedAnimations anims = loader.bakeGeckoLibAnimationsFile(id, json, mathParser);
         BAKED_ANIMS.put(id, anims);
         return true;
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to bake animations {} from {}", id, file, e);
         return false;
      }
   }

   private static void overlaySceneBindingsIntoBuiltinAnims(ImportedPackConfig cfg, BakedAnimations packAnims) {
      if (packAnims == null) {
         return;
      }
      Map<String, Animation> packMap = packAnims.animations();
      for (var sb : cfg.sceneBindings) {
         if (sb.mode == com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBindingMode.IGNORE) {
            continue;
         }
         if ("all".equalsIgnoreCase(sb.targetCharacter)) {
            for (String ns : BUILTIN_ANIM_NAMESPACES) {
               mergeSceneTakesIntoNamespace(ns, sb, packMap);
            }
         } else {
            String targetNs = PackZipInspector.animNamespaceForChar(sb.targetCharacter);
            mergeSceneTakesIntoNamespace(targetNs, sb, packMap);
         }
      }
   }

   private static void mergeSceneTakesIntoNamespace(
      String targetNs,
      com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBinding sb,
      Map<String, Animation> packMap
   ) {
      Identifier builtinCacheId = Identifier.fromNamespaceAndPath("sexmod", targetNs + "/" + targetNs);
      BakedAnimations existing = BAKED_ANIMS.containsKey(builtinCacheId)
         ? BAKED_ANIMS.get(builtinCacheId)
         : GeckoLibResources.getBakedAnimations().cache().get(builtinCacheId);
      Map<String, Animation> merged = new LinkedHashMap<>();
      if (existing != null) {
         merged.putAll(existing.animations());
      }
      for (String key : sb.takeKeys) {
         Animation a = packMap.get(key);
         if (a != null) {
            merged.put(key, a);
            int lastDot = key.lastIndexOf('.');
            if (lastDot > 0) {
               String suffix = key.substring(lastDot + 1);
               merged.put("animation." + targetNs + "." + suffix, a);
            }
         }
      }
      if (!merged.isEmpty()) {
         BAKED_ANIMS.put(builtinCacheId, new BakedAnimations(merged));
      }
   }

   private static void injectIntoGeckoLibCaches() {
      if (BAKED_MODELS.isEmpty() && BAKED_ANIMS.isEmpty()) {
         return;
      }
      try {
         Map<Identifier, BakedGeoModel> mergedModels = new LinkedHashMap<>(GeckoLibResources.getBakedModels().cache());
         mergedModels.putAll(BAKED_MODELS);
         Map<Identifier, BakedAnimations> mergedAnims = new LinkedHashMap<>(GeckoLibResources.getBakedAnimations().cache());
         mergedAnims.putAll(BAKED_ANIMS);
         setField("MODELS", new BakedModelCache(mergedModels));
         setField("ANIMATIONS", new BakedAnimationCache(mergedAnims));
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to inject GeckoLib caches", e);
      }
   }

   private static void setField(String fieldName, Object value) throws ReflectiveOperationException {
      Field field = GeckoLibResources.class.getDeclaredField(fieldName);
      field.setAccessible(true);
      field.set(null, value);
   }

   private static void registerFileOrBytesTexture(Identifier id, Path filePath, byte[] bytes) {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.getTextureManager() == null) {
         return;
      }
      mc.execute(() -> {
         try {
            mc.getTextureManager().registerProvider(id, new TextureProvider2d() {
               @Override
               public TextureContents prepareState(ResourceManager resourceManager, Identifier location) throws IOException {
                  try (InputStream is = filePath != null ? Files.newInputStream(filePath) : new ByteArrayInputStream(bytes)) {
                     return new TextureContents(NativeImage.read(is), null);
                  }
               }
            });
         } catch (Exception e) {
            SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to register texture {}", id, e);
         }
      });
   }
}
