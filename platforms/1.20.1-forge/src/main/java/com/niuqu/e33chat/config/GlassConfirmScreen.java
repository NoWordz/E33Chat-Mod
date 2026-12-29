package com.niuqu.e33chat.config;

import com.niuqu.e33chat.render.GlassMode;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import com.niuqu.e33chat.render.*;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;

final class GlassConfirmScreen extends Screen {
    private final BooleanConsumer answer;
    private final Component message;
    private UiViewport viewport;
    private GlassButton yes, no;

    GlassConfirmScreen(BooleanConsumer answer, Component title, Component message) {
        super(title);
        this.answer = answer;
        this.message = message;
    }

    @Override protected void init() {
        var screenWindow = minecraft.getWindow();
        viewport = UiViewport.fit(screenWindow.getWidth(), screenWindow.getHeight(),
                screenWindow.getGuiScale(), ChatBubbleConfig.UI_SCALE.get());
        width = viewport.width();
        height = viewport.height();
        int buttonWidth = panelHalf() - UiTokens.XL - UiTokens.SM;
        int y = height/2 + UiTokens.LG;
        yes = addRenderableWidget(new GlassButton(Component.translatable("e33chat.config.discard.title"), b -> finish(true), width/2-buttonWidth-UiTokens.SM, y, buttonWidth, 20));
        no = addRenderableWidget(new GlassButton(Component.translatable("gui.cancel"), b -> finish(false), width/2+UiTokens.SM, y, buttonWidth, 20));
    }

    @Override public void onClose() { finish(false); }
    private final UiFeedback.ScreenSlide slide = new UiFeedback.ScreenSlide();
    private boolean result;

    private void finish(boolean accepted) {
        if (slide.closing()) return;
        result = accepted;
        if (com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get()) slide.close(net.minecraft.Util.getMillis());
        else answer.accept(result);
    }

    @Override public void tick() {
        super.tick();
        if (slide.finished(net.minecraft.Util.getMillis())) answer.accept(result);
    }

    private GlassButton armed;
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (slide.closing() || button != 0) return false;
        double mx = viewport.logical(x), my = viewport.logical(y) - slide.offset();
        armed = yes.isMouseOver(mx, my) ? yes : no.isMouseOver(mx, my) ? no : null;
        if (armed == null) return false;
        armed.held = true;
        return true;
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button != 0 || armed == null) return false;
        var target = armed;
        target.held = false;
        armed = null;
        return target.mouseClicked(viewport.logical(x), viewport.logical(y) - slide.offset(), button);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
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
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY) - slide.offset(), partialTick);
        } finally {
            UiFeedback.opacity(opacityBefore);
            g.pose().popPose();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }
    private int panelHalf() { return Math.min(122, width/2 - UiTokens.SM); }

    private void renderInterface(GuiGraphics g, int mx, int my, float delta) {
        var c = ChatBubbleConfig.THEME.get().colors();
        int x = width/2, y = height/2;
        RoundRectRenderer.rect(g, 0, 0, width, height, c.scrim());
        g.pose().translate(0, slide.offset(), 0);
        RoundRectRenderer.floatingPanel(g, x-panelHalf(), y-40, 2*panelHalf(), 80, c.popupBg(), 1f);
        UiLabel.centered(g, title.getString(), DesktopLabels.Style.HEADING, x, y-25, 2*(panelHalf()-UiTokens.XL), c.textPrimary());
        UiLabel.centered(g, message.getString(), x, y-UiTokens.LG, 2*(panelHalf()-UiTokens.XL), c.textSecondary());
        yes.destructive(c);
        yes.render(g, mx, my, delta);
        no.render(g, mx, my, delta);
    }
}
