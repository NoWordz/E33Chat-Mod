package com.niuqu.e33chat.render;

/** Resolve the legacy resource names once for both loader mappings. */
public record GlassMaterial(int color, float radius) {
    public static GlassMaterial resolve(String path) {
        return resolve(path, path.contains("/light/") ? ChatBubbleTheme.LIGHT : ChatBubbleTheme.DARK);
    }
    public static GlassMaterial resolve(String path, ChatBubbleTheme theme) {
        if (!path.startsWith("textures/gui/") || !path.endsWith(".png")) return null;
        String name = path.substring(path.lastIndexOf('/') + 1, path.length()-4);
        var c = theme.colors();
        int icon = SvgIcons.id(name);
        if (icon != 0) {
            int ink = switch (name) {
                case "send" -> 0xFFFFFFFF;
                case "private_tip" -> c.redDotMention();
                default -> c.textPrimary();
            };
            return new GlassMaterial(ink, -icon);
        }
        return switch (name) {
            case "panel_bg" -> new GlassMaterial(c.panelBg(), 0);
            case "title_bar" -> new GlassMaterial(c.titleBg(), 0);
            case "bottom_bar" -> new GlassMaterial(c.barBg(), 0);
            case "sidebar_bg" -> new GlassMaterial(c.sidebarBg(), 0);
            case "divider" -> new GlassMaterial(c.divider(), 0);
            case "input_bg" -> new GlassMaterial(c.inputBg(), 4);
            case "sidebar_selected" -> new GlassMaterial(c.sidebarItemSelected(), 4);
            case "sidebar_hover" -> new GlassMaterial(c.sidebarItemHover(), 4);
            case "hover_bg" -> new GlassMaterial(c.iconHover(), 3);
            case "config_bg" -> new GlassMaterial(c.configBg(), 0);
            case "content_bg" -> new GlassMaterial(c.panelBg(), 4);
            case "popup_bg" -> new GlassMaterial(c.popupBg(), 5);
            case "context_menu_bg" -> new GlassMaterial(c.contextBg(), 5);
            case "context_hover" -> new GlassMaterial(c.contextHover(), 3);
            case "whisper_bar" -> new GlassMaterial(c.whisperBar(), 4);
            case "toast_bg" -> new GlassMaterial(c.toastBg(), 4);
            case "scrollbar_thumb", "quick_scrollbar_thumb" -> new GlassMaterial(c.textMuted(), 1);
            case "scrollbar_track", "quick_scrollbar_track" -> new GlassMaterial(c.divider(), 1);
            case "close_bg" -> new GlassMaterial(0, 0);
            case "close_hover" -> new GlassMaterial(c.closeHoverBg(), 3);
            default -> null;
        };
    }
}
