package com.niuqu.e33chat.config;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiViewport;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.render.BodyText;

import com.niuqu.e33chat.render.*;
import com.niuqu.e33chat.store.ChatMessageStore;

import com.niuqu.e33chat.chat.TemplateMatcher;
import com.niuqu.e33chat.network.ServerConfigSavePayload;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * Server-config GUI (opened by /e33chat gui, filled from a ServerConfigScreenPayload
 * snapshot). Follows ChatBubbleConfigScreen's structure: category tree on the left,
 * option rows on the right (label + widget), smooth animated scrolling with
 * persistent scrollbars, same bg/title/colors. Edits live in local lists; Save
 * sends everything back over ServerConfigSavePayload — the server re-validates,
 * persists and rebroadcasts. Esc / Cancel discards.
 */
public class ServerConfigScreen extends EcScreen {
    private final Screen lastScreen;
    /** True while this screen has pushed its HUD-hide request (see init/removed). */
    private boolean hudHidden;

    // 几何常量：与客户端配置界面完全一致
    private static final int ROW_H = 26;
    private ConfigLayout layout;
    private final UiFeedback.Track categoryPosition = new UiFeedback.Track();
    private int inputWidth() { return Math.max(60, Math.min(170, rightAreaW()-72)); }
    // 模板行编辑框与普通输入框统一 170px。右侧 ✕ 20px 收在控件组内，
    // 整组右对齐 previewX-8，与其他行控件右缘对齐
    private int templateWidth() { return Math.max(48, Math.min(170, rightAreaW()-96)); }
    // 操作按钮/开关按钮宽度：对齐客户端配置界面的 inputWidth()=90（除 + / ✕ 小按钮）
    private int buttonWidth() { return Math.min(90, (rightAreaW()-UiTokens.SM)/2); }
    private static final int SCROLLBAR_W = 6;

    // 常见格式预设：基础格式 + 真实插件默认格式（2.2.7 起）。{sep} 匹配
    // >> / 冒号 / » / > 或纯空格，一条模板覆盖多种分隔符风格。
    private static final String[] CHAT_PRESETS = {
        "{display_name}{sep}{content}",
        "<{display_name}> {content}",                       // EssentialsX 默认
        "[{display_name}]: {content}",
        "{prefix}{display_name}{sep}{content}",
        "&7[{group}]&r {display_name}&7:&r {content}",      // EssentialsX 带前后缀示例
        "[Guest] {display_name} > {content}",               // DeluxeChat
        "{display_name} >> {content}",
        "-{display_name}- {content}",
        "【{display_name}】{content}",
        "[{prefix}] <{external}> {content}",                // EasyBot 默认群消息格式
        "<{external}> {content}",                           // EasyBot 去掉群名前缀
    };
    private static final String[] WHISPER_PRESETS = {
        "{sender}悄悄地对你说{sep}{content}",
        "{sender} whispered to you{sep}{content}",
        "[/msg from {sender}] {content}",                   // CMI 接收视角
        "{sender} -> {target}{sep}{content}",               // DeluxeChat
        "[私聊] {sender}{sep}{content}",
        "{sender}私聊 {target}{sep}{content}",
    };

    private static final String[] CAT_KEYS = {
        "e33chat.server.cat.general",
        "e33chat.server.cat.chat",
        "e33chat.server.cat.whisper",
        "e33chat.server.cat.debug",
        "e33chat.server.cat.tutorial",
    };

    // 打开时的快照（用于变更检测）+ 可编辑的本地副本（发送前不生效）
    private final boolean initUseTpa, initHistory, initDebug, initMedia, initAutoClean, initEasyBot, initGroups;
    private boolean useTpaV, historyV, debugV, mediaV, autoCleanV, easyBotV, groupsV;
    private final List<String> initChat, initWhisper;
    private final List<String> chatV = new ArrayList<>();
    private final List<String> whisperV = new ArrayList<>();
    private boolean genVisible;
    private String genText = "";
    private String error;
    // 从消息生成失败的红字提示：渲染在生成输入框所在行下方（与模板行警告同风格）
    private String genError;
    private Row genInputRow;
    private String previewChatResult = "", previewWhisperResult = "";
    // 模板行输入时实时校验的错误（box → 错误文本）；rebuild 时清空
    private final java.util.Map<TextFieldWidget, String> boxErrors = new java.util.LinkedHashMap<>();
    // 从消息生成成功后，把示例消息代入预览框（重建后填入一次）
    private String pendingPreviewText;

