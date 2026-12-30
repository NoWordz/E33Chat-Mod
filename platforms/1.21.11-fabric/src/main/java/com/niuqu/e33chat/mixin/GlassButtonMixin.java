package com.niuqu.e33chat.mixin;

import com.niuqu.e33chat.config.GlassButton;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.PressableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PressableWidget.class)
abstract class GlassButtonMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void e33chat$renderGlass(DrawContext context, int x, int y, float delta, CallbackInfo ci) {
        if ((Object)this instanceof GlassButton button) {
            button.renderGlass(context, x, y, delta);
            ci.cancel();
        }
    }
}
