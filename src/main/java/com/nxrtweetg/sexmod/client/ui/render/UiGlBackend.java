package com.nxrtweetg.sexmod.client.ui.render;

import com.nxrtweetg.sexmod.SexmodMod;
import java.nio.FloatBuffer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

/**
 * Self-contained OpenGL 3.3 Core renderer for Temptation Companions' 2D SDF glass UI.
 * Shares exact visual output (Dual-Kawase blur, SDF rounded boxes, glows, Inter SDF text,
 * circular 3D portraits) with Minecraft 1.21.7–26.4.1 without depending on Mojang's GuiRenderer.
 */
@OnlyIn(Dist.CLIENT)
public final class UiGlBackend {
   private static boolean initialized;
   private static boolean failed;

   static int sdfSolidProg;
   static int sdfGlassProg;
   static int texSdfProg;
   static int texSdfPremulProg;
   static int sdfFontProg;
   static int kawaseProg;

   static int vao;
   static int vbo;
   static int emptyVao;

   private static final Matrix4f PROJ = new Matrix4f();

   private UiGlBackend() {
   }

   public static boolean ensureInit() {
      if (initialized) {
         return !failed;
      }
      initialized = true;
      try {
         sdfSolidProg = link(SDF_VSH, sdfFsh(false));
         sdfGlassProg = link(SDF_VSH, sdfFsh(true));
         texSdfProg = link(TEX_SDF_VSH, texSdfFsh(false));
         texSdfPremulProg = link(TEX_SDF_VSH, texSdfFsh(true));
         sdfFontProg = link(FONT_VSH, FONT_FSH);
         kawaseProg = link(KAWASE_VSH, KAWASE_FSH);

         vao = GL30.glGenVertexArrays();
         vbo = GL15.glGenBuffers();
         emptyVao = GL30.glGenVertexArrays();
         return true;
      } catch (Throwable t) {
         failed = true;
         SexmodMod.LOGGER.error("Failed to initialize OpenGL 3.3 UiGlBackend: {}", t.getMessage(), t);
         return false;
      }
   }

   public static void dispose() {
      if (sdfSolidProg != 0) { GL20.glDeleteProgram(sdfSolidProg); sdfSolidProg = 0; }
      if (sdfGlassProg != 0) { GL20.glDeleteProgram(sdfGlassProg); sdfGlassProg = 0; }
      if (texSdfProg != 0) { GL20.glDeleteProgram(texSdfProg); texSdfProg = 0; }
      if (texSdfPremulProg != 0) { GL20.glDeleteProgram(texSdfPremulProg); texSdfPremulProg = 0; }
      if (sdfFontProg != 0) { GL20.glDeleteProgram(sdfFontProg); sdfFontProg = 0; }
      if (kawaseProg != 0) { GL20.glDeleteProgram(kawaseProg); kawaseProg = 0; }
      if (vbo != 0) { GL15.glDeleteBuffers(vbo); vbo = 0; }
      if (vao != 0) { GL30.glDeleteVertexArrays(vao); vao = 0; }
      if (emptyVao != 0) { GL30.glDeleteVertexArrays(emptyVao); emptyVao = 0; }
      initialized = false;
      failed = false;
   }

