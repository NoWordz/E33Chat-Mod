package com.niuqu.e33chat.render;

/**
 * 视觉 token 最小表（00e D2，2.3.16）：圆角 2 档 + 阴影 2 档 + 1px 描边 + 基础间距。
 * 颜色仍走 ChatBubbleTheme.Colors（DARK/LIGHT + 资源包纹理），本表只收敛
 * "形状/阴影/间距"结构值；新 UI 元素一律从本表取值，禁止散落魔法数字。
 * 组内/组间消息间距语义分离（D07）也在此定义。
 */
public final class UiTokens {
    private UiTokens() {}
    /** Parallel contours keep a common corner centre. A square never gains a radius. */
    public static int innerRadius(int outer, int inset) { return Math.max(0, outer - inset); }
    public static int edge(int size, int content) { return Math.max(0, size - content) / 2; }
    public static final int AVATAR_OUTSET = 2;
    public static final int XS = 2, SM = 4, MD = 6, LG = 8, XL = 12;
    public static final int HAIRLINE = 1, TIGHT = XS + HAIRLINE, COMPACT = SM + HAIRLINE;
    public static final int SECTION = LG + XS, FRAME = LG * 2, MARGIN = XL * 2;
    public static final int ICON_INSET = MD + HAIRLINE, FIELD_INSET = XL + XS;
    public static final int MESSAGE_MENU_GAP = HAIRLINE, AVATAR_MENU_GAP = XS;
    public static final int MESSAGE_RESERVE = FRAME + SM;
    public static int quoteHeight(int lineHeight, float scale) {
        return Math.max(1, (int)((lineHeight + SM) * scale));
    }
    public static final int QUOTE_EXTRA = SM + HAIRLINE;
    public static final int QUOTE_ICON = 9, QUOTE_LABEL = TIGHT + QUOTE_ICON + XS;
    public static final int QUOTE_RESERVE = QUOTE_LABEL + XS;
    public static final int MENU_LABEL = MD + UiFeedback.ICON + MD + HAIRLINE;
    public static final int MENU_TEXT_RESERVE = MENU_LABEL + MD;
    public static final int HAIRLINE_RADIUS = 1, DOT_RADIUS = 2, SCROLL_RADIUS = 3;
    public static final int CONTROL_RADIUS = 4, SURFACE_RADIUS = 6;
    /** Horizontal inset at a given depth into a quarter circle. */
    public static float cornerInset(float radius, float depth) {
        float dy = Math.max(0, radius - depth);
        return radius - (float) Math.sqrt(Math.max(0, radius * radius - dy * dy));
    }
    public static final int SWITCH_W = 26, SWITCH_H = 14;

    // ---- 圆角（2 档，00e 拍板：中 8-12 / 大 16） ----
    /** 中档：气泡/引用块/弹层/上下文菜单/mention 弹层 */
    public static final int RADIUS_MEDIUM = 8;
    /** 大档：横幅等大浮层 */
    public static final int RADIUS_LARGE = 16;

    // ---- 阴影（2 档：面板/弹层，硬阴影 offset + 纯黑 alpha） ----
    public static final int SHADOW_OFFSET_PANEL = 2;
    public static final int SHADOW_ALPHA_PANEL = 0x30;

    // ---- 间距 ----
    /** 面板内容边距 */
    public static final int PAD = LG;
    /** 气泡内边距 */
    public static final int BUBBLE_PAD_X = MD;
    public static final int BUBBLE_PAD_Y = SM;
    /** 头像与气泡/名字的间距（气泡和名字共用） */
    public static final int AVATAR_GAP = SM;
    public static final int MESSAGE_NAME_HEIGHT = 10;
    public static final int AVATAR_NAME_GAP = AVATAR_GAP;

    // ---- 弹层动画时长（07 §1.4/§2.6：进入 200ms ease-out / 退出 150ms ease-in） ----
    public static final int POPUP_OPEN_MS = 190;
    public static final int POPUP_CLOSE_MS = 160;
}
