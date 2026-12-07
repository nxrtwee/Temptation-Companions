package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.inventory.GirlInventoryMenu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/** Full companion inventory screen (6 equipment slots + 27 backpack slots + player inventory). */
@Environment(EnvType.CLIENT)
public final class GirlInventoryScreen extends AbstractContainerScreen<GirlInventoryMenu> {
   private static final Identifier GIRL_INVENTORY = Identifier.fromNamespaceAndPath("sexmod", "textures/gui/girlinventory.png");
   private static final int TEXTURE_SIZE = 256;
   private static final int BACKGROUND_U = 33;
   private static final int PANEL_WIDTH = 176;
   private static final int PANEL_HEIGHT = 173;

   public GirlInventoryScreen(GirlInventoryMenu menu, Inventory playerInventory, Component title) {
      super(menu, playerInventory, title, PANEL_WIDTH, PANEL_HEIGHT);
   }

   @Override
   public void extractContents(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta) {
      // Top slice: equipment slots (6) + top frame
      context.blit(
         RenderPipelines.GUI_TEXTURED,
         GIRL_INVENTORY,
         this.leftPos,
         this.topPos,
         BACKGROUND_U,
         16,
         PANEL_WIDTH,
         31,
         TEXTURE_SIZE,
         TEXTURE_SIZE
      );
      // Middle slice: 3x9 companion backpack grid
      context.blit(
         RenderPipelines.GUI_TEXTURED,
         GIRL_INVENTORY,
         this.leftPos,
         this.topPos + 31,
         BACKGROUND_U,
         47,
         PANEL_WIDTH,
         56,
         TEXTURE_SIZE,
         TEXTURE_SIZE
      );
      // Bottom slice: divider + player 3x9 + hotbar + bottom border
      context.blit(
         RenderPipelines.GUI_TEXTURED,
         GIRL_INVENTORY,
         this.leftPos,
         this.topPos + 87,
         BACKGROUND_U,
         44,
         PANEL_WIDTH,
         86,
         TEXTURE_SIZE,
         TEXTURE_SIZE
      );
      super.extractContents(context, mouseX, mouseY, delta);
   }

   @Override
   protected void extractLabels(GuiGraphicsExtractor context, int mouseX, int mouseY) {
   }
}
