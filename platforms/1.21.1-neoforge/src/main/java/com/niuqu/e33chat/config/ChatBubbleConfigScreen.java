package com.niuqu.e33chat.config;

import com.niuqu.e33chat.render.GlassMode;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.UiViewport;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.ComposerLayout;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.ChatBubbleMod;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.Animation;
import com.niuqu.e33chat.render.AnimationStyle;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.BodyText;
import com.niuqu.e33chat.render.DesktopLabels.Style;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.ModConfigSpec;

public class ChatBubbleConfigScreen extends Screen {
    private final UiFeedback feedback = new UiFeedback();
    private final UiFeedback.Track categoryPosition = new UiFeedback.Track();
    private final Screen lastScreen;
    /** True while this screen has pushed its HUD-hide request (see init/removed). */
    private boolean hudHidden;

    private ChatBubbleTheme.Colors c() {
        return ChatBubbleConfig.THEME.get().colors();
    }

    // 分区标题行高：与 rowHeight 对齐，使“标题行”和“选项行”垂直节奏一致、线上下留白对称
    private static final int HEADER_H = 28;

    private ConfigLayout layout;
    private final List<Integer> widgetCounts = new ArrayList<>();
    private int treeTop, treeX, treeWidth, inputWidth;
    private int dividerX, optLabelX, inputX;
    private static final String APPEARANCE = "e33chat.config.cat.appearance";
    private final int openingScale = ChatBubbleConfig.UI_SCALE.get();
    private static final int SCROLLBAR_W = com.niuqu.e33chat.render.ChatScrollbar.WIDTH;
    private int selectedCat;
    private int notificationPage;
    private final List<GlassButton> notificationTabs = new ArrayList<>();
    private final int[] notificationOffsets = new int[3];
    private final List<String> initialPlayers = List.copyOf(ChatBubbleConfig.BLOCKED_PLAYERS.get());
    private final List<String> blockedPlayers = new ArrayList<>(initialPlayers);
    private boolean playersApplied;
    private String playerDraft = "";
    private EditBox playerInput;
    private GlassButton addPlayer;
    private static final String SETTINGS = "e33chat.config.";

    private ColorPicker picker;
    // 当前 tab 内选中的分区索引；-1 = 显示该 tab 全部分区
    private final com.niuqu.e33chat.render.SmoothScrollPane rightPane = new com.niuqu.e33chat.render.SmoothScrollPane(net.minecraft.Util::getMillis);
    private final com.niuqu.e33chat.render.SmoothScrollPane treePane = new com.niuqu.e33chat.render.SmoothScrollPane(net.minecraft.Util::getMillis);
    private final List<AbstractWidget> scrollWidgets = new ArrayList<>();
    // 左侧树折叠状态（cats 固定 5 个 tab）

    private interface WidgetFactory {
        AbstractWidget create(int y);
    }

    // 一个选项行可生成多个控件（如 [编辑框][删除]），配合 rows 占多行
    private interface WidgetsFactory {
        List<AbstractWidget> create(int y);
    }

    private record Opt(String key, WidgetFactory factory, WidgetsFactory multiFactory,
                       int rows, Supplier<String> previewColor, ModConfigSpec.ConfigValue<?> value) {
        Opt(String key, WidgetFactory factory, Supplier<String> previewColor) {
            this(key, factory, null, 1, previewColor, null);
        }
        Opt(String key, WidgetFactory factory, Supplier<String> previewColor, ModConfigSpec.ConfigValue<?> value) {
            this(key, factory, null, 1, previewColor, value);
        }
        static Opt header(String key) { return new Opt(key, null, null, 1, null, null); }
        static Opt multi(String key, WidgetsFactory f, int rows) { return new Opt(key, null, f, rows, null, null); }
        boolean isHeader() { return factory == null && multiFactory == null; }
    }

    private record Cat(String key, List<Opt> opts) {}

    private List<Cat> cats;

    // 编辑模型：打开时快照所有配置项；退出回滚到快照，保存保留（doClose 显式落盘）
    private interface Tracked {
        boolean changed();
        default void apply() {}
        void revert();
    }
    // A file-watcher reload can replace the live config while this screen or its crop editor is open.
    // Replay only explicitly edited keys, leaving unrelated external changes intact.
    private final java.util.Map<ModConfigSpec.ConfigValue<?>, Object> edits = new java.util.LinkedHashMap<>();

    private <T> void edit(ModConfigSpec.ConfigValue<T> key, T value) {
        edits.put(key, value);
        try {
            key.set(value);
        } catch (com.electronwill.nightconfig.core.io.WritingException e) {
            com.mojang.logging.LogUtils.getLogger().warn("[e33chat] Failed to apply config edit", e);
            saveFailed = true;
        }
    }

    public void editCrop(String crop) {
        edit(ChatBubbleConfig.PANEL_BG_CROP, crop);
    }

    private <T> Tracked track(ModConfigSpec.ConfigValue<T> v) {
        T snapshot = v.get();
        return new Tracked() {
            @Override public boolean changed() { return edits.containsKey(v) && !Objects.equals(edits.get(v), snapshot); }
            @Override @SuppressWarnings("unchecked") public void apply() {
                if (edits.containsKey(v)) {
                    T value = (T) edits.get(v);
                    if (!Objects.equals(v.get(), value)) v.set(value);
                }
            }
            @Override public void revert() { if (edits.containsKey(v)) v.set(snapshot); }
        };
    }
    private final List<Tracked> tracked = new ArrayList<>();
    private Button doneBtn, exitBtn, saveBtn;

    private boolean showPreview() {
        return cats.get(selectedCat).key().equals(APPEARANCE)
            && viewBottom() - treeTop >= layout.previewHeight() + HEADER_H + rowHeight();
    }

    // ===== OptionDef 注册表（2.3.15，D4）=====
    // 单一事实来源：注册表描述"哪个 toml 键放哪个 GUI 行"。toml 键名/默认值/范围
    // 仍在 ChatBubbleConfig define*() 原样保留（红线不动）。buildCats() / snapshotAll()
    // / 色板点击全部由注册表派生，杜绝手写清单漂移。
    private enum Kind { BOOL, SLIDER, HEX, TEXT, PATTERN, ENUM_CYCLE, THEME_CYCLE, TIME_SEP, BG_IMAGE }

