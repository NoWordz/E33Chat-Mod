package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.UiViewport;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.ChatBubbleClientSetup;

import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.AnimationStyle;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.BodyText;
import com.niuqu.e33chat.render.DesktopLabels.Style;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

public class ChatBubbleConfigScreen extends Screen {
    private final UiFeedback feedback = new UiFeedback();
    private final Screen lastScreen;
    /** True while this screen has pushed its HUD-hide request (see init/removed). */
    private boolean hudHidden;

    private ChatBubbleTheme.Colors c() {
        return theme.colors();
    }

    private static final int HEADER_H = 32;
    private static final int PREVIEW_H = 44;
    private static final int PREVIEW_GAP = UiTokens.LG;
    private static final int CAT_ROW_H = 22;
    private static final int SUB_ROW_H = 18;
    private static final int ACCENT = ChatBubbleTheme.ACCENT;
    private static final int SCROLLBAR_W = 6;
    private static final String[] PALETTE = {"#FFFFFF", "#000000", "#FF5555", "#FFAA00", "#55FF55", "#5555FF", "#FF55FF", "#1E90FF"};
    private static final int PALETTE_W = PALETTE.length * UiTokens.SECTION - UiTokens.XS;

    private ConfigLayout layout;
    private final List<Integer> widgetCounts = new ArrayList<>();
    private int rowHeight, treeTop, treeX, treeWidth, inputWidth;
    private int dividerX, optLabelX, inputX, previewX;
    private int selectedCat;
    private int selectedSub = -1;
    private final com.niuqu.e33chat.render.SmoothScrollPane rightPane = new com.niuqu.e33chat.render.SmoothScrollPane();
    private final com.niuqu.e33chat.render.SmoothScrollPane treePane = new com.niuqu.e33chat.render.SmoothScrollPane();
    private final List<ClickableWidget> scrollWidgets = new ArrayList<>();
    private final boolean[] expanded = {true, true, true, true, true};

    // ---- mutable copies (loadFromConfig → widget edits → saveToConfig) ----
    private ChatBubbleTheme theme;
    private boolean enabled, redDotEnabled, hideChatIcon, animationEnabled;
    private int hudIconX, hudIconY;
    private boolean systemChatAsBubble;
    private boolean antiSpam, chatHistoryEnabled;
    private boolean receiveImages;
    private String uploadUrl = "";
    private String panelBgImage = "";
    private int panelBgOpacity = 100;
    private String panelBgCrop = "";
    private boolean soundPublic, soundSystem, soundWhisper;
    private boolean debugLog, preserveInput, colorCodes, closeChatOnSend;
    private boolean mentionBannerEnabled, systemBannerEnabled, mentionSoundEnabled, mentionRequireAt, mentionWhisperBanner;
    private boolean blurEnabled, ownMentionNotify, ownQuoteNotify, ownWhisperNotify;
    private int mentionBannerDuration, timeSeparatorMinutes;
    private int uiScale, panelWidth, bubbleCornerRadius, panelOpacity, soundVolume, bannerCornerRadius, bannerOpacity;
    private boolean panelFullscreen;
    private boolean twelveHour;
    private int bannerOffsetX, bannerOffsetY, bannerMaxStack;
    private String panelAnimStyle, bannerAnimStyle, popupAnimStyle, messageAnimStyle;
    private int historyRetentionDays;
    private String ownBubbleColor, otherBubbleColor, ownTextColor, otherTextColor;
    private int messageGap, avatarSize, bubbleSize;
    private boolean hideRepeatedAvatars;
    private List<String> sidebarHidePatterns;
    private List<String> blockedPlayers;

    // 打开时的快照——用于 changeCount / revertAll
    private ChatBubbleConfig snapshot;

    // ---- track（Fabric 没有 ModConfigSpec，用 snapshot/revert 自闭环） ----
    private interface Tracked {
        boolean changed();
        void revert();
    }
    private final List<Tracked> tracked = new ArrayList<>();

    private ButtonWidget doneBtn, exitBtn, saveBtn;

    private interface WidgetFactory {
        ClickableWidget create(int y);
    }

    // 一个选项行可生成多个控件（如 [编辑框][删除]），配合 rows 占多行
    private interface WidgetsFactory {
        List<ClickableWidget> create(int y);
    }

    private record Opt(String key, WidgetFactory factory, WidgetsFactory multiFactory,
                       int rows, Supplier<String> previewColor, Ref<?> value) {
        Opt(String key, WidgetFactory factory, Supplier<String> previewColor) {
            this(key, factory, null, 1, previewColor, null);
        }
        Opt(String key, WidgetFactory factory, Supplier<String> previewColor, Ref<?> value) {
            this(key, factory, null, 1, previewColor, value);
        }
        static Opt header(String key) { return new Opt(key, null, null, 1, null, null); }
        static Opt multi(String key, WidgetsFactory f, int rows) { return new Opt(key, null, f, rows, null, null); }
        boolean isHeader() { return factory == null && multiFactory == null; }
    }

    private record Cat(String key, List<Opt> opts) {}

    private List<Cat> cats;

    private int bubbleFontSub() {
        int s = 0;
        for (Opt o : cats.get(0).opts()) {
            if (o.isHeader()) {
                if (o.key().equals("e33chat.config.section.bubble_font")) return s;
                s++;
            }
        }
        return -1;
    }

    private boolean showPreview() {
        return selectedCat == 0 && selectedSub == bubbleFontSub();
    }

    private void snapshotAll() {
        snapshot = ChatBubbleClientSetup.config();
    }

