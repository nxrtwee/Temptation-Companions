package com.nxrtweetg.sexmod.girls.scene;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Where the player and the girl stand relative to each other in a scene, tuned in-game with the
 * scene editor.
 *
 * <p>All scenes start from clean {@code 0.0} defaults (no preset offsets and no per-phase profile
 * split); optional user adjustments are stored flat per {@code <character>.<scene>}.
 */
public final class GirlSceneLayoutConfig {
   private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("sexmod-jenny-scene-layout.properties");
   private static final String BASE_CHARACTER = "jenny";
   private static final Set<GirlSceneAction> TUNABLE = Set.of(GirlSceneAction.values());
   /** character -> scene -> offsets */
   private static final Map<String, EnumMap<GirlSceneAction, SceneOffsets>> OFFSETS = new HashMap<>();
   private static boolean loaded;

   private GirlSceneLayoutConfig() {
   }

   public static SceneOffsets get(String character, GirlSceneAction action, GirlScenePhase phase) {
      ensureLoaded();
      SceneOffsets own = characterOffsets(character).get(action);
      return own != null ? own : SceneOffsets.ZERO;
   }

   public static void set(String character, GirlSceneAction action, GirlScenePhase phase, double forward, double side, double vertical) {
      if (supportsForTuning(action)) {
         ensureLoaded();
         characterOffsets(character).put(action, new SceneOffsets(forward, side, vertical));
         save();
      }
   }

   public static boolean supportsForTuning(GirlSceneAction action) {
      return TUNABLE.contains(action);
   }

   private static EnumMap<GirlSceneAction, SceneOffsets> characterOffsets(String character) {
      return OFFSETS.computeIfAbsent(character, key -> new EnumMap<>(GirlSceneAction.class));
   }

   private static void ensureLoaded() {
      if (loaded) {
         return;
      }

      loaded = true;
      if (!Files.exists(CONFIG_PATH)) {
         return;
      }

      Properties properties = new Properties();
      try (InputStream input = Files.newInputStream(CONFIG_PATH)) {
         properties.load(input);
      } catch (IOException exception) {
         return;
      }

      for (String character : characterNames(properties)) {
         for (GirlSceneAction action : TUNABLE) {
            load(properties, character, action);
         }
      }
   }

   private static Set<String> characterNames(Properties properties) {
      Set<String> names = new LinkedHashSet<>();
      names.add(BASE_CHARACTER);
      for (String key : properties.stringPropertyNames()) {
         String[] parts = key.split("\\.");
         if (parts.length >= 3) {
            names.add(parts[0]);
         }
      }
      return names;
   }

   private static void load(Properties properties, String character, GirlSceneAction action) {
      String prefix = character + "." + action.legacyId();
      if (!has(properties, prefix)) {
         prefix = character + ".main." + action.legacyId();
         if (!has(properties, prefix)) {
            return;
         }
      }

      characterOffsets(character).put(
         action,
         new SceneOffsets(
            parse(properties.getProperty(prefix + ".forward")),
            parse(properties.getProperty(prefix + ".side")),
            parse(properties.getProperty(prefix + ".vertical"))
         )
      );
   }

   private static boolean has(Properties properties, String prefix) {
      return properties.containsKey(prefix + ".forward") || properties.containsKey(prefix + ".side") || properties.containsKey(prefix + ".vertical");
   }

   private static double parse(String value) {
      if (value == null || value.isBlank()) {
         return 0.0;
      }
      try {
         return Double.parseDouble(value);
      } catch (NumberFormatException exception) {
         return 0.0;
      }
   }

   private static void save() {
      Properties properties = new Properties();
      for (Map.Entry<String, EnumMap<GirlSceneAction, SceneOffsets>> character : OFFSETS.entrySet()) {
         for (Map.Entry<GirlSceneAction, SceneOffsets> scene : character.getValue().entrySet()) {
            String prefix = character.getKey() + "." + scene.getKey().legacyId();
            properties.setProperty(prefix + ".forward", Double.toString(scene.getValue().forward()));
            properties.setProperty(prefix + ".side", Double.toString(scene.getValue().side()));
            properties.setProperty(prefix + ".vertical", Double.toString(scene.getValue().vertical()));
         }
      }

      try {
         Files.createDirectories(CONFIG_PATH.getParent());
         try (OutputStream output = Files.newOutputStream(CONFIG_PATH)) {
            properties.store(output, "Scene layout tuning, keyed by character (0 defaults)");
         }
      } catch (IOException exception) {
      }
   }

   public record SceneOffsets(double forward, double side, double vertical) {
      private static final SceneOffsets ZERO = new SceneOffsets(0.0, 0.0, 0.0);
   }
}
