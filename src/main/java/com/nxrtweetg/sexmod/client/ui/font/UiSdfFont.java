package com.nxrtweetg.sexmod.client.ui.font;

import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.client.ui.render.UiGlBackend;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.InputStream;
import java.nio.ByteBuffer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;

/**
 * Runtime FreeType SDF atlas font renderer for Minecraft 1.21.4 / 1.21.1 (OpenGL 3.3 Core).
 * Produces razor-sharp Inter typography identical to 1.21.7–26.4.1.
 */
@OnlyIn(Dist.CLIENT)
public final class UiSdfFont implements AutoCloseable {
   private static final int ATLAS_SIZE = 1024;
   private static final int RASTER_PIXEL_SIZE = 32;
   private static final int SDF_PADDING = 5;
   private static final int GLYPH_PAD = 2;

   private final UiFontWeight weight;
   private final Int2ObjectOpenHashMap<Glyph> glyphs = new Int2ObjectOpenHashMap<>();

   private long ftLib;
   private ByteBuffer fontBytes;
   private FT_Face face;
   private int atlasTexId;

   private int cursorX = GLYPH_PAD;
   private int cursorY = GLYPH_PAD;
   private int rowHeight;

   private float ascenderPx = 28.0F;
   private float descenderPx = -8.0F;
   private float lineHeightPx = 39.0F;
   private boolean hasKerning;
   private boolean initialized;
   private boolean failed;

   public UiSdfFont(UiFontWeight weight) {
      this.weight = weight;
   }

   private boolean ensureInit() {
      if (this.initialized) {
         return !this.failed;
      }
      this.initialized = true;
      try {
         String rawPath = this.weight.resourcePath();
         String path = rawPath.startsWith("/") ? rawPath : "/assets/sexmod/" + rawPath;
         byte[] bytes;
         try (InputStream in = UiSdfFont.class.getResourceAsStream(path)) {
            if (in == null) {
               throw new IllegalStateException("Missing font resource: " + path);
            }
            bytes = in.readAllBytes();
         }
         this.fontBytes = MemoryUtil.memAlloc(bytes.length);
         this.fontBytes.put(bytes).flip();

         try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer libPtr = stack.mallocPointer(1);
            if (FreeType.FT_Init_FreeType(libPtr) != 0) {
               throw new IllegalStateException("FT_Init_FreeType failed");
            }
            this.ftLib = libPtr.get(0);

            PointerBuffer facePtr = stack.mallocPointer(1);
            if (FreeType.FT_New_Memory_Face(this.ftLib, this.fontBytes, 0L, facePtr) != 0) {
               throw new IllegalStateException("FT_New_Memory_Face failed for " + path);
            }
            this.face = FT_Face.create(facePtr.get(0));
            FreeType.FT_Select_Charmap(this.face, FreeType.FT_ENCODING_UNICODE);
            FreeType.FT_Set_Pixel_Sizes(this.face, 0, RASTER_PIXEL_SIZE);
            this.hasKerning = (this.face.face_flags() & FreeType.FT_FACE_FLAG_KERNING) != 0;
            if (this.face.size() != null && this.face.size().metrics() != null) {
               this.ascenderPx = this.face.size().metrics().ascender() / 64.0F;
               this.descenderPx = this.face.size().metrics().descender() / 64.0F;
               this.lineHeightPx = this.face.size().metrics().height() / 64.0F;
            }
         }

         int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

         this.atlasTexId = GL11.glGenTextures();
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.atlasTexId);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
         GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

