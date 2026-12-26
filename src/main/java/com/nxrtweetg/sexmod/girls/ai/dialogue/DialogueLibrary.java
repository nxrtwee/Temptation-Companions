package com.nxrtweetg.sexmod.girls.ai.dialogue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nxrtweetg.sexmod.SexmodMod;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.RandomSource;

/**
 * Scalable classpath JSON dialogue library supporting per-character overrides with {@code common}
 * fallbacks and LRU anti-repetition per entity and category.
 *
 * Resource layout: {@code /assets/sexmod/dialogue/<character>_<lang>.json} (e.g. {@code jenny_ru.json}).
 */
public final class DialogueLibrary {
   private static final Map<String, Map<String, List<String>>> PACK_CACHE = new ConcurrentHashMap<>();
   private static final Map<String, Deque<Integer>> RECENT_CACHE = new ConcurrentHashMap<>();
   private static final int RECENT_HISTORY_LIMIT = 14;

   private DialogueLibrary() {
   }

   /** Returns true when a dedicated ambient dialogue pack exists for this character id (e.g. "jenny"). */
   public static boolean hasAmbientPack(String characterId) {
      if (characterId == null || characterId.isEmpty()) {
         return false;
      }
      Map<String, List<String>> ru = loadPack(characterId, "ru");
      Map<String, List<String>> en = loadPack(characterId, "en");
      return !ru.isEmpty() || !en.isEmpty();
   }

   public static String pickLine(
      String characterId, String lang, String category, UUID speakerId, String playerName, RandomSource random
   ) {
      String normLang = (lang != null && lang.startsWith("ru")) ? "ru" : "en";
      List<String> pool = lookup(characterId, normLang, category);
      if (pool.isEmpty() && !"en".equals(normLang)) {
         pool = lookup(characterId, "en", category);
      }
      if (pool.isEmpty()) {
         pool = lookup("common", normLang, category);
      }
      if (pool.isEmpty() && !"en".equals(normLang)) {
         pool = lookup("common", "en", category);
      }
      if (pool.isEmpty()) {
         return null;
      }

      String historyKey = (speakerId != null ? speakerId.toString() : "global") + "|" + characterId + "|" + category;
      Deque<Integer> recent = RECENT_CACHE.computeIfAbsent(historyKey, k -> new ArrayDeque<>());

      int chosenIndex;
      if (pool.size() == 1) {
         chosenIndex = 0;
      } else {
         int maxRemember = Math.min(RECENT_HISTORY_LIMIT, pool.size() - 1);
         while (recent.size() > maxRemember) {
            recent.pollFirst();
         }
         int attempts = 0;
         do {
            chosenIndex = random.nextInt(pool.size());
            attempts++;
         } while (recent.contains(chosenIndex) && attempts < 16);
         recent.addLast(chosenIndex);
         while (recent.size() > maxRemember) {
            recent.pollFirst();
         }
      }

      String line = pool.get(chosenIndex);
      if (playerName != null && !playerName.isEmpty()) {
         line = line.replace("{player}", playerName);
      }
      return line;
   }

   public static int categoryCount(String characterId, String lang) {
      return loadPack(characterId, lang).size();
   }

   public static int lineCount(String characterId, String lang) {
      int total = 0;
      for (List<String> list : loadPack(characterId, lang).values()) {
         total += list.size();
      }
      return total;
   }

   private static List<String> lookup(String characterId, String lang, String category) {
      Map<String, List<String>> pack = loadPack(characterId, lang);
      List<String> lines = pack.get(category);
      return lines != null ? lines : List.of();
   }

   private static Map<String, List<String>> loadPack(String characterId, String lang) {
      String key = characterId + "_" + lang;
      return PACK_CACHE.computeIfAbsent(key, DialogueLibrary::readPackFromClasspath);
   }

   private static Map<String, List<String>> readPackFromClasspath(String key) {
      String path = "/assets/sexmod/dialogue/" + key + ".json";
      try (InputStream stream = DialogueLibrary.class.getResourceAsStream(path)) {
         if (stream == null) {
            return Map.of();
         }
         try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonObject categories = root.getAsJsonObject("categories");
            if (categories == null) {
               return Map.of();
            }
            Map<String, List<String>> result = new HashMap<>();
            for (Map.Entry<String, JsonElement> entry : categories.entrySet()) {
               if (!entry.getValue().isJsonArray()) {
                  continue;
               }
               JsonArray arr = entry.getValue().getAsJsonArray();
               List<String> lines = new ArrayList<>(arr.size());
               for (JsonElement el : arr) {
                  if (el.isJsonPrimitive()) {
                     String s = el.getAsString().trim();
                     if (!s.isEmpty()) {
                        lines.add(s);
                     }
                  }
               }
               if (!lines.isEmpty()) {
                  result.put(entry.getKey(), List.copyOf(lines));
               }
            }
            SexmodMod.LOGGER.debug("Loaded dialogue pack {} ({} categories)", key, result.size());
            return Map.copyOf(result);
         }
      } catch (Throwable t) {
         SexmodMod.LOGGER.warn("Failed to load dialogue pack {}: {}", path, t.getMessage());
         return Map.of();
      }
   }
}
