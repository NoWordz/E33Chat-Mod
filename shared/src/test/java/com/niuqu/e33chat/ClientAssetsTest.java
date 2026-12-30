package com.niuqu.e33chat;

import com.niuqu.e33chat.config.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ClientAssetsTest {
    @TempDir Path game;

    @Test void sponsorFollowsSelectedLanguage() {
        assertEquals("赞助", Announcement.sponsorLabel("zh_cn"));
        assertEquals("贊助", Announcement.sponsorLabel("zh_tw"));
        assertEquals("贊助", Announcement.sponsorLabel("zh_hk"));
        assertEquals("", Announcement.sponsorLabel("en_us"));
        assertEquals("", Announcement.sponsorLabel("ja_jp"));
        assertEquals("https://afdian.com/a/e33epus", Announcement.SPONSOR_URL.toString());
    }

    @Test void qqIsChineseOnlyAndAtomChatStaysLast() {
        for (String language : java.util.List.of("zh_cn", "zh_tw", "zh_hk")) {
            assertEquals(Announcement.LINES, Announcement.lines(language));
        }
        for (String language : java.util.List.of("en_us", "ja_jp")) {
            var expected = new java.util.ArrayList<>(Announcement.LINES);
            assertTrue(expected.remove("qq"));
            assertEquals(expected, Announcement.lines(language));
            assertEquals("atom", expected.get(expected.size() - 1));
        }
    }

    @Test void announcementKeepsWordsAndFeedbackLinksTogether() {
        assertEquals(java.util.List.of("Found a bug?", "[Send feedback]"),
                Announcement.wrap("Found a bug? [Send feedback]", 16, String::length));
        assertEquals(java.util.List.of("More", "options", "soon"),
                Announcement.wrap("More options soon", 8, String::length));
        assertEquals(java.util.List.of("中文", "公告"), Announcement.wrap("中文公告", 2, String::length));
        assertEquals(3, Announcement.LINES.stream().filter(k -> Announcement.link(k) != null).count());
    }

    @Test void receiptOnlyAfterVisibleFiveSeconds() throws Exception {
        Path file = new ClientAssets(game).receipt();
        var notice = new Announcement(file);
        assertFalse(notice.confirm(10000));
        notice.shown(10000);
        notice.shown(13000);
        assertEquals(1, notice.remaining(14999));
        assertFalse(notice.confirm(14999));
        assertFalse(Files.exists(file));
        assertTrue(notice.confirm(15000));
        assertTrue(new Announcement(file).read());
    }

    @Test void migrationKeepsBothVersionsAndIgnoresUnrelatedFiles() throws Exception {
        var a = new ClientAssets(game);
        Path old = Files.createDirectories(game.resolve("config/e33chat/emotes"));
        Files.writeString(old.resolve("a.png"), "old");
        Files.writeString(old.resolve("notes.txt"), "notes");
        Files.writeString(Files.createDirectories(a.emotes()).resolve("a.png"), "new");
        a.migrateEmotes(game.resolve("config"));
        a.migrateEmotes(game.resolve("config"));
        assertEquals("old", Files.readString(a.emotes().resolve("1-a.png")));
        assertEquals("new", Files.readString(a.emotes().resolve("a.png")));
        assertTrue(Files.exists(old.resolve("notes.txt")));
    }

    @Test void wallpaperIsPortableAndDoesNotOverwrite() throws Exception {
        var a = new ClientAssets(game);
        Path src = Files.writeString(game.resolve("a.png"), "first");
        String first = a.wallpaper(src.toString());
        assertEquals("e33chat/wallpapers/a.png", first);
        Files.writeString(src, "second");
        String second = a.wallpaper("a.png");
        assertNotEquals(first, second);
        assertEquals(second, a.wallpaper(src.toString()));
        assertEquals("first", Files.readString(game.resolve(first)));
        assertEquals("second", Files.readString(src));
    }
}