    private record OptionDef(String key, Kind kind, ModConfigSpec.ConfigValue<?> value,
                             int min, int max, Supplier<String> previewColor) {
        static OptionDef bool(String key, ModConfigSpec.BooleanValue v) {
            return new OptionDef(key, Kind.BOOL, v, 0, 0, null);
        }
        static OptionDef slider(String key, ModConfigSpec.IntValue v, int min, int max) {
            return new OptionDef(key, Kind.SLIDER, v, min, max, null);
        }
        static OptionDef hex(String key, ModConfigSpec.ConfigValue<String> v) {
            return new OptionDef(key, Kind.HEX, v, 0, 0, v::get);
        }
        static OptionDef text(String key, ModConfigSpec.ConfigValue<String> v) {
            return new OptionDef(key, Kind.TEXT, v, 0, 0, null);
        }
        static OptionDef pattern(String key, ModConfigSpec.ConfigValue<List<? extends String>> v) {
            return new OptionDef(key, Kind.PATTERN, v, 0, 0, null);
        }
        static OptionDef enumCycle(String key, ModConfigSpec.EnumValue<AnimationStyle> v) {
            return new OptionDef(key, Kind.ENUM_CYCLE, v, 0, 0, null);
        }
        static OptionDef themeCycle(String key, ModConfigSpec.EnumValue<ChatBubbleTheme> v) {
            return new OptionDef(key, Kind.THEME_CYCLE, v, 0, 0, null);
        }
        static OptionDef timeSep(String key, ModConfigSpec.IntValue v) {
            return new OptionDef(key, Kind.TIME_SEP, v, 0, 0, null);
        }
        /** Single-button row: "Browse…" when empty, "Clear" once a path is set. */
        static OptionDef bgImage(String key, ModConfigSpec.ConfigValue<String> v) {
            return new OptionDef(key, Kind.BG_IMAGE, v, 0, 0, null);
        }
    }

    private static final java.util.Map<String, OptionDef> options = List.of(
            OptionDef.themeCycle("e33chat.config.theme", ChatBubbleConfig.THEME),
            OptionDef.slider("e33chat.config.ui_scale", ChatBubbleConfig.UI_SCALE, 75, 250),
            OptionDef.slider("e33chat.config.panel_width", ChatBubbleConfig.PANEL_WIDTH, 400, 1600),
            OptionDef.slider("e33chat.config.sidebar_width", ChatBubbleConfig.SIDEBAR_WIDTH, 88, 320),
            OptionDef.bool("e33chat.config.panel_fullscreen", ChatBubbleConfig.PANEL_FULLSCREEN),
            OptionDef.bool("e33chat.config.blur_enabled", ChatBubbleConfig.BLUR_ENABLED),
            OptionDef.slider("e33chat.config.blur_strength", ChatBubbleConfig.BLUR_STRENGTH, 0, 300),
            OptionDef.slider("e33chat.config.ui_radius", ChatBubbleConfig.UI_RADIUS, 0, 30),
            OptionDef.slider("e33chat.config.panel_opacity", ChatBubbleConfig.PANEL_OPACITY, 0, 100),
            OptionDef.bgImage("e33chat.config.panel_bg_image", ChatBubbleConfig.PANEL_BG_IMAGE),
            OptionDef.slider("e33chat.config.panel_bg_opacity", ChatBubbleConfig.PANEL_BG_OPACITY, 0, 100),
            OptionDef.slider("e33chat.config.panel_bg_brightness", ChatBubbleConfig.PANEL_BG_BRIGHTNESS, 0, 100),
            OptionDef.slider("e33chat.config.bubble_size", ChatBubbleConfig.BUBBLE_SIZE, 5, 14),
            OptionDef.slider("e33chat.config.bubble_corner_radius", ChatBubbleConfig.BUBBLE_CORNER_RADIUS, 0, 30),
            OptionDef.hex("e33chat.config.own_bubble_color", ChatBubbleConfig.OWN_BUBBLE_COLOR),
            OptionDef.hex("e33chat.config.other_bubble_color", ChatBubbleConfig.OTHER_BUBBLE_COLOR),
            OptionDef.hex("e33chat.config.own_text_color", ChatBubbleConfig.OWN_TEXT_COLOR),
            OptionDef.hex("e33chat.config.other_text_color", ChatBubbleConfig.OTHER_TEXT_COLOR),
            OptionDef.bool("e33chat.config.enabled", ChatBubbleConfig.ENABLED),
            OptionDef.bool("e33chat.config.system_chat_as_bubble", ChatBubbleConfig.SYSTEM_CHAT_AS_BUBBLE),
            OptionDef.bool("e33chat.config.anti_spam", ChatBubbleConfig.ANTI_SPAM),
            OptionDef.bool("e33chat.config.receive_images", ChatBubbleConfig.RECEIVE_IMAGES),
            OptionDef.bool("e33chat.config.color_codes", ChatBubbleConfig.COLOR_CODES),
            OptionDef.slider("e33chat.config.avatar_size", ChatBubbleConfig.AVATAR_SIZE, 12, 32),
            OptionDef.bool("e33chat.config.hide_repeated_avatars", ChatBubbleConfig.HIDE_REPEATED_AVATARS),
            OptionDef.slider("e33chat.config.message_gap", ChatBubbleConfig.MESSAGE_GAP, 0, 12),
            OptionDef.bool("e33chat.config.twelve_hour", ChatBubbleConfig.TWELVE_HOUR),
            OptionDef.timeSep("e33chat.config.time_separator", ChatBubbleConfig.TIME_SEPARATOR_MINUTES),
            OptionDef.bool("e33chat.config.animation", ChatBubbleConfig.ANIMATION_ENABLED),
            OptionDef.bool("e33chat.config.hide_chat_icon", ChatBubbleConfig.HIDE_CHAT_ICON),
            OptionDef.slider("e33chat.config.hud_icon_x", ChatBubbleConfig.HUD_ICON_X, 0, 400),
            OptionDef.slider("e33chat.config.hud_icon_y", ChatBubbleConfig.HUD_ICON_Y, 0, 400),
            OptionDef.bool("e33chat.config.mention_banner_enabled", ChatBubbleConfig.MENTION_BANNER_ENABLED),
            OptionDef.bool("e33chat.config.mention_sound_enabled", ChatBubbleConfig.MENTION_SOUND_ENABLED),
            OptionDef.bool("e33chat.config.mention_require_at", ChatBubbleConfig.MENTION_REQUIRE_AT),
            OptionDef.bool("e33chat.config.mention_whisper_banner", ChatBubbleConfig.MENTION_WHISPER_BANNER),
            OptionDef.bool("e33chat.config.sound_whisper", ChatBubbleConfig.SOUND_WHISPER),
            OptionDef.bool("e33chat.config.system_banner_enabled", ChatBubbleConfig.SYSTEM_BANNER_ENABLED),
            OptionDef.bool("e33chat.config.sound_system", ChatBubbleConfig.SOUND_SYSTEM),
            OptionDef.slider("e33chat.config.mention_banner_duration", ChatBubbleConfig.MENTION_BANNER_DURATION, 2, 10),
            OptionDef.slider("e33chat.config.banner_max_stack", ChatBubbleConfig.BANNER_MAX_STACK, 1, 5),
            OptionDef.slider("e33chat.config.banner_corner_radius", ChatBubbleConfig.BANNER_CORNER_RADIUS, 0, 30),
            OptionDef.enumCycle("e33chat.config.banner_anim_style", ChatBubbleConfig.BANNER_ANIM_STYLE),
            OptionDef.slider("e33chat.config.banner_opacity", ChatBubbleConfig.BANNER_OPACITY, 0, 100),
            OptionDef.slider("e33chat.config.banner_offset_x", ChatBubbleConfig.BANNER_OFFSET_X, -1000, 1000),
            OptionDef.slider("e33chat.config.banner_offset_y", ChatBubbleConfig.BANNER_OFFSET_Y, -1000, 1000),
            OptionDef.bool("e33chat.config.own_mention_notify", ChatBubbleConfig.OWN_MENTION_NOTIFY),
            OptionDef.bool("e33chat.config.own_quote_notify", ChatBubbleConfig.OWN_QUOTE_NOTIFY),
            OptionDef.bool("e33chat.config.own_whisper_notify", ChatBubbleConfig.OWN_WHISPER_NOTIFY),
            OptionDef.slider("e33chat.config.sound_volume", ChatBubbleConfig.SOUND_VOLUME, 0, 100),
            OptionDef.bool("e33chat.config.sound_public", ChatBubbleConfig.SOUND_PUBLIC),
            OptionDef.pattern("e33chat.config.sidebar_hide_patterns", ChatBubbleConfig.SIDEBAR_HIDE_PATTERNS),
            OptionDef.bool("e33chat.config.chat_history", ChatBubbleConfig.CHAT_HISTORY_ENABLED),
            OptionDef.slider("e33chat.config.history_retention", ChatBubbleConfig.HISTORY_RETENTION_DAYS, 0, 365),
            OptionDef.bool("e33chat.config.preserve_input", ChatBubbleConfig.PRESERVE_INPUT),
            OptionDef.bool("e33chat.config.close_chat_on_send", ChatBubbleConfig.CLOSE_CHAT_ON_SEND),
            OptionDef.text("e33chat.config.upload_url", ChatBubbleConfig.UPLOAD_URL),
            OptionDef.bool("e33chat.config.debug_log", ChatBubbleConfig.DEBUG_LOG)).stream().collect(java.util.stream.Collectors.toUnmodifiableMap(OptionDef::key, option -> option));
    private final int[] pageOffsets = new int[SettingsPages.ALL.size()];

