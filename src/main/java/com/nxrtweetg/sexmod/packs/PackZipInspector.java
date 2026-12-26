package com.nxrtweetg.sexmod.packs;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedCharacter;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedGeoSlot;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedScene;
import com.nxrtweetg.sexmod.packs.CustomPackModels.DetectedTake;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackInspectionResult;
import com.nxrtweetg.sexmod.packs.CustomPackModels.PackKind;
import com.nxrtweetg.sexmod.packs.CustomPackModels.TakeStatus;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/**
 * Inspects legacy 1.12.2 and modern 26.x resource-pack ZIPs using {@link java.util.zip.ZipFile}
 * (which tolerates obfuscated anti-unzip ZIP headers that crash Windows Explorer, Python and .NET).
 *
 * <p>Performs structural animation fingerprinting against the mod's built-in jar animations so
 * reworked scenes (like Wheelbarrow replacing {@code cat.sitting_*}) are detected reliably even
 * when filenames and animation keys match built-in ones.
 */
public final class PackZipInspector {
   private static final Pattern GEO_PATH = Pattern.compile(
      "^assets/sexmod/(?:geckolib/models|geo)/([^/]+)/(?:.+/)?([^/]+\\.geo\\.json)$",
      Pattern.CASE_INSENSITIVE
   );
   private static final Pattern ANIM_PATH = Pattern.compile(
      "^assets/sexmod/(?:geckolib/animations|animations)/([^/]+)/(?:.+/)?([^/]+\\.animation\\.json)$",
      Pattern.CASE_INSENSITIVE
   );
   private static final Pattern TEX_ENTITY_PATH = Pattern.compile(
      "^assets/sexmod/textures/entity/([^/]+)/(?:.+/)?([^/]+\\.png)$",
      Pattern.CASE_INSENSITIVE
   );
   private static final Set<String> CORE_ANIM_SUFFIXES = Set.of(
      "null", "idle", "walk", "fastwalk", "run", "backwards_walk", "fly", "fly2", "ride", "sit",
      "downed", "fhappy", "attack0", "attack1", "attack2", "bowcharge", "throwpearl", "throw_pearl",
      "wave", "wave_idle", "fortnite", "payment", "paymentbackpack", "payment_backpack", "sitdown",
      "sitdownidle", "summon", "summon_sand", "summon_normal", "summon_normal_wait", "summon_wait",
      "rich", "rich_normal", "wait", "strip", "strip2", "talk_horny", "talk_horny2", "talk_idle", "talk_idle2", "talk_response", "tail"
   );
   private static final Set<String> KEY_POSE_BONES = Set.of(
      "torso", "hip", "head", "body", "upperbody", "legl", "legr", "arml", "armr",
      "torso2", "head2", "leftleg", "rightleg", "leftarm", "rightarm"
   );
   private static final String[] BUILTIN_ANIM_NAMESPACES = {
      "jenny", "ellie", "bia", "cat", "slime", "bee", "allie", "kobold", "goblin", "galath", "manglelie", "hikari", "sora"
   };

   private static Map<String, JsonObject> BUILTIN_ANIMS;

   private PackZipInspector() {
   }

   public static String canonicalCharId(String raw) {
      if (raw == null) {
         return "";
      }
      String s = raw.trim().toLowerCase(Locale.ROOT);
      return switch (s) {
         case "cat" -> "luna";
         default -> s;
      };
   }

   public static String animNamespaceForChar(String charId) {
      if (charId == null) {
         return "jenny";
      }
      String s = charId.trim().toLowerCase(Locale.ROOT);
      return "luna".equals(s) ? "cat" : s;
   }

