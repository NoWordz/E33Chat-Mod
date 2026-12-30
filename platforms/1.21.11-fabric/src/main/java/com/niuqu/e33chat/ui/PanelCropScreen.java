package com.niuqu.e33chat.ui;

import com.niuqu.e33chat.render.*;

import com.niuqu.e33chat.render.ChatBubbleTheme;
import com.niuqu.e33chat.render.PanelBackground;
import com.niuqu.e33chat.render.WallpaperFrame;
import com.niuqu.e33chat.render.RoundRectRenderer;
import com.niuqu.e33chat.texture.ColoredTextureRenderer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Resizable wallpaper frame in source image coordinates. */
public class PanelCropScreen extends EcScreen {

    @Override protected boolean usesBackdrop() { return false; }

    private static final int PAD = UiTokens.FRAME;
    private static final int BTN_H = 20;
    private int buttonWidth;

    private final Screen parent;

    private PanelBackground.Crop crop;
    private WallpaperFrame start;
    private int edgeX, edgeY;
    private double downX, downY;

    private void apply(WallpaperFrame frame) {
        crop = new PanelBackground.Crop(frame.x()+frame.w()/2, frame.y()+frame.h()/2, 1,
                Math.min(1, frame.w()), Math.min(1, frame.h()));
    }

    // Layout
    private int imgX, imgY, dispW, dispH;
    private int btnCancelX, btnConfirmX, btnY;
    private boolean dragging;

    private final String image;
    private final int opacity, brightness;
    private final ChatBubbleTheme.Colors colors;
    private final int physicalWidth;
    private final boolean fullscreen;
    private final java.util.function.Consumer<String> applyCrop;

    public PanelCropScreen(Screen parent, String image, String crop, int physicalWidth,
                           boolean fullscreen, int opacity, int brightness, ChatBubbleTheme.Colors colors,
                           java.util.function.Consumer<String> applyCrop) {
        super(Text.translatable("e33chat.crop.title"));
        this.parent = parent;
        this.image = image;
        this.opacity = opacity;
        this.brightness = brightness;
        this.colors = colors;
        this.physicalWidth = physicalWidth;
        this.fullscreen = fullscreen;
        this.applyCrop = applyCrop;
        this.crop = PanelBackground.parseCrop(crop);
    }

    @Override
    protected void layoutScreen() {
        // The decode+upload is asynchronous and only the chat panel used to kick
        // it off, so opening this screen straight from the settings screen left
        // it showing nothing at all. Start it here, and if it is still in flight
        // the render pass keeps re-running init (cheap) until the size is known.
        PanelBackground.ensureLoaded(image);
        lastKnownSize = PanelBackground.imageWidth() * 10000 + PanelBackground.imageHeight();
        layout();
    }

    private int lastKnownSize = -1;

    @Override
    public void tick() {
        // Wait for the picture: without this the screen stays blank forever when
        // it was opened before the first frame ever drew the chat panel.
        if (PanelBackground.available()) {
            int now = PanelBackground.imageWidth() * 10000 + PanelBackground.imageHeight();
            if (now != lastKnownSize) {
                lastKnownSize = now;
                // yarn Screen has no rebuildWidgets(); re-running init() is the
                // equivalent, and this screen builds no widgets of its own.
                clearChildren();
                init();
            }
        }
        super.tick();
    }

    private void layout() {
        int texW = PanelBackground.imageWidth();
        int texH = PanelBackground.imageHeight();
        int availH = height - PAD * 2 - BTN_H - UiTokens.MARGIN;
        int availW = width - PAD * 2;
        if (texW <= 0 || texH <= 0) {
            dispW = dispH = 0;
            imgX = imgY = 0;
        } else {
            float scale = Math.min((float) availW / texW, (float) availH / texH);
            dispW = Math.max(1, Math.round(texW * scale));
            dispH = Math.max(1, Math.round(texH * scale));
            imgX = (width - dispW) / 2;
            imgY = PAD + (availH - dispH) / 2;
        }
        btnY = height - PAD - BTN_H;
        buttonWidth = Math.min(90, Math.max(1, (width - 2 * PAD - UiTokens.LG) / 2));
        btnConfirmX = width/2 + UiTokens.LG/2;
        btnCancelX = btnConfirmX - buttonWidth - UiTokens.LG;
    }

