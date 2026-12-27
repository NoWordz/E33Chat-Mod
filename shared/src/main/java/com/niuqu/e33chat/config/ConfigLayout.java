package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;

/** Logical GUI pixels shared by drawing, clipping and input on all three loaders. */
record ConfigLayout(int left, int top, int width, int height) {
    static final int PREVIEW_OTHER_Y = UiTokens.TIGHT, PREVIEW_OWN_Y = PREVIEW_OTHER_Y + UiTokens.FRAME + UiTokens.TIGHT;
    static final int TREE_INDENT = UiTokens.XL + UiTokens.XS;
    int treeLeft() { return left + UiTokens.LG + UiTokens.HAIRLINE; }
    int treeTop() { return top + UiTokens.MARGIN + UiTokens.MD; }
    static ConfigLayout centered(int screenWidth, int screenHeight) {
        int w = Math.min(400, screenWidth - UiTokens.MARGIN);
        int h = Math.min(316, screenHeight - UiTokens.MARGIN);
        return new ConfigLayout((screenWidth - w) / 2, (screenHeight - h) / 2, w, h);
    }

    int previewX() { return right() - UiTokens.FIELD_INSET - UiTokens.XL - UiTokens.MD; }
    int right() { return left + width; }
    int bottom() { return top + height; }
    int treeWidth() {
        // Reserve the palette, gap, editor, swatch and margins even at 320 GUI pixels.
        int available = width - inputWidth() - 150;
        return Math.max(52, Math.min(Math.min(124, width / 4), available));
    }
    int inputWidth() { return Math.min(104, Math.max(84, width / 4)); }
    boolean stacked() { return width < 380; }
    int controlOffset() { return stacked() ? (height < 184 ? UiTokens.FRAME : UiTokens.FRAME + UiTokens.HAIRLINE) : UiTokens.COMPACT; }
    int rowHeight() { return stacked() ? (height < 184 ? 40 : 43) : 32; }
    int paletteOffset() { return stacked() ? UiTokens.MARGIN - UiTokens.HAIRLINE : UiTokens.FRAME + UiTokens.HAIRLINE; }
}
