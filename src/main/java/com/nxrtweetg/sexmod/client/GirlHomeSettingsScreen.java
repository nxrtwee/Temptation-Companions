package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassEditBox;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassWidgets;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.home.ClientHomeManager;
import com.nxrtweetg.sexmod.home.GirlHomeRegion;
import com.nxrtweetg.sexmod.network.HomeActionPayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Home territories management screen styled with the shared Ui2D frosted-glass engine & Inter SDF font.
 * Sized to 372x226 so EditBox hitboxes stay 1:1 pixel-accurate even on small 854x480 windows.
 */
@Environment(EnvType.CLIENT)
public final class GirlHomeSettingsScreen extends Screen {
   private static final int PANEL_W = 372;
   private static final int PANEL_H = 226;
   private static final int PAD = 12;
   private static final int ROW_H = 17;
   private static final int HOMES_PER_PAGE = 4;

   private final GirlEntity girl;
   private final Screen parentScreen;

   private String selectedHomeName = "";
   private int homeListPage = 0;
   private float openAnim = 0.0F;

   private UiGlassEditBox nameEdit;
   private UiGlassEditBox x1Edit;
   private UiGlassEditBox y1Edit;
   private UiGlassEditBox z1Edit;
   private UiGlassEditBox x2Edit;
   private UiGlassEditBox y2Edit;
   private UiGlassEditBox z2Edit;

   private final List<HitRect> hits = new ArrayList<>();
   private float closeCx, closeCy, closeR = 9.0F;

   public GirlHomeSettingsScreen(GirlEntity girl) {
      this(girl, null);
   }

   public GirlHomeSettingsScreen(GirlEntity girl, Screen parentScreen) {
      super(Component.literal("Home Settings"));
      this.girl = girl;
      this.parentScreen = parentScreen;
      if (girl != null && !girl.assignedHomeName().isEmpty()) {
         this.selectedHomeName = girl.assignedHomeName();
      }
   }

   private int panelLeft() {
      return Math.max(8, (this.width - PANEL_W) / 2);
   }

   private int panelTop() {
      return Math.max(6, (this.height - PANEL_H) / 2);
   }

   @Override
   protected void init() {
      this.clearWidgets();
      ClientPlayNetworking.send(HomeActionPayload.query());

      int pl = this.panelLeft();
      int pt = this.panelTop();
      int col2X = pl + PANEL_W / 2 + 8;
      int col2W = PANEL_W / 2 - PAD - 8;
      int coordW = (col2W - 8) / 3;
      BlockPos p = this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.blockPosition() : BlockPos.ZERO;
      List<GirlHomeRegion> homes = ClientHomeManager.getHomes();

      String prevName = this.nameEdit != null ? this.nameEdit.getValue() : "Home " + (homes.size() + 1);
      String px1 = this.x1Edit != null ? this.x1Edit.getValue() : String.valueOf(p.getX() - 8);
      String py1 = this.y1Edit != null ? this.y1Edit.getValue() : String.valueOf(p.getY() - 2);
      String pz1 = this.z1Edit != null ? this.z1Edit.getValue() : String.valueOf(p.getZ() - 8);
      String px2 = this.x2Edit != null ? this.x2Edit.getValue() : String.valueOf(p.getX() + 8);
      String py2 = this.y2Edit != null ? this.y2Edit.getValue() : String.valueOf(p.getY() + 6);
      String pz2 = this.z2Edit != null ? this.z2Edit.getValue() : String.valueOf(p.getZ() + 8);

      int y2 = pt + 44;
      this.nameEdit = this.styledBox(col2X, y2, col2W, ROW_H, 32, prevName, I18n.get("gui.sexmod.home.name_hint"));
      y2 += ROW_H + 13;

      this.x1Edit = this.styledBox(col2X, y2, coordW, ROW_H, 8, px1, "X1");
      this.y1Edit = this.styledBox(col2X + coordW + 4, y2, coordW, ROW_H, 8, py1, "Y1");
      this.z1Edit = this.styledBox(col2X + (coordW + 4) * 2, y2, coordW, ROW_H, 8, pz1, "Z1");
      y2 += ROW_H + 32;

      this.x2Edit = this.styledBox(col2X, y2, coordW, ROW_H, 8, px2, "X2");
      this.y2Edit = this.styledBox(col2X + coordW + 4, y2, coordW, ROW_H, 8, py2, "Y2");
      this.z2Edit = this.styledBox(col2X + (coordW + 4) * 2, y2, coordW, ROW_H, 8, pz2, "Z2");
   }

