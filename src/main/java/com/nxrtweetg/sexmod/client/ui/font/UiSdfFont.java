package com.nxrtweetg.sexmod.client.ui.font;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.nxrtweetg.sexmod.SexmodMod;
import com.nxrtweetg.sexmod.client.ui.render.UiSdfTextElement;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.Optional;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Matrix3x2f;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Bitmap;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FT_GlyphSlot;
import org.lwjgl.util.freetype.FT_Vector;
import org.lwjgl.util.freetype.FreeType;

/**
 * Runtime Signed Distance Field (SDF) font renderer powered by Minecraft's bundled LWJGL FreeType
 * ({@code FT_RENDER_MODE_SDF}). Renders Inter cleanly at any logical size or GUI scale with full
 * Latin, Cyrillic (Russian), punctuation, kerning, and subpixel-smooth anti-aliasing.
 */
@Environment(EnvType.CLIENT)
public final class UiSdfFont implements AutoCloseable {
   private static final int ATLAS_SIZE = 1024;
   private static final int RASTER_PIXEL_SIZE = 38;
   private static final int GLYPH_PAD = 2;

   private final UiFontWeight weight;
   private ByteBuffer fontMemory;
   private FT_Face face;
   private GpuTexture atlasTexture;
   private GpuTextureView atlasView;
   private final Int2ObjectMap<Glyph> glyphs = new Int2ObjectOpenHashMap<>();
   private boolean hasKerning;
   private boolean failed;
   private boolean initialized;
   private boolean warnedFull;

   private int penX = GLYPH_PAD;
   private int penY = GLYPH_PAD;
   private int shelfHeight = 0;

   private float ascenderPx = 30.0F;
   private float descenderPx = -8.0F;
   private float lineHeightPx = 44.0F;

   public UiSdfFont(UiFontWeight weight) {
      this.weight = weight;
   }

   public boolean ensureReady() {
      if (this.initialized) {
         return !this.failed && this.atlasView != null;
      }
      this.initialized = true;
      try {
         Identifier id = Identifier.fromNamespaceAndPath("sexmod", this.weight.resourcePath());
         Optional<Resource> resOpt = Minecraft.getInstance().getResourceManager().getResource(id);
         if (resOpt.isEmpty()) {
            throw new IllegalStateException("Missing font resource: " + id);
         }
         byte[] bytes;
         try (InputStream in = resOpt.get().open()) {
            bytes = in.readAllBytes();
         }
         this.fontMemory = MemoryUtil.memAlloc(bytes.length);
         this.fontMemory.put(bytes).flip();

         synchronized (FreeTypeUtil.LIBRARY_LOCK) {
            long library = FreeTypeUtil.getLibrary();
            try (MemoryStack stack = MemoryStack.stackPush()) {
               PointerBuffer facePtr = stack.mallocPointer(1);
               FreeTypeUtil.assertError(
                  FreeType.FT_New_Memory_Face(library, this.fontMemory, 0L, facePtr),
                  "FT_New_Memory_Face(" + id + ")"
               );
               this.face = FT_Face.create(facePtr.get(0));
            }
            FreeType.FT_Select_Charmap(this.face, FreeType.FT_ENCODING_UNICODE);
            FreeTypeUtil.assertError(
               FreeType.FT_Set_Pixel_Sizes(this.face, 0, RASTER_PIXEL_SIZE),
               "FT_Set_Pixel_Sizes"
            );
            this.hasKerning = (this.face.face_flags() & FreeType.FT_FACE_FLAG_KERNING) != 0;
            if (this.face.size() != null && this.face.size().metrics() != null) {
               this.ascenderPx = this.face.size().metrics().ascender() / 64.0F;
               this.descenderPx = this.face.size().metrics().descender() / 64.0F;
               this.lineHeightPx = this.face.size().metrics().height() / 64.0F;
            }
         }

         this.atlasTexture = RenderSystem.getDevice().createTexture(
            () -> "sexmod_ui_font_" + this.weight.name().toLowerCase(),
            GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
            TextureFormat.RGBA8,
            ATLAS_SIZE,
            ATLAS_SIZE,
            1,
            1
         );
         this.atlasView = RenderSystem.getDevice().createTextureView(this.atlasTexture);

         // Clear atlas to 0 (far outside SDF contour)
         ByteBuffer zero = MemoryUtil.memCalloc(ATLAS_SIZE * ATLAS_SIZE * 4);
         try {
            // Set alpha channel to 255 for clean RGBA texture sampling
            for (int i = 3; i < zero.capacity(); i += 4) {
               zero.put(i, (byte)255);
            }
            RenderSystem.getDevice().createCommandEncoder()
               .writeToTexture(this.atlasTexture, zero, NativeImage.Format.RGBA, 0, 0, 0, 0, ATLAS_SIZE, ATLAS_SIZE);
         } finally {
            MemoryUtil.memFree(zero);
         }

         // Pre-warm ASCII + Russian Cyrillic + common UI symbols
         for (int cp = 32; cp <= 126; cp++) {
            this.getOrLoadGlyph(cp);
         }
         for (int cp = 0x0400; cp <= 0x045F; cp++) {
            this.getOrLoadGlyph(cp);
         }
         int[] extras = {'—', '–', '…', '·', '•', '«', '»', '×', '÷', '±', '№', '°', '‹', '›', '♥', '❤', '★', '✦', '→', '←', '↑', '↓', '✓'};
         for (int cp : extras) {
            this.getOrLoadGlyph(cp);
         }
         return true;
      } catch (Throwable t) {
         this.failed = true;
         SexmodMod.LOGGER.error("Failed to initialize Inter SDF font {}: {}", this.weight, t.getMessage(), t);
         return false;
      }
   }

