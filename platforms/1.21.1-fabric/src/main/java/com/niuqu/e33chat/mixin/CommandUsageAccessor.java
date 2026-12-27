package com.niuqu.e33chat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.screen.ChatInputSuggestor.class)
public interface CommandUsageAccessor {
    @Accessor("messages") java.util.List<net.minecraft.text.OrderedText> e33chat$usage();
}
