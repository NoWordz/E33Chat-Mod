package com.niuqu.e33chat.render;

import java.awt.*;
import java.awt.font.*;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.function.*;

/** Render-thread cache of plain UI labels. Native widgets retain editing and command completion. */
public final class DesktopLabels<T> {
    private static final System.Logger LOG = System.getLogger(DesktopLabels.class.getName());
    public enum Style {
        EDITOR(8, false), EMOJI(11, false), HEADING(10, true), CARD_NAME(9, true), LABEL(9, false), META(8, false), BODY(8, false), STRONG(8, true), ITALIC(8, false), BOLD_ITALIC(8, true);
        final int size; final boolean bold;
        int weight() { return bold ? 700 : this == EMOJI ? 400 : 500; }
        Style(int size, boolean bold) { this.size = size; this.bold = bold; }
    }
    public record Label<T>(T texture, int width, int height) {}
    // Java2D maps many desktop families to plain/bold only. Add ink at raster
    // resolution without moving the advances used for wrapping and selection.
    static void medium(Graphics2D g, Shape outline, int scale) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(.18f * scale, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(outline);
    }

    private record Key(String value, Style style, int limit, int scale, int ink) {}
    private final LinkedHashMap<Key, Label<T>> cache = new LinkedHashMap<>(64, .75f, true);
    // Tiny, independently tinted rich-text runs should not evict whole lines or chrome.
    private final LinkedHashMap<Key, Label<T>> shortRuns = new LinkedHashMap<>(64, .75f, true);
    private final Function<BufferedImage,T> upload;
    private final Consumer<T> release;
    private final GlyphAtlas<T> atlas;
    private final LinkedHashMap<Key, GlyphAtlas.Run<T>> runs = new LinkedHashMap<>(64, .75f, true);
    private boolean atlasFailed;
    private Font desktop;
    private final java.util.Map<Integer, Float> advances = new java.util.HashMap<>();
    private static final FontRenderContext METRICS = new FontRenderContext(null, true, true);

    private Font current() {
        if (desktop == null) {
            desktop = systemFont();
            LOG.log(System.Logger.Level.INFO, "E33Chat desktop UI font: " + desktop.getFamily());
        }
        return desktop;
    }

    /** Fractional GUI advances are shared by line breaking, rendering and selection. */
    public float advance(int cp, boolean bold) {
        if (Character.isISOControl(cp)) return 0;
        int key = bold ? cp | 0x200000 : cp;
        Float hit = advances.get(key);
        if (hit != null) return hit;
        try {
            if (cp >= 0x2000 && SequenceEmoji.contains(Character.toString(cp))) {
                advances.put(key, (float)Style.BODY.size);
                return Style.BODY.size;
            }
            Font font = editorFace(cp).deriveFont(bold ? Font.BOLD : Font.PLAIN, (float)Style.BODY.size);

            float w = (float)font.getStringBounds(Character.toString(cp), METRICS).getWidth();
            if (advances.size() >= 8192) advances.clear();
            advances.put(key, w);
            return w;
        } catch (RuntimeException | LinkageError | AWTError ex) {
            LOG.log(System.Logger.Level.WARNING, "Desktop metrics unavailable", ex);
            return Style.BODY.size;
        }
    }
    public DesktopLabels(Function<BufferedImage,T> upload, Consumer<T> release) {
        this(upload, release, null);
    }
    public DesktopLabels(Function<BufferedImage,T> upload, Consumer<T> release, GlyphAtlas.Update<T> update) {
        atlas = update == null ? null : new GlyphAtlas<>(upload, update, release, runs::clear);
        this.upload = upload;
        this.release = release;
    }
    public void clear() {
        if (atlas != null) atlas.clear();
        atlasFailed = false;
        cache.values().forEach(label -> release.accept(label.texture()));
        cache.clear();
        shortRuns.values().forEach(label -> release.accept(label.texture()));
        shortRuns.clear();
        advances.clear();
        widths.clear();
        desktop = null;
    }
    private static Font systemFont() {
        Toolkit toolkit = Toolkit.getDefaultToolkit();
        for (String property : new String[]{"win.messagebox.font", "win.menu.font", "gnome.Gtk/FontName"}) {
            Object value = toolkit.getDesktopProperty(property);
            if (value instanceof Font f) return f;
            if (value instanceof String s && !s.isBlank()) return Font.decode(s);
        }
        return new Font(Font.DIALOG, Font.PLAIN, 12);
    }
    private static final class EmojiFonts {
        static final Font[] FACES = java.util.stream.Stream.of("Segoe UI Emoji", "Noto Emoji", "Apple Color Emoji", "Noto Color Emoji", "Segoe UI Symbol")
                .map(name -> new Font(name, Font.PLAIN, 12))
                .filter(face -> !face.getFamily().equalsIgnoreCase(Font.DIALOG))
                .toArray(Font[]::new);
    }

