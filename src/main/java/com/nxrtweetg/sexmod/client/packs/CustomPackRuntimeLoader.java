package com.nxrtweetg.sexmod.client.packs;

import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.cache.object.BakedGeoModel;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * Live runtime loader that bakes imported custom pack geo models, animations, and PNG textures
 * directly into GeckoLib 5.6 caches and Minecraft 26.4.1's {@code TextureManager} with ZERO
 * game restarts required.
 *
 * <p>Called automatically after resource reloads (F3+T) and immediately after importing, toggling,
 * editing, or deleting a pack in {@link ResourcePackImportScreen}.
 */
@OnlyIn(Dist.CLIENT)
public final class CustomPackRuntimeLoader {
   public record LoadedPackAssets(
      String packId,
      ResourceLocation dressedModelId,
      ResourceLocation nudeModelId,
      ResourceLocation textureId,
      ResourceLocation animId,
      ResourceLocation iconTextureId
   ) {
      public ResourceLocation modelForVariant(int variant, ResourceLocation fallback) {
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
   private static final Map<String, ResourceLocation> PREVIEW_ICONS = new HashMap<>();
   private static final Map<ResourceLocation, BakedGeoModel> BAKED_MODELS = new LinkedHashMap<>();
   private static final Map<ResourceLocation, BakedAnimations> BAKED_ANIMS = new LinkedHashMap<>();
   private static final Map<ResourceLocation, BakedAnimations> BASE_BUILTIN_ANIMS = new HashMap<>();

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
   public static ResourceLocation registerPreviewIcon(String cacheKey, byte[] pngBytes) {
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
      ResourceLocation id = ResourceLocation.fromNamespaceAndPath("sexmod", "custom_icon/" + safe);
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
         Map<ResourceLocation, BakedAnimations> live = GeckoLibCache.getBakedAnimations();
         for (String ns : BUILTIN_ANIM_NAMESPACES) {
            ResourceLocation cacheId = ResourceLocation.fromNamespaceAndPath("sexmod", ns + "/" + ns);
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

      

      for (ImportedPackConfig cfg : CustomPackStorage.allPacks()) {
         if (!cfg.enabled) {
            continue;
         }
         Path root = CustomPackStorage.importedDir(cfg.packId);
         if (!Files.isDirectory(root)) {
            continue;
         }
         String safeId = CustomPackStorage.sanitizeId(cfg.packId);
         ResourceLocation dressedId = null;
         ResourceLocation nudeId = null;
         ResourceLocation texId = null;
         ResourceLocation animId = null;
         ResourceLocation iconId = null;

         // Bake models
         if (cfg.hasModels) {
            if (cfg.dressedModelFile != null && !cfg.dressedModelFile.isEmpty()) {
               Path p = root.resolve("models").resolve(cfg.dressedModelFile);
               if (Files.exists(p)) {
                  ResourceLocation mid = ResourceLocation.fromNamespaceAndPath("sexmod", "custom/" + safeId + "/dressed");
                  if (bakeModel(mid, p)) {
                     dressedId = mid;
                  }
               }
            }
            if (cfg.nudeModelFile != null && !cfg.nudeModelFile.isEmpty()) {
               Path p = root.resolve("models").resolve(cfg.nudeModelFile);
               if (Files.exists(p)) {
                  ResourceLocation mid = ResourceLocation.fromNamespaceAndPath("sexmod", "custom/" + safeId + "/nude");
                  if (bakeModel(mid, p)) {
                     nudeId = mid;
                  }
               }
            }
         }

         // Register primary texture
         if (cfg.hasCustomTexture && cfg.textureFile != null && !cfg.textureFile.isEmpty()) {
            Path tp = root.resolve(cfg.textureFile);
            if (Files.exists(tp)) {
               texId = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/custom/" + safeId + "/texture.png");
               registerFileOrBytesTexture(texId, tp, null);
            }
         }

         // Register pack icon
         Path ip = root.resolve("pack.png");
         if (Files.exists(ip)) {
            iconId = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/custom/" + safeId + "/icon.png");
            registerFileOrBytesTexture(iconId, ip, null);
         }

         // Bake animations
         if (cfg.hasCustomAnims && cfg.animationFile != null && !cfg.animationFile.isEmpty()) {
            Path ap = root.resolve(cfg.animationFile);
            if (Files.exists(ap)) {
               ResourceLocation aid = ResourceLocation.fromNamespaceAndPath("sexmod", "custom/" + safeId + "/anim");
               if (bakeAnimations(aid, ap)) {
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

   private static boolean bakeModel(ResourceLocation id, Path file) {
      try {
         String raw = PackZipInspector.stripBom(Files.readString(file, StandardCharsets.UTF_8));
         JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
         Model rawModel = KeyFramesAdapter.GEO_GSON.fromJson(json, Model.class); GeometryTree tree = GeometryTree.fromModel(rawModel); BakedGeoModel model = BakedModelFactory.getForNamespace(id.getNamespace()).constructGeoModel(tree);
         BAKED_MODELS.put(id, model);
         return true;
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to bake model {} from {}", id, file, e);
         return false;
      }
   }

   private static boolean bakeAnimations(ResourceLocation id, Path file) {
      try {
         String raw = PackZipInspector.stripBom(Files.readString(file, StandardCharsets.UTF_8));
         JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
         JsonObject animObj = json.has("animations") ? json.getAsJsonObject("animations") : json; BakedAnimations anims = KeyFramesAdapter.GEO_GSON.fromJson(animObj, BakedAnimations.class);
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
      ResourceLocation builtinCacheId = ResourceLocation.fromNamespaceAndPath("sexmod", targetNs + "/" + targetNs);
      BakedAnimations existing = BAKED_ANIMS.containsKey(builtinCacheId)
         ? BAKED_ANIMS.get(builtinCacheId)
         : GeckoLibCache.getBakedAnimations().get(builtinCacheId);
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
         Map<ResourceLocation, BakedGeoModel> mergedModels = new LinkedHashMap<>(GeckoLibCache.getBakedModels());
         mergedModels.putAll(BAKED_MODELS);
         Map<ResourceLocation, BakedAnimations> mergedAnims = new LinkedHashMap<>(GeckoLibCache.getBakedAnimations());
         mergedAnims.putAll(BAKED_ANIMS);
         setField("MODELS", mergedModels);
         setField("ANIMATIONS", mergedAnims);
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to inject GeckoLib caches", e);
      }
   }

   private static void setField(String fieldName, Object value) throws ReflectiveOperationException {
      Field field = GeckoLibCache.class.getDeclaredField(fieldName);
      field.setAccessible(true);
      field.set(null, value);
   }

   private static void registerFileOrBytesTexture(ResourceLocation id, Path filePath, byte[] bytes) {
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.getTextureManager() == null) {
         return;
      }
      mc.execute(() -> {
         try (InputStream is = filePath != null ? Files.newInputStream(filePath) : new ByteArrayInputStream(bytes)) {
            NativeImage img = NativeImage.read(is);
            DynamicTexture dyn = new DynamicTexture(img);
            mc.getTextureManager().register(id, dyn);
         } catch (Exception e) {
            SexmodMod.LOGGER.warn("CustomPackRuntimeLoader: failed to register texture {}", id, e);
         }
      });
   }
}
