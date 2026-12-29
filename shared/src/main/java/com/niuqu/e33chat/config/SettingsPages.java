package com.niuqu.e33chat.config;

import java.util.List;

/** Each key appears on exactly one page; the loader's option registry owns its value. */
final class SettingsPages {
    private SettingsPages() {}
    static final List<String> DETAILS = List.of("chrome_opacity", "popup_opacity", "control_opacity", "rail_opacity", "card_opacity");
    static final List<String> TABS = List.of("alerts", "banners", "sounds");
    static final List<List<String>> NOTIFICATIONS = List.of(
        List.of("mention_banner_enabled", "mention_whisper_banner", "system_banner_enabled", "mention_require_at",
                "own_mention_notify", "own_quote_notify", "own_whisper_notify"),
        List.of("mention_banner_duration", "banner_max_stack", "banner_corner_radius", "banner_opacity",
                "banner_offset_x", "banner_offset_y"),
        List.of("sound_volume", "mention_sound_enabled", "sound_whisper", "sound_system", "sound_public"));
    record Section(String title, List<String> keys) {}
    record Page(String name, List<Section> sections) {}

    static final List<Page> ALL = List.of(
        new Page("appearance", List.of(
            new Section("panel", List.of("theme", "ui_scale", "panel_fullscreen", "panel_width", "sidebar_width",
                    "ui_radius")),
            new Section("bubble_font", List.of("bubble_size", "bubble_corner_radius", "avatar_size", "hide_repeated_avatars",
                    "message_gap", "own_bubble_color", "other_bubble_color", "own_text_color",
                    "other_text_color")))),
        new Page("wallpaper", List.of(
            new Section("background", List.of("panel_bg_image", "panel_bg_opacity", "panel_bg_brightness")),
            new Section("glass", List.of("glass", "blur_enabled", "blur_strength", "panel_opacity")),
            new Section("opacity_details", DETAILS))),
        new Page("chat", List.of(
            new Section("msgdisplay", List.of("enabled", "system_chat_as_bubble", "anti_spam", "color_codes", "preserve_input",
                    "close_chat_on_send")),
            new Section("time", List.of("twelve_hour", "time_separator")),
            new Section("upload", List.of("receive_images", "upload_url")),
            new Section("playerlist", List.of("sidebar_hide_patterns")))),
        new Page("hud", List.of(
            new Section("motion", List.of("animation")),
            new Section("icon", List.of("hide_chat_icon", "hud_icon_x", "hud_icon_y")))),
        new Page("notify", List.of()),
        new Page("advanced", List.of(
            new Section("history", List.of("chat_history", "history_retention", "debug_log")))));

    record Visibility(boolean fullscreen, boolean wallpaper, boolean blur, boolean icon, boolean history) {
        boolean shows(String key) {
            return switch (key) {
                case "panel_width" -> !fullscreen;
                case "panel_bg_opacity", "panel_bg_brightness" -> wallpaper;
                case "blur_strength" -> blur;
                case "hud_icon_x", "hud_icon_y" -> icon;
                case "history_retention" -> history;
                default -> true;
            };
        }
    }

    static boolean changesLayout(String key) {
        return switch (key) {
            case "panel_fullscreen", "blur_enabled", "hide_chat_icon", "chat_history" -> true;
            default -> false;
        };
    }

    static final int TAB_HEIGHT = 23;
}