   public float lineHeight(float size) {
      return this.ensureReady() ? this.lineHeightPx * (size / RASTER_PIXEL_SIZE) : size * 1.15F;
   }

   public float ascender(float size) {
      return this.ensureReady() ? this.ascenderPx * (size / RASTER_PIXEL_SIZE) : size * 0.8F;
   }

   public float width(String text, float size) {
      if (text == null || text.isEmpty()) {
         return 0.0F;
      }
      if (!this.ensureReady()) {
         return Minecraft.getInstance().font.width(text) * (size / 9.0F);
      }
      float scale = size / RASTER_PIXEL_SIZE;
      float cursor = 0.0F;
      int prevIndex = 0;
      int len = text.length();
      for (int i = 0; i < len; ) {
         int cp = text.codePointAt(i);
         i += Character.charCount(cp);
         Glyph g = this.getOrLoadGlyph(cp);
         if (g == null) {
            continue;
         }
         if (this.hasKerning && prevIndex != 0 && g.glyphIndex != 0) {
            cursor += this.getKerningPx(prevIndex, g.glyphIndex) * scale;
         }
         cursor += g.advanceX * scale;
         prevIndex = g.glyphIndex;
      }
      return cursor;
   }

   /** Clips text to maxWidth with an ellipsis so long labels never overflow cards. */
   public String ellipsis(String text, float size, float maxWidth) {
      if (text == null || text.isEmpty() || this.width(text, size) <= maxWidth) {
         return text == null ? "" : text;
      }
      String dots = "…";
      float dotsW = this.width(dots, size);
      if (dotsW >= maxWidth) {
         return dots;
      }
      StringBuilder sb = new StringBuilder();
      int len = text.length();
      for (int i = 0; i < len; ) {
         int cp = text.codePointAt(i);
         i += Character.charCount(cp);
         sb.appendCodePoint(cp);
         if (this.width(sb.toString(), size) + dotsW > maxWidth) {
            sb.setLength(Math.max(0, sb.length() - Character.charCount(cp)));
            break;
         }
      }
      return sb.append(dots).toString();
   }

   /** Draws crisp SDF text with its top edge at {@code y}. */
   public void draw(GuiGraphicsExtractor context, String text, float x, float y, float size, int color, boolean shadow) {
      if (text == null || text.isEmpty() || ((color >>> 24) & 0xFF) == 0) {
         return;
      }
      if (!this.ensureReady()) {
         float fallbackScale = size / 9.0F;
         context.pose().pushMatrix();
         context.pose().translate(x, y);
         context.pose().scale(fallbackScale, fallbackScale);
         context.text(Minecraft.getInstance().font, text, 0, 0, color, shadow);
         context.pose().popMatrix();
         return;
      }

      if (shadow) {
         int alpha = (color >>> 24) & 0xFF;
         int shadowColor = (Math.round(alpha * 0.55F) << 24) | 0x090512;
         float offset = Math.max(0.55F, size * 0.065F);
         this.drawInternal(context, text, x + offset, y + offset, size, shadowColor);
      }
      this.drawInternal(context, text, x, y, size, color);
   }

   private void drawInternal(GuiGraphicsExtractor context, String text, float x, float y, float size, int color) {
      float scale = size / RASTER_PIXEL_SIZE;
      float baseline = y + this.ascenderPx * scale;
      float cursor = x;
      int prevIndex = 0;

      int len = text.length();
      float[] quads = new float[len * UiSdfTextElement.FLOATS_PER_GLYPH];
      int count = 0;

      for (int i = 0; i < len; ) {
         int cp = text.codePointAt(i);
         i += Character.charCount(cp);
         Glyph g = this.getOrLoadGlyph(cp);
         if (g == null) {
            continue;
         }
         if (this.hasKerning && prevIndex != 0 && g.glyphIndex != 0) {
            cursor += this.getKerningPx(prevIndex, g.glyphIndex) * scale;
         }
         if (g.width > 0 && g.height > 0) {
            float x0 = cursor + g.bearingX * scale;
            float y0 = baseline - g.bearingY * scale;
            float x1 = x0 + g.width * scale;
            float y1 = y0 + g.height * scale;
            int o = count * UiSdfTextElement.FLOATS_PER_GLYPH;
            quads[o] = x0;
            quads[o + 1] = y0;
            quads[o + 2] = x1;
            quads[o + 3] = y1;
            quads[o + 4] = g.u0;
            quads[o + 5] = g.v0;
            quads[o + 6] = g.u1;
            quads[o + 7] = g.v1;
            count++;
         }
         cursor += g.advanceX * scale;
         prevIndex = g.glyphIndex;
      }

      if (count == 0) {
         return;
      }

      GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
      TextureSetup setup = TextureSetup.singleTexture(this.atlasView, linear);
      Matrix3x2f poseCopy = new Matrix3x2f(context.pose());
      context.guiRenderState.addGuiElement(UiSdfTextElement.create(
         setup, poseCopy, quads, count, color, context.scissorStack.peek()
      ));
   }

