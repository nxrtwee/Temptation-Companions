package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import com.nxrtweetg.sexmod.girls.inventory.GirlInventoryMenu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Full companion inventory screen (6 equipment slots + 27 backpack slots + player inventory).
 * Rendered with the shared Ui2D frosted-glass engine & Inter SDF typography while preserving
 * exact vanilla container slot coordinates and drag/shift-click interactions.
 */
@Environment(EnvType.CLIENT)
public final class GirlInventoryScreen extends AbstractContainerScreen<GirlInventoryMenu> {
   private static final int PANEL_WIDTH = 176;
   private static final int PANEL_HEIGHT = 173;

   public GirlInventoryScreen(GirlInventoryMenu menu, Inventory playerInventory, Component title) {
      super(menu, playerInventory, title, PANEL_WIDTH, PANEL_HEIGHT);
   }

   @Override
   public void extractContents(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      int x = this.leftPos;
      int y = this.topPos;

      // Frosted-glass outer frame with pastel glow matching the rest of the 1.4 UI
      Ui2D.glassCard(
         ctx, x - 4.0F, y - 18.0F, PANEL_WIDTH + 8.0F, PANEL_HEIGHT + 22.0F, UiTheme.RADIUS_PANEL,
         UiTheme.GLASS_BG_DARK_TOP, UiTheme.GLASS_BG_DARK_BOTTOM,
         UiTheme.BORDER_LAVENDER, UiTheme.BORDER_PINK,
         UiTheme.GLOW_VIOLET, 10.0F, 1.15F
      );

      // Header bar with bag icon & Inter Bold title
      Ui2D.icon(ctx, UiIcons.BAG, x + 4.0F, y - 11.5F, 10.5F, 10.5F, UiTheme.ACCENT_PINK);
      String titleText = this.title != null ? this.title.getString() : "Inventory";
      Ui2D.text(ctx, UiFontWeight.BOLD, Ui2D.ellipsis(UiFontWeight.BOLD, titleText, 8.6F, PANEL_WIDTH - 24.0F),
         x + 18.0F, y - 11.0F, 8.6F, UiTheme.TEXT_PRIMARY, true);

      // Render every real container slot inside crisp rounded glass sockets
      for (Slot slot : this.menu.slots) {
         float sx = x + slot.x - 1.0F;
         float sy = y + slot.y - 1.0F;
         boolean hovered = Ui2D.isHovered(mouseX, mouseY, sx, sy, 18.0F, 18.0F);
         Ui2D.roundedRect(ctx, sx, sy, 18.0F, 18.0F, 3.8F, hovered ? 0xAA4A3960 : 0x7A1C1527);
         Ui2D.roundedBorder(ctx, sx, sy, 18.0F, 18.0F, 3.8F, 0.65F,
            hovered ? UiTheme.BORDER_PINK : 0x42C49AFF);
      }

      super.extractContents(ctx, mouseX, mouseY, partialTick);
   }

   @Override
   protected void extractLabels(GuiGraphicsExtractor context, int mouseX, int mouseY) {
   }
}
