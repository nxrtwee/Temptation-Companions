package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import java.util.Comparator;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

@Environment(EnvType.CLIENT)
public final class GirlSceneHud {
   private GirlSceneHud() {
   }

   public static void register() {
      HudRenderCallback.EVENT.register(GirlSceneHud::render);
   }

   private static void render(GuiGraphics context, DeltaTracker tickCounter) {
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui) {
         GirlHornyMeterHud.render(context, tickCounter);
         GirlCompanionStatsHud.render(context, tickCounter);

         // РџР»Р°РІРЅРѕРµ Р·Р°С‚РµРјРЅРµРЅРёРµ РїСЂРё СЃРјРµРЅРµ С„Р°Р· вЂ” РёСЃРїРѕР»СЊР·СѓРµС‚ СЃСѓР±С‚РёРєРѕРІСѓСЋ РёРЅС‚РµСЂРїРѕР»СЏС†РёСЋ РґР»СЏ 60+ FPS РїР»Р°РІРЅРѕСЃС‚Рё
         float fadeAlpha = GirlSceneTransitionFade.getAlpha(tickCounter.getGameTimeDeltaPartialTick(false));
         if (fadeAlpha > 0.0F) {
            int alpha = (int)(fadeAlpha * 255.0F);
            int color = (alpha << 24); // С‡С‘СЂРЅС‹Р№ СЃ РІС‹С‡РёСЃР»РµРЅРЅРѕР№ РїСЂРѕР·СЂР°С‡РЅРѕСЃС‚СЊСЋ
            context.fill(0, 0, context.guiWidth(), context.guiHeight(), color);
         }

         Optional<SceneGirlEntity> optional = findOwnedGirl(minecraft.player);
         if (!optional.isEmpty()) {
            SceneGirlEntity girl = optional.get();
            int right = context.guiWidth() - 4;
            int y = 4;

            if (girl.isSceneFrozenTracked()) {
               drawRight(context, minecraft, "[Frozen]", right, y, -2695449);
            }
         }
      }
   }

   private static void drawRight(GuiGraphics context, Minecraft minecraft, String text, int right, int y, int color) {
      Component component = Component.literal(text);
      context.drawString(minecraft.font, component, right - minecraft.font.width(component), y, color);
   }

   static Optional<SceneGirlEntity> findOwnedGirl(Player player) {
      return player.level()
         .getEntitiesOfClass(SceneGirlEntity.class, player.getBoundingBox().inflate(24.0), entity -> entity.isAlive())
         .stream()
         .filter(entity -> entity.trackedActivePlayer().map(uuid -> uuid.equals(player.getUUID())).orElse(false))
         .min(Comparator.comparingDouble(player::distanceToSqr));
   }
}
