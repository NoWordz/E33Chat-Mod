package com.niuqu.e33chat.config;

import com.niuqu.e33chat.render.*;
import com.niuqu.e33chat.render.DesktopLabels.Style;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.text.Text;
import java.util.ArrayList;
import java.util.List;

public final class AnnouncementScreen extends EcScreen {
    private static AnnouncementFeed feed;
    private static long checkedId = -1;

    private static AnnouncementFeed feed(MinecraftClient mc) {
        if (feed == null) {
            var assets = new ClientAssets(mc.runDirectory.toPath());
            feed = new AnnouncementFeed(assets);
        }
        feed.refresh();
        return feed;
    }
    private final Screen parent;
    private final Announcement notice;
    private final List<Row> rows = new ArrayList<>();
    private int pressedLink = -1;
    private record Row(String text, String link, String suffix, String url, int offset, int length) {
        static Row of(String key, String line) {
            String url = Announcement.link(key);
            if (url == null || line.indexOf('[') < 0 || line.indexOf(']') <= line.indexOf('[')) return new Row(line, "", "", null, 0, 0);
            int a = line.indexOf('['), b = line.indexOf(']');
            String prefix = line.substring(0,a), label = line.substring(a+1,b);
            return new Row(prefix, label, line.substring(b+1), url,
                    UiLabel.labelWidth(prefix, Style.LABEL), UiLabel.labelWidth(label, Style.LABEL));
        }
    }
    private int x, y, w, h, scroll, capacity;
    private boolean failed, armed;

    public static void open(Screen parent) {
        var mc = MinecraftClient.getInstance();
        mc.setScreen(new AnnouncementScreen(parent, feed(mc).notice()));
    }

    public static void check(MinecraftClient mc) {
        if (mc.getOverlay() != null) return;
        if (!migrated && mc.currentScreen instanceof TitleScreen) {
            migrate(mc);
            migrated = true;
            feed(mc);
        }
        if (!(mc.currentScreen instanceof com.niuqu.e33chat.ChatBubbleScreen chat)) return;
        if (!migrated) {
            migrate(mc);
            migrated = true;
        }
        var source = feed(mc);
        if (source.loading()) return;
        var notice = source.notice();
        if (checkedId == notice.id()) return;
        checkedId = notice.id();
        if (!notice.read()) mc.setScreen(new AnnouncementScreen(chat, notice));
    }

    private static boolean migrated;

    private static void migrate(MinecraftClient mc) {
        var assets = new ClientAssets(mc.runDirectory.toPath());
        assets.migrateEmotes(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir());
        var config = com.niuqu.e33chat.ChatBubbleClientSetup.config();
        String path = assets.wallpaper(config.panelBgImage());
        if (!java.util.Objects.equals(path, config.panelBgImage()))
            com.niuqu.e33chat.ChatBubbleClientSetup.saveConfig(config.withPanelBgImage(path));
    }

    private AnnouncementScreen(Screen parent, Announcement notice) {
        super(Text.translatable("e33chat.announcement.title"));
        this.parent = parent;
        this.notice = notice;
    }

    @Override protected void layoutScreen() {
        w = Math.min(410, width - 16);
        x = (width - w) / 2;
        rows.clear();
        pressedLink = -1;
        armed = false;
        armedAction = null;
        String language = client.getLanguageManager().getLanguage();
        for (String key : Announcement.lines(language)) {
            String text = key.equals("space") ? "" : Text.translatable("e33chat.announcement." + key).getString();
            text = notice.text(language, key, text);
            for (String line : Announcement.wrap(text, w - 36, value -> UiLabel.labelWidth(value, Style.LABEL)))
                rows.add(Row.of(key, line));
        }
        capacity = Math.min(rows.size(), Math.max(1, (height - 86) / 15));
        h = 70 + capacity * 15;
        y = (height - h) / 2;
        scroll = Math.min(scroll, rows.size() - capacity);
    }

    private static long now() { return System.nanoTime() / 1_000_000L; }
    private String sponsorLabel() {
        return Announcement.sponsorLabel(client.getLanguageManager().getLanguage());
    }

    private boolean overSponsor(double mx, double my) {
        return !sponsorLabel().isEmpty() && mx >= x+6 && mx < x+102 && my >= y+h-26 && my < y+h-6;
    }

    private boolean over(double mx, double my) {
        return mx >= x+w-102 && mx < x+w-6 && my >= y+h-26 && my < y+h-6;
    }
    private int row(double mx, double my) {
        int i = (int)Math.floor((my-y-32)/15);
        if (i < 0 || i >= capacity) return -1;
        Row r = rows.get(i+scroll);
        double dx = mx - x - 18 - r.offset;
        return dx >= 0 && dx < r.length ? i+scroll : -1;
    }

    @Override protected boolean slidesIn() { return true; }
    @Override protected void backdrop(DrawContext g) {
        g.fill(0, 0, width, height, com.niuqu.e33chat.render.ChatBubbleTheme.fade(0x99000000, slide.alpha()));
    }
    @Override public void tick() {
        super.tick();
        if (slide.finished(net.minecraft.util.Util.getMeasuringTimeMs())) client.setScreen(parent);
    }

