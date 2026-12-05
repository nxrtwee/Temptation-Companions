package com.nxrtweetg.sexmod.client;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

@OnlyIn(Dist.CLIENT)
public class SimpleGeoItemModel<T extends Item & GeoAnimatable> extends GeoModel<T> {
   private final ResourceLocation model;
   private final ResourceLocation texture;
   private final ResourceLocation animation;

   public SimpleGeoItemModel(ResourceLocation model, ResourceLocation texture, ResourceLocation animation) {
      this.model = model;
      this.texture = texture;
      this.animation = animation;
   }

   @Override
   public ResourceLocation getModelResource(T animatable) {
      return this.model;
   }

   @Override
   public ResourceLocation getTextureResource(T animatable) {
      return this.texture;
   }

   @Override
   public ResourceLocation getAnimationResource(T animatable) {
      return this.animation;
   }
}