   private UiGlassEditBox styledBox(int x, int y, int w, int h, int maxLen, String value, String hint) {
      UiGlassEditBox box = new UiGlassEditBox(this.font, x, y, w, h, Component.literal(hint), 7.4F);
      box.setMaxLength(maxLen);
      box.setHint(Component.literal(hint));
      box.setValue(value);
      this.addRenderableWidget(box);
      return box;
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

      int pl = this.panelLeft();
      int pt = this.panelTop();
      int col1X = pl + PAD;
      int col1W = PANEL_W / 2 - PAD - 8;
      int col2X = pl + PANEL_W / 2 + 8;
      int col2W = PANEL_W / 2 - PAD - 8;
      float dmx = mouseX;
      float dmy = mouseY;

      Ui2D.glassCard(
         ctx, pl, pt, PANEL_W, PANEL_H, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, ease),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, ease),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, ease),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, ease),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, ease * 0.72F),
         10.0F, 1.2F
      );

      this.hits.clear();

      // Header
      Ui2D.icon(ctx, UiIcons.HOME, pl + PAD, pt + 10.5F, 11.5F, 11.5F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, ease));
      Ui2D.text(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.home.title"),
         pl + PAD + 15.5F, pt + 10.0F, 10.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, ease), true);

      if (this.girl != null) {
         String sub = I18n.get("gui.sexmod.home.companion", this.girl.getName().getString());
         if (!this.girl.assignedHomeName().isEmpty()) {
            sub += " • " + this.girl.assignedHomeName();
         }
         if (this.girl.isStayingAtHome()) {
            sub += " [" + I18n.get("gui.sexmod.home.staying_badge") + "]";
         }
         Ui2D.text(ctx, UiFontWeight.MEDIUM, Ui2D.ellipsis(UiFontWeight.MEDIUM, sub, 6.8F, PANEL_W - 60.0F),
            pl + PAD + 15.5F, pt + 21.5F, 6.8F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, ease), false);
      }

      this.closeCx = pl + PANEL_W - PAD - 8.5F;
      this.closeCy = pt + 16.0F;
      UiGlassWidgets.iconCircleButton(ctx, this.closeCx, this.closeCy, 8.8F, UiIcons.CLOSE, true, ease, dmx, dmy);

      // Subtle vertical divider between columns
      Ui2D.roundedVerticalGradient(ctx, pl + PANEL_W * 0.5F - 0.4F, pt + 34.0F, 0.8F, PANEL_H - 68.0F, 0.4F,
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, ease * 0.45F),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, ease * 0.08F));

      // --- Left Column: Homes list ---
      UiGlassWidgets.sectionHeader(ctx, col1X, pt + 32.0F, col1W, I18n.get("gui.sexmod.home.list_title"), ease);
      List<GirlHomeRegion> homes = ClientHomeManager.getHomes();
      int totalPages = Math.max(1, (homes.size() + HOMES_PER_PAGE - 1) / HOMES_PER_PAGE);
      this.homeListPage = Math.clamp(this.homeListPage, 0, totalPages - 1);

      int startIdx = this.homeListPage * HOMES_PER_PAGE;
      int endIdx = Math.min(startIdx + HOMES_PER_PAGE, homes.size());
      float y = pt + 44.0F;

      if (homes.isEmpty()) {
         Ui2D.roundedRect(ctx, col1X, y, col1W, ROW_H * 4 + 9, 7.0F, UiTheme.withAlpha(0x441A1424, ease));
         Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, "—", col1X + col1W * 0.5F, y + 32.0F, 9.0F,
            UiTheme.withAlpha(UiTheme.TEXT_MUTED, ease), false);
      } else {
         for (int i = startIdx; i < endIdx; i++) {
            GirlHomeRegion h = homes.get(i);
            boolean sel = h.name().equalsIgnoreCase(this.selectedHomeName);
            boolean hov = Ui2D.isHovered(dmx, dmy, col1X, y, col1W, ROW_H);
            Ui2D.roundedHorizontalGradient(ctx, col1X, y, col1W, ROW_H, 6.0F,
               UiTheme.withAlpha(sel ? UiTheme.TAB_PINK_TOP : (hov ? UiTheme.ROW_HOVER_LEFT : 0x55221A30), ease * (sel ? 0.72F : 1.0F)),
               UiTheme.withAlpha(sel ? UiTheme.TAB_VIOLET_BOTTOM : (hov ? UiTheme.ROW_HOVER_RIGHT : 0x621A1426), ease * (sel ? 0.72F : 1.0F)));
            Ui2D.roundedBorderHorizontal(ctx, col1X, y, col1W, ROW_H, 6.0F, sel ? 1.0F : 0.7F,
               UiTheme.withAlpha(sel || hov ? UiTheme.BORDER_PINK : 0x38C49AFF, ease),
               UiTheme.withAlpha(sel || hov ? UiTheme.BORDER_LAVENDER : 0x28A684F0, ease));
            String label = h.name() + "  [" + h.sizeX() + "×" + h.sizeY() + "×" + h.sizeZ() + "]";
            Ui2D.text(ctx, sel ? UiFontWeight.SEMIBOLD : UiFontWeight.MEDIUM,
               Ui2D.ellipsis(sel ? UiFontWeight.SEMIBOLD : UiFontWeight.MEDIUM, label, 7.2F, col1W - 12.0F),
               col1X + 6.5F, y + 4.8F, 7.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, ease), sel);
            this.hits.add(new HitRect(col1X, y, col1W, ROW_H, () -> this.selectedHomeName = h.name()));
            y += ROW_H + 3.0F;
         }
      }

      // Pagination row
      float pageY = pt + 44.0F + (ROW_H + 3.0F) * HOMES_PER_PAGE + 1.0F;
      float pBtnW = 24.0F;
      UiGlassWidgets.miniChip(ctx, col1X, pageY, pBtnW, 15.0F, "<", this.homeListPage > 0, ease, dmx, dmy);
      this.hits.add(new HitRect(col1X, pageY, pBtnW, 15.0F, () -> {
         if (this.homeListPage > 0) this.homeListPage--;
      }));
      Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, (this.homeListPage + 1) + " / " + totalPages,
         col1X + col1W * 0.5F, pageY + 3.5F, 7.4F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, ease), false);
      UiGlassWidgets.miniChip(ctx, col1X + col1W - pBtnW, pageY, pBtnW, 15.0F, ">", this.homeListPage < totalPages - 1, ease, dmx, dmy);
      this.hits.add(new HitRect(col1X + col1W - pBtnW, pageY, pBtnW, 15.0F, () -> {
         if (this.homeListPage < totalPages - 1) this.homeListPage++;
      }));

      float actionY = pageY + 19.0F;
      boolean hasSel = !this.selectedHomeName.isEmpty();
      if (this.girl != null) {
         UiGlassWidgets.pillButton(ctx, col1X, actionY, col1W, ROW_H, I18n.get("gui.sexmod.home.assign"), true, hasSel, ease, dmx, dmy);
         this.hits.add(new HitRect(col1X, actionY, col1W, ROW_H, () -> {
            if (!this.selectedHomeName.isEmpty()) {
               ClientPlayNetworking.send(HomeActionPayload.assignHome(this.girl.getId(), this.selectedHomeName));
               this.girl.setAssignedHomeName(this.selectedHomeName);
            }
         }));
         actionY += ROW_H + 3.0F;

         boolean staying = this.girl.isStayingAtHome();
         String stayLabel = I18n.get("gui.sexmod.home.stay_toggle",
            staying ? I18n.get("gui.sexmod.home.stay_on") : I18n.get("gui.sexmod.home.stay_off"));
         UiGlassWidgets.togglePill(ctx, col1X, actionY, col1W, ROW_H, stayLabel, staying, ease, dmx, dmy);
         this.hits.add(new HitRect(col1X, actionY, col1W, ROW_H, () -> {
            ClientPlayNetworking.send(HomeActionPayload.stayHome(this.girl.getId()));
            this.girl.setStayingAtHome(!this.girl.isStayingAtHome());
         }));
         actionY += ROW_H + 3.0F;
      }

      float halfActW = (col1W - 4.0F) * 0.5F;
      UiGlassWidgets.pillButton(ctx, col1X, actionY, halfActW, ROW_H, I18n.get("gui.sexmod.home.show_boundary"), false, hasSel, ease, dmx, dmy);
      this.hits.add(new HitRect(col1X, actionY, halfActW, ROW_H, () -> {
         if (!this.selectedHomeName.isEmpty()) {
            ClientPlayNetworking.send(HomeActionPayload.showBoundary(this.selectedHomeName));
         }
      }));
      UiGlassWidgets.pillButton(ctx, col1X + halfActW + 4.0F, actionY, halfActW, ROW_H, I18n.get("gui.sexmod.home.delete"), false, hasSel, ease, dmx, dmy);
      this.hits.add(new HitRect(col1X + halfActW + 4.0F, actionY, halfActW, ROW_H, () -> {
         if (!this.selectedHomeName.isEmpty()) {
            ClientPlayNetworking.send(HomeActionPayload.deleteHome(this.selectedHomeName));
            this.selectedHomeName = "";
         }
      }));

      // --- Right Column: Create New Home ---
      UiGlassWidgets.sectionHeader(ctx, col2X, pt + 32.0F, col2W, I18n.get("gui.sexmod.home.create_title"), ease);
      int y2 = pt + 44 + ROW_H + 4;

      Ui2D.text(ctx, UiFontWeight.MEDIUM, I18n.get("gui.sexmod.home.pos1_label"), col2X + 1, y2, 6.6F,
         UiTheme.withAlpha(UiTheme.TEXT_MUTED, ease), false);
      y2 += 9 + ROW_H + 3;

      UiGlassWidgets.pillButton(ctx, col2X, y2, col2W, 16.0F, I18n.get("gui.sexmod.home.set_pos1"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(col2X, y2, col2W, 16.0F, () -> {
         if (this.minecraft != null && this.minecraft.player != null) {
            BlockPos bp = this.minecraft.player.blockPosition();
            this.x1Edit.setValue(String.valueOf(bp.getX()));
            this.y1Edit.setValue(String.valueOf(bp.getY()));
            this.z1Edit.setValue(String.valueOf(bp.getZ()));
         }
      }));
      y2 += 20;

      Ui2D.text(ctx, UiFontWeight.MEDIUM, I18n.get("gui.sexmod.home.pos2_label"), col2X + 1, y2, 6.6F,
         UiTheme.withAlpha(UiTheme.TEXT_MUTED, ease), false);
      y2 += 9 + ROW_H + 3;

      UiGlassWidgets.pillButton(ctx, col2X, y2, col2W, 16.0F, I18n.get("gui.sexmod.home.set_pos2"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(col2X, y2, col2W, 16.0F, () -> {
         if (this.minecraft != null && this.minecraft.player != null) {
            BlockPos bp = this.minecraft.player.blockPosition();
            this.x2Edit.setValue(String.valueOf(bp.getX()));
            this.y2Edit.setValue(String.valueOf(bp.getY()));
            this.z2Edit.setValue(String.valueOf(bp.getZ()));
         }
      }));
      y2 += 21;

      UiGlassWidgets.pillButton(ctx, col2X, y2, col2W, ROW_H + 1, I18n.get("gui.sexmod.home.create"), true, true, ease, dmx, dmy);
      this.hits.add(new HitRect(col2X, y2, col2W, ROW_H + 1, this::createHome));

      // Bottom Close button
      float bottomY = pt + PANEL_H - 27.0F;
      UiGlassWidgets.pillButton(ctx, pl + PAD, bottomY, PANEL_W - PAD * 2.0F, 18.0F, I18n.get("gui.sexmod.status.btn_close"), false, true, ease, dmx, dmy);
      this.hits.add(new HitRect(pl + PAD, bottomY, PANEL_W - PAD * 2.0F, 18.0F, this::onClose));

      // Render Inter SDF glass EditBoxes with current open ease alpha
      if (this.nameEdit != null) this.nameEdit.setRenderAlpha(ease);
      if (this.x1Edit != null) this.x1Edit.setRenderAlpha(ease);
      if (this.y1Edit != null) this.y1Edit.setRenderAlpha(ease);
      if (this.z1Edit != null) this.z1Edit.setRenderAlpha(ease);
      if (this.x2Edit != null) this.x2Edit.setRenderAlpha(ease);
      if (this.y2Edit != null) this.y2Edit.setRenderAlpha(ease);
      if (this.z2Edit != null) this.z2Edit.setRenderAlpha(ease);
      super.extractRenderState(ctx, mouseX, mouseY, partialTick);
   }

   private void createHome() {
      if (this.nameEdit == null) {
         return;
      }
      String name = this.nameEdit.getValue().trim();
      if (name.isEmpty()) {
         return;
      }
      try {
         int x1 = Integer.parseInt(this.x1Edit.getValue().trim());
         int y1 = Integer.parseInt(this.y1Edit.getValue().trim());
         int z1 = Integer.parseInt(this.z1Edit.getValue().trim());
         int x2 = Integer.parseInt(this.x2Edit.getValue().trim());
         int y2 = Integer.parseInt(this.y2Edit.getValue().trim());
         int z2 = Integer.parseInt(this.z2Edit.getValue().trim());
         ClientPlayNetworking.send(HomeActionPayload.createHome(name, x1, y1, z1, x2, y2, z2));
         this.selectedHomeName = name;
         this.nameEdit.setValue("Home " + (ClientHomeManager.getHomes().size() + 2));
      } catch (NumberFormatException ignored) {
      }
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
   public void onClose() {
      if (this.parentScreen != null && this.minecraft != null) {
         this.minecraft.gui.setScreen(this.parentScreen);
      } else {
         super.onClose();
      }
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (super.keyPressed(event)) {
         return true;
      }
      if (event.key() == InputConstants.KEY_ESCAPE) {
         this.onClose();
         return true;
      }
      return false;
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
