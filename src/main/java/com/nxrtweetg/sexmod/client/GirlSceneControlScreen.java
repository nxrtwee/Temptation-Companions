package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassEditBox;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassWidgets;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlSceneAction;
import com.nxrtweetg.sexmod.girls.scene.GirlScenePhase;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * In-scene camera/placement/size editor (keybind N) styled with the shared Ui2D frosted-glass engine.
 */
@Environment(EnvType.CLIENT)
public final class GirlSceneControlScreen extends Screen {
   private static final int PANEL_WIDTH = 286;
   private static final int PANEL_MARGIN = 12;
   private static final int PADDING = 11;
   private static final int ROW_HEIGHT = 18;
   private static final int ROW_GAP = 3;
   private static final int COLUMN_GAP = 8;
   private static final int HEADER_HEIGHT = 44;
   private static final int SCROLL_STEP = 18;
   private static final int LABEL_WIDTH = 42;
   private static final int FIELD_WIDTH = 38;
   private static final int STEP_WIDTH = 16;

   private final List<Row> rows = new ArrayList<>();
   private final List<HitRect> hits = new ArrayList<>();
   private final List<UiGlassEditBox> boxes = new ArrayList<>();
   private int scroll;
   private int contentHeight;
   private float openAnim;
   private float closeCx, closeCy, closeR = 9.0F;

   public GirlSceneControlScreen() {
      super(Component.translatable("gui.sexmod.scene_ctrl.title"));
   }

   @Override
   protected void init() {
      this.clearWidgets();
      this.rows.clear();
      this.boxes.clear();
      Optional<SceneGirlEntity> owned = this.currentGirl();
      if (owned.isEmpty()) {
         this.onClose();
         return;
      }

      SceneGirlEntity girl = owned.get();
      if (girl.trackedActiveAction().isEmpty() && !girl.shouldRenderPlayerTracked()) {
         this.onClose();
         return;
      }

      Minecraft client = this.minecraft;
      this.rows.add(Row.wide(I18n.get(girl.isSceneFrozenTracked() ? "gui.sexmod.scene_ctrl.resume" : "gui.sexmod.scene_ctrl.freeze"), true, () -> {
         GirlSceneInputController.sendSceneControlInput(client, "toggle_freeze");
         this.rebuildWidgets();
      }));

      this.rows.add(Row.header(I18n.get("gui.sexmod.scene_ctrl.camera")));
      this.addCameraRow(I18n.get("gui.sexmod.scene_ctrl.dist"), GirlSceneCameraConfig.Field.DISTANCE, 0.05);
      this.addCameraRow(I18n.get("gui.sexmod.scene_ctrl.height"), GirlSceneCameraConfig.Field.VERTICAL, 0.05);
      this.addCameraRow(I18n.get("gui.sexmod.scene_ctrl.side"), GirlSceneCameraConfig.Field.LATERAL, 0.05);
      this.rows.add(Row.wide(I18n.get("gui.sexmod.scene_ctrl.reset_camera"), false, () -> {
         GirlSceneCameraTuner.resetCamera(client);
         this.rebuildWidgets();
      }));

      this.rows.add(Row.header(I18n.get("gui.sexmod.scene_ctrl.placement")));
      this.rows.add(Row.value(I18n.get("gui.sexmod.scene_ctrl.fwd"), girl::trackedSceneTuneForward, value -> this.sendPlacement("forward", value), "scene_back", "scene_forward"));
      this.rows.add(Row.value(I18n.get("gui.sexmod.scene_ctrl.side"), girl::trackedSceneTuneSide, value -> this.sendPlacement("side", value), "scene_left", "scene_right"));
      this.rows.add(Row.value(I18n.get("gui.sexmod.scene_ctrl.height"), girl::trackedSceneTuneVertical, value -> this.sendPlacement("vertical", value), "scene_down", "scene_up"));

      this.rows.add(Row.header(I18n.get("gui.sexmod.scene_ctrl.size")));
      this.rows.add(Row.local(I18n.get("gui.sexmod.scene_ctrl.breasts"), () -> GirlSceneCameraTuner.breastScale(client),
         value -> GirlSceneCameraTuner.setBreastScale(client, value), 0.05));
      this.rows.add(Row.local(I18n.get("gui.sexmod.scene_ctrl.booty"), () -> GirlSceneCameraTuner.bootyScale(client),
         value -> GirlSceneCameraTuner.setBootyScale(client, value), 0.05));

      this.rows.add(Row.wide(I18n.get("gui.sexmod.scene_ctrl.reset_size"), false, () -> {
         GirlSceneCameraTuner.resetScales(client);
         this.rebuildWidgets();
      }));
      this.rows.add(Row.wide(I18n.get("gui.sexmod.scene_ctrl.close"), false, this::onClose));

      this.layOutBoxes();
   }

