package com.niuqu.e33chat.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class AnnouncementFeed {
    private static final System.Logger LOG = System.getLogger(AnnouncementFeed.class.getName());
    private static final URI URL = URI.create("https://nowordz.github.io/E33Chat-Mod/announcement.json");
    private static final int LIMIT = 16 * 1024;
    private static final long INTERVAL = TimeUnit.MINUTES.toNanos(15);

    record Edition(long id, List<String> chinese, List<String> english) {
        String text(String language, String key, String local) {
            int index = Announcement.LINES.indexOf(key);
            if (index < 0 || index >= chinese.size()) return local;
            return (language.startsWith("zh_") ? chinese : english).get(index);
        }
    }

    static final Edition BUNDLED = new Edition(0, List.of(), List.of());
    private final Path receipt;
    private final Path cache;
    private volatile Edition current = BUNDLED;
    private volatile boolean loading;
    private long lastRequest;

    public AnnouncementFeed(ClientAssets assets) {
        receipt = assets.receipt();
        cache = assets.root().resolve("announcement.json");
    }

    public void refresh() {
        long now = System.nanoTime();
        if (loading || (lastRequest != 0 && now - lastRequest < INTERVAL)) return;
        lastRequest = now;
        loading = true;
        CompletableFuture.runAsync(this::load).whenComplete((unused, error) -> {
            if (error != null) LOG.log(System.Logger.Level.WARNING, "Announcement refresh failed", error);
            loading = false;
        });
    }

    public boolean loading() { return loading; }
    public Announcement notice() { return new Announcement(receipt, current); }

    void loadCache() {
        if (current.id() == 0 && Files.isRegularFile(cache)) {
            try (var in = Files.newInputStream(cache)) {
                current = parse(read(in));
            } catch (IOException | RuntimeException e) {
                LOG.log(System.Logger.Level.WARNING, "Invalid announcement cache", e);
            }
        }
    }

    private void load() {
        loadCache();
        try {
            byte[] bytes = download();
            Edition remote = parse(bytes);
            if (remote.id() <= current.id()) return;
            current = remote;
            Announcement.save(cache, bytes);
            LOG.log(System.Logger.Level.INFO, "Received E33Chat announcement " + remote.id());
        } catch (IOException | RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING, "Using announcement " + current.id() + " after refresh failed", e);
        }
    }

    private static byte[] download() throws IOException {
        var connection = (HttpURLConnection) URL.toURL().openConnection();
        connection.setConnectTimeout(4000);
        connection.setReadTimeout(4000);
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        try {
            int status = connection.getResponseCode();
            if (status != 200) throw new IOException("HTTP " + status);
            try (var in = connection.getInputStream()) {
                return read(in);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        byte[] data = in.readNBytes(LIMIT + 1);
        if (data.length > LIMIT) throw new IOException("Announcement exceeds 16 KiB");
        return data;
    }

    static Edition parse(byte[] data) throws IOException {
        var json = JsonParser.parseString(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString()).getAsJsonObject();
        var id = json.getAsJsonPrimitive("id");
        if (id == null || !id.isNumber() || !id.getAsString().matches("[1-9][0-9]{0,17}"))
            throw new IOException("Invalid announcement ID");
        return new Edition(id.getAsLong(), lines(json, "zh_cn"), lines(json, "en_us"));
    }

    private static List<String> lines(JsonObject json, String language) throws IOException {
        var values = json.getAsJsonArray(language);
        if (values == null || values.size() != Announcement.LINES.indexOf("changes"))
            throw new IOException("Invalid announcement length for " + language);
        var result = new ArrayList<String>();
        for (var value : values) {
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                throw new IOException("Expected announcement text");
            String line = value.getAsString();
            if (line.isBlank() || line.length() > 400 || line.codePoints().anyMatch(Character::isISOControl))
                throw new IOException("Invalid announcement text");
            result.add(line);
        }
        return List.copyOf(result);
    }
}
