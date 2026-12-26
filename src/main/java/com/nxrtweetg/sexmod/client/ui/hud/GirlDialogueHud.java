package com.nxrtweetg.sexmod.client.ui.hud;

import com.nxrtweetg.sexmod.client.ui.font.UiFontWeight;
import com.nxrtweetg.sexmod.client.ui.render.Ui2D;
import com.nxrtweetg.sexmod.client.ui.render.UiTheme;
import com.nxrtweetg.sexmod.client.ui.widget.UiIcons;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;

/**
 * Floating frosted-glass dialogue bubbles rendered above the hotbar / survival stat bars
 * using our shared {@link Ui2D} + Inter SDF engine.
 *
 * Player bubbles use a blue-to-lavender glowing border; companion bubbles use pink-to-violet.
 */
@Environment(EnvType.CLIENT)
public final class GirlDialogueHud {
   private static final int MAX_BUBBLES = 3;
   private static final float FADE_IN_TICKS = 6.0F;
   private static final float FADE_OUT_TICKS = 14.0F;
   private static final float BUBBLE_GAP = 4.0F;
   private static final float NAME_SIZE = 6.9F;
   private static final float BODY_SIZE = 7.5F;
   private static final float LINE_H = 9.7F;
   private static final float PAD_X = 9.5F;
   private static final float PAD_TOP = 5.2F;
   private static final float PAD_BOTTOM = 5.6F;

   private static final List<Bubble> BUBBLES = new ArrayList<>();

   private GirlDialogueHud() {
   }

   public static void pushResolved(int entityId, String speakerName, boolean isPlayer, String rawText, boolean isKey, String arg0, int durationTicks) {
      String text = rawText;
      if (isKey) {
         if (arg0 != null && !arg0.isEmpty()) {
            String resolvedArg = Language.getInstance().has(arg0) ? I18n.get(arg0) : arg0;
            text = I18n.get(rawText, resolvedArg);
         } else {
            text = I18n.get(rawText);
         }
      }
      String resolvedSpeaker = (speakerName != null && Language.getInstance().has(speakerName))
         ? I18n.get(speakerName)
         : speakerName;
      push(entityId, resolvedSpeaker, isPlayer, text, durationTicks);
   }

   public static void push(int entityId, String speakerName, boolean isPlayer, String text, int durationTicks) {
      if (text == null || text.isBlank()) {
         return;
      }
      String clean = text.trim();
      int dur = durationTicks > 0 ? durationTicks : Math.clamp(Math.round(82.0F + clean.length() * 1.1F), 82, 145);
      // Avoid exact duplicate spam while the same bubble is still fresh
      if (!BUBBLES.isEmpty()) {
         Bubble latest = BUBBLES.get(BUBBLES.size() - 1);
         if (latest.isPlayer == isPlayer && latest.speakerName.equals(speakerName) && latest.text.equals(clean) && latest.ageTicks < 30.0F) {
            latest.ageTicks = Math.min(latest.ageTicks, FADE_IN_TICKS);
            return;
         }
      }
      BUBBLES.add(new Bubble(entityId, speakerName != null ? speakerName : "", isPlayer, clean, dur));
      while (BUBBLES.size() > MAX_BUBBLES) {
         BUBBLES.remove(0);
      }
   }

   public static void clear() {
      BUBBLES.clear();
   }

