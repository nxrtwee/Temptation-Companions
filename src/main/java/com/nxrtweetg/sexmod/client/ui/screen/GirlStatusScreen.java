package com.nxrtweetg.sexmod.client.ui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.nxrtweetg.sexmod.client.GirlHomeSettingsScreen;
import com.nxrtweetg.sexmod.client.GirlPreviewCameraController;
import com.nxrtweetg.sexmod.client.ui.ClientCompanionStatusCache;
import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiCompanionText;
import com.nxrtweetg.sexmod.client.ui.widget.UiGlassWidgets;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.girls.GirlEntity;
import com.nxrtweetg.sexmod.girls.ModEntities;
import com.nxrtweetg.sexmod.girls.SceneGirlEntity;
import com.nxrtweetg.sexmod.network.GirlCommandPayload;
import com.nxrtweetg.sexmod.network.RequestCompanionPreviewPayload;
import com.nxrtweetg.sexmod.network.RequestCompanionStatusPayload;
import com.nxrtweetg.sexmod.network.SyncCompanionPreviewPayload;
import com.nxrtweetg.sexmod.network.SyncCompanionStatusPayload;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * Unrestricted Live World Preview &amp; Status screen (keybind V).
 * <ul>
 *   <li>Opens from ANY distance or dimension via server-side ownership &amp; ref-counted chunk tickets.</li>
 *   <li>When the companion is streamed on the client, renders the live world directly behind the
 *       compact right-side glass panel with a mouse-draggable, zoomable orbiting camera above her.</li>
 *   <li>When outside client chunk tracking range or in another dimension, displays live server
 *       telemetry alongside a full-body 3D preview card.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class GirlStatusScreen extends Screen {
   private static final EquipmentSlot[] GEAR_SLOTS = {
      EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
      EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
   };

   private static final float PANEL_W = 248.0F;
   private static final float PANEL_H = 248.0F;
   private static final float RIGHT_MARGIN = 10.0F;
   private static final float BUTTON_H = 19.0F;

   private GirlEntity girl;
   private final Screen parentScreen;
   private SceneGirlEntity remoteDummy;
   private String remoteDummyChar = "";

   private float openAnim;
   private int refreshTicks;
   private float uiScale = 1.0F;
   private float panelLeftScreen;
   private float panelTopScreen;
   private float panelScaledW;
   private float panelScaledH;
   private float originX;
   private float originY;

   private boolean draggingOrbit;
   private double lastMouseX;
   private double lastMouseY;

   private float btnEquipX, btnEquipY, btnEquipW;
   private float btnHomeX, btnHomeY, btnHomeW;
   private float btnCloseX, btnCloseY, btnCloseW;
   private float closeCircleX, closeCircleY, closeCircleR = 9.5F;

   public GirlStatusScreen(GirlEntity girl, Screen parentScreen) {
      super(girl != null ? girl.getName() : Component.literal("Preview"));
      this.girl = girl;
      this.parentScreen = parentScreen;
   }

   @Override
   protected void init() {
      super.init();
      ClientPlayNetworking.send(new RequestCompanionPreviewPayload(true));
      GirlPreviewCameraController.activate(this.girl != null ? this.girl.getId() : -1);
      if (this.girl != null) {
         ClientPlayNetworking.send(new RequestCompanionStatusPayload(this.girl.getId()));
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (this.girl == null || this.girl.isRemoved()) {
         GirlEntity streamed = GirlPreviewCameraController.resolveStreamedCompanion();
         if (streamed != null) {
            this.girl = streamed;
         }
      }
      if (++this.refreshTicks >= 15) {
         this.refreshTicks = 0;
         if (this.girl != null) {
            ClientPlayNetworking.send(new RequestCompanionStatusPayload(this.girl.getId()));
         }
      }
   }

   public boolean isInGameUi() {
      return true;
   }

   @Override
   public boolean isPauseScreen() {
      return false;
   }

   @Override
   public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float partialTick) {}
   @Override
   public void renderTransparentBackground(GuiGraphics context) {
   }

   private int renderMouseX;
   private int renderMouseY;

   @Override
   public void render(GuiGraphics ctx, int mouseX, int mouseY, float partialTick) {
      this.renderMouseX = mouseX;
      this.renderMouseY = mouseY;
      float delta = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaTicks();
      this.openAnim = Math.min(1.0F, this.openAnim + delta / 5.0F);
      float ease = 1.0F - (float)Math.pow(1.0F - this.openAnim, 3.0);

      SyncCompanionPreviewPayload remote = GirlPreviewCameraController.latestPayload();
      GirlEntity liveGirl = GirlPreviewCameraController.resolveStreamedCompanion();
      if (liveGirl != null) {
         this.girl = liveGirl;
      }
      boolean worldOrbitLive = GirlPreviewCameraController.isWorldOrbitAvailable();

      // Subtle atmospheric right-side tint when orbiting the real world; soft dim otherwise
      if (worldOrbitLive) {
         int vigStart = Math.round(this.width * 0.48F);
         Ui2D.roundedHorizontalGradient(
            ctx, vigStart, 0, this.width - vigStart + 4.0F, this.height, 0.0F,
            0x000A0614, UiTheme.withAlpha(0x480B0714, ease)
         );
      } else {
         int dimAlpha = Math.round(ease * 72.0F);
         ctx.fill(0, 0, this.width, this.height, (dimAlpha << 24) | 0x0A0612);
      }

      this.uiScale = Math.clamp(Math.min((this.width * 0.46F - RIGHT_MARGIN) / PANEL_W, (this.height - 16.0F) / PANEL_H), 0.58F, 1.0F);
      this.panelScaledW = PANEL_W * this.uiScale;
      this.panelScaledH = PANEL_H * this.uiScale;
      this.originX = this.width - RIGHT_MARGIN - this.panelScaledW * 0.5F + (1.0F - ease) * 16.0F;
      this.originY = this.height * 0.5F;
      this.panelLeftScreen = this.originX - this.panelScaledW * 0.5F;
      this.panelTopScreen = this.originY - this.panelScaledH * 0.5F;

      float dmx = (float)((mouseX - this.originX) / this.uiScale);
      float dmy = (float)((mouseY - this.originY) / this.uiScale);

      // Left viewport hint when live world orbit camera is active; 3D fallback card when far away
      if (worldOrbitLive) {
         this.drawOrbitHint(ctx, ease);
      } else {
         this.drawRemoteFallbackModel(ctx, remote, ease);
      }

      // Resolve telemetry (prefer live preview payload from server, fall back to cached status snapshot)
      SyncCompanionStatusPayload snap = this.girl != null ? ClientCompanionStatusCache.get(this.girl.getId()) : null;
      boolean hasRemote = remote != null && remote.available();
      boolean hasAnyCompanion = this.girl != null || hasRemote;

      float hp = hasRemote ? remote.health() : (snap != null ? snap.health() : (this.girl != null ? this.girl.getHealth() : 0.0F));
      float maxHp = Math.max(1.0F, hasRemote ? remote.maxHealth() : (snap != null ? snap.maxHealth() : (this.girl != null ? this.girl.getMaxHealth() : 20.0F)));
      float hunger = hasRemote ? remote.hunger() : (snap != null ? snap.hunger() : (this.girl != null ? this.girl.trackedHunger() : 20.0F));
      String homeName = hasRemote ? remote.assignedHome() : (snap != null ? snap.assignedHome() : (this.girl != null ? this.girl.assignedHomeName() : ""));
      boolean stayingHome = hasRemote ? remote.stayingAtHome() : (snap != null ? snap.stayingAtHome() : (this.girl != null && this.girl.isStayingAtHome()));
      String taskLabel = UiCompanionText.taskLabel(hasRemote ? remote.taskId() : (snap != null ? snap.taskId() : "idle"));
      int px = hasRemote ? Mth.floor(remote.x()) : (snap != null ? snap.posX() : (this.girl != null ? this.girl.getBlockX() : 0));
      int py = hasRemote ? Mth.floor(remote.y()) : (snap != null ? snap.posY() : (this.girl != null ? this.girl.getBlockY() : 0));
      int pz = hasRemote ? Mth.floor(remote.z()) : (snap != null ? snap.posZ() : (this.girl != null ? this.girl.getBlockZ() : 0));
      String biome = UiCompanionText.biomeLabel(hasRemote ? remote.biomeKey() : (snap != null ? snap.biomeKey() : ""));
      int usedSlots = hasRemote ? remote.usedSlots() : (snap != null ? snap.usedBackpackSlots() : 0);
      int totalSlots = hasRemote ? remote.totalSlots() : (snap != null ? snap.totalBackpackSlots() : 27);
      int totalItems = hasRemote ? remote.totalItems() : (snap != null ? snap.totalBackpackItems() : 0);
      int equippedCount = hasRemote ? remote.equippedCount() : (snap != null ? snap.equippedCount() : this.countClientEquipped());

      String compName = this.girl != null
         ? this.girl.getName().getString()
         : (hasRemote && !remote.characterId().isEmpty() ? capitalize(remote.characterId()) : "—");
      String ownerName = this.girl != null ? this.girl.trackedOwnerName() : (hasRemote ? remote.ownerName() : "");

      ctx.pose().pushMatrix();
      ctx.pose().translate(this.originX, this.originY);
      ctx.pose().scale(this.uiScale, this.uiScale);

      float rx = -PANEL_W * 0.5F;
      float startY = -PANEL_H * 0.5F;
      float pad = 12.0F;
      float innerW = PANEL_W - pad * 2.0F;

      Ui2D.glassCard(
         ctx, rx, startY, PANEL_W, PANEL_H, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_TOP, ease),
         UiTheme.withAlpha(UiTheme.GLASS_BG_DARK_BOTTOM, ease),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, ease),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, ease),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, ease * 0.72F),
         10.0F, 1.15F
      );

      float curY = startY + 11.0F;
      Ui2D.icon(ctx, UiIcons.STATUS, rx + pad, curY + 0.5F, 11.0F, 11.0F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, ease));
      String headerTitle = compName;
      if (UiCompanionText.isMultiplayerSession() && !ownerName.isEmpty()) {
         headerTitle += " \"" + ownerName + "\"";
      }
      Ui2D.text(ctx, UiFontWeight.BOLD, Ui2D.ellipsis(UiFontWeight.BOLD, headerTitle, 10.2F, innerW - 38.0F),
         rx + pad + 15.0F, curY, 10.2F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, ease), true);

      this.closeCircleX = rx + PANEL_W - pad - 8.5F;
      this.closeCircleY = curY + 5.5F;
      UiGlassWidgets.iconCircleButton(ctx, this.closeCircleX, this.closeCircleY, 8.8F, UiIcons.CLOSE, true, ease, dmx, dmy);
      curY += 20.0F;

      if (!hasAnyCompanion) {
         Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, I18n.get("gui.sexmod.preview.no_companion"),
            0.0F, startY + PANEL_H * 0.48F, 8.2F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, ease), false);
         ctx.pose().popMatrix();
         return;
      }

      // Health & Hunger bars
      float barGap = 8.0F;
      float halfBarW = (innerW - barGap) * 0.5F;
      drawStatBar(ctx, rx + pad, curY, halfBarW,
         I18n.get("gui.sexmod.status.health"),
         String.format("%.0f / %.0f", hp, maxHp),
         hp / maxHp, UiTheme.HP_BAR_LEFT, UiTheme.HP_BAR_RIGHT, ease);
      drawStatBar(ctx, rx + pad + halfBarW + barGap, curY, halfBarW,
         I18n.get("gui.sexmod.status.hunger"),
         String.format("%.0f / 20", hunger),
         hunger / 20.0F, UiTheme.HUNGER_BAR_LEFT, UiTheme.HUNGER_BAR_RIGHT, ease);
      curY += 27.0F;

      // Telemetry rows
      float rowH = 17.5F;
      float rowGap = 3.5F;
      String statusStr = this.girl != null
         ? UiCompanionText.statusLabel(this.girl)
         : (hasRemote && remote.following() ? I18n.get("gui.sexmod.status.following") : I18n.get("gui.sexmod.status.waiting"));
      int dotColor = this.girl != null ? UiCompanionText.statusColor(this.girl) : UiTheme.STATUS_ACTIVE;
      drawInfoRow(ctx, rx + pad, curY, innerW, rowH, I18n.get("gui.sexmod.status.state_label"), statusStr, dotColor, ease);
      curY += rowH + rowGap;

      drawInfoRow(ctx, rx + pad, curY, innerW, rowH, I18n.get("gui.sexmod.status.task_label"), taskLabel, UiTheme.ACCENT_LAVENDER, ease);
      curY += rowH + rowGap;

      String locText = biome + " (" + px + ", " + py + ", " + pz + ")";
      drawInfoRow(ctx, rx + pad, curY, innerW, rowH, I18n.get("gui.sexmod.status.location_label"), locText, UiTheme.TEXT_PRIMARY, ease);
      curY += rowH + rowGap;

      String homeDisplay = homeName.isEmpty()
         ? I18n.get("gui.sexmod.status.no_home")
         : homeName + (stayingHome ? " • " + I18n.get("gui.sexmod.home.staying_badge") : "");
      drawInfoRow(ctx, rx + pad, curY, innerW, rowH, I18n.get("gui.sexmod.status.home_label"), homeDisplay,
         homeName.isEmpty() ? UiTheme.TEXT_MUTED : (stayingHome ? UiTheme.STATUS_ACTIVE : UiTheme.TEXT_PRIMARY), ease);
      curY += rowH + 8.0F;

      // Equipment strip
      String invTitle = I18n.get("gui.sexmod.status.inventory_summary", usedSlots, totalSlots, totalItems, equippedCount);
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, Ui2D.ellipsis(UiFontWeight.SEMIBOLD, invTitle, 6.8F, innerW),
         rx + pad, curY, 6.8F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, ease), false);
      curY += 12.0F;

      float slotSize = 21.0F;
      float slotGap = 4.5F;
      ItemStack hoveredStack = ItemStack.EMPTY;
      for (int i = 0; i < GEAR_SLOTS.length; i++) {
         float sx = rx + pad + i * (slotSize + slotGap);
         boolean slotHover = Ui2D.isHovered(dmx, dmy, sx, curY, slotSize, slotSize);
         Ui2D.roundedRect(ctx, sx, curY, slotSize, slotSize, 5.5F,
            UiTheme.withAlpha(slotHover ? 0x994A3960 : 0x7A1E1728, ease));
         Ui2D.roundedBorder(ctx, sx, curY, slotSize, slotSize, 5.5F, 0.85F,
            UiTheme.withAlpha(slotHover ? UiTheme.BORDER_PINK : 0x45C49AFF, ease));
         if (this.girl != null) {
            ItemStack stack = this.girl.getItemBySlot(GEAR_SLOTS[i]);
            if (!stack.isEmpty()) {
               ctx.renderItem(stack, Math.round(sx + (slotSize - 16.0F) * 0.5F), Math.round(curY + (slotSize - 16.0F) * 0.5F));
               if (slotHover) {
                  hoveredStack = stack;
               }
            }
         }
      }

      // Action buttons (owner-only actions stay visible for owner; close always works)
      boolean canManage = this.girl == null || !this.girl.hasOwner() || (this.minecraft != null && this.girl.isOwner(this.minecraft.player));
      float btnY = startY + PANEL_H - BUTTON_H - 11.0F;
      float btnGap = 5.0F;
      float btnW = (innerW - btnGap * 2.0F) / 3.0F;
      this.btnEquipX = rx + pad;
      this.btnEquipY = btnY;
      this.btnEquipW = btnW;
      this.btnHomeX = rx + pad + btnW + btnGap;
      this.btnHomeY = btnY;
      this.btnHomeW = btnW;
      this.btnCloseX = rx + pad + (btnW + btnGap) * 2.0F;
      this.btnCloseY = btnY;
      this.btnCloseW = btnW;

      UiGlassWidgets.pillButton(ctx, this.btnEquipX, btnY, btnW, BUTTON_H,
         I18n.get("gui.sexmod.tab.interact.equipment"), true, canManage && this.girl != null, ease, dmx, dmy);
      UiGlassWidgets.pillButton(ctx, this.btnHomeX, btnY, btnW, BUTTON_H,
         I18n.get("gui.sexmod.status.btn_home"), false, canManage && this.girl != null, ease, dmx, dmy);
      UiGlassWidgets.pillButton(ctx, this.btnCloseX, btnY, btnW, BUTTON_H,
         I18n.get("gui.sexmod.status.btn_close"), false, true, ease, dmx, dmy);

      ctx.pose().popMatrix();

      if (!hoveredStack.isEmpty()) {
         ctx.setTooltipForNextFrame(this.font, hoveredStack, mouseX, mouseY);
      }
   }

   private void drawOrbitHint(GuiGraphics ctx, float alpha) {
      String hint = I18n.get("gui.sexmod.preview.orbit_hint");
      float size = 6.9F;
      float tw = Ui2D.textWidth(UiFontWeight.MEDIUM, hint, size);
      float pw = tw + 18.0F;
      float ph = 15.0F;
      float px = 10.0F;
      float py = this.height - ph - 10.0F;
      Ui2D.glassFill(ctx, px, py, pw, ph, ph * 0.5F,
         UiTheme.withAlpha(0xB8181320, alpha), UiTheme.withAlpha(0xC8100C16, alpha), 0.04F);
      Ui2D.roundedBorder(ctx, px, py, pw, ph, ph * 0.5F, 0.75F, UiTheme.withAlpha(0x45FFFFFF, alpha));
      Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, hint, px + pw * 0.5F, py + 3.8F, size,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
   }

   private void drawRemoteFallbackModel(GuiGraphics ctx, SyncCompanionPreviewPayload remote, float alpha) {
      if (remote == null || !remote.available()) {
         return;
      }
      if (this.minecraft != null && this.minecraft.level != null && !remote.characterId().isEmpty()) {
         if (this.remoteDummy == null || !remote.characterId().equals(this.remoteDummyChar)) {
            var type = ModEntities.all().get(remote.characterId());
            if (type != null) {
               this.remoteDummy = type.create(this.minecraft.level, EntitySpawnReason.LOAD);
               if (this.remoteDummy != null) {
                  this.remoteDummy.setId(-19999);
               }
               this.remoteDummyChar = remote.characterId();
            }
         }
      }
      float cardW = Math.min(this.panelScaledW * 0.88F, Math.max(120.0F, this.panelLeftScreen - 28.0F));
      float cardH = this.panelScaledH;
      float cx = Math.max(10.0F, (this.panelLeftScreen - cardW) * 0.5F);
      float cy = this.panelTopScreen;
      Ui2D.glassCard(
         ctx, cx, cy, cardW, cardH, UiTheme.RADIUS_PANEL,
         UiTheme.withAlpha(UiTheme.GLASS_BG_TOP, alpha),
         UiTheme.withAlpha(UiTheme.GLASS_BG_BOTTOM, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_LAVENDER, alpha),
         UiTheme.withAlpha(UiTheme.BORDER_PINK, alpha),
         UiTheme.withAlpha(UiTheme.GLOW_VIOLET, alpha * 0.6F),
         10.0F, 1.1F
      );
      if (this.remoteDummy != null) {
         Ui2D.entityFullBody(ctx, this.remoteDummy, Math.round(cx + 8.0F), Math.round(cy + 12.0F),
            Math.max(20, Math.round(cardW - 16.0F)), Math.max(20, Math.round(cardH - 54.0F)),
            this.renderMouseX, this.renderMouseY);
      }
      String badge = I18n.get("gui.sexmod.preview.remote_badge");
      Ui2D.centeredText(ctx, UiFontWeight.MEDIUM, Ui2D.ellipsis(UiFontWeight.MEDIUM, badge, 6.8F, cardW - 16.0F),
         cx + cardW * 0.5F, cy + cardH - 30.0F, 6.8F, UiTheme.withAlpha(UiTheme.ACCENT_LAVENDER, alpha), false);
      String coords = Mth.floor(remote.x()) + ", " + Mth.floor(remote.y()) + ", " + Mth.floor(remote.z());
      Ui2D.centeredText(ctx, UiFontWeight.SEMIBOLD, coords, cx + cardW * 0.5F, cy + cardH - 18.0F, 7.2F,
         UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);
   }

   private void drawStatBar(
      GuiGraphics ctx, float x, float y, float w, String label, String value,
      float frac, int colorLeft, int colorRight, float alpha
   ) {
      frac = Math.clamp(frac, 0.0F, 1.0F);
      Ui2D.text(ctx, UiFontWeight.MEDIUM, label, x, y, 7.0F, UiTheme.withAlpha(UiTheme.TEXT_SECONDARY, alpha), false);
      Ui2D.rightText(ctx, UiFontWeight.SEMIBOLD, value, x + w, y, 7.0F, UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha), false);

      float barY = y + 10.5F;
      float barH = 6.5F;
      Ui2D.roundedRect(ctx, x, barY, w, barH, 3.25F, UiTheme.withAlpha(0x881A1424, alpha));
      Ui2D.roundedBorder(ctx, x, barY, w, barH, 3.25F, 0.65F, UiTheme.withAlpha(0x40FFFFFF, alpha));
      float fillW = Math.max(frac > 0.005F ? 6.0F : 0.0F, w * frac);
      if (fillW > 0.0F) {
         Ui2D.glow(ctx, x, barY, fillW, barH, 3.25F, 4.0F, UiTheme.withAlpha(colorLeft, alpha * 0.35F));
         Ui2D.roundedHorizontalGradient(ctx, x, barY, fillW, barH, 3.25F,
            UiTheme.withAlpha(colorLeft, alpha), UiTheme.withAlpha(colorRight, alpha));
      }
   }

   private void drawInfoRow(
      GuiGraphics ctx, float x, float y, float w, float h, String key, String value, int valueColor, float alpha
   ) {
      Ui2D.roundedRect(ctx, x, y, w, h, 5.5F, UiTheme.withAlpha(0x661C1528, alpha));
      Ui2D.roundedBorder(ctx, x, y, w, h, 5.5F, 0.65F, UiTheme.withAlpha(0x36C49AFF, alpha));
      float textY = y + (h - 7.0F) * 0.5F - 0.5F;
      float keyW = Ui2D.textWidth(UiFontWeight.MEDIUM, key, 7.0F);
      Ui2D.text(ctx, UiFontWeight.MEDIUM, key, x + 7.0F, textY, 7.0F,
         UiTheme.withAlpha(UiTheme.TEXT_MUTED, alpha), false);
      String trimmed = Ui2D.ellipsis(UiFontWeight.SEMIBOLD, value, 7.0F, w - keyW - 20.0F);
      Ui2D.rightText(ctx, UiFontWeight.SEMIBOLD, trimmed, x + w - 7.0F, textY, 7.0F,
         UiTheme.withAlpha(valueColor, alpha), false);
   }

   private int countClientEquipped() {
      if (this.girl == null) {
         return 0;
      }
      int count = 0;
      for (EquipmentSlot slot : GEAR_SLOTS) {
         if (!this.girl.getItemBySlot(slot).isEmpty()) {
            count++;
         }
      }
      return count;
   }

   private static String capitalize(String s) {
      return s == null || s.isEmpty() ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
   }

   private boolean isInsidePanel(double screenX, double screenY) {
      return screenX >= this.panelLeftScreen && screenX <= this.panelLeftScreen + this.panelScaledW
         && screenY >= this.panelTopScreen && screenY <= this.panelTopScreen + this.panelScaledH;
   }

   @Override
   public boolean mouseClicked(double mouseX, double mouseY, int button) {
      if (!(button == 0)) {
         return super.mouseClicked(mouseX, mouseY, button);
      }
      double sx = mouseX;
      double sy = mouseY;
      if (!this.isInsidePanel(sx, sy) && GirlPreviewCameraController.isWorldOrbitAvailable()) {
         this.draggingOrbit = true;
         this.lastMouseX = sx;
         this.lastMouseY = sy;
         return true;
      }

      double mx = (sx - this.originX) / this.uiScale;
      double my = (sy - this.originY) / this.uiScale;
      if (UiGlassWidgets.circleHovered(mx, my, this.closeCircleX, this.closeCircleY, this.closeCircleR)) {
         this.onClose();
         return true;
      }
      boolean canManage = this.girl != null && (!this.girl.hasOwner() || (this.minecraft != null && this.girl.isOwner(this.minecraft.player)));
      if (canManage && Ui2D.isHovered(mx, my, this.btnEquipX, this.btnEquipY, this.btnEquipW, BUTTON_H)) {
         ClientPlayNetworking.send(new GirlCommandPayload(this.girl.getId(), "action.names.equipment"));
         this.cleanupPreview();
         super.onClose();
         return true;
      }
      if (canManage && Ui2D.isHovered(mx, my, this.btnHomeX, this.btnHomeY, this.btnHomeW, BUTTON_H)) {
         if (this.minecraft != null) {
            this.cleanupPreview();
            this.minecraft.setScreen(new GirlHomeSettingsScreen(this.girl, this));
         }
         return true;
      }
      if (Ui2D.isHovered(mx, my, this.btnCloseX, this.btnCloseY, this.btnCloseW, BUTTON_H)) {
         this.onClose();
         return true;
      }
      return super.mouseClicked(mouseX, mouseY, button);
   }

   @Override
   public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
      if (this.draggingOrbit && GirlPreviewCameraController.isWorldOrbitAvailable()) {
         double moveX = mouseX - this.lastMouseX;
         double moveY = mouseY - this.lastMouseY;
         this.lastMouseX = mouseX;
         this.lastMouseY = mouseY;
         GirlPreviewCameraController.dragOrbit(moveX, moveY);
         return true;
      }
      return super.mouseDragged(mouseX, mouseY, button, dx, dy);
   }

   @Override
   public boolean mouseReleased(double mouseX, double mouseY, int button) {
      if (this.draggingOrbit) {
         this.draggingOrbit = false;
         return true;
      }
      return super.mouseReleased(mouseX, mouseY, button);
   }

   @Override
   public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
      if (GirlPreviewCameraController.isWorldOrbitAvailable() && !this.isInsidePanel(mouseX, mouseY)) {
         GirlPreviewCameraController.zoom(scrollY);
         return true;
      }
      return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
   }

   @Override
   public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
      if (keyCode == InputConstants.KEY_ESCAPE || keyCode == InputConstants.KEY_V) {
         this.onClose();
         return true;
      }
      return super.keyPressed(keyCode, scanCode, modifiers);
   }

   private void cleanupPreview() {
      this.draggingOrbit = false;
      GirlPreviewCameraController.deactivate();
      ClientPlayNetworking.send(new RequestCompanionPreviewPayload(false));
   }

   @Override
   public void onClose() {
      this.cleanupPreview();
      if (this.parentScreen != null && this.minecraft != null) {
         this.minecraft.setScreen(this.parentScreen);
      } else {
         super.onClose();
      }
   }
}
