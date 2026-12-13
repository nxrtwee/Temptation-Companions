package com.nxrtweetg.sexmod.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Temporary per-scene, per-phase first-person camera offset configuration stored in
 * {@code config/sexmod-camera.json}. All entries start at {@code 0.0} (neutral 1.12.2 camera) and
 * are keyed strictly by {@code (GirlScenePhase, GirlSceneAction)} rather than by character so tuned
 * offsets can later be promoted directly into {@code GirlSceneStateSpec}.
 */
@Environment(EnvType.CLIENT)
public final class GirlSceneCameraConfig {
   private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
   private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("sexmod-camera.json");
   private static CameraStore store = new CameraStore();

   private GirlSceneCameraConfig() {
   }

   @Environment(EnvType.CLIENT)
   public enum Field {
      DISTANCE,
      VERTICAL,
      LATERAL
   }

   public static void load() {
      if (!Files.exists(CONFIG_PATH)) {
         store = new CameraStore();
         save();
         return;
      }

      try (Reader reader = Files.newBufferedReader(CONFIG_PATH)) {
         CameraStore loaded = GSON.fromJson(reader, CameraStore.class);
         store = loaded == null ? new CameraStore() : loaded.sanitized();
      } catch (IOException exception) {
         store = new CameraStore();
      }
   }

   public static void save() {
      try {
         Files.createDirectories(CONFIG_PATH.getParent());
         try (Writer writer = Files.newBufferedWriter(CONFIG_PATH)) {
            GSON.toJson(store.sanitized(), writer);
         }
      } catch (IOException ignored) {
      }
   }

   public static GirlScenePhase normalizePhase(GirlScenePhase phase) {
      if (phase == null) {
         return GirlScenePhase.ACTIVE;
      }
      return switch (phase) {
         case PAYMENT, POSITIONING, WAITING, INTRO, ACTIVE, CLIMAX -> phase;
         default -> GirlScenePhase.ACTIVE;
      };
   }

   public static double distanceOffset(GirlSceneAction action, GirlScenePhase phase) {
      return settings(action, phase).distance;
   }

   public static double verticalOffset(GirlSceneAction action, GirlScenePhase phase) {
      return settings(action, phase).height;
   }

   public static double lateralOffset(GirlSceneAction action, GirlScenePhase phase) {
      return settings(action, phase).side;
   }

   public static double get(GirlSceneAction action, GirlScenePhase phase, Field field) {
      SceneCameraSettings s = settings(action, phase);
      return switch (field) {
         case DISTANCE -> s.distance;
         case VERTICAL -> s.height;
         case LATERAL -> s.side;
      };
   }

   public static void set(GirlSceneAction action, GirlScenePhase phase, Field field, double value) {
      if (action == null || !Double.isFinite(value)) {
         return;
      }
      double rounded = Math.round(value * 1000.0) / 1000.0;
      SceneCameraSettings s = mutableSettings(action, phase);
      switch (field) {
         case DISTANCE -> s.distance = rounded;
         case VERTICAL -> s.height = rounded;
         case LATERAL -> s.side = rounded;
      }
      pruneIfZero(action, phase);
      save();
   }

   public static double adjust(GirlSceneAction action, GirlScenePhase phase, Field field, double delta) {
      double next = get(action, phase, field) + delta;
      set(action, phase, field, next);
      return get(action, phase, field);
   }

   public static void reset(GirlSceneAction action, GirlScenePhase phase) {
      if (action == null) {
         return;
      }
      GirlScenePhase keyPhase = normalizePhase(phase);
      Map<GirlSceneAction, SceneCameraSettings> actions = store.phases.get(keyPhase);
      if (actions != null) {
         actions.remove(action);
         if (actions.isEmpty()) {
            store.phases.remove(keyPhase);
         }
         save();
      }
   }

   private static SceneCameraSettings settings(GirlSceneAction action, GirlScenePhase phase) {
      if (action == null) {
         return SceneCameraSettings.ZERO;
      }
      Map<GirlSceneAction, SceneCameraSettings> actions = store.phases.get(normalizePhase(phase));
      SceneCameraSettings entry = actions == null ? null : actions.get(action);
      return entry == null ? SceneCameraSettings.ZERO : entry;
   }

   private static SceneCameraSettings mutableSettings(GirlSceneAction action, GirlScenePhase phase) {
      return store.phases
         .computeIfAbsent(normalizePhase(phase), ignored -> new EnumMap<>(GirlSceneAction.class))
         .computeIfAbsent(action, ignored -> new SceneCameraSettings());
   }

   private static void pruneIfZero(GirlSceneAction action, GirlScenePhase phase) {
      GirlScenePhase keyPhase = normalizePhase(phase);
      Map<GirlSceneAction, SceneCameraSettings> actions = store.phases.get(keyPhase);
      if (actions == null) {
         return;
      }
      SceneCameraSettings entry = actions.get(action);
      if (entry != null && entry.isZero()) {
         actions.remove(action);
         if (actions.isEmpty()) {
            store.phases.remove(keyPhase);
         }
      }
   }

   @Environment(EnvType.CLIENT)
   private static final class CameraStore {
      private Map<GirlScenePhase, Map<GirlSceneAction, SceneCameraSettings>> phases = new EnumMap<>(GirlScenePhase.class);

      private CameraStore sanitized() {
         EnumMap<GirlScenePhase, Map<GirlSceneAction, SceneCameraSettings>> clean = new EnumMap<>(GirlScenePhase.class);
         if (this.phases != null) {
            for (Map.Entry<GirlScenePhase, Map<GirlSceneAction, SceneCameraSettings>> phaseEntry : this.phases.entrySet()) {
               if (phaseEntry.getKey() == null || phaseEntry.getValue() == null) {
                  continue;
               }
               GirlScenePhase normPhase = normalizePhase(phaseEntry.getKey());
               Map<GirlSceneAction, SceneCameraSettings> cleanActions = clean.computeIfAbsent(
                  normPhase, ignored -> new EnumMap<>(GirlSceneAction.class)
               );
               for (Map.Entry<GirlSceneAction, SceneCameraSettings> actionEntry : phaseEntry.getValue().entrySet()) {
                  if (actionEntry.getKey() == null || actionEntry.getValue() == null) {
                     continue;
                  }
                  SceneCameraSettings s = actionEntry.getValue().sanitized();
                  if (!s.isZero()) {
                     cleanActions.put(actionEntry.getKey(), s);
                  }
               }
               if (cleanActions.isEmpty()) {
                  clean.remove(normPhase);
               }
            }
         }
         this.phases = clean;
         return this;
      }
   }

   @Environment(EnvType.CLIENT)
   private static final class SceneCameraSettings {
      private static final SceneCameraSettings ZERO = new SceneCameraSettings();

      private double distance;
      private double height;
      private double side;

      private SceneCameraSettings sanitized() {
         if (!Double.isFinite(this.distance)) {
            this.distance = 0.0;
         }
         if (!Double.isFinite(this.height)) {
            this.height = 0.0;
         }
         if (!Double.isFinite(this.side)) {
            this.side = 0.0;
         }
         return this;
      }

      private boolean isZero() {
         return this.distance == 0.0 && this.height == 0.0 && this.side == 0.0;
      }
   }
}
