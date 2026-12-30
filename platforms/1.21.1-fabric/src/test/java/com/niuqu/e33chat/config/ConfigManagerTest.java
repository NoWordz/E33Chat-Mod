package com.niuqu.e33chat.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** Config persistence contract: zero-valued settings survive a round trip,
 * missing keys fall back to defaults, corrupt files are preserved for recovery. */
class ConfigManagerTest {

    @TempDir
    Path dir;

    @Test void scaleAndRadiusKeepSavedValuesAndDefaultMissingKeys() throws Exception {
        Path p = dir.resolve("client.json");
        Files.writeString(p, "{}");
        var defaults = ConfigManager.load(p);
        assertEquals(30, defaults.uiRadius());
        assertEquals(200, defaults.uiScale());
        for (int scale : new int[]{74, 75, 200, 201, 250, 251}) {
            Files.writeString(p, "{\"uiRadius\":0,\"uiScale\":" + scale + "}");
            var loaded = ConfigManager.load(p);
            assertEquals(scale < 75 || scale > 250 ? 200 : scale, loaded.uiScale());
            assertTrue(ConfigManager.save(p, loaded));
            var reopened = ConfigManager.load(p);
            assertEquals(0, reopened.uiRadius());
            assertEquals(loaded.uiScale(), reopened.uiScale());
        }
    }

    @Test void missingOrUnknownGlassKeepsExistingTheme() throws Exception {
        Path p = dir.resolve("client.json");
        for (String json : new String[]{"{\"theme\":\"navy\"}", "{\"theme\":\"navy\",\"glass_mode\":\"OTHER\"}"}) {
            Files.writeString(p, json);
            var loaded = ConfigManager.load(p);
            assertEquals("navy", loaded.theme());
            assertEquals(90, loaded.cardOpacity());
            assertEquals(com.niuqu.e33chat.render.GlassMode.DEFAULT, loaded.glassMode());
        }
    }

    @Test
    void zeroValuesSurviveRoundTrip() throws Exception {
        Path p = dir.resolve("client.json");
        ChatBubbleConfig c = ChatBubbleConfig.defaults()
            .withTheme("dark"); // use a with-method to mutate through the record
        // Build a config with explicit zero values via the full constructor.
        c = new ChatBubbleConfig(
            true, "dark", true, false, 0, 0, true, false, true,
            false, 0, 5, 1000, 112, 10, 100, false, false, 4,
            "#1E90FF", "#4A4A4A", "#FFFFFF", "#FFFFFF",
            false, false, true, false, true, false,
            java.util.List.of(), java.util.List.of(), java.util.List.of(),
            true, true, 0, true, true, true,
            true, 0, 0, false, false, false, 0, 0, 0, 3,
            "slide", "slide", "fade", "fade",
            true, true,
            null, null, null, null,
            6, 20, true, false, 0, 100,
            "", 63, 42, null, com.niuqu.e33chat.render.GlassMode.FULL, 300, 74, null, 0, 42, 100);
        ConfigManager.save(p, c);

        ChatBubbleConfig loaded = ConfigManager.load(p);
        assertEquals(com.niuqu.e33chat.render.GlassMode.FULL, loaded.withTheme("navy").glassMode());
        assertEquals(42, loaded.withTheme("light").panelBgBrightness());
        assertEquals(10, loaded.uiRadius());
        assertEquals(63, loaded.panelBgOpacity());
        assertEquals(72, loaded.chromeOpacity());
        assertEquals(0, loaded.popupOpacity());
        assertEquals(42, loaded.withTheme("light").controlOpacity());
        assertEquals(100, loaded.railOpacity());
        assertEquals(74, loaded.withTheme("light").cardOpacity());
        assertEquals(300, loaded.withTheme("white").blurStrength());
        assertEquals(0, loaded.panelOpacity(), "panelOpacity 0 (fully transparent) must survive");
        assertEquals(0, loaded.soundVolume(), "soundVolume 0 (muted) must survive");
        assertEquals(0, loaded.bannerCornerRadius(), "bannerCornerRadius 0 (square) must survive");
        assertEquals(0, loaded.mentionBannerDuration(), "mentionBannerDuration 0 must survive");
        assertEquals(0, loaded.bannerOpacity(), "bannerOpacity 0 (invisible) must survive");
        assertEquals(0, loaded.hudIconX(), "hudIconX 0 must survive");
        assertEquals(0, loaded.hudIconY(), "hudIconY 0 must survive");
    }

    @Test
    void missingKeysFallBackToDefaults() throws Exception {
        Path p = dir.resolve("client.json");
        // Hand-written legacy file without the new nullable keys.
        Files.writeString(p, "{"
            + "\"enabled\":true,\"theme\":\"dark\",\"panelOpacity\":40,\"soundVolume\":60"
            + "}", StandardCharsets.UTF_8);

        ChatBubbleConfig loaded = ConfigManager.load(p);
        assertEquals(40, loaded.panelOpacity(), "explicit panelOpacity must load");
        assertEquals(60, loaded.soundVolume(), "explicit soundVolume must load");
        assertEquals(4, loaded.bannerCornerRadius(), "missing corner radius falls back to default");
        assertEquals(4, loaded.mentionBannerDuration(), "missing duration falls back to default");
        assertFalse(loaded.closeChatOnSend(), "missing close_chat_on_send falls back to default (off)");
        assertEquals(6, loaded.hudIconX(), "missing hud_icon_x falls back to default");
        assertEquals(6, loaded.hudIconY(), "missing hud_icon_y falls back to default");
        assertEquals(100, loaded.bannerOpacity(), "missing banner opacity falls back to default 100");
        assertEquals(3, loaded.bannerMaxStack(), "missing banner max stack falls back to default 3");
    }

    @Test
    void corruptFileIsPreservedAsBackup() throws Exception {
        Path p = dir.resolve("client.json");
        Files.writeString(p, "{ this is not json", StandardCharsets.UTF_8);

        ChatBubbleConfig loaded = ConfigManager.load(p);
        assertNotNull(loaded);
        assertTrue(loaded.enabled(), "corrupt file falls back to defaults");
        assertTrue(Files.exists(dir.resolve("client.json.bak")), "corrupt file kept for manual recovery");
        assertTrue(Files.exists(p), "fresh default file written");
    }

    @Test void failedSavePreservesDiskAndCanBeRetried() throws Exception {
        Path file = dir.resolve("client.json");
        var initial = ChatBubbleConfig.defaults();
        assertTrue(ConfigManager.save(file, initial));
        var edited = initial.withPanelBgImage("e33chat/wallpapers/test.png");
        Path obstacle = Files.createDirectory(dir.resolve("client.json.tmp"));
        assertFalse(ConfigManager.save(file, edited));
        assertEquals(initial.panelBgImage(), ConfigManager.load(file).panelBgImage());
        Files.delete(obstacle);
        assertTrue(ConfigManager.save(file, edited));
        assertEquals(edited.panelBgImage(), ConfigManager.load(file).panelBgImage());
    }
}
