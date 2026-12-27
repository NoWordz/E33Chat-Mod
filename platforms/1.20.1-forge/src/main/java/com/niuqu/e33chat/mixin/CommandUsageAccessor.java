package com.niuqu.e33chat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.components.CommandSuggestions.class)
public interface CommandUsageAccessor {
    @Accessor("commandUsage") java.util.List<net.minecraft.util.FormattedCharSequence> e33chat$usage();
}
