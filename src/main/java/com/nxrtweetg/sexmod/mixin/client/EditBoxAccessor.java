package com.nxrtweetg.sexmod.mixin.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@OnlyIn(Dist.CLIENT)
@Mixin(EditBox.class)
public interface EditBoxAccessor {
   @Accessor("highlightPos")
   int sexmod$getHighlightPos();

   @Accessor("hint")
   Component sexmod$getHint();
}
