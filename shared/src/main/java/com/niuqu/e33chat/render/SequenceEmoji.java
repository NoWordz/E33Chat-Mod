package com.niuqu.e33chat.render;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.GraphicAttribute;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/** Inline images retain the original UTF-16 indices for editing and selection. */
final class SequenceEmoji extends GraphicAttribute {
    static final Pattern CLUSTER = Pattern.compile("\\X");
    private static final System.Logger LOG = System.getLogger(SequenceEmoji.class.getName());
    private static final Map<String, BufferedImage> CACHE = new LinkedHashMap<>(64, .75f, true);
    static final SequenceEmoji REST = new SequenceEmoji(null, 0);
    private final BufferedImage image;
    private final float size;

    private SequenceEmoji(BufferedImage image, float size) {
        super(ROMAN_BASELINE);
        this.image = image;
        this.size = size;
    }

    private static Map<String, EmojiResources.Source> overrides = Map.of();
    private static final Set<String> failed = new HashSet<>();

    static void reload(Map<String, EmojiResources.Source> resources) {
        overrides = Map.copyOf(resources);
        CACHE.clear();
        failed.clear();
    }

    static boolean possible(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch >= 0x2000 && ch <= 0x2bff || ch == 0xfe0f || ch >= 0xd83c && ch <= 0xd83e) return true;
        }
        return false;
    }

    private static String key(String cluster) {
        if (!possible(cluster)) return null;
        String base = cluster.replace("\ufe0f", "");
        if (base.isEmpty() || failed.contains(base) || !overrides.containsKey(base)) return null;
        int first = base.codePointAt(0);
        // Keep bare digits, punctuation and text-presentation symbols as text.
        return first >= 0x1f000 || base.length() > 1 || cluster.contains("\ufe0f")
                || isPictograph(first) ? base : null;
    }

    private static boolean isPictograph(int cp) {
        return cp >= 0x2600 && cp <= 0x27bf || cp >= 0x2b50 && cp <= 0x2b55
                || cp == 0x231a || cp == 0x231b || cp >= 0x23e9 && cp <= 0x23fa;
    }

    static boolean contains(String text) {
        if (!possible(text)) return false;
        var it = CLUSTER.matcher(text);
        while (it.find()) if (key(it.group()) != null) return true;
        return false;
    }

    private static BufferedImage decode(InputStream stream) throws IOException {
        try (stream; var input = new javax.imageio.stream.MemoryCacheImageInputStream(stream)) {
            var readers = ImageIO.getImageReadersByFormatName("png");
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int side = reader.getWidth(0);
                if (side < 1 || side > 512 || reader.getHeight(0) != side)
                    throw new IOException("Expected square emoji up to 512px");
                return reader.read(0);
            } finally { reader.dispose(); }
        }
    }

    static SequenceEmoji find(String cluster, float size) {
        String key = key(cluster);
        if (key == null) return null;
        var image = CACHE.get(key);
        if (image == null) {
            try {
                image = decode(overrides.get(key).open());
                if (CACHE.size() >= 128) CACHE.remove(CACHE.keySet().iterator().next());
                CACHE.put(key, image);
            } catch (IOException | IllegalArgumentException ex) {
                failed.add(key);
                LOG.log(System.Logger.Level.WARNING, "Invalid Modern UI emoji, using font for " + key, ex);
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
