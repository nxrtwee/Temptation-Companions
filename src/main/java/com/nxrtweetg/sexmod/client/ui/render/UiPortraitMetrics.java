package com.nxrtweetg.sexmod.client.ui.render;

import com.nxrtweetg.sexmod.config.SexmodConfig;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.world.entity.LivingEntity;

/**
 * Exact head-center and head-size framing metrics measured directly from each character's
 * GeckoLib {@code .geo.json} rig so circular 3D portraits always center on the companion's face
 * regardless of tall/short silhouettes (e.g. Ellie 2.01m vs Goblin 0.80m) or user size scaling.
 */
@OnlyIn(Dist.CLIENT)
public final class UiPortraitMetrics {
   public record Framing(float headCenterY, float headHeightBlocks) {
   }

   private UiPortraitMetrics() {
   }

   public static Framing forCharacter(String characterId, LivingEntity entity) {
      float scale = characterId != null ? Math.max(0.25F, (float)SexmodConfig.getGirlScale(characterId)) : 1.0F;
      float baseCenterY;
      float baseHeadH;

      String id = characterId != null ? characterId : "";
      switch (id) {
         case "ellie" -> { baseCenterY = 1.98F; baseHeadH = 0.56F; }
         case "galath" -> { baseCenterY = 1.82F; baseHeadH = 0.54F; }
         case "jenny", "allie", "hikari", "sora" -> { baseCenterY = 1.70F; baseHeadH = 0.52F; }
         case "manglelie" -> { baseCenterY = 1.63F; baseHeadH = 0.54F; }
         case "slime" -> { baseCenterY = 1.58F; baseHeadH = 0.54F; }
         case "bia" -> { baseCenterY = 1.44F; baseHeadH = 0.48F; }
         case "luna", "cat" -> { baseCenterY = 1.37F; baseHeadH = 0.48F; }
         case "bee" -> { baseCenterY = 1.32F; baseHeadH = 0.42F; }
         case "kobold" -> { baseCenterY = 1.24F; baseHeadH = 0.46F; }
         case "goblin" -> { baseCenterY = 0.80F; baseHeadH = 0.36F; }
         default -> {
            float bbH = entity != null ? Math.max(0.9F, entity.getBbHeight()) : 1.95F;
            baseCenterY = bbH * 0.84F;
            baseHeadH = bbH * 0.28F;
         }
      }

      // Note: poseStack applies translate(0, +headCenterY, 0) then rotateZ(PI), so scaling by
      // entity's custom scale aligns the scaled head bone right at the circle center (y=0).
      return new Framing(baseCenterY * scale, baseHeadH * scale);
   }
}
