package com.niuqu.e33chat.render;

/** GUI-space bounds shared by the three screen adapters and their hit tests. */
public record ComposerLayout(int x, int top, int width, boolean replying) {
    public ComposerLayout(int x, int top, int width) { this(x, top, width, false); }
    public static final int GUTTER = UiTokens.MD, GAP = UiTokens.SM, BUTTON = 18, FIELD = 22;
    public static final int HEIGHT = BUTTON + GAP + FIELD + GUTTER, RAIL = 28, LIST = 112, CHIP = 18;
    public static final int HEADER_CENTER = 12, SEARCH_Y = 2 * HEADER_CENTER, SEARCH_HEIGHT = 18;
    public static final int ROW = 32, ROW_GAP = UiTokens.SM, PUBLIC_Y = SEARCH_Y + UiTokens.HAIRLINE;
    public static final int HEADER_INSET = GUTTER + BUTTON + UiTokens.LG;
    public static final int NAME_OFFSET = UiTokens.SECTION + UiFeedback.TARGET + GUTTER;
    public static final int PREVIEW_CENTER = ROW - UiTokens.SECTION;
    public static final int SLIDE_MS = UiFeedback.SIDEBAR_MS;
    public enum Tool {
        MORE("plus"), EMOJI("emoji");
        public final String texture;
        Tool(String texture) { this.texture = texture; }
    }
    public record Box(int x, int y, int w, int h) {
        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }
    public static final int RAIL_SEARCH_Y = PUBLIC_Y + UiFeedback.TARGET + GAP;
    public static int quickChatHeight(int listHeight, int separatorHeight) {
        return 2 * GAP + listHeight + separatorHeight + UiFeedback.MENU_ROW;
    }
    public static int popupWidth(int natural, int width) { return Math.min(natural, width - 2*GUTTER); }
    public static int popupLeft(int panelX) { return panelX + GUTTER; }
    public static int popupTop(int top, int height) { return Math.max(GAP, top - height - GAP); }
    public Box field() { return new Box(popupLeft(x), top + BUTTON + GAP + (replying ? CHIP : 0), width - 2*GUTTER, FIELD); }
    public int editorY() { return field().y() + FIELD/2 - GAP; }
    public static Box listClip(int top, int bottom, float sx, float sy, float tx, float ty) {
        int left = (int)Math.floor(tx), y = (int)Math.floor(top * sy + ty);
        return new Box(left, y, (int)Math.ceil(LIST * sx + tx) - left, (int)Math.ceil(bottom * sy + ty) - y);
    }
    public static Box settings(int height) { return new Box(GAP, height - GUTTER - 20, 20, 20); }
    public static Box themeButton(int height) {
        var gear = settings(height);
        return new Box(gear.x(), gear.y() - gear.h() - GAP, gear.w(), gear.h());
    }
    public static Box themePopup(int height) {
        var button = themeButton(height);
        int h = ChatBubbleTheme.values().length * UiFeedback.MENU_ROW + 2 * GAP;
        return new Box(RAIL + GAP, Math.max(GAP, button.y() + button.h() - h), LIST - GUTTER, h);
    }
    public static Box themeRow(int height, ChatBubbleTheme preset) {
        var box = themePopup(height);
        return new Box(box.x() + GAP, box.y() + GAP + preset.ordinal() * UiFeedback.MENU_ROW,
            box.w() - GAP * 2, UiFeedback.MENU_ROW);
    }
    public static Box menu(int x) { return new Box(popupLeft(x) + (BUTTON-14)/2, UiTokens.COMPACT, 14, 14); }
    public static Box close(int x, int width) { return new Box(x + width - GUTTER - FIELD/2 - 12/2, GUTTER, 12, 12); }
    public Box tool(Tool tool) {
        return new Box(popupLeft(x) + tool.ordinal() * (BUTTON + GAP), top, BUTTON, BUTTON);
    }
    public Box send() { return new Box(x + width - GUTTER - FIELD, field().y(), FIELD, FIELD); }
    public Box editor() {
        var outer = field();
        return new Box(outer.x() + GAP, outer.y() + GAP, send().x() - outer.x() - GAP, FIELD - 2 * GAP);
    }
    public int inputX() { return field().x() + GUTTER; }
    public int inputWidth() { return send().x() - inputX() - GAP; }
    public Box surface() {
        var row = field();
        int extra = replying ? CHIP : 0;
        return new Box(row.x(), row.y() - extra, row.w(), row.h() + extra);
    }
    public int replyCenter() { return surface().y() + CHIP/2 + UiTokens.HAIRLINE; }
    public Box cancel() {
        int size = UiFeedback.TARGET;
        return new Box(send().x() + (FIELD-size)/2, replyCenter()-size/2, size, size);
    }
    public static float slide(float t) {
        // Symmetry keeps position continuous when the timeline reverses.
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}