    private static final class ThaiFonts {
        static final Font[] FACES = java.util.stream.Stream.of("Leelawadee UI", "Tahoma", "Noto Sans Thai", "Thonburi")
                .map(name -> new Font(name, Font.PLAIN, 12))
                .toArray(Font[]::new);
    }

    private Font editorFace(int cp) {
        if (current().canDisplay(cp)) return current();
        for (Font face : EmojiFonts.FACES) if (face.canDisplay(cp)) return face;
        if (Character.UnicodeBlock.of(cp) == Character.UnicodeBlock.THAI) {
            for (Font face : ThaiFonts.FACES) if (face.canDisplay(cp)) return face;
        }
        return new Font(Font.DIALOG, Font.PLAIN, Style.EDITOR.size);
    }

    public static boolean composed(String value) { return SequenceEmoji.contains(value); }
    private static String preview(String text) {
        // Bound incoming player previews before shaping, including very long unbroken lines.
        if (text.length() > 512) {
            int[] cuts = BodyLayout.boundaries(text, 512);
            text = text.substring(0, cuts[cuts.length-1]) + "…";
        }
        return text;
    }

    public static int tint(String value, int ink) { return composed(preview(value)) ? ink | 0xffffff : ink; }

    public float editorAdvance(int cp) { return advance(cp, false); }

    private record Measure(String text, Style style) {}
    private final LinkedHashMap<Measure, Integer> widths = new LinkedHashMap<>(128, .75f, true);

    public static int rasterScale(double pixels) {
        return Math.max(1, Math.min(7, (int) Math.ceil(pixels - .0001)));
    }

    public int labelWidth(String text, Style style) {
        if (text.isEmpty()) return 0;
        var key = new Measure(text, style);
        Integer cached = widths.get(key);
        if (cached != null) return cached;
        var font = current().deriveFont(style.bold ? Font.BOLD : Font.PLAIN, (float)style.size);
        int width = 2 + (int)Math.ceil(shape(text, font, METRICS).getAdvance());
        if (widths.size() >= 512) widths.remove(widths.keySet().iterator().next());
        widths.put(key, width);
        return width;
    }