    private <T> Tracked track(java.util.function.Supplier<T> getter, java.util.function.Consumer<T> setter) {
        T snap = getter.get();
        return new Tracked() {
            @Override public boolean changed() { return !Objects.equals(getter.get(), snap); }
            @Override public void revert() { setter.accept(snap); }
        };
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void trackConfigFields() {
        tracked.clear();
        for (List<SectionDef> cat : CAT_SECTIONS)
            for (SectionDef s : cat)
                for (OptionDef d : s.opts()) {
                    Ref r = d.ref();
                    tracked.add(track(r.getter(), r.setter()));
                }
        // 屏蔽列表在注册表外（动态行）
        tracked.add(track(() -> new ArrayList<>(blockedPlayers), v -> blockedPlayers = new ArrayList<>(v)));
    }

    private int changeCount() {
        int n = 0;
        for (Tracked t : tracked) if (t.changed()) n++;
        return n;
    }

    private void revertAll() {
        for (Tracked t : tracked) t.revert();
    }

    private void saveAll() {
        ChatBubbleClientSetup.saveConfig(new ChatBubbleConfig(
            enabled, theme.name().toLowerCase(java.util.Locale.ROOT), redDotEnabled, hideChatIcon, hudIconX, hudIconY, animationEnabled,
            systemChatAsBubble, antiSpam,
            chatHistoryEnabled, historyRetentionDays, timeSeparatorMinutes,
            panelWidth, uiScale, panelFullscreen, twelveHour, bubbleCornerRadius, ownBubbleColor, otherBubbleColor, ownTextColor, otherTextColor,
            soundPublic, soundSystem, soundWhisper, debugLog, preserveInput, colorCodes,
            sidebarHidePatterns,
            blockedPlayers,
            ChatBubbleClientSetup.config().quickChatPhrases(),
            mentionBannerEnabled, systemBannerEnabled, mentionBannerDuration, mentionSoundEnabled, mentionRequireAt, mentionWhisperBanner,
            blurEnabled, panelOpacity, soundVolume, ownMentionNotify, ownQuoteNotify, ownWhisperNotify, bannerCornerRadius,
            bannerOffsetX, bannerOffsetY, bannerMaxStack, panelAnimStyle, bannerAnimStyle, popupAnimStyle, messageAnimStyle,
            ChatBubbleClientSetup.config().imageRenderEnabled(),
            receiveImages,
            uploadUrl.isEmpty() ? null : uploadUrl,
            ChatBubbleClientSetup.config().uploadField(),
            ChatBubbleClientSetup.config().uploadExtra(),
            ChatBubbleClientSetup.config().uploadResponse(),
            messageGap, avatarSize, hideRepeatedAvatars, closeChatOnSend, bannerOpacity, bubbleSize,
            panelBgImage, panelBgOpacity, panelBgCrop));
    }

    private void loadFromConfig() {
        var cfg = ChatBubbleClientSetup.config();
        theme = ChatBubbleTheme.preset(cfg.theme());
        enabled = cfg.enabled(); redDotEnabled = cfg.redDotEnabled();
        hideChatIcon = cfg.hideChatIcon(); hudIconX = cfg.hudIconX() != null ? cfg.hudIconX() : 3;
        hudIconY = cfg.hudIconY() != null ? cfg.hudIconY() : 20;
        animationEnabled = cfg.animationEnabled();
        systemChatAsBubble = cfg.systemChatAsBubble(); antiSpam = cfg.antiSpam();
        receiveImages = cfg.receiveImages() != null && cfg.receiveImages();
        uploadUrl = cfg.uploadUrl() != null ? cfg.uploadUrl() : "";
        chatHistoryEnabled = cfg.chatHistoryEnabled();
        soundPublic = cfg.soundPublic();
        soundSystem = cfg.soundSystem();
        soundWhisper = cfg.soundWhisper(); debugLog = cfg.debugLog();
        preserveInput = cfg.preserveInput(); colorCodes = cfg.colorCodes();
        closeChatOnSend = cfg.closeChatOnSend();
        mentionBannerEnabled = cfg.mentionBannerEnabled();
        systemBannerEnabled = cfg.systemBannerEnabled();
        mentionBannerDuration = cfg.mentionBannerDuration();
        mentionSoundEnabled = cfg.mentionSoundEnabled();
        mentionRequireAt = cfg.mentionRequireAt();
        mentionWhisperBanner = cfg.mentionWhisperBanner();
        blurEnabled = cfg.blurEnabled(); panelOpacity = cfg.panelOpacity();
        soundVolume = cfg.soundVolume();
        ownMentionNotify = cfg.ownMentionNotify(); ownQuoteNotify = cfg.ownQuoteNotify();
        ownWhisperNotify = cfg.ownWhisperNotify();
        bannerCornerRadius = cfg.bannerCornerRadius();
        bannerOpacity = cfg.bannerOpacity();
        bannerOffsetX = cfg.bannerOffsetX();
        bannerOffsetY = cfg.bannerOffsetY();
        bannerMaxStack = cfg.bannerMaxStack() != null ? cfg.bannerMaxStack() : 3;
        panelAnimStyle = cfg.panelAnimStyle(); bannerAnimStyle = cfg.bannerAnimStyle();
        popupAnimStyle = cfg.popupAnimStyle(); messageAnimStyle = cfg.messageAnimStyle();
        historyRetentionDays = cfg.historyRetentionDays();
        timeSeparatorMinutes = cfg.timeSeparatorMinutes(); panelWidth = cfg.panelWidth(); uiScale = cfg.uiScale();
        panelFullscreen = cfg.panelFullscreen();
        twelveHour = cfg.twelveHour();
        bubbleCornerRadius = cfg.bubbleCornerRadius();
        ownBubbleColor = cfg.ownBubbleColor(); otherBubbleColor = cfg.otherBubbleColor();
        ownTextColor = cfg.ownTextColor(); otherTextColor = cfg.otherTextColor();
        sidebarHidePatterns = new ArrayList<>(cfg.sidebarHidePatterns());
        blockedPlayers = new ArrayList<>(cfg.blockedPlayers());
        messageGap = cfg.messageGap() != null ? cfg.messageGap() : 6;
        avatarSize = cfg.avatarSize() != null ? cfg.avatarSize() : 20;
        bubbleSize = cfg.bubbleSize() != null ? cfg.bubbleSize() : 9;
        panelBgImage = cfg.panelBgImage() != null ? cfg.panelBgImage() : "";
        panelBgOpacity = cfg.panelBgOpacity() != null ? cfg.panelBgOpacity() : 100;
        panelBgCrop = cfg.panelBgCrop() != null ? cfg.panelBgCrop() : "";
        hideRepeatedAvatars = cfg.hideRepeatedAvatars() != null && cfg.hideRepeatedAvatars();
    }

    // ---- ChatScrollbar geometry inline ----
    private static int sbThumbH(int trackH, int totalH) {
        return Math.max(8, (int) ((long) trackH * trackH / totalH));
    }
    private static int sbThumbY(int top, int trackH, int th, int offset, int maxScroll) {
        if (maxScroll <= 0 || trackH <= th) return top;
        return top + (int) ((long) (trackH - th) * offset / maxScroll);
    }
    private static boolean sbHovering(int mx, int my, int tx, int ty, int th) {
        return mx >= tx && mx < tx + SCROLLBAR_W && my >= ty && my < ty + th;
    }

    // Chatsheet geometry helpers (scrollbar width constant from render/ChatScrollbar)
    private int rTrackX() { return layout.right() - UiTokens.MD - SCROLLBAR_W; }
    private int rTrackH() { return viewBottom() - viewTop(); }
    private int rTotalH() { return calcMaxScroll() + rTrackH(); }
    private int tTrackX() { return dividerX - SCROLLBAR_W - UiTokens.XS; }
    private int tTrackH() { return viewBottom() - treeTop; }
    private int tTotalH() { return calcTreeMaxScroll() + tTrackH(); }

    private void startR(float target, int dur) {
        rightPane.animateTo(target, calcMaxScroll(), dur);
    }

    private void startT(float target, int dur) {
        treePane.animateTo(target, calcTreeMaxScroll(), dur);
    }

    private void tickAnims() {
        rightPane.tick(calcMaxScroll());
        treePane.tick(calcTreeMaxScroll());
        relayoutWidgets();
    }

    private void drawBar(DrawContext g, int trackX, int top, int bot,
                         int totalH, int offset, int maxScroll,
                         double mx, double my, boolean dragging) {
        if (maxScroll <= 0) return;
        int trackH = bot - top;
        int th = sbThumbH(trackH, totalH);
        int ty = sbThumbY(top, trackH, th, offset, maxScroll);
        int w = SCROLLBAR_W;
        boolean hot = dragging || sbHovering((int) mx, (int) my, trackX, ty, th);
        RoundRectRenderer.fill(g, trackX+UiTokens.HAIRLINE, top, trackX+w-UiTokens.HAIRLINE, bot, UiTokens.DOT_RADIUS, c().divider());
        RoundRectRenderer.fill(g, trackX, ty, trackX+w, ty+th, UiTokens.SCROLL_RADIUS, hot ? c().scrollbarHover() : c().scrollbar());
    }

    private void relayoutWidgets() {
        int y = viewTop() - rightPane.offset();
        int wi = 0, row = 0;
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + layout.controlOffset();
            int count = widgetCounts.get(row++);
            for (int k = 0; k < count; k++) {
                ClickableWidget w = scrollWidgets.get(wi++);
                w.setY(cy);
                w.visible = cy >= viewTop() && cy + 20 <= viewBottom();
            }
            y += rowHeight * opt.rows();
        }
    }

    private int optAreaW() { return previewX - optLabelX - UiTokens.SM; }
    private int paletteX() { return optLabelX; }
    private int viewTop() { return showPreview() ? treeTop + PREVIEW_H + PREVIEW_GAP : treeTop; }
    private int viewBottom() { return layout.bottom() - 35; }

    private int calcMaxScroll() {
        int total = 0;
        for (Opt opt : visibleOpts())
            total += opt.isHeader() ? HEADER_H : rowHeight * opt.rows();
        return Math.max(0, viewTop() + total - viewBottom());
    }

    private int calcTreeMaxScroll() {
        int total = 0;
        for (int i = 0; i < cats.size(); i++) {
            total += CAT_ROW_H;
            if (expanded[i]) for (Opt o : cats.get(i).opts()) if (o.isHeader()) total += SUB_ROW_H;
        }
        return Math.max(0, treeTop + total - viewBottom());
    }

    // ---- UI construction ----

