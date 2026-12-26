package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassWidgets;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.config.SexmodConfig;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * Temptation Companions settings overlay (keybind Z) rendered with the shared Ui2D frosted-glass
 * engine and Inter SDF font. Supports responsive auto-fit scaling and preserves all mod settings.
 */
@Environment(EnvType.CLIENT)
public final class GirlSettingsScreen extends Screen {
   private static final float PANEL_W = 336.0F;
   private static final float PANEL_H = 332.0F;
   private static final float PAD = 13.0F;
   private static final float ROW_H = 19.0F;
   private static final float CHIP_W = 28.0F;
   private static final float CHIP_GAP = 3.0F;

   private int selectedCharacterIndex = 0;
   private float openAnim = 0.0F;
   private float uiScale = 1.0F;
   private float originX = 0.0F;
   private float originY = 0.0F;

   private final List<HitRect> hits = new ArrayList<>();
   private float closeCx, closeCy, closeR = 9.5F;

   public GirlSettingsScreen() {
      super(Component.literal("Settings"));
   }

   @Override
   protected void init() {
      this.clearWidgets();
      if (this.minecraft != null && this.minecraft.player != null) {
         Optional<SceneGirlEntity> owned = GirlSceneHud.findOwnedGirl(this.minecraft.player);
         if (owned.isPresent()) {
            String charId = owned.get().characterId().toLowerCase();
            int idx = SexmodConfig.ALL_CHARACTERS.indexOf(charId);
            if (idx >= 0) {
               this.selectedCharacterIndex = idx;
            }
         }
      }
   }

