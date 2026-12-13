package com.nxrtweetg.sexmod.client;

import com.nxrtweetg.sexmod.girls.inventory.GirlInventoryMenu;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

/** Full companion inventory screen (6 equipment slots + 27 backpack slots + player inventory). */
@Environment(EnvType.CLIENT)
public final class GirlInventoryScreen extends AbstractContainerScreen<GirlInventoryMenu> {
   private static final ResourceLocation GIRL_INVENTORY = ResourceLocation.fromNamespaceAndPath("sexmod", "textures/gui/girlinventory.png");
   private static final int TEXTURE_SIZE = 256;
   private static final int BACKGROUND_U = 33;
   private static final int PANEL_WIDTH = 176;
   private static final int PANEL_HEIGHT = 173;

   public GirlInventoryScreen(GirlInventoryMenu menu, Inventory playerInventory, Component title) {
      super(menu, playerInventory, title);
      this.imageWidth = PANEL_WIDTH;
      this.imageHeight = PANEL_HEIGHT;
   }

   @Override
   protected void renderBg(GuiGraphics context, float delta, int mouseX, int mouseY) {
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
   }

   @Override
   protected void renderLabels(GuiGraphics context, int mouseX, int mouseY) {
   }
}