   private static synchronized Map<String, JsonObject> builtinAnimations() {
      if (BUILTIN_ANIMS != null) {
         return BUILTIN_ANIMS;
      }
      Map<String, JsonObject> map = new HashMap<>();
      for (String ns : BUILTIN_ANIM_NAMESPACES) {
         String path = "/assets/sexmod/geckolib/animations/" + ns + "/" + ns + ".animation.json";
         try (InputStream is = PackZipInspector.class.getResourceAsStream(path)) {
            if (is == null) {
               continue;
            }
            try (InputStreamReader r = new InputStreamReader(is, StandardCharsets.UTF_8)) {
               JsonElement root = JsonParser.parseReader(r);
               if (root.isJsonObject() && root.getAsJsonObject().has("animations")) {
                  JsonObject anims = root.getAsJsonObject().getAsJsonObject("animations");
                  for (Map.Entry<String, JsonElement> e : anims.entrySet()) {
                     if (e.getValue().isJsonObject()) {
                        map.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsJsonObject());
                     }
                  }
               }
            }
         } catch (Exception e) {
            SexmodMod.LOGGER.warn("PackZipInspector: failed to read built-in animations at {}", path, e);
         }
      }
      BUILTIN_ANIMS = map;
      return BUILTIN_ANIMS;
   }

   public static String md5Hex(File file) {
      try (InputStream is = java.nio.file.Files.newInputStream(file.toPath())) {
         MessageDigest md = MessageDigest.getInstance("MD5");
         byte[] buf = new byte[16384];
         int n;
         while ((n = is.read(buf)) > 0) {
            md.update(buf, 0, n);
         }
         byte[] digest = md.digest();
         StringBuilder sb = new StringBuilder(digest.length * 2);
         for (byte b : digest) {
            sb.append(String.format("%02x", b));
         }
         return sb.toString();
      } catch (Exception e) {
         return "";
      }
   }

   public static String stripBom(String s) {
      return s != null && s.startsWith("\ufeff") ? s.substring(1) : s;
   }

   public static String stripFormattingCodes(String s) {
      return s == null ? "" : s.replaceAll("§[0-9a-fklmnorA-FKLMNOR]", "").trim();
   }

   public static boolean isJunkPath(String path) {
      String lower = path.toLowerCase(Locale.ROOT);
      return lower.contains("__macosx/")
         || lower.endsWith(".bak")
         || lower.endsWith("~")
         || lower.endsWith("thumbs.db")
         || lower.endsWith(".ds_store");
   }

   /** Inspects a resource-pack ZIP file safely without extracting anything to disk. */
   public static PackInspectionResult inspect(File zipFile, Set<String> existingMd5s) {
      String md5 = md5Hex(zipFile);
      String fileName = zipFile.getName();
      String title = cleanFileNameTitle(fileName);
      String desc = "";
      int packFormat = 3;
      boolean obfuscated = detectObfuscatedZipHeaders(zipFile);
      Set<String> packWarnings = new LinkedHashSet<>();
      if (obfuscated) {
         packWarnings.add(CustomPackModels.WARN_OBFUSCATED_ZIP);
      }
      if (!md5.isEmpty() && existingMd5s != null && existingMd5s.contains(md5)) {
         packWarnings.add(CustomPackModels.WARN_DUPLICATE_PACK);
      }

      List<String> ignored = new ArrayList<>();
      List<String> animPaths = new ArrayList<>();
      List<String> soundPaths = new ArrayList<>();
      boolean hasSoundsJson = false;
      byte[] packIcon = null;

      Map<String, List<DetectedGeoSlot>> geoSlotsByChar = new LinkedHashMap<>();
      Map<String, byte[]> geoRawBytesByPath = new HashMap<>();
      Map<String, List<String>> texByChar = new LinkedHashMap<>();
      List<DetectedTake> allTakes = new ArrayList<>();

      try (ZipFile zf = new ZipFile(zipFile, StandardCharsets.UTF_8)) {
         Enumeration<? extends ZipEntry> entries = zf.entries();
         while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            if (entry.isDirectory()) {
               continue;
            }
            String rawPath = entry.getName().replace('\\', '/');
            if (isJunkPath(rawPath)) {
               ignored.add(rawPath);
               packWarnings.add(CustomPackModels.WARN_JUNK_IGNORED);
               continue;
            }
            String normPath = stripLeadingWrapper(rawPath);
            String lower = normPath.toLowerCase(Locale.ROOT);

            if (lower.equals("pack.mcmeta")) {
               try {
                  String raw = readEntryText(zf, entry, packWarnings);
                  JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                  JsonObject packObj = obj.getAsJsonObject("pack");
                  if (packObj != null) {
                     if (packObj.has("pack_format")) {
                        packFormat = packObj.get("pack_format").getAsInt();
                     }
                     if (packObj.has("description") && packObj.get("description").isJsonPrimitive()) {
                        desc = stripFormattingCodes(packObj.get("description").getAsString()).replace('\n', ' ').trim();
                     }
                  }
               } catch (Exception e) {
                  packWarnings.add(CustomPackModels.WARN_PARSE_ERROR);
               }
               continue;
            }

            if (lower.equals("pack.png")) {
               try {
                  packIcon = readEntryBytes(zf, entry);
               } catch (Exception ignoredEx) {
               }
               continue;
            }

            if (lower.startsWith("assets/sexmod/textures/gui/")) {
               ignored.add(normPath);
               packWarnings.add(CustomPackModels.WARN_LEGACY_GUI_IGNORED);
               continue;
            }
            if (lower.startsWith("assets/sexmod/structures/") || lower.endsWith(".nbt")) {
               ignored.add(normPath);
               packWarnings.add(CustomPackModels.WARN_STRUCTURES_IGNORED);
               continue;
            }
            if (lower.startsWith("assets/sexmod/lang/")) {
               ignored.add(normPath);
               packWarnings.add(CustomPackModels.WARN_LEGACY_LANG_IGNORED);
               continue;
            }
            if (lower.equals("assets/sexmod/sounds.json")) {
               hasSoundsJson = true;
               continue;
            }
            if (lower.startsWith("assets/sexmod/sounds/") && lower.endsWith(".ogg")) {
               soundPaths.add(rawPath);
               continue;
            }

            Matcher gm = GEO_PATH.matcher(normPath);
            if (gm.matches()) {
               String charDir = gm.group(1).toLowerCase(Locale.ROOT);
               String geoName = gm.group(2).toLowerCase(Locale.ROOT);
               if (normPath.split("/").length > 5) {
                  packWarnings.add(CustomPackModels.WARN_NESTED_PATH_FIXED);
               }
               try {
                  byte[] rawBytes = readEntryBytes(zf, entry);
                  geoRawBytesByPath.put(rawPath, rawBytes);
                  String txt = stripBom(new String(rawBytes, StandardCharsets.UTF_8));
                  DetectedGeoSlot slot = parseGeoSlot(charDir, geoName, rawPath, txt, packWarnings);
                  if (slot != null) {
                     geoSlotsByChar.computeIfAbsent(canonicalCharId(charDir), k -> new ArrayList<>()).add(slot);
                  }
               } catch (Exception e) {
                  packWarnings.add(CustomPackModels.WARN_PARSE_ERROR);
               }
               continue;
            }

            Matcher am = ANIM_PATH.matcher(normPath);
            if (am.matches()) {
               String animDir = am.group(1).toLowerCase(Locale.ROOT);
               if (normPath.split("/").length > 5) {
                  packWarnings.add(CustomPackModels.WARN_NESTED_PATH_FIXED);
               }
               animPaths.add(rawPath);
               try {
                  String txt = readEntryText(zf, entry, packWarnings);
                  allTakes.addAll(analyzeAnimationFile(animDir, txt));
               } catch (Exception e) {
                  packWarnings.add(CustomPackModels.WARN_PARSE_ERROR);
               }
               continue;
            }

            Matcher tm = TEX_ENTITY_PATH.matcher(normPath);
            if (tm.matches()) {
               String charDir = tm.group(1).toLowerCase(Locale.ROOT);
               texByChar.computeIfAbsent(canonicalCharId(charDir), k -> new ArrayList<>()).add(rawPath);
               // Check indexed/palette PNGs so importer knows to convert to RGBA
               try {
                  byte[] pngBytes = readEntryBytes(zf, entry);
                  var img = ImageIO.read(new ByteArrayInputStream(pngBytes));
                  if (img != null && img.getColorModel() instanceof java.awt.image.IndexColorModel) {
                     packWarnings.add(CustomPackModels.WARN_PALETTE_PNG);
                  }
               } catch (Exception ignoredEx) {
               }
            }
         }
      } catch (Exception e) {
         SexmodMod.LOGGER.warn("PackZipInspector: failed to open {}", zipFile, e);
         packWarnings.add(CustomPackModels.WARN_PARSE_ERROR);
      }

      // Build DetectedCharacter entries
      List<DetectedCharacter> characters = new ArrayList<>();
      Set<String> allCharIds = new LinkedHashSet<>();
      allCharIds.addAll(geoSlotsByChar.keySet());
      for (String c : texByChar.keySet()) {
         if (!geoSlotsByChar.containsKey(c) && !allTakes.isEmpty()) {
            continue; // texture-only without geo isn't a standalone character unless paired
         }
         allCharIds.add(c);
      }

      for (String charId : allCharIds) {
         List<DetectedGeoSlot> slots = new ArrayList<>(geoSlotsByChar.getOrDefault(charId, List.of()));
         List<String> texList = texByChar.getOrDefault(charId, List.of());
         if (slots.isEmpty() && texList.isEmpty()) {
            continue;
         }
         String primaryTex = findPrimaryTexture(charId, texList);
         List<String> extraTex = new ArrayList<>(texList);
         if (primaryTex != null) {
            extraTex.remove(primaryTex);
         }

         boolean hasDressed = false;
         boolean hasNude = false;
         byte[] dressedBytes = null;
         byte[] nudeBytes = null;
         List<String> charWarns = new ArrayList<>();

         for (DetectedGeoSlot s : slots) {
            if ("dressed".equals(s.role()) || "armored".equals(s.role())) {
               hasDressed = true;
               dressedBytes = geoRawBytesByPath.get(s.zipPath());
            } else if ("nude".equals(s.role())) {
               hasNude = true;
               nudeBytes = geoRawBytesByPath.get(s.zipPath());
            } else {
               hasDressed = true;
               hasNude = true;
            }
            for (String w : s.warnings()) {
               if (!charWarns.contains(w)) {
                  charWarns.add(w);
               }
               packWarnings.add(w);
            }
         }
         boolean identicalDN = false;
         if (dressedBytes != null && nudeBytes != null && Arrays.equals(dressedBytes, nudeBytes)) {
            identicalDN = true;
            charWarns.add(CustomPackModels.WARN_IDENTICAL_DRESSED_NUDE);
            packWarnings.add(CustomPackModels.WARN_IDENTICAL_DRESSED_NUDE);
         }
         if (hasDressed && !hasNude) {
            charWarns.add(CustomPackModels.WARN_MISSING_NUDE);
            packWarnings.add(CustomPackModels.WARN_MISSING_NUDE);
         }

         String displayGuess = guessDisplayName(charId, desc, fileName);
         characters.add(new DetectedCharacter(charId, displayGuess, slots, primaryTex, extraTex, hasDressed, hasNude, identicalDN, charWarns));
      }

      // Group analyzed takes into logical scenes
      List<DetectedScene> scenes = groupScenes(allTakes);

      // Classify PackKind
      boolean hasAnyModels = characters.stream().anyMatch(c -> !c.geoSlots().isEmpty());
      boolean hasNotableScenes = scenes.stream().anyMatch(s -> !s.coreAnimation() && s.hasAnyChange());
      PackKind kind;
      if (characters.size() >= 2) {
         kind = PackKind.MULTI_BUNDLE;
      } else if (!hasAnyModels && !soundPaths.isEmpty() && animPaths.isEmpty()) {
         kind = PackKind.SOUNDS_ONLY;
      } else if (!hasAnyModels && !animPaths.isEmpty()) {
         kind = PackKind.SCENES_ONLY;
      } else if (hasAnyModels && hasNotableScenes) {
         kind = PackKind.MODEL_AND_SCENES;
      } else {
         kind = PackKind.SKIN_ONLY;
      }

      return new PackInspectionResult(
         zipFile.getAbsolutePath(),
         fileName,
         md5,
         title,
         desc,
         packFormat,
         kind,
         obfuscated,
         characters,
         scenes,
         animPaths,
         soundPaths,
         hasSoundsJson,
         ignored,
         new ArrayList<>(packWarnings),
         packIcon
      );
   }

   /** Detects obfuscated ZIP local-header filename mismatches used by many 1.12.2 sexmod packs. */
   private static boolean detectObfuscatedZipHeaders(File zipFile) {
      try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(zipFile, "r")) {
         // Check EOCD disk number != 0 (triggers ".NET split or spanned archives")
         long pos = Math.max(0, raf.length() - 65557);
         raf.seek(pos);
         byte[] tail = new byte[(int)(raf.length() - pos)];
         raf.readFully(tail);
         for (int i = tail.length - 22; i >= 0; i--) {
            if (tail[i] == 'P' && tail[i + 1] == 'K' && tail[i + 2] == 5 && tail[i + 3] == 6) {
               int diskNo = (tail[i + 4] & 0xFF) | ((tail[i + 5] & 0xFF) << 8);
               if (diskNo != 0) {
                  return true;
               }
               // Also compare first CD entry name with its local header name
               long cdOff = ((tail[i + 16] & 0xFFL)) | ((tail[i + 17] & 0xFFL) << 8)
                  | ((tail[i + 18] & 0xFFL) << 16) | ((tail[i + 19] & 0xFFL) << 24);
               if (cdOff >= 0 && cdOff + 46 < raf.length()) {
                  raf.seek(cdOff);
                  byte[] cd = new byte[128];
                  int read = raf.read(cd);
                  if (read >= 46 && cd[0] == 'P' && cd[1] == 'K' && cd[2] == 1 && cd[3] == 2) {
                     int cdFnLen = (cd[28] & 0xFF) | ((cd[29] & 0xFF) << 8);
                     long lhOff = ((cd[42] & 0xFFL)) | ((cd[43] & 0xFFL) << 8)
                        | ((cd[44] & 0xFFL) << 16) | ((cd[45] & 0xFFL) << 24);
                     if (cdFnLen > 0 && 46 + cdFnLen <= read && lhOff >= 0 && lhOff + 30 < raf.length()) {
                        String cdName = new String(cd, 46, cdFnLen, StandardCharsets.UTF_8);
                        raf.seek(lhOff);
                        byte[] lh = new byte[30 + cdFnLen];
                        int lread = raf.read(lh);
                        if (lread >= 30 && lh[0] == 'P' && lh[1] == 'K' && lh[2] == 3 && lh[3] == 4) {
                           int lhFnLen = (lh[26] & 0xFF) | ((lh[27] & 0xFF) << 8);
                           if (lhFnLen != cdFnLen) {
                              return true;
                           }
                           String lhName = new String(lh, 30, Math.min(lhFnLen, lread - 30), StandardCharsets.UTF_8);
                           return !cdName.equals(lhName);
                        }
                     }
                  }
               }
               break;
            }
         }
      } catch (Exception ignored) {
      }
      return false;
   }

   private static String stripLeadingWrapper(String path) {
      int idx = path.toLowerCase(Locale.ROOT).indexOf("assets/");
      if (idx > 0) {
         return path.substring(idx);
      }
      return path;
   }

   private static byte[] readEntryBytes(ZipFile zf, ZipEntry entry) throws Exception {
      try (InputStream is = zf.getInputStream(entry)) {
         return is.readAllBytes();
      }
   }

   private static String readEntryText(ZipFile zf, ZipEntry entry, Set<String> warnings) throws Exception {
      String raw = new String(readEntryBytes(zf, entry), StandardCharsets.UTF_8);
      if (raw.startsWith("\ufeff")) {
         warnings.add(CustomPackModels.WARN_BOM_STRIPPED);
         return raw.substring(1);
      }
      return raw;
   }

   private static DetectedGeoSlot parseGeoSlot(String charDir, String fileName, String zipPath, String jsonText, Set<String> packWarnings) {
      JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
      JsonArray mg = root.getAsJsonArray("minecraft:geometry");
      if (mg == null || mg.isEmpty()) {
         return null;
      }
      JsonObject g0 = mg.get(0).getAsJsonObject();
      JsonObject desc = g0.has("description") ? g0.getAsJsonObject("description") : new JsonObject();
      String identifier = desc.has("identifier") ? desc.get("identifier").getAsString() : "";
      int texW = desc.has("texture_width") ? desc.get("texture_width").getAsInt() : 64;
      int texH = desc.has("texture_height") ? desc.get("texture_height").getAsInt() : 64;
      JsonArray bones = g0.has("bones") ? g0.getAsJsonArray("bones") : new JsonArray();
      int cubeCount = 0;
      for (JsonElement be : bones) {
         if (be.isJsonObject() && be.getAsJsonObject().has("cubes")) {
            cubeCount += be.getAsJsonObject().getAsJsonArray("cubes").size();
         }
      }

      List<String> slotWarns = new ArrayList<>();
      if (texW >= 1024 || texH >= 1024) {
         slotWarns.add(CustomPackModels.WARN_UV_TEX_4096);
      }
      String idLower = identifier.toLowerCase(Locale.ROOT);
      String dirLower = charDir.toLowerCase(Locale.ROOT);
      if (!idLower.isEmpty() && !idLower.contains(dirLower)
         && !("cat".equals(dirLower) && idLower.contains("cat"))
         && !("bia".equals(dirLower) && idLower.contains("jenny"))
         && idLower.contains("jenny") && !"jenny".equals(dirLower)) {
         slotWarns.add(CustomPackModels.WARN_GEO_ID_MISMATCH);
      } else if ("bia".equals(dirLower) && idLower.contains("jenny")) {
         slotWarns.add(CustomPackModels.WARN_GEO_ID_MISMATCH);
      }

      String role;
      if (fileName.contains("nude")) {
         role = "nude";
      } else if (fileName.contains("armored")) {
         role = "armored";
      } else if (fileName.contains("dressed")) {
         role = "dressed";
      } else if (fileName.contains("lamp")) {
         role = "prop";
      } else {
         role = "default";
      }

      packWarnings.addAll(slotWarns);
      return new DetectedGeoSlot(canonicalCharId(charDir), role, zipPath, fileName, identifier, texW, texH, bones.size(), cubeCount, false, slotWarns);
   }

   private static String findPrimaryTexture(String charId, List<String> texList) {
      if (texList.isEmpty()) {
         return null;
      }
      String ns = animNamespaceForChar(charId);
      for (String p : texList) {
         String fn = p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
         if (fn.equals(ns + ".png") || fn.equals(charId + ".png")) {
            return p;
         }
      }
      for (String p : texList) {
         String fn = p.substring(p.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
         if (!fn.contains("hand") && !fn.contains("lamp")) {
            return p;
         }
      }
      return texList.get(0);
   }

   private static List<DetectedTake> analyzeAnimationFile(String fallbackDir, String jsonText) {
      List<DetectedTake> result = new ArrayList<>();
      JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
      JsonObject anims = root.getAsJsonObject("animations");
      if (anims == null) {
         return result;
      }
      Map<String, JsonObject> builtins = builtinAnimations();

      for (Map.Entry<String, JsonElement> e : anims.entrySet()) {
         if (!e.getValue().isJsonObject()) {
            continue;
         }
         String animKey = e.getKey();
         JsonObject packAnim = e.getValue().getAsJsonObject();
         String[] parts = animKey.split("\\.");
         String ns = parts.length >= 3 ? parts[1].toLowerCase(Locale.ROOT) : fallbackDir;
         String suffix = parts.length >= 3 ? parts[2].toLowerCase(Locale.ROOT) : animKey.toLowerCase(Locale.ROOT);
         String sceneGroup = sceneGroupOf(suffix);
         float packLen = readAnimLength(packAnim);
         int packSfx = countSoundEffects(packAnim);

         JsonObject builtin = builtins.get(animKey.toLowerCase(Locale.ROOT));
         if (builtin == null) {
            int boneCount = packAnim.has("bones") ? packAnim.getAsJsonObject("bones").size() : 0;
            result.add(new DetectedTake(animKey, ns, suffix, sceneGroup, packLen, 0.0F, 999.0F, boneCount, 0, boneCount, packSfx, 0, TakeStatus.NEW));
            continue;
         }

         float builtinLen = readAnimLength(builtin);
         int builtinSfx = countSoundEffects(builtin);
         PoseComparison cmp = comparePoses(builtin, packAnim);
         float durDelta = Math.abs(packLen - builtinLen);

         TakeStatus status;
         if (durDelta > 0.05F || cmp.maxDelta >= 15.0F || cmp.timingChanged >= 2) {
            status = TakeStatus.REWORKED;
         } else if (cmp.maxDelta > 0.5F || cmp.boneSetDiff > 0 || packSfx != builtinSfx) {
            status = TakeStatus.MINOR;
         } else {
            status = TakeStatus.IDENTICAL;
         }

         result.add(new DetectedTake(
            animKey, ns, suffix, sceneGroup, packLen, builtinLen,
            cmp.maxDelta, cmp.keyBonesChanged, cmp.timingChanged, cmp.boneSetDiff,
            packSfx, builtinSfx, status
         ));
      }
      return result;
   }

   private static float readAnimLength(JsonObject anim) {
      if (anim.has("animation_length") && anim.get("animation_length").isJsonPrimitive()) {
         try {
            return anim.get("animation_length").getAsFloat();
         } catch (Exception ignored) {
         }
      }
      return 0.0F;
   }

   private static int countSoundEffects(JsonObject anim) {
      return anim.has("sound_effects") && anim.get("sound_effects").isJsonObject()
         ? anim.getAsJsonObject("sound_effects").size()
         : 0;
   }

   private record PoseComparison(float maxDelta, int keyBonesChanged, int timingChanged, int boneSetDiff) {
   }

   private static PoseComparison comparePoses(JsonObject a1, JsonObject a2) {
      JsonObject b1 = a1.has("bones") && a1.get("bones").isJsonObject() ? a1.getAsJsonObject("bones") : new JsonObject();
      JsonObject b2 = a2.has("bones") && a2.get("bones").isJsonObject() ? a2.getAsJsonObject("bones") : new JsonObject();

      Set<String> s1 = new LinkedHashSet<>();
      b1.keySet().forEach(k -> s1.add(k.toLowerCase(Locale.ROOT)));
      Set<String> s2 = new LinkedHashSet<>();
      b2.keySet().forEach(k -> s2.add(k.toLowerCase(Locale.ROOT)));

      Set<String> symDiff = new LinkedHashSet<>(s1);
      for (String k : s2) {
         if (!symDiff.remove(k)) {
            symDiff.add(k);
         }
      }

      Map<String, JsonObject> m1 = lowerMap(b1);
      Map<String, JsonObject> m2 = lowerMap(b2);
      float maxDelta = 0.0F;
      int keyChanged = 0;
      int timingChanged = 0;

      for (String bn : KEY_POSE_BONES) {
         JsonObject jb1 = m1.get(bn);
         JsonObject jb2 = m2.get(bn);
         if (jb1 == null || jb2 == null) {
            continue;
         }
         Map<String, float[]> p1 = sampleBone(jb1);
         Map<String, float[]> p2 = sampleBone(jb2);
         if (p1.equals(p2)) {
            continue;
         }
         boolean changed = false;
         if (!p1.keySet().equals(p2.keySet())) {
            timingChanged++;
            changed = true;
         }
         for (String k : p1.keySet()) {
            float[] v1 = p1.get(k);
            float[] v2 = p2.get(k);
            if (v2 == null || v1.length != v2.length) {
               continue;
            }
            for (int i = 0; i < v1.length; i++) {
               float d = Math.abs(v1[i] - v2[i]);
               if (d > maxDelta) {
                  maxDelta = d;
               }
               if (d > 0.2F) {
                  changed = true;
               }
            }
         }
         if (changed) {
            keyChanged++;
         }
      }

      return new PoseComparison(Math.round(maxDelta * 10.0F) / 10.0F, keyChanged, timingChanged, symDiff.size());
   }

   private static Map<String, JsonObject> lowerMap(JsonObject obj) {
      Map<String, JsonObject> m = new HashMap<>();
      for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
         if (e.getValue().isJsonObject()) {
            m.put(e.getKey().toLowerCase(Locale.ROOT), e.getValue().getAsJsonObject());
         }
      }
      return m;
   }

   private static Map<String, float[]> sampleBone(JsonObject bone) {
      Map<String, float[]> out = new TreeMap<>();
      for (String ch : new String[]{"rotation", "position"}) {
         JsonElement cv = bone.get(ch);
         if (cv == null) {
            continue;
         }
         if (cv.isJsonArray()) {
            float[] v = parseVec(cv.getAsJsonArray());
            if (v != null) {
               out.put("c:" + ch, v);
            }
         } else if (cv.isJsonObject()) {
            JsonObject co = cv.getAsJsonObject();
            if (co.has("vector") && co.get("vector").isJsonArray()) {
               float[] v = parseVec(co.getAsJsonArray("vector"));
               if (v != null) {
                  out.put("c:" + ch, v);
               }
            } else {
               for (Map.Entry<String, JsonElement> te : co.entrySet()) {
                  float[] v = null;
                  if (te.getValue().isJsonArray()) {
                     v = parseVec(te.getValue().getAsJsonArray());
                  } else if (te.getValue().isJsonObject() && te.getValue().getAsJsonObject().has("vector")
                     && te.getValue().getAsJsonObject().get("vector").isJsonArray()) {
                     v = parseVec(te.getValue().getAsJsonObject().getAsJsonArray("vector"));
                  }
                  if (v != null) {
                     String tKey = te.getKey();
                     try {
                        tKey = String.format(Locale.ROOT, "%.2f", Float.parseFloat(tKey));
                     } catch (NumberFormatException ignored) {
                     }
                     out.put(tKey + ":" + ch, v);
                  }
               }
            }
         }
      }
      return out;
   }

   private static float[] parseVec(JsonArray arr) {
      float[] out = new float[Math.min(3, arr.size())];
      for (int i = 0; i < out.length; i++) {
         JsonElement el = arr.get(i);
         if (el.isJsonPrimitive() && el.getAsJsonPrimitive().isNumber()) {
            out[i] = Math.round(el.getAsFloat() * 10.0F) / 10.0F;
         } else {
            return null;
         }
      }
      return out;
   }

   public static String sceneGroupOf(String suffix) {
      if (suffix == null) {
         return "unknown";
      }
      String s = suffix.toLowerCase(Locale.ROOT);
      if (s.startsWith("prone_doggy")) return "prone_doggy";
      if (s.startsWith("reverse_cowgirl")) return "reverse_cowgirl";
      if (s.startsWith("kobold_blowjob")) return "kobold_blowjob";
      if (s.startsWith("kobold_anal")) return "kobold_anal";
      if (s.startsWith("mating_press")) return "mating_press";
      if (s.startsWith("touch_boobs")) return "touch_boobs";
      if (s.startsWith("deepthroat")) return "deepthroat";
      if (s.startsWith("missionary")) return "missionary";
      if (s.startsWith("blowjob")) return "blowjob";
      if (s.startsWith("paizuri") || s.startsWith("boobjob")) return "boobjob";
      if (s.startsWith("cowgirl")) return "cowgirl";
      if (s.startsWith("doggy")) return "doggy";
      if (s.startsWith("anal_alt")) return "anal_alt";
      if (s.startsWith("anal")) return "anal";
      if (s.startsWith("sitting_alt")) return "sitting_alt";
      if (s.startsWith("sitting")) return "sitting";
      if (s.startsWith("head_pat") || s.startsWith("headpat")) return "headpat";
      if (s.startsWith("carry")) return "facefuck";
      if (s.startsWith("nelson")) return "nelson";
      if (s.startsWith("strip")) return "strip";
      if (s.startsWith("sex_")) return "bee_sex";
      if (CORE_ANIM_SUFFIXES.contains(s)) return "core";
      return s;
   }

   private static List<DetectedScene> groupScenes(List<DetectedTake> takes) {
      Map<String, List<DetectedTake>> grouped = new LinkedHashMap<>();
      for (DetectedTake t : takes) {
         String key = t.namespace() + ":" + t.sceneGroup();
         grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(t);
      }
      List<DetectedScene> out = new ArrayList<>();
      for (Map.Entry<String, List<DetectedTake>> e : grouped.entrySet()) {
         List<DetectedTake> list = e.getValue();
         String ns = list.get(0).namespace();
         String grp = list.get(0).sceneGroup();
         int nNew = 0, nRew = 0, nMin = 0;
         float maxD = 0.0F, maxDurD = 0.0F;
         for (DetectedTake t : list) {
            switch (t.status()) {
               case NEW -> nNew++;
               case REWORKED -> nRew++;
               case MINOR -> nMin++;
               default -> {}
            }
            if (t.status() != TakeStatus.NEW) {
               maxD = Math.max(maxD, t.maxPoseDelta());
               maxDurD = Math.max(maxDurD, Math.abs(t.durationSec() - t.builtinDurationSec()));
            }
         }
         boolean isCore = "core".equals(grp);
         String matched = isCore ? "" : matchBaseAction(grp);
         out.add(new DetectedScene(grp, ns, matched, list, nNew, nRew, nMin, maxD, maxDurD, isCore));
      }
      out.sort(Comparator.comparingInt((DetectedScene s) -> s.coreAnimation() ? 2 : (s.hasNotableChange() ? 0 : (s.hasAnyChange() ? 1 : 3)))
         .thenComparing(DetectedScene::sceneGroup));
      return out;
   }

   private static final Set<String> KNOWN_SCENE_ACTIONS = Set.of(
      "blowjob", "kobold_blowjob", "deepthroat", "facefuck", "boobjob", "touch_boobs",
      "doggy", "prone_doggy", "anal", "anal_alt", "kobold_anal", "sitting", "sitting_alt",
      "missionary", "mating_press", "reverse_cowgirl", "cowgirl", "bee_sex", "nelson",
      "threesome", "strip", "headpat"
   );

   private static String matchBaseAction(String group) {
      return KNOWN_SCENE_ACTIONS.contains(group) ? group : "";
   }

   private static String cleanFileNameTitle(String fileName) {
      String s = fileName.replaceAll("(?i)\\.zip$", "").replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
      return s.isEmpty() ? fileName : s;
   }

   private static String guessDisplayName(String charId, String desc, String fileName) {
      if (desc != null && !desc.isEmpty()) {
         Matcher m = Pattern.compile("\\bas\\s+([A-Za-z0-9_]+)", Pattern.CASE_INSENSITIVE).matcher(desc);
         if (m.find()) {
            return m.group(1);
         }
      }
      String clean = cleanFileNameTitle(fileName);
      if (clean.length() >= 2 && clean.length() <= 24 && !clean.matches("[0-9a-f]{16,}")) {
         return clean;
      }
      return charId.isEmpty() ? "Custom" : Character.toUpperCase(charId.charAt(0)) + charId.substring(1);
   }
}
