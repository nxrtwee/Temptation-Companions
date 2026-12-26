package com.nxrtweetg.sexmod.client.ui.screen;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiPortraitMetrics;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassWidgets;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.network.SelectCompanionPayload;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;

/**
 * First-join Welcome &amp; Companion Selection screen rendered with the shared Ui2D glassmorphism engine.
 * Freezes singleplayer time ({@link #isPauseScreen()} = {@code true}) and cannot be accidentally skipped
 * via Escape — the player reads the mechanics intro and explicitly selects their starting companion.
 */
@Environment(EnvType.CLIENT)
public final class CompanionWelcomeScreen extends Screen {
   private static final float PANEL_W = 456.0F;
   private static final float PANEL_H = 282.0F;
   private static final float PAD = 14.0F;

   private final List<String> characterIds = new ArrayList<>();
   private final Map<String, SceneGirlEntity> dummyEntities = new LinkedHashMap<>();

   private int step = 0; // 0 = Welcome, 1 = Mechanics, 2 = Companion Selection
   private int selectedIdx = 0;
   private boolean confirmed;
   private float openAnim;
   private float uiScale = 1.0F;
   private float originX;
   private float originY;
   private final List<HitRect> hits = new ArrayList<>();

   public CompanionWelcomeScreen() {
      super(Component.literal("Welcome"));
      this.characterIds.addAll(ModEntities.all().keySet());
   }

   @Override
   protected void init() {
      this.clearWidgets();
      this.ensureDummyEntities();
   }

   private void ensureDummyEntities() {
      if (this.minecraft == null || this.minecraft.level == null) {
         return;
      }
      int syntheticId = -10001;
      for (Map.Entry<String, EntityType<? extends SceneGirlEntity>> entry : ModEntities.all().entrySet()) {
         if (!this.dummyEntities.containsKey(entry.getKey())) {
            try {
               SceneGirlEntity dummy = entry.getValue().create(this.minecraft.level, EntitySpawnReason.LOAD);
               if (dummy != null) {
                  dummy.setId(syntheticId--);
                  this.dummyEntities.put(entry.getKey(), dummy);
               }
            } catch (Throwable ignored) {
            }
         }
      }
   }

   @Override
   public boolean isPauseScreen() {
      return true;
   }

   @Override
   public boolean shouldCloseOnEsc() {
      return false;
   }

   @Override
   public boolean isInGameUi() {
      return false;
   }

   @Override
   public void extractTransparentBackground(GuiGraphicsExtractor context) {
   }

   private int lastMouseX;
   private int lastMouseY;

   @Override
   public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      this.lastMouseX = mouseX;
      this.lastMouseY = mouseY;
      float delta = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      this.openAnim = Math.min(1.0F, this.openAnim + delta / 6.0F);
      float ease = 1.0F - (float)Math.pow(1.0F - this.openAnim, 3.0);

      // Soft frosted evening tint behind onboarding panel
      int dimA = Math.round(ease * 140.0F);
      ctx.fill(0, 0, this.width, this.height, (dimA << 24) | 0x0A0614);

      this.uiScale = Math.clamp(Math.min((this.width - 20.0F) / PANEL_W, (this.height - 16.0F) / PANEL_H), 0.56F, 1.0F);
      this.originX = this.width * 0.5F;
      this.originY = this.height * 0.5F;
      float dmx = (float)((mouseX - this.originX) / this.uiScale);
      float dmy = (float)((mouseY - this.originY) / this.uiScale);

      ctx.pose().pushMatrix();
      ctx.pose().translate(this.originX, this.originY);
      ctx.pose().scale(this.uiScale, this.uiScale);

      float x = -PANEL_W * 0.5F;
      float y = -PANEL_H * 0.5F + (1.0F - ease) * 10.0F;

