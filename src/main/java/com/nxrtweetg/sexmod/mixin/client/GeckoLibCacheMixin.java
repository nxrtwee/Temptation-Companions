package com.nxrtweetg.sexmod.mixin.client;

import com.nxrtweetg.sexmod.client.LegacyGeckoLibResourceCompat;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import software.bernie.geckolib.cache.GeckoLibCache;

@Environment(EnvType.CLIENT)
@Mixin(value = GeckoLibCache.class, remap = false)
public abstract class GeckoLibCacheMixin {
   @Inject(method = "reload", at = @At("RETURN"), cancellable = true)
   private static void sexmod$applyCompatAfterGeckoLibReload(
      PreparableReloadListener.PreparationBarrier preparationBarrier,
      ResourceManager resourceManager,
      ProfilerFiller preparationsProfiler,
      ProfilerFiller reloadProfiler,
      Executor backgroundExecutor,
      Executor gameExecutor,
      CallbackInfoReturnable<CompletableFuture<Void>> cir
   ) {
      CompletableFuture<Void> original = cir.getReturnValue();
      if (original != null) {
         cir.setReturnValue(original.thenRunAsync(() -> LegacyGeckoLibResourceCompat.applyToCache(resourceManager), gameExecutor));
      }
   }
}