   public static void render(GuiGraphicsExtractor ctx, DeltaTracker tickCounter) {
      if (BUBBLES.isEmpty()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player == null || mc.gui.screen() != null) {
         return;
      }

      float dt = Math.min(1.5F, tickCounter.getGameTimeDeltaTicks());
      for (int i = BUBBLES.size() - 1; i >= 0; i--) {
         Bubble b = BUBBLES.get(i);
         b.ageTicks += dt;
         if (b.ageTicks >= b.durationTicks) {
            BUBBLES.remove(i);
         }
      }
      if (BUBBLES.isEmpty()) {
         return;
      }

      float guiW = ctx.guiWidth();
      float guiH = ctx.guiHeight();
      float maxBubbleW = Math.min(248.0F, guiW * 0.56F);
      float minBubbleW = 86.0F;
      float maxTextW = maxBubbleW - PAD_X * 2.0F - 4.0F;

      // Keep clear above hotbar + XP bar + survival hearts/hunger/armor/air/mount rows + held item tooltip
      float anchorBottom = guiH - computeBottomClearance(player);
      float cursorBottom = anchorBottom;

      // Render newest at bottom, older stacked above smoothly
      for (int i = BUBBLES.size() - 1; i >= 0; i--) {
         Bubble b = BUBBLES.get(i);
         List<String> lines = wrapText(UiFontWeight.MEDIUM, b.text, BODY_SIZE, maxTextW);
         if (lines.isEmpty()) {
            continue;
         }

         float widest = Ui2D.textWidth(UiFontWeight.SEMIBOLD, b.speakerName, NAME_SIZE) + (b.isPlayer ? 10.0F : 12.0F);
         for (String line : lines) {
            widest = Math.max(widest, Ui2D.textWidth(UiFontWeight.MEDIUM, line, BODY_SIZE));
         }
         float bubbleW = Math.clamp(widest + PAD_X * 2.0F + 4.0F, minBubbleW, maxBubbleW);
         float bubbleH = PAD_TOP + 9.4F + lines.size() * LINE_H + PAD_BOTTOM;

         float fadeIn = Math.min(1.0F, b.ageTicks / FADE_IN_TICKS);
         float easeIn = 1.0F - (float)Math.pow(1.0F - fadeIn, 3.0);
         float fadeOut = b.ageTicks > b.durationTicks - FADE_OUT_TICKS
            ? Math.max(0.0F, (b.durationTicks - b.ageTicks) / FADE_OUT_TICKS)
            : 1.0F;
         float alpha = easeIn * fadeOut;

         float targetY = cursorBottom - bubbleH;
         if (!b.yInit) {
            b.smoothY = targetY + 10.0F;
            b.yInit = true;
         } else {
            float lerpRate = Math.min(1.0F, dt * 0.42F);
            b.smoothY += (targetY - b.smoothY) * lerpRate;
         }

         float slideOffset = (1.0F - easeIn) * 8.0F;
         float drawX = (guiW - bubbleW) * 0.5F;
         float drawY = b.smoothY + slideOffset;

         if (alpha > 0.01F) {
            drawBubble(ctx, b, drawX, drawY, bubbleW, bubbleH, lines, alpha);
         }

         cursorBottom = targetY - BUBBLE_GAP;
      }
   }

