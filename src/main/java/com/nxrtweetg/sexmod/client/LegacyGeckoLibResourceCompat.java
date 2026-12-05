package com.nxrtweetg.sexmod.client;

import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.loading.FileLoader;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.girls.anim.GirlAnimationLengths;
import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

@OnlyIn(Dist.CLIENT)
public final class LegacyGeckoLibResourceCompat {
   private static final String LEGACY_MODEL_ROOT = "geo";
   private static final String LEGACY_ANIMATION_ROOT = "animations";
   private static final String MODERN_MODEL_ROOT = "geckolib/models";
   private static final String MODERN_ANIMATION_ROOT = "geckolib/animations";
   private static final String MODEL_SUFFIX = ".geo.json";
   private static final String ANIMATION_SUFFIX = ".animation.json";
   private static final Map<String, List<String>> LEGACY_MODEL_ALIASES = Map.of(
      "cat/cat", List.of("cat/dressed", "cat/nude"),
      "ellie/ellie", List.of("ellie/dressed", "ellie/nude"),
      "slime/slime", List.of("slime/dressed", "slime/nude")
   );

   private LegacyGeckoLibResourceCompat() {
   }

   public static void initialize(IEventBus modEventBus) {
      modEventBus.addListener((RegisterClientReloadListenersEvent event) ->
         event.registerReloadListener(new LegacyResourceReloadListener())
      );
   }

   private static ResourceLocation normalizeId(ResourceLocation resourceId, String root, String suffix) {
      String path = resourceId.getPath();
      String prefix = root + "/";
      if (!path.startsWith(prefix) || !path.endsWith(suffix)) {
         return null;
      }

      return resourceId.withPath(path.substring(prefix.length(), path.length() - suffix.length()));
   }

   private static boolean isJsonFile(ResourceLocation resourceId) {
      return resourceId.getPath().endsWith(".json");
   }

   /** GeckoLib keeps its baked resources in two plain static maps, swapped wholesale here. */
   private static void setGeckoLibCache(String fieldName, Object value) {
      try {
         Field field = GeckoLibCache.class.getDeclaredField(fieldName);
         field.setAccessible(true);
         field.set(null, value);
      } catch (ReflectiveOperationException exception) {
         throw new IllegalStateException("Failed to update GeckoLib cache: " + fieldName, exception);
      }
   }

   private static final class LegacyResourceReloadListener implements ResourceManagerReloadListener {

      @Override
      public void onResourceManagerReload(ResourceManager resourceManager) {
         GirlAnimationLengths.reloadFromResourceManager(resourceManager);

         Map<ResourceLocation, BakedGeoModel> models = new LinkedHashMap<>();
         Map<ResourceLocation, BakedAnimations> animations = new LinkedHashMap<>();

         // GeckoLib 4.9 scans geo/ and animations/, whereas our assets follow GeckoLib 5 paths
         // (geckolib/models/ and geckolib/animations/) and short cache IDs; load both roots here,
         // with legacy geo/ and animations/ packs overlaying the bundled assets.
         loadModelsFromRoot(resourceManager, MODERN_MODEL_ROOT, models);
         loadModelsFromRoot(resourceManager, LEGACY_MODEL_ROOT, models);

         loadAnimationsFromRoot(resourceManager, MODERN_ANIMATION_ROOT, animations);
         loadAnimationsFromRoot(resourceManager, LEGACY_ANIMATION_ROOT, animations);

         if (models.isEmpty() && animations.isEmpty()) {
            return;
         }

         Map<ResourceLocation, BakedGeoModel> mergedModels = new LinkedHashMap<>(GeckoLibCache.getBakedModels());
         mergedModels.putAll(models);
         Map<ResourceLocation, BakedAnimations> mergedAnimations = new LinkedHashMap<>(GeckoLibCache.getBakedAnimations());
         animations.forEach((cacheId, packed) -> mergedAnimations.merge(cacheId, packed, LegacyResourceReloadListener::overlay));

         setGeckoLibCache("MODELS", mergedModels);
         setGeckoLibCache("ANIMATIONS", mergedAnimations);

         SexmodMod.LOGGER.info(
            "Loaded GeckoLib compatibility entries: {} models, {} animations",
            models.size(),
            animations.size()
         );
      }

      private static void loadModelsFromRoot(ResourceManager resourceManager, String root, Map<ResourceLocation, BakedGeoModel> target) {
         for (Map.Entry<ResourceLocation, Resource> entry : resourceManager.listResources(root, LegacyGeckoLibResourceCompat::isJsonFile).entrySet()) {
            ResourceLocation cacheId = normalizeId(entry.getKey(), root, MODEL_SUFFIX);
            if (cacheId == null) {
               continue;
            }

            try {
               Model rawModel = FileLoader.loadModelFile(entry.getKey(), resourceManager);
               BakedGeoModel model = BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(rawModel));
               target.put(cacheId, model);

               for (String aliasPath : LEGACY_MODEL_ALIASES.getOrDefault(cacheId.getPath(), List.of())) {
                  target.putIfAbsent(cacheId.withPath(aliasPath), model);
               }
            } catch (Exception exception) {
               SexmodMod.LOGGER.warn("Failed to load GeckoLib model resource {}", entry.getKey(), exception);
            }
         }
      }

      private static void loadAnimationsFromRoot(
         ResourceManager resourceManager, String root, Map<ResourceLocation, BakedAnimations> target
      ) {
         for (Map.Entry<ResourceLocation, Resource> entry : resourceManager.listResources(root, LegacyGeckoLibResourceCompat::isJsonFile).entrySet()) {
            ResourceLocation cacheId = normalizeId(entry.getKey(), root, ANIMATION_SUFFIX);
            if (cacheId == null) {
               continue;
            }

            try {
               BakedAnimations bakedAnimations = FileLoader.loadAnimationsFile(entry.getKey(), resourceManager);
               target.merge(cacheId, bakedAnimations, LegacyResourceReloadListener::overlay);
            } catch (Exception exception) {
               SexmodMod.LOGGER.warn("Failed to load GeckoLib animation resource {}", entry.getKey(), exception);
            }
         }
      }

      /**
       * A pack's take on an animation wins, but animations it does not ship keep ours. 1.12.2 packs
       * predate scenes we added, so replacing the file wholesale would leave those animations
       * missing and crash the renderer when a scene asks for one.
       */
      private static BakedAnimations overlay(BakedAnimations ours, BakedAnimations fromPack) {
         Map<String, software.bernie.geckolib.animation.Animation> merged = new LinkedHashMap<>(ours.animations());
         merged.putAll(fromPack.animations());
         return new BakedAnimations(merged);
      }
   }
}