   private void addCameraRow(String label, GirlSceneCameraConfig.Field field, double step) {
      Minecraft client = this.minecraft;
      this.rows.add(Row.local(label, () -> GirlSceneCameraTuner.cameraField(client, field),
         value -> GirlSceneCameraTuner.setCameraField(client, field, value), step));
   }

   private void sendPlacement(String axis, double value) {
      GirlSceneInputController.sendSceneTuneInput(this.minecraft, "scene_set:" + axis + ":" + value);
   }

   private void layOutBoxes() {
      int contentLeft = this.width - PANEL_WIDTH - PANEL_MARGIN + PADDING;
      int contentWidth = PANEL_WIDTH - PADDING * 2;
      int columnWidth = (contentWidth - COLUMN_GAP) / 2;
      int y = 0;
      boolean rightColumn = false;

      for (Row row : this.rows) {
         if (row.spansBothColumns() && rightColumn) {
            y += ROW_HEIGHT + ROW_GAP;
            rightColumn = false;
         }
         int rowY = PANEL_MARGIN + HEADER_HEIGHT + y - this.scroll;
         int x = contentLeft + (rightColumn ? columnWidth + COLUMN_GAP : 0);
         if (row instanceof Row.Local local) {
            this.addBox(x, rowY, local.label, local.getter, local.setter);
         } else if (row instanceof Row.Remote remote) {
            this.addBox(x, rowY, remote.label, remote.getter, remote.setter);
         }
         if (row.spansBothColumns()) {
            y += ROW_HEIGHT + ROW_GAP;
         } else {
            rightColumn = !rightColumn;
            if (!rightColumn) {
               y += ROW_HEIGHT + ROW_GAP;
            }
         }
      }
      if (rightColumn) {
         y += ROW_HEIGHT + ROW_GAP;
      }
      this.contentHeight = y;
   }