   public static void drawSdfQuad(
      GuiGraphics ctx,
      float x, float y, float w, float h, float pad,
      float radius, float borderWidth, float softness,
      int mode, float extra,
      int tl, int tr, int br, int bl,
      int backdropTexId
   ) {
      if (!ensureInit() || w <= 0.0F || h <= 0.0F) {
         return;
      }
      ctx.flush();

      float hw = w * 0.5F;
      float hh = h * 0.5F;
      float x0 = x - pad, y0 = y - pad, x1 = x + w + pad, y1 = y + h + pad;
      float lx0 = -hw - pad, ly0 = -hh - pad, lx1 = hw + pad, ly1 = hh + pad;

      // 4 vertices * 14 floats: pos(2) color(4) localPos(2) halfSize(2) params(2) mode(2) + extra(1) = 15 floats
      int prog = (mode == 3 && backdropTexId > 0) ? sdfGlassProg : sdfSolidProg;
      StateGuard guard = StateGuard.save();
      try (MemoryStack stack = MemoryStack.stackPush()) {
         FloatBuffer buf = stack.mallocFloat(4 * 15);
         putSdfVtx(buf, x0, y0, tl, lx0, ly0, hw, hh, radius, borderWidth, softness, mode, extra);
         putSdfVtx(buf, x0, y1, bl, lx0, ly1, hw, hh, radius, borderWidth, softness, mode, extra);
         putSdfVtx(buf, x1, y1, br, lx1, ly1, hw, hh, radius, borderWidth, softness, mode, extra);
         putSdfVtx(buf, x1, y0, tr, lx1, ly0, hw, hh, radius, borderWidth, softness, mode, extra);
         buf.flip();

         setupGuiBlend(false);
         GL20.glUseProgram(prog);
         setGuiMatrixUniforms(prog, ctx);
         if (prog == sdfGlassProg) {
            Minecraft mc = Minecraft.getInstance();
            GL20.glUniform2f(GL20.glGetUniformLocation(prog, "uScreenSize"),
               mc.getWindow().getWidth(), mc.getWindow().getHeight());
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, backdropTexId);
            GL20.glUniform1i(GL20.glGetUniformLocation(prog, "Sampler0"), 0);
         }

         GL30.glBindVertexArray(vao);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
         GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STREAM_DRAW);
         int stride = 15 * 4;
         attrib(0, 2, stride, 0);
         attrib(1, 4, stride, 2 * 4);
         attrib(2, 2, stride, 6 * 4);
         attrib(3, 2, stride, 8 * 4);
         attrib(4, 2, stride, 10 * 4);
         attrib(5, 2, stride, 12 * 4);
         attrib(6, 1, stride, 14 * 4);