    @Override protected void renderContent(DrawContext g, int mx, int my, float tick) {
        var c = ChatBubbleTheme.preset(com.niuqu.e33chat.ChatBubbleClientSetup.config().theme()).colors();
        RoundRectRenderer.floatingPanel(g, x, y, w, h, c.configBg(), GlassMode.current().chrome(), UiTokens.SURFACE_RADIUS+6);
        RoundRectRenderer.inset(g, x+6, y+26, x+w-6, y+h-32, UiTokens.SURFACE_RADIUS, GlassMode.current().content(c.panelBg()));
        UiLabel.draw(g, title.getString(), Style.HEADING, x+14, y+13, w-28, c.configTitle(), false);
        for (int i=0; i<capacity; i++) {
            Row r = rows.get(scroll+i);
            int top = y+32+i*15;
            UiLabel.draw(g, r.text, Style.LABEL, x+18, top+7, w-36, c.textPrimary(), false);
            if (r.url != null) {
                int left = x+18+r.offset, right = left+r.length;
                boolean hot = row(mx,my)==scroll+i;
                float level = feedback.level(r.url, UiFeedback.Family.ACTION, hot, false);
                level = feedback.heldLevel(r.url, level, hot && pressedLink == scroll+i);
                int ink = UiFeedback.tint(c.configSection(), c.textPrimary(), .28f * level);
                UiLabel.draw(g, r.link, Style.LABEL, left, top+7, r.length+1, ink, false);
                RoundRectRenderer.rect(g, left, top+12, right, top+13, ink);
                if (!r.suffix.isEmpty()) UiLabel.draw(g, r.suffix, Style.LABEL, right, top+7, w-36-r.offset-r.length, c.textPrimary(), false);
            }
        }
        if (capacity < rows.size()) {
            int top = y+32+scroll*capacity*15/rows.size();
            RoundRectRenderer.inset(g, x+w-11, top, x+w-9, top+capacity*capacity*15/rows.size(), 1, c.scrollbar());
        }
        String sponsor = sponsorLabel();
        if (!sponsor.isEmpty()) {
            action(g, c, "sponsor", sponsor, x+6, y+h-26, 96, 20, overSponsor(mx,my), false, 0xff946ce6);
        }
        if (failed) UiLabel.draw(g, Text.translatable("e33chat.announcement.error").getString(), Style.LABEL, x+(sponsor.isEmpty() ? 14 : 110), y+h-16, w-(sponsor.isEmpty() ? 122 : 218), c.textPrimary(), false);
        notice.shown(now());
        int left = notice.remaining(now());
        if (left==0) action(g, c, "ok", Text.translatable("e33chat.announcement.ok").getString(), x+w-102, y+h-26, 96, 20, over(mx,my), true);
        else {
            RoundRectRenderer.control(g, x+w-102, y+h-26, x+w-6, y+h-6, UiFeedback.Family.ACTION.radius, c.action(0));
            UiLabel.centered(g, Text.translatable("e33chat.announcement.wait", left).getString(), x+w-54, y+h-16, 90, c.textMuted());
        }
    }

    @Override protected boolean logicalScrolled(double mx, double my, double sx, double dy) {
        scroll = Math.max(0, Math.min(rows.size()-capacity, scroll-(int)Math.signum(dy)));
        return true;
    }
    @Override protected boolean logicalClicked(double mx, double my, int b) {
        if (b!=0) return false;
        armed = over(mx,my) && notice.remaining(now())==0;
        armedAction = armed ? "ok" : overSponsor(mx,my) ? "sponsor" : null;
        if (armedAction != null) feedback.press(armedAction, net.minecraft.util.Util.getMeasuringTimeMs());
        pressedLink = row(mx,my);
        return true;
    }
    @Override protected boolean logicalReleased(double mx, double my, int b) {
        if (b!=0) return false;
        int i = pressedLink;
        pressedLink = -1;
        if (i>=0 && i==row(mx,my)) net.minecraft.util.Util.getOperatingSystem().open(java.net.URI.create(rows.get(i).url));
        if ("sponsor".equals(armedAction) && overSponsor(mx,my)) net.minecraft.util.Util.getOperatingSystem().open(Announcement.SPONSOR_URL);
        if (armed && over(mx,my)) confirm();
        armed = false;
        armedAction = null;
        return true;
    }
    private void confirm() {
        try {
            if (!slide.closing() && notice.confirm(now())) {
                if (com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled()) slide.close(net.minecraft.util.Util.getMeasuringTimeMs());
                else client.setScreen(parent);
            }
        } catch (java.io.IOException e) {
            failed = true;
            System.getLogger(getClass().getName()).log(System.Logger.Level.ERROR, "Cannot save announcement receipt", e);
        }
    }
    @Override public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int key = input.key(), scan = input.scancode(), mods = input.modifiers();
        if (key==257 || key==335) confirm();
        if (key==264 || key==265) logicalScrolled(0,0,0,key==264 ? -1 : 1);
        return true;
    }
    @Override public boolean shouldCloseOnEsc() { return false; }
}
