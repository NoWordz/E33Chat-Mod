package com.niuqu.e33chat.config;

import java.util.List;

/** Each key appears on exactly one page; the loader's option registry owns its value. */
final class SettingsPages {
    private SettingsPages() {}
    static final List<String> TABS = List.of("alerts", "banners", "sounds");
    static final List<List<String>> NOTIFICATIONS = List.of(
        List.of("mention_banner_enabled", "mention_whisper_banner", "system_banner_enabled", "mention_require_at",
                "own_mention_notify", "own_quote_notify", "own_whisper_notify"),
        List.of("mention_banner_duration", "banner_max_stack", "banner_corner_radius", "banner_opacity",
                "banner_offset_x", "banner_offset_y", "banner_anim_style"),
        List.of("sound_volume", "mention_sound_enabled", "sound_whisper", "sound_system", "sound_public"));
    static final int TAB_HEIGHT = 23;
}
