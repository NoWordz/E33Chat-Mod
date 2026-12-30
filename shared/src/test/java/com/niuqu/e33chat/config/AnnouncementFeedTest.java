package com.niuqu.e33chat.config;

import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class AnnouncementFeedTest {
    @TempDir Path game;

    @Test void remoteEditionReopensAfterLegacyReceiptAndIgnoresOlderEditions() throws Exception {
        var assets = new ClientAssets(game);
        Files.createDirectories(assets.root());
        Files.createFile(assets.receipt());
        var feed = new AnnouncementFeed(assets);
        assertTrue(feed.notice().read());
        var lines = java.util.Collections.nCopies(8, "Announcement");
        var json = new com.google.gson.Gson().toJson(java.util.Map.of("id", 2, "zh_cn", lines, "en_us", lines));
        Files.writeString(assets.root().resolve("announcement.json"), json);
        var cached = new AnnouncementFeed(assets);
        cached.loadCache();
        var notice = cached.notice();
        assertFalse(notice.read());
        assertEquals("Announcement", notice.text("en_us", "intro", "local"));
        assertEquals("local", notice.text("en_us", "changes", "local"));
        notice.shown(1000);
        assertTrue(notice.confirm(6000));
        assertTrue(cached.notice().read());
        assertTrue(feed.notice().read());
    }

    @Test void invalidCacheKeepsBundledText() throws Exception {
        var assets = new ClientAssets(game);
        Files.createDirectories(assets.root());
        Files.writeString(assets.root().resolve("announcement.json"), "{\"id\":3,\"zh_cn\":[]}");
        var feed = new AnnouncementFeed(assets);
        feed.loadCache();
        assertEquals(0, feed.notice().id());
        assertEquals("local", feed.notice().text("zh_cn", "intro", "local"));
    }
}