    private boolean notifications() { return SettingsPages.ALL.get(selectedCat).name().equals("notify"); }

    private int contentHeight;

    private boolean wallpaperFailed;

    private void buildCats() {
        com.niuqu.e33chat.render.PanelBackground.ensureLoaded();
        wallpaperFailed = com.niuqu.e33chat.render.PanelBackground.failed();
        var visibility = new SettingsPages.Visibility(
                ChatBubbleConfig.PANEL_FULLSCREEN.get(), !ChatBubbleConfig.PANEL_BG_IMAGE.get().isBlank() && !wallpaperFailed,
                ChatBubbleConfig.BLUR_ENABLED.get(), !ChatBubbleConfig.HIDE_CHAT_ICON.get(), ChatBubbleConfig.CHAT_HISTORY_ENABLED.get());
        cats = new ArrayList<>();
        for (var page : SettingsPages.ALL) {
            List<Opt> opts = new ArrayList<>();
            if (page.name().equals("notify")) {
                for (String key : SettingsPages.NOTIFICATIONS.get(notificationPage)) {
                    opts.add(optOf(options.get(SETTINGS + key)));
                }
            }
            for (var section : page.sections()) {
                if (section.keys().stream().noneMatch(visibility::shows)) continue;
                opts.add(Opt.header(SETTINGS + "section." + section.title()));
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
            playerInput = new GlassField(this::c, font, inputX, y, inputWidth - 22, 20, Component.translatable(SETTINGS + "blocked_players")).hint(Component.translatable(SETTINGS + "player_name").getString());
            playerInput.setMaxLength(32);
            playerInput.setValue(playerDraft);
            addPlayer = new GlassButton(this::c, Component.literal("+"), b -> insertPlayer(), inputX + inputWidth - 20, y, 20, 20);
            addPlayer.active = canInsertPlayer();
            playerInput.setResponder(value -> {
                playerDraft = value;
                addPlayer.active = canInsertPlayer();
            });
            return List.of(playerInput, addPlayer);
        }, 1));
        for (int i = 0; i < blockedPlayers.size(); i++) {
            int idx = i;
            chat.add(Opt.multi(SETTINGS + "blocked_players", y -> {
                EditBox box = new GlassField(this::c, font, inputX, y, inputWidth - 22, 20, Component.translatable(SETTINGS + "blocked_players"));
                box.setMaxLength(32);
                box.setValue(blockedPlayers.get(idx));
                box.setResponder(value -> {
                    blockedPlayers.set(idx, value.trim());
                    addPlayer.active = canInsertPlayer();
                });
                var remove = new GlassButton(this::c, Component.literal("\u2715"), b -> {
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
            case BOOL -> new Opt(d.key(), y -> mkBoolButton(y, d.key(), (ModConfigSpec.BooleanValue) d.value()),
                d.previewColor(), d.value());
            case SLIDER -> new Opt(d.key(), y -> mkIntSlider(y, d.key(), (ModConfigSpec.IntValue) d.value(), d.min(), d.max()),
                d.previewColor(), d.value());
            case HEX -> new Opt(d.key(), y -> colorButton(d, y), d.previewColor(), d.value());
            case TEXT -> new Opt(d.key(), y -> {
                EditBox box = new GlassField(this::c, font, inputX, y, inputWidth, 20, Component.translatable(SETTINGS + "upload_url")).hint(Component.translatable(SETTINGS + "default_host").getString());
                box.setMaxLength(512);
                box.setValue(((ModConfigSpec.ConfigValue<String>) d.value()).get());
                box.setResponder(v -> edit((ModConfigSpec.ConfigValue<String>) d.value(), v));
                return box;
            }, d.previewColor(), d.value());
            case PATTERN -> new Opt(d.key(), y -> mkPatternBox(y,
                new ArrayList<>(((ModConfigSpec.ConfigValue<List<? extends String>>) d.value()).get()),
                parts -> edit((ModConfigSpec.ConfigValue<List<? extends String>>) d.value(), new ArrayList<>(parts))),
                d.previewColor(), d.value());
            case ENUM_CYCLE -> new Opt(d.key(), y -> mkStyleButton(y, (ModConfigSpec.EnumValue<AnimationStyle>) d.value()),
                d.previewColor(), d.value());
            case THEME_CYCLE -> new Opt(d.key(), null, this::themeButtons, 1, d.previewColor(), d.value());
            case TIME_SEP -> new Opt(d.key(), this::mkTimeSepButton, d.previewColor(), d.value());
            case BG_IMAGE -> new Opt(d.key(), null, y -> mkBgImageWidgets(y,
                (ModConfigSpec.ConfigValue<String>) d.value()), 1, d.previewColor(), d.value());
        };
    }

    public ChatBubbleConfigScreen(Screen lastScreen) {
        super(Component.translatable("e33chat.config.title"));
        this.lastScreen = lastScreen;
        snapshotAll();
    }

    // 快照全部可编辑配置项（常用语除外，那在游戏内面板管理）
    private void snapshotAll() {
        for (OptionDef d : options.values())
            tracked.add(track(d.value()));
        tracked.add(track(ChatBubbleConfig.PANEL_BG_CROP));
        tracked.add(new Tracked() {
            public boolean changed() { return !initialPlayers.equals(blockedPlayers); }
            public void revert() {
                if (playersApplied) ChatBubbleConfig.BLOCKED_PLAYERS.set(new ArrayList<>(initialPlayers));
            }
        });
    }

    @Override
    protected void init() {
        var screenWindow = minecraft.getWindow();
        viewport = UiViewport.fit(screenWindow.getWidth(), screenWindow.getHeight(),
                screenWindow.getGuiScale(), openingScale);
        width = viewport.width();
        height = viewport.height();
        // Translucent background: vanilla still renders the HUD behind an open
        // screen, so hide it while this config screen is open; restore later.
        // Hide the HUD via HudVisibility (RenderGuiEvent.Pre cancellation);
        // options.hideGui is the F1 flag and would also hide the hand.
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
                GlassButton button = new GlassButton(this::c, Component.translatable(SETTINGS + "tab." + SettingsPages.TABS.get(i)),
                    b -> selectNotifications(tab), x, treeTop, end-x-UiTokens.XS, 20).selected(i == notificationPage);
                notificationTabs.add(button);
            }
        }

        rightPane.setOffset(Mth.clamp(rightPane.offset(), 0, calcMaxScroll()));
        treePane.setOffset(Mth.clamp(treePane.offset(), 0, calcTreeMaxScroll()));

        int y = viewTop() - rightPane.offset();
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + controlOffset();
            List<AbstractWidget> widgets = opt.multiFactory() == null
                ? List.of(opt.factory().create(cy)) : opt.multiFactory().create(cy);
            widgetCounts.add(widgets.size());
            for (AbstractWidget w : widgets) {
                w.visible = cy < viewBottom() && cy + w.getHeight() > viewTop();
                if (!w.visible && getFocused() == w) setFocused(null);
                scrollWidgets.add(addRenderableWidget(w));
            }
            y += rowHeight() * opt.rows();
        }

        doneBtn = addRenderableWidget(new GlassButton(this::c, CommonComponents.GUI_DONE, btn -> doClose(), width / 2 - layout.footerHalf(), layout.footerY(), 2 * layout.footerHalf(), 20));
        exitBtn = addRenderableWidget(new GlassButton(this::c, Component.translatable("e33chat.config.exit"), btn -> doExit(), width / 2 - layout.footerHalf() - UiTokens.SM, layout.footerY(), layout.footerHalf(), 20));
        saveBtn = addRenderableWidget(new GlassButton(this::c, Component.translatable("e33chat.config.save"), btn -> doClose(), width / 2 + UiTokens.SM, layout.footerY(), layout.footerHalf(), 20));
    }

    // 切换 tab：看该 tab 全部分区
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
        clearWidgets();
        init();
    }

