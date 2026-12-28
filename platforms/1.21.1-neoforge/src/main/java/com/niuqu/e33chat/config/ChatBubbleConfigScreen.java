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
    private final Screen lastScreen;
    /** True while this screen has pushed its HUD-hide request (see init/removed). */
    private boolean hudHidden;

    private ChatBubbleTheme.Colors c() {
        return ChatBubbleConfig.THEME.get().colors();
    }

    // 分区标题行高：与 rowHeight 对齐，使“标题行”和“选项行”垂直节奏一致、线上下留白对称
    private static final int HEADER_H = 28;
    private static final int CAT_ROW_H = 22;

    private ConfigLayout layout;
    private final List<Integer> widgetCounts = new ArrayList<>();
    private int treeTop, treeX, treeWidth, inputWidth;
    private int dividerX, optLabelX, inputX;
    private static final String BUBBLES = "e33chat.config.section.bubble_font";
    private final int openingScale = ChatBubbleConfig.UI_SCALE.get();
    private static final int SCROLLBAR_W = com.niuqu.e33chat.render.ChatScrollbar.WIDTH;
    private int selectedCat;
    private int notificationPage;
    private final List<GlassButton> notificationTabs = new ArrayList<>();
    private final int[] notificationOffsets = new int[3];
    private final List<String> blockedPlayers = new ArrayList<>(ChatBubbleConfig.BLOCKED_PLAYERS.get());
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
        void revert();
    }
    @SuppressWarnings({"rawtypes", "unchecked"})
    private Tracked track(ModConfigSpec.ConfigValue v) {
        Object snapshot = v.get();
        return new Tracked() {
            @Override public boolean changed() { return !Objects.equals(v.get(), snapshot); }
            @Override public void revert() { v.set(snapshot); }
        };
    }
    private final List<Tracked> tracked = new ArrayList<>();
    private Button doneBtn, exitBtn, saveBtn;

    // “气泡与字体”分区在 chat tab 内的子分类序号（自适应 buildCats 顺序）
    private boolean showPreview() {
        return cats.get(selectedCat).key().equals(BUBBLES)
            && viewBottom() - treeTop >= layout.previewHeight() + rowHeight();
    }

    // ===== OptionDef 注册表（2.3.15，D4）=====
    // 单一事实来源：注册表描述"哪个 toml 键放哪个 GUI 行"。toml 键名/默认值/范围
    // 仍在 ChatBubbleConfig define*() 原样保留（红线不动）。buildCats() / snapshotAll()
    // / 色板点击全部由注册表派生，杜绝手写清单漂移。
    private enum Kind { BOOL, SLIDER, HEX, TEXT, PATTERN, ENUM_CYCLE, GLASS, THEME_CYCLE, TIME_SEP, BG_IMAGE }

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

    private record SectionDef(String key, List<OptionDef> opts) {
        static SectionDef of(String key, OptionDef... opts) { return new SectionDef(key, List.of(opts)); }
    }

    private static final List<SectionDef> CHAT_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.panel",
            OptionDef.themeCycle("e33chat.config.theme", ChatBubbleConfig.THEME),
            OptionDef.slider("e33chat.config.ui_scale", ChatBubbleConfig.UI_SCALE, 75, 200),
                OptionDef.slider("e33chat.config.panel_width", ChatBubbleConfig.PANEL_WIDTH, 400, 1600),
            OptionDef.bool("e33chat.config.panel_fullscreen", ChatBubbleConfig.PANEL_FULLSCREEN),
            new OptionDef("e33chat.config.glass", Kind.GLASS, ChatBubbleConfig.GLASS_MODE, 0, 0, null),
            OptionDef.bool("e33chat.config.blur_enabled", ChatBubbleConfig.BLUR_ENABLED),
            OptionDef.slider("e33chat.config.blur_strength", ChatBubbleConfig.BLUR_STRENGTH, 0, 300),
            OptionDef.slider("e33chat.config.panel_opacity", ChatBubbleConfig.PANEL_OPACITY, 0, 100),
            OptionDef.slider("e33chat.config.card_opacity", ChatBubbleConfig.CARD_OPACITY, 70, 100)),
        SectionDef.of("e33chat.config.section.background",
            OptionDef.bgImage("e33chat.config.panel_bg_image", ChatBubbleConfig.PANEL_BG_IMAGE),
            OptionDef.slider("e33chat.config.panel_bg_opacity", ChatBubbleConfig.PANEL_BG_OPACITY, 0, 100),
            OptionDef.slider("e33chat.config.panel_bg_brightness", ChatBubbleConfig.PANEL_BG_BRIGHTNESS, 0, 100)),
        SectionDef.of("e33chat.config.section.bubble_font",
            OptionDef.slider("e33chat.config.bubble_size", ChatBubbleConfig.BUBBLE_SIZE, 5, 14),
            OptionDef.slider("e33chat.config.bubble_corner_radius", ChatBubbleConfig.BUBBLE_CORNER_RADIUS, 0, 10),
            OptionDef.hex("e33chat.config.own_bubble_color", ChatBubbleConfig.OWN_BUBBLE_COLOR),
            OptionDef.hex("e33chat.config.other_bubble_color", ChatBubbleConfig.OTHER_BUBBLE_COLOR),
            OptionDef.hex("e33chat.config.own_text_color", ChatBubbleConfig.OWN_TEXT_COLOR),
            OptionDef.hex("e33chat.config.other_text_color", ChatBubbleConfig.OTHER_TEXT_COLOR)),
        SectionDef.of("e33chat.config.section.msgdisplay",
            OptionDef.bool("e33chat.config.enabled", ChatBubbleConfig.ENABLED),
            OptionDef.bool("e33chat.config.system_chat_as_bubble", ChatBubbleConfig.SYSTEM_CHAT_AS_BUBBLE),
            OptionDef.bool("e33chat.config.anti_spam", ChatBubbleConfig.ANTI_SPAM),
            OptionDef.bool("e33chat.config.receive_images", ChatBubbleConfig.RECEIVE_IMAGES),
            OptionDef.bool("e33chat.config.color_codes", ChatBubbleConfig.COLOR_CODES),
            OptionDef.slider("e33chat.config.avatar_size", ChatBubbleConfig.AVATAR_SIZE, 12, 32),
            OptionDef.bool("e33chat.config.hide_repeated_avatars", ChatBubbleConfig.HIDE_REPEATED_AVATARS),
            OptionDef.slider("e33chat.config.message_gap", ChatBubbleConfig.MESSAGE_GAP, 0, 12)),
        SectionDef.of("e33chat.config.section.time",
            OptionDef.bool("e33chat.config.twelve_hour", ChatBubbleConfig.TWELVE_HOUR),
            OptionDef.timeSep("e33chat.config.time_separator", ChatBubbleConfig.TIME_SEPARATOR_MINUTES)),
        SectionDef.of("e33chat.config.section.motion",
            OptionDef.bool("e33chat.config.animation", ChatBubbleConfig.ANIMATION_ENABLED),
            OptionDef.enumCycle("e33chat.config.panel_anim_style", ChatBubbleConfig.PANEL_ANIM_STYLE),
            OptionDef.enumCycle("e33chat.config.popup_anim_style", ChatBubbleConfig.POPUP_ANIM_STYLE),
            OptionDef.enumCycle("e33chat.config.message_anim_style", ChatBubbleConfig.MESSAGE_ANIM_STYLE))
    );

    private static final List<SectionDef> HUD_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.icon",
            OptionDef.bool("e33chat.config.red_dot", ChatBubbleConfig.RED_DOT_ENABLED),
            OptionDef.bool("e33chat.config.hide_chat_icon", ChatBubbleConfig.HIDE_CHAT_ICON),
            OptionDef.slider("e33chat.config.hud_icon_x", ChatBubbleConfig.HUD_ICON_X, 0, 400),
            OptionDef.slider("e33chat.config.hud_icon_y", ChatBubbleConfig.HUD_ICON_Y, 0, 400))
    );

    private static final List<SectionDef> NOTIFY_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.mention",
            OptionDef.bool("e33chat.config.mention_banner_enabled", ChatBubbleConfig.MENTION_BANNER_ENABLED),
            OptionDef.bool("e33chat.config.mention_sound_enabled", ChatBubbleConfig.MENTION_SOUND_ENABLED),
            OptionDef.bool("e33chat.config.mention_require_at", ChatBubbleConfig.MENTION_REQUIRE_AT)),
        SectionDef.of("e33chat.config.section.whisper",
            OptionDef.bool("e33chat.config.mention_whisper_banner", ChatBubbleConfig.MENTION_WHISPER_BANNER),
            OptionDef.bool("e33chat.config.sound_whisper", ChatBubbleConfig.SOUND_WHISPER)),
        SectionDef.of("e33chat.config.section.system",
            OptionDef.bool("e33chat.config.system_banner_enabled", ChatBubbleConfig.SYSTEM_BANNER_ENABLED),
            OptionDef.bool("e33chat.config.sound_system", ChatBubbleConfig.SOUND_SYSTEM)),
        SectionDef.of("e33chat.config.section.banner",
            OptionDef.slider("e33chat.config.mention_banner_duration", ChatBubbleConfig.MENTION_BANNER_DURATION, 2, 10),
            OptionDef.slider("e33chat.config.banner_max_stack", ChatBubbleConfig.BANNER_MAX_STACK, 1, 5),
            OptionDef.slider("e33chat.config.banner_corner_radius", ChatBubbleConfig.BANNER_CORNER_RADIUS, 0, 10),
            OptionDef.slider("e33chat.config.banner_opacity", ChatBubbleConfig.BANNER_OPACITY, 0, 100),
            OptionDef.slider("e33chat.config.banner_offset_x", ChatBubbleConfig.BANNER_OFFSET_X, -1000, 1000),
            OptionDef.slider("e33chat.config.banner_offset_y", ChatBubbleConfig.BANNER_OFFSET_Y, -1000, 1000),
            OptionDef.enumCycle("e33chat.config.banner_anim_style", ChatBubbleConfig.BANNER_ANIM_STYLE)),
        SectionDef.of("e33chat.config.section.self",
            OptionDef.bool("e33chat.config.own_mention_notify", ChatBubbleConfig.OWN_MENTION_NOTIFY),
            OptionDef.bool("e33chat.config.own_quote_notify", ChatBubbleConfig.OWN_QUOTE_NOTIFY),
            OptionDef.bool("e33chat.config.own_whisper_notify", ChatBubbleConfig.OWN_WHISPER_NOTIFY)),
        SectionDef.of("e33chat.config.section.sound",
            OptionDef.slider("e33chat.config.sound_volume", ChatBubbleConfig.SOUND_VOLUME, 0, 100),
            OptionDef.bool("e33chat.config.sound_public", ChatBubbleConfig.SOUND_PUBLIC))
    );

    private static final List<SectionDef> SIDEBAR_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.playerlist",
            OptionDef.pattern("e33chat.config.sidebar_hide_patterns", ChatBubbleConfig.SIDEBAR_HIDE_PATTERNS))
    );

    private static final List<SectionDef> ADVANCED_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.history",
            OptionDef.bool("e33chat.config.chat_history", ChatBubbleConfig.CHAT_HISTORY_ENABLED),
            OptionDef.slider("e33chat.config.history_retention", ChatBubbleConfig.HISTORY_RETENTION_DAYS, 0, 365),
            OptionDef.bool("e33chat.config.preserve_input", ChatBubbleConfig.PRESERVE_INPUT),
            OptionDef.bool("e33chat.config.close_chat_on_send", ChatBubbleConfig.CLOSE_CHAT_ON_SEND)),
        SectionDef.of("e33chat.config.section.upload",
            OptionDef.text("e33chat.config.upload_url", ChatBubbleConfig.UPLOAD_URL)),
        SectionDef.of("e33chat.config.section.debug",
            OptionDef.bool("e33chat.config.debug_log", ChatBubbleConfig.DEBUG_LOG))
    );

    private static final List<List<SectionDef>> CAT_SECTIONS = List.of(
        CHAT_SECTIONS.stream().filter(section -> !section.key().equals(BUBBLES)).toList(),
        CHAT_SECTIONS.stream().filter(section -> section.key().equals(BUBBLES)).toList(),
        SIDEBAR_SECTIONS, HUD_SECTIONS, NOTIFY_SECTIONS, ADVANCED_SECTIONS);
    private static final String[] CAT_KEYS = {
        "e33chat.config.cat.chat", BUBBLES, "e33chat.config.cat.sidebar", "e33chat.config.cat.hud",
        "e33chat.config.cat.notify", "e33chat.config.cat.advanced",
    };

    private final java.util.Map<String, OptionDef> notificationOptions = NOTIFY_SECTIONS.stream()
            .flatMap(section -> section.opts().stream())
            .collect(java.util.stream.Collectors.toUnmodifiableMap(OptionDef::key, option -> option));
    private final int[] pageOffsets = new int[CAT_KEYS.length];

    private boolean notifications() { return CAT_KEYS[selectedCat].equals(SETTINGS + "cat.notify"); }

    private void buildCats() {
        // 不缓存：屏蔽列表分区按当前名单动态生成行（删除/添加后 rebuild 重排），
        // 缓存会把行数定死在首次构建
        cats = new ArrayList<>();
        for (int i = 0; i < CAT_KEYS.length; i++) {
            List<Opt> opts = new ArrayList<>();
            var sections = CAT_SECTIONS.get(i);
            if (CAT_KEYS[i].equals(SETTINGS + "cat.notify")) {
                for (String key : SettingsPages.NOTIFICATIONS.get(notificationPage)) {
                    opts.add(optOf(notificationOptions.get(SETTINGS + key)));
                }
            } else if (CAT_KEYS[i].equals(SETTINGS + "cat.hud")) {
                var icon = sections.get(0).opts();
                opts.add(optOf(icon.get(1)));
                if (!ChatBubbleConfig.HIDE_CHAT_ICON.get()) {
                    opts.add(optOf(icon.get(0)));
                    opts.add(optOf(icon.get(2)));
                    opts.add(optOf(icon.get(3)));
                }
            } else {
                for (SectionDef section : sections) {
                    if (!CAT_KEYS[i].equals(BUBBLES) && !CAT_KEYS[i].equals(SETTINGS + "cat.advanced"))
                        opts.add(Opt.header(section.key()));
                    for (OptionDef d : section.opts()) opts.add(optOf(d));
                }
            }
            if (CAT_KEYS[i].equals("e33chat.config.cat.sidebar")) buildBlockedRows(opts);
            cats.add(new Cat(CAT_KEYS[i], opts));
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
                box.setResponder(v -> ((ModConfigSpec.ConfigValue<String>) d.value()).set(v));
                return box;
            }, d.previewColor(), d.value());
            case PATTERN -> new Opt(d.key(), y -> mkPatternBox(y,
                new ArrayList<>(((ModConfigSpec.ConfigValue<List<? extends String>>) d.value()).get()),
                parts -> ((ModConfigSpec.ConfigValue<List<? extends String>>) d.value()).set(new ArrayList<>(parts))),
                d.previewColor(), d.value());
            case ENUM_CYCLE -> new Opt(d.key(), y -> mkStyleButton(y, (ModConfigSpec.EnumValue<AnimationStyle>) d.value()),
                d.previewColor(), d.value());
            case GLASS -> new Opt(d.key(), y -> new GlassButton(this::c, Component.translatable(ChatBubbleConfig.GLASS_MODE.get().key()), button -> {
                var next = ChatBubbleConfig.GLASS_MODE.get().next();
                ChatBubbleConfig.GLASS_MODE.set(next);
                button.setMessage(Component.translatable(next.key()));
            }, inputX, y, inputWidth, 20), null, d.value());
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
        for (List<SectionDef> cat : CAT_SECTIONS)
            for (SectionDef s : cat)
                for (OptionDef d : s.opts())
                    tracked.add(track(d.value()));
        var initialPlayers = List.copyOf(blockedPlayers);
        tracked.add(track(ChatBubbleConfig.PANEL_BG_CROP));
        tracked.add(new Tracked() {
            public boolean changed() { return !initialPlayers.equals(blockedPlayers); }
            public void revert() { blockedPlayers.clear(); blockedPlayers.addAll(initialPlayers); }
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
        int top = selectedCat * CAT_ROW_H;
        treePane.setOffset(Math.max(top + CAT_ROW_H - tTrackH(), Math.min(top, treePane.offset())));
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
            buttons.add(new GlassButton(this::c, label, button -> ChatBubbleConfig.THEME.set(preset), x, y, end-x-UiTokens.XS, 20).swatch(preset));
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
                cfg.set(values[next]);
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
                cfg.set(nv);
                if (invert) { rebuild(); return; }
                btn.setMessage(nv ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
            }
        , inputX + inputWidth - UiTokens.SWITCH_W, y, UiTokens.SWITCH_W, 20);
    }

    private IntSlider mkIntSlider(int y, String key, ModConfigSpec.IntValue cfg, int min, int max) {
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
            int thumb = x + UiTokens.SM + (int) Math.round(value * (w - UiTokens.LG));
            var colors = c();
            float level = feedback.level(this, UiFeedback.Family.FIELD, isHovered(), isFocused());
            RoundRectRenderer.control(g, x, y, x+w, y+20, UiFeedback.Family.FIELD.radius, colors.field(level));
            UiLabel.centered(g, getMessage().getString(), x+w/2, y+UiTokens.MD, w-UiTokens.LG, colors.textPrimary());
            RoundRectRenderer.fill(g, x+UiTokens.SM, y+14, x+w-UiTokens.SM, y+17, 1.5f, colors.sliderTrack());
            RoundRectRenderer.fill(g, x+UiTokens.SM, y+14, thumb, y+17, 1.5f, colors.focusRing());
            int r = 3 + Math.round(level);
            RoundRectRenderer.control(g, thumb-r, y+15-r, thumb+r, y+15+r, r, colors.focusRing());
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
            cfg.set((int) Math.round(min + value * (max - min)));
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
            ChatBubbleConfig.TIME_SEPARATOR_MINUTES.set(next);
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
                    value.set(new ClientAssets(minecraft.gameDirectory.toPath()).wallpaper(f.getAbsolutePath()));
                    openCropEditor();
                }), inputX, y, inputWidth, 20);
            out.add(browse);
            return out;
        }
        int half = (inputWidth - UiTokens.SM) / 2;
        Button adjust = new GlassButton(this::c, Component.translatable("e33chat.config.panel_bg_adjust"), b ->
            openCropEditor(), inputX, y, half, 20);
        Button clear = new GlassButton(this::c, Component.translatable("e33chat.config.panel_bg_clear"), b -> {
            value.set("");
            // Framing belongs to the picture; dropping the picture drops it too.
            ChatBubbleConfig.PANEL_BG_CROP.set("");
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
        other = ChatBubbleConfig.THEME.get().incomingBubble(other);
        otherT = ChatBubbleTheme.readable(otherT, other);
        own = c().outgoing(own);
        ownT = ChatBubbleTheme.readable(ownT, own);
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
            picker = new ColorPicker(label.getString(), color.getAsInt(), ((ModConfigSpec.ConfigValue<String>) option.value())::set);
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
        var glassBefore = com.niuqu.e33chat.config.ChatBubbleConfig.GLASS_MODE.get().enter();
        var previous = viewport.enter();
        g.pose().pushPose();
        try {
            g.pose().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            if (GlassMode.current() != GlassMode.DEFAULT && com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_ENABLED.get()) {
                g.flush();
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(width, height);
            }
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY), partialTick);
        } finally {
            g.pose().popPose();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }

    private UiViewport viewport;

    private void renderInterface(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int pointerX = mouseX, pointerYRaw = mouseY;
        if (picker != null) mouseX = mouseY = -1000;
        tickAnims();
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var colors = c();
        int right = layout.right(), top = layout.top();
        RoundRectRenderer.floatingPanel(g, layout.left(), top, layout.width(), layout.height(), colors.configBg(), GlassMode.current().chrome, UiTokens.SURFACE_RADIUS + ConfigLayout.FRAME_GAP);
        RoundRectRenderer.fill(g, layout.panelLeft(), layout.panelTop(), layout.navRight(), layout.panelBottom(), UiTokens.SURFACE_RADIUS, GlassMode.current().surface(colors.sidebarBg()));
        RoundRectRenderer.fill(g, layout.contentLeft(), layout.panelTop(), layout.panelRight(), layout.panelBottom(), UiTokens.SURFACE_RADIUS, GlassMode.current().content(colors.panelBg()));
        int changed = changeCount();
        UiLabel.draw(g, title.getString(), Style.HEADING, treeX+UiTokens.TIGHT, layout.titleY(),
            changed == 0 ? layout.width()-UiTokens.MARGIN : layout.width()-122, colors.configTitle(), false);
        if (changed > 0)
            UiLabel.draw(g, Component.translatable("e33chat.config.changed", changed).getString(), Style.META,
                right-UiTokens.XL, layout.titleY(), 92, colors.textSecondary(), true);

        RoundRectRenderer.clip(g, treeX, treeTop, dividerX, viewBottom());
        String tooltipKey = null;
        int ly = treeTop - treePane.offset();
        for (int i = 0; i < cats.size(); i++) {
            if (drawTreeRow(g, cats.get(i).key(), ly, i, mouseX, mouseY)) tooltipKey = cats.get(i).key();
            ly += CAT_ROW_H;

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
                RoundRectRenderer.fill(g, optLabelX, y+11, optLabelX+UiTokens.TIGHT, y+21, 1.5f, c().configSection());
                UiLabel.draw(g, label, Style.HEADING, optLabelX+UiTokens.LG, y+UiTokens.FRAME, optAreaW() - UiTokens.LG, colors.textPrimary(), false);
                y += h;
                continue;
            }
            boolean hover = mouseX >= optLabelX && mouseX < optLabelX+optAreaW() && mouseY >= viewTop()
                && mouseY < viewBottom() && mouseY >= y && mouseY < y+h;
            RoundRectRenderer.fill(g, optLabelX, y, optLabelX+optAreaW(), y+h, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, ConfigLayout.PAD),
                GlassMode.current().content(colors.row(feedback.level(opt.key(), UiFeedback.Family.ROW, hover, false))));
            int labelEnd = layout.stacked() ? rTrackX()-UiTokens.MD : inputX-UiTokens.COMPACT;
            int labelY = y + (layout.stacked() ? 9 : rowHeight()/2);
            UiLabel.draw(g, label, Style.LABEL, optLabelX+UiTokens.XS, labelY, labelEnd-optLabelX-UiTokens.XS, colors.configLabel(), false);
            if (hover && mouseX >= optLabelX && mouseX < Math.min(labelEnd, optLabelX + UiTokens.XS + UiLabel.labelWidth(label, Style.LABEL))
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
            drawPicker(g, pointerX, pointerYRaw);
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
        int w = Math.min(130, layout.stacked() ? optAreaW() : (optAreaW()-UiTokens.LG)/2);
        int mx = optLabelX + optAreaW() - w;
        RoundRectRenderer.circular(g, optLabelX, top+UiTokens.TIGHT, optLabelX+w, top+UiTokens.TIGHT+UiTokens.FRAME, rad, other);
        UiLabel.centered(g, otherMsg.getString(), optLabelX+w/2, top+UiTokens.TIGHT+UiTokens.FRAME/2, w-UiTokens.LG, otherT);
        RoundRectRenderer.circular(g, mx, top+layout.ownSampleY(), mx+w, top+layout.ownSampleY()+UiTokens.FRAME, rad, own);
        UiLabel.centered(g, ownMsg.getString(), mx+w/2, top+layout.ownSampleY()+UiTokens.FRAME/2, w-UiTokens.LG, ownT);
    }

    private boolean drawTreeRow(GuiGraphics g, String key, int y, int cat, int mx, int my) {
        int x = treeX, end = treeX + treeWidth;
        int h = CAT_ROW_H;
        if (y+h <= treeTop || y >= viewBottom()) return false;
        boolean selected = selectedCat == cat;
        boolean hot = mx >= x && mx < end && my >= treeTop && my < viewBottom() && my >= y && my < y+h;
        var colors = c();
        float level = feedback.level(key, UiFeedback.Family.ROW, hot, false);
        if (selected || level > 0)
            RoundRectRenderer.inset(g, x, y, end, y+h, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, ConfigLayout.PAD),
                    colors.navigation(selected, level, 1f));
        if (selected) RoundRectRenderer.currentRow(g, x-1, y, h, colors.focusRing());
        int cy = y+h/2;
        boolean icons = treeWidth >= 84;
        if (icons) {
            String icon = switch (key) {
                case "e33chat.config.cat.chat" -> "chat_icon";
                case BUBBLES -> "theme";
                case "e33chat.config.cat.sidebar" -> "profile";
                case "e33chat.config.cat.hud" -> "menu";
                case "e33chat.config.cat.notify" -> "quick_chat";
                default -> "settings";
            };
            RoundRectRenderer.fill(g, x+5, cy-6, x+17, cy+6, -com.niuqu.e33chat.render.SvgIcons.id(icon),
                selected ? colors.configSection() : colors.textSecondary());
        }
        int tx = x + (icons ? 22 : 5);
        String label = Component.translatable(key).getString();
        var style = Style.LABEL;
        int available = end - tx - UiTokens.XS;
        UiLabel.draw(g, label, style, tx, cy, available, selected ? colors.textPrimary() : colors.textSecondary(), false);
        return hot && UiLabel.labelWidth(label, style) > available;
    }

    @Override
    public boolean keyPressed(int code, int scan, int mods) {
        if (picker == null && notifications() && code == 258 && hasControlDown()) {
            selectNotifications(Math.floorMod(notificationPage + (hasShiftDown() ? -1 : 1), notificationTabs.size()));
            return true;
        }
        if (picker == null && playerInput != null && getFocused() == playerInput && (code == 257 || code == 335)) {
            insertPlayer();
            return true;
        }
        if (picker == null) return super.keyPressed(code, scan, mods);
        if (code == 256) picker = null;
        else if (code == 257 || code == 335) {
            picker.accept();
            picker = null;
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

    private void drawPicker(GuiGraphics g, int mx, int my) {
        var b = ColorPicker.bounds(width, height);
        var colors = c();
        RoundRectRenderer.rect(g, 0, 0, width, height, colors.scrim());
        RoundRectRenderer.floatingPanel(g, b.x(), b.y(), b.w(), b.h(), colors.popupBg() | 0xff000000, 1f);
        int cy = b.y()+11;
        UiLabel.draw(g, picker.title, Style.LABEL, b.left(), cy, b.w()-84, colors.textPrimary(), false);
        UiLabel.draw(g, picker.hex(), Style.META, b.right()-27, cy, 49, colors.textSecondary(), true);
        RoundRectRenderer.fill(g, b.right()-24, cy-5, b.right()-13, cy+5, 2, picker.original);
        RoundRectRenderer.fill(g, b.right()-11, cy-5, b.right(), cy+5, 2, picker.rgb());
        for (int x=b.left(); x<b.fieldEnd(); x++) {
            float t = (float)(x-b.left())/(b.fieldEnd()-b.left()-1);
            g.fillGradient(x, b.top(), x+1, b.bottom(), UiFeedback.tint(0xffffffff, picker.hueColor(), t), 0xff000000);
        }
        for (int y=b.top(); y<b.bottom(); y++) {
            float hue = (float)(y-b.top())/(b.bottom()-b.top()-1);
            g.fill(b.right()-13, y, b.right(), y+1, java.awt.Color.HSBtoRGB(hue, 1, 1));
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
            int pad = hot || selected ? 2 : 1;
            RoundRectRenderer.fill(g, left, top, right, top+14, 4, selected ? colors.focusRing() : UiFeedback.tint(colors.divider(), colors.textPrimary(), level));
            RoundRectRenderer.fill(g, left+pad, top+pad, right-pad, top+14-pad, UiTokens.innerRadius(4, pad), color);
        }
        for (int i=0; i<2; i++) {
            int left = i==0 ? b.left() : b.split()+2, right = i==0 ? b.split()-2 : b.right();
            boolean hot = mx>=left && mx<right && my>=b.buttonY() && my<b.buttonY()+19;
            RoundRectRenderer.control(g, left, b.buttonY(), right, b.buttonY()+19, 4, colors.action(feedback.level("picker.action." + i, UiFeedback.Family.ACTION, hot, false), i==1));
            UiLabel.centered(g, Component.translatable(i==0 ? "gui.cancel" : "gui.done").getString(),
                    (left+right)/2, b.buttonY()+9, right-left-4, colors.textPrimary());
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        if (picker != null) {
            if (button == 0) {
                switch (picker.click(ColorPicker.bounds(width, height), mouseX, mouseY)) {
                    case ACCEPT -> { picker.accept(); picker = null; }
                    case CANCEL -> picker = null;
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
            int page = (int)(mouseY - treeTop + treePane.offset()) / CAT_ROW_H;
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
        int total = 0;
        for (Opt opt : visibleOpts())
            total += opt.isHeader() ? HEADER_H : rowHeight() * opt.rows();
        return Math.max(0, viewTop() + total - viewBottom());
    }

    // 左侧标签树的总滚动量
    private int calcTreeMaxScroll() {
        return Math.max(0, cats.size() * CAT_ROW_H - tTrackH());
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
        RoundRectRenderer.fill(g, trackX+UiTokens.HAIRLINE, top, trackX+w-UiTokens.HAIRLINE, bot, UiTokens.DOT_RADIUS, c().divider());
        RoundRectRenderer.fill(g, trackX, ty, trackX+w, ty+th, UiTokens.SCROLL_RADIUS, hot ? c().scrollbarHover() : c().scrollbar());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (picker != null) {
            return true;
        }
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        if (mouseX < treeX-UiTokens.TIGHT || mouseX >= layout.right()-UiTokens.SM || mouseY >= viewBottom()
                || mouseY < (mouseX < dividerX ? treeTop : viewTop())) return false;
        // 鼠标在左树区域滚左树，否则滚右侧选项；wheel 只设目标、开缓出动画，不硬跳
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
        if (picker != null) {
            if (button == 0) picker.drag(ColorPicker.bounds(width, height), mouseX, mouseY);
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
        mouseY = viewport.logical(mouseY);
        if (picker != null) {
            picker.release();
            return true;
        }
        rightPane.dragEnd();
        treePane.dragEnd();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    // 保存：保留改动直接关闭（显式写盘——ModConfigSpec.set() 只改内存，不落盘）
    private void doClose() {
        var names = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        blockedPlayers.removeIf(name -> name.isBlank() || !names.add(name.trim()));
        ChatBubbleConfig.BLOCKED_PLAYERS.set(new ArrayList<>(blockedPlayers));
        ChatBubbleMod.saveClientConfig();
        ChatMessageStore.purgeBlocked(blockedPlayers);
        // 纹理走 blit(RL) 懒加载，配置改动无需重新烘焙
        minecraft.setScreen(lastScreen);
    }

    // 退出：全部回滚到打开时的快照
    private void doExit() {
        revertAll();
        minecraft.setScreen(lastScreen);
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
