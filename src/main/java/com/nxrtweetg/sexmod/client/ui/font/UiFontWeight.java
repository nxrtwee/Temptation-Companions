package com.nxrtweetg.sexmod.client.ui.font;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public enum UiFontWeight {
   REGULAR("font/inter_regular.ttf"),
   MEDIUM("font/inter_medium.ttf"),
   SEMIBOLD("font/inter_semibold.ttf"),
   BOLD("font/inter_bold.ttf");

   private final String resourcePath;

   UiFontWeight(String resourcePath) {
      this.resourcePath = resourcePath;
   }

   public String resourcePath() {
      return this.resourcePath;
   }
}
