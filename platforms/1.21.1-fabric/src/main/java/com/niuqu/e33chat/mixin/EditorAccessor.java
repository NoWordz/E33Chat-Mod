package com.niuqu.e33chat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.widget.TextFieldWidget.class)
public interface EditorAccessor {
    @Accessor("selectionEnd") int e33chat$anchor();
    @Accessor("suggestion") String e33chat$suggestion();
}
