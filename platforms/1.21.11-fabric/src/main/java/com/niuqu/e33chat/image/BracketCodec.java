package com.niuqu.e33chat.image;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.text.MutableText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Parses image bracket codes out of chat content.
 *
 * Two wire tags are accepted so the mod interoperates with both ecosystems:
 *   [[CICode,url=...,name=...]]        (ChatImage)
 *   [[ChatUpgrade,url=...,name=...,type=...]]  (third-party rich-message mod; type=image assumed)
 *
 * {@link #strip(Text)} removes the bracket blocks from the styled component
 * tree (keeping the surrounding styles) and returns the extracted image refs.
 * {@link #extractFromHover(Text)} recovers image URLs from legacy history
 * lines that were stored as ChatImage-converted components (green "[Image]"
 * text carrying a show_chatimage hover event) before 2.3.10.
 */
public final class BracketCodec {
    /** [tag,attrs] — attribute values may be URL-encoded, commas are not quoted. */
    private static final Pattern BRACKET = Pattern.compile(
        "\\[\\[(ChatUpgrade|CICode|E33Emote),([^\\]]+)\\]\\]", Pattern.CASE_INSENSITIVE);

    public record ImageRef(String url, String name, boolean emote) {
        public ImageRef(String url, String name) { this(url, name, false); }
    }

    /** A text block before each image, followed by the trailing text block. */
    public record ParseResult(Text textWithoutImages, List<ImageRef> images, List<Text> blocks) {
        public ParseResult(Text text, List<ImageRef> images) {
            this(text, images, legacyBlocks(text, images.size()));
        }
        private static List<Text> legacyBlocks(Text text, int count) {
            var blocks = new ArrayList<Text>();
            blocks.add(text);
            for (int i = 0; i < count; i++) blocks.add(Text.empty());
            return blocks;
        }
    }

    private BracketCodec() {}

    public static ParseResult parse(Text text) {
        return decode(text, null);
    }

    /** Match the resolved string, then slice the original styled runs at the same offsets. */
    private static ParseResult decode(Text text, Text placeholder) {
        if (text == null) return new ParseResult(null, List.of());
        var matcher = BRACKET.matcher(text.getString());
        if (!matcher.find()) return new ParseResult(text, List.of());
        var images = new ArrayList<ImageRef>();
        var blocks = new ArrayList<Text>();
        var result = Text.empty();
        class Cursor {
            int offset;
            boolean matched = true;
            MutableText block = Text.empty();

            void append(Style style, String part) {
                int end = offset + part.length();
                int pos = offset;
                while (pos < end) {
                    if (!matched || pos < matcher.start()) {
                        int stop = matched ? Math.min(end, matcher.start()) : end;
                        block.append(Text.literal(part.substring(pos - offset, stop - offset)).fillStyle(style));
                        pos = stop;
                    } else {
                        pos = Math.min(end, matcher.end());
                        if (pos < matcher.end()) break;
                        var ref = parseAttrs(matcher.group(2), matcher.group(1));
                        if (placeholder != null) block.append(placeholder.copy().fillStyle(style));
                        else if (ref != null) {
                            images.add(ref);
                            blocks.add(block);
                            result.append(block);
                            block = Text.empty();
                        }
                        matched = matcher.find();
                    }
                }
                offset = end;
            }
        }
        var cursor = new Cursor();
        text.visit((style, part) -> {
            cursor.append(style, part);
            return Optional.empty();
        }, Style.EMPTY);
        blocks.add(cursor.block);
        result.append(cursor.block);
        return new ParseResult(result, List.copyOf(images), List.copyOf(blocks));
    }

    /**
     * Bubble-side entry: strips bracket codes (new format) or ChatImage hover
     * components (legacy history) and returns the image refs to render.
     */
    public static ParseResult parseOrExtract(Text text) {
        ParseResult r = parse(text);
        if (!r.images().isEmpty() || text == null) return r;
        List<ImageRef> refs = extractFromHover(text);
        if (refs.isEmpty()) refs = extractFromShowTextHover(text);
        if (refs.isEmpty()) return r;
        MutableText out = Text.empty();
        text.visit((style, part) -> {
            net.minecraft.text.HoverEvent hover = style.getHoverEvent();
            if (hover != null && (isChatImageHover(hover) || isEasyBotCICodeHover(hover))) {
                return Optional.empty(); // drop the [Image]/summary placeholder text
            }
            out.append(Text.literal(part).fillStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        return new ParseResult(out, refs);
    }

    /**
     * Replaces every bracket image code with a plain-text placeholder
     * ("[图片]"/"[Image]") while keeping the surrounding styles. Used when
     * image receiving is disabled — no download is ever triggered.
     */
    public static Text toPlaceholderText(Text text) {
        if (text == null) return null;
        Text placeholder = Text.translatable("e33chat.image.placeholder")
            .formatted(Formatting.GREEN);
        return decode(text, placeholder).textWithoutImages();
    }

    public static String preview(String text, String placeholder) {
        if (!text.contains("[[")) return text;
        Matcher matcher = BRACKET.matcher(text);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            if (parseAttrs(matcher.group(2), matcher.group(1)) != null)
                matcher.appendReplacement(result, Matcher.quoteReplacement(placeholder));
        }
        return matcher.appendTail(result).toString();
    }

    private static ImageRef parseAttrs(String attrs, String tag) {
        String url = null;
        String name = null;
        String type = null;
        for (String kv : attrs.split(",")) {
            int eq = kv.indexOf('=');
            if (eq <= 0) continue;
            String key = kv.substring(0, eq).trim().toLowerCase();
            String val = kv.substring(eq + 1).trim();
            if (val.isEmpty()) continue;
            switch (key) {
                case "url" -> url = val;
                case "name" -> name = val;
                case "type" -> type = val;
                default -> { }
            }
        }
        if (url == null || url.isBlank()) return null;
        // Only images are rendered as cards; audio/video refs stay stripped
        // (their text is dropped so the raw bracket never shows).
        if (type != null && !type.equalsIgnoreCase("image")) return null;
        // E33Emote is e33chat's own bubble-less emote code; older e33chat
        // builds / other mods see the raw text, ChatImage ignores it.
        return new ImageRef(url, name, tag.equalsIgnoreCase("E33Emote"));
    }

    /**
     * Recovers image URLs from ChatImage-converted components: green
     * "[Image]" text whose style carries a show_chatimage hover event whose
     * custom value is a JSON object like {"url":...,"name":...}.
     */
    public static List<ImageRef> extractFromHover(Text text) {
        if (text == null) return List.of();
        List<ImageRef> out = new ArrayList<>();
        text.visit((style, part) -> {
            net.minecraft.text.HoverEvent hover = style.getHoverEvent();
            if (hover != null && isChatImageHover(hover)) {
                String url = readUrlFromHover(hover);
                if (url != null && !url.isBlank()) {
                    out.add(new ImageRef(url, null));
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    /**
     * Recovers image URLs from EasyBot's relay format: the visible summary run
     * (e.g. "[图片]") carries a normal SHOW_TEXT hover whose tooltip text is the
     * {@code [[CICode,url=...,name=...]]} bracket. ChatImage understands this
     * format; E33Chat now does too.
     */
    public static List<ImageRef> extractFromShowTextHover(Text text) {
        if (text == null) return List.of();
        List<ImageRef> out = new ArrayList<>();
        text.visit((style, part) -> {
            net.minecraft.text.HoverEvent hover = style.getHoverEvent();
            if (hover != null && isEasyBotCICodeHover(hover)) {
                String tooltip = hoverText(hover);
                if (tooltip != null) {
                    Matcher m = BRACKET.matcher(tooltip);
                    while (m.find()) {
                        ImageRef ref = parseAttrs(m.group(2), m.group(1));
                        if (ref != null) out.add(ref);
                    }
                }
            }
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    private static boolean isEasyBotCICodeHover(net.minecraft.text.HoverEvent hover) {
        try {
            if (!(hover instanceof net.minecraft.text.HoverEvent.ShowText)) return false;
            String tooltip = hoverText(hover);
            return tooltip != null && BRACKET.matcher(tooltip).find();
        } catch (Throwable t) {
            com.mojang.logging.LogUtils.getLogger().warn("[e33chat] Failed to read image tooltip", t);
            return false;
        }
    }

    private static String hoverText(net.minecraft.text.HoverEvent hover) {
        return hover instanceof net.minecraft.text.HoverEvent.ShowText text ? text.value().getString() : null;
    }

    private static Object payload(net.minecraft.text.HoverEvent hover) {
        if (hover instanceof net.minecraft.text.HoverEvent.ShowText text) return text.value();
        if (hover instanceof net.minecraft.text.HoverEvent.ShowItem item) return item.item();
        if (hover instanceof net.minecraft.text.HoverEvent.ShowEntity entity) return entity.entity();
        return net.minecraft.text.HoverEvent.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, hover)
                .result().orElse(null);
    }

    private static boolean isChatImageHover(net.minecraft.text.HoverEvent hover) {
        try {
            if (String.valueOf(hover.getAction()).toLowerCase(java.util.Locale.ROOT).contains("chatimage")) return true;
            // Some ChatImage builds ship an Action whose toString() is not the
            // action id — fall back to the payload's class name.
            Object value = payload(hover);
            return value != null
                && value.getClass().getName().toLowerCase(java.util.Locale.ROOT).contains("chatimage");
        } catch (Throwable t) {
            return false;
        }
    }

    private static String readUrlFromHover(net.minecraft.text.HoverEvent hover) {
        try {
            Object value = payload(hover);
            // Custom actions carry whatever their codec decoded. ChatImage's
            // show_chatimage payload has been, across versions, a JSON object
            // {"url":...}, a plain code string, or (0.13+) a ChatImageCode
            // object whose toString() is the original "[[CICode,url=...]]".
            if (value instanceof com.google.gson.JsonElement je) {
                if (je.isJsonObject() && je.getAsJsonObject().has("url")
                        && je.getAsJsonObject().get("url").isJsonPrimitive()) {
                    return normalizeUrl(je.getAsJsonObject().get("url").getAsString());
                }
                if (je.isJsonPrimitive() && je.getAsJsonPrimitive().isString()) {
                    return normalizeUrl(je.getAsString());
                }
            } else if (value instanceof String s) {
                return normalizeUrl(s);
            } else if (value != null) {
                return normalizeUrl(String.valueOf(value));
            }
        } catch (Throwable t) {
            return null;
        }
        return null;
    }

    /** Accepts a bare http(s) URL, a "[[CICode,...]]" code, or a wrapper around either. */
    static String normalizeUrl(String s) {
        if (s == null || s.isBlank()) return null;
        String fromCode = urlFromCodeText(s);
        if (fromCode != null) return fromCode;
        String trimmed = s.trim();
        String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
        return (lower.startsWith("http://") || lower.startsWith("https://")) ? trimmed : null;
    }

    /** Pulls the first image URL back out of a "[[CICode,...]]" code string. */
    static String urlFromCodeText(String s) {
        if (s == null || s.isEmpty()) return null;
        Matcher m = BRACKET.matcher(s);
        while (m.find()) {
            ImageRef ref = parseAttrs(m.group(2), m.group(1));
            if (ref != null) return ref.url();
        }
        return null;
    }
}
