package com.niuqu.e33chat.render;

/** Normalized selection. Each gesture is relative to its initial edges, even after hitting a bound. */
public record WallpaperFrame(float x, float y, float w, float h) {
    public static int edge(double offset, int size) {
        if (offset < Math.min(4, size * .3)) return -1;
        if (offset > size - Math.min(4, size * .3)) return 1;
        return 0;
    }

    private static float bound(float n, float min, float max) {
        return Math.max(min, Math.min(n, max));
    }

    public WallpaperFrame drag(int ex, int ey, float dx, float dy, int width, int height) {
        if (ex == 0 && ey == 0) return new WallpaperFrame(bound(x+dx, 0, 1-w), bound(y+dy, 0, 1-h), w, h);
        float left = ex < 0 ? bound(x+dx, 0, x+w-1f/width) : x;
        float top = ey < 0 ? bound(y+dy, 0, y+h-1f/height) : y;
        float right = ex > 0 ? bound(x+w+dx, x+1f/width, 1) : x+w;
        float bottom = ey > 0 ? bound(y+h+dy, y+1f/height, 1) : y+h;
        return new WallpaperFrame(left, top, right-left, bottom-top);
    }

    public WallpaperFrame scale(double scroll, int width, int height) {
        float factor = bound((float)Math.pow(1.12, -scroll), Math.max(1f/(width*w), 1f/(height*h)), 1f/Math.max(w,h));
        float nw = w*factor, nh = h*factor;
        return new WallpaperFrame(bound(x+(w-nw)/2, 0, 1-nw), bound(y+(h-nh)/2, 0, 1-nh), nw, nh);
    }
}
