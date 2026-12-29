package com.niuqu.e33chat.config;

import com.niuqu.e33chat.render.GlassMode;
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
    private final UiFeedback.Track categoryPosition = new UiFeedback.Track();
    private final Screen lastScreen;
    /** True while this screen has pushed its HUD-hide request (see init/removed). */
    private boolean hudHidden;

    private ChatBubbleTheme.Colors c() {
        return theme.colors();
    }

    private static final int HEADER_H = 28;
    private static final int SCROLLBAR_W = 6;

    private ConfigLayout layout;
    private final List<Integer> widgetCounts = new ArrayList<>();
    private int treeTop, treeX, treeWidth, inputWidth;
    private int dividerX, optLabelX, inputX;
    private static final String APPEARANCE = "e33chat.config.cat.appearance";
    private int selectedCat;
    private int notificationPage;
    private final List<GlassButton> notificationTabs = new ArrayList<>();
    private final int[] notificationOffsets = new int[3];
    private String playerDraft = "";
    private TextFieldWidget playerInput;
    private GlassButton glassButton;
    private GlassButton addPlayer;
    private static final String SETTINGS = "e33chat.config.";

    private ColorPicker picker;
    private final com.niuqu.e33chat.render.SmoothScrollPane rightPane = new com.niuqu.e33chat.render.SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    private final com.niuqu.e33chat.render.SmoothScrollPane treePane = new com.niuqu.e33chat.render.SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    private final List<ClickableWidget> scrollWidgets = new ArrayList<>();

    // ---- mutable copies (loadFromConfig → widget edits → saveToConfig) ----
    private ChatBubbleTheme theme;
    private GlassMode glassMode;
    private boolean enabled, redDotEnabled, hideChatIcon, animationEnabled;
    private int hudIconX, hudIconY;
    private boolean systemChatAsBubble;
    private boolean antiSpam, chatHistoryEnabled;
    private boolean receiveImages;
    private String uploadUrl = "";
    private String panelBgImage = "";
    private int panelBgOpacity = 100;
    private int panelBgBrightness = 100;
    private String panelBgCrop = "";
    private boolean soundPublic, soundSystem, soundWhisper;
    private boolean debugLog, preserveInput, colorCodes, closeChatOnSend;
    private boolean mentionBannerEnabled, systemBannerEnabled, mentionSoundEnabled, mentionRequireAt, mentionWhisperBanner;
    private boolean blurEnabled, ownMentionNotify, ownQuoteNotify, ownWhisperNotify;
    private int mentionBannerDuration, timeSeparatorMinutes;
    private int chromeOpacity, popupOpacity, controlOpacity, railOpacity;
    private int uiRadius, cardOpacity, blurStrength, uiScale, panelWidth, sidebarWidth, bubbleCornerRadius, panelOpacity, soundVolume, bannerCornerRadius, bannerOpacity;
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

    private boolean showPreview() {
        return cats.get(selectedCat).key().equals(APPEARANCE)
            && viewBottom() - treeTop >= layout.previewHeight() + HEADER_H + rowHeight();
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
        tracked.add(track(() -> panelBgCrop, v -> panelBgCrop = v));
        for (OptionDef d : options.values()) {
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
            panelWidth, sidebarWidth, uiRadius, uiScale, panelFullscreen, twelveHour, bubbleCornerRadius, ownBubbleColor, otherBubbleColor, ownTextColor, otherTextColor,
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
            panelBgImage, panelBgOpacity, panelBgBrightness, panelBgCrop, glassMode, blurStrength, cardOpacity, chromeOpacity, popupOpacity, controlOpacity, railOpacity));
    }

    private void loadFromConfig() {
        var cfg = ChatBubbleClientSetup.config();
        theme = ChatBubbleTheme.preset(cfg.theme());
        glassMode = cfg.glassMode();
        chromeOpacity = cfg.chromeOpacity();
        popupOpacity = cfg.popupOpacity();
        controlOpacity = cfg.controlOpacity();
        railOpacity = cfg.railOpacity();

        blurStrength = cfg.blurStrength();
        cardOpacity = cfg.cardOpacity();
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
        timeSeparatorMinutes = cfg.timeSeparatorMinutes(); panelWidth = cfg.panelWidth(); sidebarWidth = cfg.sidebarWidth(); uiScale = cfg.uiScale();
        panelFullscreen = cfg.panelFullscreen();
        twelveHour = cfg.twelveHour();
        uiRadius = cfg.uiRadius();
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
        panelBgBrightness = cfg.panelBgBrightness() != null ? cfg.panelBgBrightness() : 100;
        panelBgCrop = cfg.panelBgCrop() != null ? cfg.panelBgCrop() : "";
        hideRepeatedAvatars = cfg.hideRepeatedAvatars() != null && cfg.hideRepeatedAvatars();
    }

    // ---- ChatScrollbar geometry inline ----
    private static int sbThumbH(int trackH, int totalH) {
        return com.niuqu.e33chat.render.ChatScrollbar.thumbHeight(trackH, totalH);
    }
    private static int sbThumbY(int top, int trackH, int th, int offset, int maxScroll) {
        if (maxScroll <= 0 || trackH <= th) return top;
        return top + (int) ((long) (trackH - th) * offset / maxScroll);
    }
    private static boolean sbHovering(int mx, int my, int tx, int ty, int th) {
        return mx >= tx && mx < tx + SCROLLBAR_W && my >= ty && my < ty + th;
    }

    // Chatsheet geometry helpers (scrollbar width constant from render/ChatScrollbar)
    private int rTrackX() { return layout.panelRight() - ConfigLayout.PAD - (calcMaxScroll() > 0 ? SCROLLBAR_W : 0); }
    private int rTrackH() { return viewBottom() - viewTop(); }
    private int rTotalH() { return calcMaxScroll() + rTrackH(); }
    private int tTrackX() { return layout.navRight() - ConfigLayout.PAD - SCROLLBAR_W; }
    private int tTrackH() { return viewBottom() - treeTop; }
    private int tTotalH() { return calcTreeMaxScroll() + tTrackH(); }

    private void startR(float target, int dur) {
        rightPane.animateTo(target, calcMaxScroll(), dur);
    }

    private void startT(float target, int dur) {
        treePane.animateTo(target, calcTreeMaxScroll(), dur);
    }

    private void tickAnims() {
        boolean motion = com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled();
        rightPane.tick(calcMaxScroll(), motion);
        treePane.tick(calcTreeMaxScroll(), motion);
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
        RoundRectRenderer.inset(g, trackX+UiTokens.HAIRLINE, top, trackX+w-UiTokens.HAIRLINE, bot, UiTokens.DOT_RADIUS, c().divider());
        RoundRectRenderer.inset(g, trackX, ty, trackX+w, ty+th, UiTokens.SCROLL_RADIUS, hot ? c().scrollbarHover() : c().scrollbar());
    }

    private void relayoutWidgets() {
        int y = viewTop() - rightPane.offset();
        int wi = 0, row = 0;
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + controlOffset();
            int count = widgetCounts.get(row++);
            for (int k = 0; k < count; k++) {
                ClickableWidget w = scrollWidgets.get(wi++);
                w.setY(cy);
                w.visible = cy < viewBottom() && cy + w.getHeight() > viewTop();
                if (!w.visible && getFocused() == w) setFocused(null);
            }
            y += rowHeight() * opt.rows();
        }
    }

    private int optAreaW() { return rTrackX() - optLabelX - (calcMaxScroll() > 0 ? UiTokens.XS : 0); }
    private int rowHeight() {
        return notifications() && !layout.stacked() ? 22 : layout.rowHeight();
    }
    private int controlOffset() {
        return notifications() && !layout.stacked() ? 1 : layout.controlOffset();
    }
    private int viewTop() {
        if (notifications()) return treeTop + SettingsPages.TAB_HEIGHT;
        return showPreview() ? treeTop + layout.previewHeight() : treeTop;
    }
    private int viewBottom() { return layout.viewBottom(); }

    private int calcMaxScroll() {
        return Math.max(0, viewTop() + contentHeight - viewBottom());
    }

    private int calcTreeMaxScroll() {
        return Math.max(0, cats.size() * layout.categoryHeight() - tTrackH());
    }

    // ---- UI construction ----

    // ===== OptionDef 注册表（2.3.15，D4）=====
    // 单一事实来源：注册表描述"哪个配置键放哪个 GUI 行"。配置键名/默认值/范围
    // 仍在 ChatBubbleConfig 原样保留（红线不动）。buildCats() / trackConfigFields()
    // / 色板点击全部由注册表派生，杜绝手写清单漂移。
    // Fabric 无 ModConfigSpec：Ref 是字段的 getter/setter 对（Screen 的 mutable copies）。
    // 注册表引实例字段，故非 static；lambda 惰性求值，loadFromConfig 前只建引用。
    private enum Kind { BOOL, SLIDER, HEX, TEXT, PATTERN, ENUM_CYCLE, GLASS, THEME_CYCLE, TIME_SEP, BG_IMAGE }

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
                             int min, int max, Supplier<String> previewColor) {
        static OptionDef bool(String key, Ref<Boolean> r) {
            return new OptionDef(key, Kind.BOOL, r, 0, 0, null);
        }
        static OptionDef slider(String key, Ref<Integer> r, int min, int max) {
            return new OptionDef(key, Kind.SLIDER, r, min, max, null);
        }
        static OptionDef hex(String key, Ref<String> r) {
            return new OptionDef(key, Kind.HEX, r, 0, 0, () -> r.getter().get());
        }
        static OptionDef text(String key, Ref<String> r) {
            return new OptionDef(key, Kind.TEXT, r, 0, 0, null);
        }
        static OptionDef pattern(String key, Ref<List<String>> r) {
            return new OptionDef(key, Kind.PATTERN, r, 0, 0, null);
        }
        static OptionDef enumCycle(String key, Ref<String> r) {
            return new OptionDef(key, Kind.ENUM_CYCLE, r, 0, 0, null);
        }
        static OptionDef themeCycle(String key, Ref<ChatBubbleTheme> r) {
            return new OptionDef(key, Kind.THEME_CYCLE, r, 0, 0, null);
        }
        static OptionDef timeSep(String key, Ref<Integer> r) {
            return new OptionDef(key, Kind.TIME_SEP, r, 0, 0, null);
        }
        /** Single-button row: "Browse…" when empty, "Clear" once a path is set. */
        static OptionDef bgImage(String key, Ref<String> r) {
            return new OptionDef(key, Kind.BG_IMAGE, r, 0, 0, null);
        }
    }

    private final java.util.Map<String, OptionDef> options = List.of(
            OptionDef.themeCycle("e33chat.config.theme", new Ref<>(() -> theme, v -> theme = v)),
            OptionDef.slider("e33chat.config.ui_scale", Ref.i(() -> uiScale, v -> uiScale = v), 75, 200),
            OptionDef.slider("e33chat.config.panel_width", Ref.i(() -> panelWidth, v -> panelWidth = v), 400, 1600),
            OptionDef.slider("e33chat.config.sidebar_width", Ref.i(() -> sidebarWidth, v -> sidebarWidth = v), 88, 320),
            OptionDef.bool("e33chat.config.panel_fullscreen", Ref.b(() -> panelFullscreen, v -> panelFullscreen = v)),
            new OptionDef("e33chat.config.glass", Kind.GLASS, new Ref<>(() -> glassMode, v -> glassMode = v), 0, 0, null),
            OptionDef.bool("e33chat.config.blur_enabled", Ref.b(() -> blurEnabled, v -> blurEnabled = v)),
            OptionDef.slider("e33chat.config.blur_strength", Ref.i(() -> blurStrength, v -> blurStrength = v), 0, 300),
            OptionDef.slider("e33chat.config.ui_radius", Ref.i(() -> uiRadius, v -> uiRadius = v), 0, 30),
            OptionDef.slider("e33chat.config.panel_opacity", Ref.i(() -> panelOpacity, v -> panelOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.chrome_opacity", Ref.i(() -> chromeOpacity, v -> chromeOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.popup_opacity", Ref.i(() -> popupOpacity, v -> popupOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.control_opacity", Ref.i(() -> controlOpacity, v -> controlOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.rail_opacity", Ref.i(() -> railOpacity, v -> railOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.card_opacity", Ref.i(() -> cardOpacity, v -> cardOpacity = v), 70, 100),
            OptionDef.bgImage("e33chat.config.panel_bg_image", Ref.s(() -> panelBgImage, v -> panelBgImage = v)),
            OptionDef.slider("e33chat.config.panel_bg_opacity", Ref.i(() -> panelBgOpacity, v -> panelBgOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.panel_bg_brightness", Ref.i(() -> panelBgBrightness, v -> panelBgBrightness = v), 0, 100),
            OptionDef.slider("e33chat.config.bubble_size", Ref.i(() -> bubbleSize, v -> bubbleSize = v), 5, 14),
            OptionDef.slider("e33chat.config.bubble_corner_radius", Ref.i(() -> bubbleCornerRadius, v -> bubbleCornerRadius = v), 0, 30),
            OptionDef.hex("e33chat.config.own_bubble_color", Ref.s(() -> ownBubbleColor, v -> ownBubbleColor = v)),
            OptionDef.hex("e33chat.config.other_bubble_color", Ref.s(() -> otherBubbleColor, v -> otherBubbleColor = v)),
            OptionDef.hex("e33chat.config.own_text_color", Ref.s(() -> ownTextColor, v -> ownTextColor = v)),
            OptionDef.hex("e33chat.config.other_text_color", Ref.s(() -> otherTextColor, v -> otherTextColor = v)),
            OptionDef.bool("e33chat.config.enabled", Ref.b(() -> enabled, v -> enabled = v)),
            OptionDef.bool("e33chat.config.system_chat_as_bubble", Ref.b(() -> systemChatAsBubble, v -> systemChatAsBubble = v)),
            OptionDef.bool("e33chat.config.anti_spam", Ref.b(() -> antiSpam, v -> antiSpam = v)),
            OptionDef.bool("e33chat.config.receive_images", Ref.b(() -> receiveImages, v -> receiveImages = v)),
            OptionDef.bool("e33chat.config.color_codes", Ref.b(() -> colorCodes, v -> colorCodes = v)),
            OptionDef.slider("e33chat.config.avatar_size", Ref.i(() -> avatarSize, v -> avatarSize = v), 12, 32),
            OptionDef.bool("e33chat.config.hide_repeated_avatars", Ref.b(() -> hideRepeatedAvatars, v -> hideRepeatedAvatars = v)),
            OptionDef.slider("e33chat.config.message_gap", Ref.i(() -> messageGap, v -> messageGap = v), 0, 12),
            OptionDef.bool("e33chat.config.twelve_hour", Ref.b(() -> twelveHour, v -> twelveHour = v)),
            OptionDef.timeSep("e33chat.config.time_separator", Ref.i(() -> timeSeparatorMinutes, v -> timeSeparatorMinutes = v)),
            OptionDef.bool("e33chat.config.animation", Ref.b(() -> animationEnabled, v -> animationEnabled = v)),
            OptionDef.bool("e33chat.config.hide_chat_icon", Ref.b(() -> hideChatIcon, v -> hideChatIcon = v)),
            OptionDef.slider("e33chat.config.hud_icon_x", Ref.i(() -> hudIconX, v -> hudIconX = v), 0, 400),
            OptionDef.slider("e33chat.config.hud_icon_y", Ref.i(() -> hudIconY, v -> hudIconY = v), 0, 400),
            OptionDef.bool("e33chat.config.mention_banner_enabled", Ref.b(() -> mentionBannerEnabled, v -> mentionBannerEnabled = v)),
            OptionDef.bool("e33chat.config.mention_sound_enabled", Ref.b(() -> mentionSoundEnabled, v -> mentionSoundEnabled = v)),
            OptionDef.bool("e33chat.config.mention_require_at", Ref.b(() -> mentionRequireAt, v -> mentionRequireAt = v)),
            OptionDef.bool("e33chat.config.mention_whisper_banner", Ref.b(() -> mentionWhisperBanner, v -> mentionWhisperBanner = v)),
            OptionDef.bool("e33chat.config.sound_whisper", Ref.b(() -> soundWhisper, v -> soundWhisper = v)),
            OptionDef.bool("e33chat.config.system_banner_enabled", Ref.b(() -> systemBannerEnabled, v -> systemBannerEnabled = v)),
            OptionDef.bool("e33chat.config.sound_system", Ref.b(() -> soundSystem, v -> soundSystem = v)),
            OptionDef.slider("e33chat.config.mention_banner_duration", Ref.i(() -> mentionBannerDuration, v -> mentionBannerDuration = v), 2, 10),
            OptionDef.slider("e33chat.config.banner_max_stack", Ref.i(() -> bannerMaxStack, v -> bannerMaxStack = v), 1, 5),
            OptionDef.slider("e33chat.config.banner_corner_radius", Ref.i(() -> bannerCornerRadius, v -> bannerCornerRadius = v), 0, 30),
            OptionDef.slider("e33chat.config.banner_opacity", Ref.i(() -> bannerOpacity, v -> bannerOpacity = v), 0, 100),
            OptionDef.slider("e33chat.config.banner_offset_x", Ref.i(() -> bannerOffsetX, v -> bannerOffsetX = v), -500, 500),
            OptionDef.slider("e33chat.config.banner_offset_y", Ref.i(() -> bannerOffsetY, v -> bannerOffsetY = v), -500, 500),
            OptionDef.bool("e33chat.config.own_mention_notify", Ref.b(() -> ownMentionNotify, v -> ownMentionNotify = v)),
            OptionDef.bool("e33chat.config.own_quote_notify", Ref.b(() -> ownQuoteNotify, v -> ownQuoteNotify = v)),
            OptionDef.bool("e33chat.config.own_whisper_notify", Ref.b(() -> ownWhisperNotify, v -> ownWhisperNotify = v)),
            OptionDef.slider("e33chat.config.sound_volume", Ref.i(() -> soundVolume, v -> soundVolume = v), 0, 100),
            OptionDef.bool("e33chat.config.sound_public", Ref.b(() -> soundPublic, v -> soundPublic = v)),
            OptionDef.pattern("e33chat.config.sidebar_hide_patterns", Ref.l(() -> new ArrayList<>(sidebarHidePatterns), v -> sidebarHidePatterns = v)),
            OptionDef.bool("e33chat.config.chat_history", Ref.b(() -> chatHistoryEnabled, v -> chatHistoryEnabled = v)),
            OptionDef.slider("e33chat.config.history_retention", Ref.i(() -> historyRetentionDays, v -> historyRetentionDays = v), 0, 365),
            OptionDef.bool("e33chat.config.preserve_input", Ref.b(() -> preserveInput, v -> preserveInput = v)),
            OptionDef.bool("e33chat.config.close_chat_on_send", Ref.b(() -> closeChatOnSend, v -> closeChatOnSend = v)),
            OptionDef.text("e33chat.config.upload_url", Ref.s(() -> uploadUrl, v -> uploadUrl = v)),
            OptionDef.bool("e33chat.config.debug_log", Ref.b(() -> debugLog, v -> debugLog = v))).stream().collect(java.util.stream.Collectors.toUnmodifiableMap(OptionDef::key, option -> option));
    private final int[] pageOffsets = new int[SettingsPages.ALL.size()];

    private boolean notifications() { return SettingsPages.ALL.get(selectedCat).name().equals("notify"); }

    private boolean showOpacityDetails;
    private int contentHeight;

    private void buildCats() {
        var visibility = new SettingsPages.Visibility(
                panelFullscreen, !panelBgImage.isBlank(), blurEnabled, !hideChatIcon, chatHistoryEnabled);
        cats = new ArrayList<>();
        for (var page : SettingsPages.ALL) {
            List<Opt> opts = new ArrayList<>();
            if (page.name().equals("notify")) {
                for (String key : SettingsPages.NOTIFICATIONS.get(notificationPage)) {
                    opts.add(optOf(options.get(SETTINGS + key)));
                }
            }
            for (var section : page.sections()) {
                if (section.title().equals("opacity_details")) {
                    opts.add(new Opt(SETTINGS + "opacity_details", y -> new GlassButton(this::c,
                            Text.translatable(SETTINGS + (showOpacityDetails ? "collapse" : "expand")), b -> {
                                showOpacityDetails = !showOpacityDetails;
                                rebuild();
                            }, inputX, y, inputWidth, 20), null));
                    if (!showOpacityDetails) continue;
                } else {
                    opts.add(Opt.header(SETTINGS + "section." + section.title()));
                }
                for (String key : section.keys()) {
                    if (visibility.shows(key)) opts.add(optOf(options.get(SETTINGS + key)));
                }
            }
            if (page.name().equals("chat")) buildBlockedRows(opts);
            cats.add(new Cat(SETTINGS + "cat." + page.name(), opts));
        }
    }

    private void buildBlockedRows(List<Opt> chat) {
        chat.add(Opt.header(SETTINGS + "section.blocked"));
        chat.add(Opt.multi(SETTINGS + "blocked_add", y -> {
            playerInput = new GlassField(this::c, textRenderer, inputX, y, inputWidth - 22, 20, Text.translatable(SETTINGS + "blocked_players")).hint(Text.translatable(SETTINGS + "player_name").getString());
            playerInput.setMaxLength(32);
            playerInput.setText(playerDraft);
            addPlayer = new GlassButton(this::c, Text.literal("+"), b -> insertPlayer(), inputX + inputWidth - 20, y, 20, 20);
            addPlayer.active = canInsertPlayer();
            playerInput.setChangedListener(value -> {
                playerDraft = value;
                addPlayer.active = canInsertPlayer();
            });
            return List.of(playerInput, addPlayer);
        }, 1));
        for (int i = 0; i < blockedPlayers.size(); i++) {
            int idx = i;
            chat.add(Opt.multi(SETTINGS + "blocked_players", y -> {
                TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth - 22, 20, Text.translatable(SETTINGS + "blocked_players"));
                box.setMaxLength(32);
                box.setText(blockedPlayers.get(idx));
                box.setChangedListener(value -> {
                    blockedPlayers.set(idx, value.trim());
                    addPlayer.active = canInsertPlayer();
                });
                var remove = new GlassButton(this::c, Text.literal("\u2715"), b -> {
                    blockedPlayers.remove(idx);
                    rebuild();
                }, inputX + inputWidth - 20, y, 20, 20);
                return List.of(box, remove);
            }, 1));
        }
    }

    private boolean canInsertPlayer() {
        String name = playerDraft.trim();
        return !name.isEmpty() && blockedPlayers.stream().noneMatch(name::equalsIgnoreCase);
    }

    private void insertPlayer() {
        if (!canInsertPlayer()) return;
        blockedPlayers.add(0, playerDraft.trim());
        playerDraft = "";
        rebuild();
        setFocused(playerInput);
    }

    @SuppressWarnings("unchecked")
    private Opt optOf(OptionDef d) {
        return switch (d.kind()) {
            case BOOL -> {
                Ref<Boolean> r = (Ref<Boolean>) d.ref();
                yield new Opt(d.key(), y -> mkBoolButton(y, d.key(), r.getter()::get, r.setter()), d.previewColor(), d.ref());
            }
            case SLIDER -> {
                Ref<Integer> r = (Ref<Integer>) d.ref();
                yield new Opt(d.key(), y -> mkIntSlider(y, d.key(), r.getter()::get, r.setter()::accept, d.min(), d.max()), d.previewColor(), d.ref());
            }
            case HEX -> new Opt(d.key(), y -> colorButton(d, y), d.previewColor(), d.ref());
            case TEXT -> {
                Ref<String> r = (Ref<String>) d.ref();
                yield new Opt(d.key(), y -> {
                    TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth, 20, Text.translatable(SETTINGS + "upload_url")).hint(Text.translatable(SETTINGS + "default_host").getString());
                    box.setMaxLength(512);
                    box.setText(r.getter().get());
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
            case GLASS -> new Opt(d.key(), y -> glassButton = new GlassButton(this::c, Text.translatable(GlassMode.Layers.percent(panelOpacity, chromeOpacity, popupOpacity, controlOpacity, railOpacity).key()), button -> {
                var current = glassMode;
                var next = GlassMode.Layers.percent(panelOpacity, chromeOpacity, popupOpacity, controlOpacity, railOpacity).nextPreset(current);
                glassMode = next;
                panelOpacity = Math.round(next.canvas * 100);
                chromeOpacity = Math.round(next.chrome * 100);
                popupOpacity = Math.round(next.popup * 100);
                controlOpacity = Math.round(next.control * 100);
                railOpacity = Math.round(next.rail * 100);
                rebuild();
            }, inputX, y, inputWidth, 20), null, d.ref());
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
        playerInput = null;
        addPlayer = null;
        buildCats();
        scrollWidgets.clear();


        layout = ConfigLayout.centered(width, height);
        contentHeight = 0;
        for (Opt opt : visibleOpts())
            contentHeight += opt.isHeader() ? HEADER_H : rowHeight() * opt.rows();
        treeX = layout.treeLeft();
        treeTop = layout.treeTop();
        treeWidth = layout.treeWidth() - (calcTreeMaxScroll() > 0 ? SCROLLBAR_W + UiTokens.XS : 0);
        inputWidth = layout.inputWidth();
        dividerX = layout.navRight() + ConfigLayout.FRAME_GAP / 2;
        optLabelX = layout.contentLeft() + ConfigLayout.PAD;
        inputWidth = Math.min(inputWidth, optAreaW() - UiTokens.SM);
        inputX = optLabelX + optAreaW() - inputWidth - UiTokens.XS;
        widgetCounts.clear();
        notificationTabs.clear();
        if (notifications()) {
            int count = SettingsPages.TABS.size();
            for (int i = 0; i < count; i++) {
                int tab = i;
                int x = optLabelX + (optAreaW()+UiTokens.XS) * i / count;
                int end = optLabelX + (optAreaW()+UiTokens.XS) * (i + 1) / count;
                GlassButton button = new GlassButton(this::c, Text.translatable(SETTINGS + "tab." + SettingsPages.TABS.get(i)),
                    b -> selectNotifications(tab), x, treeTop, end-x-UiTokens.XS, 20).selected(i == notificationPage);
                notificationTabs.add(button);
            }
        }

        rightPane.setOffset(MathHelper.clamp(rightPane.offset(), 0, calcMaxScroll()));
        treePane.setOffset(MathHelper.clamp(treePane.offset(), 0, calcTreeMaxScroll()));

        int y = viewTop() - rightPane.offset();
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + controlOffset();
            List<ClickableWidget> widgets = opt.multiFactory() == null
                ? List.of(opt.factory().create(cy)) : opt.multiFactory().create(cy);
            widgetCounts.add(widgets.size());
            for (ClickableWidget w : widgets) {
                w.visible = cy < viewBottom() && cy + w.getHeight() > viewTop();
                if (!w.visible && getFocused() == w) setFocused(null);
                scrollWidgets.add(addDrawableChild(w));
            }
            y += rowHeight() * opt.rows();
        }

        doneBtn = addDrawableChild(new GlassButton(this::c, ScreenTexts.DONE, btn -> doClose(), width / 2 - layout.footerHalf(), layout.footerY(), 2 * layout.footerHalf(), 20));
        exitBtn = addDrawableChild(new GlassButton(this::c, Text.translatable("e33chat.config.exit"), btn -> doExit(), width / 2 - layout.footerHalf() - UiTokens.SM, layout.footerY(), layout.footerHalf(), 20));
        saveBtn = addDrawableChild(new GlassButton(this::c, Text.translatable("e33chat.config.save"), btn -> doClose(), width / 2 + UiTokens.SM, layout.footerY(), layout.footerHalf(), 20));
    }

    private void selectNotifications(int tab) {
        if (tab == notificationPage) return;
        notificationOffsets[notificationPage] = rightPane.offset();
        notificationPage = tab;
        rightPane.setOffset(notificationOffsets[tab]);
        rebuild();
    }

    private void switchCategory(int idx) {
        if (idx == selectedCat) return;
        pageOffsets[selectedCat] = rightPane.offset();
        selectedCat = idx;
        rightPane.setOffset(pageOffsets[selectedCat]);
        rebuild();
        int top = selectedCat * layout.categoryHeight();
        treePane.setOffset(Math.max(top + layout.categoryHeight() - tTrackH(), Math.min(top, treePane.offset())));
    }

    private void rebuild() {
        setFocused(null);
        clearChildren();
        init();
    }

    private List<Opt> visibleOpts() {
        return cats.get(selectedCat).opts();
    }

    // ---- widget factories ----

    private List<ClickableWidget> themeButtons(int y) {
        List<ClickableWidget> buttons = new java.util.ArrayList<>();
        var presets = ChatBubbleTheme.values();
        for (var preset : presets) {
            int x = inputX + preset.ordinal() * (inputWidth+UiTokens.XS) / presets.length;
            int end = inputX + (preset.ordinal()+1) * (inputWidth+UiTokens.XS) / presets.length;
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


    private ButtonWidget mkBoolButton(int y, String key, java.util.function.BooleanSupplier getter, java.util.function.Consumer<Boolean> setter) {
        boolean invert = key.equals(SETTINGS + "hide_chat_icon");
        boolean v = invert != getter.getAsBoolean();
        return new GlassButton(this::c,
            v ? ScreenTexts.ON : ScreenTexts.OFF,
            btn -> {
                boolean nv = !getter.getAsBoolean();
                setter.accept(nv);
                if (SettingsPages.changesLayout(key.substring(SETTINGS.length()))) { rebuild(); return; }
                btn.setMessage(nv ? ScreenTexts.ON : ScreenTexts.OFF);
            }
        , inputX + inputWidth - UiTokens.SWITCH_W, y, UiTokens.SWITCH_W, 20);
    }

    private SliderWidget mkIntSlider(int y, String key, java.util.function.IntSupplier getter, java.util.function.IntConsumer setter, int min, int max) {
        if (key.equals(SETTINGS + "sidebar_width")) max = Math.max(getter.getAsInt(), Math.max(max, width));
        return new IntSlider(inputX, y, inputWidth, 20, key, getter, setter, min, max);
    }

    private static String sliderLabel(String key, int value) {
        if (key.equals(SETTINGS + "history_retention") && value == 0)
            return Text.translatable(SETTINGS + "forever").getString();
        if (key.equals(SETTINGS + "mention_banner_duration")) return value + " s";
        if (key.startsWith(SETTINGS + "hud_icon_")) return value + " px";
        return ConfigLayout.display(key, value);
    }

    private class IntSlider extends SliderWidget {
        private final UiFeedback.Track motion = new UiFeedback.Track();
        private final java.util.function.IntSupplier getter;
        private final java.util.function.IntConsumer setter;
        private final String key;
        private final int min, max;

        IntSlider(int x, int y, int w, int h, String key, java.util.function.IntSupplier getter, java.util.function.IntConsumer setter, int min, int max) {
            super(x, y, w, h, Text.literal(sliderLabel(key, getter.getAsInt())),
                (getter.getAsInt() - min) / (double) (max - min));
            this.getter = getter;
            this.setter = setter;
            this.key = key;
            this.min = min;
            this.max = max;
        }

        @Override
        public void renderWidget(DrawContext g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth();
            boolean dragging = ChatBubbleConfigScreen.this.isDragging() && ChatBubbleConfigScreen.this.getFocused() == this;
            float progress = feedback.sliderPosition(motion, (float) value, dragging);
            int thumb = x + UiTokens.SM + Math.round(progress * (w - UiTokens.LG));
            var colors = c();
            float hover = feedback.level(this, UiFeedback.Family.FIELD, isHovered(), isFocused());
            float level = feedback.heldLevel(this, hover, dragging);
            UiLabel.centered(g, getMessage().getString(), x+w/2, y+UiTokens.MD, w-UiTokens.LG, colors.textPrimary());
            RoundRectRenderer.inset(g, x+UiTokens.SM, y+14, x+w-UiTokens.SM, y+17, 1.5f, colors.sliderTrack());
            RoundRectRenderer.inset(g, x+UiTokens.SM, y+14, thumb, y+17, 1.5f, colors.focusRing());
            int r = 3 + Math.round(level);
            RoundRectRenderer.circular(g, thumb-r, y+15-r, thumb+r, y+15+r, r,
                    UiFeedback.highlight(colors.focusRing(), .15f * UiFeedback.pressHighlight(level)));
        }

        @Override
        public boolean keyPressed(int code, int scan, int mods) {
            if (!visible || !active) return false;
            int step = (mods & 1) == 0 ? 1 : 10;
            if (code != 263 && code != 262 && code != 268 && code != 269) return super.keyPressed(code, scan, mods);
            int next = switch (code) {
                case 263 -> getter.getAsInt() - step;
                case 262 -> getter.getAsInt() + step;
                case 268 -> min;
                default -> max;
            };
            value = (Math.max(min, Math.min(max, next)) - min) / (double)(max-min);
            applyValue();
            updateMessage();
            return true;
        }

        @Override
        protected void applyValue() {
            setter.accept((int) Math.round(min + value * (max - min)));
            if (glassButton != null) glassButton.setMessage(Text.translatable(GlassMode.Layers.percent(panelOpacity, chromeOpacity, popupOpacity, controlOpacity, railOpacity).key()));
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.literal(sliderLabel(key, getter.getAsInt())));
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
                    ref.setter().accept(new ClientAssets(client.runDirectory.toPath()).wallpaper(f.getAbsolutePath()));
                    client.setScreen(new com.niuqu.e33chat.ui.PanelCropScreen(this, panelBgImage, panelBgCrop, panelWidth, panelFullscreen, panelBgOpacity, panelBgBrightness, v -> panelBgCrop = v));
                }), inputX, y, inputWidth, 20));
            return out;
        }
        int half = (inputWidth - UiTokens.SM) / 2;
        out.add(new GlassButton(this::c, Text.translatable("e33chat.config.panel_bg_adjust"), b ->
            client.setScreen(new com.niuqu.e33chat.ui.PanelCropScreen(this, panelBgImage, panelBgCrop, panelWidth, panelFullscreen, panelBgOpacity, panelBgBrightness, v -> panelBgCrop = v)), inputX, y, half, 20));
        out.add(new GlassButton(this::c, Text.translatable("e33chat.config.panel_bg_clear"), b -> {
            ref.setter().accept("");
            // Framing belongs to the picture; dropping the picture drops it too.
            panelBgCrop = "";
            rebuild();
        }, inputX + half + UiTokens.SM, y, inputWidth - half - UiTokens.SM, 20));
        return out;
    }

    private record BubbleSample(int own, int other, int ownText, int otherText) {}

    private BubbleSample bubbleSample() {
        int other = ChatBubbleConfig.parseHexColor(otherBubbleColor, 0xFF4A4A4A);
        int own = ChatBubbleConfig.parseHexColor(ownBubbleColor, ChatBubbleTheme.ACCENT);
        int otherT = ChatBubbleConfig.parseHexColor(otherTextColor, 0xFFFFFFFF);
        int ownT = ChatBubbleConfig.parseHexColor(ownTextColor, 0xFFFFFFFF);
        return new BubbleSample(own, other, ownT, otherT);
    }

    @SuppressWarnings("unchecked")
    private GlassButton colorButton(OptionDef option, int y) {
        int w = Math.min(48, inputWidth);
        java.util.function.IntSupplier color = () -> switch (option.key()) {
            case "e33chat.config.own_bubble_color" -> bubbleSample().own();
            case "e33chat.config.other_bubble_color" -> bubbleSample().other();
            case "e33chat.config.own_text_color" -> bubbleSample().ownText();
            case "e33chat.config.other_text_color" -> bubbleSample().otherText();
            default -> ChatBubbleConfig.parseHexColor(option.previewColor().get(), 0xff000000);
        };
        var label = Text.translatable(option.key());
        return new GlassButton(this::c, label, button -> {
            pickerSlide = new UiFeedback.ScreenSlide();
            picker = new ColorPicker(label.getString(), color.getAsInt(), ((Ref<String>) option.ref()).setter());
        }, inputX + inputWidth - w, y, w, 20).color(color);
    }

    private TextFieldWidget mkPatternBox(int y, List<String> initial, java.util.function.Consumer<List<String>> onChange) {
        TextFieldWidget box = new GlassField(this::c, textRenderer, inputX, y, inputWidth, 20, Text.translatable(SETTINGS + "sidebar_hide_patterns")).hint("Bot*, NPC*");
        box.setMaxLength(200);
        box.setText(String.join(", ", initial));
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
        var glassBefore = GlassMode.Layers.percent(panelOpacity, chromeOpacity, popupOpacity, controlOpacity, railOpacity).enter();
        RoundRectRenderer.previewRadius(uiRadius);
        var previous = viewport.enter();
        float opacityBefore = UiFeedback.opacity();
        slide.frame(net.minecraft.util.Util.getMeasuringTimeMs(), UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        g.getMatrices().push();
        try {
            g.getMatrices().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            if (blurEnabled) {
                g.draw();
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(width, height, slide.backdrop(blurStrength));
            }
            UiFeedback.opacity(opacityBefore * slide.alpha());
            g.getMatrices().translate(0, slide.offset(), 0);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY) - slide.offset(), partialTick);
        } finally {
            UiFeedback.opacity(opacityBefore);
            g.getMatrices().pop();
            UiViewport.restore(previous);
            RoundRectRenderer.previewRadius(null);
            GlassMode.restore(glassBefore);
        }
    }

    private UiViewport viewport;
    private final UiFeedback.ScreenSlide slide = new UiFeedback.ScreenSlide();

    private void returnToParent() {
        if (client.currentScreen == this && com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled()) slide.close(net.minecraft.util.Util.getMeasuringTimeMs());
        else client.setScreen(lastScreen);
    }

    @Override public void tick() {
        super.tick();
        if (slide.finished(net.minecraft.util.Util.getMeasuringTimeMs())) client.setScreen(lastScreen);
    }

    private void renderInterface(DrawContext g, int mouseX, int mouseY, float partialTick) {
        int pointerX = mouseX, pointerYRaw = mouseY;
        if (picker != null) mouseX = mouseY = -1000;
        tickAnims();
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        var colors = c();
        int right = layout.right(), top = layout.top();
        RoundRectRenderer.configPanel(g, layout.left(), top, layout.width(), layout.height(), colors.configBg(), ConfigLayout.FRAME_RADIUS);
        float paneRadius = layout.paneRadius(uiRadius);
        RoundRectRenderer.fill(g, layout.panelLeft(), layout.panelTop(), layout.navRight(), layout.panelBottom(), paneRadius, GlassMode.current().surface(colors.sidebarBg()));
        RoundRectRenderer.fill(g, layout.contentLeft(), layout.panelTop(), layout.panelRight(), layout.panelBottom(), paneRadius, GlassMode.current().content(colors.panelBg()));
        int changed = changeCount();
        UiLabel.draw(g, title.getString(), Style.HEADING, treeX+UiTokens.TIGHT, layout.titleY(),
            changed == 0 ? layout.width()-UiTokens.MARGIN : layout.width()-122, colors.configTitle(), false);
        if (changed > 0)
            UiLabel.draw(g, Text.translatable("e33chat.config.changed", changed).getString(), Style.META,
                right-UiTokens.XL, layout.titleY(), 92, colors.textSecondary(), true);

        RoundRectRenderer.clip(g, treeX, treeTop, dividerX, viewBottom());
        String tooltipKey = null;
        int ly = treeTop - treePane.offset();
        int categoryHeight = layout.categoryHeight();
        int selectedY = ly + Math.round(feedback.selectionPosition(categoryPosition, selectedCat) * categoryHeight);
        RoundRectRenderer.fill(g, treeX, selectedY, treeX + treeWidth, selectedY + categoryHeight,
                layout.rowRadius(uiRadius), colors.navigation(true, 0, 1f));
        RoundRectRenderer.currentRow(g, treeX, selectedY, categoryHeight, colors.focusRing());
        for (int i = 0; i < cats.size(); i++) {
            if (drawTreeRow(g, cats.get(i).key(), ly, i, mouseX, mouseY)) tooltipKey = cats.get(i).key();
            ly += layout.categoryHeight();

        }
        g.disableScissor();
        drawBar(g, tTrackX(), treeTop, viewBottom(), tTotalH(), treePane.offset(), calcTreeMaxScroll(), mouseX, mouseY, treePane.dragging());
        if (showPreview()) drawBubblePreview(g);
        for (var tab : notificationTabs) tab.render(g, mouseX, mouseY, partialTick);

        RoundRectRenderer.clip(g, optLabelX, viewTop(), rTrackX(), viewBottom());
        int y = viewTop() - rightPane.offset();
        for (Opt opt : visibleOpts()) {
            int h = opt.isHeader() ? HEADER_H : rowHeight() * opt.rows();
            if (y >= viewBottom()) break;
            if (y+h <= viewTop()) { y += h; continue; }
            String labelKey = opt.key().equals(SETTINGS + "hide_chat_icon") ? SETTINGS + "show_chat_icon" : opt.key();
            String label = Text.translatable(labelKey).getString();
            if (opt.isHeader()) {
                RoundRectRenderer.inset(g, optLabelX, y+11, optLabelX+UiTokens.TIGHT, y+21, 1.5f, c().configSection());
                UiLabel.draw(g, label, Style.HEADING, optLabelX+UiTokens.LG, y+UiTokens.FRAME, optAreaW() - UiTokens.LG, colors.textPrimary(), false);
                y += h;
                continue;
            }
            boolean hover = mouseX >= optLabelX && mouseX < optLabelX+optAreaW() && mouseY >= viewTop()
                && mouseY < viewBottom() && mouseY >= y && mouseY < y+h;
            RoundRectRenderer.fill(g, optLabelX, y+1, optLabelX+optAreaW(), y+h-1, layout.rowRadius(uiRadius),
                GlassMode.current().content(colors.row(feedback.level(opt.key(), UiFeedback.Family.ROW, hover, false))));
            int labelEnd = layout.stacked() ? rTrackX()-UiTokens.MD : inputX-UiTokens.COMPACT;
            int labelY = y + (layout.stacked() ? 9 : rowHeight()/2);
            UiLabel.draw(g, label, Style.LABEL, optLabelX+ConfigLayout.PAD, labelY, labelEnd-optLabelX-ConfigLayout.PAD, colors.configLabel(), false);
            if (hover && mouseX >= optLabelX && mouseX < Math.min(labelEnd, optLabelX + ConfigLayout.PAD + UiLabel.labelWidth(label, Style.LABEL))
                    && Math.abs(mouseY - labelY) < UiTokens.LG) tooltipKey = labelKey + ".desc";
            y += h;
        }
        g.disableScissor();
        drawBar(g, rTrackX(), viewTop(), viewBottom(), rTotalH(), rightPane.offset(), calcMaxScroll(), mouseX, mouseY, rightPane.dragging());
        doneBtn.visible = changed == 0;
        exitBtn.visible = saveBtn.visible = changed > 0;
        RoundRectRenderer.clip(g, optLabelX, viewTop(), rTrackX(), viewBottom());
        int pointerY = mouseY >= viewTop() && mouseY < viewBottom() ? mouseY : -1000;
        for (var widget : scrollWidgets) {
            widget.render(g, mouseX, pointerY, partialTick);
            if (widget.visible && widget instanceof GlassButton button && button.isHovered() && button.themeKey() != null)
                tooltipKey = button.themeKey();
        }
        g.disableScissor();
        doneBtn.render(g, mouseX, mouseY, partialTick);
        exitBtn.render(g, mouseX, mouseY, partialTick);
        saveBtn.render(g, mouseX, mouseY, partialTick);

        if (picker != null) {
            long now = net.minecraft.util.Util.getMeasuringTimeMs();
            pickerSlide.frame(now, UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
            if (pickerSlide.finished(now) || (pickerSlide.closing() && pickerSlide.alpha() == 0)) {
                picker = null;
            } else {
                UiFeedback.opacity(UiFeedback.opacity() * pickerSlide.alpha());
                drawPicker(g, pointerX, pointerYRaw - pickerSlide.offset());
            }
            return;
        }
        if (feedback.tooltipReady(tooltipKey, net.minecraft.util.Util.getMeasuringTimeMs())) {
            var lines = BodyText.wrap(Text.translatable(tooltipKey), textRenderer, Math.min(190, width - 2 * UiTokens.XL));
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
        var sample = bubbleSample();
        int own = sample.own(), other = sample.other(), ownT = sample.ownText(), otherT = sample.otherText();
        float rad = bubbleCornerRadius;
        Text otherMsg = Text.translatable("e33chat.config.preview.sample_other");
        Text ownMsg = Text.translatable("e33chat.config.preview.sample_own");
        int area = layout.previewWidth();
        int w = layout.stackSamples() ? area : (area - UiTokens.LG) / 2;
        int mx = optLabelX + area - w;
        int h = layout.sampleHeight();
        int ownTop = top + layout.ownSampleY();
        RoundRectRenderer.circular(g, optLabelX, top, optLabelX+w, top+h, rad, other);
        UiLabel.centered(g, otherMsg.getString(), optLabelX+w/2, top+h/2, w-UiTokens.LG, otherT);
        RoundRectRenderer.circular(g, mx, ownTop, mx+w, ownTop+h, rad, own);
        UiLabel.centered(g, ownMsg.getString(), mx+w/2, ownTop+h/2, w-UiTokens.LG, ownT);
    }

    private boolean drawTreeRow(DrawContext g, String key, int y, int cat, int mx, int my) {
        int x = treeX, end = treeX + treeWidth;
        int h = layout.categoryHeight();
        if (y+h <= treeTop || y >= viewBottom()) return false;
        boolean selected = selectedCat == cat;
        boolean hot = mx >= x && mx < end && my >= treeTop && my < viewBottom() && my >= y && my < y+h;
        var colors = c();
        float level = feedback.level(key, UiFeedback.Family.ROW, hot, false);
        if (level > 0)
            RoundRectRenderer.fill(g, x, y, end, y+h, layout.rowRadius(uiRadius),
                    colors.navigation(false, level, 1f));
        int cy = y+h/2;
        boolean icons = treeWidth >= 84;
        if (icons) {
            String icon = switch (key) {
                case "e33chat.config.cat.chat" -> "chat_icon";
                case APPEARANCE -> "theme";
                case "e33chat.config.cat.wallpaper" -> "public_icon";
                case "e33chat.config.cat.hud" -> "menu";
                case "e33chat.config.cat.notify" -> "quick_chat";
                default -> "settings";
            };
            RoundRectRenderer.fill(g, x+7, cy-6, x+19, cy+6, -com.niuqu.e33chat.render.SvgIcons.id(icon),
                selected ? colors.configSection() : colors.textSecondary());
        }
        int tx = x + (icons ? 23 : 7);
        String label = Text.translatable(key).getString();
        int available = end - tx - UiTokens.XS;
        var style = UiLabel.labelWidth(label, Style.LABEL) <= available ? Style.LABEL : Style.META;
        UiLabel.draw(g, label, style, tx, cy, available, selected ? colors.textPrimary() : colors.textSecondary(), false);
        return hot && UiLabel.labelWidth(label, style) > available;
    }

    @Override
    public void renderBackground(DrawContext g, int mouseX, int mouseY, float partialTick) {
        // no-op：背景已在 render() 开头画，避免 1.21.1 batch 缓冲叠暗文字
    }

    // ---- input ----

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (slide.closing() || (picker != null && pickerSlide.closing())) return true;
        if (picker == null && notifications() && code == 258 && hasControlDown()) {
            selectNotifications(Math.floorMod(notificationPage + (hasShiftDown() ? -1 : 1), notificationTabs.size()));
            return true;
        }
        if (picker == null && playerInput != null && getFocused() == playerInput && (code == 257 || code == 335)) {
            insertPlayer();
            return true;
        }
        if (picker == null) return super.keyPressed(code, scan, mods);
        if (code == 256) dismissPicker();
        else if (code == 257 || code == 335) {
            picker.accept();
            dismissPicker();
        } else if (hasControlDown()) {
            if (code == 67) client.keyboard.setClipboard(picker.hex());
            if (code == 86) picker.paste(client.keyboard.getClipboard().trim());
        }
        return true;
    }

    @Override
    public boolean charTyped(char ch, int mods) {
        return picker != null || super.charTyped(ch, mods);
    }

    private UiFeedback.ScreenSlide pickerSlide;

    private void dismissPicker() {
        pickerSlide.close(net.minecraft.util.Util.getMeasuringTimeMs());
    }

    private void drawPicker(DrawContext g, int mx, int my) {
        var b = ColorPicker.bounds(width, height);
        var colors = c();
        RoundRectRenderer.rect(g, 0, 0, width, height, colors.scrim());
        g.getMatrices().translate(0, pickerSlide.offset(), 0);
        RoundRectRenderer.floatingPanel(g, b.x(), b.y(), b.w(), b.h(), colors.popupBg() | 0xff000000, 1f);
        int cy = b.y()+11;
        UiLabel.draw(g, picker.title, Style.LABEL, b.left(), cy, b.w()-84, colors.textPrimary(), false);
        UiLabel.draw(g, picker.hex(), Style.META, b.right()-27, cy, 49, colors.textSecondary(), true);
        RoundRectRenderer.inset(g, b.right()-24, cy-5, b.right()-13, cy+5, 2, picker.original);
        RoundRectRenderer.inset(g, b.right()-11, cy-5, b.right(), cy+5, 2, picker.rgb());
        for (int x=b.left(); x<b.fieldEnd(); x++) {
            float t = (float)(x-b.left())/(b.fieldEnd()-b.left()-1);
            g.fillGradient(x, b.top(), x+1, b.bottom(), ChatBubbleTheme.fade(UiFeedback.tint(0xffffffff, picker.hueColor(), t), UiFeedback.opacity()), ChatBubbleTheme.fade(0xff000000, UiFeedback.opacity()));
        }
        for (int y=b.top(); y<b.bottom(); y++) {
            float hue = (float)(y-b.top())/(b.bottom()-b.top()-1);
            g.fill(b.right()-13, y, b.right(), y+1, ChatBubbleTheme.fade(java.awt.Color.HSBtoRGB(hue, 1, 1), UiFeedback.opacity()));
        }
        int x = picker.markerX(b), y = picker.markerY(b), hy = picker.hueY(b);
        RoundRectRenderer.fill(g, x-4, y-4, x+4, y+4, 4, 0xff131313);
        RoundRectRenderer.fill(g, x-3, y-3, x+3, y+3, 3, 0xffffffff);
        RoundRectRenderer.fill(g, x-2, y-2, x+2, y+2, 2, picker.rgb());
        RoundRectRenderer.rect(g, b.right()-15, hy-2, b.right()+2, hy+2, 0xff191919);
        RoundRectRenderer.rect(g, b.right()-14, hy-1, b.right()+1, hy+1, 0xffffffff);
        for (int i=0; i<ColorPicker.PRESETS.length; i++) {
            int left = b.chipX(i), right = b.chipX(i+1)-2, top = b.chipY();
            int color = ColorPicker.PRESETS[i];
            boolean hot = mx>=left && mx<right && my>=top && my<top+14;
            boolean selected = picker.rgb() == color;
            float level = feedback.level("picker.chip." + i, UiFeedback.Family.ACTION, hot, false);
            int lift = Math.round(level);
            RoundRectRenderer.control(g, left, top-lift, right, top+14-lift, 4, color, level);
            if (selected) {
                int cx = (left + right) / 2;
                RoundRectRenderer.circular(g, cx-2, top+5-lift, cx+2, top+9-lift, 2,
                        ChatBubbleTheme.readable(colors.textPrimary(), color));
            }
        }
        for (int i=0; i<2; i++) {
            int left = i==0 ? b.left() : b.split()+2, right = i==0 ? b.split()-2 : b.right();
            boolean hot = mx>=left && mx<right && my>=b.buttonY() && my<b.buttonY()+19;
            float level = feedback.level("picker.action." + i, UiFeedback.Family.ACTION, hot, false);
            RoundRectRenderer.control(g, left, b.buttonY(), right, b.buttonY()+19, 4, colors.action(level, i==1), level);
            UiLabel.centered(g, Text.translatable(i==0 ? "gui.cancel" : "gui.done").getString(),
                    (left+right)/2, b.buttonY()+9, right-left-4, colors.textPrimary());
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        if (slide.closing() || (picker != null && pickerSlide.closing())) return true;
        mouseY = viewport.logical(mouseY) - slide.offset();
        if (picker != null) {
            if (button == 0) {
                var bounds = ColorPicker.bounds(width, height);
                double y = mouseY - pickerSlide.offset();
                String target = ColorPicker.controlAt(bounds, mouseX, y);
                if (target != null) feedback.press(target, net.minecraft.util.Util.getMeasuringTimeMs());
                switch (picker.click(bounds, mouseX, y)) {
                    case ACCEPT -> { picker.accept(); dismissPicker(); }
                    case CANCEL -> dismissPicker();
                    case OPEN -> { }
                }
            }
            return true;
        }
        int w = SCROLLBAR_W;
        int rMax = calcMaxScroll();
        if (rMax > 0 && mouseX >= rTrackX() && mouseX < rTrackX() + w
                && mouseY >= viewTop() && mouseY < viewBottom()) {
            int th = sbThumbH(rTrackH(), rTotalH());
            int ty = sbThumbY(viewTop(), rTrackH(), th, rightPane.offset(), rMax);
            if (mouseY < ty) startR(rightPane.offset() - rTrackH(), 120);
            else if (mouseY > ty + th) startR(rightPane.offset() + rTrackH(), 120);
            else rightPane.dragStart((int) mouseY);
            return true;
        }
        int tMax = calcTreeMaxScroll();
        if (tMax > 0 && mouseX >= tTrackX() && mouseX < tTrackX() + w
                && mouseY >= treeTop && mouseY < viewBottom()) {
            int th = sbThumbH(tTrackH(), tTotalH());
            int ty = sbThumbY(treeTop, tTrackH(), th, treePane.offset(), tMax);
            if (mouseY < ty) startT(treePane.offset() - tTrackH(), 120);
            else if (mouseY > ty + th) startT(treePane.offset() + tTrackH(), 120);
            else treePane.dragStart((int) mouseY);
            return true;
        }
        if (button == 0 && mouseY >= treeTop && mouseY < viewBottom() && mouseX >= treeX && mouseX < treeX+treeWidth) {
            int page = (int)(mouseY - treeTop + treePane.offset()) / layout.categoryHeight();
            if (page < cats.size()) {
                feedback.press(cats.get(page).key(), net.minecraft.util.Util.getMeasuringTimeMs());
                switchCategory(page);
            }
            return true;
        }
        if (notifications() && mouseY >= treeTop && mouseY < viewTop()) {
            for (var tab : notificationTabs) if (tab.mouseClicked(mouseX, mouseY, button)) return true;
            return false;
        }
        if (mouseY < viewTop() || mouseY >= viewBottom()) {
            for (var footer : new ButtonWidget[]{doneBtn, exitBtn, saveBtn}) {
                if (footer.visible && footer.mouseClicked(mouseX, mouseY, button)) return true;
            }
            return false;
        }
        if (button == 0 && mouseX >= optLabelX && mouseX < optLabelX+optAreaW()) {
            int y = viewTop() - rightPane.offset(), row = 0, wi = 0;
            for (Opt opt : visibleOpts()) {
                if (opt.isHeader()) { y += HEADER_H; continue; }
                int count = widgetCounts.get(row++);
                int h = rowHeight() * opt.rows();
                if (mouseY >= y && mouseY < y+h && count == 1
                        && scrollWidgets.get(wi) instanceof GlassButton toggle && (toggle.isSwitch() || opt.previewColor() != null) && toggle.active) {
                    setFocused(toggle);
                    toggle.onPress();
                    return true;
                }
                wi += count;
                y += h;
            }
        }
        var previousInput = playerInput;
        int previousCount = blockedPlayers.size();
        boolean handled = super.mouseClicked(mouseX, mouseY, button);
        // A row action can rebuild children before vanilla restores focus to the old button.
        if (previousInput != playerInput) {
            boolean added = blockedPlayers.size() > previousCount;
            setFocused(added && playerInput != null && playerInput.visible ? playerInput : null);
            setDragging(false);
        }
        return handled;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (picker != null) {
            return true;
        }
        mouseX = viewport.logical(mouseX);
        if (slide.closing() || (picker != null && pickerSlide.closing())) return true;
        mouseY = viewport.logical(mouseY) - slide.offset();
        if (mouseX < treeX-UiTokens.TIGHT || mouseX >= layout.right()-UiTokens.SM || mouseY >= viewBottom()
                || mouseY < (mouseX < dividerX ? treeTop : viewTop())) return false;
        if (mouseX < dividerX) {
            if (calcTreeMaxScroll() <= 0) return false;
            treePane.wheel(scrollY, layout.categoryHeight(), calcTreeMaxScroll(), 120);
            return true;
        }
        if (calcMaxScroll() <= 0) return false;
        rightPane.wheel(scrollY, rowHeight(), calcMaxScroll(), 120);
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        mouseX = viewport.logical(mouseX);
        if (slide.closing() || (picker != null && pickerSlide.closing())) return true;
        mouseY = viewport.logical(mouseY) - slide.offset();
        if (picker != null) {
            if (button == 0) picker.drag(ColorPicker.bounds(width, height), mouseX, mouseY - pickerSlide.offset());
            return true;
        }
        dx = viewport.logical(dx);
        dy = viewport.logical(dy);
        if (rightPane.dragging()) {
            rightPane.dragTo((int) mouseY, rTrackH(), rTotalH(), calcMaxScroll());
            return true;
        }
        if (treePane.dragging()) {
            treePane.dragTo((int) mouseY, tTrackH(), tTotalH(), calcTreeMaxScroll());
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        if (slide.closing() || (picker != null && pickerSlide.closing())) return true;
        mouseY = viewport.logical(mouseY) - slide.offset();
        if (picker != null) {
            picker.release();
            return true;
        }
        rightPane.dragEnd();
        treePane.dragEnd();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void doClose() {
        var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        blockedPlayers.removeIf(name -> name.isBlank() || !names.add(name.trim()));
        saveAll();
        ChatMessageStore.purgeBlocked(blockedPlayers);
        // 纹理走 drawTexture(Identifier) 懒加载，配置改动无需重新烘焙
        returnToParent();
    }

    private void doExit() {
        revertAll();
        returnToParent();
    }

    @Override
    public void removed() {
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
