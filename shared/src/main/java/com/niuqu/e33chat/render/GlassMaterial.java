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
            case "panel_bg" -> new GlassMaterial(c.panelBg(), UiTokens.SECTION);
            case "title_bar" -> new GlassMaterial(c.sidebarBg(), 0);
            case "bottom_bar" -> new GlassMaterial(c.barBg(), 0);
            case "sidebar_bg" -> new GlassMaterial(c.sidebarBg(), 0);
            case "divider" -> new GlassMaterial(c.divider(), 0);
            case "input_bg" -> new GlassMaterial(c.inputBg(), UiFeedback.Family.FIELD.radius);
            case "sidebar_selected" -> new GlassMaterial(c.sidebarItemSelected(), UiFeedback.Family.ROW.radius);
            case "sidebar_hover" -> new GlassMaterial(c.sidebarItemHover(), UiFeedback.Family.ROW.radius);
            case "hover_bg" -> new GlassMaterial(c.iconHover(), UiFeedback.Family.TOOL.radius);
            case "config_bg" -> new GlassMaterial(c.configBg(), 0);
            case "content_bg" -> new GlassMaterial(c.panelBg(), UiFeedback.Family.SURFACE.radius);
            case "popup_bg" -> new GlassMaterial(c.popupBg(), UiFeedback.Family.SURFACE.radius);
            case "context_menu_bg" -> new GlassMaterial(c.contextBg(), UiFeedback.Family.SURFACE.radius);
            case "context_hover" -> new GlassMaterial(c.contextHover(), UiFeedback.Family.ROW.radius);
            case "whisper_bar" -> new GlassMaterial(c.whisperBar(), UiFeedback.Family.ROW.radius);
            case "toast_bg" -> new GlassMaterial(c.toastBg(), UiFeedback.Family.SURFACE.radius);
            case "scrollbar_thumb", "quick_scrollbar_thumb" -> new GlassMaterial(c.scrollbar(), UiTokens.SCROLL_RADIUS);
            case "scrollbar_track", "quick_scrollbar_track" -> new GlassMaterial(c.divider(), UiTokens.SCROLL_RADIUS);
            case "close_bg" -> new GlassMaterial(0, 0);
            case "close_hover" -> new GlassMaterial(c.closeHoverBg(), UiFeedback.Family.TOOL.radius);
            default -> null;
        };
    }
}
