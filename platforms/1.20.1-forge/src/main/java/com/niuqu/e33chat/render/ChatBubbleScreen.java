package com.niuqu.e33chat.render;
import com.niuqu.e33chat.render.UiViewport;
import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.EditorLine;
import com.niuqu.e33chat.mixin.EditorAccessor;
import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.store.BlockList;
import com.niuqu.e33chat.ChatBubbleMod;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.config.ChatBubbleConfigScreen;
import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.render.Animation;
import com.niuqu.e33chat.render.Appearance;
import com.niuqu.e33chat.render.AnimationStyle;
import com.niuqu.e33chat.render.UiLayout;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.BlurRenderer;
import com.niuqu.e33chat.compat.NativeFileDialog;
import com.niuqu.e33chat.compat.IMBlockerCompat;
import com.niuqu.e33chat.compat.ModernUIEmojiCompat;
import com.niuqu.e33chat.ui.BedScreen;
import com.niuqu.e33chat.ui.EmoteStore;
import com.niuqu.e33chat.ui.ChatQuickChatPanel;
import com.niuqu.e33chat.ui.ChatSearchPanel;
import com.niuqu.e33chat.ui.ChatSettingsMenu;
import com.niuqu.e33chat.ui.ChatEmojiPanel;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.network.NetworkHandler;
import com.niuqu.e33chat.packets.QuoteSyncPacket;
import com.niuqu.e33chat.render.ChatBars;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import com.niuqu.e33chat.render.ChatContextMenus;
import com.niuqu.e33chat.render.ChatLayout;
import com.niuqu.e33chat.image.ImageLoader;
import com.niuqu.e33chat.image.ImageUploader;
import com.niuqu.e33chat.image.LocalImageSource;
import com.niuqu.e33chat.render.ChatMessageRenderer;
import com.niuqu.e33chat.render.ChatScrollbar;
import com.niuqu.e33chat.render.ChatSidebar;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ChatBubbleScreen extends ChatScreen {

    // Layout
    private int panelX, panelW;
    private static final int TITLE_H = ComposerLayout.HEADER_HEIGHT;
    public int panelRight() { return panelX + panelW; }
    public ComposerLayout.Header headerLayout(int w, int h, int preferredX) {
        String time = com.niuqu.e33chat.render.ChatClock.time(LocalTime.now(), ChatBubbleConfig.TWELVE_HOUR.get());
        return ComposerLayout.header(panelX, panelW,
                UiLabel.labelWidth(getDisplayTitle(), DesktopLabels.Style.HEADING),
                UiLabel.labelWidth(time, DesktopLabels.Style.META), w, h, preferredX);
    }
    private int titleY, msgTop, msgBottom, barTop;
    private static final int PAD = UiTokens.PAD;
    private static final int NAME_H = UiTokens.MESSAGE_NAME_HEIGHT;
    private static final int TIME_SEP_H = 14;
    public static final int BAR_H = ComposerLayout.HEIGHT;
    private static final int SIDEBAR_W = ComposerLayout.LIST + ComposerLayout.RAIL;

    private static final int SIDEBAR_ITEM_H = ComposerLayout.ROW;
    private static final int SIDEBAR_ICON_S = 20;

    private ChatBubbleTheme.Colors c() {
        return Appearance.snapshot();
    }

    private static final int INPUT_H = 14;
    private static final int ICON_S = 14;

    public static ResourceLocation iconTex(String name) {
        String theme = ChatBubbleConfig.THEME.get().assets();
        return ResourceLocation.fromNamespaceAndPath(ChatBubbleMod.MODID, "textures/gui/" + theme + "/" + name + ".png");
    }





    private static String timeKey(long timeMillis) {
        return ChatMessageRenderer.timeKey(timeMillis, ChatBubbleConfig.TIME_SEPARATOR_MINUTES.get());
    }

    private static int inputX, inputY;
    // Caches resolved head skins per player uuid so the SkinManager isn't hit every frame
    private CommandSuggestions suggestions;
    private final String initialText;
    private String historyBuffer = "";
    private int historyPos = -1;
    private int scrollOffset;
    private int maxScroll;
    private boolean scrollToBottom = true;
    private boolean firstRender = true;
    private static String savedInput = "";
    private static String savedConversation;
    private boolean emojiReplacing;

    // Emoji panel
    final ChatEmojiPanel emojiPanel = new ChatEmojiPanel();
    final ChatSettingsMenu settingsMenu = new ChatSettingsMenu();
    final ChatSearchPanel searchPanel = new ChatSearchPanel();
    final com.niuqu.e33chat.ui.GroupBrowserPanel groupBrowser = new com.niuqu.e33chat.ui.GroupBrowserPanel();
    com.niuqu.e33chat.config.DesktopField groupCreateInput;
    private com.niuqu.e33chat.config.DesktopField searchInput;
    private final List<Integer> searchMatches = new ArrayList<>();
    private int searchMatchIdx;
    private int searchHighlightIndex = -1;
    final ChatQuickChatPanel quickChatPanel = new ChatQuickChatPanel();
    private com.niuqu.e33chat.config.DesktopField quickChatInput;
    private static final int QUICK_CHAT_W = 140;
    private static String whisperPartner;

    // Popup open animation timestamps
    private long settingsAnimStart, emojiAnimStart, quickAnimStart, searchAnimStart, groupAnimStart;
    // Popup close animation timestamps (0 = not closing; D07-6)
    private long settingsCloseStart, emojiCloseStart, quickCloseStart, searchCloseStart, groupCloseStart;

    // Sidebar — animation state owned by ChatBubbleScreen, rendering delegated to ChatSidebar
    private static boolean sidebarPreferred = true;
    private boolean sidebarOpen;
    private boolean sidebarAnimating;
    private boolean sidebarTargetOpen;
    private long sidebarAnimStart;
    private int sidebarScrollOffset;
    private int sidebarMaxScroll;
    private EditBox sidebarSearchBox;

    // Real drag selection for EditBox inputs (vanilla doesn't support mouse-drag selection)
    private net.minecraft.client.gui.components.EditBox inputDragTarget;
    private int inputDragAnchor = -1;
    private boolean suppressInputChange;

    // Scrollbar
    private boolean scrollbarDragging;
    private int scrollbarDragStartY;
    private int scrollbarDragStartOffset;
    private int messageTotalH;
    // The last painted viewport excludes tabs, whisper mode and stacked notices.
    private int messageTrackTop;
    private final UiFeedback.Track scrollbarFade = new UiFeedback.Track();
    private boolean scrollAnimActive;
    private long scrollAnimStart;
    private float scrollAnimFrom;
    private float scrollAnimTo;
    private int scrollAnimDuration;
    private long lastScrollTime;

    // @mention autocomplete
    private boolean showMentions;
    private boolean mentionNavigated;
    private final List<String> mentionCandidates = new ArrayList<>();
    private int mentionIdx;
    private String mentionFilter = "";

    // Right-click menu
    private int contextMsgIndex = -1;
    private int contextX, contextY;
    private int contextAvatarIndex = -1;
    private int contextAvatarX, contextAvatarY;

    // Message-height cache: every message is measured once (layout pass) and
    // rendered once (bubble pass), and both call msgHeight -> wrapContent.
    // Without the cache each message gets re-wrapped 3x per frame.
    //
    // Cross-open: the chat screen is a fresh instance on every open (the vanilla
    // ChatScreen is replaced in MinecraftClientMixin), so an instance-scoped cache
    // starts cold and re-measures the whole history on the first frame — the
    // visible open hitch once history is long. Heights are a pure function of
    // (message identity, layout inputs), so the cache is static and is dropped
    // only when the layout key changes (see ensureHeightCache).
    private static final Map<ChatMessageStore.ChatMessage, Integer> msgHeightCache =
        new IdentityHashMap<>();
    private static HeightKey lastHeightKey;

    // A client resource reload can change the chat font's glyph metrics in place
    // (the Font is mutated, not replaced), so font identity cannot detect it.
    // The reload listener bumps this; it is part of the layout key.
    private static volatile long layoutReloadGen;

    /** Bumped from the client resource-reload listener; see {@link #layoutReloadGen}. */
    public static void onClientResourceReload() {
        com.niuqu.e33chat.render.KawaseBackdrop.reset();
        layoutReloadGen++;
        com.niuqu.e33chat.texture.ColoredTextureRenderer.resetOverrides();
    }

    /**
     * The layout inputs {@link #getMsgHeight} reads. Two keys are equal when every
     * input is equal. The font is captured both by identity and via the reload
     * generation, because a reload mutates the Font in place (same reference, new
     * glyph metrics) rather than swapping the instance.
     */
    static final class HeightKey {
        final int panelW;
        final Object font;
        final int avatar;
        final int bubbleSizePx;
        final boolean receiveImages;
        final int imageVersion;
        final long reloadGen;

        HeightKey(int panelW, Object font, int avatar, int bubbleSizePx,
                  boolean receiveImages, int imageVersion, long reloadGen) {
            this.panelW = panelW;
            this.font = font;
            this.avatar = avatar;
            this.bubbleSizePx = bubbleSizePx;
            this.receiveImages = receiveImages;
            this.imageVersion = imageVersion;
            this.reloadGen = reloadGen;
        }

        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof HeightKey k)) return false;
            return panelW == k.panelW && font == k.font && avatar == k.avatar
                && bubbleSizePx == k.bubbleSizePx && receiveImages == k.receiveImages
                && imageVersion == k.imageVersion && reloadGen == k.reloadGen;
        }

        @Override public int hashCode() {
            return java.util.Objects.hash(panelW, System.identityHashCode(font), avatar,
                bubbleSizePx, receiveImages, imageVersion, reloadGen);
        }
    }

    private HeightKey currentHeightKey() {
        return new HeightKey(panelW, font, Appearance.avatarSize(),
            ChatMessageRenderer.bubbleSizePx(), ChatBubbleConfig.RECEIVE_IMAGES.get(),
            ImageLoader.version(), layoutReloadGen);
    }

    /**
     * Refresh the cache for the current layout. Called once per frame from
     * renderMessages and once from jumpToMessage — never per message. Keeping it
     * off the per-message path matters: ImageLoader.VERSION bumps mid-walk (a load
     * or eviction), and a per-message check would clear the cache out from under
     * the walk instead of on the next frame.
     */
    private void ensureHeightCache() {
        HeightKey key = currentHeightKey();
        if (key.equals(lastHeightKey)) return;
        msgHeightCache.clear();
        lastHeightKey = key;
    }

    // Bubble hit tracking
    private final List<int[]> bubbleRects = new ArrayList<>();

    // Clickable text span tracking (for ClickEvent support)
    private final List<ChatMessageRenderer.ClickableSpan> clickableSpans = new ArrayList<>();

    // Selectable text span tracking (for text selection support)
    private final List<TextSpan> textSpans = new ArrayList<>();
    private final ChatTextSelection textSelection = new ChatTextSelection();

    private double selectionStartX;
    private double selectionStartY;

    // Reply / quote
    private int replyTargetIndex = -1;
    private ChatMessageStore.ChatMessage replyMessage;
    private record Draft(String text, int index, ChatMessageStore.ChatMessage reply) {}
    private final java.util.Map<String, Draft> drafts = new java.util.HashMap<>();

    // Copy toast
    private int copyToastTicks;
    /** Translation key of the currently shown info toast (e.g. copied / history cleared). */
    private String toastText;
    private int uploadToastTicks = 0;
    /** Upload-in-progress hint; set while a job is running, cleared on completion. */
    private int uploadBusyTicks = 0;
    // Serial upload pipeline (queue + worker live in UploadQueue; UI effects
    // come back through the callbacks below)
    private final com.niuqu.e33chat.image.UploadQueue uploadQueue =
        new com.niuqu.e33chat.image.UploadQueue(new com.niuqu.e33chat.image.UploadQueue.Callbacks() {
            @Override public void onBusyStart() { uploadBusyTicks = 60; }
            @Override public void onIdle() { uploadBusyTicks = 0; }
            @Override public void onFailure() { uploadBusyTicks = 0; uploadToastTicks = 60; }
            @Override public void onRejected(com.niuqu.e33chat.image.AnimatedImageLoader.OverBudget reason) {
                uploadBusyTicks = 0;
                showToast(switch (reason) {
                    case TOO_MANY_FRAMES -> "e33chat.toast.anim_frames";
                    case TOO_LARGE_DIMENSION -> "e33chat.toast.anim_size";
                    case TOO_LARGE_BYTES -> "e33chat.toast.anim_bytes";
                });
            }
            @Override public void onEmoteSent(String conversation, String url) {
                if (deferUpload(conversation, url)) return;
                 sendMessageText(url); }
            @Override public void onSendText(String conversation, String text) {
                if (deferUpload(conversation, text)) return;
                 sendMessageText(text); }
            @Override public void onInputImage(String conversation, String code) {
                if (deferUpload(conversation, code)) return;

                String cur = input.getValue();
                if (cur.contains("[[CICode,url=file://")) {
                    // Replace the local file:// CICode (chatimage drag/paste) with
                    // the real upload URL instead of appending a second link.
                    cur = cur.replaceFirst("\\[\\[CICode,url=file://[^]]*]]", code);
                } else {
                    cur = cur.isEmpty() ? code : cur + " " + code;
                }
                input.setValue(cur);
                input.setCursorPosition(input.getValue().length());
            }
            @Override public void onRestoreInput(String conversation, String text) {
                if (deferUpload(conversation, text)) return;
                 input.setValue(text); }
        });

    // Animations
    private long animStart;
    private boolean closing;
    private float closePanelFrom, closeBarsFrom;
    private final UiFeedback feedback = new UiFeedback();
    private static final int ANIM_MS = UiFeedback.PANEL_MS;
    private static final int NOTIF_H = 14;
    private int newMessageCount;
    private boolean hasNewMentionOrQuote;
    private int latestMentionIndex = -1;
    private int lastSeenMessageCount;
    private int notifCountLeft, notifCountRight;
    private int notifMentionLeft = -1, notifMentionRight = -1;
    private int notifBarTextY;

    public ChatBubbleScreen(String initialText) {
        super("");
        this.initialText = initialText;
    }

    private static void restoreEditor(EditBox old, EditBox field) {
        field.setValue(old.getValue());
        field.setCursorPosition(old.getCursorPosition());
        field.setHighlightPos(((EditorAccessor) old).e33chat$anchor());
    }

    @Override
    protected void init() {
        var previous = new EditBox[]{input, sidebarSearchBox, quickChatInput, searchInput, groupCreateInput};
        inputDragTarget = null;
        var screenWindow = minecraft.getWindow();
        viewport = UiViewport.fit(screenWindow.getWidth(), screenWindow.getHeight(),
                screenWindow.getGuiScale(), ChatBubbleConfig.UI_SCALE.get());
        width = viewport.width();
        height = viewport.height();
        // The chat panel no longer hides the vanilla HUD. It is a left-aligned
        // column (~40% of the screen), so the hotbar, status effects and
        // HUD-drawn tooltips mostly sit outside it anyway; hiding them took the
        // hotbar away for no visible benefit. The config screens still hide the
        // HUD (full-width translucent background). Never use options.hideGui for
        // this — that is the F1 flag and also removes the first-person hand.
        if (currentDraft == null) currentDraft = draftKey();
        ChatMessageStore.setScreenOpen(true);
        if (previous[0] == null) {
            historyPos = minecraft.gui.getChat().getRecentChat().size();
            animStart = net.minecraft.Util.getMillis();
            firstRender = true;
            closing = false;
        }

        int physicalW = ChatBubbleConfig.PANEL_WIDTH.get();
        double guiScale = viewport.pixels();
        sidebarOpen = sidebarPreferred && ComposerLayout.fitsSidebar(width);
        if (sidebarOpen) {
            panelX = SIDEBAR_W;
            sidebarAnimating = false;
        } else {
            panelX = 0;
            sidebarAnimating = false;
            sidebarTargetOpen = false;
        }
        panelW = computePanelWidth(physicalW, guiScale, width, panelX, ChatBubbleConfig.PANEL_FULLSCREEN.get());
        titleY = 0;
        msgTop = titleY + TITLE_H + UiTokens.SM;
        barTop = height - BAR_H;
        msgBottom = Math.max(0, barTop - ComposerLayout.GUTTER - UiTokens.SM);

        // The edit widget stays on the lower row of the floating composer.
        int ibY = composer().editorY() - UiTokens.TIGHT;
        inputY = ibY;
        inputX = composer().inputX();
        int inputW = composer().inputWidth();

        input = new EditBox(font, inputX, ibY + UiTokens.TIGHT, inputW, INPUT_H, Component.literal(""));
        input.setMaxLength(256);
        input.setBordered(false);
        int editColor = ChatBubbleConfig.THEME.get().light()
            ? c().textSecondary() : c().textPrimary();
        input.setTextColor(editColor);
        input.setTextColorUneditable(c().textMuted());
        if (previous[0] != null) restoreEditor(previous[0], input);
        else input.setValue(initialText.isEmpty() && ChatBubbleConfig.PRESERVE_INPUT.get() && draftKey().equals(savedConversation) && !savedInput.isEmpty() ? savedInput : initialText);
        input.setCanLoseFocus(true);
        input.setResponder(this::onInputEdited);
        addRenderableWidget(input);

        int cmdBgAlpha = ChatBubbleConfig.THEME.get().light() ? 0x99 : 0xDD;
        suggestions = new CommandSuggestions(minecraft, this, input, font,
            false, false, 0, com.niuqu.e33chat.render.CommandPanel.LIMIT, true, ChatBubbleTheme.alphaBlend(c().panelBg(), cmdBgAlpha));
        suggestions.updateCommandInfo();

        sidebarSearchBox = new com.niuqu.e33chat.config.DesktopField(font, 10, ComposerLayout.SEARCH_Y, ComposerLayout.LIST - 20, SIDEBAR_SEARCH_H, Component.literal(""));
        sidebarSearchBox.setMaxLength(20);
        sidebarSearchBox.setBordered(false);
        sidebarSearchBox.setTextColor(editColor);
        sidebarSearchBox.setTextColorUneditable(editColor);
        if (previous[1] != null) restoreEditor(previous[1], sidebarSearchBox);
        sidebarSearchBox.setVisible(sidebarOpen);
        sidebarSearchBox.setCanLoseFocus(true);
        sidebarSearchBox.setResponder(s -> sidebarScrollOffset = 0);
        if (sidebarOpen) sidebarSearchBox.setX(ComposerLayout.RAIL + UiTokens.SECTION);
        addRenderableWidget(sidebarSearchBox);

        quickChatInput = new com.niuqu.e33chat.config.DesktopField(font, 0, 0, QUICK_CHAT_W - UiTokens.LG, 12, Component.translatable("e33chat.menu.quick_chat"));
        quickChatInput.setMaxLength(256);
        quickChatInput.setBordered(false);
        quickChatInput.setTextColor(editColor);
        quickChatInput.setTextColorUneditable(c().textMuted());
        if (previous[2] != null) restoreEditor(previous[2], quickChatInput);
        quickChatInput.setVisible(previous[2] != null && previous[2].visible);
        quickChatInput.setCanLoseFocus(true);
        addRenderableWidget(quickChatInput);

        searchInput = new com.niuqu.e33chat.config.DesktopField(font, 0, 0, 160, 12, Component.translatable("e33chat.menu.search"));
        searchInput.setMaxLength(128);
        searchInput.setBordered(false);
        searchInput.setTextColor(editColor);
        searchInput.setTextColorUneditable(c().textMuted());
        if (previous[3] != null) restoreEditor(previous[3], searchInput);
        searchInput.setVisible(previous[3] != null && previous[3].visible);
        searchInput.setCanLoseFocus(true);
        searchInput.setResponder(this::onSearchEdited);
        addRenderableWidget(searchInput);

        groupCreateInput = new com.niuqu.e33chat.config.DesktopField(font, 0, 0, 120, 12, Component.translatable("e33chat.group.create_placeholder"));
        groupCreateInput.setMaxLength(12);
        groupCreateInput.setBordered(false);
        groupCreateInput.setTextColor(editColor);
        groupCreateInput.setTextColorUneditable(c().textMuted());
        if (previous[4] != null) restoreEditor(previous[4], groupCreateInput);
        groupCreateInput.setVisible(previous[4] != null && previous[4].visible);
        groupCreateInput.setCanLoseFocus(true);
        addRenderableWidget(groupCreateInput);

        // D07-6: 弹层关闭动画钩子——visible 延迟置 false，先播 150ms 关闭动画
        settingsMenu.closeRequest = () -> beginPopupClose(s -> settingsCloseStart = s,
            () -> settingsMenu.visible = false);
        // 清空聊天历史的空态判断：菜单项第一击时询问 store
        settingsMenu.hasHistory = ChatMessageStore::hasHistoryToClear;
        emojiPanel.closeRequest = () -> beginPopupClose(s -> emojiCloseStart = s,
            () -> emojiPanel.visible = false);
        quickChatPanel.closeRequest = () -> beginPopupClose(s -> quickCloseStart = s, () -> {
            quickChatPanel.visible = false;
            quickChatInput.setVisible(false);
        });

        setInitialFocus(input);
        // The chat field's initial text is set before setResponder binds,
        // so the open-time value (e.g. "/" from the chat key) never flows
        // through onInputEdited — sync it once so the IMBlocker IME state
        // is correct.
        onInputEdited(input.getValue());
    }

    public static float cropAspect(int width, int height, double scale, int physicalWidth, boolean fullscreen) {
        int dock = sidebarPreferred && ComposerLayout.fitsSidebar(width) ? SIDEBAR_W : 0;
        int w = computePanelWidth(physicalWidth, scale, width, dock, fullscreen);
        return (float) (dock + w) / Math.max(1, height);
    }

    /**
     * Panel width in logical GUI pixels.
     *
     * <p>{@code panel_width} is a PHYSICAL-pixel size (see config comment): to get
     * the logical width we divide by the exact — possibly fractional — GUI scale.
     * Rounding the scale to an int was the 2.4.3 bug that made the panel's real
     * width drift with the window and misalign on resize. Fullscreen mode ignores
     * {@code panel_width} and fills the remaining width instead. The result is
     * clamped to the remaining width and to a 100px safety floor.
     */
    static int computePanelWidth(int physicalW, double guiScale, int width, int panelX, boolean fullscreen) {
        if (fullscreen) {
            return Math.max(100, width - panelX);
        }
        double s = guiScale > 0.01 ? guiScale : 1.0;
        int w = (int) Math.round(physicalW / s);
        return Math.max(100, Math.min(w, width - panelX));
    }

    private void rebuildLayout() {
        int physicalW = ChatBubbleConfig.PANEL_WIDTH.get();
        double guiScale = viewport.pixels();
        panelW = computePanelWidth(physicalW, guiScale, width, panelX, ChatBubbleConfig.PANEL_FULLSCREEN.get());
        titleY = 0;
        msgTop = titleY + TITLE_H + UiTokens.SM;
        barTop = height - BAR_H;
        msgBottom = Math.max(0, barTop - ComposerLayout.GUTTER - UiTokens.SM);

        int ibY = composer().editorY() - UiTokens.TIGHT;
        inputY = ibY;
        inputX = composer().inputX();
        int inputW = composer().inputWidth();

        if (input != null) {
            input.setX(inputX);
            input.setWidth(inputW);
            input.setY(ibY + UiTokens.TIGHT);
        }

    }

    private String getDisplayTitle() {
        if (whisperPartner != null) return whisperPartner;
        return Component.translatable("e33chat.sidebar.public").getString();
    }


    private static final int SIDEBAR_SEARCH_H = ComposerLayout.SEARCH_HEIGHT;

    private void renderSidebar(GuiGraphics g, int mouseX, int mouseY, float alpha) {
        sidebarMaxScroll = ChatSidebar.render(g, font, mouseX, mouseY, c(), panelW,
            msgBottom > 0 ? msgBottom : height - BAR_H, whisperPartner,
            iconTex("public_icon"), iconTex("private_tip"),
            sidebarSearchBox, sidebarScrollOffset, sidebarMaxScroll, alpha, height, feedback);
        if (sidebarScrollOffset > sidebarMaxScroll) sidebarScrollOffset = sidebarMaxScroll;
    }

    private void insertMention(String name) {
        String text = input.getValue();
        int atIdx = text.lastIndexOf('@');
        input.setValue(text.substring(0, atIdx) + "@" + name + " ");
        input.moveCursorToEnd();
        showMentions = false;
        mentionNavigated = false;
    }

    private void onInputEdited(String text) {
        if (suppressInputChange) return;
        // ModernUI hooks vanilla ChatScreen.onEdited; E33Chat installs its own
        // responder, so mirror the shortcode transformation here when ModernUI
        // is installed and has the feature enabled.
        if (!emojiReplacing && ModernUIEmojiCompat.isEnabled() && !text.startsWith("/")) {
            emojiReplacing = true;
            try {
                if (ModernUIEmojiCompat.replaceIn(input)) {
                    return; // reentrant onInputEdited already did post-processing
                }
            } finally {
                emojiReplacing = false;
            }
        }
        showMentions = false;
        mentionNavigated = false;
        int atIdx = text.lastIndexOf('@');
        // Commands use vanilla selectors (@s/@p/...) instead of player names:
        // do not offer player-name completion inside a command.
        if (atIdx >= 0 && !text.startsWith("/") && minecraft.player != null && minecraft.player.connection != null) {
            String after = text.substring(atIdx + 1);
            if (!after.contains(" ")) {
                mentionFilter = after.toLowerCase();
                mentionCandidates.clear();
                for (var info : minecraft.player.connection.getOnlinePlayers()) {
                    String name = info.getProfile().getName();
                    if (name.toLowerCase().contains(mentionFilter))
                        mentionCandidates.add(name);
                }
                mentionCandidates.sort(String::compareToIgnoreCase);
                mentionIdx = 0;
                showMentions = !mentionCandidates.isEmpty();
            }
        }
        if (suggestions != null) {
            suggestions.setAllowSuggestions(!text.equals(initialText));
            suggestions.updateCommandInfo();
        }
        // IMBlocker listens to vanilla ChatScreen.onChatFieldUpdate, which we
        // bypass; mirror its command-detection hook so the IME still switches
        // to English while typing a command. No-op when IMBlocker is absent.
        IMBlockerCompat.setCommandMode(input, text.startsWith("/"));
    }

    private void onSearchEdited(String text) {
        if (suppressInputChange) return;
        searchMatches.clear();
        searchMatchIdx = -1;
        searchHighlightIndex = -1;
        if (text.isEmpty()) return;
        String lower = text.toLowerCase();
        var msgs = ChatMessageStore.getMessages();
        for (int i = 0; i < msgs.size(); i++) {
            var msg = msgs.get(i);
            if (msg == null) continue;
            if (msg.content().getString().toLowerCase().contains(lower)
                || msg.senderName().getString().toLowerCase().contains(lower))
                searchMatches.add(i);
        }
        if (!searchMatches.isEmpty()) {
            searchMatchIdx = 0;
            searchHighlightIndex = searchMatches.get(0);
            jumpToMessage(searchHighlightIndex);
        }
    }

    @Override
    public void tick() {
        if (copyToastTicks > 0) copyToastTicks--;
        if (copyToastTicks <= 0) toastText = null;
        settingsMenu.maybeExpire(net.minecraft.Util.getMillis());
        input.tick();
        if (searchPanel.visible) searchInput.tick();
        finishPopupClose(presetsClose, () -> { presetsClose = 0; presetsOpen = false; });
        finishPopupClose(settingsCloseStart, () -> { settingsCloseStart = 0; settingsMenu.visible = false; });
        finishPopupClose(emojiCloseStart, () -> { emojiCloseStart = 0; emojiPanel.visible = false; });
        finishPopupClose(quickCloseStart, () -> {
            quickCloseStart = 0;
            quickChatPanel.visible = false;
            quickChatInput.setVisible(false);
        });
        finishPopupClose(searchCloseStart, () -> {
            searchCloseStart = 0;
            searchPanel.visible = false;
            searchInput.setVisible(false);
        });
        // 群组弹层也要在关闭动画到期后真正隐藏：漏掉这一步 visible 永远为 true，
        // 之后每次点击都会重播一次关闭动画（弹一下又消失）。
        finishPopupClose(groupCloseStart, this::hideGroupBrowser);
        if (closing && net.minecraft.Util.getMillis() - animStart >= ANIM_MS)
            minecraft.setScreen(null);
    }

    private float getAnimProgress() {
        if (!ChatBubbleConfig.ANIMATION_ENABLED.get()) return 1.0f;
        AnimationStyle style = ChatBubbleConfig.PANEL_ANIM_STYLE.get();
        if (style == AnimationStyle.NONE) return 1.0f;
        long elapsed = net.minecraft.Util.getMillis() - animStart;
        float t = Mth.clamp((float) elapsed / ANIM_MS, 0f, 1f);
        if (closing) return closePanelFrom * (1f - t * t);
        return Animation.styleCurve(style, t);
    }

    // 上下栏背景透明度：跟面板开合动画同步（150ms），但用线性曲线——
    // easeOutCubic 前 75ms 就到 87% 不透明，观感=瞬间出现（2.3.13 用户反馈）。
    private float getBarAlpha() {
        if (!ChatBubbleConfig.ANIMATION_ENABLED.get()) return 1.0f;
        AnimationStyle style = ChatBubbleConfig.PANEL_ANIM_STYLE.get();
        if (style == AnimationStyle.NONE) return 1.0f;
        long elapsed = net.minecraft.Util.getMillis() - animStart;
        float t = Mth.clamp((float) elapsed / ANIM_MS, 0f, 1f);
        if (closing) return closeBarsFrom * (1f - t);
        return t;
    }

    // Popup open/close animation (D07-6: closing is no longer instant; 2.4.5:
    // close replays the open curve in reverse). Open 200ms, close 150ms.
    private UiFeedback.PopupPose settingsPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose emojiPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose quickPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose searchPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose groupPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose presetsPose = UiFeedback.PopupPose.HIDDEN;

    private void updatePopupPoses() {
        AnimationStyle style = ChatBubbleConfig.POPUP_ANIM_STYLE.get();
        settingsPose = settingsMenu.visible ? feedback.popup(style, settingsAnimStart, settingsCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        emojiPose = emojiPanel.visible ? feedback.popup(style, emojiAnimStart, emojiCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        quickPose = quickChatPanel.visible ? feedback.popup(style, quickAnimStart, quickCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        searchPose = searchPanel.visible ? feedback.popup(style, searchAnimStart, searchCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        groupPose = groupBrowser.visible ? feedback.popup(style, groupAnimStart, groupCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        presetsPose = presetsOpen ? feedback.popup(style, presetsStart, presetsClose, width, height) : UiFeedback.PopupPose.HIDDEN;
    }

    @FunctionalInterface
    private interface PopupRenderer { void draw(float alpha, int x, int y); }

    private void renderPopupWithAnim(GuiGraphics g, UiFeedback.PopupPose pose, int x, int y, PopupRenderer renderer) {
        if (!pose.visible()) return;
        g.pose().pushPose();
        g.pose().translate(pose.dx(), pose.dy(), 0);
        g.pose().scale(pose.scale(), pose.scale(), 1f);
        renderer.draw(pose.alpha(), (int) Math.floor(pose.x(x)), (int) Math.floor(pose.y(y)));
        g.pose().popPose();
    }

    /** 开始弹层关闭动画（D07-6）：动画关/风格 NONE 时立即隐藏，否则 150ms 后由 tick 隐藏。 */
    private void beginPopupClose(java.util.function.LongConsumer setCloseStart, Runnable hide) {
        if (!ChatBubbleConfig.ANIMATION_ENABLED.get()
                || ChatBubbleConfig.POPUP_ANIM_STYLE.get() == AnimationStyle.NONE) {
            setCloseStart.accept(0);
            hide.run();
            return;
        }
        // Same clock as renderPopupWithAnim reads (Util.getMillis()): stamping
        // with System.currentTimeMillis() broke the close progress math — the
        // two epochs differ by ~1.7e12 ms, so tc never left 0 and the close
        // animation never played (frozen full-alpha, then an abrupt hide).
        setCloseStart.accept(net.minecraft.Util.getMillis());
    }

    /** tick 调用：关闭动画到期后真正隐藏（D07-6）。 */
    private void finishPopupClose(long closeStart, Runnable hide) {
        if (closeStart > 0 && net.minecraft.Util.getMillis() - closeStart >= UiTokens.POPUP_CLOSE_MS) {
            hide.run();
        }
    }

    private float getSidebarAnimProgress() {
        if (!ChatBubbleConfig.ANIMATION_ENABLED.get()) return sidebarOpen ? 1f : 0f;
        AnimationStyle style = ChatBubbleConfig.PANEL_ANIM_STYLE.get();
        // Hamburger toggle always slides, regardless of the panel animation style
        if (sidebarAnimating) {
            long elapsed = net.minecraft.Util.getMillis() - sidebarAnimStart;
            float t = Mth.clamp((float) elapsed / ComposerLayout.SLIDE_MS, 0f, 1f);
            float progress = ComposerLayout.slide(t);
            return sidebarTargetOpen ? progress : 1.0f - progress;
        }
        // FADE/NONE have no horizontal displacement: the sidebar fades in place.
        if (style == AnimationStyle.FADE || style == AnimationStyle.NONE) return sidebarOpen ? 1f : 0f;
        if (!sidebarOpen) return 0f;
        return getAnimProgress();
    }

    private int paintedSidebarX;

    private int getSidebarScreenX() {
        return paintedSidebarX;
    }

    private int sidebarOffset(int panelOffset) {
        if (!sidebarAnimating) return panelOffset;
        int revealed = ComposerLayout.fitsSidebar(width) ? panelX : Math.round(getSidebarAnimProgress() * SIDEBAR_W);
        return panelOffset + revealed - SIDEBAR_W;
    }

    private void tickSidebarAnimation() {
        if (!sidebarAnimating) return;
        long elapsed = net.minecraft.Util.getMillis() - sidebarAnimStart;
        float t = Mth.clamp((float) elapsed / ComposerLayout.SLIDE_MS, 0f, 1f);
        if (t >= 1f) {
            sidebarAnimating = false;
            sidebarOpen = sidebarTargetOpen;
            if (ComposerLayout.fitsSidebar(width)) sidebarPreferred = sidebarOpen;
            panelX = sidebarOpen && ComposerLayout.fitsSidebar(width) ? SIDEBAR_W : 0;
            sidebarSearchBox.setX(ComposerLayout.RAIL + UiTokens.SECTION);
            sidebarSearchBox.setVisible(sidebarOpen);
            if (!sidebarOpen && sidebarSearchBox.isFocused()) setFocused(input);
            rebuildLayout();
            return;
        }
        float progress = getSidebarAnimProgress();
        panelX = ComposerLayout.fitsSidebar(width) ? (int) (SIDEBAR_W * progress) : 0;
        sidebarSearchBox.setVisible(progress > 0.01f);
        rebuildLayout();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (presetsOpen && presetsClose == 0) { if (keyCode == 256) closePresets(); return true; }
        // Ctrl+C copies the current drag-selected chat text.
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_C && (modifiers & 0x2) != 0
            && textSelection.hasSelection()) {
            String copied = textSelection.copyText(textSpans);
            if (!copied.isEmpty()) {
                minecraft.keyboardHandler.setClipboard(copied);
                showToast("e33chat.toast.copied");
            }
            return true;
        }
        // Ctrl+V with an image in the clipboard uploads it and inserts the code;
        // on the custom-emote tab it adds the image to the emote pack instead.
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_V && (modifiers & 0x2) != 0) {
            // Text paste must stay on the EditBox path. Only try the AWT image
            // path when the GLFW clipboard has no text, so Ctrl+V text paste is
            // never delayed or disturbed by the background clipboard probe.
            boolean hasText = minecraft.keyboardHandler.getClipboard() != null
                && !minecraft.keyboardHandler.getClipboard().isEmpty();
            if (!hasText && emojiPanel.visible && emojiPanel.tab == 2) {
                addClipboardEmote();
            } else if (!hasText) {
                startUploadFromClipboard();
            }
        }
        // Settings menu / emoji panel gets ESC first
        if (settingsMenu.visible && keyCode == 256) {
            settingsMenu.resetClearArmed();
            beginPopupClose(s -> settingsCloseStart = s, () -> settingsMenu.visible = false);
            return true;
        }
        if (emojiPanel.visible && keyCode == 256) {
            beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
            return true;
        }
        if (quickChatPanel.visible && keyCode == 256) {
            beginPopupClose(s -> quickCloseStart = s, () -> {
                quickChatPanel.visible = false;
                quickChatInput.setVisible(false);
            });
            setFocused(input);
            return true;
        }
        if (searchPanel.visible && keyCode == 256) {
            closeSearchPanel();
            return true;
        }
        if (groupBrowser.visible && keyCode == 256) {
            closeGroupBrowser();
            return true;
        }

        // Search navigation
        if (searchPanel.visible && searchMatches.isEmpty() && (keyCode == 257 || keyCode == 335)) { closeSearchPanel(); return true; }
        if (searchPanel.visible && !searchMatches.isEmpty()) {
            if (keyCode == 265) { // Up
                searchMatchIdx = searchMatchIdx > 0 ? searchMatchIdx - 1 : searchMatches.size() - 1;
                searchHighlightIndex = searchMatches.get(searchMatchIdx);
                jumpToMessage(searchHighlightIndex);
                return true;
            }
            if (keyCode == 264) { // Down
                searchMatchIdx = searchMatchIdx < searchMatches.size() - 1 ? searchMatchIdx + 1 : 0;
                searchHighlightIndex = searchMatches.get(searchMatchIdx);
                jumpToMessage(searchHighlightIndex);
                return true;
            }
            if (keyCode == 257 || keyCode == 335) { // Enter
                closeSearchPanel();
                return true;
            }
        }

        if (sidebarSearchBox.isFocused()) {
            if (keyCode == 256 || keyCode == 257 || keyCode == 335) {
                sidebarSearchBox.setFocused(false);
                setFocused(input);
                return true;
            }
        }

        // @mention autocomplete keys
        if (showMentions) {
            if (keyCode == 258) { // Tab
                insertMention(mentionCandidates.get(mentionIdx));
                return true;
            }
            if (keyCode == 256) { // Esc
                showMentions = false;
                mentionNavigated = false;
                return true;
            }
            if (keyCode == 265) { // Up
                mentionIdx = mentionIdx > 0 ? mentionIdx - 1 : mentionCandidates.size() - 1;
                mentionNavigated = true;
                return true;
            }
            if (keyCode == 264) { // Down
                mentionIdx = mentionIdx < mentionCandidates.size() - 1 ? mentionIdx + 1 : 0;
                mentionNavigated = true;
                return true;
            }
            if (keyCode == 257 || keyCode == 335) { // Enter
                // Only apply the highlighted candidate when the player actually
                // navigated it (arrow keys); otherwise Enter just sends the text.
                if (mentionNavigated) {
                    insertMention(mentionCandidates.get(mentionIdx));
                    return true;
                }
            }
        }

        if (commandsActive() && suggestions != null && suggestions.keyPressed(keyCode, scanCode, modifiers))
            return true;
        if (keyCode == 256 && !choices.isEmpty()) { choices.clear(); return true; }
        if (keyCode == 256 && dismissDrawer()) return true;
        if (keyCode == 256 && replyTargetIndex >= 0) { clearReply(); return true; }
        if (keyCode == 256) { onClose(); return true; }
        if (groupCreateInput != null && groupCreateInput.isFocused() && (keyCode == 257 || keyCode == 335)) {
            String name = groupCreateInput.getValue().trim();
            if (!name.isEmpty()) {
                groupCreateInput.setValue("");
                com.niuqu.e33chat.packets.GroupActionPacket.send(
                    com.niuqu.e33chat.packets.GroupActionPacket.CREATE, name);
                // 与点击[创建]一致：切到新群页签并收起弹层
                switchTab(name);
                closeGroupBrowser();
            }
            return true;
        }
        if (quickChatInput.isFocused() && (keyCode == 257 || keyCode == 335)) {
            String text = quickChatInput.getValue().trim();
            if (!text.isEmpty()) {
                java.util.ArrayList<String> phrases = new java.util.ArrayList<>();
                phrases.addAll(ChatBubbleConfig.QUICK_CHAT_PHRASES.get());
                phrases.add(text);
                ChatBubbleConfig.QUICK_CHAT_PHRASES.set(phrases);
                quickChatInput.setValue("");
            }
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            if (suggestions != null) suggestions.hide();
            sendMessage();
            return true;
        }
        if (keyCode == 265 && this.getFocused() == input) { moveInHistory(-1); return true; }
        if (keyCode == 264 && this.getFocused() == input) { moveInHistory(1); return true; }

        // 不调 super.keyPressed（= ChatScreen，内部访问 package-private commandSuggestions = null → NPE）。
        // self 实现 Screen.keyPressed 等价分发：先给 focused widget（input EditBox 处理
        // backspace/删除/左右/Home/End/Ctrl+A/C/V/X），再 Tab/箭头焦点导航。
        if (this.getFocused() != null && this.getFocused().keyPressed(keyCode, scanCode, modifiers))
            return true;
        net.minecraft.client.gui.navigation.FocusNavigationEvent nav = switch (keyCode) {
            case 258 -> new net.minecraft.client.gui.navigation.FocusNavigationEvent.TabNavigation(!Screen.hasShiftDown());
            case 262 -> new net.minecraft.client.gui.navigation.FocusNavigationEvent.ArrowNavigation(net.minecraft.client.gui.navigation.ScreenDirection.RIGHT);
            case 263 -> new net.minecraft.client.gui.navigation.FocusNavigationEvent.ArrowNavigation(net.minecraft.client.gui.navigation.ScreenDirection.LEFT);
            case 264 -> new net.minecraft.client.gui.navigation.FocusNavigationEvent.ArrowNavigation(net.minecraft.client.gui.navigation.ScreenDirection.DOWN);
            case 265 -> new net.minecraft.client.gui.navigation.FocusNavigationEvent.ArrowNavigation(net.minecraft.client.gui.navigation.ScreenDirection.UP);
            default -> null;
        };
        if (nav != null) {
            net.minecraft.client.gui.ComponentPath path = super.nextFocusPath(nav);
            if (path == null && nav instanceof net.minecraft.client.gui.navigation.FocusNavigationEvent.TabNavigation) {
                // 1.20.1 的 Screen.clearFocus 是 private，self 等价：让当前焦点路径失焦。
                if (this.getFocused() != input) {
                    if (this.getCurrentFocusPath() != null) this.getCurrentFocusPath().applyFocus(false);
                    path = super.nextFocusPath(nav);
                }
            }
            if (path != null) this.changeFocus(path);
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (presetsOpen) return true;
        mouseX = painted.unzoomX(viewport.logical(mouseX));
        mouseY = painted.unzoomY(viewport.logical(mouseY));
        if (delta != 0 && textSelection.hasSelection()) {
            textSelection.clear();
        }
        int sidebarX = getSidebarScreenX();
        if ((sidebarOpen || sidebarAnimating)
            && mouseX >= sidebarX && mouseX < sidebarX + SIDEBAR_W) {
            sidebarScrollOffset = Mth.clamp(sidebarScrollOffset - (int)(delta * 20), 0, sidebarMaxScroll);
            return true;
        }
        if (groupBrowser.visible) {
            if (groupPose.visible() && groupBrowser.isClickOnPanel(groupPose.x(mouseX - painted.offset()), groupPose.y(mouseY)))
                groupBrowser.scroll(delta);
            return true;
        }
        if (emojiPanel.visible) {
            emojiPanel.handleScroll(delta, panelW, composerTop());
            return true;
        }
        if (quickChatPanel.visible) {
            quickChatPanel.handleScroll(delta, composerTop());
            return true;
        }
        if (searchPanel.visible && !searchMatches.isEmpty()) {
            searchMatchIdx = Mth.clamp(searchMatchIdx - (int) delta, 0, searchMatches.size() - 1);
            searchHighlightIndex = searchMatches.get(searchMatchIdx);
            jumpToMessage(searchHighlightIndex);
            return true;
        }
        if (showMentions && !mentionCandidates.isEmpty()) {
            mentionIdx = Mth.clamp(mentionIdx - (int) delta, 0, mentionCandidates.size() - 1);
            mentionNavigated = true;
            return true;
        }
        commandPointerX = (int) mouseX - (isPanelSliding() ? currentPanelOffset() : 0);
        commandPointerY = (int) mouseY;
        if (commandsActive() && suggestions != null && suggestions.mouseScrolled(delta))
            return true;
        scrollToBottom = false;
        lastScrollTime = net.minecraft.Util.getMillis();
        if (scrollbarDragging || delta == 0) return true;
        scrollAnimTo = (float) com.niuqu.e33chat.render.SmoothScrollPane.wheelTarget(
            scrollOffset, scrollAnimTo, scrollAnimActive, delta * 40, maxScroll);
        scrollAnimFrom = scrollOffset;
        scrollAnimStart = lastScrollTime;
        scrollAnimDuration = 120;
        scrollAnimActive = ChatBubbleConfig.ANIMATION_ENABLED.get();
        if (!scrollAnimActive) scrollOffset = Math.round(scrollAnimTo);
        return true;
    }

    private boolean overComposerPopup(double x, double y) {
        int top = composerTop();
        if (emojiPose.visible() && emojiPanel.contains(emojiPose.x(x), emojiPose.y(y), panelX, panelW, top)
                || settingsPose.visible() && settingsMenu.visible && ChatSettingsMenu.bounds(panelX, panelW, top).contains(settingsPose.x(x), settingsPose.y(y))
                || searchPose.visible() && searchPanel.isClickOnPanel((int) Math.floor(searchPose.x(x)), (int) Math.floor(searchPose.y(y)), panelX, panelW, top)
                || groupPose.visible() && groupBrowser.isClickOnPanel(groupPose.x(x), groupPose.y(y))) return true;
        if (!quickPose.visible() || !quickChatPanel.visible) return false;
        int rows = ComposerLayout.quickChatRows(ChatBubbleConfig.QUICK_CHAT_PHRASES.get().size(), top);
        return ChatQuickChatPanel.bounds(panelX, panelW, top, rows).contains(quickPose.x(x), quickPose.y(y));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        if (presetsOpen) {
            if (presetsClose != 0 || !presetsPose.visible()) return true;
            mouseX = presetsPose.x(mouseX);
            mouseY = presetsPose.y(mouseY);
            if (button == 0) for (var preset : ChatBubbleTheme.values()) {
                if (ComposerLayout.themeRow(height, preset).contains(mouseX, mouseY)) {
                    feedback.press(preset, net.minecraft.Util.getMillis());
                    applyPreset(preset);
                    break;
                }
            }
            closePresets();
            return true;
        }
        mouseX = painted.unzoomX(mouseX);
        mouseY = painted.unzoomY(mouseY);
        double origX = mouseX; // Editor widgets already carry the slide offset.
        if (isPanelSliding()) mouseX -= currentPanelOffset();
        // Sidebar clicks — route to sidebar for hit detection, Screen handles side effects
        int sidebarX = getSidebarScreenX();
        boolean overSidebar = (sidebarOpen || sidebarAnimating) && origX >= sidebarX && origX < sidebarX + SIDEBAR_W;
        if (origX >= sidebarX + SIDEBAR_W && dismissDrawer()) return true;
        if ((sidebarOpen || sidebarAnimating) && origX >= sidebarX && origX < sidebarX + ComposerLayout.RAIL) {
            if (button == 0) {
                if (ComposerLayout.themeButton(height).contains(origX - sidebarX, mouseY)) {
                    feedback.press("rail.theme", net.minecraft.Util.getMillis());
                    openPresets();
                    return true;
                }
                if (ComposerLayout.settings(height).contains(origX - sidebarX, mouseY)) {
                    minecraft.setScreen(new ChatBubbleConfigScreen(this));
                    return true;
                }
                if (ComposerLayout.railButton(height, 1).contains(origX - sidebarX, mouseY)) {
                    feedback.press("rail.search", net.minecraft.Util.getMillis());
                    settingsMenu.visible = false;
                    dismissDrawer();
                    if (searchPanel.visible) closeSearchPanel(); else executeMenuAction(0);
                    return true;
                }
                if (ComposerLayout.railButton(height, 0).contains(origX - sidebarX, mouseY)) {
                    feedback.press("rail.public_icon", net.minecraft.Util.getMillis());
                    switchConversation(null);
                }
            }
            return true;
        }
        sidebarX += ComposerLayout.RAIL;
        if (ChatSidebar.handleMouseClicked(origX, mouseY, whisperPartner, font,
                sidebarX, sidebarOpen || sidebarAnimating, sidebarSearchBox, sidebarScrollOffset)) {
            // Search box
            int searchY = ComposerLayout.SEARCH_Y;
            int searchH = SIDEBAR_SEARCH_H;
            if (mouseY >= searchY && mouseY < searchY + searchH) {
                boolean handled = sidebarSearchBox.mouseClicked(origX, mouseY, button);
                setFocused(sidebarSearchBox);
                input.setFocused(false);
                if (handled && button == 0) {
                    setDragging(true);
                    inputDragTarget = sidebarSearchBox;
                    inputDragAnchor = inputDragTarget.getCursorPosition();
                }
                return true;
            }
            if (sidebarSearchBox.isFocused()) {
                setFocused(input);
            }

            int y = searchY + searchH + ComposerLayout.ROW_GAP;
            if (mouseY >= y && mouseY < y + SIDEBAR_ITEM_H) {
                if (button == 0) feedback.holdConversation("public", whisperPartner == null);
                switchConversation(null);
                sidebarSearchBox.setValue("");
                setFocused(input);
                scrollToBottom = true;
                return true;
            }
            y += SIDEBAR_ITEM_H + ComposerLayout.ROW_GAP;
            if (minecraft.player != null && minecraft.player.connection != null) {
                var players = new ArrayList<>(minecraft.player.connection.getOnlinePlayers());
                String selfName = minecraft.player.getName().getString();
                String filter = sidebarSearchBox.getValue().toLowerCase().trim();
                if (mouseY < y || mouseY >= height) return true;
                int scrollY = y - sidebarScrollOffset;
                for (var info : players) {
                    String name = info.getProfile().getName();
                    if (name.equals(selfName)) continue;
                    if (ChatBubbleConfig.isSidebarHidden(name)) continue;
                    if (!filter.isEmpty() && !name.toLowerCase().contains(filter)) continue;
                    if (mouseY >= scrollY && mouseY < scrollY + SIDEBAR_ITEM_H) {
                        if (button == 0) feedback.holdConversation("player:" + name, name.equals(whisperPartner));
                        switchConversation(name);
                        ChatMessageStore.clearUnreadWhisper(name);
                        sidebarSearchBox.setValue("");
                        setFocused(input);
                        scrollToBottom = true;
                        return true;
                    }
                    scrollY += SIDEBAR_ITEM_H + ComposerLayout.ROW_GAP;
                }
            }
        }
        if (overSidebar) return true;

        boolean overPopup = overComposerPopup(mouseX, mouseY);
        if (button != 0 && overPopup) return true;
        if (!choices.isEmpty()) {
            int row = (int) Math.floor((messageBottom() - 1 - Math.floor(mouseY)) / 16);
            if (button == 0 && mouseX >= panelX + UiTokens.MD && mouseX < panelX + panelW - UiTokens.MD && row >= 0 && row < choices.size()) {
                var messages = ChatMessageStore.getMessages();
                for (int i = messages.size() - 1; i >= 0; i--) {
                    if (messages.get(i) == choices.get(row)) { chooseReply(i); break; }
                }
            }
            choices.clear();
            return true;
        }

        // @mention popup click
        if (showMentions && button == 0) {
            int popupX = ComposerLayout.popupLeft(panelX);
            int popupH = Math.min(mentionCandidates.size(), 8) * UiFeedback.MENU_ROW + UiTokens.SM;
            int popupY = ComposerLayout.popupTop(messageBottom(), popupH);
            if (popupY < msgTop) popupY = msgTop;
            int maxW = 60;
            for (String name : mentionCandidates)
                maxW = Math.max(maxW, UiLabel.bodyWidth(name));
            int popupW = ComposerLayout.popupWidth(maxW + UiTokens.FRAME, panelW);
            if (mouseX >= popupX && mouseX <= popupX + popupW && mouseY >= popupY && mouseY <= popupY + popupH) {
                int relY = (int) mouseY - popupY - UiTokens.XS;
                if (relY < 0 || relY >= popupH-UiTokens.SM) return true;
                int idx = relY / UiFeedback.MENU_ROW;
                int startIdx = Math.max(0, mentionIdx - Math.min(mentionCandidates.size(), 8) + 1);
                idx += startIdx;
                if (idx >= 0 && idx < mentionCandidates.size()) {
                    insertMention(mentionCandidates.get(idx));
                    return true;
                }
            }
        }

        // Context menu clicks must be handled before dismiss
        if (button == 0 && contextAvatarIndex >= 0) {
            handleAvatarContextClick((int) mouseX, (int) mouseY);
            return true;
        }
        if (contextAvatarIndex >= 0) { contextAvatarIndex = -1; return true; }

        if (button == 0 && contextMsgIndex >= 0) {
            handleContextClick((int) mouseX, (int) mouseY);
            return true;
        }
        if (contextMsgIndex >= 0) { contextMsgIndex = -1; return true; }

        // Notification bar clicks
        if (!overPopup && button == 0 && newMessageCount > 0) {
            if (mouseX >= notifCountLeft && mouseX <= notifCountRight
                && mouseY >= notifBarTextY && mouseY <= notifBarTextY + font.lineHeight) {
                scrollToBottom = true;
                newMessageCount = 0;
                hasNewMentionOrQuote = false;
                latestMentionIndex = -1;
                lastSeenMessageCount = ChatMessageStore.getMessages().size();
                return true;
            }
            if (hasNewMentionOrQuote && notifMentionLeft >= 0
                && mouseX >= notifMentionLeft && mouseX <= notifMentionRight
                && mouseY >= notifBarTextY && mouseY <= notifBarTextY + font.lineHeight) {
                jumpToMessage(latestMentionIndex);
                return true;
            }
        }

        // Reply bar cancel button
        if (button == 0 && replyTargetIndex >= 0 && isMouseOverReplyCancel(mouseX, mouseY)) {
            clearReply();
            return true;
        }

        // Scrollbar interaction
        if (!overPopup && button == 0 && maxScroll > 0) {
            if (textSelection.hasSelection()) textSelection.clear();
            int trackX = panelX + panelW - ComposerLayout.GUTTER - ChatScrollbar.WIDTH;
            int effBottom = messageBottom();
            if (mouseX >= trackX && mouseX < trackX + ChatScrollbar.WIDTH
                && mouseY >= messageTrackTop && mouseY < effBottom) {
                int trackH = effBottom - messageTrackTop;
                int thumbH = ChatScrollbar.thumbHeight(trackH, messageTotalH);
                int thumbY = ChatScrollbar.thumbY(messageTrackTop, trackH, thumbH, scrollOffset, maxScroll);

                scrollAnimActive = false;
                if (mouseY < thumbY) {
                    scrollOffset = Math.max(0, scrollOffset - trackH);
                } else if (mouseY >= thumbY + thumbH) {
                    scrollOffset = Math.min(maxScroll, scrollOffset + trackH);
                } else {
                    scrollbarDragging = true;
                    scrollbarDragStartY = (int) mouseY;
                    scrollbarDragStartOffset = scrollOffset;
                }
                scrollToBottom = false;
                return true;
            }
        }

        // TEMP DIAG (2.4.12, issue #8): the suggestion list does not respond to
        // mouse clicks for some users. Logs the click point and whether the list
        // consumed it, so one reproduction decides between "an earlier branch ate
        // the click" and "the hit rect does not match where it is drawn".
        if (suggestions != null && com.niuqu.e33chat.config.ChatBubbleConfig.DEBUG_LOG.get()) {
            int _sx = (int) mouseX, _sy = (int) mouseY;
            String _diag = "[e33chat] SuggClick screen | point=(" + _sx + "," + _sy + ")"
                + " button=" + button + " rawX=" + (int) origX
                + " inputX=" + inputX + " inputY=" + inputY
                + " panelOffset=" + currentPanelOffset() + " sliding=" + isPanelSliding();
            com.niuqu.e33chat.store.ChatMessageStore.debugLog(() -> _diag);
        }
        if (commandsActive() && suggestions != null && suggestions.mouseClicked((int) mouseX, (int) mouseY, button))
            return true;

        if (button == 0) {
            if (isMouseOverHamburger(mouseX, mouseY)) {
                feedback.press("menu", net.minecraft.Util.getMillis());
                if (!ChatBubbleConfig.ANIMATION_ENABLED.get()) {
                    sidebarOpen = !sidebarOpen;
                    if (ComposerLayout.fitsSidebar(width)) sidebarPreferred = sidebarOpen;
                    sidebarAnimating = false;
                    panelX = sidebarOpen && ComposerLayout.fitsSidebar(width) ? SIDEBAR_W : 0;
                    sidebarSearchBox.setX(ComposerLayout.RAIL + UiTokens.SECTION);
                    sidebarSearchBox.setVisible(sidebarOpen);
                    if (!sidebarOpen && sidebarSearchBox.isFocused()) setFocused(input);
                    rebuildLayout();
                } else if (sidebarAnimating) {
                    sidebarTargetOpen = !sidebarTargetOpen;
                    long elapsed = net.minecraft.Util.getMillis() - sidebarAnimStart;
                    float currentT = Mth.clamp((float) elapsed / ComposerLayout.SLIDE_MS, 0f, 1f);
                    sidebarAnimStart = net.minecraft.Util.getMillis() - (long)((1.0f - currentT) * ComposerLayout.SLIDE_MS);
                } else {
                    sidebarTargetOpen = !sidebarOpen;
                    sidebarAnimating = true;
                    sidebarAnimStart = net.minecraft.Util.getMillis();
                }
                return true;
            }
            if (ComposerLayout.close(panelX, panelW).contains(mouseX, mouseY)) {
                onClose();
                return true;
            }
            if (settingsMenu.visible) {
                if (settingsCloseStart != 0 || !settingsPose.visible()) return true;
                mouseX = settingsPose.x(mouseX);
                mouseY = settingsPose.y(mouseY);
                int action = settingsMenu.handleClick((int) mouseX, (int) mouseY, panelX, panelW, composerTop(), ICON_S, net.minecraft.Util.getMillis(), feedback);
                if (action == ChatSettingsMenu.ACTION_CLEAR_EMPTY) {
                    showToast("e33chat.toast.history_empty");
                } else if (action >= 0) {
                    executeMenuAction(action);
                }
                return true;
            }
            if (emojiPanel.visible) {
                if (emojiCloseStart != 0 || !emojiPose.visible()) return true;
                mouseX = emojiPose.x(mouseX);
                mouseY = emojiPose.y(mouseY);
                String emojiText = emojiPanel.handleClick((int) mouseX, (int) mouseY, font, c(), panelX, panelW, composerTop(), ICON_S, PAD);
                if (emojiText != null && !emojiText.isEmpty()) {
                    if (emojiText.startsWith("@EMOTE:")) {
                        java.io.File f = new java.io.File(emojiText.substring(7));
                        if (f.isFile()) {
                            beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                            uploadQueue.enqueue(new com.niuqu.e33chat.image.UploadQueue.UploadJob(f, null, null, true, null, currentDraft));
                        }
                    } else if (emojiText.startsWith("@EMOTE_DEL:")) {
                        java.io.File f = new java.io.File(emojiText.substring(11));
                        if (f.isFile()) EmoteStore.remove(f);
                    } else if (emojiText.equals("@EMOTE_ADD")) {
                        NativeFileDialog.pickImage(f -> {
                            if (f == null || !f.isFile()) return;
                            if (EmoteStore.isFull()) return;
                            if (EmoteStore.add(f)) emojiPanel.visible = true;
                        });
                    } else {
                        // insertText honors the cursor position and replaces any selection
                        input.insertText(emojiText);
                    }
                }
                return true;
            }
            if (quickChatPanel.visible) {
                if (quickCloseStart != 0 || !quickPose.visible()) return true;
                mouseX = quickPose.x(mouseX);
                mouseY = quickPose.y(mouseY);
                // 输入框聚焦不依赖 widget 点击命中链路（1.21.1/yarn TextFieldWidget 点击不自动聚焦）：
                // 直接几何判定命中就聚焦，覆盖所有情况
                if (ChatQuickChatPanel.isInsideInput((int) mouseX, (int) mouseY, panelX, panelW, composerTop(),
                        ChatBubbleConfig.QUICK_CHAT_PHRASES.get().size())) {
                    // 与 sidebar 搜索框聚焦同款（Fabric 实测需显式失焦主输入框，否则焦点链被 chatField 占用）
                    quickChatInput.setVisible(true);
                    setFocused(quickChatInput);
                    input.setFocused(false);
                    boolean handled = quickChatInput.mouseClicked(mouseX, mouseY, button);
                    if (handled && button == 0) {
                        setDragging(true);
                        inputDragTarget = quickChatInput;
                        inputDragAnchor = inputDragTarget.getCursorPosition();
                    }
                    return true;
                }
                int result = quickChatPanel.handleClick((int) mouseX, (int) mouseY, font, c(), panelX, panelW, composerTop(), quickChatInput);
                if (result >= 0) {
                    input.setValue(ChatBubbleConfig.QUICK_CHAT_PHRASES.get().get(result));
                    setFocused(input);
                } else if (result == -2) {
                    setFocused(quickChatInput);
                }
                return true;
            }
            if (searchPanel.visible) {
                if (searchCloseStart != 0 || !searchPose.visible()) return true;
                mouseX = searchPose.x(mouseX);
                mouseY = searchPose.y(mouseY);
                if (searchPanel.isClickOnPanel((int) mouseX, (int) mouseY, panelX, panelW, composerTop())) {
                    boolean handled = searchInput.mouseClicked(mouseX, mouseY, button);
                    setFocused(searchInput);
                    if (handled && button == 0) {
                        setDragging(true);
                        inputDragTarget = searchInput;
                        inputDragAnchor = inputDragTarget.getCursorPosition();
                    }
                    return true;
                }
                closeSearchPanel();
                return true;
            }
            if (groupBrowser.visible) {
                if (groupCloseStart != 0 || !groupPose.visible()) return true;
                mouseX = groupPose.x(mouseX);
                mouseY = groupPose.y(mouseY);
                if (groupBrowser.isClickOnPanel(mouseX, mouseY)) {
                    if (groupCreateInput.mouseClicked(mouseX, mouseY, button) || groupBrowser.overInput(mouseX, mouseY)) {
                        setFocused(groupCreateInput);
                        return true;
                    }
                    int act = groupBrowser.handleClick(mouseX, mouseY, font, panelX, panelW, composerTop(), groupCreateInput);
                    if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_OPEN) {
                        switchTab(groupBrowser.actionGroup);
                        closeGroupBrowser();
                    } else if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_JOIN) {
                        com.niuqu.e33chat.packets.GroupActionPacket.send(
                            com.niuqu.e33chat.packets.GroupActionPacket.JOIN, groupBrowser.actionGroup);
                        switchTab(groupBrowser.actionGroup);
                        closeGroupBrowser();
                    } else if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_LEAVE) {
                        com.niuqu.e33chat.packets.GroupActionPacket.send(
                            com.niuqu.e33chat.packets.GroupActionPacket.LEAVE, groupBrowser.actionGroup);
                    } else if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_CREATE) {
                        com.niuqu.e33chat.packets.GroupActionPacket.send(
                            com.niuqu.e33chat.packets.GroupActionPacket.CREATE, groupBrowser.actionGroup);
                        // 与加入一致：创建者直接切到新群页签并收起弹层，省一次手动点击
                        switchTab(groupBrowser.actionGroup);
                        closeGroupBrowser();
                    }
                    return true;
                }
                closeGroupBrowser();
                return true;
            }
            if (mouseY >= composerTop()) {
                if (handleIconClick((int) mouseX, (int) mouseY))
                    return true;
            }
        }

        if (button == 0) {
            TextSpan hit = findTextSpanAt(mouseX, mouseY);
            if (hit != null) {
                if (textSelection.hasSelection()) textSelection.clear();
                textSelection.begin(hit.messageIndex(), hit.lineIndex(), hit.kind(),
                    charAt(hit, mouseX));
                selectionStartX = mouseX;
                selectionStartY = mouseY;
                return true;
            }
            if (textSelection.hasSelection() || textSelection.isDragActive()) {
                textSelection.clear();
            }
        }

        if (button == 0) {
            net.minecraft.network.chat.Style style = getHoveredStyle(mouseX, mouseY);
            if (style != null && style.getClickEvent() != null) {
                net.minecraft.network.chat.ClickEvent click = style.getClickEvent();
                if (click.getAction() == net.minecraft.network.chat.ClickEvent.Action.SUGGEST_COMMAND) {
                    input.setValue(click.getValue());
                    return true;
                }
                if (click.getAction() == net.minecraft.network.chat.ClickEvent.Action.OPEN_FILE) {
                    java.io.File file = new java.io.File(click.getValue());
                    net.minecraft.Util.getPlatform().openFile(file);
                    return true;
                }
                if (click.getAction() == net.minecraft.network.chat.ClickEvent.Action.OPEN_URL) {
                    String clickUrl = click.getValue();
                    if (clickUrl != null && (clickUrl.startsWith("http://") || clickUrl.startsWith("https://"))) {
                        handleComponentClicked(style);
                    }
                    return true;
                }
                handleComponentClicked(style);
                return true;
            }
        }

        if (button == 0 && !groupBrowser.visible) {
            String hitTab = hitTestTabStrip(mouseX, mouseY);
            if (hitTab != null) {
                if (hitTab.equals("+")) {
                    if (settingsMenu.visible) beginPopupClose(s -> settingsCloseStart = s, () -> settingsMenu.visible = false);
                    if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                    if (searchPanel.visible) closeSearchPanel();
                    // 上一次关闭动画的时间戳必须清掉，否则 renderPopupWithAnim 会
                    // 认为「closeStart > openStart」而继续走关闭曲线。
                    groupCloseStart = 0;
                    groupBrowser.resetScroll();
                    groupBrowser.visible = true;
                    groupAnimStart = net.minecraft.Util.getMillis();
                    groupCreateInput.setValue("");
                    setFocused(groupCreateInput);
                } else {
                    switchTab(hitTab);
                }
                return true;
            }
        }

        if (button == 0 && visibleMessageAt(mouseX, mouseY)) {
            for (int[] r : bubbleRects) {
                ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(r[4]);
                if (msg == null || msg.isSystem() || !avatarVisibleAt(r[4])) continue;
                int avatarX = r[5], avatarY = r[6];
                if (mouseX >= avatarX && mouseX < avatarX + Appearance.avatarSize()
                    && mouseY >= avatarY && mouseY < avatarY + Appearance.avatarSize()) {
                    String mentionName = (msg.rawPlayerName() != null && !msg.rawPlayerName().isEmpty())
                        ? msg.rawPlayerName() : msg.senderName().getString();
                    String mention = "@" + mentionName + " ";
                    input.setValue(input.getValue() + mention);
                    input.moveCursorToEnd();
                    return true;
                }
            }
        }

        if (button == 1 && visibleMessageAt(mouseX, mouseY)) {
            for (int[] r : bubbleRects) {
                ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(r[4]);
                if (msg == null || msg.isSystem() || msg.isOwn()) continue;
                if (msg.rawPlayerName() == null || msg.rawPlayerName().isEmpty()) continue;
                if (!avatarVisibleAt(r[4])) continue;
                int avatarX = r[5], avatarY = r[6];
                if (mouseX >= avatarX && mouseX < avatarX + Appearance.avatarSize()
                    && mouseY >= avatarY && mouseY < avatarY + Appearance.avatarSize()) {
                    contextAvatarIndex = r[4];
                    contextAvatarX = (int) mouseX;
                    contextAvatarY = (int) mouseY;
                    return true;
                }
            }
        }

        if (button == 1 && visibleMessageAt(mouseX, mouseY)) {
            for (int[] r : bubbleRects) {
                if (mouseX >= r[0] && mouseX <= r[0] + r[2]
                    && mouseY >= r[1] && mouseY <= r[1] + r[3]) {
                    contextMsgIndex = r[4];
                    contextX = (int) mouseX;
                    contextY = (int) mouseY;
                    return true;
                }
            }
        }
        var clickedLine = editorLine();
        boolean inputHandled = button == 0 && composer().editor().contains(mouseX, mouseY)
                && this.input.mouseClicked(Math.max(input.getX(), Math.min(origX, input.getX() + input.getWidth() - 1)), input.getY(), button);
        if (inputHandled) {
            feedback.press("editor", net.minecraft.Util.getMillis());
            setFocused(this.input);
            // We bypass Screen.mouseClicked -> super.mouseClicked, so the container
            // drag state is never set automatically. Without it, mouseDragged won't
            // reach the EditBox and text selection (needed for Ctrl+C) is broken.
            if (button == 0) {
                setDragging(true);
                if (clickedLine != null) placeEditorCursor(clickedLine, origX, false);
                inputDragTarget = this.input;
                inputDragAnchor = inputDragTarget.getCursorPosition();
            }
        }
        return inputHandled;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseX = painted.unzoomX(viewport.logical(mouseX));
        mouseY = painted.unzoomY(viewport.logical(mouseY));
        dragX = viewport.logical(dragX) / painted.scale();
        dragY = viewport.logical(dragY) / painted.scale();
        if (textSelection.isDragActive()) {
            double mx = mouseX;
            if (isPanelSliding()) mx -= currentPanelOffset();
            TextSpan hit = findTextSpanAt(mx, mouseY);
            if (hit == null) {
                textSelection.markMoved();
                hit = findNearestTextSpan(mx, mouseY);
            } else if (Math.abs(mx - selectionStartX) + Math.abs(mouseY - selectionStartY) > 3.0) {
                textSelection.markMoved();
            }
            if (hit != null) {
                textSelection.update(hit.messageIndex(), hit.lineIndex(), hit.kind(), charAt(hit, mx));
            }
            autoScrollSelection(mouseY);
            return true;
        }
        if (scrollbarDragging && maxScroll > 0) {
            if (textSelection.hasSelection()) textSelection.clear();
            lastScrollTime = net.minecraft.Util.getMillis();
            int effBottom = messageBottom();
            int trackH = effBottom - messageTrackTop;
            int thumbH = ChatScrollbar.thumbHeight(trackH, messageTotalH);
            int travelRange = trackH - thumbH;
            if (travelRange > 0) {
                int dy = (int) mouseY - scrollbarDragStartY;
                scrollOffset = Math.max(0, Math.min(maxScroll, scrollbarDragStartOffset
                    + Math.round(dy * (float) maxScroll / travelRange)));
            }
            return true;
        }
        if (inputDragTarget != null && button == 0) {
            double mx = mouseX;
            if (inputDragTarget == quickChatInput || inputDragTarget == searchInput) {
                var pose = inputDragTarget == quickChatInput ? quickPose : searchPose;
                mx = pose.x(mx - painted.offset());
                mouseY = pose.y(mouseY);
            }
            suppressInputChange = true;
            try {
                var dragLine = inputDragTarget == input ? editorLine() : null;
                if (dragLine != null) placeEditorCursor(dragLine, mx, true);
                else inputDragTarget.onClick(mx, mouseY);
                inputDragTarget.setHighlightPos(inputDragAnchor);
            } finally {
                suppressInputChange = false;
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) feedback.releaseConversation();
        mouseX = painted.unzoomX(viewport.logical(mouseX));
        mouseY = painted.unzoomY(viewport.logical(mouseY));
        if (textSelection.isDragActive()) {
            textSelection.endDrag();
            if (!textSelection.didMove()) {
                double mx = mouseX;
                if (isPanelSliding()) mx -= currentPanelOffset();
                var hit = findTextSpanAt(mx, mouseY);
                var style = getHoveredStyle(mx, mouseY);
                if (style != null && style.getClickEvent() != null) executeClickAction(mx, mouseY);
                else if (hit != null && mouseY < messageBottom()) chooseReply(hit.messageIndex());
                textSelection.clear();
            }
            return true;
        }
        if (inputDragTarget != null) {
            inputDragTarget = null;
            inputDragAnchor = -1;
        }
        if (scrollbarDragging) {
            scrollbarDragging = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }


    private boolean commandsActive() {
        return !presetsOpen && getFocused() == input && !groupBrowser.visible && !quickChatPanel.visible
            && !searchPanel.visible && !settingsMenu.visible && !emojiPanel.visible && !showMentions;
    }

    private int commandPointerX, commandPointerY;
    public boolean commandScrollInside(com.niuqu.e33chat.render.CommandPanel panel) {
        return panel.contains(commandPointerX, commandPointerY);
    }

    public ComposerLayout composer() {
        return new ComposerLayout(panelX, composerTop(), panelW, replyTargetIndex >= 0);
    }

    private int composerTop() {
        return barTop - (replyTargetIndex >= 0 ? ComposerLayout.CHIP : 0);
    }

    private boolean handleIconClick(int mx, int my) {
        var layout = composer();
        for (var tool : ComposerLayout.Tool.values()) {
            if (layout.tool(tool).contains(mx, my)) feedback.press(tool, net.minecraft.Util.getMillis());
        }
        if (layout.tool(ComposerLayout.Tool.MORE).contains(mx, my)) {
            if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
            if (searchPanel.visible) closeSearchPanel();
            boolean opening = !settingsMenu.visible;
            if (opening) {
                settingsCloseStart = 0;
                settingsMenu.visible = true;
                settingsAnimStart = net.minecraft.Util.getMillis();
            } else {
                beginPopupClose(s -> settingsCloseStart = s, () -> settingsMenu.visible = false);
            }
            return true;
        }
        // Emoji icon — toggle emoji panel
        if (layout.tool(ComposerLayout.Tool.EMOJI).contains(mx, my)) {
            if (settingsMenu.visible) beginPopupClose(s -> settingsCloseStart = s, () -> settingsMenu.visible = false);
            if (searchPanel.visible) closeSearchPanel();
            boolean opening = !emojiPanel.visible;
            if (opening) {
                emojiPanel.visible = true;
                emojiAnimStart = net.minecraft.Util.getMillis();
                showMentions = false;
                emojiPanel.scroll = 0;
            } else {
                beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
            }
            return true;
        }

        // Send icon (right)
        if (layout.send().contains(mx, my)) {
            feedback.press("send", net.minecraft.Util.getMillis());
            sendMessage();
            return true;
        }
        return false;
    }


    // ---- Local image upload (2.3.11) ----

    /** OS file drag onto the window (vanilla drop hook): upload the first image dropped. */
    @Override
    public void onFilesDrop(java.util.List<java.nio.file.Path> paths) {
        com.mojang.logging.LogUtils.getLogger().info("[e33chat] filesDrop {} paths | emojiTab={}",
            paths.size(), emojiPanel.visible && emojiPanel.tab == 2);
        // Emote tab open: dropping adds to the pack instead of uploading.
        if (emojiPanel.visible && emojiPanel.tab == 2) {
            for (java.nio.file.Path p : paths) {
                java.io.File f = p.toFile();
                if (f.isFile() && EmoteStore.isImageFile(f)) {
                    EmoteStore.add(f);
                    break;
                }
            }
            return;
        }
        for (java.nio.file.Path p : paths) {
            String l = p.getFileName().toString().toLowerCase();
            if (l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg")
                    || l.endsWith(".gif") || l.endsWith(".bmp")) {
                uploadQueue.enqueue(new com.niuqu.e33chat.image.UploadQueue.UploadJob(p.toFile(), null, null, false, null, currentDraft));
                // The OS drop can steal window focus; give it back to the chat input
                // so typing keeps working right after a drag.
                Minecraft.getInstance().execute(() -> setFocused(input));
                return;
            }
        }
    }

    private void addClipboardEmote() {
        com.niuqu.e33chat.image.ImageLoader.executor().execute(() -> {
            LocalImageSource.PreparedImage prep = readClipboard();
            if (prep == null) return; // no image in clipboard
            minecraft.execute(() -> EmoteStore.addBytes(prep.bytes(), "paste_" + System.currentTimeMillis() + ".png"));
        });
    }

    private void startUploadFromClipboard() {
        String conversation = currentDraft;
        com.niuqu.e33chat.image.ImageLoader.executor().execute(() -> {
            LocalImageSource.PreparedImage prep = readClipboard();
            if (prep == null) return; // no image in clipboard — let vanilla paste text
            minecraft.execute(() -> uploadQueue.enqueue(new com.niuqu.e33chat.image.UploadQueue.UploadJob(null, prep.bytes(), "clipboard", false, null, conversation)));
        });
    }

    private static LocalImageSource.PreparedImage readClipboard() {
        try {
            return LocalImageSource.fromClipboard();
        } catch (Throwable t) {
            return null;
        }
    }

    private void handleContextClick(int mx, int my) {
        int menuH = ChatContextMenus.CTX_ITEM_H * 2 + UiTokens.MESSAGE_MENU_GAP;
        int menuX = ChatContextMenus.menuX(contextX, panelX, panelW);
        int menuY = ComposerLayout.menuTop(contextY, menuH, msgTop, height);

        if (ChatContextMenus.isOverItem(mx, my, menuX, menuY, ChatContextMenus.CTX_ITEM_H)) {
            ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextMsgIndex);
            if (msg != null) {
                minecraft.keyboardHandler.setClipboard(msg.content().getString());
                showToast("e33chat.toast.copied");
            }
        } else if (ChatContextMenus.isOverItem(mx, my, menuX,
            menuY + ChatContextMenus.CTX_ITEM_H + UiTokens.MESSAGE_MENU_GAP, ChatContextMenus.CTX_ITEM_H)) {
            chooseReply(contextMsgIndex);
        }
        contextMsgIndex = -1;
    }

    private void handleAvatarContextClick(int mx, int my) {
        int menuH = ChatContextMenus.CTX_ITEM_H * 4 + 3 * UiTokens.AVATAR_MENU_GAP;
        int menuX = ChatContextMenus.menuX(contextAvatarX, panelX, panelW);
        int menuY = ComposerLayout.menuTop(contextAvatarY, menuH, msgTop, height);

        ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextAvatarIndex);
        String name = msg != null ? msg.rawPlayerName() : null;
        if (name == null || name.isEmpty()) { contextAvatarIndex = -1; return; }

        if (ChatContextMenus.isOverItem(mx, my, menuX, menuY, ChatContextMenus.CTX_ITEM_H)) {
            minecraft.player.connection.sendCommand((ChatMessageStore.useTpa() ? "tpa " : "tp ") + name);
        } else if (ChatContextMenus.isOverItem(mx, my, menuX,
            menuY + ChatContextMenus.CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP, ChatContextMenus.CTX_ITEM_H)) {
            openWhisper(name);
        } else if (ChatContextMenus.isOverItem(mx, my, menuX,
            menuY + ChatContextMenus.CTX_ITEM_H * 2 + 2 * UiTokens.AVATAR_MENU_GAP, ChatContextMenus.CTX_ITEM_H)) {
            toggleBlockedPlayer();
        } else if (ChatContextMenus.isOverItem(mx, my, menuX,
            menuY + ChatContextMenus.CTX_ITEM_H * 3 + 3 * UiTokens.AVATAR_MENU_GAP, ChatContextMenus.CTX_ITEM_H)) {
            // 2.4.10 玩家资料卡：关闭菜单后叠加打开（parent 回聊天界面）
            minecraft.setScreen(new com.niuqu.e33chat.ui.PlayerProfileScreen(this, name));
        }
        contextAvatarIndex = -1;
    }

    // 屏蔽/取消屏蔽右键菜单目标玩家：名单即时生效 + 从消息列表清掉历史 +
    // 立即写盘（set() 只改内存，参考 doClose 的 saveClientConfig 约定）
    private void toggleBlockedPlayer() {
        ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextAvatarIndex);
        if (msg == null) return;
        String name = msg.rawPlayerName();
        if (name == null || name.isEmpty()) {
            name = msg.senderName() != null ? msg.senderName().getString() : null;
        }
        if (name == null || name.isEmpty()) return;
        final String target = name;

        List<String> blocked = new ArrayList<>(ChatBubbleConfig.BLOCKED_PLAYERS.get());
        boolean nowBlocked = BlockList.isPlayerBlocked(
            msg.rawPlayerName(), msg.senderName(), blocked);
        if (nowBlocked) {
            blocked.removeIf(b -> b != null && b.trim().equalsIgnoreCase(target));
        } else {
            blocked.add(target.trim());
        }
        ChatBubbleConfig.BLOCKED_PLAYERS.set(blocked);
        ChatMessageStore.purgeBlocked(blocked);
        com.niuqu.e33chat.ChatBubbleMod.saveClientConfig();
        ChatMessageStore.debugLog(() -> "[e33chat] Block list updated | name='" + target + "' | blocked=" + nowBlocked);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var glassBefore = com.niuqu.e33chat.config.ChatBubbleConfig.GLASS_MODE.get().enter();
        var previous = viewport.enter();
        g.pose().pushPose();
        try {
            g.pose().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY), partialTick);
        } finally {
            g.pose().popPose();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }

    private UiViewport viewport;

    @Override public boolean charTyped(char ch, int modifiers) {
        return presetsOpen || super.charTyped(ch, modifiers);
    }

    private void renderInterface(GuiGraphics g, int pointerX, int pointerY, float partialTick) {
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        updatePopupPoses();
        tickSidebarAnimation();

        float anim = getAnimProgress();
        AnimationStyle pstyle = ChatBubbleConfig.PANEL_ANIM_STYLE.get();
        var glass = GlassMode.current();
        float opacity = ChatBubbleConfig.PANEL_OPACITY.get() / 100f;
        float panelOpacity = opacity * anim * glass.canvas;
        // Blur once; the title and conversation both start at the moving dock edge.
        int panelOffset = pstyle == AnimationStyle.SLIDE ? ComposerLayout.panelOffset(panelX + panelW, anim) : 0;
        boolean zoom = (pstyle == AnimationStyle.ZOOM) && anim < 1f;
        float panelScale = 1f;
        if (zoom) panelScale = 0.8f + 0.2f * Animation.easeOutBack(anim);
        painted = new ComposerLayout.PanelPose(panelOffset, panelScale, (panelX + panelW) / 2f, height / 2f);
        int screenX = presetsOpen ? -10000 : (int) Math.floor(painted.unzoomX(pointerX));
        int mouseY = presetsOpen ? -10000 : (int) Math.floor(painted.unzoomY(pointerY));
        paintedSidebarX = sidebarOffset(panelOffset);
        boolean sidebarHot = (sidebarOpen || sidebarAnimating) && screenX >= paintedSidebarX && screenX < paintedSidebarX + SIDEBAR_W;
        int mouseX = sidebarHot ? -10000 : screenX - panelOffset;

        // Panel background blur — copy region from main FB, multi-pass downscale blur,
        // write result back to panel region. No shader → Oculus/Embeddium compatible.
        // 区域坐标必须与 PANEL_BG 完全一致（含 panelOffset），否则：
        // 1) 面板滑入/滑出动画中 blur 区不随面板移动（原地生成/消失）
        // 2) blur 左缘与内容（汉堡图标等，在 translate 内）错位 → 边缘被切开
        if (ChatBubbleConfig.BLUR_ENABLED.get() && (panelOpacity < 0.999f || sidebarOpen || sidebarAnimating) && !zoom) {
            // One backdrop pass: never blur chat text beneath the sliding sidebar.
            int visibleWidth = panelOffset + panelX + panelW;
            if (visibleWidth > 0) BlurRenderer.blurPanel(visibleWidth, height);
        }

        // Panel contents slide in from left (or zoom in around center)
        g.pose().pushPose();
        g.pose().translate(panelOffset, 0, 0);
        if (zoom) {
            float cx = (panelX + panelW) / 2f;
            g.pose().translate(cx, height / 2f, 0);
            g.pose().scale(panelScale, panelScale, 1f);
            g.pose().translate(-cx, -height / 2f, 0);
        }

        // Panel background overlay — semi-transparent tint on top of blurred/clear world.
        // Paint the dock and header once, so their shared corner never blends twice.
        float sideAlpha = pstyle == AnimationStyle.FADE || zoom ? anim : 1f;
        boolean docked = ComposerLayout.fitsSidebar(width) && (sidebarOpen || sidebarAnimating);
        int shellLeft = docked ? paintedSidebarX - panelOffset + ComposerLayout.RAIL : panelX;
        RoundRectRenderer.rect(g, shellLeft, 0, panelX + panelW, height,
                ChatBubbleTheme.alphaBlend(c().sidebarBg(), Math.round(glass.chromeAlpha(UiFeedback.SIDEBAR_ALPHA) * sideAlpha)));
        var body = composer().conversation();
        com.niuqu.e33chat.render.PanelBackground.ensureLoaded();
        ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.PANEL_BG),
                body.x(), body.y(), body.w(), body.h(), glass.conversationLayer(opacity) * anim);
        int left = docked ? shellLeft - ComposerLayout.RAIL : panelX;
        if (docked) RoundRectRenderer.fill(g, left, 0, shellLeft, height, 0,
                ChatBubbleTheme.alphaBlend(c().railBg(), (int)(255 * glass.rail * sideAlpha)));
        float wallpaperAlpha = sideAlpha * ChatBubbleConfig.PANEL_BG_OPACITY.get() / 100f;
        com.niuqu.e33chat.render.PanelBackground.draw(g, left, 0, panelX + panelW - left, height, wallpaperAlpha);

        renderTitleBar(g, mouseX, mouseY);
        refreshConversation();
        boolean covered = overComposerPopup(mouseX, mouseY) || contextMsgIndex >= 0 || contextAvatarIndex >= 0
                || showMentions || !choices.isEmpty()
                || sidebarHot;
        renderMessages(g, covered ? -10000 : mouseX, covered ? -10000 : mouseY);
        net.minecraft.network.chat.Style hovered = covered ? null : getHoveredStyle(mouseX, mouseY);
        if (hovered != null && hovered.getHoverEvent() != null) {
            var event = hovered.getHoverEvent();
            var text = event.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT);
            var item = event.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM);
            var entity = event.getValue(net.minecraft.network.chat.HoverEvent.Action.SHOW_ENTITY);
            var client = Minecraft.getInstance();
            java.util.List<net.minecraft.util.FormattedCharSequence> content = java.util.List.of();
            if (text != null) content = java.util.List.of(text.getVisualOrderText());
            else if (item != null) content = net.minecraft.client.gui.screens.Screen.getTooltipFromItem(client, item.getItemStack())
                .stream().map(t -> t.getVisualOrderText()).toList();
            else if (entity != null && client.options.advancedItemTooltips) content = entity.getTooltipLines()
                .stream().map(t -> t.getVisualOrderText()).toList();
            UiLabel.tooltip(g, content, mouseX+UiTokens.MD, mouseY-UiTokens.MD, 0, width);
        }
        g.pose().translate(0, 0, 50);
        renderNotificationBar(g, covered ? -10000 : mouseX, covered ? -10000 : mouseY);
        renderContextMenu(g, mouseX, mouseY);
        renderAvatarContextMenu(g, mouseX, mouseY);
        renderToast(g);
        renderBottomBar(g, mouseX, mouseY);
        renderChoices(g, mouseX, mouseY);
        renderMentionPopup(g, mouseX, mouseY);
        // Composer popups sit above messages but below the narrow-screen drawer (z=100).
        g.pose().pushPose();
        g.pose().translate(0, 0, 25);
        if (settingsMenu.visible) renderPopupWithAnim(g, settingsPose, mouseX, mouseY, (a, px, py) -> settingsMenu.render(g, px, py, font, c(), panelX, panelW, composerTop(), ChatBubbleScreen::iconTex, a, feedback));
        if (emojiPanel.visible) renderPopupWithAnim(g, emojiPose, mouseX, mouseY, (a, px, py) -> emojiPanel.render(g, px, py, font, c(), panelX, panelW, composerTop(), ICON_S, PAD, a));
        if (commandsActive() && suggestions != null) {
            RoundRectRenderer.clip(g, panelX, 0, panelX + panelW, height);
            if (!suggestions.renderSuggestions(g, mouseX, mouseY)) {
                var usage = ((com.niuqu.e33chat.mixin.CommandUsageAccessor) suggestions).e33chat$usage();
                UiLabel.tooltip(g, usage, composer().x(), composer().top()-UiTokens.SM, panelX, panelX+panelW);
            }
            g.disableScissor();
        }
        if (quickChatPanel.visible) renderPopupWithAnim(g, quickPose, mouseX, mouseY, (a, px, py) -> {
            quickChatPanel.render(g, px, py, font, c(), panelX, panelW, composerTop(), quickChatInput, a);
            if (quickChatPanel.visible && quickChatInput != null) quickChatInput.renderPopup(g, px, py, a, partialTick);
        });
        if (searchPanel.visible) renderPopupWithAnim(g, searchPose, mouseX, mouseY, (a, px, py) -> {
            searchPanel.render(g, px, py, font, c(), panelX, panelW, composerTop(), searchInput, searchMatches, searchMatchIdx, a);
            if (searchPanel.visible && searchInput != null) searchInput.renderPopup(g, px, py, a, partialTick);
        });
        if (groupBrowser.visible) renderPopupWithAnim(g, groupPose, mouseX, mouseY, (a, px, py) -> {
            groupBrowser.render(g, px, py, font, c(), panelX, panelW, composerTop(), groupCreateInput, a);
            if (groupBrowser.visible && groupCreateInput != null) groupCreateInput.renderPopup(g, px, py, a, partialTick);
        });
        g.pose().popPose();

        g.pose().popPose();

        // Sidebar on top of chat panel, with its own slide animation.
        // When closing, sidebar follows the chat panel's close animation.
        g.pose().pushPose();
        if (zoom) {
            g.pose().translate(painted.centerX(), painted.centerY(), 0);
            g.pose().scale(panelScale, panelScale, 1f);
            g.pose().translate(-painted.centerX(), -painted.centerY(), 0);
        }
        input.setX(inputX + panelOffset);
        g.pose().translate(0, 0, 55);
        drawEditor(g);
        g.pose().popPose();

        if (sidebarOpen || sidebarAnimating) {
            g.pose().pushPose();
            // ZOOM: the sidebar scales with the panel around the panel center
            if (zoom) {
                float cx = (panelX + panelW) / 2f;
                g.pose().translate(cx, height / 2f, 0);
                g.pose().scale(panelScale, panelScale, 1f);
                g.pose().translate(-cx, -height / 2f, 0);
            }
            int sidebarOffset = paintedSidebarX;
            g.pose().translate(sidebarOffset, 0, 100);
            // Per-element alpha (vanilla blit ignores setShaderColor; the sidebar
            // fades its own textures through ChatSidebar's alpha path)
            // Dock toggles only translate. A whole-screen fade still affects both surfaces.
            if (!docked) {
                // A narrow drawer owns its backdrop while covering the conversation.
                RoundRectRenderer.fill(g, 0, 0, ComposerLayout.RAIL, height, 0,
                        ChatBubbleTheme.alphaBlend(c().railBg(), (int)(255 * glass.rail * sideAlpha)));
                RoundRectRenderer.rect(g, ComposerLayout.RAIL, 0, SIDEBAR_W, height,
                        ChatBubbleTheme.alphaBlend(c().sidebarBg(), Math.round(glass.chromeAlpha(UiFeedback.SIDEBAR_ALPHA) * sideAlpha)));
                com.niuqu.e33chat.render.PanelBackground.draw(g, 0, 0, SIDEBAR_W, height, wallpaperAlpha);
            }
            renderRail(g, screenX - sidebarOffset, mouseY, sideAlpha);
            g.pose().translate(ComposerLayout.RAIL, 0, 0);
            renderSidebar(g, screenX - sidebarOffset - ComposerLayout.RAIL, mouseY, sideAlpha);
            g.pose().popPose();
            sidebarSearchBox.setX(ComposerLayout.RAIL + UiTokens.SECTION + sidebarOffset);
        }

        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        g.pose().pushPose();
        if (zoom) {
            g.pose().translate(painted.centerX(), painted.centerY(), 0);
            g.pose().scale(panelScale, panelScale, 1f);
            g.pose().translate(-painted.centerX(), -painted.centerY(), 0);
        }
        // 不调 super.render（ChatScreen.render 访问 package-private commandSuggestions，
        // 跨包无法初始化）；复制 Screen.render 的 widgets 遍历渲染
        for (net.minecraft.client.gui.components.Renderable w : this.renderables) {
            if (w == quickChatInput || w == searchInput || w == groupCreateInput) continue;
            if (w == input) continue;
            w.render(g, screenX, mouseY, partialTick);
        }
        g.pose().popPose();



        com.niuqu.e33chat.chat.notification.MentionNotificationBanner.INSTANCE.render(g,
            width, height);

        if (presetsOpen) renderPopupWithAnim(g, presetsPose, pointerX, pointerY, (a, px, py) -> renderPresets(g, px, py, a));
        g.pose().popPose();
    }

    private void renderTitleBar(GuiGraphics g, int mouseX, int mouseY) {
        // 上下栏背景只跟开合动画（fade 终点 1.0 不透明），不乘 PANEL_OPACITY（2.3.7 起永久半透明回归）
        float barAlpha = getBarAlpha();
        ChatBars.renderTitleBar(g, font, mouseX, mouseY, c(), panelX, panelW,
            getDisplayTitle(), com.niuqu.e33chat.render.ChatClock.time(LocalTime.now(), ChatBubbleConfig.TWELVE_HOUR.get()),
            com.niuqu.e33chat.chat.notification.MentionNotificationBanner.INSTANCE.header(this, width, 0).clockSpace(),
            iconTex("menu"), barAlpha, getAnimProgress(), feedback);
    }

    private boolean isMouseOverHamburger(double mx, double my) {
        return ComposerLayout.menu(panelX).contains(mx, my);
    }

    // ==== 群组页签条（2.4.10）====

    private static final int TAB_H = 16;

    /** 页签显示条件：非私聊视图 + 服务器群组功能在线（GroupListPacket 已到达）+ 非单人。 */
    private boolean tabsVisible() {
        return whisperPartner == null
            && com.niuqu.e33chat.chat.GroupChannelState.supported()
            && !minecraft.isSingleplayer();
    }

    /** 页签布局：全部 / 世界 / 系统 / 我的群组们 / [+]。返回 {x, w, 标签} 三元组列表。 */
    private List<Object[]> tabLayout() {
        List<Object[]> tabs = new ArrayList<>();
        int[] cx = {panelX + ComposerLayout.GUTTER + UiTokens.SM};
        java.util.function.BiConsumer<String, String> add = (label, tab) -> {
            int w = UiLabel.bodyWidth(label) + 2 * UiTokens.MD;
            tabs.add(new Object[]{cx[0], w, tab, label});
            cx[0] += w + UiTokens.SM;
        };
        add.accept(Component.translatable("e33chat.group.tab_all").getString(),
            com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL);
        add.accept(Component.translatable("e33chat.group.tab_world").getString(),
            com.niuqu.e33chat.chat.GroupChannelState.TAB_WORLD);
        add.accept(Component.translatable("e33chat.group.tab_system").getString(),
            com.niuqu.e33chat.chat.GroupChannelState.TAB_SYSTEM);
        for (String g : com.niuqu.e33chat.chat.GroupChannelState.myGroups) add.accept(g, g);
        tabs.add(new Object[]{cx[0], TAB_H - UiTokens.XS, "+", "+"});
        return tabs;
    }

    private void renderTabStrip(GuiGraphics g, int mouseX, int mouseY, int tabY) {
        String active = com.niuqu.e33chat.chat.GroupChannelState.active();
        float alpha = getAnimProgress();
        for (Object[] t : tabLayout()) {
            int tx = (Integer) t[0], tw = (Integer) t[1];
            String tab = (String) t[2], label = (String) t[3];
            boolean sel = label.equals("+") ? groupBrowser.visible : tab.equals(active);
            boolean hov = mouseX >= tx && mouseX <= tx + tw && mouseY >= tabY && mouseY <= tabY + TAB_H;
            float level = feedback.level("group.tab." + tab, UiFeedback.Family.ROW, hov, false);
            int bg = sel ? c().navigation(true, level, 1f)
                : UiFeedback.tint(c().popupBg(), c().sidebarItemHover(), level);
            com.niuqu.e33chat.render.RoundRectRenderer.inset(g, tx, tabY, tx + tw, tabY + TAB_H, UiTokens.CONTROL_RADIUS,
                ChatBubbleTheme.alphaBlend(bg, (int) (255 * alpha)));
            int color = ChatBubbleTheme.alphaBlend(
                sel ? c().textPrimary() : c().textSecondary(), (int) (255 * alpha));
            if (label.equals("+")) {
                int mid = tx + tw/2, cy = tabY + TAB_H/2;
                RoundRectRenderer.fill(g, mid-UiTokens.COMPACT, cy-UiTokens.COMPACT, mid+UiTokens.COMPACT, cy+UiTokens.COMPACT, -SvgIcons.id("plus"), color);
            } else {
                UiLabel.centered(g, label, DesktopLabels.Style.BODY, tx+tw/2, tabY+TAB_H/2, tw-UiTokens.SM, color);
            }
        }
    }

    /** 命中页签：返回 tab id（TAB_ALL / TAB_* / 群名）或 "+"；未命中返回 null。 */
    private String hitTestTabStrip(double mouseX, double mouseY) {
        if (!tabsVisible()) return null;
        int tabY = msgTop;
        if (mouseY < tabY || mouseY > tabY + TAB_H) return null;
        for (Object[] t : tabLayout()) {
            int tx = (Integer) t[0], tw = (Integer) t[1];
            if (mouseX >= tx && mouseX <= tx + tw) return (String) t[2];
        }
        return null;
    }

    private void closeGroupBrowser() {
        beginPopupClose(s -> groupCloseStart = s, this::hideGroupBrowser);
        setFocused(input);
    }

    /** 群组弹层真正隐藏：关闭动画到期后由 tick 调用，动画关闭时立即调用。 */
    private void hideGroupBrowser() {
        groupCloseStart = 0;
        groupBrowser.visible = false;
        if (groupCreateInput != null) groupCreateInput.setVisible(false);
    }

    private void renderMessages(GuiGraphics g, int mouseX, int mouseY) {
        // Once per frame: refresh on a layout-key change. Then drop only entries
        // for messages that left the store (world switch, history clear, cap
        // truncation) — retaining the live ones keeps the trim from forcing a full
        // re-measure.
        ensureHeightCache();
        if (msgHeightCache.size() > ChatMessageStore.size() * 2 + 1024) {
            java.util.Set<ChatMessageStore.ChatMessage> live =
                java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            live.addAll(ChatMessageStore.getMessages());
            msgHeightCache.keySet().retainAll(live);
        }
        bubbleRects.clear();
        clickableSpans.clear();
        textSpans.clear();
        List<ChatMessageStore.ChatMessage> messages;
        if (whisperPartner != null) {
            messages = ChatMessageStore.getWhisperMessages(whisperPartner);
        } else {
            // 2.4.10: 群组页签过滤（页签不可用时 active()=null → 原样返回）
            messages = com.niuqu.e33chat.chat.GroupChannelState.filterMessages(
                ChatMessageStore.getPublicMessages(),
                com.niuqu.e33chat.chat.GroupChannelState.active());
        }

        // 2.4.10: 群组页签条（占位后移消息视口；无消息也要画，画完再退出）
        int tabStripH = 0;
        if (tabsVisible()) {
            tabStripH = TAB_H + UiTokens.XS;
            renderTabStrip(g, mouseX, mouseY, msgTop);
        }
        if (messages.isEmpty()) {
            scrollOffset = maxScroll = messageTotalH = 0;
            scrollAnimActive = scrollbarDragging = false;
            return;
        }

        int indicatorH = 0;
        if (whisperPartner != null) {
            indicatorH = 14;
            int indY = msgTop + tabStripH;
            ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.WHISPER_BAR), panelX + ComposerLayout.GUTTER, indY, panelW - 2 * ComposerLayout.GUTTER, indicatorH, getAnimProgress());
            String modeText = Component.translatable("e33chat.whisper.mode").getString() + ": " + whisperPartner;
            UiLabel.centered(g, modeText, DesktopLabels.Style.BODY, panelX+panelW/2, indY+indicatorH/2, panelW-UiTokens.XL, c().textPrimary());
        }

        int effectiveMsgTop = msgTop + indicatorH + tabStripH;
        int effectiveMsgBottom = messageBottom();
        effectiveMsgTop = com.niuqu.e33chat.chat.notification.MentionNotificationBanner.INSTANCE
                .messageStart(this, width, effectiveMsgTop, effectiveMsgBottom);
        messageTrackTop = effectiveMsgTop;
        if (!visibleMessageAt(mouseX, mouseY)) mouseX = mouseY = -10000;
        int areaH = Math.max(0, effectiveMsgBottom - effectiveMsgTop);

        String lastKey = null;
        ChatMessageStore.ChatMessage prevMsg = null;
        int totalH = 0;
        for (var msg : messages) {
            if (!msg.isSystem()) {
                String key = timeKey(msg.time());
                if (lastKey == null || !key.equals(lastKey)) {
                    lastKey = key;
                    totalH += TIME_SEP_H + Appearance.messageGap();
                    prevMsg = null;
                }
            }
            boolean grouped = ChatBubbleConfig.HIDE_REPEATED_AVATARS.get()
                && ChatMessageRenderer.isSameGroup(prevMsg, msg);
            if (prevMsg != null) totalH += grouped ? ChatMessageRenderer.groupedGap(ChatBubbleConfig.MESSAGE_GAP.get()) : ChatBubbleConfig.MESSAGE_GAP.get();
            totalH += getMsgHeight(msg) - (grouped ? ChatMessageRenderer.NAME_H : 0);
            prevMsg = msg;
        }
        totalH += ChatBubbleConfig.MESSAGE_GAP.get();
        int prevMaxScroll = maxScroll;
        maxScroll = Math.max(0, totalH - areaH);
        this.messageTotalH = totalH;

        boolean wasAtBottom = scrollOffset >= prevMaxScroll - 2;

        String playerName = minecraft.player != null ? minecraft.player.getName().getString() : "";
        int currentMsgCount = messages.size();
        if (wasAtBottom) {
            newMessageCount = 0;
            hasNewMentionOrQuote = false;
            latestMentionIndex = -1;
            lastSeenMessageCount = currentMsgCount;
        } else if (currentMsgCount > lastSeenMessageCount) {
            for (int i = lastSeenMessageCount; i < currentMsgCount; i++) {
                var msg = messages.get(i);
                if (msg == null) continue;
                newMessageCount++;
                if (msg.content().getString().contains("@" + playerName)) {
                    hasNewMentionOrQuote = true;
                    latestMentionIndex = i;
                }
                if (msg.replySender() != null && msg.replySender().equals(playerName)) {
                    hasNewMentionOrQuote = true;
                    if (i > latestMentionIndex) latestMentionIndex = i;
                }
            }
            lastSeenMessageCount = currentMsgCount;
        }

        if (firstRender) {
            scrollOffset = maxScroll;
            scrollToBottom = false;
            firstRender = false;
            scrollAnimActive = false;
        } else if (scrollAnimActive) {
            float t = ChatBubbleConfig.ANIMATION_ENABLED.get() ? Animation.progress(scrollAnimStart, scrollAnimDuration, false) : 1f;
            scrollOffset = Math.round(scrollAnimFrom + (scrollAnimTo - scrollAnimFrom) * t);
            if (t >= 1.0f) {
                scrollOffset = Math.round(scrollAnimTo);
                scrollAnimActive = false;
            }
        } else if (!scrollbarDragging && (scrollToBottom || wasAtBottom)) {
            float newTarget = maxScroll;
            if (!ChatBubbleConfig.ANIMATION_ENABLED.get() || Math.abs(scrollOffset - newTarget) <= 3) {
                scrollOffset = Math.round(newTarget);
                scrollToBottom = false;
            } else {
                lastScrollTime = net.minecraft.Util.getMillis();
                scrollAnimFrom = scrollOffset;
                scrollAnimTo = newTarget;
                scrollAnimStart = net.minecraft.Util.getMillis();
                scrollAnimDuration = 150;
                scrollAnimActive = true;
            }
        }
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);

        RoundRectRenderer.clip(g, panelX + ComposerLayout.GUTTER, effectiveMsgTop, panelX + panelW - ComposerLayout.GUTTER, effectiveMsgBottom);

        List<ChatMessageStore.ChatMessage> fullList = ChatMessageStore.getMessages();
        int fullIdx = 0;
        while (fullIdx < fullList.size() && fullList.get(fullIdx) != messages.get(0)) fullIdx++;

        int contentY = 0;
        lastKey = null;
        ChatMessageStore.ChatMessage prevRenderMsg = null;
        for (int i = 0; i < messages.size(); i++) {
            var msg = messages.get(i);
            while (fullIdx < fullList.size() && fullList.get(fullIdx) != msg) fullIdx++;

            // Time separator
            if (!msg.isSystem()) {
                String key = timeKey(msg.time());
                if (lastKey == null || !key.equals(lastKey)) {
                    lastKey = key;
                    int ssy = effectiveMsgTop + contentY - scrollOffset;
                    if (ssy + TIME_SEP_H > effectiveMsgTop && ssy < effectiveMsgBottom)
                        renderTimeSeparator(g, msg.time(), ssy);
                    contentY += TIME_SEP_H + Appearance.messageGap();
                    prevRenderMsg = null;
                }
            }

            // showAvatar 必须用“上一条消息”比较；先赋值 prevRenderMsg 再比会恒自比（2.3.16 回归）。
            // showAvatar=false 即紧凑分组（2.4.6）：无头像/名字行，高度减 NAME_H，间距收紧
            boolean showAvatar = !(ChatBubbleConfig.HIDE_REPEATED_AVATARS.get()
                && ChatMessageRenderer.isSameGroup(prevRenderMsg, msg));
            boolean grouped = !showAvatar;
            int h = getMsgHeight(msg) - (grouped ? ChatMessageRenderer.NAME_H : 0);
            if (prevRenderMsg != null) {
                contentY += grouped ? ChatMessageRenderer.groupedGap(ChatBubbleConfig.MESSAGE_GAP.get()) : ChatBubbleConfig.MESSAGE_GAP.get();
            }
            int screenY = effectiveMsgTop + contentY - scrollOffset;
            contentY += h;
            prevRenderMsg = msg;

            if (screenY + h <= effectiveMsgTop || screenY >= effectiveMsgBottom) { fullIdx++; continue; }

            // New-message enter animation, staggered 40ms per message from the
            // tail (250ms window, keyed on msg.time()).
            // SLIDE: slide in horizontally — own bubbles from right to left,
            // others from left to right — plus fade. FADE: pure fade, no
            // displacement. ZOOM: scale in around the bubble center with overshoot.
            float mAlpha = 1f;
            int mDx = 0;
            int mDy = 0;
            float mScale = 1f;
            if (ChatBubbleConfig.ANIMATION_ENABLED.get()) {
                AnimationStyle mstyle = ChatBubbleConfig.MESSAGE_ANIM_STYLE.get();
                if (mstyle != AnimationStyle.NONE) {
                    int tailIdx = messages.size() - 1 - i;
                    // msg.time() is epoch millis (System.currentTimeMillis), so the
                    // "now" side must use the same clock — the MC render clock is
                    // nanoTime-based and subtracting it yields a huge negative raw.
                    float raw = (float) (System.currentTimeMillis() - msg.time() - tailIdx * (long)UiFeedback.STAGGER_MS) / (float)UiFeedback.MESSAGE_MS;
                    if (raw < 1f) {
                        float curve = Animation.styleCurve(mstyle, raw);
                        mAlpha = curve;
                        switch (mstyle) {
                            case SLIDE -> mDx = Math.round((1f - curve) * 40f) * (msg.isOwn() ? 1 : -1);
                            case FADE -> { /* pure fade, no displacement */ }
                            case ZOOM -> mScale = 0.8f + 0.2f * Animation.easeOutBack(curve);
                            default -> { }
                        }
                    }
                }
            }
            g.pose().pushPose();
            g.pose().translate(mDx, mDy, 0);
            if (mScale != 1f) {
                // Bubble top-left for the ZOOM pivot (mirrors ChatMessageRenderer's layout incl. bubble_size)
                float bs = ChatMessageRenderer.bubbleScale(font.lineHeight);
                int zMaxW = panelW - Appearance.avatarSize() - ChatLayout.PAD * 2 - ChatMessageRenderer.BUBBLE_PAD_X * 2 - UiTokens.FRAME;
                int zW = 0;
                for (var zl : ChatMessageRenderer.wrapContent(msg.content(), font, ChatMessageRenderer.bubbleWrapWidth(zMaxW, font.lineHeight)))
                    zW = Math.max(zW, BodyText.width(zl, font));
                int zBubbleW = (int)((zW + ChatMessageRenderer.BUBBLE_PAD_X * 2) * bs);
                int zBubbleX = msg.isOwn()
                    ? panelX + panelW - ChatLayout.PAD - Appearance.avatarSize() - UiTokens.AVATAR_GAP - zBubbleW
                    : panelX + ChatLayout.PAD + Appearance.avatarSize() + UiTokens.AVATAR_GAP;
                int zBubbleY = screenY + (grouped ? 0 : 10); // ChatMessageRenderer.NAME_H (package-private)
                g.pose().translate(zBubbleX + zBubbleW / 2f, zBubbleY, 0);
                g.pose().scale(mScale, mScale, 1f);
                g.pose().translate(-(zBubbleX + zBubbleW / 2f), -zBubbleY, 0);
            }
            renderBubble(g, msg, fullIdx, screenY, mouseX, mouseY, mAlpha, showAvatar);
            g.pose().popPose();
            fullIdx++;
        }
        renderScrollbar(g, mouseX, mouseY, effectiveMsgBottom);
        g.disableScissor();
    }

    private void renderScrollbar(GuiGraphics g, int mouseX, int mouseY, int effectiveMsgBottom) {
        boolean inZone = ChatScrollbar.isInZone(mouseX, panelX, panelW, mouseY, messageTrackTop, effectiveMsgBottom);
        float target = ChatScrollbar.alphaTarget(inZone, scrollbarDragging, lastScrollTime);
        float scrollbarAlpha = scrollbarFade.sample(UiFeedback.Family.TOOL, target > 0, false,
            net.minecraft.Util.getMillis(), ChatBubbleConfig.ANIMATION_ENABLED.get());

        ChatLayout layout = new ChatLayout(panelX, panelW, titleY, messageTrackTop, msgBottom, barTop, width, height);
        ChatScrollbar.render(g, layout, mouseX, mouseY, maxScroll, messageTotalH, scrollOffset,
            scrollbarDragging, scrollbarAlpha, effectiveMsgBottom, c().scrollbar());
    }

    private void renderTimeSeparator(GuiGraphics g, long timeMillis, int y) {
        ChatMessageRenderer.renderTimeSeparator(g, font, timeMillis, y, panelX, panelW, c());
    }

    private List<FormattedCharSequence> wrapContent(Component c, int width) {
        return ChatMessageRenderer.wrapContent(c, font, width);
    }

    private ComposerLayout.PanelPose painted = ComposerLayout.PanelPose.IDENTITY;
    private boolean isPanelSliding() { return painted.offset() != 0; }
    private int currentPanelOffset() { return painted.offset(); }

    /** Grouped (compact) messages draw no avatar — skip its hit-test region too. */
    private boolean avatarVisibleAt(int index) {
        if (!ChatBubbleConfig.HIDE_REPEATED_AVATARS.get()) return true;
        ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(index);
        ChatMessageStore.ChatMessage prev = ChatMessageStore.getMessageAt(index - 1);
        return !ChatMessageRenderer.isSameGroup(prev, msg);
    }

    private int getMsgHeight(ChatMessageStore.ChatMessage msg) {
        Integer cached = msgHeightCache.get(msg);
        if (cached != null) return cached;
        int bubbleMaxW = panelW - Appearance.avatarSize() - ChatLayout.PAD * 2
            - ChatMessageRenderer.BUBBLE_PAD_X * 2 - UiTokens.FRAME;
        int h = ChatMessageRenderer.msgHeight(msg, font, bubbleMaxW, panelW);
        msgHeightCache.put(msg, h);
        return h;
    }


    private void renderBubble(GuiGraphics g, ChatMessageStore.ChatMessage msg,
                               int index, int baseY, int mouseX, int mouseY, float alpha, boolean showAvatar) {
        boolean own = msg.isOwn();
        int bubbleMaxW = panelW - Appearance.avatarSize() - ChatLayout.PAD * 2
            - ChatMessageRenderer.BUBBLE_PAD_X * 2 - UiTokens.FRAME;
        int ownBg = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_BUBBLE_COLOR.get(), 0xFF1E90FF);
        int otherBg = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_BUBBLE_COLOR.get(), c().incoming());
        int ownFg = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OWN_TEXT_COLOR.get(), 0xFFFFFFFF);
        int otherFg = ChatBubbleConfig.parseHexColor(ChatBubbleConfig.OTHER_TEXT_COLOR.get(), c().textPrimary());
        String skinName = (msg.rawPlayerName() != null && !msg.rawPlayerName().isEmpty())
            ? msg.rawPlayerName() : msg.senderName().getString();
        ResourceLocation skin = SkinResolver.getSkin(msg.senderUUID(), skinName);

        ChatMessageRenderer.renderBubble(g, font, msg, index, baseY, mouseX, mouseY,
            panelX, panelW, ownBg, otherBg, ownFg, otherFg, own,
            ChatBubbleConfig.BUBBLE_CORNER_RADIUS.get(), c(), skin,
            replyMessage != null ? replyTargetIndex : searchHighlightIndex, bubbleMaxW, bubbleRects, clickableSpans,
            textSpans, textSelection, alpha, showAvatar);
    }

    private void renderLineWithClicks(GuiGraphics g, FormattedCharSequence line,
                                       int x, int y, int color) {
        ChatMessageRenderer.renderLineWithClicks(g, font, line, x, y, color, null, clickableSpans);
    }

    private void renderLineWithClicks(GuiGraphics g, FormattedCharSequence line,
                                       int x, int y, int color,
                                       net.minecraft.network.chat.Style fallback) {
        ChatMessageRenderer.renderLineWithClicks(g, font, line, x, y, color, fallback, clickableSpans);
    }

    private int prefixWidth(FormattedCharSequence line, int count) {
        return ChatMessageRenderer.prefixWidth(line, count, font);
    }

    private net.minecraft.network.chat.Style findRootClickStyle(net.minecraft.network.chat.Component c) {
        return ChatMessageRenderer.findRootClickStyle(c);
    }

    private boolean visibleMessageAt(double x, double y) {
        return x >= panelX + ComposerLayout.GUTTER && x < panelX + panelW - ComposerLayout.GUTTER && y >= messageTrackTop && y < messageBottom();
    }

    private TextSpan findTextSpanAt(double mouseX, double mouseY) {
        if (!visibleMessageAt(mouseX, mouseY)) return null;
        for (int i = textSpans.size() - 1; i >= 0; i--) {
            TextSpan s = textSpans.get(i);
            if (mouseX >= s.x() && mouseX <= s.x() + s.w()
                && mouseY >= s.y() && mouseY <= s.y() + s.h()) {
                return s;
            }
        }
        return null;
    }


    private TextSpan findNearestTextSpan(double mouseX, double mouseY) {
        TextSpan best = null;
        double bestDist = Double.MAX_VALUE;
        for (TextSpan s : textSpans) {
            double cx = Math.max(s.x(), Math.min(mouseX, s.x() + s.w()));
            double cy = Math.max(s.y(), Math.min(mouseY, s.y() + s.h()));
            double dx = mouseX - cx;
            double dy = mouseY - cy;
            double dist = dx * dx + dy * dy;
            if (dist < bestDist) {
                bestDist = dist;
                best = s;
            }
        }
        return best;
    }

    private void autoScrollSelection(double mouseY) {
        boolean changed = false;
        if (mouseY < messageTrackTop + UiTokens.FRAME && scrollOffset > 0) {
            scrollOffset = Math.max(0, scrollOffset - 4);
            changed = true;
        } else if (mouseY > messageBottom() - UiTokens.FRAME && scrollOffset < maxScroll) {
            scrollOffset = Math.min(maxScroll, scrollOffset + 4);
            changed = true;
        }
        if (changed) {
            textSelection.markMoved();
            scrollToBottom = false;
            scrollAnimActive = false;
            lastScrollTime = net.minecraft.Util.getMillis();
        }
    }

    private int charAt(TextSpan span, double mouseX) {
        String text = span.text();
        if (text.isEmpty()) return 0;
        double localX = (mouseX - span.x()) / span.scale();
        int lo = 0;
        int hi = text.codePointCount(0, text.length());
        Object visual = span.visualLine();
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            double w;
            if (visual instanceof net.minecraft.util.FormattedCharSequence fcs) {
                w = prefixWidth(fcs, mid);
            } else {
                w = UiLabel.bodyWidth(text.substring(0, text.offsetByCodePoints(0, mid)));
            }
            if (w <= localX) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo;
    }

    private void executeClickAction(double mouseX, double mouseY) {
        Style style = getHoveredStyle(mouseX, mouseY);
        if (style != null && style.getClickEvent() != null) {
            ClickEvent click = style.getClickEvent();
            if (click.getAction() == ClickEvent.Action.SUGGEST_COMMAND) {
                input.setValue(click.getValue());
            } else if (click.getAction() == ClickEvent.Action.OPEN_FILE) {
                java.io.File file = new java.io.File(click.getValue());
                net.minecraft.Util.getPlatform().openFile(file);
            } else if (click.getAction() == ClickEvent.Action.OPEN_URL) {
                String clickUrl = click.getValue();
                if (clickUrl != null && (clickUrl.startsWith("http://") || clickUrl.startsWith("https://"))) {
                    handleComponentClicked(style);
                }
            } else {
                handleComponentClicked(style);
            }
        }
    }

    private net.minecraft.network.chat.Style getHoveredStyle(double mouseX, double mouseY) {
        if (!visibleMessageAt(mouseX, mouseY)) return null;
        for (ChatMessageRenderer.ClickableSpan s : clickableSpans) {
            if (mouseX >= s.x() && mouseX <= s.x() + s.w()
                && mouseY >= s.y() && mouseY <= s.y() + s.h())
                return s.style();
        }
        return null;
    }

    private void renderNotificationBar(GuiGraphics g, int mouseX, int mouseY) {
        if (newMessageCount <= 0) return;
        int notifY = composerTop() - NOTIF_H;
        ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.DIVIDER), panelX, notifY - 1, panelW, 1, getAnimProgress());
        int idle = c().notificationText();
        int textY = notifY + (NOTIF_H - font.lineHeight) / 2;
        String ct = newMessageCount + Component.translatable("e33chat.notif.new_messages").getString() + " ▽";
        notifCountLeft = panelX + PAD;
        notifCountRight = notifCountLeft + UiLabel.bodyWidth(ct);
        notifBarTextY = textY;
        boolean h = mouseX >= notifCountLeft && mouseX <= notifCountRight
            && mouseY >= textY && mouseY <= textY + font.lineHeight;
        UiLabel.draw(g, ct, DesktopLabels.Style.BODY, notifCountLeft, textY+UiTokens.SM, UiLabel.bodyWidth(ct)+UiTokens.TIGHT, h ? c().textPrimary() : idle, false);
        if (hasNewMentionOrQuote) {
            String mt = Component.translatable("e33chat.notif.mention").getString() + " ▽";
            notifMentionLeft = panelX + panelW - PAD - UiLabel.bodyWidth(mt);
            notifMentionRight = notifMentionLeft + UiLabel.bodyWidth(mt);
            h = mouseX >= notifMentionLeft && mouseX <= notifMentionRight
                && mouseY >= textY && mouseY <= textY + font.lineHeight;
            UiLabel.draw(g, mt, DesktopLabels.Style.BODY, notifMentionLeft, textY+UiTokens.SM, UiLabel.bodyWidth(mt)+UiTokens.TIGHT, h ? c().textPrimary() : idle, false);
        } else {
            notifMentionLeft = -1;
            notifMentionRight = -1;
        }
    }

    private void renderContextMenu(GuiGraphics g, int mouseX, int mouseY) {
        if (contextMsgIndex < 0) return;
        ChatContextMenus.renderMessageMenu(g, font, mouseX, mouseY, c(), panelX, panelW,
            msgTop, height, feedback, iconTex("copy"), iconTex("quote"), contextX, contextY, getAnimProgress());
    }

    private void renderAvatarContextMenu(GuiGraphics g, int mouseX, int mouseY) {
        if (contextAvatarIndex < 0) return;
        ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextAvatarIndex);
        boolean isBlocked = msg != null
            && BlockList.isPlayerBlocked(msg.rawPlayerName(), msg.senderName(),
                ChatBubbleConfig.BLOCKED_PLAYERS.get());
        ChatContextMenus.renderAvatarMenu(g, font, mouseX, mouseY, c(), panelX, panelW,
            msgTop, height, feedback, iconTex("profile"), iconTex("tp"), iconTex("whisper"), iconTex("block"), isBlocked,
            contextAvatarX, contextAvatarY, ChatMessageStore.useTpa(), getAnimProgress());
    }

    private static final int REPLY_BAR_H = ComposerLayout.CHIP;

    private void renderReplyBar(GuiGraphics g, int mouseX, int mouseY) {
        if (replyTargetIndex < 0) return;
        ChatMessageStore.ChatMessage target = currentReply();
        if (target == null) { clearReply(); return; }

        var layout = composer();
        var cancel = layout.cancel();
        int start = layout.inputX() + UiTokens.QUOTE_ICON + UiTokens.SM;
        int center = layout.replyCenter();
        float alpha = getAnimProgress();
        int color = ChatBubbleTheme.alphaBlend(c().textSecondary(), Math.round(255 * alpha));
        RoundRectRenderer.reply(g, layout.inputX(), center, UiTokens.QUOTE_ICON + UiTokens.XS, color);
        String sender = target.senderName().getString();
        if (sender.isEmpty()) sender = Component.translatable("e33chat.sender.system").getString();
        String preview = sender + ": " + ChatMessageStore.singleLine(target.content().getString());
        UiLabel.draw(g, preview, DesktopLabels.Style.BODY, start, center, cancel.x() - start - UiTokens.SM, color, false);
        float level = feedback.level("replyCancel", UiFeedback.Family.TOOL, cancel.contains(mouseX, mouseY), false);
        RoundRectRenderer.fill(g, cancel.x(), cancel.y(), cancel.x()+cancel.w(), cancel.y()+cancel.h(),
            UiFeedback.Family.TOOL.radius, ChatBubbleTheme.alphaBlend(c().iconHover(), Math.round(255 * alpha * level)));
        int inset = (cancel.w() - UiFeedback.ICON)/2;
        drawTextureIconAlpha(g, iconTex("close"), cancel.x()+inset, cancel.y()+inset, UiFeedback.ICON, alpha);
    }

    private boolean isMouseOverReplyCancel(double mx, double my) {
        return replyTargetIndex >= 0 && composer().cancel().contains(mx, my);
    }

    private int messageBottom() {
        return msgBottom - (newMessageCount > 0 ? NOTIF_H : 0) - (replyTargetIndex >= 0 ? REPLY_BAR_H : 0);
    }

    private void clearReply() {
        replyTargetIndex = -1;
        replyMessage = null;
    }

    private ChatMessageStore.ChatMessage currentReply() {
        if (replyMessage == null) return null;
        if (ChatMessageStore.getMessageAt(replyTargetIndex) != replyMessage) {
            var messages = ChatMessageStore.getMessages();
            for (int i = 0; i < messages.size(); i++) {
                if (messages.get(i) == replyMessage) {
                    replyTargetIndex = i;
                    return replyMessage;
                }
            }
            clearReply();
        }
        return replyMessage;
    }

    private final List<ChatMessageStore.ChatMessage> choices = new ArrayList<>();

    private boolean canQuote(ChatMessageStore.ChatMessage msg) {
        String tab = com.niuqu.e33chat.chat.GroupChannelState.active();
        if (whisperPartner == null && com.niuqu.e33chat.chat.GroupChannelState.TAB_SYSTEM.equals(tab)) return false;
        String group = whisperPartner != null || tab == null || com.niuqu.e33chat.chat.GroupChannelState.isPseudoTab(tab) ? null : tab;
        return msg != null && !msg.isSystem() && java.util.Objects.equals(msg.whisperPartner(), whisperPartner)
            && java.util.Objects.equals(msg.group(), group);
    }

    private void renderChoices(GuiGraphics g, int mx, int my) {
        int x = panelX + UiTokens.MD, w = panelW - UiTokens.XL;
        if (choices.isEmpty()) return;
        RoundRectRenderer.floatingPanel(g, x, messageBottom()-choices.size()*16-2, w, choices.size()*16+4, c().popupBg(), getAnimProgress());
        for (int i = 0; i < choices.size(); i++) {
            var msg = choices.get(i);
            int y = messageBottom() - (i + 1) * 16;
            if (mx >= x && mx < x+w && my >= y && my < y+UiTokens.FRAME)
                RoundRectRenderer.inset(g, x+UiTokens.XS, y, x+w-UiTokens.XS, y+UiTokens.FRAME, UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, UiTokens.XS), c().sidebarItemSelected());
            String line = msg.senderName().getString() + ": " + ChatMessageStore.singleLine(msg.content().getString());
            UiLabel.draw(g, line, DesktopLabels.Style.LABEL, x+UiTokens.ICON_INSET, y+UiTokens.LG, w-2*UiTokens.ICON_INSET, c().textPrimary(), false);
        }
    }

    private void chooseReply(int index) {
        var msg = ChatMessageStore.getMessageAt(index);
        if (!canQuote(msg)) return;
        replyTargetIndex = index;
        replyMessage = msg;
        setFocused(input);
        if (scrollOffset >= maxScroll) scrollToBottom = true;
    }

    // A worker may finish after a tab change. Never inject its result into another conversation.
    private boolean deferUpload(String conversation, String value) {
        if (conversation.equals(currentDraft) && conversation.equals(draftKey()) && minecraft.screen == this) return false;
        if (minecraft.screen == this) {
            refreshConversation();
            Draft old = drafts.get(conversation);
            String text = old == null || old.text().isEmpty() ? value : old.text() + " " + value;
            drafts.put(conversation, new Draft(text, old == null ? -1 : old.index(), old == null ? null : old.reply()));
        } else {
            com.mojang.logging.LogUtils.getLogger().warn("[e33chat] Upload completed after chat closed; automatic delivery cancelled");
        }
        return true;
    }

    private String currentDraft;

    private boolean refreshConversation() {
        if (currentDraft == null || currentDraft.equals(draftKey())) return false;
        restoreConversation(currentDraft);
        return true;
    }

    private String draftKey() {
        return whisperPartner == null ? "tab:" + com.niuqu.e33chat.chat.GroupChannelState.active() : "dm:" + whisperPartner;
    }

    private void switchTab(String tab) {
        String previous = draftKey();
        com.niuqu.e33chat.chat.GroupChannelState.setActive(tab);
        whisperPartner = null;
        restoreConversation(previous);
    }

    public void openWhisper(String name) {
        switchConversation(name);
        ChatMessageStore.clearUnreadWhisper(name);
        if (sidebarSearchBox != null) sidebarSearchBox.setValue("");
        setFocused(input);
        scrollToBottom = true;
    }

    private boolean dismissDrawer() {
        if (!ComposerLayout.fitsSidebar(width) && (sidebarOpen || sidebarAnimating)) {
            sidebarOpen = sidebarAnimating = sidebarTargetOpen = false;
            sidebarSearchBox.setVisible(false);
            setFocused(input);
            panelX = 0;
            rebuildLayout();
            return true;
        }
        return false;
    }

    private void switchConversation(String partner) {
        dismissDrawer();
        if (java.util.Objects.equals(partner, whisperPartner)) return;
        String previous = draftKey();
        whisperPartner = partner;
        restoreConversation(previous);
    }

    private void restoreConversation(String previous) {
        if (previous.equals(draftKey())) return;
        currentDraft = draftKey();
        choices.clear();
        drafts.put(previous, new Draft(input.getValue(), replyTargetIndex, replyMessage));
        Draft draft = drafts.remove(draftKey());
        input.setValue(draft == null ? "" : draft.text());
        replyTargetIndex = draft == null ? -1 : draft.index();
        replyMessage = draft == null ? null : draft.reply();
        setFocused(input);
        scrollToBottom = true;
    }

    private void renderMentionPopup(GuiGraphics g, int mouseX, int mouseY) {
        if (!showMentions || mentionCandidates.isEmpty()) return;

        int maxW = 60;
        for (String name : mentionCandidates)
            maxW = Math.max(maxW, UiLabel.bodyWidth(name));
        int popupW = ComposerLayout.popupWidth(maxW + UiTokens.FRAME, panelW);
        int visible = Math.min(mentionCandidates.size(), 8);
        int popupH = visible * UiFeedback.MENU_ROW + UiTokens.SM;
        int popupX = ComposerLayout.popupLeft(panelX);
        int popupY = ComposerLayout.popupTop(messageBottom(), popupH);
        if (popupY < msgTop) popupY = msgTop;

        RoundRectRenderer.floatingPanel(g, popupX, popupY, popupW, popupH, c().popupBg(), getAnimProgress());
        int startIdx = Math.max(0, mentionIdx - visible + 1);
        int endIdx = Math.min(mentionCandidates.size(), startIdx + visible);
        if (endIdx - startIdx < visible)
            startIdx = Math.max(0, endIdx - visible);
        for (int i = startIdx; i < endIdx; i++) {
            int ly = popupY + UiTokens.XS + (i - startIdx) * UiFeedback.MENU_ROW;
            boolean hot = mouseX >= popupX && mouseX < popupX+popupW && mouseY >= ly && mouseY < ly+UiFeedback.MENU_ROW;
            float level = feedback.level("mention:" + i, UiFeedback.Family.ROW, hot, false);
            RoundRectRenderer.inset(g, popupX+UiTokens.XS, ly, popupX+popupW-UiTokens.XS, ly+UiFeedback.MENU_ROW,
                    UiFeedback.Family.ROW.radius, c().popupItem(i == mentionIdx, level, getAnimProgress()));
            UiLabel.draw(g, mentionCandidates.get(i), DesktopLabels.Style.META, popupX+UiTokens.MD,
                    ly+UiFeedback.MENU_ROW/2, popupW-UiTokens.XL, c().textPrimary(), false);
        }
    }

    private void renderToast(GuiGraphics g) {
        if (copyToastTicks <= 0 && uploadToastTicks <= 0 && uploadBusyTicks <= 0) return;
        if (uploadToastTicks > 0) {
            uploadToastTicks--;
            if (uploadToastTicks <= 0) return;
            int alpha = Animation.fadeInOut(uploadToastTicks, 5, 20, 5);
            int color = ChatBubbleTheme.alphaBlend(c().dangerText(c().toastBg()), alpha);
            String text = Component.translatable("e33chat.upload.failed").getString();
            int tw = Math.min(panelW-UiTokens.XL, UiLabel.bodyWidth(text));
            int tx = UiLayout.centerX(panelX, panelW, tw);
            int ty = messageBottom() - UiTokens.MARGIN;
            g.fill(tx - UiTokens.SM, ty - UiTokens.XS, tx + tw + UiTokens.SM, ty + font.lineHeight + UiTokens.XS, (alpha << 24) | 0x000000);
            UiLabel.draw(g, text, DesktopLabels.Style.BODY, tx, ty+UiTokens.SM, tw+UiTokens.TIGHT, color, false);
            return;
        }
        if (uploadBusyTicks > 0) {
            // Upload-in-progress hint; cleared by the worker when the job finishes.
            // Same look as the copy toast (TOAST_BG texture + toastText color).
            int alpha = 200;
            String text = Component.translatable("e33chat.upload.start").getString();
            int tw = Math.min(panelW-UiTokens.XL, UiLabel.bodyWidth(text));
            int tx = UiLayout.centerX(panelX, panelW, tw);
            int ty = messageBottom() - UiTokens.MARGIN;
            ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.TOAST_BG),
                tx - UiTokens.MD, ty - UiTokens.XS, tw + UiTokens.XL, font.lineHeight + UiTokens.SM, (alpha / 2) / 255f);
            UiLabel.draw(g, text, DesktopLabels.Style.BODY, tx, ty+UiTokens.SM, tw+UiTokens.TIGHT,
                (alpha << 24) | (c().toastText() & 0x00FFFFFF), false);
            return;
        }
        int alpha = Animation.fadeInOut(copyToastTicks, 5, 20, 5);
        int color = (alpha << 24) | (c().toastText() & 0x00FFFFFF);
        String text = Component.translatable(toastText != null ? toastText : "e33chat.toast.copied").getString();
        int tw = Math.min(panelW-UiTokens.XL, UiLabel.bodyWidth(text));
        int tx = UiLayout.centerX(panelX, panelW, tw);
        int ty = messageBottom() - UiTokens.MARGIN;
        // Background fades with the text, at half opacity like the strong-hint bar
        // TOAST_BG 烘焙不透明 toastBg；纹理 × 动态 alpha = 半透明淡入淡出。2.2.4 黑块根因：
        // 当时 blit 无 alpha 通道渲染不透明纯黑 → drawWithAlpha 后纹理可覆盖 + 透明度可控
        ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.TOAST_BG),
            tx - UiTokens.MD, ty - UiTokens.XS, tw + UiTokens.XL, font.lineHeight + UiTokens.SM, (alpha / 2) / 255f);
        UiLabel.draw(g, text, DesktopLabels.Style.BODY, tx, ty+UiTokens.SM, tw+UiTokens.TIGHT, color, false);
    }

    /** Shows the info toast for 30 ticks (shared with the "copied" toast). */
    private void showToast(String key) {
        toastText = key;
        copyToastTicks = 30;
    }

    /** Resets per-screen chat state after the history is cleared. */
    private void resetChatStateAfterClear() {
        scrollOffset = 0;
        maxScroll = 0;
        messageTotalH = 0;
        scrollToBottom = true;
        scrollAnimActive = false;
        scrollbarDragging = false;
        newMessageCount = 0;
        hasNewMentionOrQuote = false;
        latestMentionIndex = -1;
        lastSeenMessageCount = 0;
        notifMentionLeft = -1;
        notifMentionRight = -1;
        searchMatches.clear();
        searchMatchIdx = -1;
        searchHighlightIndex = -1;
        clearReply();
        drafts.clear();
        choices.clear();
        contextMsgIndex = -1;
        contextAvatarIndex = -1;
        showMentions = false;
        mentionCandidates.clear();
        mentionIdx = 0;
        mentionFilter = "";
        textSelection.clear();
        sidebarScrollOffset = 0;
        sidebarMaxScroll = 0;
        // bubbleRects / clickableSpans / textSpans are cleared every render pass,
        // so they need no explicit reset here. msgHeightCache is content-derived
        // and keyed by message identity, so a stale entry is impossible and the
        // render-pass size bound trims entries for messages that left the list.
    }

    private boolean presetsOpen;
    private long presetsStart, presetsClose;

    private void openPresets() {
        settingsMenu.resetClearArmed();
        settingsMenu.visible = emojiPanel.visible = quickChatPanel.visible = false;
        quickChatInput.setVisible(false);
        if (searchPanel.visible) closeSearchPanel();
        hideGroupBrowser();
        contextAvatarIndex = contextMsgIndex = -1;
        showMentions = false;
        setFocused(input);
        presetsClose = 0;
        presetsStart = net.minecraft.Util.getMillis();
        presetsOpen = true;
        feedback.press("rail.theme", presetsStart);
    }

    private void closePresets() {
        beginPopupClose(t -> presetsClose = t, () -> presetsOpen = false);
    }

    private void applyPreset(ChatBubbleTheme next) {
        if (next == ChatBubbleConfig.THEME.get()) return;
        ChatBubbleConfig.THEME.set(next);
        com.niuqu.e33chat.ChatBubbleMod.saveClientConfig();
        int editColor = ChatBubbleConfig.THEME.get().light()
            ? c().textSecondary() : c().textPrimary();
        input.setTextColor(editColor);
        input.setTextColorUneditable(c().textMuted());
        sidebarSearchBox.setTextColor(editColor);
        sidebarSearchBox.setTextColorUneditable(editColor);
        groupCreateInput.setTextColor(editColor);
        groupCreateInput.setTextColorUneditable(c().textMuted());
        quickChatInput.setTextColor(editColor);
        quickChatInput.setTextColorUneditable(c().textMuted());
        searchInput.setTextColor(editColor);
        searchInput.setTextColorUneditable(c().textMuted());
        int cmdAlpha = ChatBubbleConfig.THEME.get().light() ? 0x99 : 0xDD;
        suggestions = new CommandSuggestions(minecraft, this, input, font,
            false, false, 0, com.niuqu.e33chat.render.CommandPanel.LIMIT, true, ChatBubbleTheme.alphaBlend(c().panelBg(), cmdAlpha));
        suggestions.setAllowSuggestions(true);
        suggestions.updateCommandInfo();
    }

    private void renderPresets(GuiGraphics g, int mx, int my, float alpha) {
        var panel = ComposerLayout.themePopup(height);
        RoundRectRenderer.floatingPanel(g, panel.x(), panel.y(), panel.w(), panel.h(), c().popupBg(), alpha);
        for (var preset : ChatBubbleTheme.values()) {
            var row = ComposerLayout.themeRow(height, preset);
            boolean active = preset == ChatBubbleConfig.THEME.get();
            float level = feedback.level(preset, UiFeedback.Family.ROW, row.contains(mx, my), false);
            int cy = row.y() + row.h()/2;
            RoundRectRenderer.inset(g, row.x(), row.y(), row.x()+row.w(), row.y()+row.h(),
                UiTokens.innerRadius(UiTokens.SURFACE_RADIUS, ComposerLayout.GAP), c().popupItem(active, level, alpha));
            int x = row.x() + UiTokens.MD;
            int opacity = Math.round(alpha * 255);
            RoundRectRenderer.fill(g, x, cy-UiTokens.MD, x+UiFeedback.ICON, cy+UiTokens.MD, UiFeedback.Family.TOOL.radius,
                ChatBubbleTheme.alphaBlend(c().textMuted(), opacity));
            RoundRectRenderer.fill(g, x+UiTokens.HAIRLINE, cy-UiTokens.COMPACT, x+UiFeedback.ICON-UiTokens.HAIRLINE, cy+UiTokens.COMPACT,
                UiFeedback.Family.TOOL.radius, ChatBubbleTheme.alphaBlend(preset.colors().panelBg(), opacity));
            String name = Component.translatable("e33chat.theme." + preset.name().toLowerCase(java.util.Locale.ROOT)).getString();
            UiLabel.draw(g, name, DesktopLabels.Style.LABEL, row.x()+UiTokens.MENU_LABEL, cy,
                row.w()-UiTokens.MENU_TEXT_RESERVE-UiFeedback.ICON, ChatBubbleTheme.alphaBlend(c().textPrimary(), opacity), false);
            if (active) {
                int end = row.x()+row.w()-UiTokens.MD;
                RoundRectRenderer.fill(g, end-UiTokens.MD, cy-UiTokens.TIGHT, end, cy+UiTokens.TIGHT, UiTokens.TIGHT,
                    ChatBubbleTheme.alphaBlend(c().focusRing(), opacity));
            }
        }
    }

    private void executeMenuAction(int action) {
        switch (action) {
            case 0: // 搜索
                if (quickChatPanel.visible) beginPopupClose(s -> quickCloseStart = s, () -> {
                    quickChatPanel.visible = false;
                    quickChatInput.setVisible(false);
                });
                if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                // Reopening must clear a stale close timestamp or the pending close
                // (finishPopupClose in tick) hides the just-reopened popup again.
                searchCloseStart = 0;
                searchPanel.visible = true;
                searchAnimStart = net.minecraft.Util.getMillis();
                searchInput.setValue("");
                searchMatches.clear();
                searchMatchIdx = -1;
                searchHighlightIndex = -1;
                setFocused(searchInput);
                break;
            case 1: // 常用语
                if (searchPanel.visible) closeSearchPanel();
                if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                quickCloseStart = 0;
                quickChatPanel.visible = true;
                quickAnimStart = net.minecraft.Util.getMillis();
                quickChatPanel.scrollOffset = 0;
                quickChatInput.setValue("");
                setFocused(input);
                break;
            case 4: // 清空聊天历史（两击确认的第二击）
                ChatMessageStore.clearCurrentWorldHistory();
                resetChatStateAfterClear();
                showToast("e33chat.toast.history_cleared");
                break;
        }
    }

    private void closeSearchPanel() {
        beginPopupClose(s -> searchCloseStart = s, () -> {
            searchPanel.visible = false;
            searchInput.setVisible(false);
        });
        searchMatches.clear();
        searchMatchIdx = -1;
        searchHighlightIndex = -1;
        setFocused(input);
    }




    private int editorStart;

    private EditorLine editorLine() {
        EditorLine line = UiLabel.position(EditorLine.desktop(input.getValue(), input.getCursorPosition(), input.getWidth(), editorStart, UiLabel::editorAdvance, UiLabel::editorCluster));
        editorStart = line == null ? 0 : line.start();
        return line;
    }

    private boolean drawEditor(GuiGraphics g) {
        if (input.getValue().isEmpty()) {
            if (input.isFocused() && System.currentTimeMillis() % 1000 < 550) {
                int x = input.getX(), y = input.getY();
                RoundRectRenderer.rect(g, x, y-1, x+1, y+UiTokens.SECTION, c().textPrimary());
            }
            return true;
        }
        var line = editorLine();
        if (line == null) return false;
        int x = input.getX(), y = input.getY(), caret = x + line.x(input.getCursorPosition());
        int anchor = x + line.x(((EditorAccessor) input).e33chat$anchor());
        if (input.isFocused() && anchor != caret) RoundRectRenderer.fill(g, Math.min(anchor, caret), y-1, Math.max(anchor, caret), y+UiTokens.SECTION, UiTokens.HAIRLINE_RADIUS, c().selection());
        UiLabel.draw(g, line.text().substring(line.start(), line.end()), DesktopLabels.Style.EDITOR,
            x, y+UiTokens.SM, input.getWidth()+UiTokens.TIGHT, c().textPrimary(), false);
        String suggestion = ((EditorAccessor) input).e33chat$suggestion();
        if (suggestion != null && !suggestion.isEmpty() && line.end() == line.text().length()) {
            int tail = line.x(line.end());
            UiLabel.draw(g, suggestion, DesktopLabels.Style.EDITOR, x + tail, y + UiTokens.SM,
                input.getWidth() - tail, c().textMuted(), false);
        }
        if (input.isFocused() && System.currentTimeMillis() % 1000 < 550)
            RoundRectRenderer.rect(g, caret, y-1, caret+1, y+UiTokens.SECTION, c().textPrimary());
        return true;
    }

    private void placeEditorCursor(EditorLine line, double mx, boolean selecting) {
        int index = line.hit(mx - input.getX());
        input.setCursorPosition(index);
        if (!selecting) input.setHighlightPos(index);
    }

    private void renderBottomBar(GuiGraphics g, int mouseX, int mouseY) {
        var layout = composer();
        float alpha = getAnimProgress();
        var field = layout.inputSurface();
        var editor = layout.editor();
        float focus = feedback.level("editor", UiFeedback.Family.FIELD,
                editor.contains(mouseX, mouseY), input.isFocused());
        RoundRectRenderer.card(g, field.x(), field.y(), field.x()+field.w(), field.y()+field.h(),
                UiTokens.SURFACE_RADIUS, ChatBubbleTheme.fade(c().inputBg(), alpha));
        RoundRectRenderer.fill(g, editor.x(), editor.y(), editor.x()+editor.w(), editor.y()+editor.h(),
                UiFeedback.Family.FIELD.radius, ChatBubbleTheme.alphaBlend(c().editor(focus), Math.round(235 * alpha)));
        renderReplyBar(g, mouseX, mouseY);
        var send = layout.send();
        for (var tool : ComposerLayout.Tool.values()) {
            var box = layout.tool(tool);
            boolean active = switch (tool) {
                case MORE -> settingsMenu.visible;
                case EMOJI -> emojiPanel.visible;
            };
            float level = feedback.level(tool, UiFeedback.Family.TOOL, box.contains(mouseX, mouseY), false);
            RoundRectRenderer.card(g, box.x(), box.y(), box.x()+box.w(), box.y()+box.h(), UiTokens.SURFACE_RADIUS,
                ChatBubbleTheme.alphaBlend(c().tool(level, active), Math.round(255 * alpha)));
            drawTextureIconAlpha(g, iconTex(tool.texture), box.x()+(box.w()-UiFeedback.ICON)/2, box.y()+(box.h()-UiFeedback.ICON)/2, UiFeedback.ICON, alpha);
        }

        if (input.getValue().isEmpty()) {
            UiLabel.draw(g, Component.translatable("e33chat.composer.hint").getString(), DesktopLabels.Style.LABEL,
                layout.inputX(), send.y() + send.h()/2, layout.inputWidth() - UiTokens.XS,
                ChatBubbleTheme.alphaBlend(c().textMuted(), Math.round(200 * alpha)), false);
        }
        RoundRectRenderer.control(g, send.x(), send.y(), send.x()+send.w(), send.y()+send.h(), ComposerLayout.INNER_RADIUS,
            ChatBubbleTheme.alphaBlend(c().send(feedback.level("send", UiFeedback.Family.ACTION, send.contains(mouseX, mouseY), false)), (int)(alpha*255)));
        drawTextureIconAlpha(g, iconTex("send"), send.x()+(send.w()-UiFeedback.ICON)/2, send.y()+(send.h()-UiFeedback.ICON)/2, UiFeedback.ICON, alpha);
    }

    private void renderRail(GuiGraphics g, int mx, int my, float alpha) {
        // Quarter-unit rule on the rail's inner edge (one pixel at 4x).
        g.pose().pushPose();
        g.pose().scale(0.25f, 1f, 1f);
        RoundRectRenderer.rect(g, ComposerLayout.RAIL * 4 - 1, 0,
                ComposerLayout.RAIL * 4, height, ChatBubbleTheme.fade(c().sidebarDivider(), alpha));
        g.pose().popPose();
        var self = net.minecraft.client.Minecraft.getInstance().player;
        if (self != null) ChatSidebar.drawPlayerHead(g, com.niuqu.e33chat.render.SkinResolver.getSkin(self.getUUID(), self.getName().getString()),
            6, ComposerLayout.HEADER_CENTER - UiTokens.LG, 16, 18, alpha);
        railButton(g, mx, my, 0, "public_icon", whisperPartner == null, alpha);
        railButton(g, mx, my, 1, "search", searchPanel.visible, alpha);
        railButton(g, mx, my, 2, "theme", presetsOpen, alpha);
        railButton(g, mx, my, 3, "settings", false, alpha);
    }

    private void railButton(GuiGraphics g, int mx, int my, int index, String icon, boolean selected, float alpha) {
        var box = ComposerLayout.railButton(height, index);
        float level = feedback.level("rail." + icon, UiFeedback.Family.TOOL, box.contains(mx, my), false);
        if (selected || level > 0) RoundRectRenderer.inset(g, box.x(), box.y(), box.x()+box.w(), box.y()+box.h(),
            UiFeedback.Family.TOOL.radius, c().navigation(selected, level, alpha));
        int inset = Math.min(UiTokens.TIGHT, Math.max(0, (box.w() - UiFeedback.ICON) / 2));
        drawTextureIconAlpha(g, iconTex(icon), box.x()+inset, box.y()+inset, box.w()-2*inset, alpha);
    }

    public static void drawTextureIconAlpha(GuiGraphics g, ResourceLocation tex, int x, int y, int size, float alpha) {
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, tex, x, y, size, size, alpha);
    }

    private void jumpToMessage(int msgIndex) {
        ensureHeightCache();
        var msgs = ChatMessageStore.getMessages();
        if (msgIndex < 0 || msgIndex >= msgs.size()) return;
        int cy = 0;
        String lk = null;
        ChatMessageStore.ChatMessage prevMsg = null;
        for (int i = 0; i < msgIndex && i < msgs.size(); i++) {
            var m = msgs.get(i);
            if (!m.isSystem()) {
                String k = timeKey(m.time());
                if (lk == null || !k.equals(lk)) {
                    lk = k;
                    cy += TIME_SEP_H + Appearance.messageGap();
                    prevMsg = null;
                }
            }
            boolean grouped = ChatBubbleConfig.HIDE_REPEATED_AVATARS.get()
                && ChatMessageRenderer.isSameGroup(prevMsg, m);
            if (prevMsg != null) cy += grouped ? ChatMessageRenderer.groupedGap(ChatBubbleConfig.MESSAGE_GAP.get()) : ChatBubbleConfig.MESSAGE_GAP.get();
            cy += getMsgHeight(m) - (grouped ? ChatMessageRenderer.NAME_H : 0);
            prevMsg = m;
        }
        scrollOffset = Math.max(0, cy - 20);
        newMessageCount = 0;
        hasNewMentionOrQuote = false;
        latestMentionIndex = -1;
        lastSeenMessageCount = msgs.size();
    }

    // Parse legacy & color/format codes into a real styled Component for LOCAL display
    // only — the raw text is what gets sent. '&'+code becomes formatting (not visible
    // text), exactly like § renders; a bare & stays literal. Lets the player see their
    // own colored bubble without ever putting § on the wire (which vanilla rejects).
    private static Component parseColorCodes(String s) {
        if (s.indexOf('&') < 0) return Component.literal(s);
        MutableComponent out = Component.empty();
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length() && isFormatCode(s.charAt(i + 1))) {
                if (run.length() > 0) {
                    out.append(Component.literal(run.toString()).withStyle(style));
                    run.setLength(0);
                }
                style = applyCode(style, s.charAt(i + 1));
                i++;
            } else {
                run.append(c);
            }
        }
        if (run.length() > 0) out.append(Component.literal(run.toString()).withStyle(style));
        return out;
    }

    private static Style applyCode(Style st, char c) {
        switch (Character.toLowerCase(c)) {
            case '0': return st.withColor(TextColor.fromRgb(ChatFormatting.BLACK.getColor()));
            case '1': return st.withColor(TextColor.fromRgb(ChatFormatting.DARK_BLUE.getColor()));
            case '2': return st.withColor(TextColor.fromRgb(ChatFormatting.DARK_GREEN.getColor()));
            case '3': return st.withColor(TextColor.fromRgb(ChatFormatting.DARK_AQUA.getColor()));
            case '4': return st.withColor(TextColor.fromRgb(ChatFormatting.DARK_RED.getColor()));
            case '5': return st.withColor(TextColor.fromRgb(ChatFormatting.DARK_PURPLE.getColor()));
            case '6': return st.withColor(TextColor.fromRgb(ChatFormatting.GOLD.getColor()));
            case '7': return st.withColor(TextColor.fromRgb(ChatFormatting.GRAY.getColor()));
            case '8': return st.withColor(TextColor.fromRgb(ChatFormatting.DARK_GRAY.getColor()));
            case '9': return st.withColor(TextColor.fromRgb(ChatFormatting.BLUE.getColor()));
            case 'a': return st.withColor(TextColor.fromRgb(ChatFormatting.GREEN.getColor()));
            case 'b': return st.withColor(TextColor.fromRgb(ChatFormatting.AQUA.getColor()));
            case 'c': return st.withColor(TextColor.fromRgb(ChatFormatting.RED.getColor()));
            case 'd': return st.withColor(TextColor.fromRgb(ChatFormatting.LIGHT_PURPLE.getColor()));
            case 'e': return st.withColor(TextColor.fromRgb(ChatFormatting.YELLOW.getColor()));
            case 'f': return st.withColor(TextColor.fromRgb(ChatFormatting.WHITE.getColor()));
            case 'k': return st.withObfuscated(true);
            case 'l': return st.withBold(true);
            case 'm': return st.withStrikethrough(true);
            case 'n': return st.withUnderlined(true);
            case 'o': return st.withItalic(true);
            case 'r': return Style.EMPTY;
            default: return st;
        }
    }

    private static boolean isFormatCode(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f')
            || (c >= 'k' && c <= 'o') || (c >= 'A' && c <= 'F')
            || (c >= 'K' && c <= 'O');
    }

    /** Extracts the local path from [[CICode,url=file:///...]] (chatimage appends Windows backslash paths). */
    private static String extractLocalPath(String cicode) {
        int start = cicode.indexOf("url=file:///");
        if (start < 0) return null;
        start += "url=file:///".length();
        int end = cicode.indexOf("]]", start);
        if (end < 0) end = cicode.length();
        String path = cicode.substring(start, end);
        // file:///C:\... → C:\... (drop the leading slash before the drive letter)
        if (path.startsWith("/") && path.length() > 1 && path.charAt(1) == ':') return path.substring(1);
        return path;
    }

    private void sendMessage() {
        String raw = input.getValue().trim();
        if (raw.isEmpty()) return;
        if (raw.contains("[[CICode,url=file://")) {
            // A local file:// CICode (chatimage's drag/paste handler inserts
            // these) is a local-only broken link. Queue our own upload and
            // finish the send automatically once the real URL is up — one
            // enter, no second press. The input is cleared so the enter can't
            // double-fire; the text is restored if the upload fails.
            //
            // Strict validity check: only a real, existing local file is an
            // upload candidate. Edited remnants (deleted brackets, stale paths)
            // fall through and are sent as plain text — never block the user
            // on a string prefix alone.
            String localPath = extractLocalPath(raw);
            if (localPath == null || !new java.io.File(localPath).isFile()) {
                ChatMessageStore.debugLog(() -> "[e33chat] upload skip | not a live file | raw=" + raw);
                sendMessageText(raw);
                return;
            }
            if (uploadQueue.enqueue(new com.niuqu.e33chat.image.UploadQueue.UploadJob(new java.io.File(localPath), null, null, false, raw, currentDraft))) {
                input.setValue("");
                savedInput = "";
                Minecraft.getInstance().player.sendSystemMessage(Component.translatable("e33chat.upload.wait"));
                ChatMessageStore.debugLog(() -> "[e33chat] upload block | queued=" + uploadQueue.pending() + " | raw=" + raw);
            } else {
                Minecraft.getInstance().player.sendSystemMessage(Component.translatable("e33chat.upload.queue_full"));
            }
            return;
        }
        sendMessageText(raw);
    }

    private void sendMessageText(String text) {
        if (refreshConversation()) return;
        String raw = text;
        // Send the text UNCHANGED (raw '&', never '§'): vanilla servers reject '§' in
        // player chat and kick, so converting client-side is a dead end. Server color
        // plugins (Essentials etc.) translate '&' for everyone; on plain servers others
        // see the literal '&'. Local coloring of our own bubble is done at addMessage.

        String whisperTarget = null;
        String displayText = text;

        // In whisper mode, auto-prepend /msg behind the scenes
        if (whisperPartner != null && !text.startsWith("/")) {
            text = "/msg " + whisperPartner + " " + text;
            whisperTarget = whisperPartner;
            displayText = raw;
        }

        // 2.4.10 群组路由：激活群组页签时发言改走 /e33chat group msg 由内置服务端
        // 路由（成员收到 GroupChatPacket 包含发送者自己，替代本地气泡）；世界/全部
        // 页签走原版聊天；系统页签只读。
        String groupTarget = null;
        if (whisperPartner == null && !text.startsWith("/") && com.niuqu.e33chat.chat.GroupChannelState.supported()) {
            String tab = com.niuqu.e33chat.chat.GroupChannelState.active();
            if (com.niuqu.e33chat.chat.GroupChannelState.TAB_SYSTEM.equals(tab)) {
                minecraft.player.sendSystemMessage(
                    Component.translatable("e33chat.group.system_readonly"));
                return;
            }
            if (tab != null
                    && !com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL.equals(tab)
                    && !com.niuqu.e33chat.chat.GroupChannelState.TAB_WORLD.equals(tab)) {
                groupTarget = tab;
                text = "/e33chat group msg " + groupTarget + " " + text;
            }
        }

        if (whisperTarget == null && (text.startsWith("/msg ") || text.startsWith("/tell ") || text.startsWith("/w ") || text.startsWith("/whisper "))) {
            String[] parts = text.split(" ", 3);
            if (parts.length >= 3) {
                whisperTarget = parts[1];
                displayText = parts[2];
            }
        }

        // Vanilla doesn't echo commands into chat — only real chat and whispers get a local bubble
        boolean localBubble = !text.startsWith("/") || whisperTarget != null;

        if (replyTargetIndex >= 0) {
            // 群组发送（localBubble=false）也要把引用同步给服务端——服务端在
            // group msg 处理器里消费 pendingQuotes 并写进 GroupChatPacket
            if (localBubble || groupTarget != null) {
                ChatMessageStore.ChatMessage target = currentReply();
                if (target != null
                        && java.util.Objects.equals(target.whisperPartner(), whisperTarget)
                        && java.util.Objects.equals(target.group(), groupTarget)) {
                    String quoteSender = (target.rawPlayerName() != null && !target.rawPlayerName().isEmpty())
                        ? target.rawPlayerName() : target.senderName().getString();
                    String quoted = ChatMessageStore.singleLine(target.content().getString());
                    if (localBubble) ChatMessageStore.setPendingReply(quoted, quoteSender);
                    // Optional channel: only sync when the server actually has E33Chat.
                    // Forge's SimpleChannel silently tolerates a missing peer in some
                    // paths, but sending the packet anyway is useless and can disturb
                    // the send flow on servers without the server mod.
                    if (minecraft.player != null && minecraft.player.connection != null
                            && minecraft.player.connection.getConnection() != null
                            && NetworkHandler.QUOTES.isRemotePresent(minecraft.player.connection.getConnection())) {
                        try {
                            QuoteSyncPacket.send(quoteSender, quoted, com.niuqu.e33chat.QuoteRoute.key(whisperTarget, groupTarget, groupTarget == null ? displayText : raw));
                        } catch (Exception e) {
                            ChatMessageStore.debugLog(() -> "[e33chat] quote_route skipped | " + e.getMessage());
                        }
                    } else {
                        ChatMessageStore.debugLog(() -> "[e33chat] quote_route skipped | server has no e33chat:quote_route channel");
                    }
                }
            }
            clearReply();
        }

        if (text.startsWith("/"))
            minecraft.player.connection.sendCommand(text.substring(1));
        else
            minecraft.player.connection.sendChat(text);
        // Record what the user typed — never the behind-the-scenes /msg splice,
        // or up-arrow history would leak the hidden command (v1.4 promise)
        minecraft.gui.getChat().addRecentChat(raw);
        // Keep the history cursor at the newest end: this screen stays open after
        // send (vanilla closes), so init()'s one-time historyPos snapshot goes
        // stale and up-arrow would skip the freshly sent entries.
        historyPos = minecraft.gui.getChat().getRecentChat().size();

        String logCmd = text, logDisp = displayText, logTarget = whisperTarget;
        boolean logBub = localBubble;
        ChatMessageStore.debugLog(() -> "[e33chat] Send | cmd='" + logCmd + "' | display='" + logDisp + "' | whisperTarget=" + logTarget + " | localBubble=" + logBub);
        if (localBubble) {
            Component bubbleContent = ChatBubbleConfig.COLOR_CODES.get()
                ? parseColorCodes(displayText) : Component.literal(displayText);
            // Convert embedded image codes so the outgoing bubble previews the
            // image like the vanilla chat does (ChatImage may be absent — then
            // convert passes through unchanged)
            // 2.3.10+: keep image bracket codes raw so the local bubble renders
            // the picture natively (BracketCodec + ImageLoader); the vanilla chat
            // echo is converted by ChatImage's own mixins when installed.
            ChatMessageStore.addMessage(bubbleContent,
                minecraft.player.getUUID(),
                ChatMessageStore.ownDisplayName(),
                false,
                minecraft.player.getName().getString(),
                whisperTarget != null, whisperTarget, true);
            ChatMessageStore.incrementPendingEcho(text);
        }
        if (whisperTarget != null) ChatMessageStore.markPendingWhisperEcho(whisperTarget);

        input.setValue("");
        savedInput = "";
        scrollToBottom = true;
        // Optional vanilla-style behaviour: close the chat screen right after the
        // message goes out (off by default — this screen supports multi-send).
        if (ChatBubbleConfig.CLOSE_CHAT_ON_SEND.get()) onClose();
    }

    // 父类 moveInHistory 访问 package-private commandSuggestions（跨包 null），
    // override 用自己的实现（history 字段也私有化到本类）
    @Override
    public void moveInHistory(int delta) {
        int size = minecraft.gui.getChat().getRecentChat().size();
        int newPos = Mth.clamp(historyPos + delta, 0, size);
        if (newPos != historyPos) {
            if (newPos == size) {
                historyPos = size;
                input.setValue(historyBuffer);
            } else {
                if (historyPos == size) historyBuffer = input.getValue();
                input.setValue(minecraft.gui.getChat().getRecentChat().get(newPos));
                // Vanilla parity: filling from history must not auto-open the
                // command suggestion window (it would swallow the next Up/Down
                // presses and block further history navigation). Suggestions
                // return as soon as the user edits the text, or via Tab.
                if (suggestions != null) suggestions.setAllowSuggestions(false);
                showMentions = false;
                historyPos = newPos;
            }
        }
    }

    // 父类 resize 访问 package-private commandSuggestions（跨包 null）→ 自实现
    @Override
    public void resize(Minecraft mc, int w, int h) {
        // Screen clears focus before rebuilding, and ChatScreen focuses the main
        // editor afterwards. Restore the active auxiliary editor after both steps.
        var focus = getFocused();
        var previous = new EditBox[]{input, sidebarSearchBox, quickChatInput, searchInput, groupCreateInput};
        this.init(mc, w, h);
        var rebuilt = new EditBox[]{input, sidebarSearchBox, quickChatInput, searchInput, groupCreateInput};
        for (int i = 1; i < rebuilt.length; i++) {
            if (focus != null && focus == previous[i] && rebuilt[i].visible) {
                setFocused(rebuilt[i]);
                input.setFocused(false);
                break;
            }
        }
        suggestions.updateCommandInfo();
    }

    @Override
    public void removed() {
        UiLabel.clear();
        if (ChatBubbleConfig.PRESERVE_INPUT.get()) { savedConversation = currentDraft; savedInput = input.getValue(); }
        ChatMessageStore.setScreenOpen(false);
        minecraft.gui.getChat().resetChatScroll();
    }

    @Override
    public void onClose() {
        if (ChatBubbleConfig.PRESERVE_INPUT.get()) { savedConversation = currentDraft; savedInput = input.getValue(); }
        if (!ChatBubbleConfig.ANIMATION_ENABLED.get()
                || ChatBubbleConfig.PANEL_ANIM_STYLE.get() == AnimationStyle.NONE) {
            minecraft.setScreen(null);
            return;
        }
        if (closing) return;
        closePanelFrom = getAnimProgress();
        closeBarsFrom = getBarAlpha();
        closing = true;
        animStart = net.minecraft.Util.getMillis();
    }

    public static int getInputX() { return inputX; }
    public static int getInputY() { return inputY; }

    @Override
    public boolean isPauseScreen() { return false; }
}
