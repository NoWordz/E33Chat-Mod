package com.niuqu.e33chat.config;

import java.nio.file.*;
import java.io.IOException;

public final class Announcement {
    public static final java.util.List<String> LINES = java.util.List.of("intro", "ui", "font", "themes", "contacts", "images", "history", "fixes", "changes", "issues", "qq", "space", "atom");

    private static final java.util.List<String> NON_CHINESE_LINES =
            LINES.stream().filter(key -> !key.equals("qq")).toList();

    public static java.util.List<String> lines(String language) {
        return language.startsWith("zh_") ? LINES : NON_CHINESE_LINES;
    }

    public static final java.net.URI SPONSOR_URL = java.net.URI.create("https://afdian.com/a/e33epus");

    public static String sponsorLabel(String language) {
        return switch (language) {
            case "zh_cn" -> "赞助";
            case "zh_tw", "zh_hk" -> "贊助";
            default -> "";
        };
    }

    public static String link(String key) {
        return switch (key) {
            case "changes" -> "https://github.com/NoWordz/E33Chat-Mod/releases";
            case "issues" -> "https://github.com/NoWordz/E33Chat-Mod/issues";
            case "atom" -> "https://www.curseforge.com/minecraft/mc-mods/atomchat";
            default -> null;
        };
    }

    public static java.util.List<String> wrap(String line, int limit, java.util.function.ToIntFunction<String> measure) {
        var result = new java.util.ArrayList<String>();
        while (measure.applyAsInt(line) > limit) {
            int end = 0, space = -1;
            while (end < line.length()) {
                int next = line.offsetByCodePoints(end, 1);
                if (end > 0 && measure.applyAsInt(line.substring(0, next)) > limit) break;
                if (line.charAt(end) == ' ') space = end;
                end = next;
            }
            if (end == line.length()) break;
            if (space > 0 && Character.isLetterOrDigit(line.charAt(end - 1)) && Character.isLetterOrDigit(line.charAt(end))
                    && !Character.isIdeographic(line.charAt(end))) end = space;
            int open = line.indexOf('['), close = line.indexOf(']');
            if (open >= 0 && end > open && end <= close) end = open > 0 ? open : close + 1;
            result.add(line.substring(0, end).stripTrailing());
            line = line.substring(end).stripLeading();
            if (line.isEmpty()) return result;
        }
        result.add(line);
        return result;
    }

    private final Path receipt;
    private final AnnouncementFeed.Edition edition;
    private long start;
    private boolean visible;
    public Announcement(Path receipt) { this(receipt, AnnouncementFeed.BUNDLED); }
    Announcement(Path receipt, AnnouncementFeed.Edition edition) {
        this.receipt = receipt;
        this.edition = edition;
    }
    public long id() { return edition.id(); }
    public String text(String language, String key, String local) {
        return edition.text(language, key, local);
    }
    public boolean read() {
        if (!Files.isRegularFile(receipt)) return false;
        try (var in = Files.newInputStream(receipt)) {
            byte[] data = in.readNBytes(20);
            if (data.length == 0) return id() == 0;
            return Long.parseLong(new String(data, java.nio.charset.StandardCharsets.US_ASCII)) >= id();
        } catch (IOException | NumberFormatException e) {
            System.getLogger(Announcement.class.getName()).log(System.Logger.Level.WARNING, "Cannot read announcement receipt", e);
            return false;
        }
    }
    public void shown(long now) {
        if (!visible) { visible = true; start = now; }
    }
    public int remaining(long now) {
        return visible ? (int)Math.max(0, 5 - (now - start) / 1000) : 5;
    }
    public boolean confirm(long now) throws IOException {
        if (remaining(now) != 0) return false;
        if (!read()) save(receipt, Long.toString(id()).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        return true;
    }

    static void save(Path file, byte[] data) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "announcement-", ".tmp");
        try {
            Files.write(temp, data);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
