package com.niuqu.e33chat.render;

/** Geometry shared by the message list and the round-rect shader. */
public final class BubbleLayout {
    private BubbleLayout() {}

    public static final int NAME_HEIGHT = UiTokens.MESSAGE_NAME_HEIGHT + UiTokens.XS;
    public static final int AVATAR_GAP = UiTokens.AVATAR_NAME_GAP;

    // Store the geometry that was painted. A filtered neighbour may differ from
    // the previous global message, especially when whispers interrupt public chat.
    public static void position(int[] rect, boolean grouped, int avatarSize, int offset,
                                float scale, float pivotX, int pivotY) {
        rect[0] = offset + Math.round(pivotX + (rect[0] - pivotX) * scale);
        rect[1] = Math.round(pivotY + (rect[1] - pivotY) * scale);
        rect[2] = Math.round(rect[2] * scale);
        rect[3] = Math.round(rect[3] * scale);
        rect[5] = offset + Math.round(pivotX + (rect[5] - pivotX) * scale);
        rect[6] = Math.round(pivotY + (rect[6] - pivotY) * scale);
        rect[7] = grouped ? 0 : Math.round(avatarSize * scale);
    }

    public static boolean hitsAvatar(int[] rect, double x, double y) {
        return x >= rect[5] && x < rect[5] + rect[7] && y >= rect[6] && y < rect[6] + rect[7];
    }

    /** Thumbnail width in GUI pixels, shared by placeholders, measurement and drawing. */
    public static int imageLimit(int available) {
        return Math.max(1, Math.min(110, available));
    }

    public static final int IMAGE_HEIGHT = 70;

    // u_Circular reserves 0 and 1 for controls and ordinary circular rectangles.
    // Sign selects the avatar side. 2 = sharp top, 3 = sharp bottom,
    // 4 + fraction = two compact joins. The ratio follows the pose and text scale.
    public static float mode(boolean own, boolean groupedPrevious, boolean groupedNext, int cornerRadius) {
        float shape = 2f; // single or last
        if (groupedNext) {
            shape = groupedPrevious ? 4f + Math.min(.75f, UiTokens.TIGHT / (float)Math.max(1, cornerRadius)) : 3f;
        }
        return own ? shape : -shape;
    }
}
