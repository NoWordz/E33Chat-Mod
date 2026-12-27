package com.niuqu.e33chat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.components.EditBox.class)
public interface EditorAccessor {
    @Accessor("highlightPos") int e33chat$anchor();
    @Accessor("suggestion") String e33chat$suggestion();
}