   @Override
   public void extractTransparentBackground(GuiGraphicsExtractor context) {
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      float delta = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      this.openAnim = Math.min(1.0F, this.openAnim + delta / 5.0F);
      float ease = 1.0F - (float)Math.pow(1.0F - this.openAnim, 3.0);

      int dimAlpha = Math.round(ease * 68.0F);
      ctx.fill(0, 0, this.width, this.height, (dimAlpha << 24) | 0x0A0612);

      this.uiScale = Math.clamp(Math.min((this.width - 18.0F) / PANEL_W, (this.height - 14.0F) / PANEL_H), 0.58F, 1.0F);
      this.originX = this.width * 0.5F;
      this.originY = this.height * 0.5F;
      float dmx = (float)((mouseX - this.originX) / this.uiScale);
      float dmy = (float)((mouseY - this.originY) / this.uiScale);

      ctx.pose().pushMatrix();
      ctx.pose().translate(this.originX, this.originY);
      ctx.pose().scale(this.uiScale, this.uiScale);

      float x = -PANEL_W * 0.5F;
      float y = -PANEL_H * 0.5F + (1.0F - ease) * 10.0F;
      float innerW = PANEL_W - PAD * 2.0F;
      float halfW = (innerW - 6.0F) * 0.5F;

      Ui2D.glassCard(
         ctx, x, y, PANEL_W, PANEL_H, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, ease),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, ease),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, ease),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, ease),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, ease * 0.72F),
         10.0F, 1.2F
      );

      this.hits.clear();
      float curY = y + 11.0F;

      // Header
      Ui2D.icon(ctx, UiIcons.GEAR, x + PAD, curY + 0.5F, 11.5F, 11.5F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, ease));
      Ui2D.text(ctx, UiFontWeight.BOLD, I18n.get("settings.sexmod.title"),
         x + PAD + 16.0F, curY, 10.5F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, ease), true);

      this.closeCx = x + PANEL_W - PAD - 8.5F;
      this.closeCy = curY + 6.0F;
      UiGlassWidgets.iconCircleButton(ctx, this.closeCx, this.closeCy, 9.0F, UiIcons.CLOSE, true, ease, dmx, dmy);
      curY += 22.0F;

      // Toggles: Blackout & Shading
      boolean fadeOn = SexmodConfig.isSceneFadeEnabled();
      UiGlassWidgets.togglePill(ctx, x + PAD, curY, halfW, ROW_H,
         I18n.get("settings.sexmod.blackout", fadeOn ? "ON" : "OFF"), fadeOn, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, curY, halfW, ROW_H, () -> SexmodConfig.setSceneFadeEnabled(!SexmodConfig.isSceneFadeEnabled())));

      boolean flatLit = SexmodConfig.isFlatLitRenderingEnabled();
      String shadingText = I18n.get("settings.sexmod.shading",
         flatLit ? I18n.get("settings.sexmod.shading.flat") : I18n.get("settings.sexmod.shading.shader_safe"));
      UiGlassWidgets.togglePill(ctx, x + PAD + halfW + 6.0F, curY, halfW, ROW_H, shadingText, flatLit, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD + halfW + 6.0F, curY, halfW, ROW_H,
         () -> SexmodConfig.setFlatLitRenderingEnabled(!SexmodConfig.isFlatLitRenderingEnabled())));
      curY += ROW_H + 5.0F;

      // Fade duration & early start nudge rows
      int duration = SexmodConfig.getFadeDurationTicks();
      int lead = SexmodConfig.getFadeLeadTicks();
      this.drawIntNudgeRow(ctx, x + PAD, curY, innerW,
         I18n.get("settings.sexmod.fade_duration", duration, duration / 20.0F),
         SexmodConfig::getFadeDurationTicks, SexmodConfig::setFadeDurationTicks, 1, 2, ease, dmx, dmy);
      curY += ROW_H + 4.0F;

      this.drawIntNudgeRow(ctx, x + PAD, curY, innerW,
         I18n.get("settings.sexmod.fade_lead", lead, lead / 20.0F),
         SexmodConfig::getFadeLeadTicks, SexmodConfig::setFadeLeadTicks, 1, 2, ease, dmx, dmy);
      curY += ROW_H + 6.0F;

      // All scenes toggle + compact note
      boolean allScenes = SexmodConfig.isAllScenesEnabled();
      UiGlassWidgets.togglePill(ctx, x + PAD, curY, innerW, ROW_H,
         I18n.get("settings.sexmod.all_scenes", allScenes ? "ON" : "OFF"), allScenes, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, curY, innerW, ROW_H, () -> SexmodConfig.setAllScenesEnabled(!SexmodConfig.isAllScenesEnabled())));
      curY += ROW_H + 4.0F;

      Ui2D.text(ctx, UiFontWeight.REGULAR, I18n.get("settings.sexmod.all_scenes_note1"),
         x + PAD + 2.0F, curY, 6.4F, UiTheme.withAlpha(UiTheme.STATUS_WARN, ease * 0.92F), false);
      curY += 8.5F;
      Ui2D.text(ctx, UiFontWeight.REGULAR, I18n.get("settings.sexmod.all_scenes_note2"),
         x + PAD + 2.0F, curY, 6.4F, UiTheme.withAlpha(UiTheme.STATUS_WARN, ease * 0.92F), false);
      curY += 12.0F;

      // Character scale section
      UiGlassWidgets.sectionHeader(ctx, x + PAD, curY, innerW, this.currentCharDisplayName(), ease);
      curY += 14.0F;

      float arrowW = 24.0F;
      float nameW = innerW - arrowW * 2.0F - 8.0F;
      UiGlassWidgets.miniChip(ctx, x + PAD, curY, arrowW, ROW_H, "<", true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, curY, arrowW, ROW_H,
         () -> this.selectedCharacterIndex = Math.floorMod(this.selectedCharacterIndex - 1, SexmodConfig.ALL_CHARACTERS.size())));

      UiGlassWidgets.pillButton(ctx, x + PAD + arrowW + 4.0F, curY, nameW, ROW_H,
         this.currentCharDisplayName(), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD + arrowW + 4.0F, curY, nameW, ROW_H,
         () -> this.selectedCharacterIndex = Math.floorMod(this.selectedCharacterIndex + 1, SexmodConfig.ALL_CHARACTERS.size())));

      float nextX = x + PAD + arrowW + 4.0F + nameW + 4.0F;
      UiGlassWidgets.miniChip(ctx, nextX, curY, arrowW, ROW_H, ">", true, ease, dmx, dmy);
      this.hits.add(new HitRect(nextX, curY, arrowW, ROW_H,
         () -> this.selectedCharacterIndex = Math.floorMod(this.selectedCharacterIndex + 1, SexmodConfig.ALL_CHARACTERS.size())));
      curY += ROW_H + 5.0F;

      String charId = this.currentCharId();
      this.drawFloatNudgeRow(ctx, x + PAD, curY, innerW,
         I18n.get("settings.sexmod.breasts", SexmodConfig.getBreastScale(charId)),
         () -> SexmodConfig.getBreastScale(charId), val -> SexmodConfig.setBreastScale(charId, val), ease, dmx, dmy);
      curY += ROW_H + 4.0F;

      this.drawFloatNudgeRow(ctx, x + PAD, curY, innerW,
         I18n.get("settings.sexmod.booty", SexmodConfig.getBootyScale(charId)),
         () -> SexmodConfig.getBootyScale(charId), val -> SexmodConfig.setBootyScale(charId, val), ease, dmx, dmy);
      curY += ROW_H + 4.0F;

      this.drawFloatNudgeRow(ctx, x + PAD, curY, innerW,
         I18n.get("settings.sexmod.size", SexmodConfig.getGirlScale(charId)),
         () -> SexmodConfig.getGirlScale(charId), val -> SexmodConfig.setGirlScale(charId, val), ease, dmx, dmy);
      curY += ROW_H + 7.0F;

      // Reset char / Reset all
      UiGlassWidgets.pillButton(ctx, x + PAD, curY, halfW, ROW_H, I18n.get("settings.sexmod.reset_char"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, curY, halfW, ROW_H, () -> SexmodConfig.resetCharacter(charId)));

      UiGlassWidgets.pillButton(ctx, x + PAD + halfW + 6.0F, curY, halfW, ROW_H, I18n.get("settings.sexmod.reset_all"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD + halfW + 6.0F, curY, halfW, ROW_H, SexmodConfig::resetAll));
      curY += ROW_H + 5.0F;

      // Home Settings & Resource-Pack Importer side by side
      UiGlassWidgets.pillButton(ctx, x + PAD, curY, halfW, ROW_H, I18n.get("gui.sexmod.home.title"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, curY, halfW, ROW_H, () -> {
         if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new GirlHomeSettingsScreen(null, this));
         }
      }));
      UiGlassWidgets.pillButton(ctx, x + PAD + halfW + 6.0F, curY, halfW, ROW_H, I18n.get("settings.sexmod.import_packs"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD + halfW + 6.0F, curY, halfW, ROW_H, () -> {
         if (this.minecraft != null) {
            this.minecraft.gui.setScreen(new com.nxrtweetg.sexmod.client.packs.ResourcePackImportScreen(this));
         }
      }));
      curY += ROW_H + 5.0F;

      UiGlassWidgets.pillButton(ctx, x + PAD, curY, innerW, 20.0F, I18n.get("settings.sexmod.done"), true, true, ease, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, curY, innerW, 20.0F, this::onClose));

      ctx.pose().popMatrix();
   }

   private void drawIntNudgeRow(
      GuiGraphicsExtractor ctx, float x, float y, float w, String label,
      Supplier<Integer> getter, Consumer<Integer> setter, int s1, int s2,
      float alpha, float dmx, float dmy
   ) {
      float chipBlockW = CHIP_W * 4.0F + CHIP_GAP * 3.0F;
      float startX = x + w - chipBlockW;
      Ui2D.roundedRect(ctx, x, y, w, ROW_H, 5.5F, UiTheme.withAlpha(0x521C1528, alpha));
      Ui2D.roundedBorder(ctx, x, y, w, ROW_H, 5.5F, 0.65F, UiTheme.withAlpha(0x30C49AFF, alpha));
      String fit = Ui2D.ellipsis(UiFontWeight.MEDIUM, label, 7.2F, startX - x - 12.0F);
      Ui2D.text(ctx, UiFontWeight.MEDIUM, fit, x + 7.0F, y + (ROW_H - 7.2F) * 0.5F - 0.5F,
         7.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);

      String[] labels = {"-" + s2, "-" + s1, "+" + s1, "+" + s2};
      int[] deltas = {-s2, -s1, s1, s2};
      for (int i = 0; i < 4; i++) {
         float cx = startX + i * (CHIP_W + CHIP_GAP);
         int d = deltas[i];
         UiGlassWidgets.miniChip(ctx, cx, y + 1.5F, CHIP_W, ROW_H - 3.0F, labels[i], true, alpha, dmx, dmy);
         this.hits.add(new HitRect(cx, y + 1.5F, CHIP_W, ROW_H - 3.0F, () -> setter.accept(getter.get() + d)));
      }
   }

   private void drawFloatNudgeRow(
      GuiGraphicsExtractor ctx, float x, float y, float w, String label,
      Supplier<Float> getter, Consumer<Float> setter,
      float alpha, float dmx, float dmy
   ) {
      float chipBlockW = CHIP_W * 4.0F + CHIP_GAP * 3.0F;
      float startX = x + w - chipBlockW;
      Ui2D.roundedRect(ctx, x, y, w, ROW_H, 5.5F, UiTheme.withAlpha(0x521C1528, alpha));
      Ui2D.roundedBorder(ctx, x, y, w, ROW_H, 5.5F, 0.65F, UiTheme.withAlpha(0x30C49AFF, alpha));
      String fit = Ui2D.ellipsis(UiFontWeight.MEDIUM, label, 7.2F, startX - x - 12.0F);
      Ui2D.text(ctx, UiFontWeight.MEDIUM, fit, x + 7.0F, y + (ROW_H - 7.2F) * 0.5F - 0.5F,
         7.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);

      String[] labels = {"-0.1", "-.05", "+.05", "+0.1"};
      float[] deltas = {-0.10F, -0.05F, 0.05F, 0.10F};
      for (int i = 0; i < 4; i++) {
         float cx = startX + i * (CHIP_W + CHIP_GAP);
         float d = deltas[i];
         UiGlassWidgets.miniChip(ctx, cx, y + 1.5F, CHIP_W, ROW_H - 3.0F, labels[i], true, alpha, dmx, dmy);
         this.hits.add(new HitRect(cx, y + 1.5F, CHIP_W, ROW_H - 3.0F, () -> setter.accept(getter.get() + d)));
      }
   }

   private String currentCharId() {
      List<String> list = SexmodConfig.ALL_CHARACTERS;
      return list.get(Math.floorMod(this.selectedCharacterIndex, list.size()));
   }

   private String currentCharDisplayName() {
      String id = this.currentCharId();
      return Character.toUpperCase(id.charAt(0)) + id.substring(1) + " (" + (this.selectedCharacterIndex + 1) + "/" + SexmodConfig.ALL_CHARACTERS.size() + ")";
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (!(event.button() == 0)) {
         return super.mouseClicked(event, doubleClick);
      }
      double mx = (event.x() - this.originX) / this.uiScale;
      double my = (event.y() - this.originY) / this.uiScale;

      if (UiGlassWidgets.circleHovered(mx, my, this.closeCx, this.closeCy, this.closeR)) {
         this.onClose();
         return true;
      }
      for (HitRect hit : this.hits) {
         if (Ui2D.isHovered(mx, my, hit.x, hit.y, hit.w, hit.h)) {
            hit.onClick.run();
            return true;
         }
      }
      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == InputConstants.KEY_Z || event.key() == InputConstants.KEY_ESCAPE) {
         this.onClose();
         return true;
      }
      return super.keyPressed(event);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public boolean isInGameUi() {
      return true;
   }

   private record HitRect(float x, float y, float w, float h, Runnable onClick) {
   }
}
