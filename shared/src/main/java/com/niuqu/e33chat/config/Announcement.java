package com.niuqu.e33chat.config;

import java.nio.file.*;
import java.io.IOException;

public final class Announcement {
    public static final java.util.List<String> LINES = java.util.List.of("intro", "ui", "font", "themes", "changes", "issues", "qq", "space", "atom");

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
    private long start;
    private boolean visible;
    public Announcement(Path receipt) { this.receipt = receipt; }
    public boolean read() { return Files.isRegularFile(receipt); }
    public void shown(long now) {
        if (!visible) { visible = true; start = now; }
    }
    public int remaining(long now) {
        return visible ? (int)Math.max(0, 5 - (now - start) / 1000) : 5;
    }
    public boolean confirm(long now) throws IOException {
        if (remaining(now) != 0) return false;
        Files.createDirectories(receipt.getParent());
        if (!read()) Files.createFile(receipt);
        return true;
    }
}
