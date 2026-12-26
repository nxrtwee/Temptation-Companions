package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.screen.GirlStatusScreen;
import com.nxrtweetg.sexmod.client.ui.widget.UiCompanionText;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.config.SexmodConfig;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.girls.scene.GirlCustomPhase;
import com.nxrtweetg.sexmod.girls.scene.GirlPayment;
import com.nxrtweetg.sexmod.network.GirlCommandPayload;
import com.nxrtweetg.sexmod.network.JennySceneInputPayload;
import com.nxrtweetg.sexmod.network.JennyStartInteractionPayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Temptation Companions 1.4 frosted-glass interaction sidebar (Variant C):
 * anchored cleanly on the right edge so the live 3D companion remains fully visible on the left.
 * Features a compact horizontal portrait header, 3-tab segmented pill bar, animated caret,
 * command list with gathering orders, and a paginated 3x2 scene preview grid.
 */
@Environment(EnvType.CLIENT)
public final class GirlInteractionScreen extends Screen {
   private enum Tab {
      INTERACT,
      COMMANDS,
      SCENES
   }

   private static final int SCENES_PER_PAGE = 6;
   private static final float OPEN_TICKS = 5.0F;

   // Unified compact sidebar column dimensions (Variant C)
   private static final float COL_W = 248.0F;
   private static final float HEADER_H = 54.0F;
   private static final float AVATAR_DIAMETER = 40.0F;
   private static final float TAB_BAR_H = 40.0F;
   private static final float CARET_W = 11.0F;
   private static final float CARET_H = 6.0F;
   private static final float SECTION_GAP = 7.0F;
   private static final float RIGHT_MARGIN = 10.0F;

   private static final float LIST_ROW_H = 22.0F;
   private static final float LIST_ROW_GAP = 3.0F;
   private static final float LIST_PAD_X = 9.0F;
   private static final float LIST_PAD_Y = 7.0F;

   private static final float SCENE_CARD_W = 71.0F;
   private static final float SCENE_CARD_H = 46.0F;
   private static final float SCENE_CARD_GAP = 6.0F;
   private static final float SCENES_HEADER_H = 20.0F;
   private static final float SCENES_FOOTER_H = 19.0F;

   private final int entityId;
   private final String girlName;
   private final boolean hasMaster;
   private final SceneGirlEntity girl;

   private Tab activeTab = null;
   private boolean plantsSubmenuOpen = false;
   private int scenePage = 0;
   private float openAnim = 0.0F;
   private float tabAnimPos = 1.0F;
   private float tabHighlightAlpha = 0.0F;
   private float panelSwitchAnim = 0.0F;
   private boolean actionChosen = false;
   private int menuKeepAliveTicks = 0;

   private float uiScale = 1.0F;
   private float designOriginX = 0.0F;
   private float designOriginY = 0.0F;

   // Hitboxes in design-space coordinates relative to sidebar top-center origin (0, y)
   private float packsBtnCx, packsBtnCy, packsBtnR = 8.5F;
   private float closeBtnCx, closeBtnCy, closeBtnR = 9.5F;
   private float tabBarX, tabBarY;
   private float panelX, panelY, panelW, panelH;
   private float allScenesPillX, allScenesPillY, allScenesPillW, allScenesPillH;
   private float prevPageCx, prevPageCy, nextPageCx, nextPageCy, pageBtnR = 8.5F;
   private final List<HitRect> rowHits = new ArrayList<>();
   private final List<HitRect> sceneCardHits = new ArrayList<>();

   public GirlInteractionScreen(SceneGirlEntity girl) {
      super(girl.getName());
      this.girl = girl;
      this.entityId = girl.getId();
      this.girlName = girl.getName().getString();
      this.hasMaster = girl.isMasterOf(Minecraft.getInstance().player);
      this.activeTab = null;
      this.tabAnimPos = 1.0F;
      this.tabHighlightAlpha = 0.0F;
   }

   @Override
   public boolean isInGameUi() {
      return true;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void extractTransparentBackground(GuiGraphicsExtractor context) {
   }

   @Override
   protected void init() {
      this.clearWidgets();
      ClientPlayNetworking.send(new GirlCommandPayload(this.entityId, "menu_open"));
   }

   @Override
   public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      float delta = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      this.openAnim = Math.min(1.0F, this.openAnim + delta / OPEN_TICKS);
      if (this.activeTab != null) {
         this.panelSwitchAnim = Math.min(1.0F, this.panelSwitchAnim + delta / 4.0F);
         this.tabHighlightAlpha = Math.min(1.0F, this.tabHighlightAlpha + delta / 3.5F);
         this.tabAnimPos = Mth.lerp(Math.min(1.0F, delta * 0.48F), this.tabAnimPos, this.activeTab.ordinal());
      } else {
         this.panelSwitchAnim = 0.0F;
         this.tabHighlightAlpha = Math.max(0.0F, this.tabHighlightAlpha - delta / 3.5F);
      }

      float ease = 1.0F - (float)Math.pow(1.0F - this.openAnim, 3.0);
      float panelEase = 1.0F - (float)Math.pow(1.0F - this.panelSwitchAnim, 3.0);

      // Soft right-side atmospheric tint only — keeps the companion bright & unobstructed on the left!
      int vigStart = Math.round(this.width * 0.46F);
      Ui2D.roundedHorizontalGradient(
         ctx, vigStart, 0, this.width - vigStart + 4.0F, this.height, 0.0F,
         0x000A0614, UiTheme.withAlpha(0x520B0714, ease)
      );

      // Responsive auto-fit scale: keeps the sidebar strictly right of screen center even on 854x480
      float maxTotalH = HEADER_H + SECTION_GAP + TAB_BAR_H + CARET_H + 3.0F + this.maxPossiblePanelHeight();
      float maxAllowedW = Math.max(150.0F, this.width * 0.45F - RIGHT_MARGIN);
      this.uiScale = Math.clamp(Math.min(maxAllowedW / COL_W, (this.height - 16.0F) / maxTotalH), 0.58F, 1.0F);

      float scaledColW = COL_W * this.uiScale;
      float slideOffset = (1.0F - ease) * 18.0F;
      this.designOriginX = this.width - RIGHT_MARGIN - scaledColW * 0.5F + slideOffset;
      this.designOriginY = this.height * 0.5F;

      float dmx = this.toDesignX(mouseX);
      float dmy = this.toDesignY(mouseY);

      ctx.pose().pushMatrix();
      ctx.pose().translate(this.designOriginX, this.designOriginY);
      ctx.pose().scale(this.uiScale, this.uiScale);

      // Anchor vertical center around header + tabs (or header-only for non-owner read-only view)
      boolean readOnlyVisitor = this.isReadOnlyVisitor();
      float collapsedH = readOnlyVisitor ? HEADER_H : HEADER_H + SECTION_GAP + TAB_BAR_H;
      float activeTotalH = (readOnlyVisitor || this.activeTab == null)
         ? collapsedH
         : collapsedH + CARET_H + 3.0F + this.estimateActivePanelHeight();
      float topY = -activeTotalH * 0.5F;
      float colLeft = -COL_W * 0.5F;

      this.drawCompactHeader(ctx, colLeft, topY, ease, dmx, dmy);

      this.rowHits.clear();
      this.sceneCardHits.clear();

      if (!readOnlyVisitor) {
         this.tabBarX = colLeft;
         this.tabBarY = topY + HEADER_H + SECTION_GAP;
         this.drawTabBar(ctx, ease, dmx, dmy);

         if (this.activeTab != null) {
            // Animated caret pointing up to the active tab segment
            float caretY = this.tabBarY + TAB_BAR_H + CARET_H * 0.5F + 0.8F;
            this.panelY = this.tabBarY + TAB_BAR_H + CARET_H + 1.8F + (1.0F - panelEase) * 4.0F;
            float combinedAlpha = ease * panelEase;

            int caretColor = switch (this.activeTab) {
               case INTERACT -> UiTheme.withAlpha(0xFF9AC5FF, combinedAlpha);
               case COMMANDS -> UiTheme.withAlpha(UiTheme.ACCENT_PINK, combinedAlpha);
               case SCENES -> UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, combinedAlpha);
            };

            float segW = COL_W / 3.0F;
            float caretX = this.tabBarX + segW * (this.tabAnimPos + 0.5F);
            Ui2D.triangleCaret(ctx, caretX, caretY, CARET_W, CARET_H, Ui2D.CARET_UP, caretColor);

            this.panelX = colLeft;
            this.panelW = COL_W;

            switch (this.activeTab) {
               case INTERACT -> this.drawInteractPanel(ctx, combinedAlpha, dmx, dmy);
               case COMMANDS -> this.drawCommandsPanel(ctx, combinedAlpha, dmx, dmy);
               case SCENES -> this.drawScenesPanel(ctx, combinedAlpha, dmx, dmy);
            }
         }
      }

