package com.niuqu.e33chat.render;

/** Logical coordinates for both Brigadier rows and their pointer targets. */
public record CommandPanel(int x, int y, int width, int rows) {
    public static final int LIMIT = 8, ROW = UiFeedback.TARGET, PAD = ComposerLayout.GAP;
    public static CommandPanel fit(ComposerLayout layout, int anchor, int labelWidth, int count) {
        var field = layout.field();
        int width = Math.min(field.w(), Math.max(ComposerLayout.LIST, labelWidth + 2 * (PAD + UiTokens.MD)));
        int left = Math.max(field.x(), Math.min(anchor - PAD - UiTokens.MD, field.x() + field.w() - width));
        int available = layout.top() - ComposerLayout.HEADER_HEIGHT - ComposerLayout.GAP - 2 * PAD;
        int capacity = Math.max(1, available / ROW);
        int rows = Math.min(count, Math.min(capacity, LIMIT));
        return new CommandPanel(left, ComposerLayout.popupTop(layout.top(), rows * ROW + 2 * PAD), width, rows);
    }
    public int reveal(int first, int selected) {
        return Math.max(selected - rows + 1, Math.min(first, selected));
    }
    public int height() { return rows * ROW + 2 * PAD; }
    public int top(int row) { return y + PAD + row * ROW; }
    public boolean contains(int mx, int my) {
        return mx >= x && mx < x + width && my >= y && my < y + height();
    }
    public int hit(int mx, int my) { return hit(mx, my, 0); }
    public int hit(int mx, int my, int pixels) {
        if (mx < x + PAD || mx >= x + width - PAD || my < top(0) || my >= top(rows)) return -1;
        return (my - top(0) + pixels) / ROW;
    }
}