    // ===== OptionDef 注册表（2.3.15，D4）=====
    // 单一事实来源：注册表描述"哪个配置键放哪个 GUI 行"。配置键名/默认值/范围
    // 仍在 ChatBubbleConfig 原样保留（红线不动）。buildCats() / trackConfigFields()
    // / 色板点击全部由注册表派生，杜绝手写清单漂移。
    // Fabric 无 ModConfigSpec：Ref 是字段的 getter/setter 对（Screen 的 mutable copies）。
    // 注册表引实例字段，故非 static；lambda 惰性求值，loadFromConfig 前只建引用。
    private enum Kind { BOOL, INT, SLIDER, HEX, TEXT, PATTERN, ENUM_CYCLE, THEME_CYCLE, TIME_SEP, BG_IMAGE }

    private record Ref<T>(java.util.function.Supplier<T> getter, java.util.function.Consumer<T> setter) {
        static Ref<Boolean> b(java.util.function.BooleanSupplier g, java.util.function.Consumer<Boolean> s) {
            return new Ref<>(g::getAsBoolean, s);
        }
        static Ref<Integer> i(java.util.function.IntSupplier g, java.util.function.IntConsumer s) {
            return new Ref<>(g::getAsInt, s::accept);
        }
        static Ref<String> s(java.util.function.Supplier<String> g, java.util.function.Consumer<String> s) {
            return new Ref<>(g, s);
        }
        static Ref<List<String>> l(java.util.function.Supplier<List<String>> g, java.util.function.Consumer<List<String>> s) {
            return new Ref<>(g, s);
        }
    }

    private record OptionDef(String key, Kind kind, Ref<?> ref,
                             int min, int max, int maxLen, Supplier<String> previewColor) {
        static OptionDef bool(String key, Ref<Boolean> r) {
            return new OptionDef(key, Kind.BOOL, r, 0, 0, 0, null);
        }
        static OptionDef intBox(String key, Ref<Integer> r, int min, int max, int maxLen) {
            return new OptionDef(key, Kind.INT, r, min, max, maxLen, null);
        }
        static OptionDef slider(String key, Ref<Integer> r, int min, int max) {
            return new OptionDef(key, Kind.SLIDER, r, min, max, 0, null);
        }
        static OptionDef hex(String key, Ref<String> r) {
            return new OptionDef(key, Kind.HEX, r, 0, 0, 7, () -> r.getter().get());
        }
        static OptionDef text(String key, Ref<String> r) {
            return new OptionDef(key, Kind.TEXT, r, 0, 0, 0, null);
        }
        static OptionDef pattern(String key, Ref<List<String>> r) {
            return new OptionDef(key, Kind.PATTERN, r, 0, 0, 0, null);
        }
        static OptionDef enumCycle(String key, Ref<String> r) {
            return new OptionDef(key, Kind.ENUM_CYCLE, r, 0, 0, 0, null);
        }
        static OptionDef themeCycle(String key, Ref<ChatBubbleTheme> r) {
            return new OptionDef(key, Kind.THEME_CYCLE, r, 0, 0, 0, null);
        }
        static OptionDef timeSep(String key, Ref<Integer> r) {
            return new OptionDef(key, Kind.TIME_SEP, r, 0, 0, 0, null);
        }
        /** Single-button row: "Browse…" when empty, "Clear" once a path is set. */
        static OptionDef bgImage(String key, Ref<String> r) {
            return new OptionDef(key, Kind.BG_IMAGE, r, 0, 0, 0, null);
        }
    }

    private record SectionDef(String key, List<OptionDef> opts) {
        static SectionDef of(String key, OptionDef... opts) { return new SectionDef(key, List.of(opts)); }
    }