         GL11.glDrawArrays(GL11.GL_TRIANGLE_FAN, 0, 4);
      } finally {
         guard.restore();
      }
   }

   public static void drawTexSdfQuad(
      GuiGraphics ctx,
      int texId,
      boolean premultiplied,
      float x, float y, float w, float h,
      float u0, float v0, float u1, float v1,
      float radius, float vignette,
      int tint
   ) {
      drawTexSdfQuadInternal(ctx, texId, premultiplied, false, x, y, w, h, u0, v0, u1, v1, radius, vignette, tint);
   }

   public static void drawTexSdfQuadScreen(
      GuiGraphics ctx,
      int texId,
      boolean premultiplied,
      float x, float y, float w, float h,
      float u0, float v0, float u1, float v1,
      float radius, float vignette,
      int tint
   ) {
      drawTexSdfQuadInternal(ctx, texId, premultiplied, true, x, y, w, h, u0, v0, u1, v1, radius, vignette, tint);
   }

   private static void drawTexSdfQuadInternal(
      GuiGraphics ctx,
      int texId,
      boolean premultiplied,
      boolean identityPose,
      float x, float y, float w, float h,
      float u0, float v0, float u1, float v1,
      float radius, float vignette,
      int tint
   ) {
      if (!ensureInit() || texId <= 0 || w <= 0.0F || h <= 0.0F) {
         return;
      }
      ctx.flush();

      float hw = w * 0.5F, hh = h * 0.5F;
      float x1 = x + w, y1 = y + h;
      int prog = premultiplied ? texSdfPremulProg : texSdfProg;

      StateGuard guard = StateGuard.save();
      try (MemoryStack stack = MemoryStack.stackPush()) {
         // 4 vertices * 14 floats: pos(2) color(4) uv(2) localPos(2) halfSize(2) params(2)
         FloatBuffer buf = stack.mallocFloat(4 * 14);
         putTexVtx(buf, x,  y,  tint, u0, v0, -hw, -hh, hw, hh, radius, vignette);
         putTexVtx(buf, x,  y1, tint, u0, v1, -hw,  hh, hw, hh, radius, vignette);
         putTexVtx(buf, x1, y1, tint, u1, v1,  hw,  hh, hw, hh, radius, vignette);
         putTexVtx(buf, x1, y,  tint, u1, v0,  hw, -hh, hw, hh, radius, vignette);
         buf.flip();

         setupGuiBlend(premultiplied);
         GL20.glUseProgram(prog);
         setGuiMatrixUniforms(prog, ctx, identityPose);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, texId);
         GL20.glUniform1i(GL20.glGetUniformLocation(prog, "Sampler0"), 0);

         GL30.glBindVertexArray(vao);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
         GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STREAM_DRAW);
         int stride = 14 * 4;
         attrib(0, 2, stride, 0);
         attrib(1, 4, stride, 2 * 4);
         attrib(2, 2, stride, 6 * 4);
         attrib(3, 2, stride, 8 * 4);
         attrib(4, 2, stride, 10 * 4);
         attrib(5, 2, stride, 12 * 4);

         GL11.glDrawArrays(GL11.GL_TRIANGLE_FAN, 0, 4);
      } finally {
         guard.restore();
      }
   }

   public static void drawFontQuads(
      GuiGraphics ctx,
      int atlasTexId,
      float[] quads,
      int glyphCount,
      int color
   ) {
      if (!ensureInit() || atlasTexId <= 0 || glyphCount <= 0) {
         return;
      }
      ctx.flush();

      float a = ((color >>> 24) & 0xFF) / 255.0F;
      float r = ((color >>> 16) & 0xFF) / 255.0F;
      float g = ((color >>> 8) & 0xFF) / 255.0F;
      float b = (color & 0xFF) / 255.0F;

      StateGuard guard = StateGuard.save();
      java.nio.ByteBuffer raw = org.lwjgl.system.MemoryUtil.memAlloc(glyphCount * 6 * 8 * 4);
      try {
         FloatBuffer buf = raw.asFloatBuffer();
         for (int i = 0; i < glyphCount; i++) {
            int o = i * 8;
            float x0 = quads[o], y0 = quads[o + 1], x1 = quads[o + 2], y1 = quads[o + 3];
            float u0 = quads[o + 4], v0 = quads[o + 5], u1 = quads[o + 6], v1 = quads[o + 7];
            putFontVtx(buf, x0, y0, u0, v0, r, g, b, a);
            putFontVtx(buf, x0, y1, u0, v1, r, g, b, a);
            putFontVtx(buf, x1, y1, u1, v1, r, g, b, a);
            putFontVtx(buf, x0, y0, u0, v0, r, g, b, a);
            putFontVtx(buf, x1, y1, u1, v1, r, g, b, a);
            putFontVtx(buf, x1, y0, u1, v0, r, g, b, a);
         }
         buf.flip();

         setupGuiBlend(false);
         GL20.glUseProgram(sdfFontProg);
         setGuiMatrixUniforms(sdfFontProg, ctx);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, atlasTexId);
         GL20.glUniform1i(GL20.glGetUniformLocation(sdfFontProg, "Sampler0"), 0);

         GL30.glBindVertexArray(vao);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
         GL15.glBufferData(GL15.GL_ARRAY_BUFFER, raw.limit(glyphCount * 6 * 8 * 4), GL15.GL_STREAM_DRAW);
         int stride = 8 * 4;
         attrib(0, 2, stride, 0);
         attrib(1, 2, stride, 2 * 4);
         attrib(2, 4, stride, 4 * 4);

         GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, glyphCount * 6);
      } finally {
         org.lwjgl.system.MemoryUtil.memFree(raw);
         guard.restore();
      }
   }

   private static void setupGuiBlend(boolean premultiplied) {
      GL11.glDisable(GL11.GL_DEPTH_TEST);
      GL11.glDepthMask(false);
      GL11.glDisable(GL11.GL_CULL_FACE);
      GL11.glEnable(GL11.GL_BLEND);
      if (premultiplied) {
         GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
      } else {
         GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
      }
   }

   private static void setGuiMatrixUniforms(int prog, GuiGraphics ctx) {
      setGuiMatrixUniforms(prog, ctx, false);
   }

   private static void setGuiMatrixUniforms(int prog, GuiGraphics ctx, boolean identityPose) {
      Minecraft mc = Minecraft.getInstance();
      float guiW = (float)mc.getWindow().getGuiScaledWidth();
      float guiH = (float)mc.getWindow().getGuiScaledHeight();
      PROJ.setOrtho(0.0F, guiW, guiH, 0.0F, -1000.0F, 1000.0F);
      try (MemoryStack stack = MemoryStack.stackPush()) {
         FloatBuffer mat = stack.mallocFloat(16);
         PROJ.get(mat);
         GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(prog, "uProj"), false, mat);
         if (identityPose) {
            new Matrix4f().get(mat);
         } else {
            ctx.pose().last().pose().get(mat);
         }
         GL20.glUniformMatrix4fv(GL20.glGetUniformLocation(prog, "uModel"), false, mat);
      }
   }

   private static void attrib(int index, int size, int stride, long offset) {
      GL20.glEnableVertexAttribArray(index);
      GL20.glVertexAttribPointer(index, size, GL11.GL_FLOAT, false, stride, offset);
   }

   private static void putSdfVtx(
      FloatBuffer b, float px, float py, int col,
      float lx, float ly, float hw, float hh,
      float radius, float border, float softness, int mode, float extra
   ) {
      b.put(px).put(py)
         .put(((col >>> 16) & 0xFF) / 255.0F)
         .put(((col >>> 8) & 0xFF) / 255.0F)
         .put((col & 0xFF) / 255.0F)
         .put(((col >>> 24) & 0xFF) / 255.0F)
         .put(lx).put(ly)
         .put(hw).put(hh)
         .put(radius).put(border)
         .put(softness).put((float)mode)
         .put(extra);
   }

   private static void putTexVtx(
      FloatBuffer b, float px, float py, int col,
      float u, float v, float lx, float ly, float hw, float hh, float r, float vig
   ) {
      b.put(px).put(py)
         .put(((col >>> 16) & 0xFF) / 255.0F)
         .put(((col >>> 8) & 0xFF) / 255.0F)
         .put((col & 0xFF) / 255.0F)
         .put(((col >>> 24) & 0xFF) / 255.0F)
         .put(u).put(v)
         .put(lx).put(ly)
         .put(hw).put(hh)
         .put(r).put(vig);
   }

   private static void putFontVtx(FloatBuffer b, float px, float py, float u, float v, float r, float g, float bl, float a) {
      b.put(px).put(py).put(u).put(v).put(r).put(g).put(bl).put(a);
   }

   private static int link(String vshSrc, String fshSrc) {
      int vs = compile(GL20.GL_VERTEX_SHADER, vshSrc);
      int fs = compile(GL20.GL_FRAGMENT_SHADER, fshSrc);
      int prog = GL20.glCreateProgram();
      GL20.glAttachShader(prog, vs);
      GL20.glAttachShader(prog, fs);
      GL20.glLinkProgram(prog);
      GL20.glDeleteShader(vs);
      GL20.glDeleteShader(fs);
      if (GL20.glGetProgrami(prog, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
         String log = GL20.glGetProgramInfoLog(prog);
         GL20.glDeleteProgram(prog);
         throw new IllegalStateException("Shader link failed: " + log);
      }
      return prog;
   }

   private static int compile(int type, String src) {
      int sh = GL20.glCreateShader(type);
      GL20.glShaderSource(sh, src);
      GL20.glCompileShader(sh);
      if (GL20.glGetShaderi(sh, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
         String log = GL20.glGetShaderInfoLog(sh);
         GL20.glDeleteShader(sh);
         throw new IllegalStateException("Shader compile failed: " + log);
      }
      return sh;
   }

   public static final class StateGuard {
      final int prevProg, prevVao, prevVbo, prevActiveTex, prevTex0;
      final boolean prevBlend, prevDepth, prevDepthMask, prevCull;
      final int prevSrcRgb, prevDstRgb, prevSrcA, prevDstA;

      private StateGuard() {
         this.prevProg = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
         this.prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
         this.prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
         this.prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         this.prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
         this.prevBlend = GL11.glIsEnabled(GL11.GL_BLEND);
         this.prevDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
         this.prevDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
         this.prevCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
         this.prevSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
         this.prevDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
         this.prevSrcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
         this.prevDstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
      }

      public static StateGuard save() {
         return new StateGuard();
      }

      public void restore() {
         GL20.glUseProgram(this.prevProg);
         GL30.glBindVertexArray(this.prevVao);
         GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.prevVbo);
         GL13.glActiveTexture(GL13.GL_TEXTURE0);
         GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.prevTex0);
         GL13.glActiveTexture(this.prevActiveTex);
         GL14.glBlendFuncSeparate(this.prevSrcRgb, this.prevDstRgb, this.prevSrcA, this.prevDstA);
         if (this.prevBlend) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
         if (this.prevDepth) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
         GL11.glDepthMask(this.prevDepthMask);
         if (this.prevCull) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
      }
   }

   private static final String SDF_VSH = """
      #version 330
      uniform mat4 uProj;
      uniform mat4 uModel;
      layout(location = 0) in vec2 aPos;
      layout(location = 1) in vec4 aColor;
      layout(location = 2) in vec2 aLocalPos;
      layout(location = 3) in vec2 aHalfSize;
      layout(location = 4) in vec2 aParams;
      layout(location = 5) in vec2 aMode;
      layout(location = 6) in float aExtra;
      out vec4 vColor;
      out vec2 vLocalPos;
      out vec2 vHalfSize;
      out vec2 vParams;
      out vec2 vMode;
      out float vExtra;
      void main() {
          gl_Position = uProj * uModel * vec4(aPos, 0.0, 1.0);
          vColor = aColor;
          vLocalPos = aLocalPos;
          vHalfSize = aHalfSize;
          vParams = aParams;
          vMode = aMode;
          vExtra = aExtra;
      }
      """;

   private static String sdfFsh(boolean useBackdrop) {
      String def = useBackdrop ? "#define USE_BACKDROP\n" : "";
      return "#version 330\n" + def + """
         #ifdef USE_BACKDROP
         uniform sampler2D Sampler0;
         uniform vec2 uScreenSize;
         #endif
         in vec4 vColor;
         in vec2 vLocalPos;
         in vec2 vHalfSize;
         in vec2 vParams;
         in vec2 vMode;
         in float vExtra;
         out vec4 fragColor;
         float sdRoundedBox(vec2 p, vec2 b, float r) {
             float cr = min(r, min(b.x, b.y));
             vec2 q = abs(p) - b + cr;
             return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
         }
         float sdTriangleIsosceles(vec2 p, vec2 q) {
             p.x = abs(p.x);
             vec2 a = p - q * clamp(dot(p, q) / dot(q, q), 0.0, 1.0);
             vec2 b = p - q * vec2(clamp(p.x / q.x, 0.0, 1.0), 1.0);
             float s = -sign(q.y);
             vec2 d = min(vec2(dot(a, a), s * (p.x * q.y - p.y * q.x)),
                          vec2(dot(b, b), s * (p.y - q.y)));
             return -sqrt(d.x) * sign(d.y);
         }
         float sdSparkle4(vec2 p, float r) {
             p = abs(p);
             float d = pow(p.x, 0.55) + pow(p.y, 0.55) - pow(max(r, 0.001), 0.55);
             return d * r * 1.4;
         }
         void main() {
             float mode = floor(vMode.y + 0.5);
             float radius = vParams.x;
             float border = vParams.y;
             float softness = max(vMode.x, 0.01);
             if (mode < 0.5) {
                 float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
                 float aa = max(fwidth(d), 0.65);
                 float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
                 vec4 col = vec4(vColor.rgb, vColor.a * alpha);
                 if (col.a < 0.003) discard;
                 fragColor = col; return;
             }
             if (mode < 1.5) {
                 float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
                 float halfW = max(border * 0.5, 0.25);
                 float ring = abs(d + halfW) - halfW;
                 float aa = max(fwidth(d), 0.6);
                 float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, ring);
                 vec4 col = vec4(vColor.rgb, vColor.a * alpha);
                 if (col.a < 0.003) discard;
                 fragColor = col; return;
             }
             if (mode < 2.5) {
                 float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
                 float power = vExtra > 0.1 ? vExtra : 2.1;
                 float t = clamp(1.0 - max(d, 0.0) / softness, 0.0, 1.0);
                 float glowAlpha = pow(t, power);
                 vec4 col = vec4(vColor.rgb, vColor.a * glowAlpha);
                 if (col.a < 0.002) discard;
                 fragColor = col; return;
             }
             if (mode < 3.5) {
                 float d = sdRoundedBox(vLocalPos, vHalfSize, radius);
                 float aa = max(fwidth(d), 0.65);
                 float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
                 if (alpha < 0.003) discard;
                 vec3 baseRgb = vColor.rgb;
                 float tintAlpha = vColor.a;
                 #ifdef USE_BACKDROP
                 vec2 screenUv = gl_FragCoord.xy / max(uScreenSize, vec2(1.0));
                 vec3 blurred = texture(Sampler0, clamp(screenUv, 0.002, 0.998)).rgb;
                 float luma = dot(blurred, vec3(0.299, 0.587, 0.114));
                 blurred = mix(vec3(luma), blurred, 1.12);
                 vec3 glassRgb = mix(blurred, baseRgb, clamp(tintAlpha, 0.0, 1.0));
                 float topGrad = clamp(1.0 - (vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
                 float sheen = pow(topGrad, 3.0) * max(vExtra, 0.0);
                 glassRgb += vec3(0.95, 0.90, 1.0) * sheen;
                 fragColor = vec4(glassRgb, alpha);
                 #else
                 float topGrad = clamp(1.0 - (vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
                 float sheen = pow(topGrad, 3.0) * max(vExtra, 0.0);
                 fragColor = vec4(baseRgb + vec3(0.95, 0.90, 1.0) * sheen, min(tintAlpha + 0.18, 0.92) * alpha);
                 #endif
                 return;
             }
             if (mode < 4.5) {
                 vec2 p = vLocalPos;
                 vec2 q = vHalfSize;
                 if (vExtra > 2.5) { p = vec2(-vLocalPos.y, -vLocalPos.x); q = vec2(vHalfSize.y, vHalfSize.x); }
                 else if (vExtra > 1.5) { p = vec2(vLocalPos.y, vLocalPos.x); q = vec2(vHalfSize.y, vHalfSize.x); }
                 else if (vExtra > 0.5) { p.y = -p.y; }
                 p.y += q.y;
                 float d = sdTriangleIsosceles(p, vec2(q.x, q.y * 2.0)) - radius;
                 float aa = max(fwidth(d), 0.6);
                 float alpha = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
                 vec4 col = vec4(vColor.rgb, vColor.a * alpha);
                 if (col.a < 0.003) discard;
                 fragColor = col; return;
             }
             if (mode < 5.5) {
                 float r = min(vHalfSize.x, vHalfSize.y);
                 float d = sdSparkle4(vLocalPos, r);
                 float aa = max(fwidth(d), 0.35);
                 float core = 1.0 - smoothstep(-aa, aa, d);
                 float halo = clamp(1.0 - length(vLocalPos) / max(r * 1.15, 0.001), 0.0, 1.0);
                 float alpha = clamp(core + halo * halo * 0.35, 0.0, 1.0);
                 vec4 col = vec4(vColor.rgb, vColor.a * alpha);
                 if (col.a < 0.003) discard;
                 fragColor = col; return;
             }
             fragColor = vColor;
         }
         """;
   }

   private static final String TEX_SDF_VSH = """
      #version 330
      uniform mat4 uProj;
      uniform mat4 uModel;
      layout(location = 0) in vec2 aPos;
      layout(location = 1) in vec4 aColor;
      layout(location = 2) in vec2 aUv;
      layout(location = 3) in vec2 aLocalPos;
      layout(location = 4) in vec2 aHalfSize;
      layout(location = 5) in vec2 aParams;
      out vec4 vColor;
      out vec2 vTexCoord;
      out vec2 vLocalPos;
      out vec2 vHalfSize;
      out vec2 vParams;
      void main() {
          gl_Position = uProj * uModel * vec4(aPos, 0.0, 1.0);
          vColor = aColor;
          vTexCoord = aUv;
          vLocalPos = aLocalPos;
          vHalfSize = aHalfSize;
          vParams = aParams;
      }
      """;

   private static String texSdfFsh(boolean premul) {
      String def = premul ? "#define PREMULTIPLIED_ALPHA\n" : "";
      return "#version 330\n" + def + """
         uniform sampler2D Sampler0;
         in vec4 vColor;
         in vec2 vTexCoord;
         in vec2 vLocalPos;
         in vec2 vHalfSize;
         in vec2 vParams;
         out vec4 fragColor;
         float sdRoundedBox(vec2 p, vec2 b, float r) {
             float cr = min(r, min(b.x, b.y));
             vec2 q = abs(p) - b + cr;
             return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - cr;
         }
         void main() {
             float d = sdRoundedBox(vLocalPos, vHalfSize, vParams.x);
             float aa = max(fwidth(d), 0.65);
             float mask = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
             if (mask < 0.003) discard;
             vec4 col = texture(Sampler0, vTexCoord) * vColor;
             float vFrac = clamp((vLocalPos.y + vHalfSize.y) / max(vHalfSize.y * 2.0, 1.0), 0.0, 1.0);
             float vig = smoothstep(0.35, 1.0, vFrac) * vParams.y;
             #ifdef PREMULTIPLIED_ALPHA
             col.rgb *= (1.0 - vig);
             col *= mask;
             if (col.a < 0.003) discard;
             fragColor = col;
             #else
             col.rgb = mix(col.rgb, vec3(0.06, 0.04, 0.10), vig);
             col.a *= mask;
             if (col.a < 0.003) discard;
             fragColor = col;
             #endif
         }
         """;
   }

   private static final String FONT_VSH = """
      #version 330
      uniform mat4 uProj;
      uniform mat4 uModel;
      layout(location = 0) in vec2 aPos;
      layout(location = 1) in vec2 aUv;
      layout(location = 2) in vec4 aColor;
      out vec2 vTexCoord;
      out vec4 vColor;
      void main() {
          gl_Position = uProj * uModel * vec4(aPos, 0.0, 1.0);
          vTexCoord = aUv;
          vColor = aColor;
      }
      """;

   private static final String FONT_FSH = """
      #version 330
      uniform sampler2D Sampler0;
      in vec2 vTexCoord;
      in vec4 vColor;
      out vec4 fragColor;
      void main() {
          float dist = texture(Sampler0, vTexCoord).r;
          float w = clamp(fwidth(dist) * 0.62, 0.022, 0.22);
          float alpha = smoothstep(0.485 - w, 0.485 + w, dist);
          if (alpha < 0.004) discard;
          fragColor = vec4(vColor.rgb, vColor.a * alpha);
      }
      """;

   private static final String KAWASE_VSH = """
      #version 330
      out vec2 texCoord;
      void main() {
          vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
          gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
          texCoord = uv;
      }
      """;

   private static final String KAWASE_FSH = """
      #version 330
      uniform sampler2D Sampler0;
      uniform float uOffset;
      in vec2 texCoord;
      out vec4 fragColor;
      void main() {
          vec2 texel = 1.0 / vec2(textureSize(Sampler0, 0));
          vec2 o = texel * max(uOffset, 0.5);
          vec4 sum = texture(Sampler0, texCoord) * 4.0;
          sum += texture(Sampler0, texCoord + vec2( o.x,  o.y));
          sum += texture(Sampler0, texCoord + vec2(-o.x,  o.y));
          sum += texture(Sampler0, texCoord + vec2( o.x, -o.y));
          sum += texture(Sampler0, texCoord + vec2(-o.x, -o.y));
          sum += texture(Sampler0, texCoord + vec2( o.x * 2.0, 0.0)) * 0.5;
          sum += texture(Sampler0, texCoord + vec2(-o.x * 2.0, 0.0)) * 0.5;
          sum += texture(Sampler0, texCoord + vec2(0.0,  o.y * 2.0)) * 0.5;
          sum += texture(Sampler0, texCoord + vec2(0.0, -o.y * 2.0)) * 0.5;
          fragColor = vec4(sum.rgb / 10.0, 1.0);
      }
      """;
}