   private float getKerningPx(int prevGlyph, int curGlyph) {
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         if (this.face == null) {
            return 0.0F;
         }
         try (MemoryStack stack = MemoryStack.stackPush()) {
            FT_Vector vec = FT_Vector.malloc(stack);
            int err = FreeType.FT_Get_Kerning(this.face, prevGlyph, curGlyph, FreeType.FT_KERNING_DEFAULT, vec);
            return err == 0 ? vec.x() / 64.0F : 0.0F;
         }
      }
   }

   private Glyph getOrLoadGlyph(int codepoint) {
      Glyph cached = this.glyphs.get(codepoint);
      if (cached != null) {
         return cached;
      }
      if (this.face == null || this.atlasTexture == null) {
         return null;
      }

      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         int glyphIndex = FreeType.FT_Get_Char_Index(this.face, codepoint);
         if (glyphIndex == 0 && codepoint != ' ') {
            // Try fallback missing glyph metric? Skip cleanly so unknown codepoints don't spam boxes
            Glyph empty = new Glyph(0, 0, 0, 0, 0, RASTER_PIXEL_SIZE * 0.35F, 0, 0, 0, 0);
            this.glyphs.put(codepoint, empty);
            return empty;
         }

         int err = FreeType.FT_Load_Glyph(this.face, glyphIndex, FreeType.FT_LOAD_DEFAULT);
         if (err != 0) {
            return null;
         }
         FT_GlyphSlot slot = this.face.glyph();
         if (slot == null) {
            return null;
         }

         // Render as signed distance field (FT_RENDER_MODE_SDF)
         err = FreeType.FT_Render_Glyph(slot, FreeType.FT_RENDER_MODE_SDF);
         if (err != 0) {
            return null;
         }

         float advanceX = slot.advance().x() / 64.0F;
         FT_Bitmap bmp = slot.bitmap();
         int bw = bmp.width();
         int bh = bmp.rows();
         int bearingX = slot.bitmap_left();
         int bearingY = slot.bitmap_top();

         if (bw <= 0 || bh <= 0) {
            Glyph space = new Glyph(glyphIndex, 0, 0, bearingX, bearingY, advanceX, 0, 0, 0, 0);
            this.glyphs.put(codepoint, space);
            return space;
         }

         if (this.penX + bw + GLYPH_PAD > ATLAS_SIZE) {
            this.penX = GLYPH_PAD;
            this.penY += this.shelfHeight + GLYPH_PAD;
            this.shelfHeight = 0;
         }
         if (this.penY + bh + GLYPH_PAD > ATLAS_SIZE) {
            if (!this.warnedFull) {
               this.warnedFull = true;
               SexmodMod.LOGGER.warn("SDF font atlas full for {}, skipping new glyph U+{}", this.weight, Integer.toHexString(codepoint));
            }
            return null;
         }

         int destX = this.penX;
         int destY = this.penY;
         this.penX += bw + GLYPH_PAD;
         this.shelfHeight = Math.max(this.shelfHeight, bh);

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
                     rgba.put(dst, d);
                     rgba.put(dst + 1, d);
                     rgba.put(dst + 2, d);
                     rgba.put(dst + 3, (byte)255);
                  }
               }
               CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
               encoder.writeToTexture(this.atlasTexture, rgba, NativeImage.Format.RGBA, 0, 0, destX, destY, bw, bh);
            } finally {
               MemoryUtil.memFree(rgba);
            }
         }

         float inv = 1.0F / ATLAS_SIZE;
         Glyph glyph = new Glyph(
            glyphIndex, bw, bh, bearingX, bearingY, advanceX,
            destX * inv, destY * inv, (destX + bw) * inv, (destY + bh) * inv
         );
         this.glyphs.put(codepoint, glyph);
         return glyph;
      }
   }

   @Override
   public void close() {
      synchronized (FreeTypeUtil.LIBRARY_LOCK) {
         if (this.face != null) {
            FreeType.FT_Done_Face(this.face);
            this.face = null;
         }
      }
      if (this.fontMemory != null) {
         MemoryUtil.memFree(this.fontMemory);
         this.fontMemory = null;
      }
      if (this.atlasView != null) {
         this.atlasView.close();
         this.atlasView = null;
      }
      if (this.atlasTexture != null) {
         this.atlasTexture.close();
         this.atlasTexture = null;
      }
      this.glyphs.clear();
   }

   private record Glyph(
      int glyphIndex,
      int width,
      int height,
      int bearingX,
      int bearingY,
      float advanceX,
      float u0,
      float v0,
      float u1,
      float v1
   ) {
   }
}