    private List<Opt> visibleOpts() {
        return cats.get(selectedCat).opts();
    }

    private List<AbstractWidget> themeButtons(int y) {
        List<AbstractWidget> buttons = new java.util.ArrayList<>();
        var presets = ChatBubbleTheme.values();
        for (var preset : presets) {
            int x = inputX + preset.ordinal() * (inputWidth+UiTokens.XS) / presets.length;
            int end = inputX + (preset.ordinal()+1) * (inputWidth+UiTokens.XS) / presets.length;
            var label = Component.translatable("e33chat.theme." + preset.name().toLowerCase(java.util.Locale.ROOT));
            buttons.add(new GlassButton(this::c, label, button -> edit(ChatBubbleConfig.THEME, preset), x, y, end-x-UiTokens.XS, 20).swatch(preset));
        }
        return buttons;
    }

    // Animation style cycle buttons (SLIDE → FADE → ZOOM → NONE → ...)
    private Button mkStyleButton(int y, ModConfigSpec.EnumValue<AnimationStyle> cfg) {
        AnimationStyle[] values = AnimationStyle.values();
        return new GlassButton(this::c,
            Component.translatable("e33chat.config.anim_style." + cfg.get().name().toLowerCase(java.util.Locale.ROOT)),
            btn -> {
                int next = (cfg.get().ordinal() + 1) % values.length;
                edit(cfg, values[next]);
                btn.setMessage(Component.translatable("e33chat.config.anim_style." + values[next].name().toLowerCase(java.util.Locale.ROOT)));
            }
        , inputX, y, inputWidth, 20);
    }