    private final List<SectionDef> CHAT_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.panel",
            OptionDef.themeCycle("e33chat.config.theme", new Ref<>(() -> theme, v -> theme = v)),
            OptionDef.intBox("e33chat.config.ui_scale", Ref.i(() -> uiScale, v -> uiScale = v), 75, 200, 3),
                OptionDef.intBox("e33chat.config.panel_width", Ref.i(() -> panelWidth, v -> panelWidth = v), 400, 1600, 4),
            OptionDef.bool("e33chat.config.panel_fullscreen", Ref.b(() -> panelFullscreen, v -> panelFullscreen = v)),
            OptionDef.bool("e33chat.config.blur_enabled", Ref.b(() -> blurEnabled, v -> blurEnabled = v)),
            OptionDef.intBox("e33chat.config.panel_opacity", Ref.i(() -> panelOpacity, v -> panelOpacity = v), 0, 100, 3)),
        SectionDef.of("e33chat.config.section.background",
            OptionDef.bgImage("e33chat.config.panel_bg_image", Ref.s(() -> panelBgImage, v -> panelBgImage = v)),
            OptionDef.intBox("e33chat.config.panel_bg_opacity", Ref.i(() -> panelBgOpacity, v -> panelBgOpacity = v), 0, 100, 3)),
        SectionDef.of("e33chat.config.section.bubble_font",
            OptionDef.intBox("e33chat.config.bubble_size", Ref.i(() -> bubbleSize, v -> bubbleSize = v), 5, 14, 2),
            OptionDef.intBox("e33chat.config.bubble_corner_radius", Ref.i(() -> bubbleCornerRadius, v -> bubbleCornerRadius = v), 0, 10, 2),
            OptionDef.hex("e33chat.config.own_bubble_color", Ref.s(() -> ownBubbleColor, v -> ownBubbleColor = v)),
            OptionDef.hex("e33chat.config.other_bubble_color", Ref.s(() -> otherBubbleColor, v -> otherBubbleColor = v)),
            OptionDef.hex("e33chat.config.own_text_color", Ref.s(() -> ownTextColor, v -> ownTextColor = v)),
            OptionDef.hex("e33chat.config.other_text_color", Ref.s(() -> otherTextColor, v -> otherTextColor = v))),
        SectionDef.of("e33chat.config.section.msgdisplay",
            OptionDef.bool("e33chat.config.enabled", Ref.b(() -> enabled, v -> enabled = v)),
            OptionDef.bool("e33chat.config.system_chat_as_bubble", Ref.b(() -> systemChatAsBubble, v -> systemChatAsBubble = v)),
            OptionDef.bool("e33chat.config.anti_spam", Ref.b(() -> antiSpam, v -> antiSpam = v)),
            OptionDef.bool("e33chat.config.receive_images", Ref.b(() -> receiveImages, v -> receiveImages = v)),
            OptionDef.bool("e33chat.config.color_codes", Ref.b(() -> colorCodes, v -> colorCodes = v)),
            OptionDef.intBox("e33chat.config.avatar_size", Ref.i(() -> avatarSize, v -> avatarSize = v), 12, 32, 2),
            OptionDef.bool("e33chat.config.hide_repeated_avatars", Ref.b(() -> hideRepeatedAvatars, v -> hideRepeatedAvatars = v)),
            OptionDef.intBox("e33chat.config.message_gap", Ref.i(() -> messageGap, v -> messageGap = v), 0, 12, 2)),
        SectionDef.of("e33chat.config.section.time",
            OptionDef.bool("e33chat.config.twelve_hour", Ref.b(() -> twelveHour, v -> twelveHour = v)),
            OptionDef.timeSep("e33chat.config.time_separator", Ref.i(() -> timeSeparatorMinutes, v -> timeSeparatorMinutes = v))),
        SectionDef.of("e33chat.config.section.motion",
            OptionDef.bool("e33chat.config.animation", Ref.b(() -> animationEnabled, v -> animationEnabled = v)),
            OptionDef.enumCycle("e33chat.config.panel_anim_style", Ref.s(() -> panelAnimStyle, v -> panelAnimStyle = v)),
            OptionDef.enumCycle("e33chat.config.popup_anim_style", Ref.s(() -> popupAnimStyle, v -> popupAnimStyle = v)),
            OptionDef.enumCycle("e33chat.config.message_anim_style", Ref.s(() -> messageAnimStyle, v -> messageAnimStyle = v)))
    );

    private final List<SectionDef> HUD_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.icon",
            OptionDef.bool("e33chat.config.red_dot", Ref.b(() -> redDotEnabled, v -> redDotEnabled = v)),
            OptionDef.bool("e33chat.config.hide_chat_icon", Ref.b(() -> hideChatIcon, v -> hideChatIcon = v)),
            OptionDef.intBox("e33chat.config.hud_icon_x", Ref.i(() -> hudIconX, v -> hudIconX = v), 0, 400, 3),
            OptionDef.intBox("e33chat.config.hud_icon_y", Ref.i(() -> hudIconY, v -> hudIconY = v), 0, 400, 3))
    );

    private final List<SectionDef> NOTIFY_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.mention",
            OptionDef.bool("e33chat.config.mention_banner_enabled", Ref.b(() -> mentionBannerEnabled, v -> mentionBannerEnabled = v)),
            OptionDef.bool("e33chat.config.mention_sound_enabled", Ref.b(() -> mentionSoundEnabled, v -> mentionSoundEnabled = v)),
            OptionDef.bool("e33chat.config.mention_require_at", Ref.b(() -> mentionRequireAt, v -> mentionRequireAt = v))),
        SectionDef.of("e33chat.config.section.whisper",
            OptionDef.bool("e33chat.config.mention_whisper_banner", Ref.b(() -> mentionWhisperBanner, v -> mentionWhisperBanner = v)),
            OptionDef.bool("e33chat.config.sound_whisper", Ref.b(() -> soundWhisper, v -> soundWhisper = v))),
        SectionDef.of("e33chat.config.section.system",
            OptionDef.bool("e33chat.config.system_banner_enabled", Ref.b(() -> systemBannerEnabled, v -> systemBannerEnabled = v)),
            OptionDef.bool("e33chat.config.sound_system", Ref.b(() -> soundSystem, v -> soundSystem = v))),
        SectionDef.of("e33chat.config.section.banner",
            OptionDef.intBox("e33chat.config.mention_banner_duration", Ref.i(() -> mentionBannerDuration, v -> mentionBannerDuration = v), 2, 10, 2),
            OptionDef.intBox("e33chat.config.banner_max_stack", Ref.i(() -> bannerMaxStack, v -> bannerMaxStack = v), 1, 5, 2),
            OptionDef.intBox("e33chat.config.banner_corner_radius", Ref.i(() -> bannerCornerRadius, v -> bannerCornerRadius = v), 0, 10, 2),
            OptionDef.intBox("e33chat.config.banner_opacity", Ref.i(() -> bannerOpacity, v -> bannerOpacity = v), 0, 100, 3),
            // Fabric 输入范围 -500~500 与 Forge/Neo -1000~1000 不同——既有差异，红线不动
            OptionDef.intBox("e33chat.config.banner_offset_x", Ref.i(() -> bannerOffsetX, v -> bannerOffsetX = v), -500, 500, 2),
            OptionDef.intBox("e33chat.config.banner_offset_y", Ref.i(() -> bannerOffsetY, v -> bannerOffsetY = v), -500, 500, 2),
            OptionDef.enumCycle("e33chat.config.banner_anim_style", Ref.s(() -> bannerAnimStyle, v -> bannerAnimStyle = v))),
        SectionDef.of("e33chat.config.section.self",
            OptionDef.bool("e33chat.config.own_mention_notify", Ref.b(() -> ownMentionNotify, v -> ownMentionNotify = v)),
            OptionDef.bool("e33chat.config.own_quote_notify", Ref.b(() -> ownQuoteNotify, v -> ownQuoteNotify = v)),
            OptionDef.bool("e33chat.config.own_whisper_notify", Ref.b(() -> ownWhisperNotify, v -> ownWhisperNotify = v))),
        SectionDef.of("e33chat.config.section.sound",
            OptionDef.slider("e33chat.config.sound_volume", Ref.i(() -> soundVolume, v -> soundVolume = v), 0, 100),
            OptionDef.bool("e33chat.config.sound_public", Ref.b(() -> soundPublic, v -> soundPublic = v)))
    );

    private final List<SectionDef> SIDEBAR_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.playerlist",
            OptionDef.pattern("e33chat.config.sidebar_hide_patterns",
                Ref.l(() -> new ArrayList<>(sidebarHidePatterns), v -> sidebarHidePatterns = v)))
    );

    private final List<SectionDef> ADVANCED_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.history",
            OptionDef.bool("e33chat.config.chat_history", Ref.b(() -> chatHistoryEnabled, v -> chatHistoryEnabled = v)),
            OptionDef.intBox("e33chat.config.history_retention", Ref.i(() -> historyRetentionDays, v -> historyRetentionDays = v), 0, 365, 3),
            OptionDef.bool("e33chat.config.preserve_input", Ref.b(() -> preserveInput, v -> preserveInput = v)),
            OptionDef.bool("e33chat.config.close_chat_on_send", Ref.b(() -> closeChatOnSend, v -> closeChatOnSend = v))),
        SectionDef.of("e33chat.config.section.upload",
            OptionDef.text("e33chat.config.upload_url", Ref.s(() -> uploadUrl, v -> uploadUrl = v))),
        SectionDef.of("e33chat.config.section.debug",
            OptionDef.bool("e33chat.config.debug_log", Ref.b(() -> debugLog, v -> debugLog = v)))
    );

    private final List<List<SectionDef>> CAT_SECTIONS = List.of(
        CHAT_SECTIONS, SIDEBAR_SECTIONS, HUD_SECTIONS, NOTIFY_SECTIONS, ADVANCED_SECTIONS);
    private final String[] CAT_KEYS = {
        "e33chat.config.cat.chat", "e33chat.config.cat.sidebar", "e33chat.config.cat.hud",
        "e33chat.config.cat.notify", "e33chat.config.cat.advanced",
    };

    private void buildCats() {
        // 不缓存：屏蔽列表分区按当前名单动态生成行（删除/添加后 rebuild 重排），
        // 缓存会把行数定死在首次构建
        cats = new ArrayList<>();
        for (int i = 0; i < CAT_KEYS.length; i++) {
            List<Opt> opts = new ArrayList<>();
            for (SectionDef s : CAT_SECTIONS.get(i)) {
                opts.add(Opt.header(s.key()));
                for (OptionDef d : s.opts()) opts.add(optOf(d));
            }
            if (CAT_KEYS[i].equals("e33chat.config.cat.sidebar")) buildBlockedRows(opts);
            cats.add(new Cat(CAT_KEYS[i], opts));
        }
    }

    // 屏蔽列表：动态行数，注册表外（每行 [编辑框][✕]，下方 [添加玩家]）
    private void buildBlockedRows(List<Opt> chat) {
        chat.add(Opt.header("e33chat.config.section.blocked"));
        for (int i = 0; i < blockedPlayers.size(); i++) {
            int idx = i;
            chat.add(Opt.multi("e33chat.config.blocked_players", y -> {
                TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth - UiTokens.MARGIN, 20, Text.literal(""));
                box.setText(blockedPlayers.get(idx));
                box.setMaxLength(32);
                box.setChangedListener(s -> {
                    if (idx < blockedPlayers.size() && !s.equals(blockedPlayers.get(idx))) {
                        blockedPlayers.set(idx, s.trim());
                        ChatMessageStore.purgeBlocked(blockedPlayers);
                    }
                });
                ButtonWidget rm = new GlassButton(this::c, Text.literal("✕"), b -> {
                    blockedPlayers.remove(idx);
                    ChatMessageStore.purgeBlocked(blockedPlayers);
                    rebuild();
                }, inputX + inputWidth - UiFeedback.MENU_ROW - UiTokens.XS, y, UiFeedback.MENU_ROW, UiFeedback.MENU_ROW);
                return List.of(box, rm);
            }, 1));
        }
        chat.add(Opt.multi("e33chat.config.blocked_add", y -> {
            ButtonWidget add = new GlassButton(this::c, Text.translatable("e33chat.config.blocked_add"), b -> {
                blockedPlayers.add("");
                rebuild();
            }, inputX, y, 72, 20);
            return List.of(add);
        }, 1));
    }

    @SuppressWarnings("unchecked")
    private Opt optOf(OptionDef d) {
        return switch (d.kind()) {
            case BOOL -> {
                Ref<Boolean> r = (Ref<Boolean>) d.ref();
                yield new Opt(d.key(), y -> mkBoolButton(y, r.getter()::get, r.setter()), d.previewColor(), d.ref());
            }
            case INT -> {
                Ref<Integer> r = (Ref<Integer>) d.ref();
                yield new Opt(d.key(), y -> mkIntBox(y, "e33chat.config.ui_scale".equals(d.key()), String.valueOf(r.getter().get()), d.min(), d.max(), d.maxLen(), r.setter()::accept),
                    d.previewColor(), d.ref());
            }
            case SLIDER -> {
                Ref<Integer> r = (Ref<Integer>) d.ref();
                yield new Opt(d.key(), y -> mkIntSlider(y, r.getter()::get, r.setter()::accept, d.min(), d.max()), d.previewColor(), d.ref());
            }
            case HEX -> {
                Ref<String> r = (Ref<String>) d.ref();
                yield new Opt(d.key(), y -> mkHexBox(y, r.getter().get(), r.setter()), d.previewColor(), d.ref());
            }
            case TEXT -> {
                Ref<String> r = (Ref<String>) d.ref();
                yield new Opt(d.key(), y -> {
                    TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth, 20, Text.literal(""));
                    box.setText(r.getter().get());
                    box.setMaxLength(512);
                    box.setChangedListener(r.setter()::accept);
                    return box;
                }, d.previewColor(), d.ref());
            }
            case PATTERN -> {
                Ref<List<String>> r = (Ref<List<String>>) d.ref();
                yield new Opt(d.key(), y -> mkPatternBox(y, new ArrayList<>(r.getter().get()), r.setter()), d.previewColor(), d.ref());
            }
            case ENUM_CYCLE -> {
                Ref<String> r = (Ref<String>) d.ref();
                yield new Opt(d.key(), y -> mkStyleButton(y, r.getter(), r.setter()), d.previewColor(), d.ref());
            }
            case THEME_CYCLE -> new Opt(d.key(), null, this::themeButtons, 1, d.previewColor(), d.ref());
            case TIME_SEP -> new Opt(d.key(), this::mkTimeSepButton, d.previewColor(), d.ref());
            case BG_IMAGE -> new Opt(d.key(), null, y -> mkBgImageWidgets(y, (Ref<String>) d.ref()),
                1, d.previewColor(), d.ref());
        };
    }

    public ChatBubbleConfigScreen(Screen lastScreen) {
        super(Text.translatable("e33chat.config.title"));
        this.lastScreen = lastScreen;
        loadFromConfig();
        snapshotAll();
        trackConfigFields();
    }

    @Override
    protected void init() {
        var screenWindow = client.getWindow();
        viewport = UiViewport.fit(screenWindow.getFramebufferWidth(), screenWindow.getFramebufferHeight(),
                screenWindow.getScaleFactor(), ChatBubbleClientSetup.config().uiScale());
        width = viewport.width();
        height = viewport.height();
        // Translucent background: vanilla still renders the HUD behind an open
        // screen, so hide it while this config screen is open; restore later.
        // Hide the HUD via HudVisibility (InGameHudMixin cancels the HUD render);
        // options.hudHidden is the F1 flag and would also hide the hand.
        if (!hudHidden) {
            com.niuqu.e33chat.render.HudVisibility.push();
            hudHidden = true;
        }
        buildCats();
        scrollWidgets.clear();

        layout = ConfigLayout.centered(width, height);
        treeX = layout.treeLeft();
        treeTop = layout.treeTop();
        treeWidth = layout.treeWidth();
        rowHeight = layout.rowHeight();
        inputWidth = layout.inputWidth();
        dividerX = treeX + treeWidth + UiTokens.SECTION;
        optLabelX = dividerX + UiTokens.SECTION;
        previewX = layout.previewX();
        inputX = previewX - UiTokens.COMPACT - inputWidth;
        widgetCounts.clear();

        rightPane.setOffset(MathHelper.clamp(rightPane.offset(), 0, calcMaxScroll()));
        treePane.setOffset(MathHelper.clamp(treePane.offset(), 0, calcTreeMaxScroll()));

        int y = viewTop() - rightPane.offset();
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + layout.controlOffset();
            List<ClickableWidget> widgets = opt.multiFactory() == null
                ? List.of(opt.factory().create(cy)) : opt.multiFactory().create(cy);
            widgetCounts.add(widgets.size());
            for (ClickableWidget w : widgets) {
                w.visible = cy >= viewTop() && cy + 20 <= viewBottom();
                scrollWidgets.add(addDrawableChild(w));
            }
            y += rowHeight * opt.rows();
        }

        doneBtn = addDrawableChild(new GlassButton(this::c, ScreenTexts.DONE, btn -> doClose(), width / 2 - 100, layout.bottom() - UiTokens.LG - 20, 200, 20));
        exitBtn = addDrawableChild(new GlassButton(this::c, Text.translatable("e33chat.config.exit"), btn -> doExit(), width / 2 - 100 - UiTokens.SM, layout.bottom() - UiTokens.LG - 20, 100, 20));
        saveBtn = addDrawableChild(new GlassButton(this::c, Text.translatable("e33chat.config.save"), btn -> doClose(), width / 2 + UiTokens.SM, layout.bottom() - UiTokens.LG - 20, 100, 20));
    }

    private void switchCategory(int idx) {
        boolean same = idx == selectedCat && selectedSub == -1;
        selectedCat = idx;
        selectedSub = -1;
        expanded[idx] = true;
        if (!same) rebuild();
    }

    private void selectSub(int catIdx, int sub) {
        boolean same = catIdx == selectedCat && sub == selectedSub;
        selectedCat = catIdx;
        selectedSub = sub;
        expanded[catIdx] = true;
        if (!same) rebuild();
    }

    private void rebuild() {
        rightPane.setOffset(0);
        setFocused(null);
        clearChildren();
        init();
    }

    private List<Opt> visibleOpts() {
        List<Opt> all = cats.get(selectedCat).opts();
        if (selectedSub < 0) return all;
        List<Opt> out = new ArrayList<>();
        int seen = 0;
        boolean in = false;
        for (Opt o : all) {
            if (o.isHeader()) {
                if (seen == selectedSub) { in = true; seen++; continue; }
                if (in) break;
                seen++;
                continue;
            }
            if (in) out.add(o);
        }
        return out;
    }

    // ---- widget factories ----

    private List<ClickableWidget> themeButtons(int y) {
        List<ClickableWidget> buttons = new java.util.ArrayList<>();
        var presets = ChatBubbleTheme.values();
        for (var preset : presets) {
            int x = inputX + preset.ordinal() * inputWidth / presets.length;
            int end = inputX + (preset.ordinal()+1) * inputWidth / presets.length;
            var label = Text.translatable("e33chat.theme." + preset.name().toLowerCase(java.util.Locale.ROOT));
            buttons.add(new GlassButton(this::c, label, button -> theme = preset, x, y, end-x-UiTokens.XS, 20).swatch(preset));
        }
        return buttons;
    }

    // Animation style cycle buttons (SLIDE → FADE → ZOOM → NONE → ...)
    private ButtonWidget mkStyleButton(int y, java.util.function.Supplier<String> getter, java.util.function.Consumer<String> setter) {
        return new GlassButton(this::c,
            Text.translatable("e33chat.config.anim_style." + getter.get()),
            btn -> {
                AnimationStyle[] values = AnimationStyle.values();
                int next = (java.util.Arrays.asList(values).indexOf(AnimationStyle.valueOf(getter.get().toUpperCase())) + 1) % values.length;
                setter.accept(values[next].name().toLowerCase(java.util.Locale.ROOT));
                btn.setMessage(Text.translatable("e33chat.config.anim_style." + getter.get()));
            }
        , inputX, y, inputWidth, 20);
    }

    // 色板点击写入 hex 字段（注册表行的 Ref 均为字符串）
    @SuppressWarnings("unchecked")
    private static void setHexValue(Ref<?> ref, String hex) {
        ((Ref<String>) ref).setter().accept(hex);
    }

    private ButtonWidget mkBoolButton(int y, java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter) {
        boolean v = getter.getAsBoolean();
        return new GlassButton(this::c,
            v ? ScreenTexts.ON : ScreenTexts.OFF,
            btn -> {
                boolean nv = !getter.getAsBoolean();
                setter.accept(nv);
                btn.setMessage(nv ? ScreenTexts.ON : ScreenTexts.OFF);
            }
        , inputX + inputWidth - UiTokens.SWITCH_W, y, UiTokens.SWITCH_W, 20);
    }

    private SliderWidget mkIntSlider(int y, java.util.function.IntSupplier getter, java.util.function.IntConsumer setter, int min, int max) {
        return new IntSlider(inputX, y, inputWidth, 20, getter, setter, min, max);
    }

    private class IntSlider extends SliderWidget {
        private final java.util.function.IntSupplier getter;
        private final java.util.function.IntConsumer setter;
        private final int min, max;

        IntSlider(int x, int y, int w, int h, java.util.function.IntSupplier getter, java.util.function.IntConsumer setter, int min, int max) {
            super(x, y, w, h, Text.literal(String.valueOf(getter.getAsInt())),
                (getter.getAsInt() - min) / (double) (max - min));
            this.getter = getter;
            this.setter = setter;
            this.min = min;
            this.max = max;
        }

        @Override
        public void renderWidget(DrawContext g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth();
            int thumb = x + UiTokens.SM + (int) Math.round(value * (w - UiTokens.LG));
            var colors = c();
            float level = feedback.level(this, UiFeedback.Family.FIELD, isHovered(), isFocused());
            RoundRectRenderer.control(g, x, y, x+w, y+20, UiFeedback.Family.FIELD.radius, colors.field(level));
            UiLabel.centered(g, getMessage().getString(), x+w/2, y+UiTokens.MD, w-UiTokens.LG, colors.textPrimary());
            RoundRectRenderer.fill(g, x+UiTokens.SM, y+14, x+w-UiTokens.SM, y+17, 1.5f, colors.textMuted());
            RoundRectRenderer.fill(g, x+UiTokens.SM, y+14, thumb, y+17, 1.5f, ACCENT);
            int r = 3 + Math.round(level);
            RoundRectRenderer.control(g, thumb-r, y+15-r, thumb+r, y+15+r, r, ACCENT);
        }

        @Override
        protected void applyValue() {
            setter.accept((int) Math.round(min + value * (max - min)));
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.literal(String.valueOf(getter.getAsInt())));
        }
    }

    private static final int[] TIME_SEP_PRESETS = {1, 5, 10, 15, 30, 0};

    private ButtonWidget mkTimeSepButton(int y) {
        int cur = timeSeparatorMinutes;
        String label = cur == 0 ? Text.translatable("e33chat.config.time_separator.disable").getString()
            : cur + " " + Text.translatable("e33chat.config.time_separator.minute").getString();
        return new GlassButton(this::c, Text.literal(label), btn -> {
            int idx = -1;
            for (int i = 0; i < TIME_SEP_PRESETS.length; i++) {
                if (TIME_SEP_PRESETS[i] == timeSeparatorMinutes) { idx = i; break; }
            }
            int next = TIME_SEP_PRESETS[(idx + 1) % TIME_SEP_PRESETS.length];
            timeSeparatorMinutes = next;
            String nl = next == 0 ? Text.translatable("e33chat.config.time_separator.disable").getString()
                : next + " " + Text.translatable("e33chat.config.time_separator.minute").getString();
            btn.setMessage(Text.literal(nl));
        }, inputX, y, inputWidth, 20);
    }

    /** Single-button background-image row: label follows the configured state.
     *  Empty = "Browse…" (opens the file dialog), set = "Clear" (resets it).
     *  Rebuilds the row so the label flips immediately after the action. */
    /**
     * Browse… when unset; "Adjust framing" + "Clear" once a picture is chosen.
     * Picking a picture opens the framing editor straight away — a wide image
     * over this narrow panel almost always needs framing, so making the user
     * find it in a second step would just be a hidden feature.
     */
    private List<ClickableWidget> mkBgImageWidgets(int y, Ref<String> ref) {
        String cur = ref.getter().get();
        boolean hasImage = cur != null && !cur.isBlank();
        List<ClickableWidget> out = new ArrayList<>();
        if (!hasImage) {
            out.add(new GlassButton(this::c, Text.translatable("e33chat.config.panel_bg_browse"), b ->
                com.niuqu.e33chat.compat.NativeFileDialog.pickImage(f -> {
                    if (f == null || !f.isFile()) return;
                    ref.setter().accept(f.getAbsolutePath());
                    client.setScreen(new com.niuqu.e33chat.ui.PanelCropScreen(this));
                }), inputX, y, inputWidth, 20));
            return out;
        }
        int half = (inputWidth - UiTokens.SM) / 2;
        out.add(new GlassButton(this::c, Text.translatable("e33chat.config.panel_bg_adjust"), b ->
            client.setScreen(new com.niuqu.e33chat.ui.PanelCropScreen(this)), inputX, y, half, 20));
        out.add(new GlassButton(this::c, Text.translatable("e33chat.config.panel_bg_clear"), b -> {
            ref.setter().accept("");
            // Framing belongs to the picture; dropping the picture drops it too.
            panelBgCrop = "";
            rebuild();
        }, inputX + half + UiTokens.SM, y, inputWidth - half - UiTokens.SM, 20));
        return out;
    }

    private TextFieldWidget mkHexBox(int y, String initial, java.util.function.Consumer<String> onChange) {
        TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth, 20, Text.literal(""));
        box.setText(initial);
        box.setMaxLength(7);
        box.setChangedListener(s -> {
            if (!s.matches("#?[0-9a-fA-F]{0,6}")) return;
            if (s.length() == 6 && !s.startsWith("#")) {
                box.setText("#" + s);
                onChange.accept("#" + s);
            } else if (s.length() == 7) {
                onChange.accept(s);
            }
        });
        return box;
    }

    private TextFieldWidget mkIntBox(int y, boolean zoom, String initial, int min, int max, int maxLen, java.util.function.IntConsumer onChange) {
        TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth, 20, Text.literal(""));
        box.setText(zoom ? UiViewport.multiplier(Integer.parseInt(initial)) : initial);
        box.setMaxLength(zoom ? 5 : maxLen);
        box.setChangedListener(s -> {
            if (!zoom && !s.matches("\\d*")) return;
            try {
                int v = zoom ? UiViewport.percent(s) : Integer.parseInt(s);
                if (v >= min && v <= max) onChange.accept(v);
            } catch (NumberFormatException ignored) {}
        });
        return box;
    }

    private TextFieldWidget mkPatternBox(int y, List<String> initial, java.util.function.Consumer<List<String>> onChange) {
        TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth, 20, Text.literal(""));
        box.setText(String.join(", ", initial));
        box.setMaxLength(200);
        box.setChangedListener(s -> {
            List<String> parts = new ArrayList<>();
            for (String part : s.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) parts.add(trimmed);
            }
            onChange.accept(parts);
        });
        return box;
    }

    // ---- rendering ----

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float partialTick) {
        var previous = viewport.enter();
        g.getMatrices().push();
        try {
            g.getMatrices().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY), partialTick);
        } finally {
            g.getMatrices().pop();
            UiViewport.restore(previous);
        }
    }

    private UiViewport viewport;

    private void renderInterface(DrawContext g, int mouseX, int mouseY, float partialTick) {
        tickAnims();
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        var colors = c();
        int right = layout.right(), top = layout.top();
        RoundRectRenderer.floatingPanel(g, layout.left(), top, layout.width(), layout.height(), colors.popupBg(), 1f);
        RoundRectRenderer.fill(g, treeX-UiTokens.TIGHT, treeTop-UiTokens.TIGHT, dividerX, viewBottom()+UiTokens.XS, UiTokens.SURFACE_RADIUS, colors.sidebarBg());
        RoundRectRenderer.fill(g, dividerX+UiTokens.TIGHT, treeTop-UiTokens.TIGHT, right-UiTokens.SM, viewBottom()+UiTokens.XS, UiTokens.SURFACE_RADIUS, colors.panelBg());
        int changed = changeCount();
        UiLabel.draw(g, title.getString(), Style.HEADING, treeX+UiTokens.TIGHT, top+14,
            changed == 0 ? layout.width()-UiTokens.MARGIN : layout.width()-122, colors.configTitle(), false);
        if (changed > 0)
            UiLabel.draw(g, Text.translatable("e33chat.config.changed", changed).getString(), Style.META,
                right-UiTokens.XL, top+14, 92, colors.textSecondary(), true);

        RoundRectRenderer.clip(g, treeX, treeTop, dividerX, viewBottom());
        int ly = treeTop - treePane.offset();
        for (int i = 0; i < cats.size(); i++) {
            drawTreeRow(g, cats.get(i).key(), ly, i, -1, mouseX, mouseY);
            ly += CAT_ROW_H;
            if (!expanded[i]) continue;
            int sub = 0;
            for (Opt o : cats.get(i).opts()) {
                if (!o.isHeader()) continue;
                drawTreeRow(g, o.key(), ly, i, sub++, mouseX, mouseY);
                ly += SUB_ROW_H;
            }
        }
        g.disableScissor();
        drawBar(g, tTrackX(), treeTop, viewBottom(), tTotalH(), treePane.offset(), calcTreeMaxScroll(), mouseX, mouseY, treePane.dragging());
        if (showPreview()) drawBubblePreview(g);

        String tooltipKey = null;
        RoundRectRenderer.clip(g, optLabelX-UiTokens.SM, viewTop(), rTrackX(), viewBottom());
        int y = viewTop() - rightPane.offset();
        for (Opt opt : visibleOpts()) {
            int h = opt.isHeader() ? HEADER_H : rowHeight * opt.rows();
            if (y >= viewBottom()) break;
            if (y+h <= viewTop()) { y += h; continue; }
            String label = Text.translatable(opt.key()).getString();
            if (opt.isHeader()) {
                RoundRectRenderer.fill(g, optLabelX, y+11, optLabelX+UiTokens.TIGHT, y+21, 1.5f, ACCENT);
                UiLabel.draw(g, label, Style.HEADING, optLabelX+UiTokens.LG, y+UiTokens.FRAME, optAreaW(), colors.textPrimary(), false);
                y += h;
                continue;
            }
            boolean hover = mouseX >= optLabelX-UiTokens.SM && mouseX < rTrackX()-UiTokens.XS && mouseY >= viewTop()
                && mouseY < viewBottom() && mouseY >= y && mouseY < y+h-UiTokens.XS;
            RoundRectRenderer.fill(g, optLabelX-UiTokens.SM, y, rTrackX()-UiTokens.XS, y+h-UiTokens.XS, UiFeedback.Family.ROW.radius,
                colors.row(feedback.level(opt.key(), UiFeedback.Family.ROW, hover, false)));
            int labelEnd = layout.stacked() ? rTrackX()-UiTokens.MD : inputX-UiTokens.COMPACT;
            int labelY = y + (layout.stacked() ? 9 : opt.previewColor() == null ? 15 : 9);
            UiLabel.draw(g, label, Style.LABEL, optLabelX, labelY, labelEnd-optLabelX, colors.configLabel(), false);
            if (hover && mouseX < labelEnd && mouseY < labelY+UiTokens.LG) tooltipKey = opt.key() + ".desc";
            if (opt.previewColor() != null) {
                drawPreview(g, y + layout.controlOffset()+UiTokens.TIGHT, opt.previewColor().get());
                for (int i = 0; i < PALETTE.length; i++) {
                    int bx = paletteX() + i*UiTokens.SECTION, by = y + layout.paletteOffset();
                    boolean overChip = hover && mouseX >= bx && mouseX < bx + UiTokens.LG
                        && mouseY >= by && mouseY < by + UiTokens.LG;
                    boolean chosen = PALETTE[i].equalsIgnoreCase(opt.previewColor().get());
                    float chip = feedback.level(opt.key() + ":palette:" + i, UiFeedback.Family.ACTION, overChip, chosen);
                    int outline = UiFeedback.tint(chosen ? ACCENT : colors.textMuted(), colors.textPrimary(), chip * .8f);
                    RoundRectRenderer.control(g, bx, by, bx+UiTokens.LG, by+UiTokens.LG, UiTokens.TIGHT, outline);
                    RoundRectRenderer.fill(g, bx+1, by+1, bx+UiTokens.LG-1, by+UiTokens.LG-1, 2,
                        ChatBubbleConfig.parseHexColor(PALETTE[i], 0xFF000000));
                }
            }
            y += h;
        }
        g.disableScissor();
        drawBar(g, rTrackX(), viewTop(), viewBottom(), rTotalH(), rightPane.offset(), calcMaxScroll(), mouseX, mouseY, rightPane.dragging());
        doneBtn.visible = changed == 0;
        exitBtn.visible = saveBtn.visible = changed > 0;
        super.render(g, mouseX, mouseY, partialTick);

        if (tooltipKey != null) {
            var lines = BodyText.wrap(Text.translatable(tooltipKey), textRenderer, 190);
            int tw = 2 * UiTokens.LG;
            for (var line : lines) tw = Math.max(tw, BodyText.width(line, textRenderer) + 2 * UiTokens.LG);
            int th = lines.size()*12 + UiTokens.SECTION;
            int tx = Math.max(UiTokens.SM, Math.min(mouseX+UiTokens.LG, width-tw-UiTokens.SM));
            int ty = mouseY+th+UiTokens.SECTION+UiTokens.SM < height ? mouseY+UiTokens.SECTION : Math.max(UiTokens.SM, mouseY-th-UiTokens.MD);
            RoundRectRenderer.floatingPanel(g, tx, ty, tw, th, colors.popupBg(), 1f);
            int row = ty+UiTokens.COMPACT+UiTokens.XS;
            for (var line : lines) {
                BodyText.desktop(line).draw(g, line, tx+UiTokens.LG, row, colors.textPrimary());
                row += 12;
            }
        }
    }

    private void drawBubblePreview(DrawContext g) {
        int top = treeTop;
        int other = ChatBubbleConfig.parseHexColor(otherBubbleColor, 0xFF4A4A4A);
        int own = ChatBubbleConfig.parseHexColor(ownBubbleColor, ACCENT);
        int otherT = ChatBubbleConfig.parseHexColor(otherTextColor, 0xFFFFFFFF);
        int ownT = ChatBubbleConfig.parseHexColor(ownTextColor, 0xFFFFFFFF);
        float rad = bubbleCornerRadius;
        Text otherMsg = Text.translatable("e33chat.config.preview.sample_other");
        Text ownMsg = Text.translatable("e33chat.config.preview.sample_own");
        int w = Math.min(130, optAreaW());
        int mx = optLabelX + optAreaW() - w;
        RoundRectRenderer.fill(g, optLabelX, top+ConfigLayout.PREVIEW_OTHER_Y, optLabelX+w, top+ConfigLayout.PREVIEW_OTHER_Y+UiTokens.FRAME, rad, other);
        UiLabel.centered(g, otherMsg.getString(), optLabelX+w/2, top+ConfigLayout.PREVIEW_OTHER_Y+UiTokens.FRAME/2, w-UiTokens.LG, otherT);
        RoundRectRenderer.fill(g, mx, top+ConfigLayout.PREVIEW_OWN_Y, mx+w, top+ConfigLayout.PREVIEW_OWN_Y+UiTokens.FRAME, rad, own);
        UiLabel.centered(g, ownMsg.getString(), mx+w/2, top+ConfigLayout.PREVIEW_OWN_Y+UiTokens.FRAME/2, w-UiTokens.LG, ownT);
        RoundRectRenderer.rect(g, optLabelX, top+PREVIEW_H-UiTokens.HAIRLINE, rTrackX()-UiTokens.SM, top+PREVIEW_H, c().divider());
    }

    private void drawPreview(DrawContext g, int y, String hex) {
        RoundRectRenderer.control(g, previewX, y, previewX+14, y+14, 5, c().textMuted());
        RoundRectRenderer.fill(g, previewX+UiTokens.HAIRLINE, y+UiTokens.HAIRLINE, previewX+UiTokens.FIELD_INSET-UiTokens.HAIRLINE, y+UiTokens.FIELD_INSET-UiTokens.HAIRLINE, 4,
            ChatBubbleConfig.parseHexColor(hex, 0xFF000000));
    }

    private void drawTreeRow(DrawContext g, String key, int y, int cat, int sub, int mx, int my) {
        boolean root = sub < 0;
        int x = treeX + (root ? 0 : ConfigLayout.TREE_INDENT), end = treeX + treeWidth;
        int h = root ? CAT_ROW_H : SUB_ROW_H;
        if (y+h <= treeTop || y >= viewBottom()) return;
        boolean selected = selectedCat == cat && (root || selectedSub == sub);
        boolean hot = mx >= x && mx < end && my >= treeTop && my < viewBottom() && my >= y && my < y+h;
        var colors = c();
        float level = feedback.level(key, UiFeedback.Family.ROW, hot, selected);
        if (level > 0)
            RoundRectRenderer.fill(g, x, y, end, y+h-UiTokens.HAIRLINE, UiFeedback.Family.ROW.radius,
                    UiFeedback.emphasis(selected ? colors.sidebarItemSelected() : colors.sidebarItemHover(), level, 1f));
        int cy = y+h/2;
        if (root) {
            int arrow = com.niuqu.e33chat.render.SvgIcons.id(expanded[cat] ? "down" : "right");
            RoundRectRenderer.fill(g, x+UiTokens.TIGHT, cy-UiTokens.COMPACT, x+13, cy+UiTokens.COMPACT, -arrow, colors.textSecondary());
            String icon = switch (key) {
                case "e33chat.config.cat.chat" -> "chat_icon";
                case "e33chat.config.cat.sidebar" -> "profile";
                case "e33chat.config.cat.hud" -> "menu";
                case "e33chat.config.cat.notify" -> "quick_chat";
                default -> "settings";
            };
            RoundRectRenderer.fill(g, x+UiTokens.FRAME, cy-UiTokens.MD, x+UiTokens.FRAME+UiTokens.XL, cy+UiTokens.MD, -com.niuqu.e33chat.render.SvgIcons.id(icon),
                selected ? colors.configSection() : colors.textSecondary());
        } else if (selected) {
            RoundRectRenderer.fill(g, x+UiTokens.XS, cy-UiTokens.SM, x+UiTokens.SM, cy+UiTokens.SM, UiTokens.HAIRLINE_RADIUS, ACCENT);
        }
        int tx = x + (root ? UiTokens.FRAME + UiTokens.XL + UiTokens.SM : UiTokens.XL);
        UiLabel.draw(g, Text.translatable(key).getString(), root ? Style.LABEL : Style.META,
            tx, cy, end-tx-UiTokens.XS, selected ? colors.textPrimary() : colors.textSecondary(), false);
    }

    @Override
    public void renderBackground(DrawContext g, int mouseX, int mouseY, float partialTick) {
        // no-op：背景已在 render() 开头画，避免 1.21.1 batch 缓冲叠暗文字
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        int w = SCROLLBAR_W;
        int rMax = calcMaxScroll();
        if (rMax > 0 && mouseX >= rTrackX() && mouseX < rTrackX() + w
                && mouseY >= viewTop() && mouseY < viewBottom()) {
            int th = sbThumbH(rTrackH(), rTotalH());
            int ty = sbThumbY(viewTop(), rTrackH(), th, rightPane.offset(), rMax);
            if (mouseY < ty) startR(rightPane.offset() - rTrackH(), 120);
            else if (mouseY > ty + th) startR(rightPane.offset() + rTrackH(), 120);
            else rightPane.dragStart((int) mouseY, rightPane.offset());
            return true;
        }
        int tMax = calcTreeMaxScroll();
        if (tMax > 0 && mouseX >= tTrackX() && mouseX < tTrackX() + w
                && mouseY >= treeTop && mouseY < viewBottom()) {
            int th = sbThumbH(tTrackH(), tTotalH());
            int ty = sbThumbY(treeTop, tTrackH(), th, treePane.offset(), tMax);
            if (mouseY < ty) startT(treePane.offset() - tTrackH(), 120);
            else if (mouseY > ty + th) startT(treePane.offset() + tTrackH(), 120);
            else treePane.dragStart((int) mouseY, treePane.offset());
            return true;
        }
        if (button == 0 && mouseY >= treeTop && mouseY < viewBottom()) {
            int ly = treeTop - treePane.offset();
            for (int i = 0; i < cats.size(); i++) {
                if (mouseY >= ly && mouseY < ly + CAT_ROW_H && mouseX >= treeX && mouseX < treeX + treeWidth) {
                    if (mouseX < treeX + UiTokens.FRAME) {
                        expanded[i] = !expanded[i];
                    } else {
                        switchCategory(i);
                    }
                    return true;
                }
                ly += CAT_ROW_H;
                if (expanded[i]) {
                    int sub = 0;
                    for (Opt o : cats.get(i).opts()) {
                        if (!o.isHeader()) continue;
                        if (mouseY >= ly && mouseY < ly + SUB_ROW_H && mouseX >= treeX + ConfigLayout.TREE_INDENT && mouseX < treeX + treeWidth) {
                            selectSub(i, sub);
                            return true;
                        }
                        sub++;
                        ly += SUB_ROW_H;
                    }
                }
            }

            int px = paletteX();
            if (mouseY >= viewTop() && mouseX >= px && mouseX < px + PALETTE_W && (mouseX-px) % UiTokens.SECTION < UiTokens.LG) {
                int y = viewTop() - rightPane.offset();
                int wi = 0, row = 0;
                for (Opt opt : visibleOpts()) {
                    if (opt.isHeader()) { y += HEADER_H; continue; }
                    if (opt.previewColor() != null && mouseY >= y + layout.paletteOffset() && mouseY < y + layout.paletteOffset() + UiTokens.LG) {
                        int idx = MathHelper.clamp((int) (mouseX - px) / UiTokens.SECTION, 0, PALETTE.length - 1);
                        String hex = PALETTE[idx];
                        feedback.press(opt.key() + ":palette:" + idx, net.minecraft.util.Util.getMeasuringTimeMs());
                        Ref<?> ref = opt.value();
                        if (ref != null && ref.getter().get() instanceof String)
                            setHexValue(ref, hex);
                        if (wi < scrollWidgets.size() && scrollWidgets.get(wi) instanceof TextFieldWidget eb)
                            eb.setText(hex);
                        return true;
                    }
                    wi += widgetCounts.get(row++);
                    y += rowHeight * opt.rows();
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        if (mouseX < treeX-UiTokens.TIGHT || mouseX >= layout.right()-UiTokens.SM || mouseY >= viewBottom()
                || mouseY < (mouseX < dividerX ? treeTop : viewTop())) return false;
        if (mouseX < dividerX) {
            if (calcTreeMaxScroll() <= 0) return false;
            treePane.wheel(scrollY, calcTreeMaxScroll(), 120);
            return true;
        }
        if (calcMaxScroll() <= 0) return false;
        rightPane.wheel(scrollY, calcMaxScroll(), 120);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        dx = viewport.logical(dx);
        dy = viewport.logical(dy);
        if (rightPane.dragging()) {
            rightPane.dragTo((int) mouseY, rTrackH(), rTotalH(), calcMaxScroll(), 80);
            return true;
        }
        if (treePane.dragging()) {
            treePane.dragTo((int) mouseY, tTrackH(), tTotalH(), calcTreeMaxScroll(), 80);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        rightPane.dragEnd();
        treePane.dragEnd();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void doClose() {
        saveAll();
        // 纹理走 drawTexture(Identifier) 懒加载，配置改动无需重新烘焙
        client.setScreen(lastScreen);
    }

    private void doExit() {
        revertAll();
        client.setScreen(lastScreen);
    }

    @Override
    public void removed() {
        UiLabel.clear();
        if (hudHidden) {
            com.niuqu.e33chat.render.HudVisibility.pop();
            hudHidden = false;
        }
        super.removed();
    }

    @Override
    public void close() {
        int changed = changeCount();
        if (changed > 0) {
            client.setScreen(new GlassConfirmScreen((BooleanConsumer) confirmed -> {
                if (confirmed) doExit();
                else client.setScreen(this);
            },
                Text.translatable("e33chat.config.discard.title"),
                Text.translatable("e33chat.config.discard.message", changed)));
        } else {
            doClose();
        }
    }
}
