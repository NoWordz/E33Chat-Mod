package com.niuqu.e33chat.config;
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
    private static final int HEADER_H = 32;
    private static final int PREVIEW_H = 44;
    private static final int PREVIEW_GAP = UiTokens.LG;
    private static final int CAT_ROW_H = 22;
    private static final int SUB_ROW_H = 18;
    private static final int ACCENT = ChatBubbleTheme.ACCENT;
    private static final String[] PALETTE = {"#FFFFFF", "#000000", "#FF5555", "#FFAA00", "#55FF55", "#5555FF", "#FF55FF", "#1E90FF"};
    private static final int PALETTE_W = PALETTE.length * UiTokens.SECTION - UiTokens.XS;

    private ConfigLayout layout;
    private final List<Integer> widgetCounts = new ArrayList<>();
    private int rowHeight, treeTop, treeX, treeWidth, inputWidth;
    private int dividerX, optLabelX, inputX, previewX;
    private int selectedCat;
    // 当前 tab 内选中的分区索引；-1 = 显示该 tab 全部分区
    private int selectedSub = -1;
    private final com.niuqu.e33chat.render.SmoothScrollPane rightPane = new com.niuqu.e33chat.render.SmoothScrollPane();
    private final com.niuqu.e33chat.render.SmoothScrollPane treePane = new com.niuqu.e33chat.render.SmoothScrollPane();
    private final List<AbstractWidget> scrollWidgets = new ArrayList<>();
    // 左侧树折叠状态（cats 固定 5 个 tab）
    private final boolean[] expanded = {true, true, true, true, true};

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

    // 预览带仅在 chat tab 的“气泡与字体”子分类显示
    private boolean showPreview() {
        return selectedCat == 0 && selectedSub == bubbleFontSub();
    }

    // ===== OptionDef 注册表（2.3.15，D4）=====
    // 单一事实来源：注册表描述"哪个 toml 键放哪个 GUI 行"。toml 键名/默认值/范围
    // 仍在 ChatBubbleConfig define*() 原样保留（红线不动）。buildCats() / snapshotAll()
    // / 色板点击全部由注册表派生，杜绝手写清单漂移。
    private enum Kind { BOOL, INT, SLIDER, HEX, TEXT, PATTERN, ENUM_CYCLE, THEME_CYCLE, TIME_SEP, BG_IMAGE }

    private record OptionDef(String key, Kind kind, ModConfigSpec.ConfigValue<?> value,
                             int min, int max, int maxLen, Supplier<String> previewColor) {
        static OptionDef bool(String key, ModConfigSpec.BooleanValue v) {
            return new OptionDef(key, Kind.BOOL, v, 0, 0, 0, null);
        }
        static OptionDef intBox(String key, ModConfigSpec.IntValue v, int min, int max, int maxLen) {
            return new OptionDef(key, Kind.INT, v, min, max, maxLen, null);
        }
        static OptionDef slider(String key, ModConfigSpec.IntValue v, int min, int max) {
            return new OptionDef(key, Kind.SLIDER, v, min, max, 0, null);
        }
        static OptionDef hex(String key, ModConfigSpec.ConfigValue<String> v) {
            return new OptionDef(key, Kind.HEX, v, 0, 0, 7, v::get);
        }
        static OptionDef text(String key, ModConfigSpec.ConfigValue<String> v) {
            return new OptionDef(key, Kind.TEXT, v, 0, 0, 0, null);
        }
        static OptionDef pattern(String key, ModConfigSpec.ConfigValue<List<? extends String>> v) {
            return new OptionDef(key, Kind.PATTERN, v, 0, 0, 0, null);
        }
        static OptionDef enumCycle(String key, ModConfigSpec.EnumValue<AnimationStyle> v) {
            return new OptionDef(key, Kind.ENUM_CYCLE, v, 0, 0, 0, null);
        }
        static OptionDef themeCycle(String key, ModConfigSpec.EnumValue<ChatBubbleTheme> v) {
            return new OptionDef(key, Kind.THEME_CYCLE, v, 0, 0, 0, null);
        }
        static OptionDef timeSep(String key, ModConfigSpec.IntValue v) {
            return new OptionDef(key, Kind.TIME_SEP, v, 0, 0, 0, null);
        }
        /** Single-button row: "Browse…" when empty, "Clear" once a path is set. */
        static OptionDef bgImage(String key, ModConfigSpec.ConfigValue<String> v) {
            return new OptionDef(key, Kind.BG_IMAGE, v, 0, 0, 0, null);
        }
    }

    private record SectionDef(String key, List<OptionDef> opts) {
        static SectionDef of(String key, OptionDef... opts) { return new SectionDef(key, List.of(opts)); }
    }

    private static final List<SectionDef> CHAT_SECTIONS = List.of(
        SectionDef.of("e33chat.config.section.panel",
            OptionDef.themeCycle("e33chat.config.theme", ChatBubbleConfig.THEME),
            OptionDef.intBox("e33chat.config.ui_scale", ChatBubbleConfig.UI_SCALE, 75, 200, 3),
                OptionDef.intBox("e33chat.config.panel_width", ChatBubbleConfig.PANEL_WIDTH, 400, 1600, 4),
            OptionDef.bool("e33chat.config.panel_fullscreen", ChatBubbleConfig.PANEL_FULLSCREEN),
            OptionDef.bool("e33chat.config.blur_enabled", ChatBubbleConfig.BLUR_ENABLED),
            OptionDef.intBox("e33chat.config.panel_opacity", ChatBubbleConfig.PANEL_OPACITY, 0, 100, 3)),
        SectionDef.of("e33chat.config.section.background",
            OptionDef.bgImage("e33chat.config.panel_bg_image", ChatBubbleConfig.PANEL_BG_IMAGE),
            OptionDef.intBox("e33chat.config.panel_bg_opacity", ChatBubbleConfig.PANEL_BG_OPACITY, 0, 100, 3)),
        SectionDef.of("e33chat.config.section.bubble_font",
            OptionDef.intBox("e33chat.config.bubble_size", ChatBubbleConfig.BUBBLE_SIZE, 5, 14, 2),
            OptionDef.intBox("e33chat.config.bubble_corner_radius", ChatBubbleConfig.BUBBLE_CORNER_RADIUS, 0, 10, 2),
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
            OptionDef.intBox("e33chat.config.avatar_size", ChatBubbleConfig.AVATAR_SIZE, 12, 32, 2),
            OptionDef.bool("e33chat.config.hide_repeated_avatars", ChatBubbleConfig.HIDE_REPEATED_AVATARS),
            OptionDef.intBox("e33chat.config.message_gap", ChatBubbleConfig.MESSAGE_GAP, 0, 12, 2)),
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
            OptionDef.intBox("e33chat.config.hud_icon_x", ChatBubbleConfig.HUD_ICON_X, 0, 400, 3),
            OptionDef.intBox("e33chat.config.hud_icon_y", ChatBubbleConfig.HUD_ICON_Y, 0, 400, 3))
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
            OptionDef.intBox("e33chat.config.mention_banner_duration", ChatBubbleConfig.MENTION_BANNER_DURATION, 2, 10, 2),
            OptionDef.intBox("e33chat.config.banner_max_stack", ChatBubbleConfig.BANNER_MAX_STACK, 1, 5, 2),
            OptionDef.intBox("e33chat.config.banner_corner_radius", ChatBubbleConfig.BANNER_CORNER_RADIUS, 0, 10, 2),
            OptionDef.intBox("e33chat.config.banner_opacity", ChatBubbleConfig.BANNER_OPACITY, 0, 100, 3),
            OptionDef.intBox("e33chat.config.banner_offset_x", ChatBubbleConfig.BANNER_OFFSET_X, -1000, 1000, 2),
            OptionDef.intBox("e33chat.config.banner_offset_y", ChatBubbleConfig.BANNER_OFFSET_Y, -1000, 1000, 2),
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
            OptionDef.intBox("e33chat.config.history_retention", ChatBubbleConfig.HISTORY_RETENTION_DAYS, 0, 365, 3),
            OptionDef.bool("e33chat.config.preserve_input", ChatBubbleConfig.PRESERVE_INPUT),
            OptionDef.bool("e33chat.config.close_chat_on_send", ChatBubbleConfig.CLOSE_CHAT_ON_SEND)),
        SectionDef.of("e33chat.config.section.upload",
            OptionDef.text("e33chat.config.upload_url", ChatBubbleConfig.UPLOAD_URL)),
        SectionDef.of("e33chat.config.section.debug",
            OptionDef.bool("e33chat.config.debug_log", ChatBubbleConfig.DEBUG_LOG))
    );

    private static final List<List<SectionDef>> CAT_SECTIONS = List.of(
        CHAT_SECTIONS, SIDEBAR_SECTIONS, HUD_SECTIONS, NOTIFY_SECTIONS, ADVANCED_SECTIONS);
    private static final String[] CAT_KEYS = {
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
        List<String> blocked = new ArrayList<>(ChatBubbleConfig.BLOCKED_PLAYERS.get());
        for (int i = 0; i < blocked.size(); i++) {
            int idx = i;
            chat.add(Opt.multi("e33chat.config.blocked_players", y -> {
                EditBox box = new GlassField(this::c, font, inputX, y, inputWidth - UiTokens.MARGIN, 20, Component.literal(""));
                box.setValue(blocked.get(idx));
                box.setMaxLength(32);
                box.setResponder(s -> {
                    if (idx < blocked.size() && !s.equals(blocked.get(idx))) {
                        blocked.set(idx, s.trim());
                        ChatBubbleConfig.BLOCKED_PLAYERS.set(blocked);
                        ChatMessageStore.purgeBlocked(blocked);
                    }
                });
                Button rm = new GlassButton(this::c, Component.literal("✕"), b -> {
                    blocked.remove(idx);
                    ChatBubbleConfig.BLOCKED_PLAYERS.set(blocked);
                    ChatMessageStore.purgeBlocked(blocked);
                    rebuild();
                }, inputX + inputWidth - UiFeedback.MENU_ROW - UiTokens.XS, y, UiFeedback.MENU_ROW, UiFeedback.MENU_ROW);
                return List.of(box, rm);
            }, 1));
        }
        chat.add(Opt.multi("e33chat.config.blocked_add", y -> {
            Button add = new GlassButton(this::c, Component.translatable("e33chat.config.blocked_add"), b -> {
                blocked.add("");
                ChatBubbleConfig.BLOCKED_PLAYERS.set(blocked);
                rebuild();
            }, inputX, y, 72, 20);
            return List.of(add);
        }, 1));
    }

    @SuppressWarnings("unchecked")
    private Opt optOf(OptionDef d) {
        return switch (d.kind()) {
            case BOOL -> new Opt(d.key(), y -> mkBoolButton(y, (ModConfigSpec.BooleanValue) d.value()),
                d.previewColor(), d.value());
            case INT -> new Opt(d.key(), y -> mkIntBox(y, "e33chat.config.ui_scale".equals(d.key()), String.valueOf(((ModConfigSpec.IntValue) d.value()).get()),
                d.min(), d.max(), d.maxLen(), ((ModConfigSpec.IntValue) d.value())::set), d.previewColor(), d.value());
            case SLIDER -> new Opt(d.key(), y -> mkIntSlider(y, (ModConfigSpec.IntValue) d.value(), d.min(), d.max()),
                d.previewColor(), d.value());
            case HEX -> new Opt(d.key(), y -> mkHexBox(y, ((ModConfigSpec.ConfigValue<String>) d.value()).get(),
                ((ModConfigSpec.ConfigValue<String>) d.value())::set), d.previewColor(), d.value());
            case TEXT -> new Opt(d.key(), y -> {
                EditBox box = new GlassField(this::c, font, inputX, y, inputWidth, 20, Component.literal(""));
                box.setValue(((ModConfigSpec.ConfigValue<String>) d.value()).get());
                box.setMaxLength(512);
                box.setResponder(v -> ((ModConfigSpec.ConfigValue<String>) d.value()).set(v));
                return box;
            }, d.previewColor(), d.value());
            case PATTERN -> new Opt(d.key(), y -> mkPatternBox(y,
                new ArrayList<>(((ModConfigSpec.ConfigValue<List<? extends String>>) d.value()).get()),
                parts -> ((ModConfigSpec.ConfigValue<List<? extends String>>) d.value()).set(new ArrayList<>(parts))),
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
        for (List<SectionDef> cat : CAT_SECTIONS)
            for (SectionDef s : cat)
                for (OptionDef d : s.opts())
                    tracked.add(track(d.value()));
        tracked.add(track(ChatBubbleConfig.BLOCKED_PLAYERS));
    }

    @Override
    protected void init() {
        var screenWindow = minecraft.getWindow();
        viewport = UiViewport.fit(screenWindow.getWidth(), screenWindow.getHeight(),
                screenWindow.getGuiScale(), ChatBubbleConfig.UI_SCALE.get());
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

        rightPane.setOffset(Mth.clamp(rightPane.offset(), 0, calcMaxScroll()));
        treePane.setOffset(Mth.clamp(treePane.offset(), 0, calcTreeMaxScroll()));

        int y = viewTop() - rightPane.offset();
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + layout.controlOffset();
            List<AbstractWidget> widgets = opt.multiFactory() == null
                ? List.of(opt.factory().create(cy)) : opt.multiFactory().create(cy);
            widgetCounts.add(widgets.size());
            for (AbstractWidget w : widgets) {
                w.visible = cy >= viewTop() && cy + 20 <= viewBottom();
                scrollWidgets.add(addRenderableWidget(w));
            }
            y += rowHeight * opt.rows();
        }

        doneBtn = addRenderableWidget(new GlassButton(this::c, CommonComponents.GUI_DONE, btn -> doClose(), width / 2 - 100, layout.bottom() - UiTokens.LG - 20, 200, 20));
        exitBtn = addRenderableWidget(new GlassButton(this::c, Component.translatable("e33chat.config.exit"), btn -> doExit(), width / 2 - 100 - UiTokens.SM, layout.bottom() - UiTokens.LG - 20, 100, 20));
        saveBtn = addRenderableWidget(new GlassButton(this::c, Component.translatable("e33chat.config.save"), btn -> doClose(), width / 2 + UiTokens.SM, layout.bottom() - UiTokens.LG - 20, 100, 20));
    }

    // 切换 tab：看该 tab 全部分区
    private void switchCategory(int idx) {
        boolean same = idx == selectedCat && selectedSub == -1;
        selectedCat = idx;
        selectedSub = -1;
        expanded[idx] = true;
        if (!same) rebuild();
    }

    // 选中某个子分类：右侧只显示该分区的选项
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
        clearWidgets();
        init();
    }

    // 当前右侧要显示的选项列表：selectedSub<0 全部（含分区头），否则只取目标分区的选项（不含头，避免与左树重复）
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

    private List<AbstractWidget> themeButtons(int y) {
        List<AbstractWidget> buttons = new java.util.ArrayList<>();
        var presets = ChatBubbleTheme.values();
        for (var preset : presets) {
            int x = inputX + preset.ordinal() * inputWidth / presets.length;
            int end = inputX + (preset.ordinal()+1) * inputWidth / presets.length;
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

    private Button mkBoolButton(int y, ModConfigSpec.BooleanValue cfg) {
        boolean v = cfg.get();
        return new GlassButton(this::c,
            v ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF,
            btn -> {
                boolean nv = !cfg.get();
                cfg.set(nv);
                btn.setMessage(nv ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
            }
        , inputX + inputWidth - UiTokens.SWITCH_W, y, UiTokens.SWITCH_W, 20);
    }

    private IntSlider mkIntSlider(int y, ModConfigSpec.IntValue cfg, int min, int max) {
        return new IntSlider(inputX, y, inputWidth, 20, cfg, min, max);
    }

    // 整数滑条：复用原版灰滑条渲染，拖拽/键盘映射回 [min,max] 写回配置
    private class IntSlider extends AbstractSliderButton {
        private final ModConfigSpec.IntValue cfg;
        private final int min, max;
        IntSlider(int x, int y, int w, int h, ModConfigSpec.IntValue cfg, int min, int max) {
            super(x, y, w, h, Component.literal(String.valueOf(cfg.get())),
                (cfg.get() - min) / (double) (max - min));
            this.cfg = cfg;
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
            RoundRectRenderer.fill(g, x+UiTokens.SM, y+14, x+w-UiTokens.SM, y+17, 1.5f, colors.textMuted());
            RoundRectRenderer.fill(g, x+UiTokens.SM, y+14, thumb, y+17, 1.5f, ACCENT);
            int r = 3 + Math.round(level);
            RoundRectRenderer.control(g, thumb-r, y+15-r, thumb+r, y+15+r, r, ACCENT);
        }

        @Override
        protected void applyValue() {
            cfg.set((int) Math.round(min + value * (max - min)));
        }
        @Override
        protected void updateMessage() {
            setMessage(Component.literal(String.valueOf(cfg.get())));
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
                    value.set(f.getAbsolutePath());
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

    private EditBox mkHexBox(int y, String initial, java.util.function.Consumer<String> onChange) {
        EditBox box = new GlassField(this::c, font, inputX, y, inputWidth, 20, Component.literal(""));
        box.setValue(initial);
        box.setMaxLength(7);
        box.setResponder(s -> {
            if (!s.matches("#?[0-9a-fA-F]{0,6}")) return;
            if (s.length() == 6 && !s.startsWith("#")) {
                box.setValue("#" + s);
                onChange.accept("#" + s);
            } else if (s.length() == 7) {
                onChange.accept(s);
            }
        });
        return box;
    }

    private EditBox mkIntBox(int y, boolean zoom, String initial, int min, int max, int maxLen, java.util.function.Consumer<Integer> onChange) {
        EditBox box = new GlassField(this::c, font, inputX, y, inputWidth, 20, Component.literal(""));
        box.setValue(zoom ? UiViewport.multiplier(Integer.parseInt(initial)) : initial);
        box.setMaxLength(zoom ? 5 : maxLen);
        box.setResponder(s -> {
            if (!zoom && !s.matches("\\d*")) return;
            try {
                int v = zoom ? UiViewport.percent(s) : Integer.parseInt(s);
                if (v >= min && v <= max) onChange.accept(v);
            } catch (NumberFormatException ignored) {}
        });
        return box;
    }

    private EditBox mkPatternBox(int y, List<String> initial, java.util.function.Consumer<List<String>> onChange) {
        EditBox box = new GlassField(this::c, font, inputX, y, inputWidth, 20, Component.literal(""));
        box.setValue(String.join(", ", initial));
        box.setMaxLength(200);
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
        var previous = viewport.enter();
        g.pose().pushPose();
        try {
            g.pose().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY), partialTick);
        } finally {
            g.pose().popPose();
            UiViewport.restore(previous);
        }
    }

    private UiViewport viewport;

    private void renderInterface(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        tickAnims();
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var colors = c();
        int right = layout.right(), top = layout.top();
        RoundRectRenderer.floatingPanel(g, layout.left(), top, layout.width(), layout.height(), colors.popupBg(), 1f);
        RoundRectRenderer.fill(g, treeX-UiTokens.TIGHT, treeTop-UiTokens.TIGHT, dividerX, viewBottom()+UiTokens.XS, UiTokens.SURFACE_RADIUS, colors.sidebarBg());
        RoundRectRenderer.fill(g, dividerX+UiTokens.TIGHT, treeTop-UiTokens.TIGHT, right-UiTokens.SM, viewBottom()+UiTokens.XS, UiTokens.SURFACE_RADIUS, colors.panelBg());
        int changed = changeCount();
        UiLabel.draw(g, title.getString(), Style.HEADING, treeX+UiTokens.TIGHT, top+14,
            changed == 0 ? layout.width()-UiTokens.MARGIN : layout.width()-122, colors.configTitle(), false);
        if (changed > 0)
            UiLabel.draw(g, Component.translatable("e33chat.config.changed", changed).getString(), Style.META,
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
            String label = Component.translatable(opt.key()).getString();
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
            var lines = BodyText.wrap(Component.translatable(tooltipKey), font, 190);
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
        int other = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_BUBBLE_COLOR.get(), 0xFF4A4A4A);
        int own = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_BUBBLE_COLOR.get(), ACCENT);
        int otherT = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_TEXT_COLOR.get(), 0xFFFFFFFF);
        int ownT = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_TEXT_COLOR.get(), 0xFFFFFFFF);
        float rad = ChatBubbleConfig.BUBBLE_CORNER_RADIUS.get();
        Component otherMsg = Component.translatable("e33chat.config.preview.sample_other");
        Component ownMsg = Component.translatable("e33chat.config.preview.sample_own");
        int w = Math.min(130, optAreaW());
        int mx = optLabelX + optAreaW() - w;
        RoundRectRenderer.fill(g, optLabelX, top+ConfigLayout.PREVIEW_OTHER_Y, optLabelX+w, top+ConfigLayout.PREVIEW_OTHER_Y+UiTokens.FRAME, rad, other);
        UiLabel.centered(g, otherMsg.getString(), optLabelX+w/2, top+ConfigLayout.PREVIEW_OTHER_Y+UiTokens.FRAME/2, w-UiTokens.LG, otherT);
        RoundRectRenderer.fill(g, mx, top+ConfigLayout.PREVIEW_OWN_Y, mx+w, top+ConfigLayout.PREVIEW_OWN_Y+UiTokens.FRAME, rad, own);
        UiLabel.centered(g, ownMsg.getString(), mx+w/2, top+ConfigLayout.PREVIEW_OWN_Y+UiTokens.FRAME/2, w-UiTokens.LG, ownT);
        RoundRectRenderer.rect(g, optLabelX, top+PREVIEW_H-UiTokens.HAIRLINE, rTrackX()-UiTokens.SM, top+PREVIEW_H, c().divider());
    }

    private void drawPreview(GuiGraphics g, int y, String hex) {
        RoundRectRenderer.control(g, previewX, y, previewX+14, y+14, 5, c().textMuted());
        RoundRectRenderer.fill(g, previewX+UiTokens.HAIRLINE, y+UiTokens.HAIRLINE, previewX+UiTokens.FIELD_INSET-UiTokens.HAIRLINE, y+UiTokens.FIELD_INSET-UiTokens.HAIRLINE, 4,
            ChatBubbleConfig.parseHexColor(hex, 0xFF000000));
    }

    private void drawTreeRow(GuiGraphics g, String key, int y, int cat, int sub, int mx, int my) {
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
        UiLabel.draw(g, Component.translatable(key).getString(), root ? Style.LABEL : Style.META,
            tx, cy, end-tx-UiTokens.XS, selected ? colors.textPrimary() : colors.textSecondary(), false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        // 滚动条命中优先于树/色板：拖 thumb 或点轨道翻页（两区 x 不与其它点击区重叠）
        int w = com.niuqu.e33chat.render.ChatScrollbar.WIDTH;
        int rMax = calcMaxScroll();
        if (rMax > 0 && mouseX >= rTrackX() && mouseX < rTrackX() + w
                && mouseY >= viewTop() && mouseY < viewBottom()) {
            int th = com.niuqu.e33chat.render.ChatScrollbar.thumbHeight(rTrackH(), rTotalH());
            int ty = com.niuqu.e33chat.render.ChatScrollbar.thumbY(viewTop(), rTrackH(), th, rightPane.offset(), rMax);
            if (mouseY < ty) startR(rightPane.offset() - rTrackH(), 120);
            else if (mouseY > ty + th) startR(rightPane.offset() + rTrackH(), 120);
            else rightPane.dragStart((int) mouseY, rightPane.offset());
            return true;
        }
        int tMax = calcTreeMaxScroll();
        if (tMax > 0 && mouseX >= tTrackX() && mouseX < tTrackX() + w
                && mouseY >= treeTop && mouseY < viewBottom()) {
            int th = com.niuqu.e33chat.render.ChatScrollbar.thumbHeight(tTrackH(), tTotalH());
            int ty = com.niuqu.e33chat.render.ChatScrollbar.thumbY(treeTop, tTrackH(), th, treePane.offset(), tMax);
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
                        expanded[i] = !expanded[i];   // 箭头区：折叠/展开
                    } else {
                        switchCategory(i);            // 标签区：看该 tab 全部
                    }
                    return true;
                }
                ly += CAT_ROW_H;
                if (expanded[i]) {
                    int sub = 0;
                    for (Opt o : cats.get(i).opts()) {
                        if (!o.isHeader()) continue;
                        if (mouseY >= ly && mouseY < ly + SUB_ROW_H && mouseX >= treeX + ConfigLayout.TREE_INDENT && mouseX < treeX + treeWidth) {
                            selectSub(i, sub);        // 子分类：右侧只显示该分区
                            return true;
                        }
                        sub++;
                        ly += SUB_ROW_H;
                    }
                }
            }

            // 颜色行的预设色板点击：填入 hex 并同步该行输入框
            int px = paletteX();
            if (mouseY >= viewTop() && mouseX >= px && mouseX < px + PALETTE_W && (mouseX-px) % UiTokens.SECTION < UiTokens.LG) {
                int y = viewTop() - rightPane.offset();
                int wi = 0, row = 0;
                for (Opt opt : visibleOpts()) {
                    if (opt.isHeader()) { y += HEADER_H; continue; }
                    if (opt.previewColor() != null && mouseY >= y + layout.paletteOffset() && mouseY < y + layout.paletteOffset() + UiTokens.LG) {
                        int idx = Mth.clamp((int) (mouseX - px) / UiTokens.SECTION, 0, PALETTE.length - 1);
                        String hex = PALETTE[idx];
                        feedback.press(opt.key() + ":palette:" + idx, net.minecraft.Util.getMillis());
                        if (opt.value() != null && opt.value().get() instanceof String)
                            setHexValue(opt.value(), hex);
                        if (wi < scrollWidgets.size() && scrollWidgets.get(wi) instanceof EditBox eb)
                            eb.setValue(hex);
                        return true;
                    }
                    wi += widgetCounts.get(row++);
                    y += rowHeight * opt.rows();
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    // 色板点击写入 hex 配置（注册表行的 ConfigValue 均为字符串类型）
    @SuppressWarnings("unchecked")
    private static void setHexValue(ModConfigSpec.ConfigValue<?> v, String hex) {
        ((ModConfigSpec.ConfigValue<String>) v).set(hex);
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

    private int optAreaW() { return previewX - optLabelX - UiTokens.SM; }

    // 预设色板的左缘：与选项标签左对齐
    private int paletteX() { return optLabelX; }

    // 选项滚动区的顶：预览带显示时让出顶部 + 间距，否则从标题下方开始
    private int viewTop() { return showPreview() ? treeTop + PREVIEW_H + PREVIEW_GAP : treeTop; }

    // 选项滚动区的下边界：按钮栏上方留 7px
    private int viewBottom() { return layout.bottom() - 35; }

    private int calcMaxScroll() {
        int total = 0;
        for (Opt opt : visibleOpts())
            total += opt.isHeader() ? HEADER_H : rowHeight * opt.rows();
        return Math.max(0, viewTop() + total - viewBottom());
    }

    // 左侧标签树的总滚动量
    private int calcTreeMaxScroll() {
        int total = 0;
        for (int i = 0; i < cats.size(); i++) {
            total += CAT_ROW_H;
            if (expanded[i]) for (Opt o : cats.get(i).opts()) if (o.isHeader()) total += SUB_ROW_H;
        }
        return Math.max(0, treeTop + total - viewBottom());
    }

    // 按当前 rightPane.offset() 重排右侧控件的 y 与可见性
    private void relayoutWidgets() {
        int y = viewTop() - rightPane.offset();
        int wi = 0, row = 0;
        for (Opt opt : visibleOpts()) {
            if (opt.isHeader()) { y += HEADER_H; continue; }
            int cy = y + layout.controlOffset();
            int count = widgetCounts.get(row++);
            for (int k = 0; k < count; k++) {
                AbstractWidget w = scrollWidgets.get(wi++);
                w.setY(cy);
                w.visible = cy >= viewTop() && cy + 20 <= viewBottom();
            }
            y += rowHeight * opt.rows();
        }
    }

    // ---- 滚动条 + 平滑滚动：复用 ChatScrollbar 几何 + Animation 缓出，常驻显示 ----

    private int rTrackX() { return layout.right() - UiTokens.MD - com.niuqu.e33chat.render.ChatScrollbar.WIDTH; }
    private int rTrackH() { return viewBottom() - viewTop(); }
    private int rTotalH() { return calcMaxScroll() + rTrackH(); }
    private int tTrackX() { return dividerX - com.niuqu.e33chat.render.ChatScrollbar.WIDTH - UiTokens.XS; }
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
        rightPane.tick(calcMaxScroll());
        treePane.tick(calcTreeMaxScroll());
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
        int w = com.niuqu.e33chat.render.ChatScrollbar.WIDTH;
        boolean hot = dragging || com.niuqu.e33chat.render.ChatScrollbar.isHoveringThumb(mx, my, trackX, ty, th);
        RoundRectRenderer.fill(g, trackX+UiTokens.HAIRLINE, top, trackX+w-UiTokens.HAIRLINE, bot, UiTokens.DOT_RADIUS, c().divider());
        RoundRectRenderer.fill(g, trackX, ty, trackX+w, ty+th, UiTokens.SCROLL_RADIUS, hot ? c().scrollbarHover() : c().scrollbar());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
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

    // 保存：保留改动直接关闭（显式写盘——ModConfigSpec.set() 只改内存，不落盘）
    private void doClose() {
        ChatBubbleMod.saveClientConfig();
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
