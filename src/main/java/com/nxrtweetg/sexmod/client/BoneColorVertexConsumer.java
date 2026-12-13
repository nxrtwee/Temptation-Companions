package com.nxrtweetg.sexmod.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Forces every vertex onto one ARGB colour, so a bone's procedural tint (kobold tribes, goblin
 * palettes) can ride through the ordinary recursive render pass without a per-bone render type.
 */
@OnlyIn(Dist.CLIENT)
final class BoneColorVertexConsumer implements VertexConsumer {
   private final VertexConsumer delegate;
   private final int color;

   BoneColorVertexConsumer(VertexConsumer delegate, int color) {
      this.delegate = delegate;
      this.color = color;
   }

   static VertexConsumer unwrap(VertexConsumer consumer) {
      while (consumer instanceof BoneColorVertexConsumer wrapped) {
         consumer = wrapped.delegate;
      }
      return consumer;
   }

   @Override
   public VertexConsumer addVertex(float x, float y, float z) {
      return this.delegate.addVertex(x, y, z);
   }

   @Override
   public VertexConsumer setColor(int argb) {
      return this.delegate.setColor(this.color);
   }

   @Override
   public VertexConsumer setColor(int r, int g, int b, int a) {
      return this.delegate.setColor((this.color >> 16) & 0xFF, (this.color >> 8) & 0xFF, this.color & 0xFF, (this.color >>> 24) & 0xFF);
   }

   @Override
   public void addVertex(
      float x, float y, float z, int argb, float u, float v, int packedOverlay, int packedLight,
      float normalX, float normalY, float normalZ
   ) {
      this.delegate.addVertex(x, y, z, this.color, u, v, packedOverlay, packedLight, normalX, normalY, normalZ);
   }

   @Override
   public VertexConsumer setUv(float u, float v) {
      return this.delegate.setUv(u, v);
   }

   @Override
   public VertexConsumer setUv1(int u, int v) {
      return this.delegate.setUv1(u, v);
   }

   @Override
   public VertexConsumer setUv2(int u, int v) {
      return this.delegate.setUv2(u, v);
   }

   @Override
   public VertexConsumer setNormal(float x, float y, float z) {
      return this.delegate.setNormal(x, y, z);
   }
}
