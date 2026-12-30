package com.niuqu.e33chat.mixin;

import com.niuqu.e33chat.render.BlurRenderer;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Redirect(method = "renderPreparedDraws", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/GameRenderer;renderBlur()V"))
    private void e33chat$blurPanel(GameRenderer renderer) {
        if (!BlurRenderer.drawPending()) renderer.renderBlur();
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/buffers/GpuBufferSlice;)V", at = @At("RETURN"))
    private void e33chat$finishFrame(CallbackInfo ci) {
        BlurRenderer.clearPending();
    }
}
