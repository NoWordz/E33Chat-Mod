package com.niuqu.e33chat.image;

/** Check decoded dimensions before allocating native pixels or animation frames. */
public final class ImageBounds {
    private ImageBounds() {}

    public static boolean fits(int width, int height, int maxEdge, long remainingPixels) {
        return width > 0 && height > 0 && width <= maxEdge && height <= maxEdge
                && (long) width * height <= remainingPixels;
    }
}
