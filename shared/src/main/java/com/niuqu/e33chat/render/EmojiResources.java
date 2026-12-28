package com.niuqu.e33chat.render;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** Index optional Modern UI resource-pack entries; decode on demand on the render thread. */
public final class EmojiResources {
    @FunctionalInterface public interface Source { InputStream open() throws IOException; }
    private static final Pattern NAME = Pattern.compile("emoji/[0-9a-f]{4,6}(?:_[0-9a-f]{4,6}){0,31}[.]png");
    private final Map<String, Source> images = new HashMap<>();

    public void add(String path, Source source) {
        if (!NAME.matcher(path).matches()) return;
        var key = new StringBuilder();
        for (String part : path.substring(6, path.length()-4).split("_")) {
            int cp = Integer.parseInt(part, 16);
            if (!Character.isValidCodePoint(cp) || cp >= 0xd800 && cp <= 0xdfff) return;
            if (cp != 0xfe0f) key.appendCodePoint(cp);
        }
        images.put(key.toString(), source);
    }

    public void apply() {
        SequenceEmoji.reload(images);
    }
}
