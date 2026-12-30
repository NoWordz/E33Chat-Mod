package com.niuqu.e33chat;

import net.minecraft.Bootstrap;
import net.minecraft.text.HoverEvent;
import net.minecraft.text.Text;
import org.junit.jupiter.api.BeforeAll;

/** Initialize before any history write: failed HoverEvent initialization poisons the JVM. */
public interface TextCodecFixture {
    @BeforeAll
    static void loadTextCodecs() throws ReflectiveOperationException {
        // Loom unit tests lack the access widening needed to populate vanilla registries.
        // SHOW_TEXT only needs the registry declarations pulled in by ItemStack's codec.
        var initialized = Bootstrap.class.getDeclaredField("initialized");
        initialized.setAccessible(true);
        boolean previous = initialized.getBoolean(null);
        try {
            initialized.setBoolean(null, true);
            // The record constructor alone no longer initializes the codec registry.
            Class.forName("net.minecraft.registry.Registries");
            net.minecraft.text.TextCodecs.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,
                    Text.literal("probe").setStyle(net.minecraft.text.Style.EMPTY.withHoverEvent(
                            new HoverEvent.ShowText(Text.empty())))).getOrThrow();
        } finally {
            initialized.setBoolean(null, previous);
        }
    }
}
