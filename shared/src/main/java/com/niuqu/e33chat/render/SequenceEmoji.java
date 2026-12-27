package com.niuqu.e33chat.render;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GraphicAttribute;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;

/** Inline images retain the original UTF-16 indices for editing and selection. */
final class SequenceEmoji extends GraphicAttribute {
    static final Pattern CLUSTER = Pattern.compile("\\X");
    private static final System.Logger LOG = System.getLogger(SequenceEmoji.class.getName());
    private static final class Holder { static final Map<String, byte[]> DATA = load(); }
    private static final Map<String, BufferedImage> CACHE = new LinkedHashMap<>(64, .75f, true);
    static final SequenceEmoji REST = new SequenceEmoji(null, 0);
    private final BufferedImage image;
    private final float size;

    private SequenceEmoji(BufferedImage image, float size) {
        super(ROMAN_BASELINE);
        this.image = image;
        this.size = size;
    }

    private static Map<String, byte[]> load() {
        var result = new HashMap<String, byte[]>();
        try (var stream = SequenceEmoji.class.getResourceAsStream("sequences.zip")) {
            if (stream == null) throw new FileNotFoundException("sequences.zip");
            try (var zip = new ZipInputStream(stream)) {
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    var key = new StringBuilder();
                    for (String part : entry.getName().split("-")) key.appendCodePoint(Integer.parseInt(part, 16));
                    result.put(key.toString(), zip.readAllBytes());
                }
            }
        } catch (IOException ex) {
            LOG.log(System.Logger.Level.WARNING, "Emoji sequences unavailable; using system fonts", ex);
        }
        return result;
    }

    static boolean possible(String text) {
        return text.indexOf('\u200d') >= 0 || text.indexOf('\u20e3') >= 0 || text.indexOf('\ud83c') >= 0 || text.indexOf('\udb40') >= 0;
    }

    static boolean contains(String text) {
        if (!possible(text)) return false;
        var it = CLUSTER.matcher(text);
        while (it.find()) if (it.end()-it.start() > 1 && Holder.DATA.containsKey(it.group().replace("\ufe0f", ""))) return true;
        return false;
    }

    static synchronized SequenceEmoji find(String cluster, float size) {
        String key = cluster.replace("\ufe0f", "");
        var bytes = Holder.DATA.get(key);
        if (bytes == null) return null;
        var image = CACHE.get(key);
        if (image == null) {
            try {
                image = ImageIO.read(new ByteArrayInputStream(bytes));
                if (image == null) throw new IOException("Invalid emoji image");
                if (CACHE.size() >= 128) CACHE.remove(CACHE.keySet().iterator().next());
                CACHE.put(key, image);
            } catch (IOException ex) {
                LOG.log(System.Logger.Level.WARNING, "Cannot decode emoji " + key, ex);
                return null;
            }
        }
        return new SequenceEmoji(image, size);
    }

    public float getAscent() { return size * .85f; }
    public float getDescent() { return size - getAscent(); }
    public float getAdvance() { return size; }
    public void draw(Graphics2D g, float x, float y) {
        if (image == null) return;
        int side = Math.round(size);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(image, Math.round(x), Math.round(y-getAscent()), side, side, null);
    }
}