   private static void drawBubble(
      GuiGraphicsExtractor ctx, Bubble b, float x, float y, float w, float h, List<String> lines, float alpha
   ) {
      int bgTop = b.isPlayer ? 0xB8182034 : 0xB8261B30;
      int bgBot = b.isPlayer ? 0xCC111624 : 0xCC1A1222;
      int borderL = b.isPlayer ? UiTheme.PLAYER_BLUE_BORDER : UiTheme.BORDER_PINK;
      int borderR = b.isPlayer ? UiTheme.PLAYER_BLUE_LAVENDER : UiTheme.BORDER_LAVENDER;
      int glow = b.isPlayer ? UiTheme.PLAYER_BLUE_GLOW : UiTheme.GLOW_PINK;
      int nameColor = b.isPlayer ? UiTheme.PLAYER_BLUE : UiTheme.ACCENT_PINK;

      Ui2D.glassCard(
         ctx, x, y, w, h, 10.0F,
         UiTheme.withAlpha(bgTop, alpha),
         UiTheme.withAlpha(bgBot, alpha),
         UiTheme.withAlpha(borderL, alpha),
         UiTheme.withAlpha(borderR, alpha),
         UiTheme.withAlpha(glow, alpha * 0.65F),
         7.0F,
         1.15F
      );

      // Subtle vertical accent bar on the left edge
      Ui2D.roundedVerticalGradient(
         ctx, x + 4.5F, y + 7.5F, 2.0F, h - 15.0F, 1.0F,
         UiTheme.withAlpha(borderL, alpha * 0.92F),
         UiTheme.withAlpha(borderR, alpha * 0.55F)
      );

      // Header row: icon/dot + speaker name
      float headerX = x + PAD_X + 1.0F;
      float headerY = y + PAD_TOP - 0.5F;
      if (b.isPlayer) {
         Ui2D.circle(ctx, headerX + 2.5F, headerY + 3.6F, 2.1F, UiTheme.withAlpha(UiTheme.PLAYER_BLUE, alpha));
         headerX += 7.5F;
      } else {
         Ui2D.icon(ctx, UiIcons.HEART, headerX, headerY + 0.4F, 6.6F, 6.6F, UiTheme.withAlpha(UiTheme.ACCENT_PINK, alpha));
         headerX += 9.0F;
      }
      Ui2D.text(ctx, UiFontWeight.SEMIBOLD, b.speakerName, headerX, headerY, NAME_SIZE,
         UiTheme.withAlpha(nameColor, alpha), true);

      // Body text lines
      float textX = x + PAD_X + 1.0F;
      float textY = y + PAD_TOP + 9.5F;
      int bodyColor = UiTheme.withAlpha(UiTheme.TEXT_PRIMARY, alpha);
      for (String line : lines) {
         Ui2D.text(ctx, UiFontWeight.MEDIUM, line, textX, textY, BODY_SIZE, bodyColor, true);
         textY += LINE_H;
      }
   }

   private static float computeBottomClearance(LocalPlayer player) {
      if (player.isCreative() || player.isSpectator()) {
         return 38.0F;
      }
      // Base survival: hotbar (22) + XP bar (7) + hearts/hunger row (10) + clean breathing room (13)
      float clearance = 52.0F;
      if (player.getArmorValue() > 0) {
         clearance += 10.0F;
      }
      if (player.getAirSupply() < player.getMaxAirSupply() || player.isEyeInFluid(FluidTags.WATER)) {
         clearance += 10.0F;
      }
      if (player.getVehicle() instanceof LivingEntity mount && mount.getMaxHealth() > 20.0F) {
         clearance += 10.0F;
      }
      return clearance;
   }

   static List<String> wrapText(UiFontWeight weight, String text, float size, float maxWidth) {
      List<String> out = new ArrayList<>();
      if (text == null || text.isEmpty()) {
         return out;
      }
      String[] paragraphs = text.split("\n");
      for (String para : paragraphs) {
         String[] words = para.split(" ");
         StringBuilder current = new StringBuilder();
         for (String word : words) {
            if (word.isEmpty()) {
               continue;
            }
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (Ui2D.textWidth(weight, candidate, size) <= maxWidth) {
               current.setLength(0);
               current.append(candidate);
            } else {
               if (!current.isEmpty()) {
                  out.add(current.toString());
               }
               if (Ui2D.textWidth(weight, word, size) <= maxWidth) {
                  current.setLength(0);
                  current.append(word);
               } else {
                  out.add(Ui2D.ellipsis(weight, word, size, maxWidth));
                  current.setLength(0);
               }
            }
         }
         if (!current.isEmpty()) {
            out.add(current.toString());
         }
      }
      return out;
   }

   private static final class Bubble {
      final int entityId;
      final String speakerName;
      final boolean isPlayer;
      final String text;
      final float durationTicks;
      float ageTicks;
      float smoothY;
      boolean yInit;

      Bubble(int entityId, String speakerName, boolean isPlayer, String text, float durationTicks) {
         this.entityId = entityId;
         this.speakerName = speakerName;
         this.isPlayer = isPlayer;
         this.text = text;
         this.durationTicks = durationTicks;
      }
   }
}
