package com.niuqu.e33chat.mixin;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(DrawContext.class)
public interface DrawContextAccessor {
    @Accessor("state") GuiRenderState e33chat$state();
    @Accessor("scissorStack") DrawContext.ScissorStack e33chat$scissors();
}
