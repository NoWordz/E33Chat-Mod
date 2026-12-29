package com.niuqu.e33chat.render;

import com.niuqu.e33chat.image.BracketCodec.ImageRef;
import com.niuqu.e33chat.render.ComposerLayout.Box;

/** The preview borrows the same cached frame as the clicked message. */
public final class ImagePreview {
    private ImageRef source;
    private double zoom = 1;
    private double panX, panY;
    private Box bounds;

    public ImageRef source() { return source; }
    public boolean active() { return source != null; }

    public void open(ImageRef image) {
        source = image;
        bounds = null;
        zoom = 1;
        panX = panY = 0;
    }

    public void close() { open(null); }

    public boolean contains(double x, double y) {
        return bounds != null && bounds.contains(x, y);
    }

    public void scroll(double steps) {
        zoom = Math.max(1, Math.min(8, zoom * Math.pow(1.2, steps)));
    }

    public void drag(double dx, double dy) {
        panX += dx;
        panY += dy;
    }

    public Box layout(int width, int height, int sourceWidth, int sourceHeight) {
        double fit = Math.min(Math.max(1, width - 24) / (double) sourceWidth,
                Math.max(1, height - 24) / (double) sourceHeight);
        int w = Math.max(1, (int) Math.round(sourceWidth * fit * zoom));
        int h = Math.max(1, (int) Math.round(sourceHeight * fit * zoom));
        panX = clamp(panX, Math.max(0, w - width) / 2.0);
        panY = clamp(panY, Math.max(0, h - height) / 2.0);
        bounds = new Box((int) Math.round((width - w) / 2.0 + panX),
                (int) Math.round((height - h) / 2.0 + panY), w, h);
        return bounds;
    }

    private static double clamp(double value, double limit) {
        return Math.max(-limit, Math.min(limit, value));
    }
}