         ByteBuffer zero = MemoryUtil.memCalloc(ATLAS_SIZE * ATLAS_SIZE * 4);
         try {
            for (int i = 3; i < zero.capacity(); i += 4) zero.put(i, (byte)255);
            GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, ATLAS_SIZE, ATLAS_SIZE, 0,
               GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, zero);
         } finally {
            MemoryUtil.memFree(zero);
         }
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
         GL13.glActiveTexture(prevActive);

         for (int cp = 32; cp <= 126; cp++) this.getOrLoadGlyph(cp);
         for (int cp = 0x0400; cp <= 0x045F; cp++) this.getOrLoadGlyph(cp);
         int[] extras = {'—', '–', '…', '·', '•', '«', '»', '×', '÷', '±', '№', '°', '‹', '›', '♥', '❤', '★', '✦', '→', '←', '↑', '↓', '✓'};
         for (int cp : extras) this.getOrLoadGlyph(cp);
         return true;
      } catch (Throwable t) {
         this.failed = true;
         SexmodMod.LOGGER.error("Failed to initialize Inter SDF font {}: {}", this.weight, t.getMessage(), t);
         return false;
      }
   }

   public float lineHeight(float size) {
      return this.ensureInit() ? (this.lineHeightPx / RASTER_PIXEL_SIZE) * size : size * 1.25F;
   }

   public float ascender(float size) {
      return this.ensureInit() ? (this.ascenderPx / RASTER_PIXEL_SIZE) * size : size * 0.85F;
   }

   public float width(String text, float size) {
      if (text == null || text.isEmpty()) return 0.0F;
      if (!this.ensureInit()) return Minecraft.getInstance().font.width(text) * (size / 9.0F);
      float scale = size / RASTER_PIXEL_SIZE;
      float penX = 0.0F;
      int prevGlyphIdx = 0;
      for (int i = 0; i < text.length(); ) {
         int cp = text.codePointAt(i);
         i += Character.charCount(cp);
         Glyph g = this.getOrLoadGlyph(cp);
         if (g == null) continue;
         if (this.hasKerning && prevGlyphIdx != 0 && g.glyphIndex != 0) {
            penX += this.kerningPx(prevGlyphIdx, g.glyphIndex) * scale;
         }
         penX += g.advanceX * scale;
         prevGlyphIdx = g.glyphIndex;
      }
      return penX;
   }

   public String ellipsis(String text, float size, float maxWidth) {
      if (text == null || text.isEmpty() || this.width(text, size) <= maxWidth) return text == null ? "" : text;
      String ell = "…";
      float ellW = this.width(ell, size);
      if (ellW >= maxWidth) return ell;
      int end = text.length();
      while (end > 0) {
         int cp = text.codePointBefore(end);
         end -= Character.charCount(cp);
         String sub = text.substring(0, end);
         if (this.width(sub, size) + ellW <= maxWidth) return sub + ell;
      }
      return ell;
   }

   public void draw(GuiGraphics ctx, String text, float x, float y, float size, int color, boolean shadow) {
      if (text == null || text.isEmpty() || ((color >>> 24) & 0xFF) == 0) return;
      if (!this.ensureInit()) {
         ctx.pose().pushPose();
         ctx.pose().translate(x, y, 0.0F);
         float s = size / 9.0F;
         ctx.pose().scale(s, s, 1.0F);
         ctx.drawString(Minecraft.getInstance().font, text, 0, 0, color, shadow);
         ctx.pose().popPose();
         return;
      }
      if (shadow) {
         int sa = Math.max(0, Math.min(255, Math.round(((color >>> 24) & 0xFF) * 0.42F)));
         this.drawInternal(ctx, text, x + 0.55F, y + 0.65F, size, (sa << 24) | 0x0B0812);
      }
      this.drawInternal(ctx, text, x, y, size, color);
   }

   private void drawInternal(GuiGraphics ctx, String text, float x, float y, float size, int color) {
      float scale = size / RASTER_PIXEL_SIZE;
      float baselineY = y + this.ascenderPx * scale;
      float penX = x;
      int prevGlyphIdx = 0;

      float[] quads = new float[text.length() * 8];
      int count = 0;
      for (int i = 0; i < text.length(); ) {
         int cp = text.codePointAt(i);
         i += Character.charCount(cp);
         Glyph g = this.getOrLoadGlyph(cp);
         if (g == null) continue;
         if (this.hasKerning && prevGlyphIdx != 0 && g.glyphIndex != 0) {
            penX += this.kerningPx(prevGlyphIdx, g.glyphIndex) * scale;
         }
         if (g.width > 0 && g.height > 0) {
            float gx0 = penX + g.bearingX * scale;
            float gy0 = baselineY - g.bearingY * scale;
            float gx1 = gx0 + g.width * scale;
            float gy1 = gy0 + g.height * scale;
            int o = count * 8;
            quads[o] = gx0; quads[o + 1] = gy0; quads[o + 2] = gx1; quads[o + 3] = gy1;
            quads[o + 4] = g.u0; quads[o + 5] = g.v0; quads[o + 6] = g.u1; quads[o + 7] = g.v1;
            count++;
         }
         penX += g.advanceX * scale;
         prevGlyphIdx = g.glyphIndex;
      }
      if (count > 0) {
         UiGlBackend.drawFontQuads(ctx, this.atlasTexId, quads, count, color);
      }
   }

   private float kerningPx(int left, int right) {
      try (MemoryStack stack = MemoryStack.stackPush()) {
         FT_Vector v = FT_Vector.malloc(stack);
         if (FreeType.FT_Get_Kerning(this.face, left, right, FreeType.FT_KERNING_DEFAULT, v) == 0) {
            return v.x() / 64.0F;
         }
      }
      return 0.0F;
   }

   private Glyph getOrLoadGlyph(int codepoint) {
      if (this.glyphs.containsKey(codepoint)) return this.glyphs.get(codepoint);
      try {
         int glyphIndex = FreeType.FT_Get_Char_Index(this.face, codepoint);
         if (glyphIndex == 0 && codepoint != 32) {
            Glyph fallback = this.glyphs.get('?');
            this.glyphs.put(codepoint, fallback);
            return fallback;
         }
         if (FreeType.FT_Load_Glyph(this.face, glyphIndex, FreeType.FT_LOAD_DEFAULT) != 0) {
            this.glyphs.put(codepoint, null);
            return null;
         }
         FT_GlyphSlot slot = this.face.glyph();
         if (slot == null) return null;
         if (FreeType.FT_Render_Glyph(slot, FreeType.FT_RENDER_MODE_SDF) != 0) {
            FreeType.FT_Render_Glyph(slot, FreeType.FT_RENDER_MODE_NORMAL);
         }
         FT_Bitmap bmp = slot.bitmap();
         int bw = bmp.width();
         int bh = bmp.rows();
         int bearingX = slot.bitmap_left();
         int bearingY = slot.bitmap_top();
         float advanceX = slot.advance().x() / 64.0F;

         if (bw <= 0 || bh <= 0) {
            Glyph space = new Glyph(glyphIndex, 0, 0, 0, 0, advanceX, 0, 0, 0, 0);
            this.glyphs.put(codepoint, space);
            return space;
         }
         if (this.cursorX + bw + GLYPH_PAD > ATLAS_SIZE) {
            this.cursorX = GLYPH_PAD;
            this.cursorY += this.rowHeight + GLYPH_PAD;
            this.rowHeight = 0;
         }
         if (this.cursorY + bh + GLYPH_PAD > ATLAS_SIZE) {
            this.glyphs.put(codepoint, null);
            return null;
         }
         int destX = this.cursorX;
         int destY = this.cursorY;
         this.cursorX += bw + GLYPH_PAD;
         this.rowHeight = Math.max(this.rowHeight, bh);

         int pitch = bmp.pitch();
         int absPitch = Math.abs(pitch);
         ByteBuffer src = bmp.buffer(absPitch * bh);
         if (src != null) {
            ByteBuffer rgba = MemoryUtil.memAlloc(bw * bh * 4);
            try {
               for (int row = 0; row < bh; row++) {
                  int srcRow = pitch >= 0 ? row * absPitch : (bh - 1 - row) * absPitch;
                  for (int col = 0; col < bw; col++) {
                     byte d = src.get(srcRow + col);
                     int dst = (row * bw + col) * 4;
                     rgba.put(dst, d); rgba.put(dst + 1, d); rgba.put(dst + 2, d); rgba.put(dst + 3, (byte)255);
                  }
               }
               rgba.rewind();
               int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
               GL13.glActiveTexture(GL13.GL_TEXTURE0);
               int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
               GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.atlasTexId);
               GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 1);
               GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, destX, destY, bw, bh,
                  GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, rgba);
               GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
               GL13.glActiveTexture(prevActive);
            } finally {
               MemoryUtil.memFree(rgba);
            }
         }
         float inv = 1.0F / ATLAS_SIZE;
         Glyph g = new Glyph(glyphIndex, bw, bh, bearingX, bearingY, advanceX,
            destX * inv, destY * inv, (destX + bw) * inv, (destY + bh) * inv);
         this.glyphs.put(codepoint, g);
         return g;
      } catch (Throwable t) {
         this.glyphs.put(codepoint, null);
         return null;
      }
   }

   @Override
   public void close() {
      if (this.atlasTexId != 0) { GL11.glDeleteTextures(this.atlasTexId); this.atlasTexId = 0; }
      if (this.face != null) { FreeType.FT_Done_Face(this.face); this.face = null; }
      if (this.ftLib != 0L) { FreeType.FT_Done_FreeType(this.ftLib); this.ftLib = 0L; }
      if (this.fontBytes != null) { MemoryUtil.memFree(this.fontBytes); this.fontBytes = null; }
      this.glyphs.clear();
   }

   private record Glyph(
      int glyphIndex, int width, int height, int bearingX, int bearingY, float advanceX,
      float u0, float v0, float u1, float v1
   ) {
   }
}