    public double editorCluster(String text) {
        var font = current().deriveFont((float)Style.EDITOR.size);
        return shape(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC), font, METRICS).getAdvance();
    }

    public EditorLine position(EditorLine line) {
        if (line == null || line.start() == line.end() ||
            !java.text.Bidi.requiresBidi(line.text().toCharArray(), line.start(), line.end())) return line;
        String visible = line.text().substring(line.start(), line.end());
        return line.position(shape(visible, current().deriveFont((float)Style.EDITOR.size), METRICS));
    }

    private TextLayout shape(String text, Font font, FontRenderContext context) {
        if (!SequenceEmoji.possible(text) && font.canDisplayUpTo(text) < 0) return new TextLayout(text, font, context);
        var spans = new java.text.AttributedString(text);
        spans.addAttribute(TextAttribute.FONT, font);
        var clusters = SequenceEmoji.CLUSTER.matcher(text);
        while (clusters.find()) {
            int i = clusters.start(), next = clusters.end();
            var emoji = SequenceEmoji.find(clusters.group(), font.getSize2D());
            if (emoji != null) {
                spans.addAttribute(TextAttribute.CHAR_REPLACEMENT, emoji, i, i+1);
                if (next > i+1) spans.addAttribute(TextAttribute.CHAR_REPLACEMENT, SequenceEmoji.REST, i+1, next);
                continue;
            }
            for (; i < next;) {
                int cp = text.codePointAt(i), end = i + Character.charCount(cp);
                if (!font.canDisplay(cp)) spans.addAttribute(TextAttribute.FONT,
                    editorFace(cp).deriveFont(font.getStyle(), font.getSize2D()), i, end);
                i = end;
            }
        }
        return new TextLayout(spans.getIterator(), context);
    }

    static void prepare(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setColor(Color.WHITE);
    }

    public GlyphAtlas.Run<T> run(String text, Style style, int limit, int scale) {
        return run(text, style, limit, scale, 0xffffff);
    }

    public GlyphAtlas.Run<T> run(String text, Style style, int limit, int scale, int ink) {
        return resolve(text, style, limit, scale, true, ink);
    }

    public Label<T> get(String text, Style style, int limit, int scale) {
        var run = resolve(text, style, limit, scale, false, 0xffffff);
        return run == null ? null : new Label<>(run.quads().get(0).texture(), run.width(), run.height());
    }

    private GlyphAtlas.Run<T> single(Label<T> label) {
        return new GlyphAtlas.Run<>(label.width(), label.height(), java.util.List.of(
                new GlyphAtlas.Quad<>(label.texture(), 0, 0, label.width(), label.height(), 0, 0, 1, 1)));
    }

    private GlyphAtlas.Run<T> resolve(String text, Style style, int limit, int scale, boolean useAtlas, int ink) {
        if (text.isBlank() || limit <= 0) return null;
        text = preview(text);
        boolean composed = SequenceEmoji.contains(text);
        Key key = new Key(text, style, limit, scale, composed ? ink & 0xffffff : 0xffffff);
        boolean tiny = (style == Style.BODY || style == Style.STRONG) && text.length() <= 4;
        var entries = tiny ? shortRuns : cache;
        if (useAtlas) {
            var run = runs.get(key);
            if (run != null) return run;
        }
        var hit = entries.get(key);
        if (hit != null) return single(hit);
        text = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFC);
        try {
            current();
            int weight = style.bold ? Font.BOLD : Font.PLAIN;
            if (style == Style.ITALIC || style == Style.BOLD_ITALIC) weight |= Font.ITALIC;
            Font font = desktop.deriveFont(weight, (float)style.size * scale);
            if (style == Style.EMOJI) {
                for (Font face : EmojiFonts.FACES) {
                    if (face.canDisplayUpTo(text) < 0) {
                        font = face.deriveFont((float)style.size * scale);
                        break;
                    }
                }
            }
            FontRenderContext context = new FontRenderContext(null, true, true);
            int available = (limit - 2) * scale;
            TextLayout layout = shape(text, font, context);
            // Emoji are indivisible. Segoe UI Emoji has a wide advance: fit the
            // visible outline, never replace a single glyph with an ellipsis.
            boolean emoji = style == Style.EMOJI;
            if (style == Style.EDITOR && layout.getAdvance() > available && available > 0 && text.matches("\\X")) {
                // A single cluster can exceed a narrow field. Fit the complete shape.
                font = font.deriveFont(font.getSize2D() * available / layout.getAdvance());
                layout = shape(text, font, context);
            } else if (!emoji && layout.getAdvance() > available) {
                int[] cuts = BodyLayout.boundaries(text, text.length());
                float dots = new TextLayout("…", font, context).getAdvance();
                if (dots > available) return null;
                int low = 0, high = cuts.length - 1;
                while (low + 1 < high) {
                    int mid = (low + high) / 2;
                    String cut = text.substring(0, cuts[mid]) + "…";
                    if (shape(cut, font, context).getAdvance() <= available) low = mid;
                    else high = mid;
                }
                text = text.substring(0, cuts[low]) + "…";
                layout = shape(text, font, context);
            }
            int w = emoji ? limit : 2 + (int)Math.ceil(layout.getAdvance() / scale);
            int h = emoji ? limit : 2 + (int)Math.ceil((layout.getAscent()+layout.getDescent()) / scale);
            var metrics = font.getLineMetrics("Hg", context);
            int baseline = Math.round((h / 2) * scale + (metrics.getAscent() - metrics.getDescent()) * .5f);
            // Preserve TextLayout shaping for bidi, combining sequences, emoji and script runs.
            if (useAtlas && atlas != null && !atlasFailed && !emoji && !composed && simple(key.value()) && font.canDisplayUpTo(text) < 0) {
                try {
                    char[] chars = text.toCharArray();
                    GlyphVector line = font.layoutGlyphVector(context, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT);
                    if (line.getNumGlyphs() == chars.length && (line.getLayoutFlags() & GlyphVector.FLAG_HAS_TRANSFORMS) == 0
                            && Math.abs(line.getGlyphPosition(chars.length).getX() - layout.getAdvance()) < .01) {
                        var run = atlas.layout(line, w, h, baseline, scale, style.weight() == 500);
                        if (run != null) {
                            if (runs.size() >= 512) runs.remove(runs.keySet().iterator().next());
                            runs.put(key, run);
                            return run;
                        }
                    }
                } catch (RuntimeException | LinkageError | AWTError ex) {
                    atlasFailed = true;
                    LOG.log(System.Logger.Level.WARNING, "Glyph atlas unavailable; using whole labels", ex);
                    atlas.clear();
                }
            }
            BufferedImage image = new BufferedImage(w*scale, h*scale, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = image.createGraphics();
            try {
                prepare(g);
                g.setColor(new Color(key.ink()));
                // Shaping may have rejected a corrupt pack entry since the initial lookup.
                var icon = emoji && composed ? SequenceEmoji.find(text, available) : null;
                if (icon != null) {
                    icon.draw(g, scale, scale + icon.getAscent());
                } else if (emoji) {
                    Shape shape = layout.getOutline(null);
                    var bounds = shape.getBounds2D();
                    // Bitmap-only emoji faces can advertise a glyph without providing an AWT outline.
                    if (bounds.isEmpty() && desktop.canDisplayUpTo(text) < 0) {
                        shape = new TextLayout(text, desktop.deriveFont(font.getSize2D()), context).getOutline(null);
                        bounds = shape.getBounds2D();
                    }
                    if (bounds.isEmpty() || available <= 0) return null;
                    double factor = available / Math.max(bounds.getWidth(), bounds.getHeight());
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    g.translate(w*scale*.5, h*scale*.5);
                    g.scale(factor, factor);
                    g.translate(-bounds.getCenterX(), -bounds.getCenterY());
                    g.fill(shape);
                } else if (style.weight() == 500 && !composed && simple(text) && font.canDisplayUpTo(text) < 0) {
                    char[] chars = text.toCharArray();
                    var line = font.layoutGlyphVector(context, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT);
                    for (int i = 0; i < line.getNumGlyphs(); i++) {
                        var pos = line.getGlyphPosition(i);
                        var glyph = font.createGlyphVector(context, new int[]{line.getGlyphCode(i)});
                        int x = scale + (int)Math.round(pos.getX());
                        int y = baseline + (int)Math.round(pos.getY());
                        var bounds = glyph.getGlyphPixelBounds(0, context, 0, 0);
                        if (bounds.isEmpty()) continue;
                        bounds.grow(1, 1);
                        g.drawImage(GlyphAtlas.tile(glyph, bounds, scale), x + bounds.x, y + bounds.y, null);
                    }
                } else {
                    layout.draw(g, scale, baseline);
                    if (style.weight() == 500 && !composed) {
                        g.translate(scale, baseline);
                        medium(g, layout.getOutline(null), scale);
                    }
                }
            } finally { g.dispose(); }
            if (entries.size() >= (tiny ? 512 : 192)) {
                release.accept(entries.remove(entries.keySet().iterator().next()).texture());
            }
            Label<T> label = new Label<>(upload.apply(image), w, h);
            entries.put(key, label);
            return single(label);
        } catch (RuntimeException | LinkageError | AWTError ex) {
            LOG.log(System.Logger.Level.WARNING, "Desktop labels unavailable", ex);
            return null;
        }
    }

    private static boolean simple(String text) {
        if (Font.textRequiresLayout(text.toCharArray(), 0, text.length())) return false;
        return text.chars().allMatch(c -> c >= 32 && c <= 126 || c == 0x2026
                || c >= 0x3000 && c <= 0x30ff || c >= 0x3400 && c <= 0x9fff
                || c >= 0xac00 && c <= 0xd7a3 || c >= 0xff01 && c <= 0xffef
                || Character.isLetter(c) && c < 0x530);
    }
}