    private Button mkBoolButton(int y, String key, ModConfigSpec.BooleanValue cfg) {
        boolean invert = key.equals(SETTINGS + "hide_chat_icon");
        boolean v = invert != cfg.get();
        return new GlassButton(this::c,
            v ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF,
            btn -> {
                boolean nv = !cfg.get();
                edit(cfg, nv);
                if (SettingsPages.changesLayout(key.substring(SETTINGS.length()))) { rebuild(); return; }
                btn.setMessage(nv ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
            }
        , inputX + inputWidth - UiTokens.SWITCH_W, y, UiTokens.SWITCH_W, 20);
    }

    private IntSlider mkIntSlider(int y, String key, ModConfigSpec.IntValue cfg, int min, int max) {
        if (key.equals(SETTINGS + "sidebar_width")) max = Math.max(cfg.get(), Math.max(max, width));
        return new IntSlider(inputX, y, inputWidth, 20, key, cfg, min, max);
    }

    // 整数滑条：复用原版灰滑条渲染，拖拽/键盘映射回 [min,max] 写回配置
    private static String sliderLabel(String key, int value) {
        if (key.equals(SETTINGS + "history_retention") && value == 0)
            return Component.translatable(SETTINGS + "forever").getString();
        if (key.equals(SETTINGS + "mention_banner_duration")) return value + " s";
        if (key.startsWith(SETTINGS + "hud_icon_")) return value + " px";
        return ConfigLayout.display(key, value);
    }

    private class IntSlider extends AbstractSliderButton {
        private final UiFeedback.Track motion = new UiFeedback.Track();
        private final ModConfigSpec.IntValue cfg;
        private final String key;
        private final int min, max;
        IntSlider(int x, int y, int w, int h, String key, ModConfigSpec.IntValue cfg, int min, int max) {
            super(x, y, w, h, Component.literal(sliderLabel(key, cfg.get())),
                (cfg.get() - min) / (double) (max - min));
            this.cfg = cfg;
            this.key = key;
            this.min = min;
            this.max = max;
        }
        @Override
        public void renderWidget(GuiGraphics g, int mx, int my, float delta) {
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
                case 263 -> cfg.get() - step;
                case 262 -> cfg.get() + step;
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
            edit(cfg, (int) Math.round(min + value * (max - min)));
        }
        @Override
        protected void updateMessage() {
            setMessage(Component.literal(sliderLabel(key, cfg.get())));
        }
    }

    private static final int[] TIME_SEP_PRESETS = {1, 5, 10, 15, 30, 0};

    private Button mkTimeSepButton(int y) {
        int cur = ChatBubbleConfig.TIME_SEPARATOR_MINUTES.get();
        String label = cur == 0 ? Component.translatable("e33chat.config.time_separator.disable").getString()
            : cur + " " + Component.translatable("e33chat.config.time_separator.minute").getString();
        return new GlassButton(this::c, Component.literal(label), btn -> {
            int idx = -1;
            for (int i = 0; i < TIME_SEP_PRESETS.length; i++) {
                if (TIME_SEP_PRESETS[i] == ChatBubbleConfig.TIME_SEPARATOR_MINUTES.get()) {
                    idx = i; break;
                }
            }
            int next = TIME_SEP_PRESETS[(idx + 1) % TIME_SEP_PRESETS.length];
            edit(ChatBubbleConfig.TIME_SEPARATOR_MINUTES, next);
            String nl = next == 0 ? Component.translatable("e33chat.config.time_separator.disable").getString()
                : next + " " + Component.translatable("e33chat.config.time_separator.minute").getString();
            btn.setMessage(Component.literal(nl));
        }, inputX, y, inputWidth, 20);
    }

    /** Single-button background-image row: label follows the configured state.
     *  Empty = "Browse…" (opens the file dialog), set = "Clear" (resets it). */
    /**
     * Browse… when unset; "Adjust framing" + "Clear" once a picture is chosen.
     * Picking a picture opens the framing editor straight away — a wide image
     * over this narrow panel almost always needs framing, so making the user
     * find it in a second step would just be a hidden feature.
     */
    private List<AbstractWidget> mkBgImageWidgets(int y, ModConfigSpec.ConfigValue<String> value) {
        boolean hasImage = value.get() != null && !value.get().isBlank();
        List<AbstractWidget> out = new ArrayList<>();
        if (!hasImage) {
            Button browse = new GlassButton(this::c, Component.translatable("e33chat.config.panel_bg_browse"), b ->
                com.niuqu.e33chat.compat.NativeFileDialog.pickImage(f -> {
                    if (f == null || !f.isFile()) return;
                    edit(value, new ClientAssets(minecraft.gameDirectory.toPath()).wallpaper(f.getAbsolutePath()));
                    openCropEditor();
                }), inputX, y, inputWidth, 20);
            out.add(browse);
            return out;
        }
        int half = (inputWidth - UiTokens.SM) / 2;
        Button adjust = new GlassButton(this::c, Component.translatable("e33chat.config.panel_bg_adjust"), b ->
            openCropEditor(), inputX, y, half, 20);
        Button clear = new GlassButton(this::c, Component.translatable("e33chat.config.panel_bg_clear"), b -> {
            edit(value, "");
            // Framing belongs to the picture; dropping the picture drops it too.
            edit(ChatBubbleConfig.PANEL_BG_CROP, "");
            rebuild();
        }, inputX + half + UiTokens.SM, y, inputWidth - half - UiTokens.SM, 20);
        out.add(adjust);
        out.add(clear);
        return out;
    }

    /** Opens the framing editor once the chosen picture's texture is ready. */
    private void openCropEditor() {
        minecraft.setScreen(new com.niuqu.e33chat.ui.PanelCropScreen(this));
    }

    private record BubbleSample(int own, int other, int ownText, int otherText) {}

    private BubbleSample bubbleSample() {
        int other = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_BUBBLE_COLOR.get(), 0xFF4A4A4A);
        int own = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_BUBBLE_COLOR.get(), ChatBubbleTheme.ACCENT);
        int otherT = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_TEXT_COLOR.get(), 0xFFFFFFFF);
        int ownT = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_TEXT_COLOR.get(), 0xFFFFFFFF);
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
        var label = Component.translatable(option.key());
        return new GlassButton(this::c, label, button -> {
            pickerSlide = new UiFeedback.ScreenSlide();
            picker = new ColorPicker(label.getString(), color.getAsInt(), v -> edit((ModConfigSpec.ConfigValue<String>) option.value(), v));
        }, inputX + inputWidth - w, y, w, 20).color(color);
    }

    private EditBox mkPatternBox(int y, List<String> initial, java.util.function.Consumer<List<String>> onChange) {
        EditBox box = new GlassField(this::c, font, inputX, y, inputWidth, 20, Component.translatable(SETTINGS + "sidebar_hide_patterns")).hint("Bot*, NPC*");
        box.setMaxLength(200);
        box.setValue(String.join(", ", initial));
        box.setResponder(s -> {
            List<String> parts = new ArrayList<>();
            for (String part : s.split(",")) {
                String trimmed = part.trim();
                if (!trimmed.isEmpty()) parts.add(trimmed);
            }
            onChange.accept(parts);
        });
        return box;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var glassBefore = com.niuqu.e33chat.config.ChatBubbleConfig.layers().enter();
        var previous = viewport.enter();
        float opacityBefore = UiFeedback.opacity();
        slide.frame(net.minecraft.Util.getMillis(), UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        g.pose().pushPose();
        try {
            g.pose().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            if (com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_ENABLED.get()) {
                g.flush();
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(width, height, slide.backdrop(com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_STRENGTH.get()));
            }
            UiFeedback.opacity(opacityBefore * slide.alpha());
            g.pose().translate(0, slide.offset(), 0);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY) - slide.offset(), partialTick);
        } finally {
            UiFeedback.opacity(opacityBefore);
            g.pose().popPose();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }

    private UiViewport viewport;
    private final UiFeedback.ScreenSlide slide = new UiFeedback.ScreenSlide();

    private void returnToParent() {
        if (minecraft.screen == this && com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get()) slide.close(net.minecraft.Util.getMillis());
        else minecraft.setScreen(lastScreen);
    }

    @Override public void tick() {
        super.tick();
        if (saveFailed && !slide.closing()) tracked.forEach(Tracked::apply);
        if (wallpaperFailed != com.niuqu.e33chat.render.PanelBackground.failed()) rebuild();
        if (slide.finished(net.minecraft.Util.getMillis())) minecraft.setScreen(lastScreen);
    }

    private void renderInterface(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int pointerX = mouseX, pointerYRaw = mouseY;
        if (picker != null) mouseX = mouseY = -1000;
        tickAnims();
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var colors = c();
        int right = layout.right(), top = layout.top();
        RoundRectRenderer.configPanel(g, layout.left(), top, layout.width(), layout.height(), colors.configBg(), ConfigLayout.FRAME_RADIUS);
        float paneRadius = layout.paneRadius(ChatBubbleConfig.UI_RADIUS.get());
        RoundRectRenderer.fill(g, layout.panelLeft(), layout.panelTop(), layout.navRight(), layout.panelBottom(), paneRadius, GlassMode.current().surface(colors.sidebarBg()));
        RoundRectRenderer.fill(g, layout.contentLeft(), layout.panelTop(), layout.panelRight(), layout.panelBottom(), paneRadius, GlassMode.current().content(colors.panelBg()));
        int changed = changeCount();
        UiLabel.draw(g, saveFailed ? Component.translatable("e33chat.config.save_failed").getString() : title.getString(), Style.HEADING, treeX+UiTokens.TIGHT, layout.titleY(),
            changed == 0 ? layout.width()-UiTokens.MARGIN : layout.width()-122, colors.configTitle(), false);
        if (changed > 0)
            UiLabel.draw(g, Component.translatable("e33chat.config.changed", changed).getString(), Style.META,
                right-UiTokens.XL, layout.titleY(), 92, colors.textSecondary(), true);

        RoundRectRenderer.clip(g, treeX, treeTop, dividerX, viewBottom());
        String tooltipKey = null;
        int ly = treeTop - treePane.offset();
        int categoryHeight = layout.categoryHeight();
        int selectedY = ly + Math.round(feedback.selectionPosition(categoryPosition, selectedCat) * categoryHeight);
        RoundRectRenderer.fill(g, treeX, selectedY, treeX + treeWidth, selectedY + categoryHeight,
                layout.rowRadius(ChatBubbleConfig.UI_RADIUS.get()), colors.navigation(true, 0, 1f));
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
            String label = Component.translatable(labelKey).getString();
            if (opt.isHeader()) {
                RoundRectRenderer.inset(g, optLabelX, y+11, optLabelX+UiTokens.TIGHT, y+21, 1.5f, c().configSection());
                UiLabel.draw(g, label, Style.HEADING, optLabelX+UiTokens.LG, y+UiTokens.FRAME, optAreaW() - UiTokens.LG, colors.textPrimary(), false);
                y += h;
                continue;
            }
            boolean hover = mouseX >= optLabelX && mouseX < optLabelX+optAreaW() && mouseY >= viewTop()
                && mouseY < viewBottom() && mouseY >= y && mouseY < y+h;
            RoundRectRenderer.fill(g, optLabelX, y+1, optLabelX+optAreaW(), y+h-1, layout.rowRadius(ChatBubbleConfig.UI_RADIUS.get()),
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
            long now = net.minecraft.Util.getMillis();
            pickerSlide.frame(now, UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
            if (pickerSlide.finished(now) || (pickerSlide.closing() && pickerSlide.alpha() == 0)) {
                picker = null;
            } else {
                UiFeedback.opacity(UiFeedback.opacity() * pickerSlide.alpha());
                drawPicker(g, pointerX, pointerYRaw - pickerSlide.offset());
            }
            return;
        }
        if (feedback.tooltipReady(tooltipKey, net.minecraft.Util.getMillis())) {
            var lines = BodyText.wrap(Component.translatable(tooltipKey), font, Math.min(190, width - 2 * UiTokens.XL));
            int tw = 2 * UiTokens.LG;
            for (var line : lines) tw = Math.max(tw, BodyText.width(line, font) + 2 * UiTokens.LG);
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

    // 画两条示例气泡（他人左/灰、自己右/蓝），圆角实时读配置（0=直角自动 fallback）
    private void drawBubblePreview(GuiGraphics g) {
        int top = treeTop;
        var sample = bubbleSample();
        int own = sample.own(), other = sample.other(), ownT = sample.ownText(), otherT = sample.otherText();
        float rad = ChatBubbleConfig.BUBBLE_CORNER_RADIUS.get();
        Component otherMsg = Component.translatable("e33chat.config.preview.sample_other");
        Component ownMsg = Component.translatable("e33chat.config.preview.sample_own");
        int area = layout.previewWidth();
        int w = layout.stackSamples() ? area : (area - UiTokens.LG) / 2;
        int mx = optLabelX + area - w;
        int h = layout.sampleHeight();
        int ownTop = top + layout.ownSampleY();
        RoundRectRenderer.bubble(g, optLabelX, top, optLabelX+w, top+h, rad, other, com.niuqu.e33chat.render.BubbleLayout.mode(false, false, false, 0));
        UiLabel.centered(g, otherMsg.getString(), optLabelX+w/2, top+h/2, w-UiTokens.LG, otherT);
        RoundRectRenderer.bubble(g, mx, ownTop, mx+w, ownTop+h, rad, own, com.niuqu.e33chat.render.BubbleLayout.mode(true, false, false, 0));
        UiLabel.centered(g, ownMsg.getString(), mx+w/2, ownTop+h/2, w-UiTokens.LG, ownT);
    }

    private boolean drawTreeRow(GuiGraphics g, String key, int y, int cat, int mx, int my) {
        int x = treeX, end = treeX + treeWidth;
        int h = layout.categoryHeight();
        if (y+h <= treeTop || y >= viewBottom()) return false;
        boolean selected = selectedCat == cat;
        boolean hot = mx >= x && mx < end && my >= treeTop && my < viewBottom() && my >= y && my < y+h;
        var colors = c();
        float level = feedback.level(key, UiFeedback.Family.ROW, hot, false);
        if (level > 0)
            RoundRectRenderer.fill(g, x, y, end, y+h, layout.rowRadius(ChatBubbleConfig.UI_RADIUS.get()),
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
        String label = Component.translatable(key).getString();
        int available = end - tx - UiTokens.XS;
        var style = UiLabel.labelWidth(label, Style.LABEL) <= available ? Style.LABEL : Style.META;
        UiLabel.draw(g, label, style, tx, cy, available, selected ? colors.textPrimary() : colors.textSecondary(), false);
        return hot && UiLabel.labelWidth(label, style) > available;
    }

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
            if (code == 67) minecraft.keyboardHandler.setClipboard(picker.hex());
            if (code == 86) picker.paste(minecraft.keyboardHandler.getClipboard().trim());
        }
        return true;
    }

    @Override
    public boolean charTyped(char ch, int mods) {
        return picker != null || super.charTyped(ch, mods);
    }

    private UiFeedback.ScreenSlide pickerSlide;

    private void dismissPicker() {
        pickerSlide.close(net.minecraft.Util.getMillis());
    }

    private void drawPicker(GuiGraphics g, int mx, int my) {
        var b = ColorPicker.bounds(width, height);
        var colors = c();
        RoundRectRenderer.rect(g, 0, 0, width, height, colors.scrim());
        g.pose().translate(0, pickerSlide.offset(), 0);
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
            UiLabel.centered(g, Component.translatable(i==0 ? "gui.cancel" : "gui.done").getString(),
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
                if (target != null) feedback.press(target, net.minecraft.Util.getMillis());
                switch (picker.click(bounds, mouseX, y)) {
                    case ACCEPT -> { picker.accept(); dismissPicker(); }
                    case CANCEL -> dismissPicker();
                    case OPEN -> { }
                }
            }
            return true;
        }
        // 滚动条命中优先于树/色板：拖 thumb 或点轨道翻页（两区 x 不与其它点击区重叠）
        int w = SCROLLBAR_W;
        int rMax = calcMaxScroll();
        if (rMax > 0 && mouseX >= rTrackX() && mouseX < rTrackX() + w
                && mouseY >= viewTop() && mouseY < viewBottom()) {
            int th = com.niuqu.e33chat.render.ChatScrollbar.thumbHeight(rTrackH(), rTotalH());
            int ty = com.niuqu.e33chat.render.ChatScrollbar.thumbY(viewTop(), rTrackH(), th, rightPane.offset(), rMax);
            if (mouseY < ty) startR(rightPane.offset() - rTrackH(), 120);
            else if (mouseY > ty + th) startR(rightPane.offset() + rTrackH(), 120);
            else rightPane.dragStart((int) mouseY);
            return true;
        }
        int tMax = calcTreeMaxScroll();
        if (tMax > 0 && mouseX >= tTrackX() && mouseX < tTrackX() + w
                && mouseY >= treeTop && mouseY < viewBottom()) {
            int th = com.niuqu.e33chat.render.ChatScrollbar.thumbHeight(tTrackH(), tTotalH());
            int ty = com.niuqu.e33chat.render.ChatScrollbar.thumbY(treeTop, tTrackH(), th, treePane.offset(), tMax);
            if (mouseY < ty) startT(treePane.offset() - tTrackH(), 120);
            else if (mouseY > ty + th) startT(treePane.offset() + tTrackH(), 120);
            else treePane.dragStart((int) mouseY);
            return true;
        }
        if (button == 0 && mouseY >= treeTop && mouseY < viewBottom() && mouseX >= treeX && mouseX < treeX+treeWidth) {
            int page = (int)(mouseY - treeTop + treePane.offset()) / layout.categoryHeight();
            if (page < cats.size()) {
                feedback.press(cats.get(page).key(), net.minecraft.Util.getMillis());
                switchCategory(page);
            }
            return true;
        }
        if (notifications() && mouseY >= treeTop && mouseY < viewTop()) {
            for (var tab : notificationTabs) if (tab.mouseClicked(mouseX, mouseY, button)) return true;
            return false;
        }
        if (mouseY < viewTop() || mouseY >= viewBottom()) {
            for (var footer : new Button[]{doneBtn, exitBtn, saveBtn}) {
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


    private int changeCount() {
        int n = 0;
        for (Tracked t : tracked) if (t.changed()) n++;
        return n;
    }

    private void revertAll() {
        for (Tracked t : tracked) t.revert();
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // no-op：背景已在 render() 开头画一次。这里若再 fill，会被 super.render 排到手画文字
        // 之后上屏而把文字盖暗（见 render() 注释）。
    }

    private int optAreaW() { return rTrackX() - optLabelX - (calcMaxScroll() > 0 ? UiTokens.XS : 0); }

    // 预设色板的左缘：与选项标签左对齐

    // 选项滚动区的顶：预览带显示时让出顶部 + 间距，否则从标题下方开始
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

    // 选项滚动区的下边界：按钮栏上方留 7px
    private int viewBottom() { return layout.viewBottom(); }

    private int calcMaxScroll() {
        return Math.max(0, viewTop() + contentHeight - viewBottom());
    }

    // 左侧标签树的总滚动量
    private int calcTreeMaxScroll() {
        return Math.max(0, cats.size() * layout.categoryHeight() - tTrackH());
    }

    // 按当前 rightPane.offset() 重排右侧控件的 y 与可见性
    private void relayoutWidgets() {
        int y = viewTop() - rightPane.offset();
        int wi = 0, row = 0;
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + controlOffset();
            int count = widgetCounts.get(row++);
            for (int k = 0; k < count; k++) {
                AbstractWidget w = scrollWidgets.get(wi++);
                w.setY(cy);
                w.visible = cy < viewBottom() && cy + w.getHeight() > viewTop();
                if (!w.visible && getFocused() == w) setFocused(null);
            }
            y += rowHeight() * opt.rows();
        }
    }

    // ---- 滚动条 + 平滑滚动：复用 ChatScrollbar 几何 + Animation 缓出，常驻显示 ----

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

    // 每帧推进两区缓出动画并同步右侧控件 y；render 开头调一次
    private void tickAnims() {
        boolean motion = ChatBubbleConfig.ANIMATION_ENABLED.get();
        rightPane.tick(calcMaxScroll(), motion);
        treePane.tick(calcTreeMaxScroll(), motion);
        relayoutWidgets();
    }

    // 常驻滚动条：maxScroll<=0 不画；track 淡、thumb 实（拖拽/悬停加亮）
    private void drawBar(GuiGraphics g, int trackX, int top, int bot,
                         int totalH, int offset, int maxScroll,
                         double mx, double my, boolean dragging) {
        if (maxScroll <= 0) return;
        int trackH = bot - top;
        int th = com.niuqu.e33chat.render.ChatScrollbar.thumbHeight(trackH, totalH);
        int ty = com.niuqu.e33chat.render.ChatScrollbar.thumbY(top, trackH, th, offset, maxScroll);
        int w = SCROLLBAR_W;
        boolean hot = dragging || com.niuqu.e33chat.render.ChatScrollbar.isHoveringThumb(mx, my, trackX, ty, th);
        RoundRectRenderer.inset(g, trackX+UiTokens.HAIRLINE, top, trackX+w-UiTokens.HAIRLINE, bot, UiTokens.DOT_RADIUS, c().divider());
        RoundRectRenderer.inset(g, trackX, ty, trackX+w, ty+th, UiTokens.SCROLL_RADIUS, hot ? c().scrollbarHover() : c().scrollbar());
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
        // 鼠标在左树区域滚左树，否则滚右侧选项；wheel 只设目标、开缓出动画，不硬跳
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

    private boolean saveFailed;

    private void doClose() {
        var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        var cleaned = new ArrayList<>(blockedPlayers);
        cleaned.removeIf(name -> name.isBlank() || !names.add(name.trim()));
        try {
            tracked.forEach(Tracked::apply);
            if ((playersApplied || !initialPlayers.equals(blockedPlayers))
                    && !ChatBubbleConfig.BLOCKED_PLAYERS.get().equals(cleaned)) {
                playersApplied = true;
                ChatBubbleConfig.BLOCKED_PLAYERS.set(cleaned);
            }
            saveFailed = !ChatBubbleMod.saveClientConfig();
        } catch (com.electronwill.nightconfig.core.io.WritingException e) {
            com.mojang.logging.LogUtils.getLogger().warn("[e33chat] Failed to apply config edits", e);
            saveFailed = true;
        }
        if (saveFailed) return;
        ChatMessageStore.purgeBlocked(ChatBubbleConfig.BLOCKED_PLAYERS.get());
        // 纹理走 blit(RL) 懒加载，配置改动无需重新烘焙
        returnToParent();
    }

    // 退出：全部回滚到打开时的快照
    private void doExit() {
        try {
            revertAll();
            returnToParent();
        } catch (com.electronwill.nightconfig.core.io.WritingException e) {
            com.mojang.logging.LogUtils.getLogger().warn("[e33chat] Failed to restore config", e);
            saveFailed = true;
        }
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
    public void onClose() {
        int changed = changeCount();
        if (changed > 0) {
            minecraft.setScreen(new GlassConfirmScreen(confirmed -> {
                if (confirmed) doExit();
                else minecraft.setScreen(this);
            },
                Component.translatable("e33chat.config.discard.title"),
                Component.translatable("e33chat.config.discard.message", changed)));
        } else {
            doClose();
        }
    }
}
