package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;

/** Logical GUI pixels shared by drawing, clipping and input on all three loaders. */
record ConfigLayout(int left, int top, int width, int height) {
    static final int FRAME_GAP = UiTokens.MD, PAD = UiTokens.SM;
    static final int FRAME_RADIUS = UiTokens.SURFACE_RADIUS + FRAME_GAP;
    float paneRadius(int preference) {
        float frame = com.niuqu.e33chat.render.ControlPaint.radius(FRAME_RADIUS, preference, width, height);
        return Math.max(0, frame - FRAME_GAP);
    }
    float rowRadius(int preference) { return Math.max(0, paneRadius(preference) - PAD); }
    int previewWidth() { return panelRight() - contentLeft() - 2 * PAD; }
    int panelLeft() { return left + FRAME_GAP; }
    int panelRight() { return right() - FRAME_GAP; }
    int navRight() { return treeLeft() + treeWidth() + PAD; }
    int contentLeft() { return navRight() + FRAME_GAP; }
    int panelTop() { return treeTop() - PAD; }
    int panelBottom() { return viewBottom() + PAD; }
    int categoryHeight() {
        return Math.max(16, Math.min(22, (viewBottom() - treeTop()) / SettingsPages.ALL.size()));
    }
    boolean stackSamples() { return stacked() && !compactHeight(); }
    int previewHeight() { return stackSamples() ? 44 : 24; }
    int sampleHeight() { return stackSamples() ? 20 : categoryHeight(); }
    int ownSampleY() { return stackSamples() ? sampleHeight() + PAD : 0; }
    int treeLeft() { return panelLeft() + PAD; }
    int treeTop() { return top + (compactHeight() ? 21 : 29); }
    int titleY() { return top + (panelTop()-top)/2; }
    int footerY() { return bottom() - 20 - FRAME_GAP; }
    int footerHalf() { return Math.min(100, width / 2 - UiTokens.XL); }
    int viewBottom() { return footerY() - FRAME_GAP - PAD; }
    boolean compactHeight() { return height < 184; }
    static ConfigLayout centered(int screenWidth, int screenHeight) {
        int w = Math.min(400, screenWidth - (screenWidth < 340 ? UiTokens.LG : UiTokens.MARGIN));
        int h = Math.min(316, screenHeight - (screenHeight < 208 ? UiTokens.LG : UiTokens.MARGIN));
        return new ConfigLayout((screenWidth - w) / 2, (screenHeight - h) / 2, w, h);
    }

    int right() { return left + width; }
    int bottom() { return top + height; }
    int treeWidth() { return Math.max(32, Math.min(94, width / 4)); }
    int inputWidth() {
        int room = right() - treeLeft() - treeWidth() - 2 * UiTokens.SECTION - 18;
        return Math.max(32, Math.min(room, stacked() ? 144 : 120));
    }
    boolean stacked() { return width < 342; }
    int controlOffset() { return stacked() ? UiTokens.FRAME : 2; }
    int rowHeight() { return stacked() ? 40 : 24; }
    static String display(String key, int value) {
        if (key.endsWith(".sidebar_width") || key.endsWith(".panel_width")) return value + " px";
        if (key.endsWith(".ui_scale")) return com.niuqu.e33chat.render.UiViewport.multiplier(value);
        if (key.endsWith(".blur_strength") || key.endsWith("opacity") || key.endsWith(".panel_bg_brightness") || key.endsWith(".sound_volume")) return value + "%";
        return Integer.toString(value);
    }
}