    /**
     * The selection box in screen coordinates: source rect in picture space,
     * scaled by the picture's own on-screen scale.
     */
    private WallpaperFrame frame() {
        int texW = PanelBackground.imageWidth();
        int texH = PanelBackground.imageHeight();
        if (texW <= 0 || texH <= 0 || dispW <= 0) return null;
        float aspect = com.niuqu.e33chat.ChatBubbleScreen.cropAspect(width, height, ChatBubbleHudOverlay.hudViewport().pixels(),
                physicalWidth, fullscreen);
        // Integer stand-ins for the panel's shape keep sourceRect's maths intact.
        int targetW = Math.max(1, Math.round(aspect * 10000f));
        int targetH = 10000;
        int[] src = PanelBackground.sourceRect(texW, texH, targetW, targetH,
            crop);
        return new WallpaperFrame((float)src[0]/texW, (float)src[1]/texH, (float)src[2]/texW, (float)src[3]/texH);
    }

    private int[] selectionScreenRect() {
        WallpaperFrame box = frame();
        if (box == null) return null;
        int sx = imgX + Math.min(dispW-1, Math.round(box.x()*dispW));
        int sy = imgY + Math.min(dispH-1, Math.round(box.y()*dispH));
        int sw = Math.max(1, imgX + Math.round((box.x()+box.w())*dispW) - sx);
        int sh = Math.max(1, imgY + Math.round((box.y()+box.h())*dispH) - sy);
        return new int[]{sx, sy, sw, sh};
    }

