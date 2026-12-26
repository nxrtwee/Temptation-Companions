package com.nxrtweetg.sexmod.client.ui.widget;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.mixin.client.EditBoxAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/**
 * Native {@link EditBox} keeping 100% of vanilla keyboard, IME, clipboard, selection, and cursor
 * mechanics, while rendering its frame, text, selection highlight, placeholder hint, and blinking
 * caret exclusively through {@link Ui2D} and our crisp Inter SDF font.
 */
@Environment(EnvType.CLIENT)
public final class UiGlassEditBox extends EditBox {
   private final float fontSize;
   private float scrollOffsetPx;
   private float renderAlpha = 1.0F;

   public UiGlassEditBox(Font font, int x, int y, int width, int height, Component message, float fontSize) {
      super(font, x, y, width, height, message);
      this.fontSize = fontSize;
      this.setBordered(false);
      this.setTextColor(UiTheme.TEXT_PRIMARY);
      this.setTextColorUneditable(UiTheme.TEXT_MUTED);
   }

   public void setRenderAlpha(float alpha) {
      this.renderAlpha = alpha;
   }

   public void setShown(boolean shown) {
      this.visible = shown;
      this.active = shown;
   }

   public boolean isShown() {
      return this.visible;
   }

   @Override
   public void extractWidgetRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float partialTick) {
      if (!this.visible) {
         return;
      }

      float x = this.getX();
      float y = this.getY();
      float w = this.getWidth();
      float h = this.getHeight();
      boolean focused = this.isFocused();
      float a = this.renderAlpha;

      // Glass socket frame with pink/lavender glow when focused
      UiGlassWidgets.glassInputFrame(ctx, x, y, w, h, focused, a);

      float padX = 5.0F;
      float innerW = Math.max(4.0F, w - padX * 2.0F);
      float textY = y + (h - this.fontSize) * 0.5F - 0.5F;

      String value = this.getValue();
      int cursor = Math.clamp(this.getCursorPosition(), 0, value.length());
      int highlight = Math.clamp(((EditBoxAccessor)(Object)this).sexmod$getHighlightPos(), 0, value.length());

      // Keep cursor inside visible horizontal window
      float cursorPx = Ui2D.textWidth(UiFontWeight.MEDIUM, value.substring(0, cursor), this.fontSize);
      if (cursorPx - this.scrollOffsetPx > innerW - 2.0F) {
         this.scrollOffsetPx = cursorPx - innerW + 2.0F;
      } else if (cursorPx - this.scrollOffsetPx < 0.0F) {
         this.scrollOffsetPx = Math.max(0.0F, cursorPx - 4.0F);
      }
      float maxTextW = Ui2D.textWidth(UiFontWeight.MEDIUM, value, this.fontSize);
      if (maxTextW <= innerW) {
         this.scrollOffsetPx = 0.0F;
      }

      int sx0 = Math.round(x + padX - 1.0F);
      int sy0 = Math.round(y + 1.0F);
      int sx1 = Math.round(x + w - padX + 1.0F);
      int sy1 = Math.round(y + h - 1.0F);
      ctx.enableScissor(sx0, sy0, sx1, sy1);

      float drawX = x + padX - this.scrollOffsetPx;

      // Selection highlight pill
      if (focused && highlight != cursor && !value.isEmpty()) {
         int sMin = Math.min(cursor, highlight);
         int sMax = Math.max(cursor, highlight);
         float selX0 = drawX + Ui2D.textWidth(UiFontWeight.MEDIUM, value.substring(0, sMin), this.fontSize);
         float selX1 = drawX + Ui2D.textWidth(UiFontWeight.MEDIUM, value.substring(0, sMax), this.fontSize);
         Ui2D.roundedRect(ctx, selX0, textY - 0.5F, Math.max(1.0F, selX1 - selX0), this.fontSize + 2.0F, 2.0F,
            UiTheme.withAlpha(0x70C59BFF, a));
      }

      if (value.isEmpty()) {
         Component hintComp = ((EditBoxAccessor)(Object)this).sexmod$getHint();
         if (hintComp != null && !hintComp.getString().isEmpty()) {
            Ui2D.text(ctx, UiFontWeight.REGULAR, hintComp.getString(), drawX, textY, this.fontSize,
               UiTheme.withAlpha(UiTheme.TEXT_MUTED, a * 0.85F), false);
         }
      } else {
         int fg = this.active ? UiTheme.TEXT_PRIMARY : UiTheme.TEXT_MUTED;
         Ui2D.text(ctx, UiFontWeight.MEDIUM, value, drawX, textY, this.fontSize,
            UiTheme.withAlpha(fg, a), false);
      }

      // Smooth blinking SDF caret
      if (focused && this.active && ((System.currentTimeMillis() / 500L) & 1L) == 0L) {
         float cx = drawX + cursorPx;
         Ui2D.roundedRect(ctx, cx, textY - 0.5F, 0.9F, this.fontSize + 2.0F, 0.45F,
            UiTheme.withAlpha(UiTheme.ACCENT_PINK, a));
      }

      ctx.disableScissor();
   }
}
