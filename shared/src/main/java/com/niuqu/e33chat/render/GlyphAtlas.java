package com.niuqu.e33chat.render;

import java.awt.*;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/** Render thread only. Draw borrowed runs before the next lookup. */
public final class GlyphAtlas<T> {
    static final int SIZE = 512, MAX_PAGES = 4;
    public interface Update<T> { void write(T texture, int x, int y, BufferedImage tile); }
    public record Quad<T>(T texture, float x, float y, float w, float h,
                          float u0, float v0, float u1, float v1) {}
    public record Run<T>(int width, int height, List<Quad<T>> quads) {}
    private record Key(Font font, int code, int mediumScale) {}
    private record Slot<T>(Page<T> page, int u, int v, Rectangle bounds) {}
    private static final class Page<T> {
        final T texture;
        int x, y, row;
        long used;
        Page(T texture) { this.texture = texture; }
        boolean fits(int w, int h) { return (x + w <= SIZE ? y : y + row) + h <= SIZE; }
    }
    private final LinkedHashMap<Page<T>, Boolean> pages = new LinkedHashMap<>(8, .75f, true);
    private final HashMap<Key, Slot<T>> slots = new HashMap<>();
    private final Function<BufferedImage,T> upload;
    private final Update<T> update;
    private final Consumer<T> release;
    private final Runnable invalidate;
    private long generation;

    GlyphAtlas(Function<BufferedImage,T> upload, Update<T> update, Consumer<T> release, Runnable invalidate) {
        this.upload = upload;
        this.update = update;
        this.release = release;
        this.invalidate = invalidate;
    }

    void clear() {
        invalidate.run();
        slots.clear();
        var old = List.copyOf(pages.keySet());
        pages.clear();
        old.forEach(p -> release.accept(p.texture));
    }

    private Page<T> allocate(int w, int h) {
        for (Page<T> page : pages.keySet()) if (page.fits(w, h)) return page;
        if (pages.size() == MAX_PAGES) {
            Page<T> oldest = pages.keySet().iterator().next();
            if (oldest.used == generation) return null; // all pages pinned by this run
            invalidate.run();
            slots.values().removeIf(s -> s.page == oldest);
            pages.remove(oldest);
            release.accept(oldest.texture);
        }
        Page<T> page = new Page<>(upload.apply(new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB)));
        pages.put(page, true);
        return page;
    }

    static BufferedImage tile(GlyphVector glyph, Rectangle bounds, int mediumScale) {
        int w = bounds.width, h = bounds.height;
        BufferedImage tile = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = tile.createGraphics();
        try {
            DesktopLabels.prepare(g);
            g.drawGlyphVector(glyph, -bounds.x, -bounds.y);
            if (mediumScale > 0) DesktopLabels.medium(g, glyph.getOutline(-bounds.x, -bounds.y), mediumScale);
        } finally { g.dispose(); }
        return tile;
    }

    private Slot<T> insert(Key key, GlyphVector line) {
        var glyph = key.font.createGlyphVector(line.getFontRenderContext(), new int[]{key.code});
        Rectangle bounds = glyph.getGlyphPixelBounds(0, line.getFontRenderContext(), 0, 0);
        if (bounds.isEmpty()) return null;
        bounds.grow(1, 1); // transparent border for linear filtering
        int w = bounds.width, h = bounds.height;
        if (w > SIZE || h > SIZE) return null;
        Page<T> p = allocate(w, h);
        if (p == null) return null;
        if (p.x + w > SIZE) {
            p.x = 0;
            p.y += p.row;
            p.row = 0;
        }
        BufferedImage tile = tile(glyph, bounds, key.mediumScale);
        update.write(p.texture, p.x, p.y, tile);
        Slot<T> slot = new Slot<>(p, p.x, p.y, bounds);
        p.x += w;
        p.row = Math.max(p.row, h);
        slots.put(key, slot);
        return slot;
    }

    Run<T> layout(GlyphVector line, int width, int height, int baseline, int scale, boolean medium) {
        generation++;
        var quads = new java.util.ArrayList<Quad<T>>();
        for (int i = 0; i < line.getNumGlyphs(); i++) {
            Key key = new Key(line.getFont(), line.getGlyphCode(i), medium ? scale : 0);
            Slot<T> s = slots.get(key);
            if (s == null) {
                if (line.getGlyphVisualBounds(i).getBounds2D().isEmpty()) continue;
                s = insert(key, line);
                if (s == null) return null;
            }
            pages.get(s.page);
            s.page.used = generation;
            var pos = line.getGlyphPosition(i);
            Rectangle b = s.bounds;
            int x = scale + (int)Math.round(pos.getX()) + b.x;
            int y = baseline + (int)Math.round(pos.getY()) + b.y;
            float unit = 1f / scale;
            quads.add(new Quad<>(s.page.texture, x*unit, y*unit, b.width*unit, b.height*unit,
                    (float)s.u/SIZE, (float)s.v/SIZE, (float)(s.u+b.width)/SIZE, (float)(s.v+b.height)/SIZE));
        }
        return new Run<>(width, height, List.copyOf(quads));
    }
}