    @Override
    public void renderContent(DrawContext g, int mouseX, int mouseY, float partialTick) {
        RoundRectRenderer.rect(g, 0, 0, width, height, colors.configBg() | 0xff000000);
        ChatBubbleTheme.Colors c = colors;
        RoundRectRenderer.floatingPanel(g, PAD/2, PAD/2, width-PAD, height-PAD, c.popupBg(), 1f);

        Identifier tex = PanelBackground.textureId();
        if (tex != null && dispW > 0) {
            // The whole picture, unscaled by any crop: the point of the editor is
            // to see what is being left out.
            RoundRectRenderer.rect(g, imgX, imgY, imgX + dispW, imgY + dispH, c.panelBg());
            ColoredTextureRenderer.drawRegion(g, tex, imgX, imgY, dispW, dispH,
                0f, 0f, PanelBackground.imageWidth(), PanelBackground.imageHeight(),
                PanelBackground.imageWidth(), PanelBackground.imageHeight(),
                net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(), 340) || net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(), 344) ? 1f : opacity / 100f, 0, net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(), 340) || net.minecraft.client.util.InputUtil.isKeyPressed(client.getWindow(), 344) ? 1f : brightness / 100f);
        } else {
            // Never leave the user staring at an empty screen: say why it is empty.
            String reason = PanelBackground.failed() ? "e33chat.crop.failed"
                : PanelBackground.loading() ? "e33chat.crop.loading" : "e33chat.crop.no_image";
            String msg = net.minecraft.text.Text.translatable(reason).getString();
            UiLabel.centered(g, msg, width/2, height/2, width-2*PAD, PanelBackground.failed() ? c.dangerText(c.popupBg()) : c.textSecondary());
        }

        int[] sel = selectionScreenRect();
        if (sel != null) {
            // Dim everything the panel will NOT show.
            int dim = 0x99000000;
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, imgX, imgY, imgX + dispW, sel[1], dim);
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, imgX, sel[1] + sel[3], imgX + dispW, imgY + dispH, dim);
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, imgX, sel[1], sel[0], sel[1] + sel[3], dim);
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, sel[0] + sel[2], sel[1], imgX + dispW, sel[1] + sel[3], dim);
            // Selection border: 1px, white, plus corner ticks so the shape reads.
            int border = 0xFFFFFFFF;
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, sel[0], sel[1], sel[0] + sel[2], sel[1] + 1, border);
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, sel[0], sel[1] + sel[3] - 1, sel[0] + sel[2], sel[1] + sel[3], border);
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, sel[0], sel[1], sel[0] + 1, sel[1] + sel[3], border);
            com.niuqu.e33chat.render.RoundRectRenderer.rect(g, sel[0] + sel[2] - 1, sel[1], sel[0] + sel[2], sel[1] + sel[3], border);
            for (int x : new int[]{sel[0], sel[0]+sel[2]}) {
                for (int y : new int[]{sel[1], sel[1]+sel[3]})
                    RoundRectRenderer.rect(g, x-2, y-2, x+2, y+2, border);
            }
        }

        // Hint + buttons
        String hint = Text.translatable("e33chat.crop.hint").getString();
        UiLabel.centered(g, hint, DesktopLabels.Style.META, width/2, btnY-UiTokens.XL, width-2*PAD, c.textSecondary());

        boolean hoverCancel = over(mouseX, mouseY, btnCancelX, btnY, buttonWidth, BTN_H);
        boolean hoverConfirm = PanelBackground.available() && over(mouseX, mouseY, btnConfirmX, btnY, buttonWidth, BTN_H);
        String cancelLabel = Text.translatable("gui.cancel").getString();
        String confirmLabel = Text.translatable("gui.done").getString();
        action(g, c, "cancel", cancelLabel, btnCancelX, btnY, buttonWidth, BTN_H, hoverCancel, false);
        action(g, c, "confirm", confirmLabel, btnConfirmX, btnY, buttonWidth, BTN_H, hoverConfirm, PanelBackground.available());
    }

    @Override
    public boolean logicalClicked(double mouseX, double mouseY, int button) {
        if (button == 1 && over(mouseX, mouseY, imgX, imgY, dispW, dispH)) {
            dragging = false;
            crop = PanelBackground.Crop.DEFAULT;
            return true;
        }
        if (button != 0) return super.logicalClicked(mouseX, mouseY, button);
        if (over(mouseX, mouseY, btnCancelX, btnY, buttonWidth, BTN_H)) armedAction = "cancel";
        else if (PanelBackground.available() && over(mouseX, mouseY, btnConfirmX, btnY, buttonWidth, BTN_H)) armedAction = "confirm";
        if (armedAction != null) return true;
        int[] sel = selectionScreenRect();
        if (sel != null && over(mouseX, mouseY, sel[0]-4, sel[1]-4, sel[2]+8, sel[3]+8)) {
            start = frame();
            downX = mouseX;
            downY = mouseY;
            edgeX = WallpaperFrame.edge(mouseX-sel[0], sel[2]);
            edgeY = WallpaperFrame.edge(mouseY-sel[1], sel[3]);
            dragging = true;
            return true;
        }
        return super.logicalClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean logicalDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging && button == 0 && dispW > 0 && dispH > 0) {
            apply(start.drag(edgeX, edgeY, (float)(mouseX-downX)/dispW, (float)(mouseY-downY)/dispH,
                    PanelBackground.imageWidth(), PanelBackground.imageHeight()));
            return true;
        }
        return super.logicalDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean logicalReleased(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        dragging = false;
        String target = armedAction;
        armedAction = null;
        if ("cancel".equals(target) && over(mouseX, mouseY, btnCancelX, btnY, buttonWidth, BTN_H)) {
            close();
            return true;
        }
        if ("confirm".equals(target) && PanelBackground.available() && over(mouseX, mouseY, btnConfirmX, btnY, buttonWidth, BTN_H)) {
            applyCrop.accept(
                PanelBackground.formatCrop(crop));
            MinecraftClient.getInstance().setScreen(parent);
            return true;
        }
        return super.logicalReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean logicalScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0 && dispW > 0 && over(mouseX, mouseY, imgX, imgY, dispW, dispH)) {
            WallpaperFrame box = frame();
            if (box != null) apply(box.scale(scrollY, PanelBackground.imageWidth(), PanelBackground.imageHeight()));
            return true;
        }
        return super.logicalScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static boolean over(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void close() {
        MinecraftClient.getInstance().setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
