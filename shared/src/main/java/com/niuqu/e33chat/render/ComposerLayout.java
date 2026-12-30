package com.niuqu.e33chat.render;

/** GUI-space bounds shared by the three screen adapters and their hit tests. */
public record ComposerLayout(int x, int top, int width, boolean replying) {
    public ComposerLayout(int x, int top, int width) { this(x, top, width, false); }
    public static final int GUTTER = UiTokens.MD, GAP = UiTokens.SM, BUTTON = ControlPaint.TOOL, FIELD = ControlPaint.FIELD;
    public static final int INSET = UiTokens.edge(FIELD, UiFeedback.TARGET);
    // The join between the conversation and the shell is independent of control rounding.
    public static final int CONVERSATION_RADIUS = 10;
    public static final int CONTENT_EDGE = INSET + GUTTER;
    public static final int INNER_RADIUS = UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, INSET);
    public static final int HEIGHT = BUTTON + GAP + FIELD + GUTTER, RAIL = 28, LIST = 112, CHIP = 18;
    public static final int HEADER_CENTER = 12, HEADER_HEIGHT = 2 * HEADER_CENTER;
    public static final int SEARCH_Y = HEADER_HEIGHT + GAP, SEARCH_HEIGHT = FIELD;
    public static final int ROW = 32, ROW_GAP = UiTokens.SM;
    public static final int HEADER_INSET = CONTENT_EDGE + BUTTON + UiTokens.LG;
    public static final int HEAD = 20, HEAD_X = UiFeedback.INSET + UiTokens.MD;
    public static final int NAME_OFFSET = HEAD_X + HEAD + UiTokens.MD;
    public static final int STATUS = 16;
    public static int statusX(int width) { return width - HEAD_X - STATUS; }
    public static int nameWidth(int width, boolean unread) {
        return width - NAME_OFFSET - HEAD_X - (unread ? STATUS + UiTokens.XS : 0);
    }
    public static final int PREVIEW_CENTER = ROW - UiTokens.SECTION;
    public static final int SLIDE_MS = UiFeedback.SIDEBAR_MS;
    public enum Tool {
        MORE("plus"), EMOJI("emoji");
        public final String texture;
        Tool(String texture) { this.texture = texture; }
    }
    public record Box(int x, int y, int w, int h) {
        public Box depressed(int offset) {
            return offset == 0 ? this : new Box(x, y + offset, w, h);
        }
        public Box inset(int amount) {
            int pad = Math.min(amount, Math.min(w, h) / 2);
            return new Box(x + pad, y + pad, w - 2 * pad, h - 2 * pad);
        }
        public boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }
    /** Keep the notification stack out of the chat header without changing HUD offsets. */
    public static Box banner(int screenWidth, int panelRight, int width, int x) {
        int freeLeft = panelRight + GAP;
        boolean beside = freeLeft + width <= screenWidth;
        int left = Math.max(beside ? freeLeft : 0, Math.min(x, screenWidth - width));
        return new Box(left, beside ? 0 : HEADER_HEIGHT + GAP, width, 0);
    }
    public static Box stackedBanner(int screenW, int panelX, int panelRight, int width, int preferredX) {
        int gap = Math.min(GAP, Math.max(0, (panelRight - panelX - width) / 2));
        int left = Math.max(panelX + gap, Math.min(preferredX, panelRight - gap - width));
        return banner(screenW, screenW, width, left);
    }
    /** A single short banner can use spare title space without hiding controls. */
    public static Box headerBanner(int panelX, int panelW, int titleWidth, int clockSpace,
                                   int width, int height, int preferredX) {
        int left = panelX + HEADER_INSET + titleWidth + GAP;
        int right = panelX + panelW - HEADER_INSET - clockSpace - GAP;
        if (width > right - left || height > HEADER_HEIGHT - 2 * UiTokens.XS) return null;
        return new Box(Math.max(left, Math.min(preferredX, right - width)),
                (HEADER_HEIGHT - height) / 2, width, height);
    }

    /** When the clock is the only obstruction, a short alert can borrow its space. */
    public record Header(Box banner, int clockSpace) {}
    public static Header header(int panelX, int panelW, int titleWidth, int clockWidth,
                                int alertWidth, int alertHeight, int preferredX) {
        int space = panelW >= 156 ? clockWidth + GAP : 0;
        if (alertWidth == 0) return new Header(null, space);
        Box alert = headerBanner(panelX, panelW, titleWidth, space, alertWidth, alertHeight, preferredX);
        if (alert == null && space > 0) {
            alert = headerBanner(panelX, panelW, titleWidth, 0, alertWidth, alertHeight, preferredX);
            if (alert != null) space = 0;
        }
        return new Header(alert, space);
    }

    public static int quickChatRows(int count, int barTop) {
        int room = barTop - 2 * GAP - quickChatHeight(0, GAP);
        int belowTitle = room - HEADER_HEIGHT;
        int rows = Math.max(1, (belowTitle >= BUTTON ? belowTitle : room) / BUTTON);
        return Math.min(count, Math.min(6, rows));
    }

    public static int quickChatHeight(int listHeight, int separatorHeight) {
        return 2 * GAP + listHeight + separatorHeight + FIELD;
    }
    /** Keep tabs stationary and use complete rows wherever possible. */
    public static int gridHeight(int barTop, int header, int slot, int rows) {
        int available = Math.max(1, barTop - 2 * GAP - header);
        int belowTitle = available - HEADER_HEIGHT;
        int cells = Math.min(rows, (belowTitle >= slot ? belowTitle : available) / slot);
        return header + (cells > 0 ? cells * slot : available);
    }
    public static Box popup(int panelX, int panelW, int barTop, int naturalWidth, int height) {
        return new Box(popupLeft(panelX), popupTop(barTop, height), popupWidth(naturalWidth, panelW), height);
    }
    public static int popupWidth(int natural, int width) { return Math.min(natural, width - 2*CONTENT_EDGE); }
    public static int popupLeft(int panelX) { return panelX + CONTENT_EDGE; }
    public static int popupTop(int top, int height) { return Math.max(GAP, top - height - GAP); }
    /** Keep the backdrop fixed through reply transitions, including the bottom gutter. */
    public Box conversation() {
        int bottom = top + HEIGHT + (replying ? CHIP : 0);
        return conversation(bottom);
    }
    public Box conversation(int bottom) {
        return new Box(x + INSET, HEADER_HEIGHT, width - 2 * INSET, Math.max(0, bottom - HEADER_HEIGHT));
    }
    // Reserve the part of the panel arc that crosses the avatar and composer edges.
    public static int messageInset(int radius) {
        return Math.max(GAP, (int) Math.ceil(UiTokens.cornerInset(radius, MESSAGE_PAD - INSET)) + UiTokens.XS);
    }
    public static int bottomInset(int radius) {
        int clearance = (int) Math.ceil(UiTokens.cornerInset(radius, GUTTER)) + UiTokens.XS;
        return Math.max(0, clearance - GUTTER);
    }
    public static final int MESSAGE_PAD = 2 * GUTTER;
    public Box field() { return new Box(popupLeft(x), top + BUTTON + GAP + (replying ? CHIP : 0), width - 2*CONTENT_EDGE, FIELD); }
    public int editorY() { return field().y() + FIELD/2 - GAP; }
    public static Box listClip(int top, int bottom, float sx, float sy, float tx, float ty) {
        return listClip(LIST, top, bottom, sx, sy, tx, ty);
    }
    public static Box listClip(int listWidth, int top, int bottom, float sx, float sy, float tx, float ty) {
        int left = (int)Math.floor(tx), y = (int)Math.floor(top * sy + ty);
        return new Box(left, y, (int)Math.ceil(listWidth * sx + tx) - left, (int)Math.ceil(bottom * sy + ty) - y);
    }

    public static final int MIN_LIST = 88;
    public static int draggedPanelWidth(int start, int delta, int available, double pixels) {
        int logical = Math.min(available, Math.max(MIN_CHAT, start + delta));
        return Math.max(400, Math.min(1600, (int) Math.round(logical * pixels)));
    }

    public static int listWidth(int width, int preferred) {
        int available = width - RAIL - (fitsSidebar(width) ? MIN_CHAT : 0);
        return Math.min(Math.max(1, available), Math.max(MIN_LIST, preferred));
    }

    public static boolean fitsSidebar(int width) { return width >= RAIL + LIST + Math.max(MIN_CHAT, LIST + 2 * GUTTER); }
    public static final int MIN_CHAT = 100;
    public static final int MENU_WIDTH = 100;
    public static int menuLeft(int anchor, int panelX, int panelW) {
        return menuLeft(anchor, panelX, panelW, MENU_WIDTH);
    }
    public static int menuLeft(int anchor, int panelX, int panelW, int width) {
        int right = panelX + panelW - UiTokens.XS;
        int start = anchor + width > right ? anchor - width : anchor;
        return Math.max(panelX, Math.min(start, right - width));
    }
    public static int menuWidth(int panelW, java.util.function.ToIntFunction<String> measure, String... labels) {
        int longest = 0;
        for (String label : labels) longest = Math.max(longest, measure.applyAsInt(label));
        return Math.min(panelW - 2 * UiTokens.XS, longest + UiTokens.MENU_TEXT_RESERVE);
    }
    public static int menuTop(int anchor, int menuHeight, int top, int bottom) {
        // Context menus open below the pointer. Flip only when the lower edge
        // cannot fit in the message viewport.
        int below = anchor + GAP;
        int above = anchor - menuHeight - GAP;
        int y = below + menuHeight <= bottom ? below : above;
        return Math.max(top, Math.min(bottom - menuHeight, y));
    }
    public static Box railButton(int height, int index) {
        int count = height >= HEADER_HEIGHT + 5 * UiFeedback.ICON ? 5 : 4;
        if (count == 4 && index == 2) return new Box(0, 0, 0, 0);
        if (count == 4 && index > 2) index--;
        int start = Math.min(SEARCH_Y + SEARCH_HEIGHT / 2 - 10,
                Math.max(HEADER_HEIGHT, height - count * UiFeedback.ICON - 2 * GAP));
        int room = height - start;
        int size = Math.min(20, Math.max(UiFeedback.ICON, (room - 2 * GAP) / count));
        int gap = Math.min(GAP, Math.max(0, (room - count * size) / count));
        int bottom = Math.min(UiTokens.edge(RAIL, size), room - count * size - (count - 1) * gap);
        int y = index < 2 ? start + index * (size + gap)
                : height - bottom - size - (count - 1 - index) * (size + gap);
        return new Box((RAIL - size) / 2, y, size, size);
    }
    public static Box settings(int height) { return railButton(height, 4); }
    public static Box themeButton(int height) { return railButton(height, 3); }
    public static Box announcement(int height) { return railButton(height, 2); }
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
    public static Box menu(int x) { return new Box(popupLeft(x), HEADER_CENTER - BUTTON/2, BUTTON, BUTTON); }
    public static Box close(int x, int width) { return new Box(x + width - CONTENT_EDGE - FIELD/2 - BUTTON/2, HEADER_CENTER - BUTTON/2, BUTTON, BUTTON); }
    public Box tool(Tool tool) {
        return new Box(popupLeft(x) + tool.ordinal() * (BUTTON + GAP), top, BUTTON, BUTTON);
    }
    public Box send() { return new Box(x + width - CONTENT_EDGE - FIELD, field().y(), FIELD, FIELD).inset(INSET); }
    public Box editor() {
        var inner = field().inset(INSET);
        return new Box(inner.x(), inner.y(), send().x() - INSET - inner.x(), inner.h());
    }
    public int inputX() { return field().x() + GUTTER; }
    public int inputWidth() { return editor().w() - 2 * (inputX() - editor().x()); }
    /** Whole interaction region, including the independent toolbar. */
    public Box surface() {
        var row = field();
        return new Box(row.x(), top - INSET, row.w(), row.y() + row.h() - top + INSET);
    }
    public Box inputSurface() {
        var row = field();
        int quote = replying ? CHIP : 0;
        return new Box(row.x(), row.y()-quote, row.w(), row.h()+quote);
    }
    public int replyCenter() { return field().y() - CHIP/2 + UiTokens.HAIRLINE; }
    public Box cancel() {
        int size = UiFeedback.TARGET;
        return new Box(send().x() + UiTokens.edge(send().w(), size), replyCenter()-size/2, size, size);
    }
    /** Hit testing follows the last frame, not a later sample of the animation clock. */
    public record PanelPose(int offset, float scale, float centerX, float centerY, float shiftY) {
        public PanelPose(int offset, float scale, float centerX, float centerY) {
            this(offset, scale, centerX, centerY, 0);
        }
        public static final PanelPose IDENTITY = new PanelPose(0, 1f, 0, 0);
        public double unzoomX(double x) { return centerX + (x - centerX) / scale; }
        public double unzoomY(double y) { return centerY + (y - shiftY - centerY) / scale; }
    }

    /** The dock and the conversation travel together, including the last frame of closing. */
    public static int panelOffset(int right, float progress) {
        return Math.round(right * (Math.max(0f, Math.min(1f, progress)) - 1f));
    }
    public static float slide(float t) {
        // Symmetry keeps position continuous when the timeline reverses.
        t = Math.max(0, Math.min(1, t));
        return t * t * t * (t * (6 * t - 15) + 10);
    }
}