    private int selectedCat;
    private final com.niuqu.e33chat.render.SmoothScrollPane rightPane = new com.niuqu.e33chat.render.SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    private final com.niuqu.e33chat.render.SmoothScrollPane treePane = new com.niuqu.e33chat.render.SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);

    // 右区行：label 左对齐 optLabelX；widgets 右对齐 inputX（模板行的 ✕ 例外：紧跟 label 后）
    // extraText 渲染在行内下半部（预览结果）；tooltipKey 非空时悬停显示 key+".desc"
    // title=true 时 label 按分区标题样式画（灰字 + 右侧延伸分割线）
    private record Row(Text label, List<Element> widgets,
                       String extraText, int height, String tooltipKey, boolean title) {}
    private final List<Row> rows = new ArrayList<>();
    private ButtonWidget doneBtn, exitBtn, saveBtn;

    public ServerConfigScreen(Screen lastScreen, boolean useTpa, boolean history, boolean debug,
                              boolean mediaEnabled, boolean mediaAutoClean, boolean easyBotCompat,
                              boolean groupsEnabled,
                              List<String> chat, List<String> whisper) {
        super(Text.translatable("e33chat.server.title"));
        this.lastScreen = lastScreen;
        initUseTpa = useTpa;
        initHistory = history;
        initDebug = debug;
        initMedia = mediaEnabled;
        initAutoClean = mediaAutoClean;
        initEasyBot = easyBotCompat;
        initGroups = groupsEnabled;
        initChat = new ArrayList<>(chat);
        initWhisper = new ArrayList<>(whisper);
        useTpaV = useTpa;
        historyV = history;
        debugV = debug;
        mediaV = mediaEnabled;
        autoCleanV = mediaAutoClean;
        easyBotV = easyBotCompat;
        groupsV = groupsEnabled;
        chatV.addAll(chat);
        whisperV.addAll(whisper);
    }

    private ChatBubbleTheme.Colors c() { return UiTextureManager.currentTheme().colors(); }

    // ===== 几何：公式与客户端一致，控件宽度固定 =====
    private int dividerX() { return layout.navRight() + ConfigLayout.FRAME_GAP / 2; }
    private int optLabelX() { return layout.contentLeft() + ConfigLayout.PAD + UiTokens.SM; }
    private int previewX() { return layout.panelRight() - ConfigLayout.PAD; }
    private int inputX() { return previewX() - UiTokens.LG - inputWidth(); }
    private int optAreaW() { return previewX() - optLabelX() - UiTokens.SM; }
    // 右区文本（预览结果/错误提示）的最大像素宽度：从标签左缘到控件右缘线
    private int rightAreaW() { return previewX() - UiTokens.LG - optLabelX(); }
    // 按钮右对齐到控件右缘线 previewX-8（与输入框右缘对齐）；两个按钮时左侧按钮再让 4px
    private int btnRight() { return previewX() - UiTokens.LG - buttonWidth(); }
    private int btnLeft() { return btnRight() - UiTokens.SM - buttonWidth(); }
    private int viewTop() { return layout.treeTop(); }
    private int viewBottom() { return layout.viewBottom(); }

    private String rowHint(Row row) {
        if (row == genInputRow) return genError;
        if ("e33chat.server.preview".equals(row.tooltipKey()))
            return selectedCat == 1 ? previewChatResult : previewWhisperResult;
        for (var widget : row.widgets()) {
            String error = boxErrors.get(widget);
            if (error != null) return error;
        }
        return row.extraText();
    }

    private int rowHeight(Row row) {
        String hint = rowHint(row);
        return row.height() + (hint == null || hint.isEmpty() ? 0 : UiTokens.FRAME);
    }

    private int totalRowsH() {
        int total = 0;
        for (Row r : rows) total += rowHeight(r);
        return total;
    }

    private int calcMaxScroll() {
        return Math.max(0, viewTop() + totalRowsH() - viewBottom());
    }

    private int calcTreeMaxScroll() {
        return Math.max(0, layout.treeTop() + layout.categoryHeight() * CAT_KEYS.length - viewBottom());
    }

    // ===== 行构建：widgets 必须注册为 renderable，否则不渲染也不响应点击 =====
    private <T extends net.minecraft.client.gui.widget.ClickableWidget> T reg(T w) {
        return addDrawableChild(w);
    }

    private Row row(Text label, List<Element> widgets, String extraText, String tooltipKey) {
        for (Element w : widgets) {
            if (w instanceof net.minecraft.client.gui.widget.ClickableWidget cw) addDrawableChild(cw);
        }
        return new Row(label, widgets, extraText, ROW_H, tooltipKey, false);
    }

    private Row textRow(Text label, int height) {
        return new Row(label, List.of(), null, height, null, false);
    }

    private Row titleRow(Text label) {
        return new Row(label, List.of(), null, ROW_H, null, true);
    }

    private void buildRows() {
        rows.clear();
        switch (selectedCat) {
            case 0 -> {
                rows.add(row(Text.translatable("e33chat.server.use_tpa"),
                    List.of(mkToggle(() -> useTpaV, nv -> useTpaV = nv)), null, "e33chat.server.use_tpa"));
                rows.add(row(Text.translatable("e33chat.server.history"),
                    List.of(mkToggle(() -> historyV, nv -> historyV = nv)), null, "e33chat.server.history"));
                rows.add(row(Text.translatable("e33chat.server.media_enabled"),
                    List.of(mkToggle(() -> mediaV, nv -> mediaV = nv)), null, "e33chat.server.media_enabled"));
                rows.add(row(Text.translatable("e33chat.server.media_auto_clean"),
                    List.of(mkToggle(() -> autoCleanV, nv -> autoCleanV = nv)), null, "e33chat.server.media_auto_clean"));
                rows.add(row(Text.translatable("e33chat.server.easybot_compat"),
                    List.of(mkToggle(() -> easyBotV, nv -> easyBotV = nv)), null, "e33chat.server.easybot_compat"));
                rows.add(row(Text.translatable("e33chat.server.groups_enabled"),
                    List.of(mkToggle(() -> groupsV, nv -> groupsV = nv)), null, "e33chat.server.groups_enabled"));
            }
            case 1 -> buildTemplateRows(chatV, true);
            case 2 -> buildTemplateRows(whisperV, false);
            case 3 -> rows.add(row(Text.translatable("e33chat.server.template_debug"),
                List.of(mkToggle(() -> debugV, nv -> debugV = nv)), null, "e33chat.server.template_debug"));
            case 4 -> buildTutorialRows();
        }
    }

    private void buildTemplateRows(List<String> list, boolean chat) {
        // 模板行：标签(左) + [编辑框][✕](右对齐到控件右缘线 previewX-8，与其他行控件右缘对齐)
        for (int i = 0; i < list.size(); i++) {
            int idx = i;
            Text label = Text.translatable("e33chat.server.template_n", i + 1);
            TextFieldWidget box = mkBox(previewX() - UiTokens.LG - templateWidth() - UiTokens.MARGIN, templateWidth());
            box.setText(list.get(idx));
            box.setChangedListener(s -> {
                if (idx < list.size()) list.set(idx, s);
                // 实时校验：编译失败即时红字提示
                var r = TemplateMatcher.compile(s);
                if (r.template() == null) boxErrors.put(box, r.error());
                else boxErrors.remove(box);
            });
            ButtonWidget rm = new GlassButton(this::c, Text.literal("✕"), b -> { list.remove(idx); rebuild(); }, previewX() - UiTokens.LG - 20, 0, 20, 20);
            rows.add(new Row(label, List.of(reg(rm), reg(box)), null, ROW_H,
                "e33chat.server.template_n", false));
        }
        // 操作行：添加 / 从消息生成 各 90px，从右往右对齐到控件右缘线
        ButtonWidget add = new GlassButton(this::c, Text.translatable("e33chat.server.add"), b -> { list.add(""); rebuild(); }, btnLeft(), 0, buttonWidth(), 20);
        if (chat) {
            ButtonWidget genOpen = new GlassButton(this::c, Text.translatable("e33chat.server.gen_open"),
                b -> { genVisible = true; rebuild(); }, btnRight(), 0, buttonWidth(), 20);
            rows.add(row(Text.translatable("e33chat.server.actions"), List.of(add, genOpen), null, "e33chat.server.actions"));
            if (genVisible) {
                TextFieldWidget genBox = mkBox(inputX(), inputWidth());
                genBox.setText(genText);
                genBox.setChangedListener(s -> { genText = s; genError = null; });
                rows.add(genInputRow = row(Text.translatable("e33chat.server.gen"), List.of(genBox), null, "e33chat.server.gen"));
                ButtonWidget genOk = new GlassButton(this::c, Text.translatable("e33chat.server.gen_confirm"),
                    b -> generateFromMessage(), btnLeft(), 0, buttonWidth(), 20);
                ButtonWidget genCancel = new GlassButton(this::c, Text.translatable("e33chat.server.gen_cancel"),
                    b -> { genVisible = false; genError = null; rebuild(); }, btnRight(), 0, buttonWidth(), 20);
                rows.add(row(Text.translatable("e33chat.server.gen"), List.of(genOk, genCancel), null, null));
            }
        } else {
            rows.add(row(Text.translatable("e33chat.server.actions"), List.of(add), null, "e33chat.server.actions"));
        }
        // 常见格式预设：标题行 + 逐行[模板字符串(标签,按按钮左缘截断)][+正方形按钮右对齐]
        String[] presets = chat ? CHAT_PRESETS : WHISPER_PRESETS;
        rows.add(titleRow(Text.translatable("e33chat.server.preset_section")));
        for (String p : presets) {
            ButtonWidget pb = new GlassButton(this::c, Text.literal("+"),
                b -> { if (!list.contains(p)) { list.add(p); rebuild(); } }, inputX() + inputWidth() - 20, 0, 20, 20);
            Text label = Text.literal(p);
            rows.add(new Row(label, List.of(reg(pb)), null, ROW_H, null, false));
        }
        // 预览：输入即出结果，结果渲染在行内下半部
        TextFieldWidget preview = mkBox(inputX(), inputWidth());
        preview.setChangedListener(s -> {
            if (chat) previewChatResult = runPreview(s, chatV, false);
            else previewWhisperResult = runPreview(s, whisperV, true);
        });
        if (pendingPreviewText != null) {
            preview.setText(pendingPreviewText);
            pendingPreviewText = null;
        }
        rows.add(row(Text.translatable("e33chat.server.preview"), List.of(preview),
            chat ? previewChatResult : previewWhisperResult, "e33chat.server.preview"));
    }

    // 教程：分节速查。每节 = 标题行 + 段落行（像素换行）+ 间距；原理节放最后（进阶）
    private void buildTutorialRows() {
        for (String key : List.of("quick", "concept", "fields", "faq", "why")) {
            rows.add(titleRow(Text.translatable("e33chat.tutorial." + key + ".title")));
            for (String para : Text.translatable("e33chat.tutorial." + key).getString().split("\n")) {
                if (para.isBlank()) {
                    rows.add(textRow(Text.literal(""), 6));
                    continue;
                }
                for (String line : wrapText(para)) {
                    rows.add(textRow(Text.literal(line), 14));
                }
            }
            rows.add(textRow(Text.literal(""), 10));
        }
    }

    // 按像素宽度逐字符换行（中英文通吃；中文无空格，不能按空格分词）
    private List<String> wrapText(String raw) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int maxW = rightAreaW() - UiTokens.XS;
        int lastSpace = -1;
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch == ' ') lastSpace = cur.length();
            cur.append(ch);
            if (UiLabel.labelWidth(cur.toString(), DesktopLabels.Style.LABEL) > maxW) {
                int cut = lastSpace > cur.length()/2 ? lastSpace : cur.length() - 1;
                if (cut <= 0) cut = cur.length() - 1;
                String line = cur.substring(0, cut).trim();
                if (!line.isEmpty()) out.add(line);
                cur.delete(0, cut);
                lastSpace = -1;
            }
        }
        if (cur.length() > 0) {
            String line = cur.toString().trim();
            if (!line.isEmpty()) out.add(line);
        }
        return out;
    }

    private void generateFromMessage() {
        String inferred = TemplateMatcher.inferFromMessage(genText, knownNames()).orElse(null);
        if (inferred == null) {
            // 复制功能只复制纯正文（不含玩家名），先提示要贴含名字的完整行
            genError = Text.translatable("e33chat.server.gen_failed").getString()
                + "  " + Text.translatable("e33chat.server.gen_howto").getString();
            return;
        }
        chatV.add(inferred);
        genVisible = false;
        genError = null;
        // 向导反馈：用源消息自动跑一次预览，重建后预览框填入该消息并显示解析结果
        pendingPreviewText = genText;
        genText = "";
        rebuild();
    }

    private List<String> knownNames() {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        var player = MinecraftClient.getInstance().player;
        if (player != null && player.networkHandler != null) {
            for (var info : player.networkHandler.getPlayerList()) {
                names.add(info.getProfile().name());
            }
        }
        names.addAll(ChatMessageStore.knownNameVariants());
        return new ArrayList<>(names);
    }

    private String runPreview(String text, List<String> raws, boolean whisper) {
        if (text == null || text.isBlank()) return "";
        List<TemplateMatcher.CompiledTemplate> tpls = new ArrayList<>();
        for (String raw : raws) {
            var r = TemplateMatcher.compile(raw);
            if (r.template() != null) tpls.add(r.template());
        }
        var m = TemplateMatcher.match(text, whisper ? List.of() : tpls, whisper ? tpls : List.of(),
            ChatMessageStore::isKnownPlayerName);
        if (m.isEmpty()) return Text.translatable("e33chat.server.preview_miss").getString();
        var t = m.orElseThrow();
        String name = whisper && t.sender() != null ? t.sender() : t.displayName();
        return Text.translatable("e33chat.server.preview_hit", name, t.content()).getString();
    }

    private ButtonWidget mkToggle(java.util.function.BooleanSupplier current,
                                  java.util.function.Consumer<Boolean> apply) {
        return new GlassButton(this::c, current.getAsBoolean() ? ScreenTexts.ON : ScreenTexts.OFF,
            b -> {
                boolean nv = !current.getAsBoolean();
                apply.accept(nv);
                b.setMessage(nv ? ScreenTexts.ON : ScreenTexts.OFF);
            }, btnRight() + buttonWidth() - UiTokens.SWITCH_W, 0, UiTokens.SWITCH_W, 20);
    }

    // 创建输入框（统一 maxLength 200）
    private TextFieldWidget mkBox(int x, int w) {
        TextFieldWidget box = new GlassField(textRenderer, x, 0, w, 20, Text.literal(""));
        box.setMaxLength(200);
        return box;
    }

    // ===== 保存 / 变更检测 =====

    private boolean changed() {
        return useTpaV != initUseTpa || historyV != initHistory || debugV != initDebug
            || mediaV != initMedia || autoCleanV != initAutoClean || easyBotV != initEasyBot
            || groupsV != initGroups
            || !Objects.equals(chatV, initChat) || !Objects.equals(whisperV, initWhisper);
    }

    private void save() {
        String err = validate("chat", chatV);
        if (err == null) err = validate("whisper", whisperV);
        if (err != null) {
            error = err;
            return;
        }
        ClientPlayNetworking.send(new ServerConfigSavePayload(
            useTpaV, historyV, debugV, mediaV, autoCleanV, easyBotV, groupsV,
            new ArrayList<>(chatV), new ArrayList<>(whisperV)));
        doClose();
    }

    private static String validate(String kind, List<String> templates) {
        for (int i = 0; i < templates.size(); i++) {
            TemplateMatcher.CompileResult result = TemplateMatcher.compile(templates.get(i));
            if (result.template() == null) {
                return Text.translatable("e33chat.server.invalid",
                    Text.translatable("e33chat.server." + kind), i + 1, result.error()).getString();
            }
        }
        return null;
    }

    private void doClose() {
        if (client != null) client.setScreen(lastScreen);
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
        if (changed()) {
            client.setScreen(new GlassConfirmScreen(confirmed -> {
                if (confirmed) doClose();
                else client.setScreen(this);
            },
                Text.translatable("e33chat.config.discard.title"),
                Text.translatable("e33chat.config.discard.message", changeCount())));
        } else {
            doClose();
        }
    }

    private int changeCount() {
        int n = 0;
        if (useTpaV != initUseTpa) n++;
        if (historyV != initHistory) n++;
        if (debugV != initDebug) n++;
        if (mediaV != initMedia) n++;
        if (autoCleanV != initAutoClean) n++;
        if (easyBotV != initEasyBot) n++;
        if (groupsV != initGroups) n++;
        if (!Objects.equals(chatV, initChat)) n++;
        if (!Objects.equals(whisperV, initWhisper)) n++;
        return n;
    }

    private GlassButton heldAction;

    private void releaseAction() {
        if (heldAction != null) heldAction.held = false;
        heldAction = null;
    }

    @Override
    protected void layoutScreen() {
        layout = ConfigLayout.centered(width, height);
        releaseAction();
        // Hide the HUD via HudVisibility (InGameHudMixin cancels the HUD render);
        // options.hudHidden is the F1 flag and would also hide the hand.
        if (!hudHidden) {
            com.niuqu.e33chat.render.HudVisibility.push();
            hudHidden = true;
        }
        buildRows();
        rightPane.setOffset(MathHelper.clamp(rightPane.offset(), 0, calcMaxScroll()));
        treePane.setOffset(MathHelper.clamp(treePane.offset(), 0, calcTreeMaxScroll()));

        doneBtn = addDrawableChild(new GlassButton(this::c, ScreenTexts.DONE, b -> doClose(), width / 2 - layout.footerHalf(), layout.footerY(), 2 * layout.footerHalf(), 20));
        exitBtn = addDrawableChild(new GlassButton(this::c, Text.translatable("e33chat.config.exit"), b -> close(), width / 2 - layout.footerHalf() - UiTokens.SM, layout.footerY(), layout.footerHalf(), 20));
        saveBtn = addDrawableChild(new GlassButton(this::c, Text.translatable("e33chat.server.save"), b -> save(), width / 2 + UiTokens.SM, layout.footerY(), layout.footerHalf(), 20));

        relayoutWidgets();
    }

    private void rebuild() {
        releaseAction();
        rightPane.setOffset(0);
        setFocused(null);
        clearChildren();
        boxErrors.clear();
        init();
    }

    private void switchCategory(int idx) {
        if (idx == selectedCat) return;
        selectedCat = idx;
        rebuild();
    }

    // 按当前 rightPane.offset() 重排右侧控件 y 与可见性（控件顶对齐行 y，同客户端）
    private void relayoutWidgets() {
        int y = viewTop() - rightPane.offset();
        for (Row row : rows) {
            for (Element w : row.widgets()) {
                if (w instanceof net.minecraft.client.gui.widget.ClickableWidget cw) {
                    cw.setY(y);
                    cw.visible = y >= viewTop() && y + 20 <= viewBottom();
                }
            }
            y += rowHeight(row);
        }
    }

    // ===== 滚动条 + 平滑滚动（照抄客户端配置界面机制，几何内联） =====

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

    private int rTrackX() { return layout.panelRight() - SCROLLBAR_W; }
    private int rTrackH() { return viewBottom() - viewTop(); }
    private int rTotalH() { return calcMaxScroll() + rTrackH(); }
    private int tTrackX() { return dividerX() - SCROLLBAR_W - UiTokens.XS; }
    private int tTrackH() { return viewBottom() - layout.treeTop(); }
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
        boolean hot = sbHovering((int)mx, (int)my, trackX, ty, th);
        float level = feedback.level(trackX, UiFeedback.Family.TOOL, hot, dragging);
        RoundRectRenderer.inset(g, trackX, top, trackX+w, bot, w/2f, c().divider());
        RoundRectRenderer.inset(g, trackX, ty, trackX+w, ty+th, w/2f, UiFeedback.tint(c().textMuted(), c().textPrimary(), level));
    }

    private void drawTriangle(DrawContext g, int x, int y, boolean down, int color) {
        com.niuqu.e33chat.ChatBubbleScreen.drawTextureIconAlpha(g, net.minecraft.util.Identifier.of("e33chat", "textures/gui/dark/" + (down ? "down" : "right") + ".png"), x-UiTokens.XS, y-UiTokens.XS, 10, 1f);
    }

    // ===== 交互 =====

    @Override
    public boolean logicalClicked(double mouseX, double mouseY, int button) {
        int rMax = calcMaxScroll();
        if (rMax > 0 && mouseX >= rTrackX() && mouseX < rTrackX() + SCROLLBAR_W
                && mouseY >= viewTop() && mouseY < viewBottom()) {
            int th = sbThumbH(rTrackH(), rTotalH());
            int ty = sbThumbY(viewTop(), rTrackH(), th, rightPane.offset(), rMax);
            if (mouseY < ty) startR(rightPane.offset() - rTrackH(), 120);
            else if (mouseY > ty + th) startR(rightPane.offset() + rTrackH(), 120);
            else rightPane.dragStart((int) mouseY);
            return true;
        }
        int tMax = calcTreeMaxScroll();
        if (tMax > 0 && mouseX >= tTrackX() && mouseX < tTrackX() + SCROLLBAR_W
                && mouseY >= layout.treeTop() && mouseY < viewBottom()) {
            int th = sbThumbH(tTrackH(), tTotalH());
            int ty = sbThumbY(layout.treeTop(), tTrackH(), th, treePane.offset(), tMax);
            if (mouseY < ty) startT(treePane.offset() - tTrackH(), 120);
            else if (mouseY > ty + th) startT(treePane.offset() + tTrackH(), 120);
            else treePane.dragStart((int) mouseY);
            return true;
        }
        if (button == 0) {
            if (mouseX >= optLabelX()-UiTokens.SM && mouseX < previewX() && mouseY >= viewTop() && mouseY < viewBottom()) {
                int y = viewTop() - rightPane.offset();
                for (Row row : rows) {
                    if (mouseY >= y && mouseY < y+20 && row.widgets().size() == 1
                            && row.widgets().get(0) instanceof GlassButton toggle && toggle.isSwitch() && toggle.active && toggle.visible) {
                        setFocused(toggle);
                        toggle.onPress(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button));
                        return true;
                    }
                    // Rebuilding a template row on mouse-down would discard its pressed state.
                    for (var widget : row.widgets()) {
                        if (widget instanceof GlassButton action && !action.isSwitch() && action.active
                                && action.isMouseOver(mouseX, mouseY)) {
                            releaseAction();
                            heldAction = action;
                            action.held = true;
                            setFocused(action);
                            return true;
                        }
                    }
                    y += rowHeight(row);
                }
            }
            int ly = layout.treeTop() - treePane.offset();
            for (int i = 0; i < CAT_KEYS.length; i++) {
                if (mouseY >= layout.treeTop() && mouseY < viewBottom() && mouseY >= ly && mouseY < ly + layout.categoryHeight() && mouseX >= layout.treeLeft() && mouseX < layout.treeLeft() + layout.treeWidth()) {
                    feedback.press(CAT_KEYS[i], net.minecraft.util.Util.getMeasuringTimeMs());
                    switchCategory(i);
                    return true;
                }
                ly += layout.categoryHeight();
            }
        }
        return super.logicalClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean logicalScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (mouseX < dividerX()) {
            if (calcTreeMaxScroll() <= 0) return false;
            treePane.wheel(verticalAmount, layout.categoryHeight(), calcTreeMaxScroll(), 120);
            return true;
        }
        if (calcMaxScroll() <= 0) return false;
        rightPane.wheel(verticalAmount, ROW_H, calcMaxScroll(), 120);
        return true;
    }

    @Override
    public boolean logicalDragged(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
        if (rightPane.dragging()) {
            rightPane.dragTo((int) mouseY, rTrackH(), rTotalH(), calcMaxScroll());
            return true;
        }
        if (treePane.dragging()) {
            treePane.dragTo((int) mouseY, tTrackH(), tTotalH(), calcTreeMaxScroll());
            return true;
        }
        return super.logicalDragged(mouseX, mouseY, button, deltaX, deltaY);
    }

    @Override
    public boolean logicalReleased(double mouseX, double mouseY, int button) {
        rightPane.dragEnd();
        treePane.dragEnd();
        if (button == 0 && heldAction != null) {
            var target = heldAction;
            releaseAction();
            if (mouseY >= viewTop() && mouseY < viewBottom()) target.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button), false);
            return true;
        }
        return super.logicalReleased(mouseX, mouseY, button);
    }

    // ===== 渲染 =====

    @Override
    public void renderContent(DrawContext g, int mouseX, int mouseY, float partialTick) {
        tickAnims();
        int radius = com.niuqu.e33chat.ChatBubbleClientSetup.config().uiRadius();
        RoundRectRenderer.configPanel(g, layout.left(), layout.top(), layout.width(), layout.height(), c().configBg(), ConfigLayout.FRAME_RADIUS);
        float paneRadius = layout.paneRadius(radius);
        RoundRectRenderer.fill(g, layout.panelLeft(), layout.panelTop(), layout.navRight(), layout.panelBottom(), paneRadius, GlassMode.current().surface(c().sidebarBg()));
        RoundRectRenderer.fill(g, layout.contentLeft(), layout.panelTop(), layout.panelRight(), layout.panelBottom(), paneRadius, GlassMode.current().content(c().panelBg()));
        UiLabel.draw(g, title.getString(), DesktopLabels.Style.HEADING, layout.treeLeft()+UiTokens.TIGHT, layout.titleY(), layout.width()-UiTokens.MARGIN, c().configTitle(), false);
        String tooltipKey = null;

        // 左侧分类树（照抄客户端：选中高亮 + 左侧竖条，裁剪到视口）
        RoundRectRenderer.clip(g, layout.treeLeft(), layout.treeTop(), dividerX(), viewBottom());
        int ly = layout.treeTop() - treePane.offset();
        int selectedY = ly + Math.round(feedback.selectionPosition(categoryPosition, selectedCat) * layout.categoryHeight());
        RoundRectRenderer.fill(g, layout.treeLeft(), selectedY, layout.treeLeft()+layout.treeWidth(), selectedY+layout.categoryHeight(), layout.rowRadius(radius), c().navigation(true, 0, 1f));
        RoundRectRenderer.currentRow(g, layout.treeLeft(), selectedY, layout.categoryHeight(), c().focusRing());
        for (int i = 0; i < CAT_KEYS.length; i++) {
            boolean sel = i == selectedCat;
            boolean hover = mouseX >= layout.treeLeft() && mouseX < layout.treeLeft() + layout.treeWidth() && mouseY >= ly && mouseY < ly + layout.categoryHeight();
            float level = feedback.level(CAT_KEYS[i], UiFeedback.Family.ROW, hover, false);
            if (!sel && level > 0) RoundRectRenderer.fill(g, layout.treeLeft(), ly, layout.treeLeft()+layout.treeWidth(), ly+layout.categoryHeight(),
                    layout.rowRadius(radius), c().navigation(false, level, 1f));
            UiLabel.draw(g, Text.translatable(CAT_KEYS[i]).getString(), DesktopLabels.Style.LABEL,
                    layout.treeLeft()+UiTokens.MD, ly+layout.categoryHeight()/2, layout.treeWidth()-UiTokens.XL, c().textPrimary(), false);
            ly += layout.categoryHeight();
        }
        g.disableScissor();
        drawBar(g, tTrackX(), layout.treeTop(), viewBottom(), tTotalH(), treePane.offset(), calcTreeMaxScroll(),
            mouseX, mouseY, treePane.dragging());

        RoundRectRenderer.clip(g, optLabelX() - UiTokens.SM, viewTop(), rTrackX(), viewBottom());
        int y = viewTop() - rightPane.offset();
        for (Row row : rows) {
            if (row.title()) {
                // 分区标题：灰字左对齐 + 字右侧延伸一条细分隔线（同客户端配置界面）
                Text label = row.label();
                UiLabel.draw(g, label.getString(), DesktopLabels.Style.HEADING, optLabelX(), y+15, optAreaW(), c().configTitle(), false);
                y += rowHeight(row);
                continue;
            }
            if (!row.label().getString().isEmpty()) {
                if (!row.widgets().isEmpty() && (y < viewTop() || y+20 > viewBottom())) { y += rowHeight(row); continue; }
                int labelY = row.height() == ROW_H ? y + UiTokens.MD : y + UiTokens.XS;
                int end = previewX()-UiTokens.LG;
                for (var widget : row.widgets()) {
                    if (widget instanceof net.minecraft.client.gui.widget.ClickableWidget cw) end = Math.min(end, cw.getX()-UiTokens.COMPACT);
                }
                boolean hot = !row.widgets().isEmpty() && mouseX >= optLabelX()-UiTokens.SM && mouseX < previewX() && mouseY >= y && mouseY < y+20;
                float level = feedback.level(row, UiFeedback.Family.ROW, hot, false);
                RoundRectRenderer.inset(g, optLabelX()-UiTokens.SM, y, previewX(), y+20, UiFeedback.Family.ROW.radius,
                        GlassMode.current().content(c().row(level)));
                UiLabel.draw(g, row.label().getString(), DesktopLabels.Style.LABEL, optLabelX(), labelY+UiTokens.SM, end-optLabelX(), c().configLabel(), false);
                if (row.tooltipKey() != null && y >= viewTop() && y + 20 <= viewBottom()
                    && mouseX >= optLabelX() - UiTokens.SM && mouseX <= inputX() - UiTokens.SECTION && mouseY >= y && mouseY <= y + 20)
                    tooltipKey = row.tooltipKey();
            }
            String hint = rowHint(row);
            if (hint != null && !hint.isEmpty()) {
                boolean preview = "e33chat.server.preview".equals(row.tooltipKey());
                UiLabel.draw(g, hint, DesktopLabels.Style.META, optLabelX(), y+ROW_H+UiTokens.SM, rightAreaW(),
                        preview ? c().textSecondary() : c().dangerText(c().panelBg()), false);
            }
            y += rowHeight(row);
        }
        g.disableScissor();
        drawBar(g, rTrackX(), viewTop(), viewBottom(), rTotalH(), rightPane.offset(), calcMaxScroll(),
            mouseX, mouseY, rightPane.dragging());

        int changed = changeCount();
        doneBtn.visible = changed == 0;
        exitBtn.visible = changed > 0;
        saveBtn.visible = changed > 0;

        renderWidgets(g, mouseX, mouseY, partialTick);

        if (changed > 0 && error == null)
            UiLabel.draw(g, Text.translatable("e33chat.config.changed", changed).getString(), DesktopLabels.Style.META, layout.right()-UiTokens.XL, layout.titleY(), rightAreaW(), c().configLabel(), true);

        if (error != null) {
            // 保存校验失败：底部固定红字（模板行/生成行的实时错误已在行下方各自显示），像素截断
            UiLabel.draw(g, error, DesktopLabels.Style.META, layout.right()-UiTokens.XL, layout.titleY(), rightAreaW(), c().dangerText(c().configBg()), true);
        }

        if (tooltipKey != null) {
            var lines = BodyText.wrap(Text.translatable(tooltipKey + ".desc"), textRenderer, 190);
            int tw = 2 * UiTokens.LG;
            for (var line : lines) tw = Math.max(tw, BodyText.width(line, textRenderer) + 2 * UiTokens.LG);
            int th = lines.size()*12 + UiTokens.SECTION;
            int tx = Math.max(UiTokens.SM, Math.min(mouseX+UiTokens.LG, width-tw-UiTokens.SM));
            int ty = mouseY+th+UiTokens.SECTION+UiTokens.SM < height ? mouseY+UiTokens.SECTION : Math.max(UiTokens.SM, mouseY-th-UiTokens.MD);
            RoundRectRenderer.floatingPanel(g, tx, ty, tw, th, c().popupBg(), 1f);
            int row = ty+UiTokens.COMPACT+UiTokens.XS;
            for (var line : lines) {
                BodyText.desktop(line).draw(g, line, tx+UiTokens.LG, row, c().textPrimary());
                row += 12;
            }
        }
    }

    @Override
    public void renderBackground(DrawContext g, int mouseX, int mouseY, float partialTick) {
        // no-op：背景已在 render() 开头画一次（同客户端）
    }

    @Override
    public boolean shouldPause() { return true; }
}
