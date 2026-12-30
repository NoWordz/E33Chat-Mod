package com.niuqu.e33chat;

import com.niuqu.e33chat.render.SmoothScrollPane;
import com.niuqu.e33chat.render.GlassMode;
import com.niuqu.e33chat.render.UiViewport;

import com.niuqu.e33chat.render.UiLabel;
import com.niuqu.e33chat.render.EditorLine;
import com.niuqu.e33chat.mixin.EditorAccessor;
import com.niuqu.e33chat.render.DesktopLabels;
import com.niuqu.e33chat.render.UiFeedback;
import com.niuqu.e33chat.render.ComposerLayout;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.systems.RenderSystem;

import com.niuqu.e33chat.config.ChatBubbleConfig;
import com.niuqu.e33chat.compat.IMBlockerCompat;
import com.niuqu.e33chat.compat.ModernUIEmojiCompat;
import com.niuqu.e33chat.compat.NativeFileDialog;
import com.niuqu.e33chat.config.ChatBubbleConfigScreen;
import com.niuqu.e33chat.render.Animation;
import com.niuqu.e33chat.render.AnimationStyle;
import com.niuqu.e33chat.render.SidebarRows;
import com.niuqu.e33chat.render.LegacyRuns;
import com.niuqu.e33chat.render.BodyText;
import com.niuqu.e33chat.render.BlurRenderer;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.render.UiLayout;
import com.niuqu.e33chat.render.MessageGrouping;
import com.niuqu.e33chat.render.UiTokens;
import com.niuqu.e33chat.store.BlockList;
import com.niuqu.e33chat.ui.EmoteStore;
import com.niuqu.e33chat.image.BracketCodec;
import com.niuqu.e33chat.render.MessageHeights;
import com.niuqu.e33chat.render.ReadingAnchor;
import com.niuqu.e33chat.render.MessageLayout;
import com.niuqu.e33chat.render.BubbleLayout;
import com.niuqu.e33chat.render.ChatSidebar;
import com.niuqu.e33chat.image.ImageEntry;
import com.niuqu.e33chat.image.ImageLoader;
import com.niuqu.e33chat.image.ImageUploader;
import com.niuqu.e33chat.image.LocalImageSource;
import com.niuqu.e33chat.render.Appearance;
import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.ChatTextSelection;
import com.niuqu.e33chat.render.TextSpan;
import com.niuqu.e33chat.image.UploadQueue;
import com.niuqu.e33chat.store.ChatMessageStore;
import com.niuqu.e33chat.network.QuoteSyncPayload;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import com.niuqu.e33chat.texture.UiElement;
import com.niuqu.e33chat.texture.UiTextureManager;
import com.niuqu.e33chat.ui.ChatEmojiPanel;
import com.niuqu.e33chat.ui.ChatQuickChatPanel;
import com.niuqu.e33chat.ui.ChatSearchPanel;
import com.niuqu.e33chat.ui.ChatSettingsMenu;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.text.*;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.io.InputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ChatBubbleScreen extends ChatScreen {
    private final com.niuqu.e33chat.render.ImagePreview<BracketCodec.ImageRef> preview = new com.niuqu.e33chat.render.ImagePreview<>();

    // Layout
    private int panelX, panelW;
    private static final int TITLE_H = ComposerLayout.HEADER_HEIGHT;
    public int panelLeft() { return panelX; }
    public int panelRight() { return panelX + panelW; }
    public UiViewport chatViewport() { return viewport; }
    public ComposerLayout.Header headerLayout(int w, int h, int preferredX) {
        String time = com.niuqu.e33chat.render.ChatClock.time(LocalTime.now(), ChatBubbleClientSetup.config().twelveHour());
        return ComposerLayout.header(panelX, panelW,
                UiLabel.labelWidth(getDisplayTitle(), DesktopLabels.Style.HEADING),
                UiLabel.labelWidth(time, DesktopLabels.Style.META), w, h, preferredX);
    }
    private int titleY, msgTop, msgBottom, barTop;
    private static final int PAD = ComposerLayout.MESSAGE_PAD;
    private static final int BUBBLE_PAD_X = UiTokens.BUBBLE_PAD_X;
    private static final int BUBBLE_PAD_Y = UiTokens.BUBBLE_PAD_Y;
    private static final int NAME_H = BubbleLayout.NAME_HEIGHT;
    private static final int TIME_SEP_H = 14;
    public static final int BAR_H = ComposerLayout.HEIGHT;
    private int listWidth;
    private boolean resizingList, resizingPanel;
    private int draggedWidth;

    private boolean panelEdge(double x) {
        return !sidebarAnimating && !isPanelSliding() && x >= panelX + panelW - 4 && x < panelX + panelW;
    }
    private int resizeStart, resizeWidth;
    private long resizeCursor;

    private int sidebarWidth() {
        return ComposerLayout.RAIL + listWidth;
    }

    private void resizePointer(boolean active) {
        if (active == (resizeCursor != 0)) return;
        long window = client.getWindow().getHandle();
        if (active) {
            resizeCursor = org.lwjgl.glfw.GLFW.glfwCreateStandardCursor(org.lwjgl.glfw.GLFW.GLFW_HRESIZE_CURSOR);
            org.lwjgl.glfw.GLFW.glfwSetCursor(window, resizeCursor);
        } else {
            org.lwjgl.glfw.GLFW.glfwSetCursor(window, 0);
            org.lwjgl.glfw.GLFW.glfwDestroyCursor(resizeCursor);
            resizeCursor = 0;
        }
    }

    private static final int SIDEBAR_ITEM_H = ComposerLayout.ROW;
    private static final int SIDEBAR_ICON_S = 20;

    private ChatBubbleTheme.Colors c() {
        return Appearance.snapshot();
    }

    private ChatBubbleTheme theme() {
        return ChatBubbleTheme.preset(ChatBubbleClientSetup.config().theme());
    }

    private static final int INPUT_H = 14;
    private static final int ICON_S = 14;

    public static Identifier iconTex(String name) {
        // Normalize like theme(): a hand-edited invalid value must not 404
        // every icon (UiTextureManager already falls back the same way).
        String theme = UiTextureManager.currentTheme().assets();
        return Identifier.of("e33chat", "textures/gui/" + theme + "/" + name + ".png");
    }




    private ChatInputSuggestor commandSuggestions;
    private static int inputX, inputY;

    public static int getInputX() { return inputX; }
    public static int getInputY() { return inputY; }
    private final String initialText;
    private String historyBuffer = "";
    private int historyPos = -1;
    private static final java.util.Map<String, java.util.List<String>> privateHistory = new java.util.HashMap<>();

    public static void resetSession() {
        privateHistory.clear();
        savedConversation = null;
        savedInput = "";
    }

    private int historySize() {
        return whisperPartner == null ? client.inGameHud.getChatHud().getMessageHistory().size()
                : privateHistory.getOrDefault(whisperPartner, java.util.List.of()).size();
    }

    private String historyEntry(int index) {
        return whisperPartner == null ? client.inGameHud.getChatHud().getMessageHistory().get(index) : privateHistory.get(whisperPartner).get(index);
    }
    private int scrollOffset;
    private int maxScroll;
    private boolean scrollToBottom = true;
    private final MessageLayout<ChatMessageStore.ChatMessage> messageLayout = new MessageLayout<>();
    private final ReadingAnchor<ChatMessageStore.ChatMessage> readingAnchor = new ReadingAnchor<>();
    private boolean firstRender = true;
    private static String savedInput = "";
    private static String savedConversation;
    private boolean emojiReplacing;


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
    private static boolean sidebarPreferred = true;
    private boolean sidebarOpen;

    // Popup open animation timestamps
    private long settingsAnimStart, emojiAnimStart, quickAnimStart, searchAnimStart, groupAnimStart;
    // Popup close animation timestamps (0 = not closing; D07-6)
    private long settingsCloseStart, emojiCloseStart, quickCloseStart, searchCloseStart, groupCloseStart;
    private String whisperPartner;
    private boolean contacts;
    private SidebarRows rows = SidebarRows.EMPTY;

    private String chatFilter = "";
    private int chatListOffset;

    private void showContacts(boolean visible) {
        if (visible == contacts) return;
        if (visible) {
            chatFilter = sidebarSearchBox.getText();
            chatListOffset = sidebarPane.offset();
        }
        contacts = visible;
        sidebarSearchBox.setText(visible ? "" : chatFilter);
        sidebarMaxScroll = visible ? 0 : chatListOffset;
        sidebarPane.setOffset(sidebarMaxScroll);
        setFocused(chatField);
    }

    private final SidebarRows.Cache sidebarCache = new SidebarRows.Cache();

    private SidebarRows sidebarRows() {
        var player = client.player;
        if (player == null || player.networkHandler == null) return SidebarRows.EMPTY;
        java.util.Set<String> recent = contacts ? java.util.Set.of() : ChatMessageStore.recentWhispers();
        return sidebarCache.resolve(contacts, player.networkHandler.getPlayerList(),
                info -> info.getProfile().name(), info -> info.getProfile().id(),
                recent, player.getName().getString(), ChatBubbleClientSetup.config().sidebarHidePatterns(),
                ChatBubbleClientSetup.config()::isSidebarHidden, sidebarSearchBox.getText(), Text.translatable("e33chat.sidebar.public").getString());
    }

    private final SmoothScrollPane sidebarPane = new SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    private int sidebarMaxScroll;
    private TextFieldWidget sidebarSearchBox;

    // Real drag selection for TextFieldWidget inputs (vanilla doesn't support mouse-drag selection)
    private net.minecraft.client.gui.widget.TextFieldWidget inputDragTarget;
    private int inputDragAnchor = -1;
    private boolean suppressInputChange;

    private long sidebarAnimStart;
    private boolean sidebarTargetOpen;
    private boolean sidebarAnimating;

    private static final int SCROLLBAR_WIDTH = 6;
    private static final int MIN_THUMB_H = 8;
    private boolean scrollbarDragging;
    private int scrollbarDragStartY;
    private int scrollbarDragStartOffset;
    private int messageTotalH;
    // The last painted viewport excludes tabs, whisper mode and stacked notices.
    private int messageTrackTop;
    private final UiFeedback.Track scrollbarFade = new UiFeedback.Track();
    private static final int SCROLLBAR_HOVER_ZONE = 20;
    private boolean scrollAnimActive;
    private long scrollAnimStart;
    private float scrollAnimFrom;
    private float scrollAnimTo;
    private int scrollAnimDuration;
    private long lastScrollTime;

    private boolean showMentions;
    private boolean mentionNavigated;
    private final List<String> mentionCandidates = new ArrayList<>();
    private int mentionIdx;
    private String mentionFilter = "";

    private long contextStart, contextClose;
    private UiFeedback.PopupPose contextPose = UiFeedback.PopupPose.HIDDEN;
    private int contextWidth;
    private int contextMsgIndex = -1;
    private int contextX, contextY;
    private static final int CTX_ITEM_H = UiFeedback.MENU_ROW;
    private int contextAvatarIndex = -1;
    private int contextAvatarX, contextAvatarY;

    // Message-height cache: every message is measured once (layout pass) and
    // rendered once (bubble pass), and both call getMsgHeight -> wrapContent.
    // Without the cache each message gets re-wrapped 3x per frame.
    //
    // Cross-open: the chat screen is a fresh instance on every open (the vanilla
    // ChatScreen is replaced in MinecraftClientMixin), so an instance-scoped cache
    // starts cold and re-measures the whole history on the first frame — the
    // visible open hitch once history is long. Heights are a pure function of
    // (message identity, layout inputs), so the cache is static and is dropped
    // only when the layout key changes (see ensureHeightCache).
    private static final MessageHeights<ChatMessageStore.ChatMessage, BracketCodec.ImageRef> msgHeightCache =
        new MessageHeights<>();
    private static HeightKey lastHeightKey;

    // A client resource reload can change the chat font's glyph metrics in place
    // (the Font is mutated, not replaced), so font identity cannot detect it.
    // The reload listener bumps this; it is part of the layout key.
    private static volatile long layoutReloadGen;

    /** Bumped from the client resource-reload listener; see {@link #layoutReloadGen}. */
    public static void onClientResourceReload() {
        ImageLoader.resetAll();
        com.niuqu.e33chat.image.AnimatedImageLoader.resetAll();
        com.niuqu.e33chat.render.KawaseBackdrop.reset();
        com.niuqu.e33chat.render.ScrollEdgeFade.reset();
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
            return imageVersion == k.imageVersion && sameLayout(k);
        }

        boolean sameLayout(HeightKey k) {
            return k != null && panelW == k.panelW && font == k.font && avatar == k.avatar
                && bubbleSizePx == k.bubbleSizePx && receiveImages == k.receiveImages
                && reloadGen == k.reloadGen;
        }

        @Override public int hashCode() {
            return java.util.Objects.hash(panelW, System.identityHashCode(font), avatar,
                bubbleSizePx, receiveImages, imageVersion, reloadGen);
        }
    }

    private HeightKey currentHeightKey() {
        return new HeightKey(panelW, textRenderer, Appearance.avatarSize(),
            Appearance.bubbleSizePx(), ChatBubbleClientSetup.config().receiveImages(),
            ImageLoader.version(), layoutReloadGen);
    }

    // Freeze dimensions for this walk. Rendering may start loads or evict textures.
    private void ensureHeightCache() {
        HeightKey key = currentHeightKey();
        if (key.equals(lastHeightKey)) return;
        if (key.sameLayout(lastHeightKey)) {
            msgHeightCache.refreshImages(ref -> imageEdgeHeight(ref.url(), ref.name(), ref.emote()));
        } else {
            msgHeightCache.clear();
        }
        messageLayout.invalidate();
        lastHeightKey = key;
    }

    private final Map<ChatMessageStore.ChatMessage, BracketCodec.ParseResult> imageParseCache =
        new IdentityHashMap<>();
    private int uploadToastTicks = 0;
    /** Upload-in-progress hint; set while a job is running, cleared on completion. */
    private int uploadBusyTicks = 0;

    private final UploadQueue uploadQueue =
        new UploadQueue(new UploadQueue.Callbacks() {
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
                if (!deferUpload(conversation, url)) sendUploaded(url, -1, null);
            }
            @Override public void onSendText(UploadQueue.UploadJob job, String text) {
                if (!deferUpload(job.conversation(), text, job)) sendUploaded(text, job.replyIndex(), job.reply());
            }
            @Override public void onInputImage(String conversation, String code) {
                if (!deferUpload(conversation, code)) appendUpload(code);
            }
            @Override public void onRestoreInput(UploadQueue.UploadJob job) {
                if (deferUpload(job.conversation(), job.pendingText(), job)) return;
                if (chatField.getText().isEmpty() && replyMessage == null) {
                    replyTargetIndex = job.replyIndex();
                    replyMessage = job.reply();
                }
                appendUpload(job.pendingText());
            }
        });
    private static final int EMOTE_MAX_SIZE = 32;


    private final List<int[]> bubbleRects = new ArrayList<>();
    private final List<ClickableSpan> clickableSpans = new ArrayList<>();
    private final List<TextSpan> textSpans = new ArrayList<>();
    private final ChatTextSelection textSelection = new ChatTextSelection();

    private double selectionStartX;
    private double selectionStartY;

    private int replyTargetIndex = -1;
    private ChatMessageStore.ChatMessage replyMessage;
    private record Draft(String text, int index, ChatMessageStore.ChatMessage reply) {}
    private final java.util.Map<String, Draft> drafts = new java.util.HashMap<>();
    private int copyToastTicks;
    /** Translation key of the currently shown info toast (e.g. copied / history cleared). */
    private String toastText;

    private long animStart;
    private boolean closing;
    private long settingsOpenAt;
    private boolean openingAnnouncement;
    private float closePanelFrom;
    private final UiFeedback feedback = new UiFeedback();
    private static final int ANIM_MS = UiFeedback.CHAT_MS;
    private static final int NOTIF_H = 14;
    private int newMessageCount;
    private boolean hasNewMentionOrQuote;
    private int latestMentionIndex = -1;
    private int lastSeenMessageCount;
    private int notifCountLeft, notifCountRight;
    private int notifMentionLeft = -1, notifMentionRight = -1;
    private int notifBarTextY;

    public ChatBubbleScreen(String initialText) {
        super("", false);
        this.initialText = initialText;
    }

    private static void restoreEditor(TextFieldWidget old, TextFieldWidget field) {
        field.setText(old.getText());
        field.setCursor(old.getCursor(), false);
        field.setSelectionEnd(((EditorAccessor) old).e33chat$anchor());
    }

    @Override
    protected void init() {
        settingsOpenAt = 0;
        var previous = new TextFieldWidget[]{chatField, sidebarSearchBox, quickChatInput, searchInput, groupCreateInput};
        inputDragTarget = null;
        var screenWindow = client.getWindow();
        viewport = UiViewport.fit(screenWindow.getFramebufferWidth(), screenWindow.getFramebufferHeight(),
                screenWindow.getScaleFactor(), ChatBubbleClientSetup.config().uiScale());
        width = viewport.width();
        resizingList = resizingPanel = false;
        listWidth = ComposerLayout.listWidth(width, ChatBubbleClientSetup.config().sidebarWidth());
        height = viewport.height();
        // The chat panel no longer hides the vanilla HUD. It is a left-aligned
        // column (~40% of the screen), so the hotbar, status effects and
        // HUD-drawn tooltips mostly sit outside it anyway; hiding them took the
        // hotbar away for no visible benefit. The config screens still hide the
        // HUD (full-width translucent background). Never use options.hudHidden
        // for this — that is the F1 flag and also removes the hand.
        if (currentDraft == null) currentDraft = draftKey();
        ChatMessageStore.setScreenOpen(true);
        if (previous[0] == null) {
            historyPos = historySize();
            animStart = Util.getMeasuringTimeMs();
            firstRender = true;
            closing = false;
        }

        int physicalW = ChatBubbleClientSetup.config().panelWidth();
        double guiScale = viewport.pixels();
        sidebarOpen = sidebarPreferred && ComposerLayout.fitsSidebar(width);
        if (sidebarOpen) {
            panelX = sidebarWidth();
            sidebarAnimating = false; // sidebar is already in place; the panel's
            // own open animation (by style) handles its entrance — don't let the
            // sidebar state machine re-drive panelX (slides the whole panel)
        } else {
            panelX = 0;
            sidebarAnimating = false;
            sidebarTargetOpen = false;
        }
        panelW = computePanelWidth(physicalW, guiScale, width, panelX, ChatBubbleClientSetup.config().panelFullscreen());
        titleY = 0;
        msgTop = titleY + TITLE_H + ComposerLayout.messageInset(ComposerLayout.CONVERSATION_RADIUS);
        barTop = height - BAR_H - ComposerLayout.bottomInset(ComposerLayout.CONVERSATION_RADIUS);
        msgBottom = Math.max(0, barTop + ComposerLayout.BUTTON + ComposerLayout.GAP);

        int ibY = composer().editorY() - UiTokens.TIGHT;
        inputY = ibY;
        inputX = composer().inputX();
        int inputW = composer().inputWidth();

        chatField = new TextFieldWidget(textRenderer, inputX, ibY + UiTokens.TIGHT, inputW, INPUT_H, Text.literal(""));
        chatField.setMaxLength(com.niuqu.e33chat.image.UploadDraft.LIMIT);
        chatField.setDrawsBackground(false);
        int editColor = theme().light() ? c().textSecondary() : c().textPrimary();
        chatField.setEditableColor(editColor);
        chatField.setUneditableColor(c().textMuted());
        if (previous[0] != null) restoreEditor(previous[0], chatField);
        else chatField.setText(initialText.isEmpty() && ChatBubbleClientSetup.config().preserveInput() && draftKey().equals(savedConversation) && !savedInput.isEmpty() ? savedInput : initialText);
        chatField.setChangedListener(this::onInputEdited);
        chatField.setFocusUnlocked(true);
        addDrawableChild(chatField);

        int cmdBgAlpha = theme().light() ? 0x99 : 0xDD;
        commandSuggestions = new ChatInputSuggestor(client, this, chatField, textRenderer,
            false, false, 0, com.niuqu.e33chat.render.CommandPanel.LIMIT, true, ChatBubbleTheme.alphaBlend(c().panelBg(), cmdBgAlpha));
        // Keep Tab in command completion when no other destination is available.
        commandSuggestions.setCanLeave(false);
        commandSuggestions.setWindowActive(true);
        commandSuggestions.refresh();


        sidebarSearchBox = new com.niuqu.e33chat.config.DesktopField(textRenderer, 10, ComposerLayout.SEARCH_Y, listWidth - 24, SIDEBAR_SEARCH_H, Text.literal(""));
        sidebarSearchBox.setMaxLength(20);
        sidebarSearchBox.setDrawsBackground(false);
        sidebarSearchBox.setEditableColor(editColor);
        sidebarSearchBox.setUneditableColor(editColor);
        if (previous[1] != null) restoreEditor(previous[1], sidebarSearchBox);
        sidebarSearchBox.setVisible(sidebarOpen);
        sidebarSearchBox.setChangedListener(s -> sidebarPane.setOffset(0));
        sidebarSearchBox.setFocusUnlocked(true);
        if (sidebarOpen) sidebarSearchBox.setX(ComposerLayout.RAIL + 12);
        addDrawableChild(sidebarSearchBox);

        quickChatInput = new com.niuqu.e33chat.config.DesktopField(textRenderer, 0, 0, QUICK_CHAT_W - UiTokens.LG, 12, Text.translatable("e33chat.menu.quick_chat"));
        quickChatInput.setMaxLength(256);
        quickChatInput.setDrawsBackground(false);
        quickChatInput.setEditableColor(editColor);
        quickChatInput.setUneditableColor(c().textMuted());
        if (previous[2] != null) restoreEditor(previous[2], quickChatInput);
        quickChatInput.setVisible(previous[2] != null && previous[2].visible);
        quickChatInput.setFocusUnlocked(true);
        addDrawableChild(quickChatInput);

        searchInput = new com.niuqu.e33chat.config.DesktopField(textRenderer, 0, 0, 160, 12, Text.translatable("e33chat.menu.search"));
        searchInput.setMaxLength(128);
        searchInput.setDrawsBackground(false);
        searchInput.setEditableColor(editColor);
        searchInput.setUneditableColor(c().textMuted());
        if (previous[3] != null) restoreEditor(previous[3], searchInput);
        searchInput.setVisible(previous[3] != null && previous[3].visible);
        searchInput.setChangedListener(this::onSearchEdited);
        searchInput.setFocusUnlocked(true);
        addDrawableChild(searchInput);

        groupCreateInput = new com.niuqu.e33chat.config.DesktopField(textRenderer, 0, 0, 120, 12, Text.translatable("e33chat.group.create_placeholder"));
        groupCreateInput.setMaxLength(12);
        groupCreateInput.setDrawsBackground(false);
        groupCreateInput.setEditableColor(editColor);
        groupCreateInput.setUneditableColor(c().textMuted());
        if (previous[4] != null) restoreEditor(previous[4], groupCreateInput);
        groupCreateInput.setVisible(previous[4] != null && previous[4].visible);
        groupCreateInput.setFocusUnlocked(true);
        addDrawableChild(groupCreateInput);

        setFocused(chatField);
        // The chat field's initial text is set before setChangedListener binds,
        // so the open-time value (e.g. "/" from the chat key) never flows through
        // onInputEdited — sync it once so the IMBlocker IME state is correct.
        onInputEdited(chatField.getText());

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
    }

    public static float cropAspect(int width, int height, double scale, int physicalWidth, boolean fullscreen) {
        int dock = sidebarPreferred && ComposerLayout.fitsSidebar(width)
            ? ComposerLayout.RAIL + ComposerLayout.listWidth(width, ChatBubbleClientSetup.config().sidebarWidth()) : 0;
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
        int physicalW = resizingPanel ? draggedWidth : ChatBubbleClientSetup.config().panelWidth();
        double guiScale = viewport.pixels();
        panelW = computePanelWidth(physicalW, guiScale, width, panelX, !resizingPanel && ChatBubbleClientSetup.config().panelFullscreen());
        titleY = 0;
        msgTop = titleY + TITLE_H + ComposerLayout.messageInset(ComposerLayout.CONVERSATION_RADIUS);
        barTop = height - BAR_H - ComposerLayout.bottomInset(ComposerLayout.CONVERSATION_RADIUS);
        msgBottom = Math.max(0, barTop + ComposerLayout.BUTTON + ComposerLayout.GAP);

        int ibY = composer().editorY() - UiTokens.TIGHT;
        inputY = ibY;
        inputX = composer().inputX();
        int inputW = composer().inputWidth();

        if (chatField != null) {
            chatField.setX(inputX);
            chatField.setWidth(inputW);
            chatField.setY(ibY + UiTokens.TIGHT);
        }
    }

    private String getDisplayTitle() {
        if (whisperPartner != null) return whisperPartner;
        return Text.translatable("e33chat.sidebar.public").getString();
    }

    private float getSidebarAnimProgress() {
        if (!ChatBubbleClientSetup.config().animationEnabled()) return sidebarOpen ? 1f : 0f;
        if (sidebarAnimating) {
            long elapsed = Util.getMeasuringTimeMs() - sidebarAnimStart;
            float t = MathHelper.clamp((float) elapsed / ComposerLayout.SLIDE_MS, 0f, 1f);
            float progress = ComposerLayout.slide(t);
            return sidebarTargetOpen ? progress : 1.0f - progress;
        }
        if (!sidebarOpen) return 0f;
        return getAnimProgress(); // follow the panel's open animation
    }

    private int paintedSidebarX;

    private int getSidebarScreenX() {
        return paintedSidebarX;
    }

    private int sidebarOffset(int panelOffset) {
        if (!sidebarAnimating) return panelOffset;
        int revealed = ComposerLayout.fitsSidebar(width) ? panelX : Math.round(getSidebarAnimProgress() * sidebarWidth());
        return panelOffset + revealed - sidebarWidth();
    }

    private void tickSidebarAnimation() {
        if (!sidebarAnimating) return;
        long elapsed = Util.getMeasuringTimeMs() - sidebarAnimStart;
        float t = MathHelper.clamp((float) elapsed / ComposerLayout.SLIDE_MS, 0f, 1f);
        if (t >= 1f) {
            sidebarAnimating = false;
            sidebarOpen = sidebarTargetOpen;
            if (ComposerLayout.fitsSidebar(width)) sidebarPreferred = sidebarOpen;
            panelX = sidebarOpen && ComposerLayout.fitsSidebar(width) ? sidebarWidth() : 0;
            sidebarSearchBox.setX(ComposerLayout.RAIL + 12);
            sidebarSearchBox.setVisible(sidebarOpen);
            if (!sidebarOpen && sidebarSearchBox.isFocused()) setFocused(chatField);
            rebuildLayout();
            return;
        }
        float progress = getSidebarAnimProgress();
        panelX = ComposerLayout.fitsSidebar(width) ? (int) (sidebarWidth() * progress) : 0;
        sidebarSearchBox.setVisible(progress > 0.01f);
        rebuildLayout();
    }

    private static void cardTitle(DrawContext g, String name, ChatMessageStore.ChatMessage latest,
                                  int width, int y, int ink, int muted) {
        int available = ComposerLayout.nameWidth(width, false);
        int center = y + (latest == null ? ComposerLayout.ROW / 2 : UiTokens.SECTION);
        if (latest != null) {
            String clock = com.niuqu.e33chat.render.ChatClock.cardTime(latest.time(), ChatBubbleClientSetup.config().twelveHour());
            int timeWidth = UiLabel.labelWidth(clock, DesktopLabels.Style.META);
            UiLabel.draw(g, clock, DesktopLabels.Style.META, width - ComposerLayout.HEAD_X, center, timeWidth, muted, true);
            available -= timeWidth + UiTokens.SM;
        }
        UiLabel.draw(g, name, DesktopLabels.Style.CARD_NAME, ComposerLayout.NAME_OFFSET, center, available, ink, false);
    }

    private static final int SIDEBAR_SEARCH_H = ComposerLayout.SEARCH_HEIGHT;

    private void renderSidebar(DrawContext g, int mouseX, int mouseY, float alpha) {
        rows = sidebarRows();
        sidebarPane.tick(sidebarMaxScroll, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int y = 2;
        int itemH = SIDEBAR_ITEM_H;

        int ink = ChatBubbleTheme.alphaBlend(c().textPrimary(), Math.round(255*alpha));
        int muted = ChatBubbleTheme.alphaBlend(c().textMuted(), Math.round(255*alpha));
        UiLabel.draw(g, Text.translatable(rows.contacts() ? "e33chat.sidebar.contacts" : "e33chat.sidebar.chats").getString(), DesktopLabels.Style.HEADING,
            UiFeedback.INSET, ComposerLayout.HEADER_CENTER, listWidth - 2 * UiFeedback.INSET, ink, false);
        int sbx = UiFeedback.INSET;
        int sby = ComposerLayout.SEARCH_Y;
        int sbw = listWidth - 2 * sbx;
        int sbh = SIDEBAR_SEARCH_H;
        boolean hoverSearch = mouseX >= sbx && mouseX < sbx + sbw && mouseY >= sby && mouseY < sby + sbh;
        float focus = feedback.level("filter", UiFeedback.Family.FIELD, hoverSearch, sidebarSearchBox.isFocused());
        RoundRectRenderer.field(g, sbx, sby, sbw, sbh, c(), focus, alpha);
        if (sidebarSearchBox.getText().isEmpty() && !sidebarSearchBox.isFocused()) {
            UiLabel.draw(g, Text.translatable(rows.contacts() ? "e33chat.sidebar.search" : "e33chat.sidebar.search_chats").getString(), DesktopLabels.Style.LABEL,
                sbx + UiTokens.MD, sby + ComposerLayout.FIELD/2, sbw - 2*UiTokens.MD, muted, false);
        }
        y = sby + sbh + ComposerLayout.ROW_GAP;

        int nameX = ComposerLayout.NAME_OFFSET;
        if (rows.world()) {
            boolean isPublic = whisperPartner == null;
            boolean hoverTab = mouseX >= 0 && mouseX < listWidth && mouseY >= y && mouseY < y + itemH;
            RoundRectRenderer.flatCard(g, sbx, y, sbx+sbw, y+itemH, UiTokens.SURFACE_RADIUS,
                    feedback.conversation(c(), "public", isPublic, hoverTab, alpha));
            ChatSidebar.drawChatIcon(g, ComposerLayout.HEAD_X, y + UiTokens.MD, ComposerLayout.HEAD, c().textPrimary(), alpha);
            String publicLabel = Text.translatable("e33chat.sidebar.public").getString();
            ChatMessageStore.ChatMessage latestPub = ChatMessageStore.getLatestPublicMessage();
            cardTitle(g, publicLabel, latestPub, listWidth, y, ink, muted);
            if (latestPub != null) {
                int previewMaxW = ComposerLayout.nameWidth(listWidth, false);
                String preview = ChatSidebar.preview(latestPub);
                UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, y + ComposerLayout.PREVIEW_CENTER, previewMaxW, muted, false);
            }
            y += itemH + ComposerLayout.ROW_GAP;
        }
        y = rows.top();

        if (client.player != null && client.player.networkHandler != null) {
            int startY = y;
            int visibleBottom = height;
            int totalH = rows.height();
            if (visibleBottom <= startY) {
                sidebarMaxScroll = 0;
                sidebarPane.setOffset(0);
                return;
            }
            if (totalH == 0) {
                sidebarMaxScroll = 0;
                sidebarPane.setOffset(0);
                ChatSidebar.drawNoPlayers(g, listWidth, startY, visibleBottom, muted);
            } else {
                int maxSideScroll = Math.max(0, totalH - (visibleBottom - startY));
                sidebarMaxScroll = maxSideScroll;
                if (sidebarPane.offset() > maxSideScroll) sidebarPane.setOffset(maxSideScroll);

                // Scissors are in screen space; the rail, slide and zoom are in the pose.
                g.enableScissor(0, startY, listWidth, visibleBottom);
                int scrollY = startY - sidebarPane.offset();
                for (String name : rows.names()) {
                    if (scrollY + itemH > startY && scrollY < visibleBottom) {
                        boolean sel = name.equals(whisperPartner);
                        boolean hoverRow = mouseY >= startY && mouseY < visibleBottom && mouseX >= 0 && mouseX < listWidth && mouseY >= scrollY && mouseY < scrollY + itemH;
                        RoundRectRenderer.flatCard(g, sbx, scrollY, sbx+sbw, scrollY+itemH, UiTokens.SURFACE_RADIUS,
                                feedback.conversation(c(), "player:" + name, sel, hoverRow, alpha));

                        Identifier skin = com.niuqu.e33chat.render.SkinResolver.getSkin(rows.skins().get(name), name);
                        drawPlayerHead(g, skin, ComposerLayout.HEAD_X, scrollY + (ComposerLayout.ROW - ComposerLayout.HEAD) / 2,
                                ComposerLayout.HEAD, ComposerLayout.HEAD + 2 * UiTokens.AVATAR_OUTSET, alpha);

                        var latest = ChatMessageStore.getLatestWhisperWith(name);
                        cardTitle(g, name, latest, listWidth, scrollY, ink, muted);
                        int count = ChatMessageStore.unreadWhispers(name);
                        int center = scrollY + ComposerLayout.PREVIEW_CENTER;
                        int previewWidth = ComposerLayout.nameWidth(listWidth, false);
                        if (count > 0) {
                            String badge = count > 99 ? "99+" : Integer.toString(count);
                            int h = UiTokens.XL;
                            int w = Math.max(h, UiLabel.labelWidth(badge, DesktopLabels.Style.STRONG) + UiTokens.SM);
                            int right = listWidth - ComposerLayout.HEAD_X;
                            RoundRectRenderer.circular(g, right-w, center-h/2, right, center+h/2, h/2f,
                                    ChatBubbleTheme.alphaBlend(0xffe33843, Math.round(255 * alpha)));
                            UiLabel.centered(g, badge, DesktopLabels.Style.STRONG, right-w/2, center, w,
                                    ChatBubbleTheme.alphaBlend(0xffffffff, Math.round(255 * alpha)));
                            previewWidth -= w + UiTokens.SM;
                        }
                        if (latest != null) {
                            String preview = ChatSidebar.preview(latest, rows.contacts());
                            UiLabel.draw(g, preview, DesktopLabels.Style.META, nameX, center, previewWidth, muted, false);
                        }
                    }
                    scrollY += itemH + ComposerLayout.ROW_GAP;
                }
                if (!rows.contacts()) {
                    UiLabel.centered(g, Text.translatable(rows.world() || !rows.names().isEmpty() ? "e33chat.sidebar.end" : "e33chat.sidebar.no_chats").getString(),
                            sbx + sbw / 2, scrollY + 10, sbw, muted);
                }
                g.disableScissor();
            }
        }
    }

    private void insertMention(String name) {
        String text = chatField.getText();
        int atIdx = text.lastIndexOf('@');
        chatField.setText(text.substring(0, atIdx) + "@" + name + " ");
        chatField.setCursorToEnd(false);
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
                if (ModernUIEmojiCompat.replaceIn(chatField)) {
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
        if (atIdx >= 0 && !text.startsWith("/") && client.player != null && client.player.networkHandler != null) {
            String after = text.substring(atIdx + 1);
            if (!after.contains(" ")) {
                mentionFilter = after.toLowerCase();
                mentionCandidates.clear();
                for (var info : client.player.networkHandler.getPlayerList()) {
                    String name = info.getProfile().name();
                    if (name.toLowerCase().contains(mentionFilter))
                        mentionCandidates.add(name);
                }
                mentionCandidates.sort(String::compareToIgnoreCase);
                mentionIdx = 0;
                showMentions = !mentionCandidates.isEmpty();
            }
        }
        if (commandSuggestions != null) {
            // Vanilla onChatFieldUpdate parity: re-activate the suggestion
            // window on every text change. Without this, the 2.4.7 history
            // fix (setWindowActive(false) when filling from history) would
            // leave the window disabled forever and completion would never
            // pop up again (nor would command text lose its red error tail).
            commandSuggestions.setWindowActive(!text.equals(initialText));
            commandSuggestions.refresh();
        }
        // IMBlocker listens to vanilla ChatScreen.onChatFieldUpdate, which we
        // bypass; mirror its command-detection hook so the IME still switches
        // to English while typing a command. No-op when IMBlocker is absent.
        IMBlockerCompat.setCommandMode(chatField, text.startsWith("/"));
    }

    private void onSearchEdited(String text) {
        if (suppressInputChange) return;
        searchMatches.clear();
        searchMatchIdx = -1;
        searchHighlightIndex = -1;
        if (text.isEmpty()) return;
        String lower = text.toLowerCase();
        var msgs = ChatMessageStore.conversation(whisperPartner);
        for (int i = 0; i < msgs.size(); i++) {
            var msg = msgs.get(i);
            if (msg == null) continue;
            if (msg.content().getString().toLowerCase().contains(lower)
                || (msg.senderName() != null && msg.senderName().getString().toLowerCase().contains(lower)))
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
        if (whisperPartner != null) ChatMessageStore.clearUnreadWhisper(whisperPartner);
        if (settingsOpenAt != 0 && !closing && Util.getMeasuringTimeMs() >= settingsOpenAt) {
            settingsOpenAt = 0;
            if (openingAnnouncement) com.niuqu.e33chat.config.AnnouncementScreen.open(this);
            else client.setScreen(new ChatBubbleConfigScreen(this));
            return;
        }
        if (copyToastTicks > 0) copyToastTicks--;
        if (copyToastTicks <= 0) toastText = null;
        settingsMenu.maybeExpire(Util.getMeasuringTimeMs());
        if (uploadToastTicks > 0) uploadToastTicks--;
        finishPopupClose(previewClose, UiTokens.POPUP_CLOSE_MS, () -> { previewClose = 0; preview.close(); });
        finishPopupClose(presetsClose, () -> { presetsClose = 0; presetsOpen = false; });
        finishPopupClose(contextClose, this::hideContext);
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
        if (closing && Util.getMeasuringTimeMs() - animStart >= ANIM_MS)
            client.setScreen(null);
    }

    @Override
    public void renderBackground(DrawContext g, int mouseX, int mouseY, float delta) {
        // no-op: disable vanilla blur
    }

    private float getAnimProgress() {
        if (!ChatBubbleClientSetup.config().animationEnabled()) return 1.0f;
        long elapsed = Util.getMeasuringTimeMs() - animStart;
        float t = MathHelper.clamp((float) elapsed / ANIM_MS, 0f, 1f);
        return closing ? closePanelFrom * ComposerLayout.slide(1 - t) : ComposerLayout.slide(t);
    }

    private float getBarAlpha() { return getAnimProgress(); }

    private UiFeedback.PopupPose settingsPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose emojiPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose quickPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose searchPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose groupPose = UiFeedback.PopupPose.HIDDEN;
    private UiFeedback.PopupPose presetsPose = UiFeedback.PopupPose.HIDDEN;

    private void openContext(boolean avatar) {
        contextStart = Util.getMeasuringTimeMs();
        contextClose = 0;
        contextPose = UiFeedback.PopupPose.HIDDEN;
        var msg = avatar ? ChatMessageStore.getMessageAt(contextAvatarIndex) : null;
        boolean blocked = msg != null && BlockList.isPlayerBlocked(msg.rawPlayerName(), msg.senderName(), ChatBubbleClientSetup.config().blockedPlayers());
        String[] keys = avatar ? new String[]{ChatMessageStore.useTpa() ? "tpa" : "tp", "whisper", blocked ? "unblock" : "block", "profile"}
                               : new String[]{"copy", "quote"};
        contextWidth = ComposerLayout.menuWidth(panelW, key -> UiLabel.labelWidth(
                Text.translatable("e33chat.context." + key).getString(), DesktopLabels.Style.LABEL), keys);
    }

    private void hideContext() {
        contextMsgIndex = contextAvatarIndex = -1;
        contextClose = 0;
        contextPose = UiFeedback.PopupPose.HIDDEN;
    }

    private void closeContext() {
        if (contextClose == 0) beginPopupClose(time -> contextClose = time, this::hideContext);
    }

    private void updatePopupPoses() {
        contextPose = contextMsgIndex >= 0 || contextAvatarIndex >= 0
                ? feedback.context(contextStart, contextClose)
                : UiFeedback.PopupPose.HIDDEN;
        AnimationStyle style = AnimationStyle.SLIDE;
        settingsPose = settingsMenu.visible ? feedback.popup(style, settingsAnimStart, settingsCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        emojiPose = emojiPanel.visible ? feedback.popup(style, emojiAnimStart, emojiCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        quickPose = quickChatPanel.visible ? feedback.popup(style, quickAnimStart, quickCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        searchPose = searchPanel.visible ? feedback.popup(style, searchAnimStart, searchCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        groupPose = groupBrowser.visible ? feedback.popup(style, groupAnimStart, groupCloseStart, width, height) : UiFeedback.PopupPose.HIDDEN;
        previewPose = preview.active() ? feedback.preview(style, previewStart, previewClose) : UiFeedback.PopupPose.HIDDEN;
        presetsPose = presetsOpen ? feedback.popup(style, presetsStart, presetsClose, width, height) : UiFeedback.PopupPose.HIDDEN;
    }

    @FunctionalInterface
    private interface PopupRenderer { void draw(float alpha, int x, int y); }

    private void renderPopupWithAnim(DrawContext g, UiFeedback.PopupPose pose, int x, int y, PopupRenderer renderer) {
        if (!pose.visible()) return;
        g.getMatrices().pushMatrix();
        g.getMatrices().translate(pose.dx(), pose.dy());
        g.getMatrices().scale(pose.scale(), pose.scale());
        renderer.draw(pose.alpha(), (int) Math.floor(pose.x(x)), (int) Math.floor(pose.y(y)));
        g.getMatrices().popMatrix();
    }

    /** 开始弹层关闭动画（D07-6）：动画关/风格 NONE 时立即隐藏，否则 150ms 后由 tick 隐藏。 */
    private void beginPopupClose(java.util.function.LongConsumer setCloseStart, Runnable hide) {
        if (!ChatBubbleClientSetup.config().animationEnabled()) {
            setCloseStart.accept(0);
            hide.run();
            return;
        }
        setCloseStart.accept(Util.getMeasuringTimeMs());
    }

    /** tick 调用：关闭动画到期后真正隐藏（D07-6）。 */
    private void finishPopupClose(long closeStart, Runnable hide) {
        finishPopupClose(closeStart, UiTokens.POPUP_CLOSE_MS, hide);
    }

    private void finishPopupClose(long closeStart, int duration, Runnable hide) {
        if (closeStart > 0 && Util.getMeasuringTimeMs() - closeStart >= duration) {
            hide.run();
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyInput input) {
        int keyCode = input.key(), scanCode = input.scancode(), modifiers = input.modifiers();
        if (preview.active()) {
            if (keyCode == 256) closePreview();
            return true;
        }
        if (keyCode == 256 && (contextMsgIndex >= 0 || contextAvatarIndex >= 0)) {
            closeContext();
            return true;
        }
        if (presetsOpen && presetsClose == 0) { if (keyCode == 256) closePresets(); return true; }
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_C && (modifiers & 0x2) != 0
            && textSelection.hasSelection()) {
            String copied = textSelection.copyText(textSpans);
            if (!copied.isEmpty()) {
                client.keyboard.setClipboard(copied);
                showToast("e33chat.toast.copied");
            }
            return true;
        }
        // Ctrl+V with an image in the clipboard uploads it and inserts the code;
        // on the custom-emote tab it adds the image to the emote pack instead.
        if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_V && (modifiers & 0x2) != 0) {
            // Text paste must stay on the text field path. Only try the AWT image
            // path when the GLFW clipboard has no text, so Ctrl+V text paste is
            // never delayed or disturbed by the background clipboard probe.
            boolean hasText = client.keyboard.getClipboard() != null
                && !client.keyboard.getClipboard().isEmpty();
            if (!hasText && emojiPanel.visible && emojiPanel.tab == 2) {
                addClipboardEmote();
            } else if (!hasText) {
                startUploadFromClipboard();
            }
        }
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
            setFocused(chatField);
            return true;
        }
        if (searchPanel.visible && keyCode == 256) { closeSearchPanel(); return true; }
        if (groupBrowser.visible && keyCode == 256) { closeGroupBrowser(); return true; }

        if (searchPanel.visible && searchMatches.isEmpty() && (keyCode == 257 || keyCode == 335)) { closeSearchPanel(); return true; }
        if (searchPanel.visible && !searchMatches.isEmpty()) {
            if (keyCode == 265) {
                searchMatchIdx = searchMatchIdx > 0 ? searchMatchIdx - 1 : searchMatches.size() - 1;
                searchHighlightIndex = searchMatches.get(searchMatchIdx);
                jumpToMessage(searchHighlightIndex); return true;
            }
            if (keyCode == 264) {
                searchMatchIdx = searchMatchIdx < searchMatches.size() - 1 ? searchMatchIdx + 1 : 0;
                searchHighlightIndex = searchMatches.get(searchMatchIdx);
                jumpToMessage(searchHighlightIndex); return true;
            }
            if (keyCode == 257 || keyCode == 335) { closeSearchPanel(); return true; }
        }

        if (keyCode == 256 && contacts && sidebarOpen) {
            showContacts(false);
            return true;
        }
        if (sidebarSearchBox.isFocused()) {
            if (keyCode == 256 || keyCode == 257 || keyCode == 335) {
                sidebarSearchBox.setFocused(false); setFocused(chatField); return true;
            }
        }

        if (showMentions) {
            if (keyCode == 258) { insertMention(mentionCandidates.get(mentionIdx)); return true; }
            if (keyCode == 256) { showMentions = false; mentionNavigated = false; return true; }
            if (keyCode == 265) { mentionIdx = mentionIdx > 0 ? mentionIdx - 1 : mentionCandidates.size() - 1; mentionNavigated = true; return true; }
            if (keyCode == 264) { mentionIdx = mentionIdx < mentionCandidates.size() - 1 ? mentionIdx + 1 : 0; mentionNavigated = true; return true; }
            if (keyCode == 257 || keyCode == 335) {
                // Only apply the highlighted candidate when the player actually
                // navigated it (arrow keys); otherwise Enter just sends the text.
                if (mentionNavigated) { insertMention(mentionCandidates.get(mentionIdx)); return true; }
            }
        }

        if (commandsActive() && commandSuggestions != null && commandSuggestions.keyPressed(input))
            return true;
        if (keyCode == 256 && !choices.isEmpty()) { choices.clear(); return true; }
        if (keyCode == 256 && dismissDrawer()) return true;
        if (keyCode == 256 && replyTargetIndex >= 0) { clearReply(); return true; }
        if (keyCode == 256) { close(); return true; }
        if (groupCreateInput != null && groupCreateInput.isFocused() && (keyCode == 257 || keyCode == 335)) {
            String name = groupCreateInput.getText().trim();
            if (!name.isEmpty()) {
                groupCreateInput.setText("");
                com.niuqu.e33chat.network.GroupActionPayload.send(
                    com.niuqu.e33chat.network.GroupActionPayload.CREATE, name);
                // 与点击[创建]一致：切到新群页签并收起弹层
                switchTab(name);
                closeGroupBrowser();
            }
            return true;
        }
        if (quickChatInput.isFocused() && (keyCode == 257 || keyCode == 335)) {
            String text = quickChatInput.getText().trim();
            if (!text.isEmpty()) {
                var phrases = new ArrayList<>(ChatBubbleClientSetup.config().quickChatPhrases());
                phrases.add(text);
                if (!ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withQuickChatPhrases(phrases))) return true;
                quickChatInput.setText("");
            }
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            sendMessage(); return true;
        }
        if (keyCode == 265 && this.getFocused() == chatField) { setChatFromHistory(-1); return true; }
        if (keyCode == 264 && this.getFocused() == chatField) { setChatFromHistory(1); return true; }

        // 不调 super.keyPressed（= ChatScreen，内部访问 package-private chatInputSuggestor = null → NPE）。
        // self 实现 Screen.keyPressed 等价分发：先给 focused widget（chatField TextFieldWidget 处理
        // backspace/删除/左右/Home/End/Ctrl+A/C/V/X），再 Tab/箭头焦点导航。
        if (this.getFocused() != null && this.getFocused().keyPressed(input))
            return true;
        net.minecraft.client.gui.navigation.GuiNavigation nav = switch (keyCode) {
            case 258 -> new net.minecraft.client.gui.navigation.GuiNavigation.Tab(!input.hasShift());
            case 262 -> new net.minecraft.client.gui.navigation.GuiNavigation.Arrow(net.minecraft.client.gui.navigation.NavigationDirection.RIGHT);
            case 263 -> new net.minecraft.client.gui.navigation.GuiNavigation.Arrow(net.minecraft.client.gui.navigation.NavigationDirection.LEFT);
            case 264 -> new net.minecraft.client.gui.navigation.GuiNavigation.Arrow(net.minecraft.client.gui.navigation.NavigationDirection.DOWN);
            case 265 -> new net.minecraft.client.gui.navigation.GuiNavigation.Arrow(net.minecraft.client.gui.navigation.NavigationDirection.UP);
            default -> null;
        };
        if (nav != null) {
            net.minecraft.client.gui.navigation.GuiNavigationPath path = super.getNavigationPath(nav);
            if (path == null && nav instanceof net.minecraft.client.gui.navigation.GuiNavigation.Tab) {
                // Do not drop editor focus on Tab when there is nowhere to navigate.
                if (this.getFocused() != chatField) {
                    this.blur();
                    path = super.getNavigationPath(nav);
                }
            }
            if (path != null) this.switchFocus(path);
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (preview.active()) {
            if (previewClose == 0) preview.scroll(scrollY);
            return true;
        }
        if (presetsOpen) return true;
        mouseX = painted.unzoomX(viewport.logical(mouseX));
        mouseY = painted.unzoomY(viewport.logical(mouseY));
        if (scrollY != 0 && textSelection.hasSelection()) {
            textSelection.clear();
        }
        int sidebarX = getSidebarScreenX();
        if ((sidebarOpen || sidebarAnimating) && mouseX >= sidebarX && mouseX < sidebarX + sidebarWidth()) {
            sidebarPane.wheel(scrollY, ComposerLayout.ROW + ComposerLayout.ROW_GAP, sidebarMaxScroll, 120);
            return true;
        }
        if (groupBrowser.visible) {
            if (groupPose.visible() && groupBrowser.isClickOnPanel(groupPose.x(mouseX - painted.offset()), groupPose.y(mouseY)))
                groupBrowser.scroll(scrollY);
            return true;
        }
        if (emojiPanel.visible) { emojiPanel.handleScroll(scrollY, panelW, composerTop()); return true; }
        if (quickChatPanel.visible) { quickChatPanel.handleScroll(scrollY, composerTop()); return true; }
        if (searchPanel.visible && !searchMatches.isEmpty()) {
            searchMatchIdx = MathHelper.clamp(searchMatchIdx - (int) scrollY, 0, searchMatches.size() - 1);
            searchHighlightIndex = searchMatches.get(searchMatchIdx);
            jumpToMessage(searchHighlightIndex); return true;
        }
        if (showMentions && !mentionCandidates.isEmpty()) {
            mentionIdx = MathHelper.clamp(mentionIdx - (int) scrollY, 0, mentionCandidates.size() - 1);
            mentionNavigated = true;
            return true;
        }
        commandPointerX = (int) mouseX - (isPanelSliding() ? currentPanelOffset() : 0);
        commandPointerY = (int) mouseY;
        if (commandsActive() && commandSuggestions != null && commandSuggestions.mouseScrolled(scrollY)) return true;
        scrollToBottom = false;
        lastScrollTime = Util.getMeasuringTimeMs();
        if (scrollbarDragging || scrollY == 0) return true;
        scrollAnimTo = (float) com.niuqu.e33chat.render.SmoothScrollPane.wheelTarget(
            scrollOffset, scrollAnimTo, scrollAnimActive, scrollY * Appearance.bubbleSizePx(), maxScroll);
        scrollAnimFrom = scrollOffset;
        scrollAnimStart = lastScrollTime;
        scrollAnimDuration = 120;
        scrollAnimActive = ChatBubbleClientSetup.config().animationEnabled();
        if (!scrollAnimActive) scrollOffset = Math.round(scrollAnimTo);
        return true;
    }

    private boolean overComposerPopup(double x, double y) {
        int top = composerTop();
        if (emojiPose.visible() && emojiPanel.contains(emojiPose.x(x), emojiPose.y(y), panelX, panelW, top)
                || settingsPose.visible() && settingsMenu.visible && settingsMenu.bounds(panelX, panelW, top).contains(settingsPose.x(x), settingsPose.y(y))
                || searchPose.visible() && searchPanel.isClickOnPanel((int) Math.floor(searchPose.x(x)), (int) Math.floor(searchPose.y(y)), panelX, panelW, top)
                || groupPose.visible() && groupBrowser.isClickOnPanel(groupPose.x(x), groupPose.y(y))) return true;
        if (!quickPose.visible() || !quickChatPanel.visible) return false;
        int rows = ComposerLayout.quickChatRows(ChatBubbleClientSetup.config().quickChatPhrases().size(), top);
        return ChatQuickChatPanel.bounds(panelX, panelW, top, rows).contains(quickPose.x(x), quickPose.y(y));
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double mouseX = click.x(), mouseY = click.y();
        int button = click.button();
        if (preview.active()) {
            previewButton = button;
            if (button != 0 || !preview.contains(viewport.logical(mouseX), previewPose.y(viewport.logical(mouseY)))) {
                closePreview();
            }
            return true;
        }
        mouseX = viewport.logical(mouseX);
        mouseY = viewport.logical(mouseY);
        if (presetsOpen) {
            if (presetsClose != 0 || !presetsPose.visible()) return true;
            mouseX = presetsPose.x(mouseX);
            mouseY = presetsPose.y(mouseY);
            if (button == 0) for (var preset : ChatBubbleTheme.values()) {
                if (ComposerLayout.themeRow(height, preset).contains(mouseX, mouseY)) {
                    feedback.press(preset, Util.getMeasuringTimeMs());
                    applyPreset(preset);
                    break;
                }
            }
            closePresets();
            return true;
        }
        mouseX = painted.unzoomX(mouseX);
        mouseY = painted.unzoomY(mouseY);
        if (contextMsgIndex >= 0 || contextAvatarIndex >= 0) {
            if (button == 0 && contextClose == 0 && contextPose.visible()) {
                int y = (int)Math.floor(contextPose.y(mouseY));
                if (contextAvatarIndex >= 0) handleAvatarContextClick((int)mouseX, y);
                else handleContextClick((int)mouseX, y);
            }
            closeContext();
            return true;
        }
        double origX = mouseX; // Editor widgets already carry the slide offset.
        if (isPanelSliding()) mouseX -= currentPanelOffset();
        // Sidebar clicks
        int sidebarX = getSidebarScreenX();
        boolean overSidebar = (sidebarOpen || sidebarAnimating) && origX >= sidebarX && origX < sidebarX + sidebarWidth();
        if (button == 0 && !overSidebar && panelEdge(origX)) {
            resizingPanel = true;
            resizeStart = (int) origX;
            resizeWidth = panelW;
            draggedWidth = ComposerLayout.draggedPanelWidth(panelW, 0, width - panelX, viewport.pixels());
            setDragging(true);
            return true;
        }
        if (button == 0 && overSidebar && !sidebarAnimating && origX >= sidebarX + sidebarWidth() - 4) {
            resizingList = true;
            resizeStart = (int) origX;
            resizeWidth = listWidth;
            setDragging(true);
            return true;
        }
        if (origX >= sidebarX + sidebarWidth() && dismissDrawer()) return true;
        if (button == 0 && overSidebar && ChatSidebar.openProfileAt(this, rows, origX - sidebarX,
                mouseY, sidebarPane.offset())) return true;
        if ((sidebarOpen || sidebarAnimating) && origX >= sidebarX && origX < sidebarX + ComposerLayout.RAIL) {
            if (button == 0) {
                if (ComposerLayout.themeButton(height).contains(origX - sidebarX, mouseY)) {
                    feedback.press("rail.theme", Util.getMeasuringTimeMs());
                    openPresets();
                    return true;
                }
                if (ComposerLayout.announcement(height).contains(origX - sidebarX, mouseY)
                        || ComposerLayout.settings(height).contains(origX - sidebarX, mouseY)) {
                    openingAnnouncement = ComposerLayout.announcement(height).contains(origX - sidebarX, mouseY);
                    if (ChatBubbleClientSetup.config().animationEnabled()) {
                        long now = Util.getMeasuringTimeMs();
                        feedback.press(openingAnnouncement ? "rail.announcement" : "rail.settings", now);
                        settingsOpenAt = now + UiFeedback.PRESS_PEAK_MS;
                    } else if (openingAnnouncement) {
                        com.niuqu.e33chat.config.AnnouncementScreen.open(this);
                    } else {
                        client.setScreen(new ChatBubbleConfigScreen(this));
                    }
                    return true;
                }
                if (ComposerLayout.railButton(height, 1).contains(origX - sidebarX, mouseY)) {
                    feedback.press("rail.profile", Util.getMeasuringTimeMs());
                    settingsMenu.visible = false;
            showContacts(true);
                    return true;
                }
                if (ComposerLayout.railButton(height, 0).contains(origX - sidebarX, mouseY)) {
                    feedback.press("rail.public_icon", Util.getMeasuringTimeMs());
                    showContacts(false);
                }
            }
            return true;
        }
        sidebarX += ComposerLayout.RAIL;
        if ((sidebarOpen || sidebarAnimating) && button == 0 && origX >= sidebarX && origX < sidebarX + listWidth) {
            int searchY = ComposerLayout.SEARCH_Y;
            int searchH = SIDEBAR_SEARCH_H;
            if (mouseY >= searchY && mouseY < searchY + searchH) {
                boolean handled = sidebarSearchBox.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(origX, mouseY, button), doubled);
                setFocused(sidebarSearchBox); chatField.setFocused(false);
                if (handled && button == 0) {
                    setDragging(true);
                    inputDragTarget = sidebarSearchBox;
                    inputDragAnchor = inputDragTarget.getCursor();
                }
                return true;
            }
            if (sidebarSearchBox.isFocused()) setFocused(chatField);

            boolean world = rows.world() && mouseY >= SidebarRows.TOP && mouseY < SidebarRows.TOP + ComposerLayout.ROW;
             String name = rows.hit(mouseY, sidebarPane.offset());
             if (world || name != null) {
                 feedback.holdConversation(world ? "public" : "player:" + name, java.util.Objects.equals(name, whisperPartner));
                 switchConversation(name);
                 if (name != null) ChatMessageStore.clearUnreadWhisper(name);
                 sidebarSearchBox.setText("");
                 setFocused(chatField);
                 scrollToBottom = true;
                 return true;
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
            for (String name : mentionCandidates) maxW = Math.max(maxW, UiLabel.bodyWidth(name));
            int popupW = ComposerLayout.popupWidth(maxW + UiTokens.FRAME, panelW);
            if (mouseX >= popupX && mouseX <= popupX + popupW && mouseY >= popupY && mouseY <= popupY + popupH) {
                int relY = (int) mouseY - popupY - UiTokens.XS;
                if (relY < 0 || relY >= popupH-UiTokens.SM) return true;
                int idx = relY / UiFeedback.MENU_ROW;
                int startIdx = Math.max(0, mentionIdx - Math.min(mentionCandidates.size(), 8) + 1);
                idx += startIdx;
                if (idx >= 0 && idx < mentionCandidates.size()) {
                    insertMention(mentionCandidates.get(idx)); return true;
                }
            }
        }

        // Notification bar clicks
        if (!overPopup && button == 0 && newMessageCount > 0) {
            if (mouseX >= notifCountLeft && mouseX <= notifCountRight
                && mouseY >= notifBarTextY && mouseY <= notifBarTextY + textRenderer.fontHeight) {
                scrollToBottom = true; newMessageCount = 0; hasNewMentionOrQuote = false;
                latestMentionIndex = -1; lastSeenMessageCount = ChatMessageStore.conversation(whisperPartner).size(); return true;
            }
            if (hasNewMentionOrQuote && notifMentionLeft >= 0
                && mouseX >= notifMentionLeft && mouseX <= notifMentionRight
                && mouseY >= notifBarTextY && mouseY <= notifBarTextY + textRenderer.fontHeight) {
                jumpToMessage(latestMentionIndex); return true;
            }
        }

        if (button == 0 && replyTargetIndex >= 0 && isMouseOverReplyCancel(mouseX, mouseY)) {
            clearReply(); return true;
        }

        // Scrollbar interaction
        if (!overPopup && button == 0 && maxScroll > 0) {
            if (textSelection.hasSelection()) textSelection.clear();
            int trackX = panelX + panelW - ComposerLayout.GUTTER - SCROLLBAR_WIDTH;
            int effBottom = messageBottom();
            if (mouseX >= trackX && mouseX < trackX + SCROLLBAR_WIDTH
                && mouseY >= messageTrackTop && mouseY < effBottom) {
                int trackH = effBottom - messageTrackTop;
                int thumbH = Math.max(MIN_THUMB_H, (int) ((long) trackH * trackH / messageTotalH));
                thumbH = Math.min(thumbH, trackH);
                int travelRange = trackH - thumbH;
                int thumbY = messageTrackTop + (int) ((long) scrollOffset * travelRange / maxScroll);
                scrollAnimActive = false;
                if (mouseY < thumbY) { scrollOffset = Math.max(0, scrollOffset - trackH); }
                else if (mouseY >= thumbY + thumbH) { scrollOffset = Math.min(maxScroll, scrollOffset + trackH); }
                else { scrollbarDragging = true; scrollbarDragStartY = (int) mouseY; scrollbarDragStartOffset = scrollOffset; }
                scrollToBottom = false; return true;
            }
        }

        // TEMP DIAG (2.4.12, issue #8): the suggestion list does not respond to
        // mouse clicks for some users. Logs the click point and whether the list
        // consumed it, so one reproduction decides between "an earlier branch ate
        // the click" and "the hit rect does not match where it is drawn".
        if (commandSuggestions != null && com.niuqu.e33chat.ChatBubbleClientSetup.config().debugLog()) {
            int _sx = (int) mouseX, _sy = (int) mouseY;
            String _diag = "[e33chat] SuggClick screen | point=(" + _sx + "," + _sy + ")"
                + " button=" + button + " rawX=" + (int) origX
                + " inputX=" + inputX + " inputY=" + inputY
                + " panelOffset=" + currentPanelOffset() + " sliding=" + isPanelSliding();
            com.niuqu.e33chat.store.ChatMessageStore.debugLog(() -> _diag);
        }
        if (commandsActive() && commandSuggestions != null && commandSuggestions.mouseClicked(new net.minecraft.client.gui.Click(mouseX, mouseY, click.buttonInfo())))
            return true;

        if (button == 0) {
            if (isMouseOverHamburger(mouseX, mouseY)) {
                feedback.press("menu", Util.getMeasuringTimeMs());
                if (!ChatBubbleClientSetup.config().animationEnabled()) {
                    sidebarOpen = !sidebarOpen;
                    if (ComposerLayout.fitsSidebar(width)) sidebarPreferred = sidebarOpen;
                    sidebarAnimating = false;
                    panelX = sidebarOpen && ComposerLayout.fitsSidebar(width) ? sidebarWidth() : 0;
                    sidebarSearchBox.setX(ComposerLayout.RAIL + 12); sidebarSearchBox.setVisible(sidebarOpen);
                    if (!sidebarOpen && sidebarSearchBox.isFocused()) setFocused(chatField);
                    rebuildLayout();
                } else if (sidebarAnimating) {
                    sidebarTargetOpen = !sidebarTargetOpen;
                    long elapsed = Util.getMeasuringTimeMs() - sidebarAnimStart;
                    float currentT = MathHelper.clamp((float) elapsed / ComposerLayout.SLIDE_MS, 0f, 1f);
                    sidebarAnimStart = Util.getMeasuringTimeMs() - (long) ((1.0f - currentT) * ComposerLayout.SLIDE_MS);
                } else {
                    sidebarTargetOpen = !sidebarOpen; sidebarAnimating = true;
                    sidebarAnimStart = Util.getMeasuringTimeMs();
                }
                return true;
            }
            if (ComposerLayout.close(panelX, panelW).contains(mouseX, mouseY)) {
                feedback.press("close", net.minecraft.util.Util.getMeasuringTimeMs()); close(); return true; }
            if (settingsMenu.visible) {
                if (settingsCloseStart != 0 || !settingsPose.visible()) return true;
                mouseX = settingsPose.x(mouseX);
                mouseY = settingsPose.y(mouseY);
                int action = settingsMenu.handleClick((int) mouseX, (int) mouseY, panelX, panelW, composerTop(), ICON_S, Util.getMeasuringTimeMs(), feedback);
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
                String emojiText = emojiPanel.handleClick((int) mouseX, (int) mouseY, textRenderer, c(), panelX, panelW, composerTop(), ICON_S, PAD);
                if (emojiText != null && !emojiText.isEmpty()) {
                    if (emojiText.startsWith("@EMOTE:")) {
                        java.io.File f = new java.io.File(emojiText.substring(7));
                        if (f.isFile()) {
                            beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                            uploadQueue.enqueue(new UploadQueue.UploadJob(f, null, null, true, null, currentDraft));
                        }
                    } else if (emojiText.startsWith("@EMOTE_DEL:")) {
                        java.io.File f = new java.io.File(emojiText.substring(11));
                        if (f.isFile()) EmoteStore.remove(f);
                    } else if (emojiText.equals("@EMOTE_ADD")) {
                        NativeFileDialog.pickImage(f -> {
                            if (f == null || !f.isFile()) return;
                            if (EmoteStore.isFull()) return;
                            EmoteStore.add(f);
                        });
                    } else {
                        chatField.write(emojiText);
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
                        ChatBubbleClientSetup.config().quickChatPhrases().size())) {
                    // 与 sidebar 搜索框聚焦同款（Fabric 实测需显式失焦主输入框，否则焦点链被 chatField 占用）
                    quickChatInput.setVisible(true);
                    setFocused(quickChatInput);
                    chatField.setFocused(false);
                    boolean handled = quickChatInput.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button), doubled);
                    if (handled && button == 0) {
                        setDragging(true);
                        inputDragTarget = quickChatInput;
                        inputDragAnchor = inputDragTarget.getCursor();
                    }
                    return true;
                }
                int result = quickChatPanel.handleClick((int) mouseX, (int) mouseY, textRenderer, c(), panelX, panelW, composerTop(), quickChatInput);
                if (result >= 0) {
                    chatField.setText(ChatBubbleClientSetup.config().quickChatPhrases().get(result));
                    setFocused(chatField);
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
                    boolean handled = searchInput.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button), doubled);
                    setFocused(searchInput);
                    if (handled && button == 0) {
                        setDragging(true);
                        inputDragTarget = searchInput;
                        inputDragAnchor = inputDragTarget.getCursor();
                    }
                    return true;
                }
                closeSearchPanel(); return true;
            }
            if (groupBrowser.visible) {
                if (groupCloseStart != 0 || !groupPose.visible()) return true;
                mouseX = groupPose.x(mouseX);
                mouseY = groupPose.y(mouseY);
                if (groupBrowser.isClickOnPanel(mouseX, mouseY)) {
                    if (groupCreateInput.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button), doubled) || groupBrowser.overInput(mouseX, mouseY)) {
                        setFocused(groupCreateInput);
                        return true;
                    }
                    int act = groupBrowser.handleClick(mouseX, mouseY, textRenderer, panelX, panelW, composerTop(), groupCreateInput);
                    if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_OPEN) {
                        switchTab(groupBrowser.actionGroup);
                        closeGroupBrowser();
                    } else if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_JOIN) {
                        com.niuqu.e33chat.network.GroupActionPayload.send(
                            com.niuqu.e33chat.network.GroupActionPayload.JOIN, groupBrowser.actionGroup);
                        switchTab(groupBrowser.actionGroup);
                        closeGroupBrowser();
                    } else if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_LEAVE) {
                        com.niuqu.e33chat.network.GroupActionPayload.send(
                            com.niuqu.e33chat.network.GroupActionPayload.LEAVE, groupBrowser.actionGroup);
                    } else if (act == com.niuqu.e33chat.ui.GroupBrowserPanel.ACT_CREATE) {
                        com.niuqu.e33chat.network.GroupActionPayload.send(
                            com.niuqu.e33chat.network.GroupActionPayload.CREATE, groupBrowser.actionGroup);
                        // 与加入一致：创建者直接切到新群页签并收起弹层，省一次手动点击
                        switchTab(groupBrowser.actionGroup);
                        closeGroupBrowser();
                    }
                    return true;
                }
                closeGroupBrowser(); return true;
            }
            if (mouseY >= composerTop()) {
                if (handleIconClick((int) mouseX, (int) mouseY)) return true;
            }
        }

        // Text selection: a drag selects text; a simple click on text starts a
        // selection and is deferred to mouseReleased so the old immediate
        // clickable-style handling only remains for non-text spans (images/emotes).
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

        // Clickable text
        if (button == 0) {
            if (openImage(mouseX, mouseY)) return true;
            Style style = getHoveredStyle(mouseX, mouseY);
            if (style != null && style.getClickEvent() != null) {
                ClickEvent eventClick = style.getClickEvent();
                if (eventClick instanceof ClickEvent.SuggestCommand suggest) {
                    chatField.setText(suggest.command()); return true;
                }
                if (eventClick instanceof ClickEvent.OpenFile fileClick) {
                    java.io.File file = new java.io.File(fileClick.path());
                    Util.getOperatingSystem().open(file); return true;
                }
                if (eventClick instanceof ClickEvent.OpenUrl urlClick) {
                    // Local file:// links (e.g. legacy chatimage messages) are not
                    // browser URLs; opening them throws URISyntaxException. Only
                    // hand http(s) to the vanilla handler.
                    String clickUrl = urlClick.uri().toString();
                    if (clickUrl != null && (clickUrl.startsWith("http://") || clickUrl.startsWith("https://"))) {
                        handleClickEvent(eventClick, client, this);
                    }
                    return true;
                }
                handleClickEvent(eventClick, client, this); return true;
            }
        }

        // 2.4.10: 群组页签点击（弹层打开时不吃页签点击）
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
                    groupAnimStart = Util.getMeasuringTimeMs();
                    groupCreateInput.setText("");
                    setFocused(groupCreateInput);
                } else {
                    switchTab(hitTab);
                }
                return true;
            }
        }

        // Avatar click for @mention
        if (button == 0 && visibleMessageAt(mouseX, mouseY)) {
            for (int[] r : bubbleRects) {
                ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(r[4]);
                if (msg == null || msg.isSystem()) continue;
                if (BubbleLayout.hitsAvatar(r, mouseX, mouseY)) {
                    String mentionName = (msg.rawPlayerName() != null && !msg.rawPlayerName().isEmpty())
                        ? msg.rawPlayerName() : msg.senderName().getString();
                    setFocused(chatField);
                    chatField.setText(chatField.getText() + "@" + mentionName + " ");
                    chatField.setCursorToEnd(false);
                    return true;
                }
            }
        }

        // Avatar right-click context menu
        if (button == 1 && visibleMessageAt(mouseX, mouseY)) {
            for (int[] r : bubbleRects) {
                ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(r[4]);
                if (msg == null || msg.isSystem() || msg.isOwn()) continue;
                if (msg.rawPlayerName() == null || msg.rawPlayerName().isEmpty()) continue;
                if (BubbleLayout.hitsAvatar(r, mouseX, mouseY)) {
                    contextAvatarIndex = r[4];
                    openContext(true); contextAvatarX = (int) mouseX; contextAvatarY = (int) mouseY;
                    return true;
                }
            }
        }

        // Bubble right-click
        if (button == 1 && visibleMessageAt(mouseX, mouseY)) {
            for (int[] r : bubbleRects) {
                if (mouseX >= r[0] && mouseX <= r[0] + r[2]
                    && mouseY >= r[1] && mouseY <= r[1] + r[3]) {
                    contextMsgIndex = r[4];
                    openContext(false); contextX = (int) mouseX; contextY = (int) mouseY;
                    return true;
                }
            }
        }

        var clickedLine = editorLine();
        boolean chatHandled = button == 0 && composer().editor().contains(mouseX, mouseY)
                && this.chatField.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(Math.max(chatField.getX(), Math.min(origX, chatField.getX() + chatField.getWidth() - 1)), chatField.getY(), button), doubled);
        if (chatHandled) {
            feedback.press("editor", net.minecraft.util.Util.getMeasuringTimeMs());
            setFocused(this.chatField);
            // We bypass Screen.mouseClicked -> super.mouseClicked, so the container
            // drag state is never set automatically. Without it, mouseDragged won't
            // reach the text field and selection (needed for Ctrl+C) is broken.
            if (button == 0) {
                setDragging(true);
                if (clickedLine != null) placeEditorCursor(clickedLine, origX, false);
                inputDragTarget = this.chatField;
                inputDragAnchor = inputDragTarget.getCursor();
            }
        }
        return chatHandled;
    }

    @Override
    public boolean mouseDragged(net.minecraft.client.gui.Click click, double dragX, double dragY) {
        double mouseX = click.x(), mouseY = click.y();
        int button = click.button();
        if (preview.active()) {
            if (previewClose != 0 || button != 0 || previewButton != button) return true;
            preview.drag(dragX / viewport.poseScale(), dragY / viewport.poseScale());
            return true;
        }
        mouseX = painted.unzoomX(viewport.logical(mouseX));
        mouseY = painted.unzoomY(viewport.logical(mouseY));
        dragX = viewport.logical(dragX) / painted.scale();
        dragY = viewport.logical(dragY) / painted.scale();
        if (resizingPanel) {
            draggedWidth = ComposerLayout.draggedPanelWidth(resizeWidth, (int) mouseX - resizeStart, width - panelX, viewport.pixels());
            rebuildLayout();
            return true;
        }
        if (resizingList) {
            listWidth = ComposerLayout.listWidth(width, resizeWidth + (int) mouseX - resizeStart);
            panelX = ComposerLayout.fitsSidebar(width) ? sidebarWidth() : 0;
            sidebarSearchBox.setWidth(Math.max(1, listWidth - 24));
            rebuildLayout();
            return true;
        }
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
            lastScrollTime = Util.getMeasuringTimeMs();
            int effBottom = messageBottom();
            int trackH = effBottom - messageTrackTop;
            int thumbH = Math.max(MIN_THUMB_H, (int) ((long) trackH * trackH / messageTotalH));
            thumbH = Math.min(thumbH, trackH);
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
                var dragLine = inputDragTarget == chatField ? editorLine() : null;
                if (dragLine != null) placeEditorCursor(dragLine, mx, true);
                else inputDragTarget.onClick(new net.minecraft.client.gui.Click(mx, mouseY, click.buttonInfo()), false);
                inputDragTarget.setSelectionEnd(inputDragAnchor);
            } finally {
                suppressInputChange = false;
            }
            return true;
        }
        return super.mouseDragged(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button), dragX, dragY);
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        double mouseX = click.x(), mouseY = click.y();
        int button = click.button();
        if (previewButton == button) {
            previewButton = -1;
            return true;
        }
        if (preview.active()) return true;
        if (button == 0 && resizingPanel) {
            resizingPanel = false;
            setDragging(false);
            if (panelW != resizeWidth) {
                ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withWidths(draggedWidth, ChatBubbleClientSetup.config().sidebarWidth(), false));
            }
            rebuildLayout();
            return true;
        }
        if (button == 0 && resizingList) {
            resizingList = false;
            setDragging(false);
            if (listWidth != resizeWidth) {
                if (!ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withSidebarWidth(listWidth))) rebuildLayout();
            }
            return true;
        }
        if (button == 0) feedback.releaseConversation();
        mouseX = painted.unzoomX(viewport.logical(mouseX));
        mouseY = painted.unzoomY(viewport.logical(mouseY));
        if (textSelection.isDragActive()) {
            textSelection.endDrag();
            if (!textSelection.didMove()) {
                double mx = mouseX;
                if (isPanelSliding()) mx -= currentPanelOffset();
                var style = getHoveredStyle(mx, mouseY);
                if (style != null && style.getClickEvent() != null) executeClickAction(mx, mouseY);
                textSelection.clear();
            }
            return true;
        }
        if (inputDragTarget != null) {
            inputDragTarget = null;
            inputDragAnchor = -1;
        }
        if (scrollbarDragging) { scrollbarDragging = false; return true; }
        return super.mouseReleased(com.niuqu.e33chat.render.EcScreen.click(mouseX, mouseY, button));
    }

    private boolean commandsActive() {
        return !presetsOpen && getFocused() == chatField && !groupBrowser.visible && !quickChatPanel.visible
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
            if (layout.tool(tool).contains(mx, my)) feedback.press(tool, net.minecraft.util.Util.getMeasuringTimeMs());
        }
        if (layout.tool(ComposerLayout.Tool.MORE).contains(mx, my)) {
            if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
            if (searchPanel.visible) closeSearchPanel();
            boolean opening = !settingsMenu.visible;
            if (opening) {
                settingsCloseStart = 0;
                settingsMenu.visible = true;
                settingsAnimStart = Util.getMeasuringTimeMs();
            } else {
                beginPopupClose(s -> settingsCloseStart = s, () -> settingsMenu.visible = false);
            }
            return true;
        }
        if (layout.tool(ComposerLayout.Tool.EMOJI).contains(mx, my)) {
            if (settingsMenu.visible) beginPopupClose(s -> settingsCloseStart = s, () -> settingsMenu.visible = false);
            if (searchPanel.visible) closeSearchPanel();
            boolean opening = !emojiPanel.visible;
            if (opening) {
                emojiPanel.visible = true;
                EmoteStore.refresh();
                emojiAnimStart = Util.getMeasuringTimeMs();
                showMentions = false;
                emojiPanel.resetScroll();
            } else {
                beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
            }
            return true;
        }
        if (layout.send().contains(mx, my)) {
            feedback.press("send", net.minecraft.util.Util.getMeasuringTimeMs());
            sendMessage(); return true;
        }
        return false;
    }


    // ---- Local image upload (2.3.11) ----

    /** OS file drag onto the window (vanilla drop hook): upload the first image dropped. */
    @Override
    public void onFilesDropped(List<java.nio.file.Path> paths) {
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
                uploadQueue.enqueue(new UploadQueue.UploadJob(p.toFile(), null, null, false, null, currentDraft));
                // The OS drop can steal window focus; give it back to the chat input
                // so typing keeps working right after a drag.
                client.execute(() -> setFocused(chatField));
                return;
            }
        }
    }

    private void addClipboardEmote() {
        ImageLoader.executor().execute(() -> {
            LocalImageSource.PreparedImage prep = readClipboard();
            if (prep == null) return; // no image in clipboard
            client.execute(() -> EmoteStore.addBytes(prep.bytes(), "paste_" + System.currentTimeMillis() + ".png"));
        });
    }

    private void startUploadFromClipboard() {
        String conversation = currentDraft;
        ImageLoader.executor().execute(() -> {
            LocalImageSource.PreparedImage prep = readClipboard();
            if (prep == null) return; // no image in clipboard — let vanilla paste text
            client.execute(() -> uploadQueue.enqueue(new UploadQueue.UploadJob(null, prep.bytes(), "clipboard", false, null, conversation)));
        });
    }

    private static LocalImageSource.PreparedImage readClipboard() {
        try {
            return LocalImageSource.fromClipboard();
        } catch (Throwable t) {
            return null;
        }
    }



    /** Runs queued uploads one at a time; the completion callback in
     * finishUpload calls this again for the next job. */




    private void handleContextClick(int mx, int my) {
        int menuH = CTX_ITEM_H * 2 + UiTokens.MESSAGE_MENU_GAP;
        int menuX = ComposerLayout.menuLeft(contextX, panelX, panelW, contextWidth);
        int menuY = ComposerLayout.menuTop(contextY, menuH, messageTrackTop, messageBottom());
        if (mx >= menuX && mx < menuX + contextWidth) {
            if (my >= menuY && my < menuY + CTX_ITEM_H) {
                ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextMsgIndex);
                if (msg != null) { client.keyboard.setClipboard(msg.content().getString()); showToast("e33chat.toast.copied"); }
            } else if (my >= menuY + CTX_ITEM_H + UiTokens.MESSAGE_MENU_GAP && my < menuY + CTX_ITEM_H * 2 + UiTokens.MESSAGE_MENU_GAP) {
                chooseReply(contextMsgIndex);
            }
        }

    }

    private void handleAvatarContextClick(int mx, int my) {
        int menuH = CTX_ITEM_H * 4 + 3 * UiTokens.AVATAR_MENU_GAP;
        int menuX = ComposerLayout.menuLeft(contextAvatarX, panelX, panelW, contextWidth);
        int menuY = ComposerLayout.menuTop(contextAvatarY, menuH, messageTrackTop, messageBottom());
        if (mx >= menuX && mx < menuX + contextWidth) {
            ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextAvatarIndex);
            String name = msg != null ? msg.rawPlayerName() : null;
            if (name == null || name.isEmpty()) { contextAvatarIndex = -1; return; }
            if (my >= menuY && my < menuY + CTX_ITEM_H) {
                client.player.networkHandler.sendChatCommand((ChatMessageStore.useTpa() ? "tpa " : "tp ") + name);
            } else if (my >= menuY + CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP && my < menuY + CTX_ITEM_H * 2 + UiTokens.AVATAR_MENU_GAP) {
                openWhisper(name);
            } else if (my >= menuY + CTX_ITEM_H * 2 + 2 * UiTokens.AVATAR_MENU_GAP && my < menuY + CTX_ITEM_H * 3 + 2 * UiTokens.AVATAR_MENU_GAP) {
                toggleBlockedPlayer();
            } else if (my >= menuY + CTX_ITEM_H * 3 + 3 * UiTokens.AVATAR_MENU_GAP && my < menuY + menuH) {
                // 2.4.10 玩家资料卡：菜单收起后叠加打开（parent 回聊天界面）
                client.setScreen(new com.niuqu.e33chat.ui.PlayerProfileScreen(this, name));
            }
        }

    }

    // 屏蔽/取消屏蔽右键菜单目标玩家：名单即时生效 + 从消息列表清掉历史 + 立即写盘
    private void toggleBlockedPlayer() {
        ChatMessageStore.ChatMessage msg = ChatMessageStore.getMessageAt(contextAvatarIndex);
        if (msg == null) return;
        String name = msg.rawPlayerName();
        if (name == null || name.isEmpty()) {
            name = msg.senderName() != null ? msg.senderName().getString() : null;
        }
        if (name == null || name.isEmpty()) return;
        final String target = name;

        List<String> blocked = new ArrayList<>(ChatBubbleClientSetup.config().blockedPlayers());
        boolean nowBlocked = BlockList.isPlayerBlocked(
            msg.rawPlayerName(), msg.senderName(), blocked);
        if (nowBlocked) {
            blocked.removeIf(b -> b != null && b.trim().equalsIgnoreCase(target));
        } else {
            blocked.add(target.trim());
        }
        if (!ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withBlockedPlayers(blocked))) return;
        ChatMessageStore.purgeBlocked(blocked);
        ChatMessageStore.debugLog(() -> "[e33chat] Block list updated | name='" + target + "' | blocked=" + nowBlocked);
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        var glassBefore = com.niuqu.e33chat.ChatBubbleClientSetup.config().layers().enter();
        var previous = viewport.enter();
        g.getMatrices().pushMatrix();
        try {
            g.getMatrices().scale(viewport.poseScale(), viewport.poseScale());
            g.getMatrices().pushMatrix();
            renderInterface(g, preview.active() ? -10000 : viewport.pointer(mouseX), preview.active() ? -10000 : viewport.pointer(mouseY), delta);
            g.getMatrices().popMatrix();
            if (preview.active()) renderPreview(g);
        } finally {
            g.getMatrices().popMatrix();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }

    private UiViewport viewport;

    @Override public boolean charTyped(net.minecraft.client.input.CharInput input) {
        if (preview.active()) return true;
        return presetsOpen || super.charTyped(input);
    }

    private void renderInterface(DrawContext g, int pointerX, int pointerY, float delta) {
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        updatePopupPoses();
        tickSidebarAnimation();

        float anim = getAnimProgress();
        int panelOffset = ComposerLayout.panelOffset(panelX + panelW, anim);
        painted = new ComposerLayout.PanelPose(panelOffset, 1, 0, 0);
        int screenX = presetsOpen ? -10000 : (int) Math.floor(painted.unzoomX(pointerX));
        int mouseY = presetsOpen ? -10000 : (int) Math.floor(painted.unzoomY(pointerY));
        paintedSidebarX = sidebarOffset(panelOffset);
        boolean sidebarHot = (sidebarOpen || sidebarAnimating) && screenX >= paintedSidebarX && screenX < paintedSidebarX + sidebarWidth();
        resizePointer(resizingPanel || resizingList || panelEdge(screenX) || (sidebarHot && !sidebarAnimating && screenX >= paintedSidebarX + sidebarWidth() - 4));
        int mouseX = sidebarHot ? -10000 : screenX - panelOffset;

        g.getMatrices().pushMatrix();
        g.getMatrices().translate(panelOffset, 0);

        var glass = GlassMode.current();
        float opacity = ChatBubbleClientSetup.config().panelOpacity() / 100f;
        float panelOpacity = opacity * anim;

        // Paint the dock and header once, so their shared corner never blends twice.
        float sideAlpha = anim;
        boolean docked = ComposerLayout.fitsSidebar(width) && (sidebarOpen || sidebarAnimating);
        int shellLeft = docked ? paintedSidebarX - panelOffset + ComposerLayout.RAIL : panelX;
        var body = composer().conversation(height);
        com.niuqu.e33chat.render.PanelBackground.ensureLoaded();
        float wallpaperAlpha = sideAlpha * ChatBubbleClientSetup.config().panelBgOpacity() / 100f;
        int left = docked ? shellLeft - ComposerLayout.RAIL : panelX;
        int right = panelX + panelW;
        if (!docked && (sidebarOpen || sidebarAnimating)) {
            right = Math.max(right, paintedSidebarX - panelOffset + sidebarWidth());
        }
        boolean wallpaper = com.niuqu.e33chat.render.PanelBackground.available();
        if (wallpaper) {
            // Blend the image only against the theme base, never the world or a second tint.
            RoundRectRenderer.rect(g, left, 0, right, height, ChatBubbleTheme.alphaBlend(c().panelBg(), Math.round(255 * sideAlpha)));
            com.niuqu.e33chat.render.PanelBackground.draw(g, left, 0, right - left, height, wallpaperAlpha);
        } else {
            int visibleWidth = panelOffset + right;
            if (ChatBubbleClientSetup.config().blurEnabled() && visibleWidth > 0) {
                BlurRenderer.blurPanel(g, visibleWidth, height);
            }
            int shell = ChatBubbleTheme.alphaBlend(c().sidebarBg(), Math.round(glass.chromeAlpha() * sideAlpha));
            RoundRectRenderer.rect(g, shellLeft, 0, panelX + panelW, body.y(), shell);
            RoundRectRenderer.rect(g, shellLeft, body.y(), body.x(), height, shell);
            RoundRectRenderer.rect(g, body.x() + body.w(), body.y(), panelX + panelW, height, shell);
            RoundRectRenderer.rect(g, body.x(), body.y() + body.h(), body.x() + body.w(), height, shell);
            var panelTexture = UiTextureManager.rl(UiElement.PANEL_BG);
            if (ColoredTextureRenderer.overridden(panelTexture)) {
                ColoredTextureRenderer.drawWithAlpha(g, panelTexture, body.x(), body.y(), body.w(), body.h(), panelOpacity);
            } else {
                RoundRectRenderer.conversation(g, body, ChatBubbleTheme.fade(c().panelBg(), panelOpacity), shell);
            }
        }
        if (docked) RoundRectRenderer.fill(g, left, 0, shellLeft, height, 0,
                ChatBubbleTheme.alphaBlend(c().railBg(), (int)(255 * glass.rail() * sideAlpha)));

        renderTitleBar(g, mouseX, mouseY, getBarAlpha());
        refreshConversation();
        boolean covered = overComposerPopup(mouseX, mouseY) || contextMsgIndex >= 0 || contextAvatarIndex >= 0
                || showMentions || !choices.isEmpty()
                || sidebarHot;
        renderMessages(g, covered ? -10000 : mouseX, covered ? -10000 : mouseY);
        Style hovered = covered ? null : getHoveredStyle(mouseX, mouseY);
        if (hovered != null && hovered.getHoverEvent() != null) {
            var event = hovered.getHoverEvent();
            var text = event instanceof HoverEvent.ShowText show ? show.value() : null;
            var item = event instanceof HoverEvent.ShowItem show ? show.item() : null;
            var entity = event instanceof HoverEvent.ShowEntity show ? show.entity() : null;
            var client = MinecraftClient.getInstance();
            java.util.List<net.minecraft.text.OrderedText> content = java.util.List.of();
            if (text != null) content = java.util.List.of(text.asOrderedText());
            else if (item != null) content = net.minecraft.client.gui.screen.Screen.getTooltipFromItem(client, item)
                .stream().map(t -> t.asOrderedText()).toList();
            else if (entity != null && client.options.advancedItemTooltips) content = entity.asTooltip()
                .stream().map(t -> t.asOrderedText()).toList();
            UiLabel.tooltip(g, content, mouseX+UiTokens.MD, mouseY-UiTokens.MD, 0, width);
        }

        g.createNewRootLayer();
        renderNotificationBar(g, covered ? -10000 : mouseX, covered ? -10000 : mouseY);
        renderToast(g);
        renderBottomBar(g, mouseX, mouseY, getBarAlpha());
        renderChoices(g, mouseX, mouseY);
        renderMentionPopup(g, mouseX, mouseY);
        g.getMatrices().pushMatrix();
        g.createNewRootLayer();
        renderPopupWithAnim(g, contextPose, mouseX, mouseY, (alpha, px, py) -> {
            renderContextMenu(g, px, py);
            renderAvatarContextMenu(g, px, py);
        });
        g.getMatrices().popMatrix();
        // Composer popups sit above messages but below the narrow-screen drawer (z=100).
        g.getMatrices().pushMatrix();
        g.createNewRootLayer();
        if (settingsMenu.visible) renderPopupWithAnim(g, settingsPose, mouseX, mouseY, (a, px, py) -> settingsMenu.render(g, px, py, textRenderer, c(), panelX, panelW, composerTop(), ChatBubbleScreen::iconTex, a, feedback));
        if (emojiPanel.visible) renderPopupWithAnim(g, emojiPose, mouseX, mouseY, (a, px, py) -> emojiPanel.render(g, px, py, textRenderer, c(), panelX, panelW, composerTop(), ICON_S, PAD, a));
        if (commandsActive() && commandSuggestions != null) {
            RoundRectRenderer.clip(g, panelX, 0, panelX + panelW, height);
            if (!commandSuggestions.tryRenderWindow(g, mouseX, mouseY)) {
                var usage = ((com.niuqu.e33chat.mixin.CommandUsageAccessor) commandSuggestions).e33chat$usage();
                UiLabel.tooltip(g, usage, composer().x(), composer().top()-UiTokens.SM, panelX, panelX+panelW);
            }
            g.disableScissor();
        }
        if (quickChatPanel.visible) renderPopupWithAnim(g, quickPose, mouseX, mouseY, (a, px, py) -> {
            quickChatPanel.render(g, px, py, textRenderer, c(), panelX, panelW, composerTop(), quickChatInput, a);
            if (quickChatPanel.visible && quickChatInput != null) quickChatInput.renderPopup(g, px, py, a, delta);
        });
        if (searchPanel.visible) renderPopupWithAnim(g, searchPose, mouseX, mouseY, (a, px, py) -> {
            searchPanel.render(g, px, py, textRenderer, c(), panelX, panelW, composerTop(), searchInput, searchMatches, searchMatchIdx, a);
            if (searchPanel.visible && searchInput != null) searchInput.renderPopup(g, px, py, a, delta);
        });
        if (groupBrowser.visible) renderPopupWithAnim(g, groupPose, mouseX, mouseY, (a, px, py) -> {
            groupBrowser.render(g, px, py, textRenderer, c(), panelX, panelW, composerTop(), groupCreateInput, a);
            if (groupBrowser.visible && groupCreateInput != null) groupCreateInput.renderPopup(g, px, py, a, delta);
        });
        String menuTooltip = feedback.menuTooltip();
        if (menuTooltip != null) {
            UiLabel.tooltip(g, java.util.List.of(Text.literal(menuTooltip).asOrderedText()),
                mouseX + UiTokens.MD, mouseY - UiTokens.MD, panelX, panelX + panelW);
        }
        g.getMatrices().popMatrix();

        g.getMatrices().popMatrix();

        g.getMatrices().pushMatrix();
        if (!IMBlockerCompat.active(chatField)) chatField.setX(inputX + panelOffset);
        g.createNewRootLayer();
        drawEditor(g);
        g.getMatrices().popMatrix();

        if (sidebarOpen || sidebarAnimating) {
            g.getMatrices().pushMatrix();
            int sidebarOffset = paintedSidebarX;
            g.createNewRootLayer();
            g.getMatrices().translate(sidebarOffset, 0);
            // Per-element alpha (vanilla drawTexture ignores setShaderColor; the
            // sidebar fades its own textures through the alpha path)
            // Dock toggles only translate. A whole-screen fade still affects both surfaces.
            if (!docked) {
                // A narrow drawer shares the same backdrop as the conversation.
                RoundRectRenderer.fill(g, 0, 0, ComposerLayout.RAIL, height, 0,
                        ChatBubbleTheme.alphaBlend(c().railBg(), (int)(255 * glass.rail() * sideAlpha)));
                RoundRectRenderer.rect(g, ComposerLayout.RAIL, 0, sidebarWidth(), height,
                        ChatBubbleTheme.alphaBlend(c().sidebarBg(), Math.round(glass.chromeAlpha() * sideAlpha)));
            }
            renderRail(g, screenX - sidebarOffset, mouseY, sideAlpha);
            g.getMatrices().translate(ComposerLayout.RAIL, 0);
            renderSidebar(g, screenX - sidebarOffset - ComposerLayout.RAIL, mouseY, sideAlpha);
            g.getMatrices().popMatrix();
            sidebarSearchBox.setX(ComposerLayout.RAIL + 12 + sidebarOffset);
        }

        g.getMatrices().pushMatrix();
        g.createNewRootLayer();
        g.getMatrices().pushMatrix();
        // 不调 super.render（ChatScreen.render 访问 package-private chatInputSuggestor，
        // 跨包无法初始化）；复制 Screen.render 的 widgets 遍历渲染
        for (net.minecraft.client.gui.Element w : this.children()) {
            if (w == quickChatInput || w == searchInput || w == groupCreateInput) continue;
            if (w == chatField) continue;
            if (w instanceof net.minecraft.client.gui.Drawable d) d.render(g, screenX, mouseY, delta);
        }
        g.getMatrices().popMatrix();

        if (presetsOpen) renderPopupWithAnim(g, presetsPose, pointerX, pointerY, (a, px, py) -> renderPresets(g, px, py, a));
        g.getMatrices().popMatrix();

        // Notification banner is rendered by ChatBubbleHudOverlay at z=300
    }

    private void renderTitleBar(DrawContext g, int mouseX, int mouseY, float panelAlpha) {
        int ty = titleY;
        int a255 = (int) (255 * panelAlpha);
        // Content (icons/text) alpha follows only the open/close animation —
        // panelOpacity must not tint it (2.3.7 regression: permanent 80%
        // opacity made icons/text lighter on light themes).
        int c255 = (int) (255 * getAnimProgress());
        ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.TITLE_BAR), panelX, ty, panelW, TITLE_H, panelAlpha * 0.65f);

        var menuBox = ComposerLayout.menu(panelX);
        int menuX = menuBox.x(), menuY = menuBox.y();
        float hoverMenu = feedback.level("menu", UiFeedback.Family.TOOL, menuBox.contains(mouseX, mouseY), false);
        menuY += feedback.depression("menu");
        RoundRectRenderer.inset(g, menuX, menuY, menuX + menuBox.w(), menuY + menuBox.h(), UiFeedback.Family.TOOL.radius,
                c().emphasis(c().popupHover(), hoverMenu, panelAlpha));
        drawTextureIconAlpha(g, iconTex("menu"), menuX + UiTokens.TIGHT, menuY + UiTokens.TIGHT, 12, getAnimProgress());

        String title = getDisplayTitle();
        String time = com.niuqu.e33chat.render.ChatClock.time(LocalTime.now(), ChatBubbleClientSetup.config().twelveHour());
        int clockSpace = com.niuqu.e33chat.chat.notification.MentionNotificationBanner.INSTANCE.header(this, width, 0).clockSpace();
        UiLabel.draw(g, title, DesktopLabels.Style.HEADING, panelX + ComposerLayout.HEADER_INSET, ComposerLayout.HEADER_CENTER,
            panelW - 2 * ComposerLayout.HEADER_INSET - clockSpace, ChatBubbleTheme.alphaBlend(c().textPrimary(), c255), false);
        if (clockSpace > 0) UiLabel.draw(g, time, DesktopLabels.Style.META, panelX + panelW - ComposerLayout.HEADER_INSET - UiTokens.XS,
            ComposerLayout.HEADER_CENTER, clockSpace - UiTokens.SM, ChatBubbleTheme.alphaBlend(c().timeColor(), c255), true);

        var closeBox = ComposerLayout.close(panelX, panelW);
        int closeX = closeBox.x(), closeY = closeBox.y();
        float hoverClose = feedback.level("close", UiFeedback.Family.TOOL, closeBox.contains(mouseX, mouseY), false);
        closeY += feedback.depression("close");
        RoundRectRenderer.inset(g, closeX, closeY, closeX + closeBox.w(), closeY + closeBox.h(), UiFeedback.Family.TOOL.radius,
                c().emphasis(c().popupHover(), hoverClose, panelAlpha));
        ChatBubbleScreen.drawTextureIconAlpha(g, ChatBubbleScreen.iconTex("close"), closeX + UiTokens.TIGHT, closeY + UiTokens.TIGHT, 12, c255 / 255f);
    }

    private boolean isMouseOverHamburger(double mx, double my) {
        return ComposerLayout.menu(panelX).contains(mx, my);
    }

    // ==== 群组页签条（2.4.10）====

    private static final int TAB_H = 16;

    /** 页签显示条件：非私聊视图 + 服务器群组功能在线（GroupListPayload 已到达）+ 非单人。 */
    private boolean tabsVisible() { return false; }

    /** 页签布局：全部 / 世界 / 系统 / 我的群组们 / [+]。返回 {x, w, 标签} 三元组列表。 */
    private java.util.List<Object[]> tabLayout() {
        java.util.List<Object[]> tabs = new java.util.ArrayList<>();
        int[] cx = {panelX + ComposerLayout.GUTTER + UiTokens.SM};
        java.util.function.BiConsumer<String, String> add = (label, tab) -> {
            int w = UiLabel.bodyWidth(label) + 2 * UiTokens.MD;
            tabs.add(new Object[]{cx[0], w, tab, label});
            cx[0] += w + UiTokens.SM;
        };
        add.accept(Text.translatable("e33chat.group.tab_all").getString(),
            com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL);
        add.accept(Text.translatable("e33chat.group.tab_world").getString(),
            com.niuqu.e33chat.chat.GroupChannelState.TAB_WORLD);
        add.accept(Text.translatable("e33chat.group.tab_system").getString(),
            com.niuqu.e33chat.chat.GroupChannelState.TAB_SYSTEM);
        for (String g : com.niuqu.e33chat.chat.GroupChannelState.myGroups) add.accept(g, g);
        tabs.add(new Object[]{cx[0], TAB_H - UiTokens.XS, "+", "+"});
        return tabs;
    }

    private void renderTabStrip(DrawContext g, int mouseX, int mouseY, int tabY) {
        String active = com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL;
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
                RoundRectRenderer.fill(g, mid-UiTokens.COMPACT, cy-UiTokens.COMPACT, mid+UiTokens.COMPACT, cy+UiTokens.COMPACT, -com.niuqu.e33chat.render.SvgIcons.id("plus"), color);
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
        setFocused(chatField);
    }

    /** 群组弹层真正隐藏：关闭动画到期后由 tick 调用，动画关闭时立即调用。 */
    private void hideGroupBrowser() {
        groupCloseStart = 0;
        groupBrowser.visible = false;
        if (groupCreateInput != null) groupCreateInput.setVisible(false);
    }

    private void renderMessages(DrawContext g, int mouseX, int mouseY) {
        // Once per frame: refresh on a layout-key change. Then drop only entries
        // for messages that left the store (world switch, history clear, cap
        // truncation) — retaining the live ones keeps the trim from forcing a full
        // re-measure.
        ensureHeightCache();
        if (Math.max(msgHeightCache.size(), imageParseCache.size()) > ChatMessageStore.size() * 2 + 1024) {
            java.util.Set<ChatMessageStore.ChatMessage> live =
                java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            live.addAll(ChatMessageStore.getMessages());
            msgHeightCache.retainAll(live);
            imageParseCache.keySet().retainAll(live);
        }
        bubbleRects.clear();
        clickableSpans.clear();
        textSpans.clear();
        List<ChatMessageStore.ChatMessage> messages = ChatMessageStore.conversation(whisperPartner);

        // 2.4.10: 群组页签条（占位后移消息视口；无消息也要画，画完再退出）
        int tabStripH = 0;
        if (tabsVisible()) {
            tabStripH = TAB_H + UiTokens.XS;
            renderTabStrip(g, mouseX, mouseY, msgTop);
        }
        if (messages.isEmpty()) {
            messageLayout.invalidate();
            readingAnchor.reset();
            scrollOffset = maxScroll = messageTotalH = 0;
            scrollAnimActive = scrollbarDragging = false;
            return;
        }

        int effectiveMsgTop = msgTop + tabStripH;
        int effectiveMsgBottom = messageBottom();
        effectiveMsgTop = com.niuqu.e33chat.chat.notification.MentionNotificationBanner.INSTANCE
                .messageStart(this, width, effectiveMsgTop, effectiveMsgBottom);
        messageTrackTop = effectiveMsgTop;
        if (!visibleMessageAt(mouseX, mouseY)) mouseX = mouseY = -10000;
        int areaH = Math.max(0, effectiveMsgBottom - effectiveMsgTop);

        int separatorMinutes = ChatBubbleClientSetup.config().timeSeparatorMinutes();
        int messageGap = Appearance.messageGap();
        boolean hideRepeated = Boolean.TRUE.equals(ChatBubbleClientSetup.config().hideRepeatedAvatars());
        int totalH = messageLayout.measure(messages, ChatMessageStore.getMessages(), messageGap, separatorMinutes,
                hideRepeated, MessageGrouping.groupedGap(messageGap), NAME_H, TIME_SEP_H,
                msg -> msg.isSystem() ? Long.MIN_VALUE : MessageHeights.timeBucket(msg.time(), separatorMinutes),
                MessageGrouping::isSameGroup, msg -> {
                    Integer cached = msgHeightCache.get(msg);
                    return cached != null ? cached : messages.size() <= 128 ? getMsgHeight(msg) : BubbleLayout.NAME_HEIGHT + 18;
                });
        // Clip at the input surface. Leave room to scroll the last line clear of the floating tools.
        totalH += ComposerLayout.BUTTON + ComposerLayout.GAP;
        readingAnchor.measure(messageLayout);
        int prevMaxScroll = maxScroll;
        maxScroll = Math.max(0, totalH - areaH);
        this.messageTotalH = totalH;

        boolean wasAtBottom = scrollOffset >= prevMaxScroll - 2;

        String playerName = client.player != null ? client.player.getName().getString() : "";
        int currentMsgCount = messages.size();
        if (wasAtBottom) {
            newMessageCount = 0; hasNewMentionOrQuote = false;
            latestMentionIndex = -1; lastSeenMessageCount = currentMsgCount;
        } else if (currentMsgCount > lastSeenMessageCount) {
            for (int i = lastSeenMessageCount; i < currentMsgCount; i++) {
                var msg = messages.get(i);
                if (msg == null) continue;
                newMessageCount++;
                if (msg.content().getString().contains("@" + playerName)) {
                    hasNewMentionOrQuote = true; latestMentionIndex = i;
                }
                if (msg.replySender() != null && msg.replySender().equals(playerName)) {
                    hasNewMentionOrQuote = true;
                    if (i > latestMentionIndex) latestMentionIndex = i;
                }
            }
            lastSeenMessageCount = currentMsgCount;
        }

        if (readingAnchor.jumpOffset() >= 0) {
            scrollOffset = readingAnchor.jumpOffset();
            scrollToBottom = firstRender = scrollAnimActive = false;
        } else if (firstRender) {
            scrollOffset = maxScroll; scrollToBottom = false; firstRender = false; scrollAnimActive = false;
        } else if (scrollAnimActive) {
            scrollAnimFrom += readingAnchor.shift();
            scrollAnimTo = scrollAnimTo >= prevMaxScroll ? maxScroll : scrollAnimTo + readingAnchor.shift();
            float t = ChatBubbleClientSetup.config().animationEnabled() ? Animation.progress(scrollAnimStart, scrollAnimDuration, false) : 1f;
            scrollOffset = Math.round(scrollAnimFrom + (scrollAnimTo - scrollAnimFrom) * t);
            if (t >= 1.0f) { scrollOffset = Math.round(scrollAnimTo); scrollAnimActive = false; }
        } else if (!scrollbarDragging && (scrollToBottom || wasAtBottom)) {
            float newTarget = maxScroll;
            if (!ChatBubbleClientSetup.config().animationEnabled() || Math.abs(scrollOffset - newTarget) <= 3) {
                scrollOffset = Math.round(newTarget); scrollToBottom = false;
            } else {
                lastScrollTime = Util.getMeasuringTimeMs();
                scrollAnimFrom = scrollOffset; scrollAnimTo = newTarget;
                scrollAnimStart = Util.getMeasuringTimeMs(); scrollAnimDuration = 150; scrollAnimActive = true;
            }
        } else if (!scrollbarDragging) {
            scrollOffset += readingAnchor.shift();
        }
        readingAnchor.reset();
        scrollOffset = MathHelper.clamp(scrollOffset, 0, maxScroll);
        int corrected = messageLayout.refine(scrollOffset, areaH, maxScroll, NAME_H, this::getMsgHeight);
        messageTotalH = messageLayout.totalHeight() + ComposerLayout.BUTTON + ComposerLayout.GAP;
        int previousLimit = maxScroll;
        maxScroll = Math.max(0, messageTotalH - areaH);
        if (scrollAnimActive) {
            scrollAnimFrom += corrected - scrollOffset;
            scrollAnimTo = scrollAnimTo >= previousLimit ? maxScroll : scrollAnimTo + corrected - scrollOffset;
        }
        scrollOffset = Math.max(0, Math.min(corrected, maxScroll));

        RoundRectRenderer.clip(g, panelX + ComposerLayout.GUTTER, effectiveMsgTop, panelX + panelW - ComposerLayout.GUTTER, effectiveMsgBottom);
        var edges = com.niuqu.e33chat.render.ScrollEdgeFade.capture(scrollOffset, maxScroll, viewport.pixels());

        long frameTime = System.currentTimeMillis();
        AnimationStyle messageStyle = ChatBubbleClientSetup.config().animationEnabled() ? AnimationStyle.parse(ChatBubbleClientSetup.config().messageAnimStyle()) : AnimationStyle.NONE;
        if (messageStyle == AnimationStyle.FADE) messageStyle = AnimationStyle.SLIDE;
        for (int i = messageLayout.first(scrollOffset); i < messages.size(); i++) {
            var msg = messages.get(i);
            int separator = messageLayout.separator(i);
            if (separator >= 0) {
                int sy = effectiveMsgTop + separator - scrollOffset;
                if (sy + TIME_SEP_H > effectiveMsgTop && sy < effectiveMsgBottom)
                    renderTimeSeparator(g, msg.time(), sy);
            }
            int screenY = effectiveMsgTop + messageLayout.top(i) - scrollOffset;
            if (screenY >= effectiveMsgBottom) break;
            int fullIdx = messageLayout.index(i);
            boolean grouped = messageLayout.grouped(i);
            readingAnchor.record(msg, messageLayout.top(i), scrollOffset);
            var motion = feedback.entrance(msg, msg.time(), frameTime, msg.isOwn(), msg.isSystem(), messageStyle);
            boolean transform = motion.offset() != 0 || motion.scale() != 1f;
            if (transform) {
                g.getMatrices().pushMatrix();
                g.getMatrices().translate(motion.offset(), 0);
            }
            float pivotX = 0;
            int pivotY = screenY + (grouped ? 0 : NAME_H);
            if (motion.scale() != 1f) {
                int maxWidth = panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.BUBBLE_PAD_X * 2 - UiTokens.FRAME;
                int wrapWidth = Appearance.bubbleWrapWidth(maxWidth, textRenderer.fontHeight);
                int textWidth = 0;
                for (var line : wrapContent(msg.content(), wrapWidth)) textWidth = Math.max(textWidth, BodyText.width(line, textRenderer));
                int bubbleWidth = (int) ((textWidth + UiTokens.BUBBLE_PAD_X * 2) * Appearance.bubbleScale(textRenderer.fontHeight));
                float inset = PAD + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP + bubbleWidth / 2f;
                pivotX = panelX + (msg.isOwn() ? panelW - inset : inset);
                g.getMatrices().translate(pivotX, pivotY);
                g.getMatrices().scale(motion.scale(), motion.scale());
                g.getMatrices().translate(-pivotX, -pivotY);
            }
            int before = bubbleRects.size();
            renderBubble(g, msg, fullIdx, screenY, mouseX - motion.offset(), mouseY, motion.alpha(), !grouped, messageLayout.grouped(i + 1),
                i == searchHighlightIndex);
            if (bubbleRects.size() > before) {
                BubbleLayout.position(bubbleRects.get(before), grouped, Appearance.avatarSize(),
                        motion.offset(), motion.scale(), pivotX, pivotY);
            }
            if (transform) g.getMatrices().popMatrix();
        }
        if (edges != null) {
            edges.restore();
        }
        renderScrollbar(g, mouseX, mouseY, effectiveMsgBottom);
        g.disableScissor();
    }

    private void renderScrollbar(DrawContext g, int mouseX, int mouseY, int effectiveMsgBottom) {
        if (maxScroll <= 0) return;
        boolean inZone = mouseX >= panelX + panelW - SCROLLBAR_HOVER_ZONE
            && mouseX < panelX + panelW && mouseY >= messageTrackTop && mouseY < effectiveMsgBottom;
        boolean recentlyScrolled = Util.getMeasuringTimeMs() - lastScrollTime < 1000;
        float target = (inZone || scrollbarDragging || recentlyScrolled) ? 1f : 0f;
        float scrollbarAlpha = scrollbarFade.sample(UiFeedback.Family.TOOL, target > 0, false,
            Util.getMeasuringTimeMs(), ChatBubbleClientSetup.config().animationEnabled());
        if (scrollbarAlpha <= 0.005f && !scrollbarDragging) return;

        int trackX = panelX + panelW - ComposerLayout.GUTTER - SCROLLBAR_WIDTH;
        int trackTop = messageTrackTop;
        int trackBottom = effectiveMsgBottom;
        int trackH = trackBottom - trackTop;

        // 纯色填充替代 drawWithAlpha：绕开消息路径 blend/flush 污染
        // （4844270a 同机制：上游 drawWithAlpha → scrollbar 渐显只显最后一帧）
        RoundRectRenderer.inset(g, trackX, trackTop, trackX + SCROLLBAR_WIDTH, trackBottom, UiTokens.CONTROL_RADIUS,
            ChatBubbleTheme.alphaBlend(c().scrollbar(), (int) (0x1A * scrollbarAlpha)));

        int thumbH = Math.max(MIN_THUMB_H, (int) ((long) trackH * trackH / messageTotalH));
        thumbH = Math.min(thumbH, trackH);
        int travelRange = trackH - thumbH;
        int thumbY = trackTop + (int) ((long) scrollOffset * travelRange / maxScroll);

        boolean hovering = !scrollbarDragging
            && mouseX >= trackX && mouseX < trackX + SCROLLBAR_WIDTH
            && mouseY >= thumbY && mouseY < thumbY + thumbH;
        float thumbBase = feedback.scrollbarOpacity(hovering, scrollbarDragging);
        RoundRectRenderer.inset(g, trackX, thumbY, trackX + SCROLLBAR_WIDTH, thumbY + thumbH, UiTokens.CONTROL_RADIUS,
            ChatBubbleTheme.alphaBlend(c().scrollbar(), (int) (thumbBase * scrollbarAlpha)));
    }

    private void renderTimeSeparator(DrawContext g, long timeMillis, int y) {
        String text = ChatMessageStore.formatTime(timeMillis);
        UiLabel.centered(g, text, panelX + panelW/2, y + TIME_SEP_H/2, panelW - UiTokens.FRAME, c().timeColor());
    }

    private List<OrderedText> wrapContent(Text c, int width) {
        List<Text> paras = new ArrayList<>();
        MutableText[] cur = { Text.empty() };
        c.visit((style, text) -> {
            int start = 0;
            for (int i = 0; i < text.length(); i++) {
                if (text.charAt(i) == '\n') {
                    if (i > start) cur[0].append(Text.literal(text.substring(start, i)).fillStyle(style));
                    paras.add(cur[0]);
                    cur[0] = Text.empty();
                    start = i + 1;
                }
            }
            if (start < text.length()) cur[0].append(Text.literal(text.substring(start)).fillStyle(style));
            return Optional.empty();
        }, Style.EMPTY);
        paras.add(cur[0]);
        while (!paras.isEmpty() && paras.get(0).getString().isEmpty()) paras.remove(0);
        while (!paras.isEmpty() && paras.get(paras.size() - 1).getString().isEmpty()) paras.remove(paras.size() - 1);
        List<OrderedText> out = new ArrayList<>();
        for (Text p : paras) out.addAll(BodyText.wrap(p, textRenderer, width));
        if (out.isEmpty()) out.addAll(BodyText.wrap(c, textRenderer, width));
        return out;
    }

    private boolean openImage(double x, double y) {
        if (!visibleMessageAt(x, y)) return false;
        for (var span : clickableSpans) {
            var ref = span.image();
            if (ref == null || !span.contains(x, y)) continue;
            var animated = animatedEntry(ref.url(), ref.name());
            if (animated == null || !animated.ready()) {
                if (animatedPending(animated)) return true;
                var entry = ImageLoader.getOrLoad(ref.url());
                if (entry == null) return true;
                if (entry.state() == ImageEntry.State.FAILED) {
                    com.niuqu.e33chat.image.AnimatedImageLoader.retryFailed(ref.url());
                    animated = animatedEntry(ref.url(), ref.name());
                    if (!animatedPending(animated)) ImageLoader.getOrLoad(ref.url(), true);
                    return true;
                }
                if (entry.state() != ImageEntry.State.LOADED) return true;
            }
            previewButton = 0;
            previewStart = Util.getMeasuringTimeMs();
            previewClose = 0;
            preview.open(ref);
            return true;
        }
        return false;
    }

    private void renderPreview(DrawContext g) {
        var ref = preview.source();
        var animated = animatedEntry(ref.url(), ref.name());
        var entry = animated != null && animated.ready() ? null : ImageLoader.getOrLoad(ref.url());
        var texture = entry != null ? entry.textureId() : animated == null ? null : animated.texture();
        if (texture == null) {
            preview.close();
            return;
        }
        int w = entry == null ? animated.width() : entry.width();
        int h = entry == null ? animated.height() : entry.height();
        var box = preview.layout(width, height, w, h);
        g.getMatrices().pushMatrix();
        g.createNewRootLayer();
        g.fill(0, 0, width, height, Math.round(217 * previewPose.alpha()) << 24);
        g.getMatrices().translate(0, previewPose.dy());
        ColoredTextureRenderer.drawWithAlpha(g, texture, box.x(), box.y(), box.w(), box.h(), previewPose.alpha());
        g.getMatrices().popMatrix();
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
            lastScrollTime = Util.getMeasuringTimeMs();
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
            if (visual instanceof net.minecraft.text.OrderedText ot) {
                w = prefixWidth(ot, mid);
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
        if (openImage(mouseX, mouseY)) return;
        Style style = getHoveredStyle(mouseX, mouseY);
        if (style != null && style.getClickEvent() != null) {
            ClickEvent click = style.getClickEvent();
            if (click instanceof ClickEvent.SuggestCommand suggest) {
                chatField.setText(suggest.command());
            } else if (click instanceof ClickEvent.OpenFile fileClick) {
                java.io.File file = new java.io.File(fileClick.path());
                Util.getOperatingSystem().open(file);
            } else if (click instanceof ClickEvent.OpenUrl urlClick) {
                String clickUrl = urlClick.uri().toString();
                if (clickUrl != null && (clickUrl.startsWith("http://") || clickUrl.startsWith("https://"))) {
                    handleClickEvent(click, client, this);
                }
            } else {
                handleClickEvent(click, client, this);
            }
        }
    }

    private ComposerLayout.PanelPose painted = ComposerLayout.PanelPose.IDENTITY;
    private boolean isPanelSliding() { return painted.offset() != 0; }
    private int currentPanelOffset() { return painted.offset(); }

    /** Grouped (compact) messages draw no avatar — skip its hit-test region too. */

    private int getMsgHeight(ChatMessageStore.ChatMessage msg) {
        Integer cached = msgHeightCache.get(msg);
        if (cached != null) return cached;
        int h;
        if (msg.isSystem()) {
            List<OrderedText> lines = wrapContent(msg.content(), panelW - PAD * 2 - UiTokens.MESSAGE_RESERVE);
            h = lines.size() * textRenderer.fontHeight + UiTokens.SM;
        } else {
            int bubbleMaxW = panelW - Appearance.avatarSize() - PAD * 2 - BUBBLE_PAD_X * 2 - UiTokens.FRAME;
            BracketCodec.ParseResult parsed = parseImages(msg);
            if (msg.replyContent() == null && parsed.images().size() == 1
                    && parsed.images().stream().allMatch(BracketCodec.ImageRef::emote)
                    && parsed.textWithoutImages().getString().isBlank()) {
                h = NAME_H + textRenderer.fontHeight + UiTokens.XS + EMOTE_MAX_SIZE + UiTokens.XS;
                msgHeightCache.put(msg, h);
                return h;
            }
            if (!parsed.images().isEmpty()) {
                int textH = 0;
                for (var block : parsed.blocks()) {
                    if (!block.getString().isEmpty()) textH += wrapContent(block, bubbleMaxW).size() * textRenderer.fontHeight;
                }
                int fixed = NAME_H + textH + parsed.images().size() * UiTokens.XS;
                if (msg.replyContent() != null) fixed += textRenderer.fontHeight + UiTokens.QUOTE_EXTRA;
                return msgHeightCache.putImages(msg, fixed, parsed.images(),
                    ref -> imageEdgeHeight(ref.url(), ref.name(), ref.emote()));
            }
            float s = Appearance.bubbleScale(textRenderer.fontHeight);
            List<OrderedText> lines = wrapContent(parsed.textWithoutImages(), Appearance.bubbleWrapWidth(bubbleMaxW, textRenderer.fontHeight));
            double contentH = lines.size() * textRenderer.fontHeight + BUBBLE_PAD_Y * 2;
            int replyH = msg.replyContent() == null ? 0 : UiTokens.HAIRLINE + UiTokens.quoteHeight(textRenderer.fontHeight, s);
            h = NAME_H + (int) (contentH * s) + replyH;
        }
        msgHeightCache.put(msg, h);
        return h;
    }

    private BracketCodec.ParseResult parseImages(ChatMessageStore.ChatMessage msg) {
        if (!ChatBubbleClientSetup.config().receiveImages()) {
            // Receiving disabled: bracket codes render as a plain-text
            // placeholder, never downloaded (the flood limiter stays untouched).
            return new BracketCodec.ParseResult(
                BracketCodec.toPlaceholderText(msg.content()), java.util.List.of());
        }
        BracketCodec.ParseResult cached = imageParseCache.get(msg);
        if (cached != null) return cached;
        cached = BracketCodec.parseOrExtract(msg.content());
        imageParseCache.put(msg, cached);
        return cached;
    }

    /** Animated entry for a URL: extension-gated; content-probe only for the
     *  extension-less server media transport (e33chat://media/<id>). */
    private com.niuqu.e33chat.image.AnimatedImageLoader.Entry animatedEntry(String url, String nameHint) {
        var entry = com.niuqu.e33chat.image.AnimatedImageLoader.getOrLoad(url, nameHint);
        if (entry != null) return entry;
        if (url == null || !url.startsWith("e33chat://media/")) return null;
        // The probe is a real download and the server rate-limits those per
        // player, so pay it only when the line leaves doubt: a CICode carries the
        // original name, and a name ending in .jpg/.jpeg/.bmp can only come back
        // static. Probing those burned a slot per ordinary image.
        if (com.niuqu.e33chat.image.AnimatedImageLoader.definitivelyStill(url, nameHint)) return null;
        return com.niuqu.e33chat.image.AnimatedImageLoader.getOrLoadAny(url, nameHint);
    }

    /** Still decoding: the static ImageLoader must not win the race yet, or the
     *  GIF would freeze on its first frame forever. */
    private static boolean animatedPending(
            com.niuqu.e33chat.image.AnimatedImageLoader.Entry animated) {
        return animated != null && !animated.ready() && !animated.failed() && !animated.staticImage();
    }

    /** Current animated texture + logical size, or null to fall back to the static path. */
    private static com.niuqu.e33chat.image.AnimatedImageLoader.FrameTex animatedTex(
            com.niuqu.e33chat.image.AnimatedImageLoader.Entry animated) {
        if (animated == null || !animated.ready()) return null;
        var tex = animated.texture();
        return tex == null ? null
            : new com.niuqu.e33chat.image.AnimatedImageLoader.FrameTex(tex, animated.width(), animated.height());
    }

    /** Height in px for one bubble-less image (state-dependent, panel-clamped, never upscaled). */
    private int imageEdgeHeight(String url, String nameHint, boolean emote) {
        int maxW = emote ? EMOTE_MAX_SIZE : BubbleLayout.imageLimit(panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.FRAME);
        int maxH = emote ? EMOTE_MAX_SIZE : BubbleLayout.IMAGE_HEIGHT;
        var animated = com.niuqu.e33chat.image.AnimatedImageLoader.peek(url, nameHint);
        if (animated != null && animated.ready() && animated.width() > 0 && animated.height() > 0) {
            float ratio = Math.min((float) maxW / animated.width(),
                (float) maxH / animated.height());
            ratio = Math.min(1f, ratio);
            return Math.max(1, (int) (animated.height() * ratio));
        }
        ImageEntry entry = animatedPending(animated) ? null : ImageLoader.peek(url);
        if (entry != null && entry.state() == ImageEntry.State.LOADED
                && entry.width() > 0 && entry.height() > 0) {
            float ratio = Math.min((float) maxW / entry.width(),
                (float) maxH / entry.height());
            ratio = Math.min(1f, ratio);
            return Math.max(1, (int) (entry.height() * ratio));
        }
        return maxH;
    }

    private void renderBubble(DrawContext g, ChatMessageStore.ChatMessage msg, int index, int baseY, int mouseX, int mouseY, float alpha, boolean showAvatar, boolean groupedNext, boolean searchHit) {
        if (msg.isSystem()) {
            List<OrderedText> lines = wrapContent(msg.content(), panelW - PAD * 2 - UiTokens.MESSAGE_RESERVE);
            int yy = baseY + UiTokens.XS;
            Style fb = findRootClickStyle(msg.content());
            int sysColor = ChatBubbleTheme.alphaBlend(c().textMuted(), (int)(255 * alpha));
            for (int li = 0; li < lines.size(); li++) {
                OrderedText line = lines.get(li);
                int lw = BodyText.width(line, textRenderer);
                renderLineWithClicks(g, line, panelX + (panelW - lw) / 2, yy, sysColor, fb,
                    index, li, TextSpan.KIND_CONTENT, 1f, c().panelBg(), textSelection);
                yy += textRenderer.fontHeight;
            }
            return;
        }

        boolean own = msg.isOwn();
        int bubbleMaxW = panelW - Appearance.avatarSize() - PAD * 2 - BUBBLE_PAD_X * 2 - UiTokens.FRAME;
        BracketCodec.ParseResult parsed = parseImages(msg);

        // E33Emote-only messages render bubble-less: max 64px, aligned by direction (QQ style).
        if (msg.replyContent() == null && parsed.images().size() == 1
                && parsed.images().stream().allMatch(BracketCodec.ImageRef::emote)
                && parsed.textWithoutImages().getString().isBlank()) {
            renderEmoteMessage(g, msg, index, baseY, own, alpha, showAvatar);
            return;
        }


        // Any message carrying images renders bubble-less too (320px long-edge,
        // aspect preserved, stacked vertically, direction-aligned).
        if (!parsed.images().isEmpty()) {
            renderNoBubbleMessage(g, msg, index, baseY, own, alpha, parsed, bubbleMaxW, showAvatar);
            return;
        }

        // Bubble path only: re-wrap at the scaled width so bigger bubbles fit fewer
        // characters per line (bubble-less emote/image paths above keep the unscaled lines).
        float s = Appearance.bubbleScale(textRenderer.fontHeight);
        List<OrderedText> lines = wrapContent(parsed.textWithoutImages(), Appearance.bubbleWrapWidth(bubbleMaxW, textRenderer.fontHeight));
        int textW = 0;
        for (var line : lines) textW = Math.max(textW, BodyText.width(line, textRenderer));
        int bubbleW = (int) ((textW + BUBBLE_PAD_X * 2) * s);
        int bubbleH = (int) ((lines.size() * textRenderer.fontHeight + BUBBLE_PAD_Y * 2) * s);

        int avatarX, bubbleX;
        if (own) {
            avatarX = panelX + panelW - PAD - Appearance.avatarSize();
            bubbleX = avatarX - BubbleLayout.AVATAR_GAP - bubbleW;
        } else {
            avatarX = panelX + PAD;
            bubbleX = avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP;
        }

        int nameY = baseY;

        // Grouped (compact) message: showAvatar=false means the name row and the
        // avatar are omitted and the bubble starts at the row top (2.4.6).
        if (showAvatar && !msg.senderName().getString().isEmpty()) {
            int maxNameW = panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.MESSAGE_RESERVE;
            var names = BodyText.wrap(msg.senderName(), textRenderer, maxNameW);
            OrderedText nameSeq = names.size() == 1 ? names.get(0)
                : BodyText.quote(msg.senderName().getString(), textRenderer, maxNameW);
            int nameW = BodyText.width(nameSeq, textRenderer);
            int startX = own ? (bubbleX + bubbleW - nameW) : bubbleX;
            renderLineWithClicks(g, nameSeq, startX, nameY,
                ChatBubbleTheme.alphaBlend(c().textPrimary(), (int) (255 * alpha)), null,
                index, 0, TextSpan.KIND_NAME, 1f, c().panelBg(), textSelection, false);
        }

        int quoteTop = baseY + (showAvatar ? NAME_H - (msg.replyContent() == null ? 0 : UiTokens.HAIRLINE) : 0);
        int bubbleY = quoteTop + (msg.replyContent() == null ? 0 : UiTokens.HAIRLINE + UiTokens.quoteHeight(textRenderer.fontHeight, s));
        int avatarY = baseY;

        int bg = own
            ? ChatBubbleConfig.parseHexColor(ChatBubbleClientSetup.config().ownBubbleColor(), 0xFF1E90FF)
            : ChatBubbleConfig.parseHexColor(ChatBubbleClientSetup.config().otherBubbleColor(), c().incoming());
        int fg = own
            ? ChatBubbleConfig.parseHexColor(ChatBubbleClientSetup.config().ownTextColor(), 0xFFFFFFFF)
            : ChatBubbleConfig.parseHexColor(ChatBubbleClientSetup.config().otherTextColor(), c().textPrimary());

        // 气泡背景：SDF 圆角（shader 数学，任何半径平滑；配置实时生效，不可被资源包覆盖）
        // 坐标已含 bubble_size 缩放，圆角半径同样按比例缩放，否则放大后圆角相对变小
        if (index == (replyMessage != null ? replyTargetIndex : (searchHit ? index : -1)))
            bg = UiFeedback.tint(bg, c().focusRing(), .25f);
        RoundRectRenderer.bubble(g, bubbleX, bubbleY, bubbleX + bubbleW, bubbleY + bubbleH,
            ChatBubbleClientSetup.config().bubbleCornerRadius() * s, ChatBubbleTheme.alphaBlend(bg, (int)(255 * alpha)),
            BubbleLayout.mode(own, !showAvatar, groupedNext, ChatBubbleClientSetup.config().bubbleCornerRadius()));

        Style fbP = findRootClickStyle(msg.content());
        int fgA = ChatBubbleTheme.alphaBlend(fg, (int)(255 * alpha));
        for (int li = 0; li < lines.size(); li++) {
            // Bubble text is drawn at the matrix origin; the translate must be unconditional
            // (s == 1 still needs the offset, only the scale is skipped), and clickable spans
            // are recorded in origin space then transformed back to screen space so
            // hit-testing and the visual position stay in sync at every bubble size.
            int textSX = bubbleX + Math.round((bubbleW - textW * s) / 2f);
            int textSY = bubbleY + Math.round((bubbleH - lines.size() * textRenderer.fontHeight * s) / 2f + li * textRenderer.fontHeight * s);
            int beforeText = textSpans.size();
            int beforeLine = clickableSpans.size();
            g.getMatrices().pushMatrix();
            g.getMatrices().translate(textSX, textSY);
            if (s != 1f) g.getMatrices().scale(s, s);
            renderLineWithClicks(g, lines.get(li), 0, 0, fgA, fbP,
                index, li, TextSpan.KIND_CONTENT, s, bg, textSelection, true, false);
            g.getMatrices().popMatrix();
            for (int i = beforeLine; i < clickableSpans.size(); i++) {
                ClickableSpan sp = clickableSpans.get(i);
                clickableSpans.set(i, new ClickableSpan(
                    textSX + (int)(sp.x * s),
                    textSY + (int)(sp.y * s),
                    Math.max(1, (int)(sp.w * s)),
                    Math.max(1, (int)(sp.h * s)),
                    sp.style));
            }
            for (int i = beforeText; i < textSpans.size(); i++) {
                TextSpan sp = textSpans.get(i);
                textSpans.set(i, sp.withPosition(
                    textSX + (int)(sp.x() * s),
                    textSY + (int)(sp.y() * s),
                    Math.max(1, (int)(sp.w() * s)),
                    Math.max(1, (int)(sp.h() * s))));
            }
        }

        String skinName = (msg.rawPlayerName() != null && !msg.rawPlayerName().isEmpty())
            ? msg.rawPlayerName() : msg.senderName().getString();
        Identifier skin = com.niuqu.e33chat.render.SkinResolver.getSkin(msg.senderUUID(), skinName);
        // Draw avatar (per-element alpha); D07: hidden on repeated same-sender messages
        if (showAvatar) drawPlayerHead(g, skin, avatarX, avatarY, Appearance.avatarSize(), Appearance.avatarSize() + 2 * UiTokens.AVATAR_OUTSET, alpha);

        if (msg.duplicateCount() > 1) {
            String label = "x" + msg.duplicateCount();
            int labelW = (int)(UiLabel.bodyWidth(label) * s);
            int labelX, labelY = bubbleY + (bubbleH - (int)(textRenderer.fontHeight * s)) / 2;
            if (own) { labelX = bubbleX - labelW - UiTokens.TIGHT; } else { labelX = bubbleX + bubbleW + UiTokens.TIGHT; }
            g.getMatrices().pushMatrix();
            g.getMatrices().translate(labelX, labelY);
            if (s != 1f) g.getMatrices().scale(s, s);
            UiLabel.draw(g, label, DesktopLabels.Style.BODY, 0, UiTokens.SM, UiLabel.bodyWidth(label)+UiTokens.TIGHT, ChatBubbleTheme.alphaBlend(c().duplicateLabel(), (int)(255 * alpha)), false);
            g.getMatrices().popMatrix();
        }

        if (msg.replyContent() != null) {
            int quoteMaxW = panelW - PAD * 2 - Appearance.avatarSize() - UiTokens.MARGIN;
            String quoteText = msg.replySender() + ": " + msg.replyContent();
            var quoteDisplay = BodyText.quote(quoteText, textRenderer, Math.max(8, (int)((quoteMaxW / s - UiTokens.QUOTE_RESERVE))));
            int quoteTextW = (int)(BodyText.width(quoteDisplay, textRenderer) * s);
            int quoteW = Math.min(quoteTextW + (int)(UiTokens.QUOTE_RESERVE * s), quoteMaxW);
            int quoteH = UiTokens.quoteHeight(textRenderer.fontHeight, s);
            int quoteY = quoteTop;
            int quoteX;
            if (own) { quoteX = bubbleX + bubbleW - quoteW; } else { quoteX = bubbleX; }
            if (quoteX < panelX + PAD) quoteX = panelX + PAD;
            if (quoteX + quoteW > panelX + panelW - PAD) quoteW = panelX + panelW - PAD - quoteX;
            // 引用块：SDF 圆角（随 bubble_size 缩放）
            RoundRectRenderer.inset(g, quoteX, quoteY, quoteX + quoteW, quoteY + quoteH, ChatBubbleClientSetup.config().bubbleCornerRadius() * s, ChatBubbleTheme.alphaBlend(c().quoteBg(), (int)(255 * alpha)));
            RoundRectRenderer.reply(g, quoteX + (int)(UiTokens.TIGHT*s), quoteY + (int)(UiTokens.XS*s) + (Math.max(1,(int)(UiTokens.QUOTE_ICON*s)))/2, (Math.max(1,(int)(UiTokens.QUOTE_ICON*s)))+UiTokens.XS, ChatBubbleTheme.alphaBlend(c().textSecondary(), (int)(255 * alpha)));
            int beforeText = textSpans.size();
            g.getMatrices().pushMatrix();
            g.getMatrices().translate(quoteX + (int)(UiTokens.QUOTE_LABEL * s), quoteY + (int)(UiTokens.XS * s));
            if (s != 1f) g.getMatrices().scale(s, s);
            renderLineWithClicks(g, quoteDisplay, 0, 0,
                ChatBubbleTheme.alphaBlend(c().textSecondary(), (int) (255 * alpha)), null,
                index, 0, TextSpan.KIND_QUOTE, s, c().quoteBg(), textSelection);
            g.getMatrices().popMatrix();
            for (int i = beforeText; i < textSpans.size(); i++) {
                TextSpan sp = textSpans.get(i);
                textSpans.set(i, sp.withPosition(
                    quoteX + (int)(UiTokens.QUOTE_LABEL * s) + (int)(sp.x() * s),
                    quoteY + (int)(UiTokens.XS * s) + (int)(sp.y() * s),
                    Math.max(1, (int)(sp.w() * s)),
                    Math.max(1, (int)(sp.h() * s))));
            }
        }

        bubbleRects.add(new int[]{bubbleX, bubbleY, bubbleW, bubbleH, index, avatarX, baseY, 0});


    }

    /** Bubble-less image message: name + avatar + optional text + images
     * (320px long-edge, aspect preserved, stacked vertically, direction-aligned). */
    private void renderNoBubbleMessage(DrawContext g, ChatMessageStore.ChatMessage msg, int index, int baseY,
            boolean own, float alpha, BracketCodec.ParseResult parsed, int bubbleMaxW, boolean showAvatar) {
        int avatarX = own ? panelX + panelW - PAD - Appearance.avatarSize() : panelX + PAD;

        if (showAvatar && !msg.senderName().getString().isEmpty()) {            int maxNameW = panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.MESSAGE_RESERVE;
            var names = BodyText.wrap(msg.senderName(), textRenderer, maxNameW);
            OrderedText nameSeq = names.size() == 1 ? names.get(0)
                : BodyText.quote(msg.senderName().getString(), textRenderer, maxNameW);
            int nameW = BodyText.width(nameSeq, textRenderer);
            int startX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - nameW) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP);
            int nameY = baseY;
            renderLineWithClicks(g, nameSeq, startX, nameY,
                ChatBubbleTheme.alphaBlend(c().textPrimary(), (int) (255 * alpha)), null,
                index, 0, TextSpan.KIND_NAME, 1f, c().panelBg(), textSelection, false);
        }

        Identifier skin = com.niuqu.e33chat.render.SkinResolver.getSkin(msg.senderUUID(), msg.rawPlayerName());
        // 头像顶与名字行顶对齐（2.3.16 曾改内容顶对齐，实测回退老锚点）
        if (showAvatar) drawPlayerHead(g, skin, avatarX, baseY, Appearance.avatarSize(), Appearance.avatarSize() + 2 * UiTokens.AVATAR_OUTSET, alpha);

        int y = baseY + (showAvatar ? NAME_H : 0);
        if (msg.replyContent() != null) {
            int quoteMaxW = panelW - PAD * 2 - Appearance.avatarSize() - UiTokens.MARGIN;
            String quoteText = msg.replySender() + ": " + msg.replyContent();
            var quoteDisplay = BodyText.quote(quoteText, textRenderer, quoteMaxW - UiTokens.QUOTE_RESERVE);
            int quoteW = Math.min(BodyText.width(quoteDisplay, textRenderer) + UiTokens.QUOTE_RESERVE, quoteMaxW);
            int quoteX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - quoteW) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP);
            if (quoteX < panelX + PAD) quoteX = panelX + PAD;
            if (quoteX + quoteW > panelX + panelW - PAD) quoteW = panelX + panelW - PAD - quoteX;
            RoundRectRenderer.fill(g, quoteX, y, quoteX + quoteW, y + textRenderer.fontHeight + UiTokens.SM, ChatBubbleClientSetup.config().bubbleCornerRadius(),
                ChatBubbleTheme.alphaBlend(c().quoteBg(), (int) (255 * alpha)));
            RoundRectRenderer.reply(g, quoteX + UiTokens.TIGHT, y + UiTokens.XS + (UiTokens.QUOTE_ICON)/2, (UiTokens.QUOTE_ICON)+UiTokens.XS, ChatBubbleTheme.alphaBlend(c().textSecondary(), (int)(255 * alpha)));
            renderLineWithClicks(g, quoteDisplay,
                quoteX + UiTokens.QUOTE_LABEL, y + UiTokens.XS, ChatBubbleTheme.alphaBlend(c().textSecondary(), (int) (255 * alpha)),
                null, index, 0, TextSpan.KIND_QUOTE, 1f, c().quoteBg(), textSelection);
            y += textRenderer.fontHeight + UiTokens.QUOTE_EXTRA;
        }
        int contentWidth = 0;
        int lineOffset = 0;
        for (int part = 0; part < parsed.blocks().size(); part++) {
            var block = parsed.blocks().get(part);
            List<OrderedText> lines = block.getString().isEmpty() ? List.of() : wrapContent(block, bubbleMaxW);
            int maxTextW = 0;
            for (var line : lines) maxTextW = Math.max(maxTextW, BodyText.width(line, textRenderer));
            int textX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - maxTextW) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP);

            if (!lines.isEmpty()) {
                int fg = own
                    ? ChatBubbleConfig.parseHexColor(ChatBubbleClientSetup.config().ownTextColor(), 0xFFFFFFFF)
                    : ChatBubbleConfig.parseHexColor(ChatBubbleClientSetup.config().otherTextColor(), c().textPrimary());
                Style fb = findRootClickStyle(block);
                int fgA = ChatBubbleTheme.alphaBlend(fg, (int) (255 * alpha));
                for (int li = 0; li < lines.size(); li++)
                    renderLineWithClicks(g, lines.get(li), textX, y + li * textRenderer.fontHeight, fgA, fb,
                        index, lineOffset + li, TextSpan.KIND_CONTENT, 1f, c().panelBg(), textSelection);
                y += lines.size() * textRenderer.fontHeight;
            }
            contentWidth = Math.max(contentWidth, maxTextW);
            lineOffset += lines.size();
            if (part == parsed.images().size()) break;
            var ref = parsed.images().get(part);
            int maxImgW = ref.emote() ? EMOTE_MAX_SIZE : BubbleLayout.imageLimit(panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.FRAME);
            int maxImgH = ref.emote() ? EMOTE_MAX_SIZE : BubbleLayout.IMAGE_HEIGHT;
            int w = maxImgW, h = maxImgH;
            var animated = animatedEntry(ref.url(), ref.name());
            var animatedFrame = animatedTex(animated);
            if (animatedFrame != null && animatedFrame.width() > 0 && animatedFrame.height() > 0) {
                float ratio = Math.min((float) maxImgW / animatedFrame.width(),
                    (float) maxImgH / animatedFrame.height());
                ratio = Math.min(1f, ratio);
                w = Math.max(1, (int) (animatedFrame.width() * ratio));
                h = Math.max(1, (int) (animatedFrame.height() * ratio));
            } else {
                ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
                if (entry != null && entry.state() == ImageEntry.State.LOADED
                        && entry.width() > 0 && entry.height() > 0) {
                    float ratio = Math.min((float) maxImgW / entry.width(),
                        (float) maxImgH / entry.height());
                    ratio = Math.min(1f, ratio); // never upscale
                    w = Math.max(1, (int) (entry.width() * ratio));
                    h = Math.max(1, (int) (entry.height() * ratio));
                }
            }
            contentWidth = Math.max(contentWidth, w);
            int imgX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - w) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP);
            if (animatedFrame != null) {
                g.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, animatedFrame.texture(), imgX, y, 0, 0, w, h,
                         animatedFrame.width(), animatedFrame.height(), animatedFrame.width(), animatedFrame.height());
            } else {
                ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
                if (entry != null && entry.state() == ImageEntry.State.LOADED && entry.textureId() != null) {
                    g.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, entry.textureId(), imgX, y, 0, 0, w, h,
                         entry.width(), entry.height(), entry.width(), entry.height());
                } else {
                    boolean limited = entry != null && entry.state() == ImageEntry.State.FAILED
                        && entry.failure() != null && entry.failure().contains("rate limited");
                    String txt = limited
                        ? Text.translatable("e33chat.image.ratelimited").getString()
                        : entry != null && entry.state() == ImageEntry.State.FAILED
                            ? Text.translatable("e33chat.image.failed").getString()
                            : Text.translatable("e33chat.image.loading").getString();
                    UiLabel.draw(g, txt, DesktopLabels.Style.BODY, imgX, y+UiTokens.SM, w,
                        ChatBubbleTheme.alphaBlend(limited ? c().dangerText(c().panelBg()) : c().textSecondary(), (int) (255 * alpha)), false);
                }
            }
            Style st = Style.EMPTY
                .withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(ref.url())))
                .withHoverEvent(new HoverEvent.ShowText(Text.literal(ref.url())));
            clickableSpans.add(new ClickableSpan(imgX, y, w, h, st, ref));
            y += h + UiTokens.XS;
        }

        if (msg.duplicateCount() > 1) {
            String label = "x" + msg.duplicateCount();
            int lx = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - UiLabel.bodyWidth(label) - UiTokens.TIGHT) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP + UiTokens.TIGHT);
            UiLabel.draw(g, label, DesktopLabels.Style.BODY, lx, baseY + (showAvatar ? NAME_H + UiTokens.XS : UiTokens.XS)+4, UiLabel.bodyWidth(label)+UiTokens.TIGHT, ChatBubbleTheme.alphaBlend(c().duplicateLabel(), (int) (255 * alpha)), false);
        }



        // Hit-test region for avatar clicks / context menus: the message span.
        bubbleRects.add(new int[]{own ? avatarX - UiTokens.AVATAR_NAME_GAP - contentWidth             : avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP,
            baseY, contentWidth, y - baseY, index, avatarX, baseY, 0});
    }

    /** QQ-style emote: bubble-less image, max 64px, aligned by direction. */
    private void renderEmoteMessage(DrawContext g, ChatMessageStore.ChatMessage msg, int index, int baseY, boolean own, float alpha, boolean showAvatar) {
        BracketCodec.ParseResult parsed = parseImages(msg);
        if (parsed.images().isEmpty()) return;
        BracketCodec.ImageRef ref = parsed.images().get(0);

        int avatarX = own ? panelX + panelW - PAD - Appearance.avatarSize() : panelX + PAD;
        int nameY = baseY;

        if (showAvatar && !msg.senderName().getString().isEmpty()) {            int maxNameW = panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.MESSAGE_RESERVE;
            var names = BodyText.wrap(msg.senderName(), textRenderer, maxNameW);
            OrderedText nameSeq = names.size() == 1 ? names.get(0)
                : BodyText.quote(msg.senderName().getString(), textRenderer, maxNameW);
            int nameW = BodyText.width(nameSeq, textRenderer);
            int startX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - nameW) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP);
            renderLineWithClicks(g, nameSeq, startX, nameY,
                ChatBubbleTheme.alphaBlend(c().textPrimary(), (int) (255 * alpha)), null,
                index, 0, TextSpan.KIND_NAME, 1f, c().panelBg(), textSelection, false);
        }

        Identifier skin = com.niuqu.e33chat.render.SkinResolver.getSkin(msg.senderUUID(), msg.rawPlayerName());
        if (showAvatar) drawPlayerHead(g, skin, avatarX, baseY, Appearance.avatarSize(), Appearance.avatarSize() + 2 * UiTokens.AVATAR_OUTSET, alpha);

        int emoteY = baseY + (showAvatar ? NAME_H + UiTokens.XS : UiTokens.XS);
        int maxE = Math.max(16, Math.min(EMOTE_MAX_SIZE, panelW - Appearance.avatarSize() - PAD * 2 - UiTokens.FRAME));
        int w = maxE, h = maxE;
        var animated = animatedEntry(ref.url(), ref.name());
        var animatedFrame = animatedTex(animated);
        if (animatedFrame != null && animatedFrame.width() > 0 && animatedFrame.height() > 0) {
            float ratio = Math.min((float) maxE / animatedFrame.width(), (float) maxE / animatedFrame.height());
            ratio = Math.min(1f, ratio); // never upscale
            w = Math.max(1, (int) (animatedFrame.width() * ratio));
            h = Math.max(1, (int) (animatedFrame.height() * ratio));
        } else {
            ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
            if (entry != null && entry.state() == ImageEntry.State.LOADED
                    && entry.width() > 0 && entry.height() > 0) {
                float ratio = Math.min((float) maxE / entry.width(),
                    (float) maxE / entry.height());
                ratio = Math.min(1f, ratio); // never upscale
                w = Math.max(1, (int) (entry.width() * ratio));
                h = Math.max(1, (int) (entry.height() * ratio));
            }
        }
        int emoteX = own ? (avatarX - UiTokens.AVATAR_NAME_GAP - w) : (avatarX + Appearance.avatarSize() + BubbleLayout.AVATAR_GAP);
        if (animatedFrame != null) {
            g.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, animatedFrame.texture(), emoteX, emoteY, 0, 0, w, h,
                         animatedFrame.width(), animatedFrame.height(), animatedFrame.width(), animatedFrame.height());
        } else {
            ImageEntry entry = animatedPending(animated) ? null : ImageLoader.getOrLoad(ref.url());
            if (entry != null && entry.state() == ImageEntry.State.LOADED && entry.textureId() != null) {
                g.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, entry.textureId(), emoteX, emoteY, 0, 0, w, h,
                         entry.width(), entry.height(), entry.width(), entry.height());
            } else {
                boolean limited = entry != null && entry.state() == ImageEntry.State.FAILED
                    && entry.failure() != null && entry.failure().contains("rate limited");
                String txt = limited
                    ? Text.translatable("e33chat.image.ratelimited").getString()
                    : entry != null && entry.state() == ImageEntry.State.FAILED
                        ? Text.translatable("e33chat.image.failed").getString()
                        : Text.translatable("e33chat.image.loading").getString();
                UiLabel.draw(g, txt, DesktopLabels.Style.BODY, emoteX, emoteY+UiTokens.SM, w,
                    ChatBubbleTheme.alphaBlend(limited ? c().dangerText(c().panelBg()) : c().textSecondary(), (int) (255 * alpha)), false);
            }
        }
        clickableSpans.add(new ClickableSpan(emoteX, emoteY, w, h, Style.EMPTY, ref));
        bubbleRects.add(new int[]{emoteX, emoteY, w, h, index, avatarX, baseY, 0});
    }

    private void renderLineWithClicks(DrawContext g, OrderedText line, int x, int y, int color) {
        renderLineWithClicks(g, line, x, y, color, null);
    }

    private void renderLineWithClicks(DrawContext g, OrderedText line, int x, int y, int color, Style fallback) {
        renderLineWithClicks(g, line, x, y, color, fallback, -1, -1,
            TextSpan.KIND_CONTENT, 1f, 0, null);
    }

    private void renderLineWithClicks(DrawContext g, OrderedText line, int x, int y, int color,
                                      Style fallback, int messageIndex, int lineIndex,
                                      int kind, float scale, int backgroundRgb,
                                      ChatTextSelection selection) {
        renderLineWithClicks(g, line, x, y, color, fallback, messageIndex, lineIndex,
            kind, scale, backgroundRgb, selection, true);
    }

    /**
     * @param clickable false for lines that must never underline or register click
     *                  targets even when their styles carry a ClickEvent (the
     *                  sender-name row: the server attaches /tell click events to
     *                  names, and since c5104c40 routed names through this method
     *                  they showed an underline nobody asked for). Text selection
     *                  still works — that is the reason names go through here.
     */
    private void renderLineWithClicks(DrawContext g, OrderedText source, int x, int y, int color,
                                      Style fallback, int messageIndex, int lineIndex,
                                      int kind, float scale, int backgroundRgb,
                                      ChatTextSelection selection, boolean clickable) {
        renderLineWithClicks(g, source, x, y, color, fallback, messageIndex, lineIndex,
            kind, scale, backgroundRgb, selection, clickable, true);
    }

    private void renderLineWithClicks(DrawContext g, OrderedText source, int x, int y, int color,
                                      Style fallback, int messageIndex, int lineIndex,
                                      int kind, float scale, int backgroundRgb,
                                      ChatTextSelection selection, boolean clickable, boolean shadow) {
        OrderedText line = source;
        final List<Style> styles = new ArrayList<>();
        StringBuilder textBuilder = new StringBuilder();
        line.accept((i, st, cp) -> {
            styles.add(st);
            textBuilder.appendCodePoint(cp);
            return true;
        });
        String text = textBuilder.toString();

        int[] range = null;
        int selBg = 0;
        int selFg = 0;
        if (textSpans != null && messageIndex >= 0) {
            int w = BodyText.width(line, textRenderer);
            selBg = ChatTextSelection.selectionBg();
            selFg = ChatTextSelection.selectionFg();
            textSpans.add(new TextSpan(messageIndex, lineIndex, kind,
                x, y, w, textRenderer.fontHeight, text, scale, line));
            if (selection != null) {
                range = selection.rangeFor(textSpans.get(textSpans.size() - 1));
                if (range != null) {
                    int hx = x + prefixWidth(line, range[0]);
                    int hw = Math.max(1, prefixWidth(line, range[1]) - prefixWidth(line, range[0]));
                    com.niuqu.e33chat.render.RoundRectRenderer.rect(g, hx, y, hx + hw, y + textRenderer.fontHeight, selBg);
                }
            }
        }

        if (!clickable) {
            // No underline, no click target: draw the line as-is except for the
            // selection recolor, which is why the name row still comes through here.
            if (range == null) {
                BodyText.desktop(line).draw(g, line, x, y, color);
                return;
            }
            int[] idxPlain = {0};
            int[] plainRange = range;
            final int plainFg = selFg;
            OrderedText recolored = sink -> line.accept((i, st, cp) -> {
                int pos = idxPlain[0]++;
                Style out = pos >= plainRange[0] && pos < plainRange[1]
                    ? st.withColor(plainFg) : st;
                return sink.accept(i, out, cp);
            });
            BodyText.desktop(line).draw(g, recolored, x, y, color);
            return;
        }

        final int beforeCount = clickableSpans.size();
        int runStart = -1;
        Style runStyle = null;
        List<int[]> clickableCharRanges = new ArrayList<>();
        for (int idx = 0; idx <= styles.size(); idx++) {
            Style st = idx < styles.size() ? styles.get(idx) : null;
            boolean runClickable = st != null && (st.getClickEvent() != null || st.getHoverEvent() != null);
            if (runStyle == null) {
                if (runClickable) { runStart = idx; runStyle = st; }
            } else if (!runClickable || !st.equals(runStyle)) {
                int x0 = prefixWidth(line, runStart);
                int x1 = prefixWidth(line, idx);
                clickableSpans.add(new ClickableSpan(x + x0, y, x1 - x0, textRenderer.fontHeight, runStyle));
                clickableCharRanges.add(new int[]{runStart, idx});
                runStart = runClickable ? idx : -1;
                runStyle = runClickable ? st : null;
            }
        }

        if (fallback != null && fallback.getClickEvent() != null) {
            if (clickableSpans.size() == beforeCount) {
                clickableSpans.add(new ClickableSpan(x, y, BodyText.width(line, textRenderer), textRenderer.fontHeight,
                    fallback.withUnderline(true)));
                clickableCharRanges.add(new int[]{0, styles.size()});
            } else {
                for (int i = beforeCount; i < clickableSpans.size(); i++) {
                    ClickableSpan s = clickableSpans.get(i);
                    if (s.style.getClickEvent() == null) {
                        clickableSpans.set(i, new ClickableSpan(s.x, s.y, s.w, s.h,
                            s.style.withClickEvent(fallback.getClickEvent())));
                    }
                }
            }
        }

        if (range == null && clickableCharRanges.isEmpty()) {
            BodyText.desktop(line).draw(g, line, x, y, color, shadow);
            return;
        }
        int styleLen = styles.size();
        boolean[] hasClickEvent = new boolean[styleLen];
        for (int ri = 0; ri < clickableCharRanges.size(); ri++) {
            int spanIdx = beforeCount + ri;
            if (spanIdx < clickableSpans.size()
                && clickableSpans.get(spanIdx).style.getClickEvent() != null) {
                int[] r = clickableCharRanges.get(ri);
                for (int i = r[0]; i < r[1]; i++) hasClickEvent[i] = true;
            }
        }

        int[] idx = {0};
        int[] selectionRange = range;
        int selectionFg = selFg;
        OrderedText decorated = sink -> line.accept((i, st, cp) -> {
            int pos = Math.min(idx[0]++, styleLen);
            boolean underline = pos < styleLen ? hasClickEvent[pos] : st.getClickEvent() != null;
            Style out = underline && !st.isUnderlined() ? st.withUnderline(true) : st;
            if (selectionRange != null && pos >= selectionRange[0] && pos < selectionRange[1]) {
                out = out.withColor(selectionFg);
            }
            return sink.accept(i, out, cp);
        });
        BodyText.desktop(line).draw(g, decorated, x, y, color, shadow);
    }

    private int prefixWidth(OrderedText line, int count) {
        return BodyText.desktop(line).layout().prefix(count);
    }

    private Style findRootClickStyle(Text c) {
        // Only a click event on the root/wrapper style is a true "parent-level"
        // fallback. A click event buried in one sibling must NOT underline or
        // make clickable unrelated lines/segments; per-character styles already
        // carry inherited parent styles, so the recursive search is unnecessary
        // and caused whole-line underlines on system messages.
        Style s = c.getStyle();
        return s != null && s.getClickEvent() != null ? s : null;
    }

    private Style getHoveredStyle(double mouseX, double mouseY) {
        if (!visibleMessageAt(mouseX, mouseY)) return null;
        for (ClickableSpan s : clickableSpans) {
            if (mouseX >= s.x && mouseX <= s.x + s.w
                && mouseY >= s.y && mouseY <= s.y + s.h)
                return s.style;
        }
        return null;
    }

    private void renderNotificationBar(DrawContext g, int mouseX, int mouseY) {
        if (newMessageCount <= 0) return;
        int notifY = composerTop() - NOTIF_H - (searchPanel.visible ? ComposerLayout.FIELD + ComposerLayout.GAP : 0);
        ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.DIVIDER), panelX, notifY - 1, panelW, 1, getAnimProgress());
        int idle = c().notificationText();
        int textY = notifY + (NOTIF_H - textRenderer.fontHeight) / 2;
        String ct = Text.translatable("e33chat.notif.new_messages", newMessageCount).getString() + " ▽";
        notifCountLeft = panelX + PAD;
        notifCountRight = notifCountLeft + UiLabel.bodyWidth(ct);
        notifBarTextY = textY;
        boolean h = mouseX >= notifCountLeft && mouseX <= notifCountRight
            && mouseY >= textY && mouseY <= textY + textRenderer.fontHeight;
        UiLabel.draw(g, ct, DesktopLabels.Style.BODY, notifCountLeft, textY+UiTokens.SM, UiLabel.bodyWidth(ct)+UiTokens.TIGHT, h ? c().textPrimary() : idle, false);
        if (hasNewMentionOrQuote) {
            String mt = Text.translatable("e33chat.notif.mention").getString() + " ▽";
            notifMentionLeft = panelX + panelW - PAD - UiLabel.bodyWidth(mt);
            notifMentionRight = notifMentionLeft + UiLabel.bodyWidth(mt);
            h = mouseX >= notifMentionLeft && mouseX <= notifMentionRight
                && mouseY >= textY && mouseY <= textY + textRenderer.fontHeight;
            UiLabel.draw(g, mt, DesktopLabels.Style.BODY, notifMentionLeft, textY+UiTokens.SM, UiLabel.bodyWidth(mt)+UiTokens.TIGHT, h ? c().textPrimary() : idle, false);
        } else {
            notifMentionLeft = -1; notifMentionRight = -1;
        }
    }

    private void renderContextMenu(DrawContext g, int mouseX, int mouseY) {
        if (contextMsgIndex < 0) return;
        int menuH = CTX_ITEM_H * 2 + UiTokens.MESSAGE_MENU_GAP;
        int menuX = ComposerLayout.menuLeft(contextX, panelX, panelW, contextWidth);
        int menuY = ComposerLayout.menuTop(contextY, menuH, messageTrackTop, messageBottom());
        float alpha = getAnimProgress() * contextPose.alpha();

        var c = c();
        int mx = menuX, my = menuY;
        RoundRectRenderer.floatingPanel(g, mx, my, contextWidth, menuH, c.contextBg(), alpha);
        contextRow(g, c, mx, my, mouseX, mouseY, "copy", "copy", alpha);
        contextRow(g, c, mx, my + 1 * (CTX_ITEM_H + UiTokens.MESSAGE_MENU_GAP), mouseX, mouseY, "quote", "quote", alpha);
    }

    private void renderAvatarContextMenu(DrawContext g, int mouseX, int mouseY) {
        if (contextAvatarIndex < 0) return;
        int menuH = CTX_ITEM_H * 4 + 3 * UiTokens.AVATAR_MENU_GAP;
        int menuX = ComposerLayout.menuLeft(contextAvatarX, panelX, panelW, contextWidth);
        int menuY = ComposerLayout.menuTop(contextAvatarY, menuH, messageTrackTop, messageBottom());
        float alpha = getAnimProgress() * contextPose.alpha();

        var c = c();
        int mx = menuX, my = menuY;
        ChatMessageStore.ChatMessage avaMsg = ChatMessageStore.getMessageAt(contextAvatarIndex);
        boolean isBlocked = avaMsg != null
            && BlockList.isPlayerBlocked(avaMsg.rawPlayerName(), avaMsg.senderName(),
                ChatBubbleClientSetup.config().blockedPlayers());
        boolean useTpa = ChatMessageStore.useTpa();
        RoundRectRenderer.floatingPanel(g, mx, my, contextWidth, menuH, c.contextBg(), alpha);
        contextRow(g, c, mx, my, mouseX, mouseY, "tp", useTpa ? "tpa" : "tp", alpha);
        contextRow(g, c, mx, my + 1 * (CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP), mouseX, mouseY, "whisper", "whisper", alpha);
        contextRow(g, c, mx, my + 2 * (CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP), mouseX, mouseY, "block", isBlocked ? "unblock" : "block", alpha);
        contextRow(g, c, mx, my + 3 * (CTX_ITEM_H + UiTokens.AVATAR_MENU_GAP), mouseX, mouseY, "profile", "profile", alpha);
    }

    private void contextRow(DrawContext g, ChatBubbleTheme.Colors c, int x, int y,
                                   int mouseX, int mouseY, String icon, String key, float alpha) {
        int cy = y + CTX_ITEM_H / 2;
        int opacity = (int)(alpha * 255);
        boolean hot = new ComposerLayout.Box(x, y, contextWidth, CTX_ITEM_H).contains(mouseX, mouseY);
        float level = feedback.level("context:" + key, UiFeedback.Family.ROW, hot, false);
        RoundRectRenderer.inset(g, x+UiTokens.XS, y+UiTokens.XS, x+contextWidth-UiTokens.XS, y+CTX_ITEM_H-UiTokens.XS, UiFeedback.Family.ROW.radius,
                c.emphasis(c.popupHover(), level, alpha));
        boolean blocking = "block".equals(key);
        int ink = ChatBubbleTheme.alphaBlend(blocking ? c.dangerText(hot ? c.popupHover() : c.contextBg()) : c.textPrimary(), opacity);
        RoundRectRenderer.fill(g, x+UiTokens.ICON_INSET, cy-UiTokens.MD, x+UiTokens.ICON_INSET+UiFeedback.ICON, cy+UiTokens.MD, -com.niuqu.e33chat.render.SvgIcons.id(icon), ink);
        String label = Text.translatable("e33chat.context." + key).getString();
        int available = contextWidth - UiTokens.MENU_TEXT_RESERVE;
        if (hot && alpha >= .99f && UiLabel.labelWidth(label, DesktopLabels.Style.LABEL) > available) {
            feedback.clippedMenuLabel(label);
        }
        UiLabel.draw(g, label, DesktopLabels.Style.LABEL, x+UiTokens.MENU_LABEL, cy, available, ink, false);
    }


    private static final int REPLY_BAR_H = ComposerLayout.CHIP;

    private void renderReplyBar(DrawContext g, int mouseX, int mouseY) {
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
        if (sender.isEmpty()) sender = Text.translatable("e33chat.sender.system").getString();
        String preview = sender + ": " + ChatMessageStore.singleLine(target.content().getString());
        UiLabel.draw(g, preview, DesktopLabels.Style.BODY, start, center, cancel.x() - start - UiTokens.SM, color, false);
        float level = feedback.level("replyCancel", UiFeedback.Family.TOOL, cancel.contains(mouseX, mouseY), false);
        RoundRectRenderer.inset(g, cancel.x(), cancel.y(), cancel.x()+cancel.w(), cancel.y()+cancel.h(),
            UiFeedback.Family.TOOL.radius, ChatBubbleTheme.alphaBlend(c().iconHover(), Math.round(255 * alpha * level)));
        int inset = (cancel.w() - UiFeedback.ICON)/2;
        drawTextureIconAlpha(g, iconTex("close"), cancel.x()+inset, cancel.y()+inset, UiFeedback.ICON, alpha);
    }

    private boolean isMouseOverReplyCancel(double mx, double my) {
        return replyTargetIndex >= 0 && composer().cancel().contains(mx, my);
    }

    private int messageBottom() {
        return msgBottom - (searchPanel.visible ? ComposerLayout.FIELD + ComposerLayout.GAP : 0)
                - (newMessageCount > 0 ? NOTIF_H : 0) - (replyTargetIndex >= 0 ? REPLY_BAR_H : 0);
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
        String tab = com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL;
        if (whisperPartner == null && com.niuqu.e33chat.chat.GroupChannelState.TAB_SYSTEM.equals(tab)) return false;
        String group = whisperPartner != null || tab == null || com.niuqu.e33chat.chat.GroupChannelState.isPseudoTab(tab) ? null : tab;
        return msg != null && !msg.isSystem() && java.util.Objects.equals(msg.whisperPartner(), whisperPartner)
            && java.util.Objects.equals(msg.group(), group);
    }

    private void renderChoices(DrawContext g, int mx, int my) {
        int x = panelX + UiTokens.MD, w = panelW - UiTokens.XL;
        if (choices.isEmpty()) return;
        RoundRectRenderer.floatingPanel(g, x, messageBottom()-choices.size()*16-2, w, choices.size()*16+4, c().popupBg(), getAnimProgress());
        for (int i = 0; i < choices.size(); i++) {
            var msg = choices.get(i);
            int y = messageBottom() - (i + 1) * 16;
            if (mx >= x && mx < x+w && my >= y && my < y+UiTokens.FRAME)
                RoundRectRenderer.inset(g, x+UiTokens.XS, y, x+w-UiTokens.XS, y+UiTokens.FRAME, UiFeedback.Family.ROW.radius, c().sidebarItemSelected());
            String line = msg.senderName().getString() + ": " + ChatMessageStore.singleLine(msg.content().getString());
            UiLabel.draw(g, line, DesktopLabels.Style.LABEL, x+UiTokens.ICON_INSET, y+UiTokens.LG, w-2*UiTokens.ICON_INSET, c().textPrimary(), false);
        }
    }

    private void chooseReply(int index) {
        var msg = ChatMessageStore.getMessageAt(index);
        if (!canQuote(msg)) return;
        replyTargetIndex = index;
        replyMessage = msg;
        setFocused(chatField);
        if (scrollOffset >= maxScroll) scrollToBottom = true;
    }

    // A worker may finish after a tab change. Never inject its result into another conversation.
    private boolean deferUpload(String conversation, String value) {
        return deferUpload(conversation, value, null);
    }

    private boolean deferUpload(String conversation, String value, UploadQueue.UploadJob job) {
        if (client.currentScreen == this) {
            refreshConversation();
            if (conversation.equals(currentDraft)) return false;
            Draft old = drafts.get(conversation);
            String text = com.niuqu.e33chat.image.UploadDraft.append(old == null ? "" : old.text(), value);
            if (text == null) {
                uploadToastTicks = 60;
                return true;
            }
            if (old == null || (old.text().isEmpty() && old.reply() == null)) {
                drafts.put(conversation, new Draft(text, job == null ? -1 : job.replyIndex(),
                    job == null ? null : job.reply()));
            } else {
                drafts.put(conversation, new Draft(text, old.index(), old.reply()));
            }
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
        return whisperPartner == null ? "tab:" + com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL : "dm:" + whisperPartner;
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
        if (sidebarSearchBox != null) sidebarSearchBox.setText("");
        setFocused(chatField);
        scrollToBottom = true;
    }

    private boolean dismissDrawer() {
        if (!ComposerLayout.fitsSidebar(width) && (sidebarOpen || sidebarAnimating)) {
            sidebarOpen = sidebarAnimating = sidebarTargetOpen = false;
            sidebarSearchBox.setVisible(false);
            setFocused(chatField);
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
        hideContext();
        textSelection.clear();
        bubbleRects.clear();
        clickableSpans.clear();
        textSpans.clear();
        historyBuffer = "";
        historyPos = historySize();
        newMessageCount = lastSeenMessageCount = 0;
        hasNewMentionOrQuote = false;
        latestMentionIndex = -1;
        readingAnchor.reset();
        scrollAnimActive = false;
        firstRender = true;
        searchMatches.clear();
        searchMatchIdx = searchHighlightIndex = -1;
        currentDraft = draftKey();
        choices.clear();
        drafts.put(previous, new Draft(chatField.getText(), replyTargetIndex, replyMessage));
        Draft draft = drafts.remove(draftKey());
        chatField.setText(draft == null ? "" : draft.text());
        replyTargetIndex = draft == null ? -1 : draft.index();
        replyMessage = draft == null ? null : draft.reply();
        setFocused(chatField);
        if (searchPanel.visible) onSearchEdited(searchInput.getText());
        scrollToBottom = true;
    }

    private void renderMentionPopup(DrawContext g, int mouseX, int mouseY) {
        if (!showMentions || mentionCandidates.isEmpty()) return;
        int maxW = 60;
        for (String name : mentionCandidates) maxW = Math.max(maxW, UiLabel.bodyWidth(name));
        int popupW = ComposerLayout.popupWidth(maxW + UiTokens.FRAME, panelW);
        int visible = Math.min(mentionCandidates.size(), 8);
        int popupH = visible * UiFeedback.MENU_ROW + UiTokens.SM;
        int popupX = ComposerLayout.popupLeft(panelX);
        int popupY = ComposerLayout.popupTop(messageBottom(), popupH);
        if (popupY < msgTop) popupY = msgTop;

        RoundRectRenderer.floatingPanel(g, popupX, popupY, popupW, popupH, c().popupBg(), getAnimProgress());
        int startIdx = Math.max(0, mentionIdx - visible + 1);
        int endIdx = Math.min(mentionCandidates.size(), startIdx + visible);
        if (endIdx - startIdx < visible) startIdx = Math.max(0, endIdx - visible);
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

    private void renderToast(DrawContext g) {
        int alpha;
        String text;
        int color;
        if (uploadToastTicks > 0) {
            alpha = Animation.fadeInOut(uploadToastTicks, 5, 20, 5);
            color = ChatBubbleTheme.alphaBlend(c().dangerText(c().toastBg()), alpha);
            text = Text.translatable("e33chat.upload.failed").getString();
        } else if (uploadBusyTicks > 0) {
            // Upload-in-progress hint; cleared by the worker when the job finishes.
            // Same look as the copy toast (TOAST_BG texture + toastText color).
            alpha = 200;
            color = (alpha << 24) | (c().toastText() & 0x00FFFFFF);
            text = Text.translatable("e33chat.upload.start").getString();
        } else {
            if (copyToastTicks <= 0) return;
            alpha = Animation.fadeInOut(copyToastTicks, 5, 20, 5);
            color = (alpha << 24) | (c().toastText() & 0x00FFFFFF);
            text = Text.translatable(toastText != null ? toastText : "e33chat.toast.copied").getString();
        }
        int tw = Math.min(panelW-UiTokens.XL, UiLabel.bodyWidth(text));
        int tx = UiLayout.centerX(panelX, panelW, tw);
        int ty = messageBottom() - UiTokens.MARGIN;
        // Background fades with the text, at half opacity like the strong-hint bar
        // TOAST_BG 烘焙不透明 toastBg；纹理 × 动态 alpha = 半透明淡入淡出。2.2.4 黑块根因：
        // 当时 blit 无 alpha 通道渲染不透明纯黑 → drawWithAlpha 后纹理可覆盖 + 透明度可控
        ColoredTextureRenderer.drawWithAlpha(g, UiTextureManager.rl(UiElement.TOAST_BG),
            tx - UiTokens.MD, ty - UiTokens.XS, tw + UiTokens.XL, textRenderer.fontHeight + UiTokens.SM, (alpha / 2) / 255f);
        UiLabel.draw(g, text, DesktopLabels.Style.BODY, tx, ty+UiTokens.SM, tw+UiTokens.TIGHT, color, false);
    }

    /** Shows the info toast for 30 ticks (shared with the "copied" toast). */
    private void showToast(String key) {
        toastText = key;
        copyToastTicks = 30;
    }

    /** Resets per-screen chat state after the history is cleared. */
    private void resetChatStateAfterClear() {
        privateHistory.clear();
        historyBuffer = "";
        historyPos = historySize();
        newMessageCount = lastSeenMessageCount = 0;
        hasNewMentionOrQuote = false;
        latestMentionIndex = -1;
        readingAnchor.reset();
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
        sidebarPane.setOffset(0);
        sidebarMaxScroll = 0;
        // bubbleRects / clickableSpans / textSpans are cleared every render pass,
        // so they need no explicit reset here. msgHeightCache is content-derived
        // and keyed by message identity, so a stale entry is impossible and the
        // render-pass size bound trims entries for messages that left the list.
    }

    private boolean presetsOpen;
    private long presetsStart, presetsClose;
    private long previewStart, previewClose;
    private UiFeedback.PopupPose previewPose = UiFeedback.PopupPose.HIDDEN;
    private int previewButton = -1;

    private void closePreview() {
        if (previewClose == 0) beginPopupClose(t -> previewClose = t, preview::close);
    }

    private void openPresets() {
        settingsMenu.resetClearArmed();
        settingsMenu.visible = emojiPanel.visible = quickChatPanel.visible = false;
        quickChatInput.setVisible(false);
        if (searchPanel.visible) closeSearchPanel();
        hideGroupBrowser();
        contextAvatarIndex = contextMsgIndex = -1;
        showMentions = false;
        setFocused(chatField);
        presetsClose = 0;
        presetsStart = Util.getMeasuringTimeMs();
        presetsOpen = true;
        feedback.press("rail.theme", presetsStart);
    }

    private void closePresets() {
        beginPopupClose(t -> presetsClose = t, () -> presetsOpen = false);
    }

    private void applyPreset(ChatBubbleTheme next) {
        if (next == theme()) return;
        if (!ChatBubbleClientSetup.saveConfig(ChatBubbleClientSetup.config().withTheme(next.name().toLowerCase(java.util.Locale.ROOT)))) return;
        int editColor = next.light() ? c().textSecondary() : c().textPrimary();
        chatField.setEditableColor(editColor);
        chatField.setUneditableColor(c().textMuted());
        sidebarSearchBox.setEditableColor(editColor);
        sidebarSearchBox.setUneditableColor(editColor);
        groupCreateInput.setEditableColor(editColor);
        groupCreateInput.setUneditableColor(c().textMuted());
        quickChatInput.setEditableColor(editColor);
        quickChatInput.setUneditableColor(c().textMuted());
        searchInput.setEditableColor(editColor);
        searchInput.setUneditableColor(c().textMuted());
        int cmdAlpha = next.light() ? 0x99 : 0xDD;
        commandSuggestions = new ChatInputSuggestor(client, this, chatField, textRenderer,
            false, false, 0, com.niuqu.e33chat.render.CommandPanel.LIMIT, true, ChatBubbleTheme.alphaBlend(c().panelBg(), cmdAlpha));
        commandSuggestions.setCanLeave(false); // vanilla parity; see the init() site
        commandSuggestions.setWindowActive(true);
        commandSuggestions.refresh();
    }

    private void renderPresets(DrawContext g, int mx, int my, float alpha) {
        var panel = ComposerLayout.themePopup(height);
        RoundRectRenderer.floatingPanel(g, panel.x(), panel.y(), panel.w(), panel.h(), c().popupBg(), alpha);
        for (var preset : ChatBubbleTheme.values()) {
            var row = ComposerLayout.themeRow(height, preset);
            boolean active = preset == theme();
            float level = feedback.level(preset, UiFeedback.Family.ROW, row.contains(mx, my), false);
            int cy = row.y() + row.h()/2;
            RoundRectRenderer.inset(g, row.x(), row.y(), row.x()+row.w(), row.y()+row.h(),
                UiFeedback.Family.ROW.radius, c().popupItem(active, level, alpha));
            int x = row.x() + UiTokens.MD;
            int opacity = Math.round(alpha * 255);
            RoundRectRenderer.inset(g, x, cy-UiTokens.MD, x+UiFeedback.ICON, cy+UiTokens.MD, UiFeedback.Family.TOOL.radius,
                ChatBubbleTheme.alphaBlend(c().textMuted(), opacity));
            RoundRectRenderer.inset(g, x+UiTokens.HAIRLINE, cy-UiTokens.COMPACT, x+UiFeedback.ICON-UiTokens.HAIRLINE, cy+UiTokens.COMPACT,
                UiFeedback.Family.TOOL.radius, ChatBubbleTheme.alphaBlend(preset.colors().panelBg(), opacity));
            String name = Text.translatable("e33chat.theme." + preset.name().toLowerCase(java.util.Locale.ROOT)).getString();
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
            case 0: // search
                if (quickChatPanel.visible) beginPopupClose(s -> quickCloseStart = s, () -> {
                    quickChatPanel.visible = false;
                    quickChatInput.setVisible(false);
                });
                if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                // Reopening must clear a stale close timestamp or the pending close
                // (finishPopupClose in tick) hides the just-reopened popup again.
                searchCloseStart = 0;
                searchPanel.visible = true;
                searchAnimStart = Util.getMeasuringTimeMs();
                searchInput.setText("");
                searchMatches.clear(); searchMatchIdx = -1; searchHighlightIndex = -1;
                setFocused(searchInput);
                break;
            case 1: // quick_chat
                if (searchPanel.visible) closeSearchPanel();
                if (emojiPanel.visible) beginPopupClose(s -> emojiCloseStart = s, () -> emojiPanel.visible = false);
                quickCloseStart = 0;
                quickChatPanel.visible = true;
                quickAnimStart = Util.getMeasuringTimeMs();
                quickChatPanel.resetScroll();
                quickChatInput.setText("");
                setFocused(chatField);
                break;
            case ChatSettingsMenu.ACTION_IMAGE:
                String conversation = currentDraft;
                NativeFileDialog.pickImage(file -> {
                    if (file == null) return;
                    if (!file.isFile() || !EmoteStore.isImageFile(file)) {
                        showToast("e33chat.upload.failed");
                    } else if (!uploadQueue.enqueue(new UploadQueue.UploadJob(file, null, null, false, null, conversation))) {
                        showToast("e33chat.upload.queue_full");
                    }
                });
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
        searchInput.setVisible(false);
        searchMatches.clear(); searchMatchIdx = -1; searchHighlightIndex = -1;
        setFocused(chatField);
    }

    private final IMBlockerCompat.Caret imeCaret = new IMBlockerCompat.Caret();

    private void syncIme(int caret, int y) {
        if (!chatField.isFocused() || !IMBlockerCompat.active(chatField)) return;
        int left = imeCaret.left(chatField, caret, viewport.poseScale(), viewport.pixels(), chatField.getText(), chatField.getCursor(), chatField.getWidth());
        int top = Math.round(y * viewport.poseScale());
        if (chatField.getX() != left || chatField.getY() != top) {
            chatField.setX(left);
            chatField.setY(top);
            IMBlockerCompat.boundsChanged(chatField);
        }
    }

    private int editorStart;

    private EditorLine editorLine() {
        EditorLine line = UiLabel.position(EditorLine.desktop(chatField.getText(), chatField.getCursor(), chatField.getWidth(), editorStart, UiLabel::editorAdvance, UiLabel::editorCluster));
        editorStart = line == null ? 0 : line.start();
        return line;
    }

    private boolean drawEditor(DrawContext g) {
        if (chatField.getText().isEmpty()) {
            int x = inputX + painted.offset(), y = composer().editorY();
            syncIme(x, y);
            UiLabel.draw(g, Text.translatable("e33chat.composer.hint").getString(), DesktopLabels.Style.LABEL,
                    x + UiTokens.XS, y + UiTokens.SM, chatField.getWidth() - UiTokens.XS,
                    ChatBubbleTheme.alphaBlend(c().textMuted(), Math.round(200 * getAnimProgress())), false);
            if (chatField.isFocused() && System.currentTimeMillis() % 1000 < 550) {
                RoundRectRenderer.rect(g, x, y-1, x+1, y+UiTokens.SECTION, c().textPrimary());
            }
            return true;
        }
        var line = editorLine();
        if (line == null) return false;
        int x = inputX + painted.offset(), y = composer().editorY(), caret = x + line.x(chatField.getCursor());
        syncIme(caret, y);
        int anchor = x + line.x(((EditorAccessor) chatField).e33chat$anchor());
        if (chatField.isFocused() && anchor != caret) RoundRectRenderer.inset(g, Math.min(anchor, caret), y-1, Math.max(anchor, caret), y+UiTokens.SECTION, UiTokens.HAIRLINE_RADIUS, c().selection());
        UiLabel.draw(g, line.text().substring(line.start(), line.end()), DesktopLabels.Style.EDITOR,
            x, y+UiTokens.SM, chatField.getWidth()+UiTokens.TIGHT, c().textPrimary(), false);
        String suggestion = ((EditorAccessor) chatField).e33chat$suggestion();
        if (suggestion != null && !suggestion.isEmpty() && line.end() == line.text().length()) {
            int tail = line.x(line.end());
            UiLabel.draw(g, suggestion, DesktopLabels.Style.EDITOR, x + tail, y + UiTokens.SM,
                chatField.getWidth() - tail, c().textMuted(), false);
        }
        if (chatField.isFocused() && System.currentTimeMillis() % 1000 < 550)
            RoundRectRenderer.rect(g, caret, y-1, caret+1, y+UiTokens.SECTION, c().textPrimary());
        return true;
    }

    private void placeEditorCursor(EditorLine line, double mx, boolean selecting) {
        int index = line.hit(mx - inputX - painted.offset());
        chatField.setCursor(index, selecting);
    }

    private void renderBottomBar(DrawContext g, int mouseX, int mouseY, float panelAlpha) {
        var layout = composer();
        float alpha = getAnimProgress();
        var field = layout.inputSurface();
        var editor = layout.editor();
        float focus = feedback.level("editor", UiFeedback.Family.FIELD,
                editor.contains(mouseX, mouseY), chatField.isFocused());
        RoundRectRenderer.field(g, field, editor, c(), focus, alpha);
        renderReplyBar(g, mouseX, mouseY);
        var send = layout.send();
        for (var tool : ComposerLayout.Tool.values()) {
            var box = layout.tool(tool);
            boolean active = switch (tool) {
                case MORE -> settingsMenu.visible;
                case EMOJI -> emojiPanel.visible;
            };
            float level = feedback.level(tool, UiFeedback.Family.TOOL, box.contains(mouseX, mouseY), false);
            box = box.depressed(feedback.depression(tool));
            RoundRectRenderer.control(g, box.x(), box.y(), box.x()+box.w(), box.y()+box.h(), UiFeedback.Family.TOOL.radius,
                ChatBubbleTheme.alphaBlend(c().tool(level, active), Math.round(255 * alpha)), level);
            drawTextureIconAlpha(g, iconTex(tool.texture), box.x()+(box.w()-UiFeedback.ICON)/2, box.y()+(box.h()-UiFeedback.ICON)/2, UiFeedback.ICON, alpha);
        }

        boolean sendHot = send.contains(mouseX, mouseY);
        send = send.depressed(feedback.depression("send"));
        float sendLevel = feedback.level("send", UiFeedback.Family.ACTION, sendHot, false);
        RoundRectRenderer.control(g, send.x(), send.y(), send.x()+send.w(), send.y()+send.h(), UiFeedback.Family.ACTION.radius,
            ChatBubbleTheme.alphaBlend(c().send(sendLevel), (int)(alpha*255)), sendLevel);
        drawTextureIconAlpha(g, iconTex("send"), send.x()+(send.w()-UiFeedback.ICON)/2, send.y()+(send.h()-UiFeedback.ICON)/2, UiFeedback.ICON, alpha);
    }

    private void renderRail(DrawContext g, int mx, int my, float alpha) {
        // Quarter-unit rule on the rail's inner edge (one pixel at 4x).
        g.getMatrices().pushMatrix();
        g.getMatrices().scale(0.25f, 1f);
        RoundRectRenderer.rect(g, ComposerLayout.RAIL * 4 - 1, 0,
                ComposerLayout.RAIL * 4, height, ChatBubbleTheme.fade(c().sidebarDivider(), alpha));
        g.getMatrices().popMatrix();
        var self = net.minecraft.client.MinecraftClient.getInstance().player;
        if (self != null) drawPlayerHead(g, com.niuqu.e33chat.render.SkinResolver.getSkin(self.getUuid(), self.getName().getString()),
            6, ComposerLayout.HEADER_CENTER - UiTokens.LG, 16, 18, alpha);
        railButton(g, mx, my, 0, "public_icon", !contacts, alpha);
        railButton(g, mx, my, 1, "profile", contacts, alpha);
        railButton(g, mx, my, 2, "announcement", false, alpha);
        railButton(g, mx, my, 3, "theme", presetsOpen, alpha);
        railButton(g, mx, my, 4, "settings", false, alpha);
    }

    private void railButton(DrawContext g, int mx, int my, int index, String icon, boolean selected, float alpha) {
        var box = ComposerLayout.railButton(height, index);
        if (box.w() == 0) return;
        String key = "rail." + icon;
        float selection = feedback.selection(key, selected);
        float level = feedback.level(key, UiFeedback.Family.TOOL, box.contains(mx, my), false);
        box = box.depressed(feedback.depression(key));
        if (selection > 0) RoundRectRenderer.currentRow(g, -UiTokens.XS, box.y(), box.h(), ChatBubbleTheme.fade(c().focusRing(), alpha * selection));
        if (selection > 0 || level > 0) RoundRectRenderer.inset(g, box.x(), box.y(), box.x()+box.w(), box.y()+box.h(),
            UiFeedback.Family.TOOL.radius, c().navigation(selection, level, alpha));
        int inset = Math.min(UiTokens.TIGHT, Math.max(0, (box.w() - UiFeedback.ICON) / 2));
        if (index == 0) ChatSidebar.drawChatIcon(g, box.x()+inset, box.y()+inset, box.w()-2*inset, c().textPrimary(), alpha);
        else drawTextureIconAlpha(g, iconTex(icon), box.x()+inset, box.y()+inset, box.w()-2*inset, alpha);
    }

    static void drawTextureIcon(DrawContext g, Identifier tex, int x, int y, int size) {
        drawTextureIconAlpha(g, tex, x, y, size, 1f);
    }

    /** 带透明度图标的绘制：与 drawTextureIcon 同采样语义，但走带 alpha 的渲染路径（弹层淡入用）。 */
    public static void drawTextureIconAlpha(DrawContext g, Identifier tex, int x, int y, int size, float alpha) {
        com.niuqu.e33chat.texture.ColoredTextureRenderer.drawWithAlpha(g, tex, x, y, size, size, alpha);
    }

    private void drawPlayerHead(DrawContext g, Identifier skin, int x, int y, int baseSize, int hatSize, float alpha) {
        if (alpha <= 0.003f) return;
        ColoredTextureRenderer.drawWithAlpha(g, skin, x, y, baseSize, baseSize, 8.0F, 8.0F, 8, 8, 64, 64, alpha);
        int hatOff = (hatSize - baseSize) / 2;
        ColoredTextureRenderer.drawWithAlpha(g, skin, x - hatOff, y - hatOff, hatSize, hatSize, 40.0F, 8.0F, 8, 8, 64, 64, alpha);
    }





    private void jumpToMessage(int msgIndex) {
        var messages = ChatMessageStore.conversation(whisperPartner);
        if (msgIndex < 0 || msgIndex >= messages.size()) return;
        readingAnchor.jumpTo(messages.get(msgIndex));
        newMessageCount = 0;
        hasNewMentionOrQuote = false;
        latestMentionIndex = -1;
        lastSeenMessageCount = messages.size();
    }

    private static Text parseColorCodes(String s) {
        if (s.indexOf('&') < 0) return Text.literal(s);
        MutableText out = Text.empty();
        Style style = Style.EMPTY;
        StringBuilder run = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '&' && i + 1 < s.length() && isFormatCode(s.charAt(i + 1))) {
                if (run.length() > 0) {
                    out.append(Text.literal(run.toString()).fillStyle(style));
                    run.setLength(0);
                }
                style = applyCode(style, s.charAt(i + 1));
                i++;
            } else {
                run.append(c);
            }
        }
        if (run.length() > 0) out.append(Text.literal(run.toString()).fillStyle(style));
        return out;
    }

    private static Style applyCode(Style st, char c) {
        switch (Character.toLowerCase(c)) {
            case '0': return st.withColor(Formatting.BLACK.getColorValue() != null ? Formatting.BLACK.getColorValue() : null);
            case '1': return st.withColor(Formatting.DARK_BLUE.getColorValue() != null ? Formatting.DARK_BLUE.getColorValue() : null);
            case '2': return st.withColor(Formatting.DARK_GREEN.getColorValue() != null ? Formatting.DARK_GREEN.getColorValue() : null);
            case '3': return st.withColor(Formatting.DARK_AQUA.getColorValue() != null ? Formatting.DARK_AQUA.getColorValue() : null);
            case '4': return st.withColor(Formatting.DARK_RED.getColorValue() != null ? Formatting.DARK_RED.getColorValue() : null);
            case '5': return st.withColor(Formatting.DARK_PURPLE.getColorValue() != null ? Formatting.DARK_PURPLE.getColorValue() : null);
            case '6': return st.withColor(Formatting.GOLD.getColorValue() != null ? Formatting.GOLD.getColorValue() : null);
            case '7': return st.withColor(Formatting.GRAY.getColorValue() != null ? Formatting.GRAY.getColorValue() : null);
            case '8': return st.withColor(Formatting.DARK_GRAY.getColorValue() != null ? Formatting.DARK_GRAY.getColorValue() : null);
            case '9': return st.withColor(Formatting.BLUE.getColorValue() != null ? Formatting.BLUE.getColorValue() : null);
            case 'a': return st.withColor(Formatting.GREEN.getColorValue() != null ? Formatting.GREEN.getColorValue() : null);
            case 'b': return st.withColor(Formatting.AQUA.getColorValue() != null ? Formatting.AQUA.getColorValue() : null);
            case 'c': return st.withColor(Formatting.RED.getColorValue() != null ? Formatting.RED.getColorValue() : null);
            case 'd': return st.withColor(Formatting.LIGHT_PURPLE.getColorValue() != null ? Formatting.LIGHT_PURPLE.getColorValue() : null);
            case 'e': return st.withColor(Formatting.YELLOW.getColorValue() != null ? Formatting.YELLOW.getColorValue() : null);
            case 'f': return st.withColor(Formatting.WHITE.getColorValue() != null ? Formatting.WHITE.getColorValue() : null);
            case 'k': return st.withObfuscated(true);
            case 'l': return st.withBold(true);
            case 'm': return st.withStrikethrough(true);
            case 'n': return st.withUnderline(true);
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
        String raw = chatField.getText().trim();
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
                ChatMessageStore.debugLog("[e33chat] upload skip | not a live file | raw=" + raw);
                sendMessageText(raw);
                return;
            }
            if (uploadQueue.enqueue(new UploadQueue.UploadJob(new java.io.File(localPath), null, null, false, raw, currentDraft, replyTargetIndex, replyMessage))) {
                clearReply();
                chatField.setText("");
                savedInput = "";
                client.player.sendMessage(Text.translatable("e33chat.upload.wait"), false);
                ChatMessageStore.debugLog("[e33chat] upload block | queued=" + uploadQueue.pending() + " | raw=" + raw);
            } else {
                client.player.sendMessage(Text.translatable("e33chat.upload.queue_full"), false);
            }
            return;
        }
        sendMessageText(raw);
    }

    private void appendUpload(String value) {
        String merged = com.niuqu.e33chat.image.UploadDraft.append(chatField.getText(), value);
        if (merged == null) {
            uploadToastTicks = 60;
            return;
        }
        chatField.setText(merged);
        chatField.setCursorToEnd(false);
    }

    // A delayed send owns the original reply, never the next draft or its caret.
    private void sendUploaded(String text, int index, ChatMessageStore.ChatMessage reply) {
        int editingIndex = replyTargetIndex;
        var editingReply = replyMessage;
        boolean editing = !chatField.getText().isEmpty() || editingReply != null;
        try {
            replyTargetIndex = index;
            replyMessage = reply;
            sendMessageText(text, editing);
        } finally {
            replyTargetIndex = editingIndex;
            replyMessage = editingReply;
        }
    }

    private void sendMessageText(String text) {
        sendMessageText(text, false);
    }

    private void sendMessageText(String text, boolean preserveDraft) {
        if (refreshConversation()) return;
        String raw = text;
        var cfg = ChatBubbleClientSetup.config();
        // Send the text UNCHANGED (raw '&', never '§'): vanilla servers reject '§' in
        // player chat and kick, so converting client-side is a dead end. Server color
        // plugins (Essentials etc.) translate '&' for everyone; on plain servers others
        // see the literal '&'. Local coloring of our own bubble is done at addMessage.

        if (whisperPartner != null && !text.startsWith("/")) {
            text = "/msg " + whisperPartner + " " + text;
        }

        // 2.4.10 群组路由：激活群组页签时发言改走 /e33chat group msg 由内置服务端
        // 路由（成员收到 GroupChatPayload 包含发送者自己，替代本地气泡）；世界/全部
        // 页签走原版聊天；系统页签只读。
        String groupTarget = null;
        if (whisperPartner == null && !text.startsWith("/") && com.niuqu.e33chat.chat.GroupChannelState.supported()) {
            String tab = com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL;
            if (com.niuqu.e33chat.chat.GroupChannelState.TAB_SYSTEM.equals(tab)) {
                client.player.sendMessage(Text.translatable("e33chat.group.system_readonly"), false);
                return;
            }
            if (tab != null
                    && !com.niuqu.e33chat.chat.GroupChannelState.TAB_ALL.equals(tab)
                    && !com.niuqu.e33chat.chat.GroupChannelState.TAB_WORLD.equals(tab)) {
                groupTarget = tab;
                text = "/e33chat group msg " + groupTarget + " " + text;
            }
        }

        String whisperTarget = null;
        String displayText = text;
        if (text.startsWith("/msg ") || text.startsWith("/tell ") || text.startsWith("/w ") || text.startsWith("/whisper ")) {
            String[] parts = text.split(" ", 3);
            if (parts.length >= 3) { whisperTarget = parts[1]; displayText = parts[2]; }
        }

        boolean localBubble = !text.startsWith("/") || whisperTarget != null;

        if (replyTargetIndex >= 0) {
            // 群组发送（localBubble=false）也要把引用同步给服务端——服务端在
            // group msg 处理器里消费 pendingQuotes 并写进 GroupChatPayload
            if (localBubble || groupTarget != null) {
                ChatMessageStore.ChatMessage target = currentReply();
                if (target != null
                        && java.util.Objects.equals(target.whisperPartner(), whisperTarget)
                        && java.util.Objects.equals(target.group(), groupTarget)) {
                    String quoteSender = (target.rawPlayerName() != null && !target.rawPlayerName().isEmpty())
                        ? target.rawPlayerName() : target.senderName().getString();
                    String quoted = ChatMessageStore.singleLine(target.content().getString());
                    if (localBubble) ChatMessageStore.setPendingReply(quoted, quoteSender);
                    // Optional payload: only send when the server registered e33chat:quote_route.
                    // Without this guard, right-click quote on servers without the E33Chat
                    // server mod still works locally but can fail on the network layer.
                    if (ClientPlayNetworking.canSend(QuoteSyncPayload.ID)) {
                        try {
                            ClientPlayNetworking.send(new QuoteSyncPayload(quoteSender, quoted, com.niuqu.e33chat.QuoteRoute.key(whisperTarget, groupTarget, groupTarget == null ? displayText : raw)));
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
            // yarn: sendChatCommand is the full signed path (vanilla ChatScreen
            // uses it); sendCommand silently drops commands with signable
            // arguments (/msg /tell /w) — regression from the 1.20 port
            client.player.networkHandler.sendChatCommand(text.substring(1));
        else
            client.player.networkHandler.sendChatMessage(text);
        if (whisperTarget != null) {
            var sent = privateHistory.computeIfAbsent(whisperTarget, key -> new java.util.ArrayList<>());
            if (sent.isEmpty() || !sent.get(sent.size()-1).equals(displayText)) sent.add(displayText);
            if (sent.size() > 100) sent.remove(0);
        } else {
            client.inGameHud.getChatHud().addToMessageHistory(text);
        }
        // Keep the history cursor at the newest end: this screen stays open after
        // send (vanilla closes), so init()'s one-time historyPos snapshot goes
        // stale and up-arrow would skip the freshly sent entries.
        historyPos = historySize();

        ChatMessageStore.debugLog("[e33chat] Send | cmd='" + text + "' | display='" + displayText + "' | whisperTarget=" + whisperTarget + " | localBubble=" + localBubble);
        if (localBubble) {
            Text contentForSend = cfg != null && cfg.colorCodes() ? parseColorCodes(displayText) : Text.literal(displayText);
            // 2.3.10+: keep image bracket codes raw so the local bubble renders
            // the picture natively (BracketCodec + ImageLoader); the vanilla chat
            // echo is converted by ChatImage's own mixins when installed.
            String playerName = client.player.getName().getString();
            String replySender = ChatMessageStore.getPendingReplySender();

            ChatMessageStore.addMessage(contentForSend,
                client.player.getUuid(),
                ChatMessageStore.ownDisplayName(),
                false,
                playerName,
                whisperTarget != null, whisperTarget, true);
            if (whisperTarget == null) ChatMessageStore.incrementPendingEcho(text);
            else com.niuqu.e33chat.store.EchoTracker.trackWhisper(whisperTarget, displayText);
        }

        if (preserveDraft) return;
        chatField.setText("");
        savedInput = "";
        scrollToBottom = true;
        // Optional vanilla-style behaviour: close the chat screen right after the
        // message goes out (off by default — this screen supports multi-send).
        if (cfg != null && cfg.closeChatOnSend()) close();
    }


    // 父类 setChatFromHistory 访问 package-private chatInputSuggestor（跨包 null），
    // override 用自己的实现（history 字段也私有化到本类）
    @Override
    public void setChatFromHistory(int offset) {
        int size = historySize();
        int newPos = MathHelper.clamp(historyPos + offset, 0, size);
        if (newPos != historyPos) {
            if (newPos == size) {
                historyPos = size;
                chatField.setText(historyBuffer);
            } else {
                if (historyPos == size) historyBuffer = chatField.getText();
                chatField.setText(historyEntry(newPos));
                // Vanilla parity: filling from history must not auto-open the
                // command suggestion window (it would swallow the next Up/Down
                // presses and block further history navigation). Suggestions
                // return as soon as the user edits the text, or via Tab.
                if (commandSuggestions != null) commandSuggestions.setWindowActive(false);
                showMentions = false;
                historyPos = newPos;
            }
        }
    }

    // 父类 resize 访问 package-private chatInputSuggestor（跨包 null）→ 自实现
    @Override
    public void resize(int width, int height) {
        // Screen clears focus before rebuilding, and ChatScreen focuses the main
        // editor afterwards. Restore the active auxiliary editor after both steps.
        var focus = getFocused();
        var previous = new TextFieldWidget[]{chatField, sidebarSearchBox, quickChatInput, searchInput, groupCreateInput};
        this.init(width, height);
        var rebuilt = new TextFieldWidget[]{chatField, sidebarSearchBox, quickChatInput, searchInput, groupCreateInput};
        for (int i = 1; i < rebuilt.length; i++) {
            if (focus != null && focus == previous[i] && rebuilt[i].visible) {
                setFocused(rebuilt[i]);
                chatField.setFocused(false);
                break;
            }
        }
    }

    @Override
    public void removed() {
        preview.close();
        resizePointer(false);
        if (ChatBubbleClientSetup.config().preserveInput()) { savedConversation = currentDraft; savedInput = chatField.getText(); }
        ChatMessageStore.setScreenOpen(false);
        client.inGameHud.getChatHud().reset();
    }

    public void close() {
        if (ChatBubbleClientSetup.config().preserveInput()) { savedConversation = currentDraft; savedInput = chatField.getText(); }
        if (!ChatBubbleClientSetup.config().animationEnabled()) {
            client.setScreen(null); return;
        }
        if (closing) return;
        closePanelFrom = getAnimProgress();
        closing = true;
        animStart = Util.getMeasuringTimeMs();
    }

    public boolean shouldPause() { return false; }

    private record ClickableSpan(int x, int y, int w, int h, Style style, BracketCodec.ImageRef image) {
        ClickableSpan(int x, int y, int w, int h, Style style) {
            this(x, y, w, h, style, null);
        }

        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }
}