   private void addBox(int x, int rowY, String label, DoubleSupplier getter, DoubleConsumer setter) {
      boolean visible = rowY >= PANEL_MARGIN + HEADER_HEIGHT - 2 && rowY + ROW_HEIGHT <= this.height - PANEL_MARGIN;
      UiGlassEditBox box = new UiGlassEditBox(this.font, x + LABEL_WIDTH, rowY, FIELD_WIDTH, ROW_HEIGHT, Component.literal(label), 7.0F);
      box.setMaxLength(9);
      box.setValue(String.format("%.2f", getter.getAsDouble()));
      box.setVisible(visible);
      box.setResponder(text -> {
         try {
            double parsed = Double.parseDouble(text.trim());
            if (Double.isFinite(parsed)) {
               setter.accept(parsed);
            }
         } catch (NumberFormatException ignored) {
         }
      });
      this.addRenderableWidget(box);
      this.boxes.add(box);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
      int maxScroll = Math.max(0, PANEL_MARGIN + HEADER_HEIGHT + this.contentHeight + PADDING - this.height);
      if (maxScroll == 0) {
         return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
      }
      int updated = Math.clamp(this.scroll - (int)(scrollY * SCROLL_STEP), 0, maxScroll);
      if (updated == this.scroll) {
         return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
      }
      this.scroll = updated;
      this.rebuildWidgets();
      return true;
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      Optional<SceneGirlEntity> owned = this.currentGirl();
      if (owned.isEmpty()) {
         this.onClose();
         return;
      }
      SceneGirlEntity girl = owned.get();
      GirlSceneAction action = girl.trackedActiveAction().orElse(null);
      if (action == null && !girl.shouldRenderPlayerTracked()) {
         this.onClose();
         return;
      }

      float delta = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      this.openAnim = Math.min(1.0F, this.openAnim + delta / 5.0F);
      float ease = 1.0F - (float)Math.pow(1.0F - this.openAnim, 3.0);

      int panelLeft = this.width - PANEL_WIDTH - PANEL_MARGIN;
      int panelTop = PANEL_MARGIN;
      int panelHeight = Math.min(this.height - PANEL_MARGIN * 2, HEADER_HEIGHT + this.contentHeight + PADDING);
      float dmx = mouseX;
      float dmy = mouseY;

      Ui2D.glassCard(
         ctx, panelLeft, panelTop, PANEL_WIDTH, panelHeight, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, ease),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, ease),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, ease),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, ease),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, ease * 0.68F),
         9.0F, 1.15F
      );

      int textLeft = panelLeft + PADDING;
      Ui2D.icon(ctx, UiIcons.GEAR, textLeft, panelTop + 10.0F, 11.0F, 11.0F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, ease));
      Ui2D.text(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.scene_ctrl.title"), textLeft + 15.0F, panelTop + 9.5F, 10.0F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, ease), true);

      String sub = (action != null ? actionLabel(action) : I18n.get("action.names.headpat")) + " • "
         + I18n.get(girl.isSceneFrozenTracked() ? "gui.sexmod.scene_ctrl.state_frozen" : "gui.sexmod.scene_ctrl.state_live") + " • "
         + phaseLabel(GirlSceneCameraConfig.normalizePhase(girl.trackedScenePhase()));
      Ui2D.text(ctx, UiFontWeight.MEDIUM, Ui2D.ellipsis(UiFontWeight.MEDIUM, sub, 6.8F, PANEL_WIDTH - 42.0F),
         textLeft, panelTop + 24.5F, 6.8F, UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, ease), false);

      this.closeCx = panelLeft + PANEL_WIDTH - PADDING - 8.0F;
      this.closeCy = panelTop + 15.0F;
      UiGlassWidgets.iconCircleButton(ctx, this.closeCx, this.closeCy, 8.5F, UiIcons.CLOSE, true, ease, dmx, dmy);

      // Draw rows inside scissor bounds
      int contentLeft = panelLeft + PADDING;
      int contentWidth = PANEL_WIDTH - PADDING * 2;
      int columnWidth = (contentWidth - COLUMN_GAP) / 2;
      int y = 0;
      boolean rightColumn = false;
      this.hits.clear();

      for (Row row : this.rows) {
         if (row.spansBothColumns() && rightColumn) {
            y += ROW_HEIGHT + ROW_GAP;
            rightColumn = false;
         }
         int rowY = PANEL_MARGIN + HEADER_HEIGHT + y - this.scroll;
         int x = contentLeft + (rightColumn ? columnWidth + COLUMN_GAP : 0);
         boolean vis = rowY >= PANEL_MARGIN + HEADER_HEIGHT - 2 && rowY + ROW_HEIGHT <= panelTop + panelHeight - 4;
         if (vis) {
            if (row instanceof Row.Header h) {
               UiGlassWidgets.sectionHeader(ctx, x, rowY + 4.0F, contentWidth, h.label, ease);
            } else if (row instanceof Row.Wide w) {
               UiGlassWidgets.pillButton(ctx, x, rowY, contentWidth, ROW_HEIGHT, w.label, w.accent, true, ease, dmx, dmy);
               this.hits.add(new HitRect(x, rowY, contentWidth, ROW_HEIGHT, w.action));
            } else if (row instanceof Row.Local l) {
               this.drawValueRow(ctx, x, rowY, l.label,
                  () -> { l.setter.accept(l.getter.getAsDouble() - l.step); this.rebuildWidgets(); },
                  () -> { l.setter.accept(l.getter.getAsDouble() + l.step); this.rebuildWidgets(); },
                  ease, dmx, dmy);
            } else if (row instanceof Row.Remote r) {
               this.drawValueRow(ctx, x, rowY, r.label,
                  () -> { GirlSceneInputController.sendSceneTuneInput(this.minecraft, r.minusInputId); this.rebuildWidgets(); },
                  () -> { GirlSceneInputController.sendSceneTuneInput(this.minecraft, r.plusInputId); this.rebuildWidgets(); },
                  ease, dmx, dmy);
            }
         }
         if (row.spansBothColumns()) {
            y += ROW_HEIGHT + ROW_GAP;
         } else {
            rightColumn = !rightColumn;
            if (!rightColumn) {
               y += ROW_HEIGHT + ROW_GAP;
            }
         }
      }

      for (UiGlassEditBox box : this.boxes) {
         box.setRenderAlpha(ease);
      }

      super.extractRenderState(ctx, mouseX, mouseY, partialTick);
   }

   private void drawValueRow(
      GuiGraphicsExtractor ctx, int x, int y, String label, Runnable minus, Runnable plus,
      float alpha, float dmx, float dmy
   ) {
      Ui2D.text(ctx, UiFontWeight.MEDIUM, label, x + 2.0F, y + 5.2F, 7.0F,
         UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);
      int stepsX = x + LABEL_WIDTH + FIELD_WIDTH + 3;
      UiGlassWidgets.miniChip(ctx, stepsX, y + 1.0F, STEP_WIDTH, ROW_HEIGHT - 2.0F, "-", true, alpha, dmx, dmy);
      this.hits.add(new HitRect(stepsX, y + 1.0F, STEP_WIDTH, ROW_HEIGHT - 2.0F, minus));
      UiGlassWidgets.miniChip(ctx, stepsX + STEP_WIDTH + 2, y + 1.0F, STEP_WIDTH, ROW_HEIGHT - 2.0F, "+", true, alpha, dmx, dmy);
      this.hits.add(new HitRect(stepsX + STEP_WIDTH + 2, y + 1.0F, STEP_WIDTH, ROW_HEIGHT - 2.0F, plus));
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if ((event.button() == 0)) {
         double mx = event.x();
         double my = event.y();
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
      }
      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void extractBackground(GuiGraphicsExtractor context, int mouseX, int mouseY, float partialTick) {
   }

   private Optional<SceneGirlEntity> currentGirl() {
      Minecraft client = this.minecraft;
      return client != null && client.player != null && client.level != null
         ? GirlSceneInputController.findOwnedGirl(client.player)
         : Optional.empty();
   }

   private static String actionLabel(GirlSceneAction action) {
      return switch (action) {
         case BLOWJOB -> "Blowjob / Standard";
         case KOBOLD_BLOWJOB -> "Blowjob / Kobold";
         case DEEPTHROAT -> "Blowjob / Standard 2";
         case FACEFUCK -> "Blowjob / Facefuck";
         case BOOBJOB -> "Boobjob";
         case TOUCH_BOOBS -> "Boobjob / Touch Boobs";
         case DOGGY -> "Sex / Standard";
         case PRONE_DOGGY -> "Sex / Prone Doggy";
         case ANAL -> "Sex / Anal";
         case ANAL_ALT -> "Sex / Anal 2";
         case KOBOLD_ANAL -> "Sex / Kobold Anal";
         case SITTING -> "Sex / Sitting";
         case SITTING_ALT -> "Sex / Sitting 2";
         case MISSIONARY -> "Sex / Missionary";
         case MATING_PRESS -> "Sex / Mating Press";
         case REVERSE_COWGIRL -> "Sex / Reverse Cowgirl";
         case COWGIRL -> "Sex / Cowgirl";
         case BEE_SEX -> "Sex / Bee";
         case NELSON -> "Nelson";
         case THREESOME -> "Threesome";
         case STRIP -> "Strip";
         case HEAD_PAT -> "Head Pat";
      };
   }

   private static String phaseLabel(GirlScenePhase phase) {
      return switch (phase) {
         case PAYMENT -> I18n.get("gui.sexmod.scene_ctrl.phase_payment");
         case POSITIONING -> I18n.get("gui.sexmod.scene_ctrl.phase_positioning");
         case WAITING -> I18n.get("gui.sexmod.scene_ctrl.phase_waiting");
         case INTRO -> I18n.get("gui.sexmod.scene_ctrl.phase_intro");
         case CLIMAX -> I18n.get("gui.sexmod.scene_ctrl.phase_climax");
         default -> I18n.get("gui.sexmod.scene_ctrl.phase_active");
      };
   }

   private sealed interface Row {
      static Row header(String label) { return new Header(label); }
      static Row wide(String label, boolean accent, Runnable action) { return new Wide(label, accent, action); }
      static Row local(String label, DoubleSupplier getter, DoubleConsumer setter, double step) { return new Local(label, getter, setter, step); }
      static Row value(String label, DoubleSupplier getter, DoubleConsumer setter, String minusInputId, String plusInputId) { return new Remote(label, getter, setter, minusInputId, plusInputId); }
      boolean spansBothColumns();

      record Header(String label) implements Row {
         @Override public boolean spansBothColumns() { return true; }
      }
      record Wide(String label, boolean accent, Runnable action) implements Row {
         @Override public boolean spansBothColumns() { return true; }
      }
      record Local(String label, DoubleSupplier getter, DoubleConsumer setter, double step) implements Row {
         @Override public boolean spansBothColumns() { return false; }
      }
      record Remote(String label, DoubleSupplier getter, DoubleConsumer setter, String minusInputId, String plusInputId) implements Row {
         @Override public boolean spansBothColumns() { return false; }
      }
   }

   private record HitRect(float x, float y, float w, float h, Runnable onClick) {
   }
}