      ctx.pose().popMatrix();

      this.drawBottomLeftHint(ctx, ease);
   }

   private float toDesignX(double screenX) {
      return (float)((screenX - this.designOriginX) / this.uiScale);
   }

   private float toDesignY(double screenY) {
      return (float)((screenY - this.designOriginY) / this.uiScale);
   }

   private float toScreenX(float designX) {
      return this.designOriginX + designX * this.uiScale;
   }

   private float toScreenY(float designY) {
      return this.designOriginY + designY * this.uiScale;
   }

   /** Compact horizontal glass header: circular 3D avatar left, name + status pill middle, close button right. */
   private void drawCompactHeader(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dmx, float dmy) {
      Ui2D.glassCard(
         ctx, x, y, COL_W, HEADER_H, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_BOTTOM, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha),
         UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.55F),
         8.0F, 1.15F
      );

      float r = AVATAR_DIAMETER * 0.5F;
      float ax = x + 9.0F;
      float ay = y + (HEADER_H - AVATAR_DIAMETER) * 0.5F;
      float acx = ax + r;
      float acy = ay + r;

      // Soft pastel halo behind circular portrait
      Ui2D.glow(ctx, ax, ay, AVATAR_DIAMETER, AVATAR_DIAMETER, r, 7.0F, 2.0F,
         UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.8F),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, alpha * 0.8F),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, alpha * 0.7F),
         UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.7F));
      Ui2D.roundedRect(ctx, ax, ay, AVATAR_DIAMETER, AVATAR_DIAMETER, r, UiTheme.withAlpha(0xC8241930, alpha));

      Identifier customPortrait = UiIcons.optionalPortrait(this.girl.characterId());
      if (customPortrait != null) {
         Ui2D.roundedImage(ctx, customPortrait, ax + 1.5F, ay + 1.5F,
            AVATAR_DIAMETER - 3.0F, AVATAR_DIAMETER - 3.0F, r - 1.5F, 0.0F,
            UiTheme.withAlpha(0xFFFFFFFF, alpha));
      } else {
         com.nxrtweetg.sexmod.client.ui.render.UiPortraitMetrics.Framing framing =
            com.nxrtweetg.sexmod.client.ui.render.UiPortraitMetrics.forCharacter(this.girl.characterId(), this.girl);
         int pSize = Math.max(20, Math.round((AVATAR_DIAMETER - 3.0F) * this.uiScale));
         int px = Math.round(this.toScreenX(ax + 1.5F));
         int py = Math.round(this.toScreenY(ay + 1.5F));
         Ui2D.entityPortrait(
            ctx, this.girl, px, py, pSize,
            (r - 1.5F) * this.uiScale, 0.06F,
            10.0F, 2.0F, framing.headHeightBlocks(), framing.headCenterY()
         );
      }

      Ui2D.circleRing(ctx, acx, acy, r, 1.65F,
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha));

      // Subtle twinkling sparkles on portrait rim
      float pulse = 0.70F + 0.30F * (float)Math.sin(this.openAnim * 3.0 + (this.minecraft != null && this.minecraft.level != null ? this.minecraft.level.getGameTime() * 0.12 : 0.0));
      Ui2D.sparkle(ctx, acx + r - 2.0F, ay + 2.5F, 3.0F, UiTheme.withAlpha(0xFFFDF5FF, alpha * pulse));
      Ui2D.sparkle(ctx, acx - r + 1.5F, acy + r - 4.0F, 2.1F, UiTheme.withAlpha(0xFFFFD8EC, alpha * 0.85F));

      // Name + heart + status pill
      float textX = ax + AVATAR_DIAMETER + 10.0F;
      float closeSpace = 49.0F;
      float maxNameArea = COL_W - (textX - x) - closeSpace;

      float nameSize = 11.4F;
      float heartSize = 9.0F;
      String displayHeaderName = this.girlName;
      if (UiCompanionText.isMultiplayerSession() && !this.girl.trackedOwnerName().isEmpty()) {
         displayHeaderName = this.girlName + " \"" + this.girl.trackedOwnerName() + "\"";
      }
      String fitName = Ui2D.ellipsis(UiFontWeight.BOLD, displayHeaderName, nameSize, maxNameArea - heartSize - 6.0F);
      float nameW = Ui2D.textWidth(UiFontWeight.BOLD, fitName, nameSize);
      float nameY = y + 11.0F;

      Ui2D.text(ctx, UiFontWeight.BOLD, fitName, textX, nameY, nameSize,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);
      Ui2D.icon(ctx, UiIcons.HEART, textX + nameW + 4.0F, nameY + 1.8F, heartSize, heartSize,
         UiTheme.withAlpha(UiTheme.ACCENT_PINK, alpha));

      String status = this.isReadOnlyVisitor()
         ? I18n.get("gui.sexmod.mp.belongs_to", this.girl.trackedOwnerName())
         : UiCompanionText.statusLabel(this.girl);
      int dotColor = this.isReadOnlyVisitor() ? UiTheme.STATUS_IDLE : UiCompanionText.statusColor(this.girl);
      float stSize = 7.1F;
      String fitStatus = Ui2D.ellipsis(UiFontWeight.MEDIUM, status, stSize, maxNameArea - 18.0F);
      float stW = Ui2D.textWidth(UiFontWeight.MEDIUM, fitStatus, stSize);
      float pillW = stW + 19.0F;
      float pillH = 14.0F;
      float pillY = y + 29.0F;

      Ui2D.roundedRect(ctx, textX, pillY, pillW, pillH, pillH * 0.5F, UiTheme.withAlpha(UiTheme.PILL_DARK_BG, alpha));
      Ui2D.roundedBorder(ctx, textX, pillY, pillW, pillH, pillH * 0.5F, 0.7F,
         UiTheme.withAlpha(0x45FFFFFF, alpha));
      Ui2D.circle(ctx, textX + 7.0F, pillY + pillH * 0.5F, 2.4F, UiTheme.withAlpha(dotColor, alpha));
      Ui2D.text(ctx, UiFontWeight.MEDIUM, fitStatus, textX + 12.5F, pillY + 3.0F, stSize,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);

      // Circular resource-pack import button next to close '×'
      this.closeBtnCx = x + COL_W - 18.0F;
      this.closeBtnCy = y + HEADER_H * 0.5F;
      this.packsBtnCx = this.closeBtnCx - 21.0F;
      this.packsBtnCy = this.closeBtnCy;
      boolean packsHover = isCircleHovered(dmx, dmy, this.packsBtnCx, this.packsBtnCy, this.packsBtnR);
      if (packsHover) {
         Ui2D.glow(ctx, this.packsBtnCx - 8.5F, this.packsBtnCy - 8.5F, 17.0F, 17.0F, 8.5F, 5.5F, UiTheme.GLOW_VIOLET);
      }
      Ui2D.circle(ctx, this.packsBtnCx, this.packsBtnCy, 8.5F,
         UiTheme.withAlpha(packsHover ? 0xD0453160 : 0xA0241C32, alpha));
      Ui2D.circleRing(ctx, this.packsBtnCx, this.packsBtnCy, 8.5F, 0.9F,
         UiTheme.withAlpha(packsHover ? UiTheme.BORDER_LAVENDER : 0x70C49AFF, alpha),
         UiTheme.withAlpha(packsHover ? UiTheme.BORDER_PINK : 0x55A684F0, alpha));
      Ui2D.icon(ctx, UiIcons.GRID_SMALL, this.packsBtnCx - 3.9F, this.packsBtnCy - 3.9F, 7.8F, 7.8F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));

      // Circular close '×' button integrated on the right of the header card
      boolean closeHover = isCircleHovered(dmx, dmy, this.closeBtnCx, this.closeBtnCy, this.closeBtnR);
      if (closeHover) {
         Ui2D.glow(ctx, this.closeBtnCx - 9.0F, this.closeBtnCy - 9.0F, 18.0F, 18.0F, 9.0F, 6.0F, UiTheme.GLOW_PINK);
      }
      Ui2D.circle(ctx, this.closeBtnCx, this.closeBtnCy, 9.0F,
         UiTheme.withAlpha(closeHover ? 0xD0512F54 : 0xA0261D32, alpha));
      Ui2D.circleRing(ctx, this.closeBtnCx, this.closeBtnCy, 9.0F, 0.9F,
         UiTheme.withAlpha(closeHover ? UiTheme.BORDER_PINK : 0x80FFFFFF, alpha),
         UiTheme.withAlpha(closeHover ? UiTheme.BORDER_LAVENDER : 0x60E0D0FF, alpha));
      Ui2D.icon(ctx, UiIcons.CLOSE, this.closeBtnCx - 3.6F, this.closeBtnCy - 3.6F, 7.2F, 7.2F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));
   }

   private void drawTabBar(GuiGraphicsExtractor ctx, float alpha, float dmx, float dmy) {
      float r = TAB_BAR_H * 0.5F;
      Ui2D.glassCard(
         ctx, this.tabBarX, this.tabBarY, COL_W, TAB_BAR_H, r,
         UiTheme.withAlpha(UiTheme.GLASS_BG_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_BOTTOM, alpha),
         UiTheme.withAlpha(0x70E6D8F8, alpha),
         UiTheme.withAlpha(0x70C6B0F0, alpha),
         UiTheme.withAlpha(UiTheme.SHADOW_SOFT, alpha * 0.85F),
         8.0F, 1.0F
      );

      float segW = COL_W / 3.0F;
      if (this.tabHighlightAlpha > 0.01F && this.activeTab != null) {
         float pillAlpha = alpha * this.tabHighlightAlpha;
         float pillX = this.tabBarX + segW * this.tabAnimPos;
         int activeTop, activeBot, activeBorderL, activeBorderR, activeGlow;
         switch (this.activeTab) {
            case INTERACT -> {
               activeTop = UiTheme.TAB_INTERACT_TOP;
               activeBot = UiTheme.TAB_INTERACT_BOTTOM;
               activeBorderL = 0xEEB5D4FF;
               activeBorderR = 0xE6C4B0FF;
               activeGlow = UiTheme.GLOW_BLUE;
            }
            case COMMANDS -> {
               activeTop = UiTheme.TAB_PINK_TOP;
               activeBot = UiTheme.TAB_PINK_BOTTOM;
               activeBorderL = UiTheme.BORDER_PINK;
               activeBorderR = 0xE6F4B8DC;
               activeGlow = UiTheme.GLOW_PINK;
            }
            default -> {
               activeTop = UiTheme.TAB_VIOLET_TOP;
               activeBot = UiTheme.TAB_VIOLET_BOTTOM;
               activeBorderL = UiTheme.BORDER_LAVENDER;
               activeBorderR = 0xE6E0B4FF;
               activeGlow = UiTheme.GLOW_VIOLET;
            }
         }

         Ui2D.glow(ctx, pillX + 1.0F, this.tabBarY + 1.0F, segW - 2.0F, TAB_BAR_H - 2.0F, r - 1.0F, 8.0F,
            UiTheme.withAlpha(activeGlow, pillAlpha * 0.9F));
         Ui2D.roundedVerticalGradient(ctx, pillX, this.tabBarY, segW, TAB_BAR_H, r,
            UiTheme.withAlpha(activeTop, pillAlpha), UiTheme.withAlpha(activeBot, pillAlpha));
         Ui2D.roundedBorderHorizontal(ctx, pillX, this.tabBarY, segW, TAB_BAR_H, r, 1.2F,
            UiTheme.withAlpha(activeBorderL, pillAlpha), UiTheme.withAlpha(activeBorderR, pillAlpha));
      }

      drawTabSegment(ctx, Tab.INTERACT, 0, segW, UiIcons.INTERACT, I18n.get("gui.sexmod.tab.interact"), alpha, dmx, dmy);
      drawTabSegment(ctx, Tab.COMMANDS, 1, segW, UiIcons.COMMANDS, I18n.get("gui.sexmod.tab.commands"), alpha, dmx, dmy);
      drawTabSegment(ctx, Tab.SCENES, 2, segW, UiIcons.SCENES, I18n.get("gui.sexmod.tab.scenes"), alpha, dmx, dmy);
   }

   private void drawTabSegment(
      GuiGraphicsExtractor ctx, Tab tab, int index, float segW, Identifier iconId, String label, float alpha, float dmx, float dmy
   ) {
      float sx = this.tabBarX + index * segW;
      float cx = sx + segW * 0.5F;
      boolean active = this.activeTab == tab;
      boolean hovered = Ui2D.isHovered(dmx, dmy, sx, this.tabBarY, segW, TAB_BAR_H);

      int fg = active
         ? UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha)
         : UiTheme.withAlpha(hovered ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_SECONDARY, alpha * (hovered ? 1.0F : 0.9F));

      float iconSize = 14.5F;
      Ui2D.icon(ctx, iconId, cx - iconSize * 0.5F, this.tabBarY + 6.5F, iconSize, iconSize, fg);
      float labelSize = 7.0F;
      String fit = Ui2D.ellipsis(active ? UiFontWeight.SEMIBOLD : UiFontWeight.MEDIUM, label, labelSize, segW - 6.0F);
      Ui2D.centeredText(ctx, active ? UiFontWeight.SEMIBOLD : UiFontWeight.MEDIUM, fit,
         cx, this.tabBarY + 24.5F, labelSize, fg, active);
   }

   private void drawInteractPanel(GuiGraphicsExtractor ctx, float alpha, float dmx, float dmy) {
      List<ListEntry> entries = this.buildInteractEntries();
      this.panelH = LIST_PAD_Y * 2.0F + entries.size() * LIST_ROW_H + Math.max(0, entries.size() - 1) * LIST_ROW_GAP;

      Ui2D.glassCard(
         ctx, this.panelX, this.panelY, this.panelW, this.panelH, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, alpha),
         UiTheme.withAlpha(0xE09AC5FF, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha),
         UiTheme.withAlpha(UiTheme.GLOW_BLUE, alpha * 0.62F),
         8.0F, 1.15F
      );

      this.drawListRows(ctx, entries, alpha, dmx, dmy);
   }

   private void drawCommandsPanel(GuiGraphicsExtractor ctx, float alpha, float dmx, float dmy) {
      List<ListEntry> entries = this.buildCommandEntries();
      this.panelH = LIST_PAD_Y * 2.0F + entries.size() * LIST_ROW_H + Math.max(0, entries.size() - 1) * LIST_ROW_GAP;

      Ui2D.glassCard(
         ctx, this.panelX, this.panelY, this.panelW, this.panelH, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha),
         UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.65F),
         8.0F, 1.15F
      );

      this.drawListRows(ctx, entries, alpha, dmx, dmy);
   }

   private void drawListRows(GuiGraphicsExtractor ctx, List<ListEntry> entries, float alpha, float dmx, float dmy) {
      float rx = this.panelX + LIST_PAD_X;
      float rw = this.panelW - LIST_PAD_X * 2.0F;
      float ry = this.panelY + LIST_PAD_Y;

      for (ListEntry entry : entries) {
         boolean hovered = Ui2D.isHovered(dmx, dmy, rx, ry, rw, LIST_ROW_H);
         if (hovered) {
            Ui2D.roundedHorizontalGradient(ctx, rx, ry, rw, LIST_ROW_H, UiTheme.RADIUS_ROW,
               UiTheme.withAlpha(UiTheme.ROW_HOVER_LEFT, alpha),
               UiTheme.withAlpha(UiTheme.ROW_HOVER_RIGHT, alpha));
            Ui2D.roundedBorderHorizontal(ctx, rx, ry, rw, LIST_ROW_H, UiTheme.RADIUS_ROW, 0.75F,
               UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha * 0.75F),
               UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha * 0.65F));
         }

         if (entry.itemIcon != null && !entry.itemIcon.isEmpty()) {
            ctx.item(entry.itemIcon, Math.round(rx + 6.0F), Math.round(ry + (LIST_ROW_H - 16.0F) * 0.5F));
         } else if (entry.uiIcon != null) {
            Ui2D.icon(ctx, entry.uiIcon, rx + 8.0F, ry + (LIST_ROW_H - 12.0F) * 0.5F, 12.0F, 12.0F,
               UiTheme.withAlpha(hovered ? UiTheme.ACCENT_PINK : UiTheme.TEXT_SECONDARY, alpha));
         }

         float fontSize = 8.4F;
         String fit = Ui2D.ellipsis(UiFontWeight.MEDIUM, entry.label, fontSize, rw - 34.0F);
         Ui2D.text(ctx, UiFontWeight.MEDIUM, fit, rx + 27.0F, ry + (LIST_ROW_H - fontSize) * 0.5F - 0.5F,
            fontSize, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

         this.rowHits.add(new HitRect(rx, ry, rw, LIST_ROW_H, entry.onClick));
         ry += LIST_ROW_H + LIST_ROW_GAP;
      }
   }

   private void drawScenesPanel(GuiGraphicsExtractor ctx, float alpha, float dmx, float dmy) {
      List<SceneEntry> scenes = this.buildSceneEntries();
      int totalPages = Math.max(1, (scenes.size() + SCENES_PER_PAGE - 1) / SCENES_PER_PAGE);
      this.scenePage = Math.clamp(this.scenePage, 0, totalPages - 1);

      float padX = 11.0F;
      float padY = 8.0F;
      int visibleRows = scenes.isEmpty() ? 1 : Math.min(2, (scenes.size() + 2) / 3);
      float gridW = SCENE_CARD_W * 3.0F + SCENE_CARD_GAP * 2.0F;
      float gridH = SCENE_CARD_H * visibleRows + SCENE_CARD_GAP * Math.max(0, visibleRows - 1);
      this.panelH = padY + SCENES_HEADER_H + 5.0F + gridH + 6.0F + SCENES_FOOTER_H + padY * 0.65F;

      Ui2D.glassCard(
         ctx, this.panelX, this.panelY, this.panelW, this.panelH, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_VIOLET, alpha),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, alpha * 0.72F),
         9.0F, 1.2F
      );

      float hx = this.panelX + padX;
      float hy = this.panelY + padY;
      boolean allOn = SexmodConfig.isAllScenesEnabled();

      Ui2D.icon(ctx, UiIcons.SCENES, hx, hy + 2.0F, 12.0F, 12.0F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));
      Ui2D.text(ctx, UiFontWeight.BOLD, I18n.get("gui.sexmod.scenes.title"), hx + 16.5F, hy + 2.2F, 9.8F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

      String pillLabel = I18n.get(allOn ? "gui.sexmod.scenes.toggle_all_on" : "gui.sexmod.scenes.toggle_all");
      float pillTextW = Ui2D.textWidth(UiFontWeight.SEMIBOLD, pillLabel, 7.0F);
      this.allScenesPillW = pillTextW + 28.0F;
      this.allScenesPillH = 15.5F;
      this.allScenesPillX = this.panelX + this.panelW - padX - this.allScenesPillW;
      this.allScenesPillY = hy + 0.5F;
      boolean pillHover = Ui2D.isHovered(dmx, dmy,
         this.allScenesPillX, this.allScenesPillY, this.allScenesPillW, this.allScenesPillH);

      if (allOn || pillHover) {
         Ui2D.glow(ctx, this.allScenesPillX, this.allScenesPillY, this.allScenesPillW, this.allScenesPillH,
            7.8F, 4.5F, UiTheme.withAlpha(allOn ? UiTheme.GLOW_VIOLET : UiTheme.GLOW_PINK, alpha * 0.7F));
      }
      Ui2D.roundedVerticalGradient(ctx, this.allScenesPillX, this.allScenesPillY, this.allScenesPillW, this.allScenesPillH, 7.8F,
         UiTheme.withAlpha(allOn ? UiTheme.TAB_VIOLET_TOP : (pillHover ? 0xB84A3960 : 0x992B2139), alpha),
         UiTheme.withAlpha(allOn ? UiTheme.TAB_VIOLET_BOTTOM : (pillHover ? 0xC8362849 : 0xB81E1729), alpha));
      Ui2D.roundedBorderHorizontal(ctx, this.allScenesPillX, this.allScenesPillY, this.allScenesPillW, this.allScenesPillH, 7.8F, 0.85F,
         UiTheme.withAlpha(allOn ? UiTheme.BORDER_PINK : (pillHover ? UiTheme.BORDER_LAVENDER : 0x60C49AFF), alpha),
         UiTheme.withAlpha(allOn ? UiTheme.BORDER_LAVENDER : 0x50A684F0, alpha));
      Ui2D.icon(ctx, UiIcons.GRID_SMALL, this.allScenesPillX + 5.5F, this.allScenesPillY + 3.8F, 7.5F, 7.5F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, pillLabel, this.allScenesPillX + 16.0F, this.allScenesPillY + 3.8F, 7.0F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
      Ui2D.icon(ctx, UiIcons.CHEVRON_RIGHT, this.allScenesPillX + this.allScenesPillW - 10.5F,
         this.allScenesPillY + 4.0F, 7.2F, 7.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));

      float gridStartX = this.panelX + (this.panelW - gridW) * 0.5F;
      float gridStartY = hy + SCENES_HEADER_H + 5.0F;
      int startIdx = this.scenePage * SCENES_PER_PAGE;

      if (scenes.isEmpty()) {
         Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, I18n.get("gui.sexmod.scenes.empty"),
            0.0F, gridStartY + gridH * 0.5F - 4.0F, 8.0F, UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);
      } else {
         for (int slot = 0; slot < SCENES_PER_PAGE; slot++) {
            int idx = startIdx + slot;
            if (idx >= scenes.size()) {
               break;
            }
            SceneEntry scene = scenes.get(idx);
            int col = slot % 3;
            int row = slot / 3;
            float sx = gridStartX + col * (SCENE_CARD_W + SCENE_CARD_GAP);
            float sy = gridStartY + row * (SCENE_CARD_H + SCENE_CARD_GAP);
            this.drawSceneCard(ctx, scene, slot, sx, sy, alpha, dmx, dmy);
         }
      }

      float footY = gridStartY + gridH + 6.0F;
      float footCy = footY + SCENES_FOOTER_H * 0.5F;
      this.prevPageCx = -30.0F;
      this.prevPageCy = footCy;
      this.nextPageCx = 30.0F;
      this.nextPageCy = footCy;

      drawPageButton(ctx, this.prevPageCx, this.prevPageCy, UiIcons.CHEVRON_LEFT, this.scenePage > 0, alpha, dmx, dmy);
      String pageStr = (this.scenePage + 1) + " / " + totalPages;
      Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, pageStr, 0.0F, footCy - 4.2F, 8.0F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
      drawPageButton(ctx, this.nextPageCx, this.nextPageCy, UiIcons.CHEVRON_RIGHT, this.scenePage < totalPages - 1, alpha, dmx, dmy);
   }

   private void drawSceneCard(
      GuiGraphicsExtractor ctx, SceneEntry scene, int slotIndex, float x, float y, float alpha, float dmx, float dmy
   ) {
      boolean hovered = Ui2D.isHovered(dmx, dmy, x, y, SCENE_CARD_W, SCENE_CARD_H);
      float r = UiTheme.RADIUS_CARD;

      if (hovered) {
         Ui2D.glow(ctx, x, y, SCENE_CARD_W, SCENE_CARD_H, r, 5.5F,
            UiTheme.withAlpha(UiTheme.GLOW_PINK, alpha * 0.9F));
      }

      Identifier preview = UiIcons.optionalScenePreview(scene.actionId);
      if (preview != null) {
         Ui2D.roundedImage(ctx, preview, x, y, SCENE_CARD_W, SCENE_CARD_H, r, 0.72F,
            UiTheme.withAlpha(0xFFFFFFFF, alpha));
      } else {
         int[][] palettes = {
            {0xFF6B3D68, 0xFF23152C},
            {0xFF563B74, 0xFF1F142D},
            {0xFF723F64, 0xFF271529},
            {0xFF473F78, 0xFF1B1530},
            {0xFF663B6C, 0xFF21142A},
            {0xFF6D4066, 0xFF24152B}
         };
         int[] pal = palettes[slotIndex % palettes.length];
         Ui2D.roundedVerticalGradient(ctx, x, y, SCENE_CARD_W, SCENE_CARD_H, r,
            UiTheme.withAlpha(pal[0], alpha * (hovered ? 1.0F : 0.94F)),
            UiTheme.withAlpha(pal[1], alpha * 0.98F));
         Ui2D.circle(ctx, x + SCENE_CARD_W * 0.5F, y + 17.5F, 11.0F,
            UiTheme.withAlpha(hovered ? 0x38F49ACD : 0x20C59BFF, alpha));
         Ui2D.icon(ctx, UiIcons.HEART, x + SCENE_CARD_W * 0.5F - 7.0F, y + 10.5F, 14.0F, 14.0F,
            UiTheme.withAlpha(hovered ? UiTheme.ACCENT_PINK : 0x88F4CBE6, alpha));
      }

      Ui2D.roundedBorderHorizontal(ctx, x, y, SCENE_CARD_W, SCENE_CARD_H, r, hovered ? 1.3F : 0.85F,
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_PINK : 0x55E8CEFA, alpha),
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_LAVENDER : 0x45B494EE, alpha));

      if (scene.customScene) {
         String badge = I18n.get("gui.sexmod.packs.scene_badge");
         float bw = Ui2D.textWidth(UiFontWeight.BOLD, badge, 5.4F) + 7.0F;
         Ui2D.roundedRect(ctx, x + 3.5F, y + 3.5F, bw, 9.5F, 4.75F, UiTheme.withAlpha(0xC83A2156, alpha));
         Ui2D.roundedBorder(ctx, x + 3.5F, y + 3.5F, bw, 9.5F, 4.75F, 0.65F, UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha));
         Ui2D.text(ctx, UiFontWeight.BOLD, badge, x + 7.0F, y + 5.1F, 5.4F,
            UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
      }

      if (scene.price != null && !scene.price.isEmpty()) {
         String countStr = scene.price.getCount() + "x";
         float cw = Ui2D.textWidth(UiFontWeight.SEMIBOLD, countStr, 6.4F);
         float bw = cw + 18.0F;
         float bx = x + SCENE_CARD_W - bw - 3.5F;
         float by = y + 3.5F;
         Ui2D.roundedRect(ctx, bx, by, bw, 12.0F, 6.0F, UiTheme.withAlpha(0xC0140E1E, alpha));
         Ui2D.roundedBorder(ctx, bx, by, bw, 12.0F, 6.0F, 0.65F, UiTheme.withAlpha(0x66F6C26B, alpha));
         Ui2D.text(ctx, UiFontWeight.SEMIBOLD, countStr, bx + 4.0F, by + 2.5F, 6.4F,
            UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
         ctx.pose().pushMatrix();
         ctx.pose().translate(bx + cw + 5.0F, by + 1.0F);
         ctx.pose().scale(0.62F, 0.62F);
         ctx.item(scene.price, 0, 0);
         ctx.pose().popMatrix();
      }

      float labelSize = 7.2F;
      String fit = Ui2D.ellipsis(UiFontWeight.SEMIBOLD, scene.label, labelSize, SCENE_CARD_W - 9.0F);
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, fit, x + 5.0F, y + SCENE_CARD_H - 12.5F, labelSize,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), true);

      this.sceneCardHits.add(new HitRect(x, y, SCENE_CARD_W, SCENE_CARD_H,
         () -> this.sendAction(scene.actionId, scene.price)));
   }

   private void drawPageButton(
      GuiGraphicsExtractor ctx, float cx, float cy, Identifier iconId, boolean enabled, float alpha, float dmx, float dmy
   ) {
      boolean hovered = enabled && isCircleHovered(dmx, dmy, cx, cy, this.pageBtnR);
      if (hovered) {
         Ui2D.glow(ctx, cx - 7.5F, cy - 7.5F, 15.0F, 15.0F, 7.5F, 5.0F, UiTheme.withAlpha(UiTheme.GLOW_VIOLET, alpha * 0.8F));
      }
      Ui2D.circle(ctx, cx, cy, 8.0F, UiTheme.withAlpha(hovered ? 0xB84A3664 : (enabled ? 0x8A282034 : 0x441B1622), alpha));
      Ui2D.circleRing(ctx, cx, cy, 8.0F, 0.85F,
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_PINK : (enabled ? 0x60C49AFF : 0x26FFFFFF), alpha),
         UiTheme.withAlpha(hovered ? UiTheme.BORDER_LAVENDER : (enabled ? 0x48A684F0 : 0x20FFFFFF), alpha));
      Ui2D.icon(ctx, iconId, cx - 3.6F, cy - 3.6F, 7.2F, 7.2F,
         UiTheme.withAlpha(enabled ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED, alpha));
   }

   private void drawBottomLeftHint(GuiGraphicsExtractor ctx, float alpha) {
      String hint = I18n.get("gui.sexmod.hint.open_menu");
      float fontSize = 6.8F;
      float tw = Ui2D.textWidth(UiFontWeight.MEDIUM, hint, fontSize);
      float pw = tw + 22.0F;
      float ph = 15.0F;
      float px = 8.0F;
      float py = this.height - ph - 8.0F;

      Ui2D.glassFill(ctx, px, py, pw, ph, ph * 0.5F,
         UiTheme.withAlpha(0xB8181320, alpha), UiTheme.withAlpha(0xC8100C16, alpha), 0.04F);
      Ui2D.roundedBorder(ctx, px, py, pw, ph, ph * 0.5F, 0.75F, UiTheme.withAlpha(0x45FFFFFF, alpha));
      Ui2D.icon(ctx, UiIcons.MOUSE_RMB, px + 5.5F, py + 2.8F, 9.5F, 9.5F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha));
      Ui2D.text(ctx, UiFontWeight.MEDIUM, hint, px + 17.0F, py + 3.8F, fontSize,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
   }

   private List<ListEntry> buildInteractEntries() {
      List<ListEntry> list = new ArrayList<>();
      list.add(new ListEntry(
         I18n.get("gui.sexmod.tab.interact.status"), UiIcons.STATUS, ItemStack.EMPTY,
         () -> {
            if (this.minecraft != null) {
               this.actionChosen = true;
               this.minecraft.gui.setScreen(new GirlStatusScreen(this.girl, this));
            }
         }
      ));

      if (this.girl.hasCompanionCommands()) {
         boolean followingMe = this.minecraft != null && this.minecraft.player != null
            ? this.girl.isMasterOf(this.minecraft.player)
            : this.hasMaster;
         if (!followingMe) {
            list.add(new ListEntry(I18n.get("action.names.followme"), UiIcons.FOLLOW, ItemStack.EMPTY,
               () -> this.sendCommand("action.names.followme")));
         } else {
            list.add(new ListEntry(I18n.get("action.names.stopfollowme"), UiIcons.STOP, ItemStack.EMPTY,
               () -> this.sendCommand("action.names.stopfollowme")));
         }
         list.add(new ListEntry(I18n.get("action.names.gohome"), UiIcons.HOME, ItemStack.EMPTY,
            () -> this.sendCommand("action.names.gohome")));
         list.add(new ListEntry(I18n.get("action.names.setnewhome"), UiIcons.GEAR, ItemStack.EMPTY,
            () -> {
               if (this.minecraft != null) {
                  this.actionChosen = true;
                  this.minecraft.gui.setScreen(new GirlHomeSettingsScreen(this.girl, this));
               }
            }));
         list.add(new ListEntry(I18n.get("action.names.equipment"), UiIcons.BAG, ItemStack.EMPTY,
            () -> this.sendCommand("action.names.equipment")));
      }

      for (SceneGirlEntity.InteractionSection section : this.girl.interactionSections()) {
         var opt = section.directOption();
         if (opt.isPresent() && isSocialExtraAction(opt.get().actionId())) {
            String id = opt.get().actionId();
            ItemStack price = opt.get().price();
            list.add(new ListEntry(I18n.get(opt.get().labelKey()), UiIcons.HEART, ItemStack.EMPTY,
               () -> this.sendAction(id, price)));
         }
      }
      return list;
   }

   private List<ListEntry> buildCommandEntries() {
      List<ListEntry> list = new ArrayList<>();
      if (this.plantsSubmenuOpen) {
         list.add(new ListEntry(I18n.get("gui.sexmod.cmd.back"), UiIcons.CHEVRON_LEFT, ItemStack.EMPTY,
            () -> this.plantsSubmenuOpen = false));
         list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_flowers"), null, new ItemStack(Items.POPPY),
            () -> this.sendCommand("cmd.sexmod.gather_flowers")));
         list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_crops"), null, new ItemStack(Items.WHEAT),
            () -> this.sendCommand("cmd.sexmod.gather_crops")));
         return list;
      }
      list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_wood"), null, new ItemStack(Items.OAK_SAPLING),
         () -> this.sendCommand("cmd.sexmod.gather_wood")));
      list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_stone"), null, new ItemStack(Items.COBBLESTONE),
         () -> this.sendCommand("cmd.sexmod.gather_stone")));
      list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_ore"), null, new ItemStack(Items.IRON_PICKAXE),
         () -> this.sendCommand("cmd.sexmod.gather_ore")));
      list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_plants") + "  ›", null, new ItemStack(Items.WHEAT),
         () -> this.plantsSubmenuOpen = true));
      list.add(new ListEntry(I18n.get("gui.sexmod.cmd.gather_food"), null, new ItemStack(Items.APPLE),
         () -> this.sendCommand("cmd.sexmod.gather_food")));
      return list;
   }

   private boolean isReadOnlyVisitor() {
      return this.girl.hasOwner()
         && this.minecraft != null
         && this.minecraft.player != null
         && !this.girl.isOwner(this.minecraft.player);
   }

   private List<SceneEntry> buildSceneEntries() {
      List<SceneEntry> list = new ArrayList<>();
      for (SceneGirlEntity.InteractionSection section : this.girl.interactionSections()) {
         var direct = section.directOption();
         if (direct.isPresent()) {
            SceneGirlEntity.InteractionOption opt = direct.get();
            if (!isSocialExtraAction(opt.actionId())) {
               boolean dressUp = "strip".equals(opt.actionId()) && this.girl.isNudeModel();
               String label = dressUp ? I18n.get("action.names.dressup") : I18n.get(opt.labelKey());
               ItemStack price = dressUp ? ItemStack.EMPTY : opt.price();
               list.add(new SceneEntry(opt.actionId(), label, price, false));
            }
         } else {
            for (SceneGirlEntity.InteractionOption opt : section.options()) {
               boolean dressUp = "strip".equals(opt.actionId()) && this.girl.isNudeModel();
               String label = dressUp ? I18n.get("action.names.dressup") : I18n.get(opt.labelKey());
               ItemStack price = dressUp ? ItemStack.EMPTY : opt.price();
               list.add(new SceneEntry(opt.actionId(), label, price, false));
            }
         }
      }
      for (var sb : com.nxrtweetg.sexmod.packs.CustomPackStorage.activeSceneBindingsFor(
         this.girl.characterId(), this.girl.customPackId(), SexmodConfig.isAllScenesEnabled())) {
         if (sb.mode == com.nxrtweetg.sexmod.packs.CustomPackModels.SceneBindingMode.ADD_SEPARATE) {
            list.add(new SceneEntry("custom:" + sb.id, sb.displayName, ItemStack.EMPTY, true));
         }
      }
      return list;
   }

   private static boolean isSocialExtraAction(String actionId) {
      return "talk".equals(actionId) || "headpat".equals(actionId) || "satchel".equals(actionId);
   }

   private float maxPossiblePanelHeight() {
      float scenesH = 8.0F + SCENES_HEADER_H + 5.0F + (SCENE_CARD_H * 2.0F + SCENE_CARD_GAP) + 6.0F + SCENES_FOOTER_H + 5.2F;
      float listH = LIST_PAD_Y * 2.0F + 5 * LIST_ROW_H + 4 * LIST_ROW_GAP;
      return Math.max(scenesH, listH);
   }

   private float estimateActivePanelHeight() {
      if (this.activeTab == null) {
         return 0.0F;
      }
      return switch (this.activeTab) {
         case INTERACT -> LIST_PAD_Y * 2.0F + this.buildInteractEntries().size() * LIST_ROW_H + Math.max(0, this.buildInteractEntries().size() - 1) * LIST_ROW_GAP;
         case COMMANDS -> {
            int count = this.plantsSubmenuOpen ? 3 : 5;
            yield LIST_PAD_Y * 2.0F + count * LIST_ROW_H + Math.max(0, count - 1) * LIST_ROW_GAP;
         }
         case SCENES -> {
            int count = this.buildSceneEntries().size();
            int rows = count <= 0 ? 1 : Math.min(2, (count + 2) / 3);
            float gridH = SCENE_CARD_H * rows + SCENE_CARD_GAP * Math.max(0, rows - 1);
            yield 8.0F + SCENES_HEADER_H + 5.0F + gridH + 6.0F + SCENES_FOOTER_H + 5.2F;
         }
      };
   }

   private void switchTab(Tab next) {
      this.plantsSubmenuOpen = false;
      if (this.activeTab == next) {
         this.activeTab = null;
         this.panelSwitchAnim = 0.0F;
      } else {
         if (this.activeTab == null) {
            this.tabAnimPos = next.ordinal();
         }
         this.activeTab = next;
         this.panelSwitchAnim = 0.0F;
         this.scenePage = 0;
      }
   }

   @Override
   public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
      if (!(event.button() == 0)) {
         return super.mouseClicked(event, doubleClick);
      }
      double mx = this.toDesignX(event.x());
      double my = this.toDesignY(event.y());

      if (isCircleHovered(mx, my, this.packsBtnCx, this.packsBtnCy, this.packsBtnR)) {
         if (this.minecraft != null) {
            this.actionChosen = true;
            this.minecraft.gui.setScreen(new com.nxrtweetg.sexmod.client.packs.ResourcePackImportScreen(this));
         }
         return true;
      }

      if (isCircleHovered(mx, my, this.closeBtnCx, this.closeBtnCy, this.closeBtnR)) {
         this.onClose();
         return true;
      }

      if (this.isReadOnlyVisitor()) {
         return super.mouseClicked(event, doubleClick);
      }

      if (Ui2D.isHovered(mx, my, this.tabBarX, this.tabBarY, COL_W, TAB_BAR_H)) {
         float segW = COL_W / 3.0F;
         int idx = Math.clamp((int)((mx - this.tabBarX) / segW), 0, 2);
         this.switchTab(Tab.values()[idx]);
         return true;
      }

      if (this.activeTab == Tab.SCENES) {
         if (Ui2D.isHovered(mx, my, this.allScenesPillX, this.allScenesPillY, this.allScenesPillW, this.allScenesPillH)) {
            SexmodConfig.setAllScenesEnabled(!SexmodConfig.isAllScenesEnabled());
            this.scenePage = 0;
            this.panelSwitchAnim = 0.35F;
            return true;
         }
         int totalPages = Math.max(1, (this.buildSceneEntries().size() + SCENES_PER_PAGE - 1) / SCENES_PER_PAGE);
         if (this.scenePage > 0 && isCircleHovered(mx, my, this.prevPageCx, this.prevPageCy, this.pageBtnR)) {
            this.scenePage--;
            return true;
         }
         if (this.scenePage < totalPages - 1 && isCircleHovered(mx, my, this.nextPageCx, this.nextPageCy, this.pageBtnR)) {
            this.scenePage++;
            return true;
         }
         for (HitRect hit : this.sceneCardHits) {
            if (Ui2D.isHovered(mx, my, hit.x, hit.y, hit.w, hit.h)) {
               hit.onClick.run();
               return true;
            }
         }
      } else if (this.activeTab != null) {
         for (HitRect hit : this.rowHits) {
            if (Ui2D.isHovered(mx, my, hit.x, hit.y, hit.w, hit.h)) {
               hit.onClick.run();
               return true;
            }
         }
      }

      return super.mouseClicked(event, doubleClick);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
      if (this.activeTab == Tab.SCENES && verticalAmount != 0.0) {
         int totalPages = Math.max(1, (this.buildSceneEntries().size() + SCENES_PER_PAGE - 1) / SCENES_PER_PAGE);
         int next = Math.clamp(this.scenePage - (int)Math.signum(verticalAmount), 0, totalPages - 1);
         if (next != this.scenePage) {
            this.scenePage = next;
            return true;
         }
      }
      return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
   }

   @Override
   public boolean keyPressed(KeyEvent event) {
      if (event.key() == InputConstants.KEY_ESCAPE) {
         this.onClose();
         return true;
      }
      if (event.key() == InputConstants.KEY_1) {
         this.switchTab(Tab.INTERACT);
         return true;
      }
      if (event.key() == InputConstants.KEY_2) {
         this.switchTab(Tab.COMMANDS);
         return true;
      }
      if (event.key() == InputConstants.KEY_3) {
         this.switchTab(Tab.SCENES);
         return true;
      }
      return super.keyPressed(event);
   }

   private void sendCommand(String commandKey) {
      this.actionChosen = true;
      ClientPlayNetworking.send(new GirlCommandPayload(this.entityId, commandKey));
      this.onClose();
   }

   private void sendAction(String actionId, ItemStack price) {
      this.actionChosen = true;
      LocalPlayer player = Minecraft.getInstance().player;
      if (player != null && !GirlPayment.canAfford(player, price)) {
         com.nxrtweetg.sexmod.client.ui.hud.GirlDialogueHud.push(
            this.entityId, this.girlName, false, I18n.get(this.girl.dialogueKey("cannotafford")), 0
         );
         player.level()
            .playLocalSound(
               player.blockPosition(),
               SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("sexmod", this.girl.voice("sadoh", 2) + "1")),
               SoundSource.NEUTRAL,
               1.0F,
               1.0F,
               false
            );
         this.onClose();
         return;
      }

      ClientPlayNetworking.send(new JennyStartInteractionPayload(this.entityId, actionId));
      this.onClose();
   }

   @Override
   public void tick() {
      super.tick();
      if (this.minecraft != null && this.minecraft.player != null) {
         this.girl.getNavigation().stop();
         this.girl.setDeltaMovement(this.girl.getDeltaMovement().multiply(0.0, 1.0, 0.0));
         this.girl.getLookControl().setLookAt(this.minecraft.player, 30.0F, 30.0F);
         if (++this.menuKeepAliveTicks >= 20) {
            this.menuKeepAliveTicks = 0;
            ClientPlayNetworking.send(new GirlCommandPayload(this.entityId, "menu_open"));
         }
      }
   }

   @Override
   public void onClose() {
      ClientPlayNetworking.send(new GirlCommandPayload(this.entityId, "menu_close"));
      if (!this.actionChosen) {
         if (this.girl instanceof com.nxrtweetg.sexmod.girls.allie.AllieEntity) {
            ClientPlayNetworking.send(new GirlCommandPayload(this.entityId, "allie_dismiss_free"));
         } else if (!this.girl.customActionId().isEmpty() || this.girl.customPhase() == GirlCustomPhase.WAITING) {
            ClientPlayNetworking.send(new JennySceneInputPayload(this.entityId, "reset"));
         }
      }
      super.onClose();
   }

   private static boolean isCircleHovered(double mx, double my, float cx, float cy, float r) {
      double dx = mx - cx;
      double dy = my - cy;
      return dx * dx + dy * dy <= r * r;
   }

   private record ListEntry(String label, Identifier uiIcon, ItemStack itemIcon, Runnable onClick) {
   }

   private record SceneEntry(String actionId, String label, ItemStack price, boolean customScene) {
   }

   private record HitRect(float x, float y, float w, float h, Runnable onClick) {
   }
}