      Ui2D.glassCard(
         ctx, x, y, PANEL_W, PANEL_H, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, ease),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, ease),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, ease),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, ease),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, ease * 0.78F),
         12.0F, 1.25F
      );

      this.hits.clear();

      // Top step indicator dots
      this.drawStepHeader(ctx, x, y, ease);

      switch (this.step) {
         case 0 -> this.drawWelcomeStep(ctx, x, y, ease, dmx, dmy);
         case 1 -> this.drawMechanicsStep(ctx, x, y, ease, dmx, dmy);
         default -> this.drawSelectionStep(ctx, x, y, ease, dmx, dmy);
      }

      ctx.pose().popMatrix();
   }

   private void drawStepHeader(GuiGraphicsExtractor ctx, float x, float y, float alpha) {
      String brand = I18n.get("gui.sexmod.welcome.brand");
      Ui2D.icon(ctx, UiIcons.HEART, x + PAD, y + 11.5F, 10.5F, 10.5F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, alpha));
      Ui2D.text(ctx, UiFontWeight.BOLD, brand, x + PAD + 14.5F, y + 11.0F, 9.2F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

      float dotX = x + PANEL_W - PAD - 48.0F;
      for (int i = 0; i < 3; i++) {
         boolean active = i == this.step;
         boolean done = i < this.step;
         float w = active ? 16.0F : 7.0F;
         if (active) {
            Ui2D.roundedHorizontalGradient(ctx, dotX, y + 13.5F, w, 5.5F, 2.75F,
               UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha), UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha));
         } else {
            Ui2D.roundedRect(ctx, dotX, y + 13.5F, w, 5.5F, 2.75F,
               UiTheme.withAlpha(done ? 0xAA9A78D8 : 0x45FFFFFF, alpha));
         }
         dotX += w + 6.0F;
      }
      Ui2D.roundedRect(ctx, x + PAD, y + 29.0F, PANEL_W - PAD * 2.0F, 0.7F, 0.35F,
         UiTheme.withAlpha(0x38C49AFF, alpha));
   }

   private void drawWelcomeStep(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dmx, float dmy) {
      float cx = 0.0F;
      float glowW = 190.0F;
      Ui2D.glow(ctx, cx - glowW * 0.5F, y + 48.0F, glowW, 40.0F, 20.0F, 34.0F,
         UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.24F));

      Ui2D.centeredText(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.welcome.title"),
         cx, y + 60.0F, 15.5F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);
      Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, I18n.get("gui.sexmod.welcome.subtitle"),
         cx, y + 86.0F, 8.8F, UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha), false);

      String[] lines = {
         I18n.get("gui.sexmod.welcome.body1"),
         I18n.get("gui.sexmod.welcome.body2"),
         I18n.get("gui.sexmod.welcome.body3")
      };
      float ly = y + 120.0F;
      for (String line : lines) {
         Ui2D.centeredText(ctx, UiFontWeight.REGULAR, line, cx, ly, 8.0F,
            UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);
         ly += 16.0F;
      }

      Ui2D.roundedRect(ctx, x + 56.0F, y + 178.0F, PANEL_W - 112.0F, 26.0F, 10.0F,
         UiTheme.withAlpha(0x661C1528, alpha));
      Ui2D.roundedBorder(ctx, x + 56.0F, y + 178.0F, PANEL_W - 112.0F, 26.0F, 10.0F, 0.75F,
         UiTheme.withAlpha(0x55C49AFF, alpha));
      Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, I18n.get("gui.sexmod.welcome.pause_note"),
         cx, y + 186.5F, 7.2F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, alpha), false);

      float bw = 148.0F;
      float bh = 24.0F;
      float bx = cx - bw * 0.5F;
      float by = y + PANEL_H - PAD - bh;
      UiGlassWidgets.pillButton(ctx, bx, by, bw, bh, I18n.get("gui.sexmod.welcome.next"), true, true, alpha, dmx, dmy);
      this.hits.add(new HitRect(bx, by, bw, bh, () -> this.step = 1));
   }

   private void drawMechanicsStep(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dmx, float dmy) {
      Ui2D.centeredText(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.welcome.mech_title"),
         0.0F, y + 39.0F, 12.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

      float gap = 9.0F;
      float cardW = (PANEL_W - PAD * 2.0F - gap) * 0.5F;
      float cardH = 74.0F;
      float startY = y + 62.0F;

      String[][] cards = {
         {I18n.get("gui.sexmod.welcome.m1_title"), I18n.get("gui.sexmod.welcome.m1_desc"), "interact"},
         {I18n.get("gui.sexmod.welcome.m2_title"), I18n.get("gui.sexmod.welcome.m2_desc"), "commands"},
         {I18n.get("gui.sexmod.welcome.m3_title"), I18n.get("gui.sexmod.welcome.m3_desc"), "heart"},
         {I18n.get("gui.sexmod.welcome.m4_title"), I18n.get("gui.sexmod.welcome.m4_desc"), "status"}
      };

      for (int i = 0; i < 4; i++) {
         int col = i % 2;
         int row = i / 2;
         float cx = x + PAD + col * (cardW + gap);
         float cy = startY + row * (cardH + gap);
         Ui2D.roundedRect(ctx, cx, cy, cardW, cardH, 10.0F, UiTheme.withAlpha(0x6B1E172A, alpha));
         Ui2D.roundedBorderHorizontal(ctx, cx, cy, cardW, cardH, 10.0F, 0.85F,
            UiTheme.withAlpha(0x52F4A4D4, alpha), UiTheme.withAlpha(0x42B494EE, alpha));

         var icon = switch (cards[i][2]) {
            case "interact" -> UiIcons.INTERACT;
            case "commands" -> UiIcons.COMMANDS;
            case "heart" -> UiIcons.HEART;
            default -> UiIcons.STATUS;
         };
         Ui2D.icon(ctx, icon, cx + 10.0F, cy + 10.0F, 12.0F, 12.0F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, alpha));
         Ui2D.text(ctx, UiFontWeight.BOLD, cards[i][0], cx + 26.0F, cy + 10.5F, 8.6F,
            UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);
         this.drawWrapped(ctx, cards[i][1], cx + 10.0F, cy + 28.0F, cardW - 20.0F, 6.8F, 10.2F,
            UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha));
      }

      float bh = 24.0F;
      float by = y + PANEL_H - PAD - bh;
      float backW = 92.0F;
      float nextW = 160.0F;
      UiGlassWidgets.pillButton(ctx, x + PAD, by, backW, bh, I18n.get("gui.sexmod.welcome.back"), false, true, alpha, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, by, backW, bh, () -> this.step = 0));

      UiGlassWidgets.pillButton(ctx, x + PANEL_W - PAD - nextW, by, nextW, bh, I18n.get("gui.sexmod.welcome.to_select"), true, true, alpha, dmx, dmy);
      this.hits.add(new HitRect(x + PANEL_W - PAD - nextW, by, nextW, bh, () -> this.step = 2));
   }

   private void drawSelectionStep(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dmx, float dmy) {
      Ui2D.text(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.welcome.pick_title"),
         x + PAD, y + 36.0F, 10.4F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);
      Ui2D.text(ctx, UiFontWeight.REGULAR, I18n.get("gui.sexmod.welcome.pick_hint"),
         x + PAD, y + 49.0F, 6.8F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);

      // Left: compact portrait grid (5 columns x 3 rows fits all 13 cleanly with bottom margin!)
      float gridX = x + PAD;
      float gridY = y + 65.0F;
      float cellW = 50.0F;
      float cellH = 51.0F;
      float cellGap = 5.0F;
      int cols = 5;

      for (int i = 0; i < this.characterIds.size(); i++) {
         String id = this.characterIds.get(i);
         int col = i % cols;
         int row = i / cols;
         float cx = gridX + col * (cellW + cellGap);
         float cy = gridY + row * (cellH + cellGap);
         boolean sel = i == this.selectedIdx;
         boolean hov = Ui2D.isHovered(dmx, dmy, cx, cy, cellW, cellH);

         if (sel) {
            Ui2D.glow(ctx, cx, cy, cellW, cellH, 8.0F, 5.0F, UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.85F));
         }
         Ui2D.roundedVerticalGradient(ctx, cx, cy, cellW, cellH, 8.0F,
            UiTheme.withAlpha(sel ? 0xC8522E5A : (hov ? 0xAA342444 : 0x7A1E1729), alpha),
            UiTheme.withAlpha(sel ? 0xD82F1B3E : 0x8815101E, alpha));
         Ui2D.roundedBorderHorizontal(ctx, cx, cy, cellW, cellH, 8.0F, sel ? 1.4F : 0.75F,
            UiTheme.withAlpha(sel ? UiTheme.BORDER_PINK : (hov ? UiTheme.BORDER_LAVENDER : 0x45C49AFF), alpha),
            UiTheme.withAlpha(sel ? UiTheme.BORDER_LAVENDER : 0x35A684F0, alpha));

         SceneGirlEntity dummy = this.dummyEntities.get(id);
         if (dummy != null) {
            UiPortraitMetrics.Framing framing = UiPortraitMetrics.forCharacter(id, dummy);
            int pSize = Math.max(16, Math.round(32.0F * this.uiScale));
            int px = Math.round(this.originX + (cx + (cellW - 32.0F) * 0.5F) * this.uiScale);
            int py = Math.round(this.originY + (cy + 4.5F) * this.uiScale);
            Ui2D.entityPortrait(ctx, dummy, px, py, pSize, 16.0F * this.uiScale, 0.06F,
               10.0F, 2.0F, framing.headHeightBlocks(), framing.headCenterY());
         }

         String display = capitalize(id);
         Ui2D.centeredText(ctx, sel ? UiFontWeight.SEMIBOLD : UiFontWeight.MEDIUM,
            Ui2D.ellipsis(UiFontWeight.MEDIUM, display, 6.2F, cellW - 6.0F),
            cx + cellW * 0.5F, cy + cellH - 12.5F, 6.2F,
            UiTheme.withAlpha(sel ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY, alpha), sel);

         int idxCapture = i;
         this.hits.add(new HitRect(cx, cy, cellW, cellH, () -> this.selectedIdx = idxCapture));
      }

      // Right: large live 3D companion preview card
      float rightX = gridX + cols * cellW + (cols - 1) * cellGap + 11.0F;
      float rightW = (x + PANEL_W - PAD) - rightX;
      float rightH = 166.0F;
      Ui2D.roundedRect(ctx, rightX, gridY - 4.0F, rightW, rightH, 10.0F, UiTheme.withAlpha(0x661C1428, alpha));
      Ui2D.roundedBorderHorizontal(ctx, rightX, gridY - 4.0F, rightW, rightH, 10.0F, 0.9F,
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha * 0.78F), UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha * 0.78F));

      String selId = this.characterIds.get(Math.clamp(this.selectedIdx, 0, this.characterIds.size() - 1));
      SceneGirlEntity selDummy = this.dummyEntities.get(selId);
      if (selDummy != null) {
         int ex = Math.round(this.originX + (rightX + 8.0F) * this.uiScale);
         int ey = Math.round(this.originY + (gridY + 2.0F) * this.uiScale);
         int ew = Math.max(20, Math.round((rightW - 16.0F) * this.uiScale));
         int eh = Math.max(20, Math.round(122.0F * this.uiScale));
         Ui2D.entityFullBody(ctx, selDummy, ex, ey, ew, eh, this.lastMouseX, this.lastMouseY);
      }

      String selName = selDummy != null ? selDummy.getName().getString() : capitalize(selId);
      Ui2D.centeredText(ctx, UiFontWeight.BOLD, selName, rightX + rightW * 0.5F, gridY + rightH - 36.0F, 10.8F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);
      String descKey = "gui.sexmod.welcome.char." + selId;
      String desc = net.minecraft.locale.Language.getInstance().has(descKey)
         ? I18n.get(descKey)
         : I18n.get("gui.sexmod.welcome.char.default");
      Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, Ui2D.ellipsis(UiFontWeight.MEDIUM, desc, 6.4F, rightW - 12.0F),
         rightX + rightW * 0.5F, gridY + rightH - 20.5F, 6.4F,
         UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha), false);

      // Bottom buttons
      float bh = 24.0F;
      float by = y + PANEL_H - PAD - bh;
      UiGlassWidgets.pillButton(ctx, x + PAD, by, 92.0F, bh, I18n.get("gui.sexmod.welcome.back"), false, true, alpha, dmx, dmy);
      this.hits.add(new HitRect(x + PAD, by, 92.0F, bh, () -> this.step = 1));

      float confirmW = 176.0F;
      UiGlassWidgets.pillButton(ctx, x + PANEL_W - PAD - confirmW, by, confirmW, bh,
         I18n.get("gui.sexmod.welcome.confirm", selName), true, !this.confirmed, alpha, dmx, dmy);
      this.hits.add(new HitRect(x + PANEL_W - PAD - confirmW, by, confirmW, bh, () -> {
         if (!this.confirmed) {
            this.confirmed = true;
            ClientPlayNetworking.send(new SelectCompanionPayload(selId));
            this.onClose();
         }
      }));
   }

   private void drawWrapped(GuiGraphicsExtractor ctx, String text, float x, float y, float maxW, float size, float lineH, int color) {
      String[] words = text.split(" ");
      StringBuilder line = new StringBuilder();
      float curY = y;
      for (String w : words) {
         String cand = line.length() == 0 ? w : line + " " + w;
         if (Ui2D.textWidth(UiFontWeight.REGULAR, cand, size) > maxW && line.length() > 0) {
            Ui2D.text(ctx, UiFontWeight.REGULAR, line.toString(), x, curY, size, color, false);
            curY += lineH;
            line.setLength(0);
            line.append(w);
         } else {
            line.setLength(0);
            line.append(cand);
         }
      }
      if (line.length() > 0) {
         Ui2D.text(ctx, UiFontWeight.REGULAR, line.toString(), x, curY, size, color, false);
      }
   }

   private static String capitalize(String s) {
      return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if ((event.button() == 0)) {
         double mx = (event.x() - this.originX) / this.uiScale;
         double my = (event.y() - this.originY) / this.uiScale;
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
   public boolean keyPressed(KeyEvent event) {
      // Deliberately swallow Escape so the player cannot accidentally dismiss onboarding without choosing
      if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
         return true;
      }
      return super.keyPressed(event);
   }

   private record HitRect(float x, float y, float w, float h, Runnable onClick) {
   }
}
