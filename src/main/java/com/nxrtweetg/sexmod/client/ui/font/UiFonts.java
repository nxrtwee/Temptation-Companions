package com.nxrtweetg.sexmod.client.ui.font;

import java.util.EnumMap;
import java.util.Map;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** Global registry of Inter SDF font weights used across all Temptation Companions screens. */
@OnlyIn(Dist.CLIENT)
public final class UiFonts {
   private static final Map<UiFontWeight, UiSdfFont> FONTS = new EnumMap<>(UiFontWeight.class);

   private UiFonts() {
   }

   public static UiSdfFont get(UiFontWeight weight) {
      return FONTS.computeIfAbsent(weight, UiSdfFont::new);
   }

   public static UiSdfFont regular() {
      return get(UiFontWeight.REGULAR);
   }

   public static UiSdfFont medium() {
      return get(UiFontWeight.MEDIUM);
   }

   public static UiSdfFont semibold() {
      return get(UiFontWeight.SEMIBOLD);
   }

   public static UiSdfFont bold() {
      return get(UiFontWeight.BOLD);
   }

   public static void disposeAll() {
      for (UiSdfFont font : FONTS.values()) {
         font.close();
      }
      FONTS.clear();
   }
}
