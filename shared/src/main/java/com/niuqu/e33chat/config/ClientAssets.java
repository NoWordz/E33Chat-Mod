package com.niuqu.e33chat.config;

import java.io.IOException;
import java.nio.file.*;
import java.util.Locale;

public record ClientAssets(Path game) {
    private static final System.Logger LOG = System.getLogger(ClientAssets.class.getName());
    public Path root() { return game.resolve("e33chat"); }
    public Path receipt() { return root().resolve("announcement-read"); }
    public Path emotes() { return root().resolve("emotes"); }

    public void migrateEmotes(Path config) {
        Path old = config.resolve("e33chat/emotes");
        if (!Files.isDirectory(old, LinkOption.NOFOLLOW_LINKS)) return;
        try (var files = Files.newDirectoryStream(old)) {
            Files.createDirectories(emotes());
            for (Path file : files) {
                if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || !image(file)) continue;
                try {
                    Path target = emotes().resolve(file.getFileName());
                    for (int i = 1; Files.exists(target, LinkOption.NOFOLLOW_LINKS); i++)
                        target = emotes().resolve(i + "-" + file.getFileName());
                    Files.move(file, target);
                } catch (IOException e) { LOG.log(System.Logger.Level.WARNING, "Cannot migrate " + file, e); }
            }
        } catch (IOException e) { LOG.log(System.Logger.Level.WARNING, "Cannot read " + old, e); }
    }

    private static boolean image(Path file) {
        return file.getFileName().toString().toLowerCase(Locale.ROOT).matches(".+\\.(png|jpe?g|gif|webp|bmp)");
    }

    public String wallpaper(String value) {
        if (value == null || value.isBlank()) return value;
        try {
            Path path = Path.of(value);
            if (!path.isAbsolute() && path.normalize().startsWith("..")) return value;
            Path source = game.resolve(path).normalize();
            Path dir = root().resolve("wallpapers");
            if (!Files.isRegularFile(source) || !image(source)) return value;
            Files.createDirectories(dir);
            Path target = dir.resolve(source.getFileName());
            for (int i = 1; Files.exists(target); i++) {
                if (Files.isSameFile(source, target) || Files.mismatch(source, target) == -1)
                    return relative(target);
                target = dir.resolve(i + "-" + source.getFileName());
            }
            Path temp = Files.createTempFile(dir, "import-", ".tmp");
            try {
                Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temp, target);
            } finally { Files.deleteIfExists(temp); }
            return relative(target);
        } catch (IOException | InvalidPathException e) {
            LOG.log(System.Logger.Level.WARNING, "Keeping original wallpaper path: " + value, e);
            return value;
        }
    }

    private String relative(Path path) { return game.relativize(path).toString().replace(java.io.File.separatorChar, '/'); }
}
