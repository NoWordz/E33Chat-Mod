package com.niuqu.e33chat.config;

import com.niuqu.e33chat.render.GlassMode;

import com.niuqu.e33chat.ChatBubbleClientSetup;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import com.niuqu.e33chat.render.*;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;

final class GlassConfirmScreen extends Screen {
    private final BooleanConsumer answer;
    private final Text message;
    private UiViewport viewport;
    private GlassButton yes, no;

    GlassConfirmScreen(BooleanConsumer answer, Text title, Text message) {
        super(title);
        this.answer = answer;
        this.message = message;
    }

    @Override protected void init() {
        var screenWindow = client.getWindow();
        viewport = UiViewport.fit(screenWindow.getFramebufferWidth(), screenWindow.getFramebufferHeight(),
                screenWindow.getScaleFactor(), ChatBubbleClientSetup.config().uiScale());
        width = viewport.width();
        height = viewport.height();
        int buttonWidth = panelHalf() - UiTokens.XL - UiTokens.SM;
        int y = height/2 + UiTokens.LG;
        yes = addDrawableChild(new GlassButton(Text.translatable("e33chat.config.discard.title"), b -> finish(true), width/2-buttonWidth-UiTokens.SM, y, buttonWidth, 20));
        no = addDrawableChild(new GlassButton(Text.translatable("gui.cancel"), b -> finish(false), width/2+UiTokens.SM, y, buttonWidth, 20));
    }

    @Override public void close() { finish(false); }
    private final UiFeedback.ScreenSlide slide = new UiFeedback.ScreenSlide();
    private boolean result;

    private void finish(boolean accepted) {
        if (slide.closing()) return;
        result = accepted;
        if (com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled()) slide.close(net.minecraft.util.Util.getMeasuringTimeMs());
        else answer.accept(result);
    }

    @Override public void tick() {
        super.tick();
        if (slide.finished(net.minecraft.util.Util.getMeasuringTimeMs())) answer.accept(result);
    }

    private GlassButton armed;
    @Override public boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double x = click.x(), y = click.y();
        int button = click.button();
        if (slide.closing() || button != 0) return false;
        double mx = viewport.logical(x), my = viewport.logical(y) - slide.offset();
        armed = yes.isMouseOver(mx, my) ? yes : no.isMouseOver(mx, my) ? no : null;
        if (armed == null) return false;
        armed.held = true;
        return true;
    }
    @Override public boolean mouseReleased(net.minecraft.client.gui.Click click) {
        double x = click.x(), y = click.y();
        int button = click.button();
        if (button != 0 || armed == null) return false;
        var target = armed;
        target.held = false;
        armed = null;
        return target.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(viewport.logical(x), viewport.logical(y) - slide.offset(), button), false);
    }
    @Override public void render(DrawContext g, int mouseX, int mouseY, float partialTick) {
        var glassBefore = com.niuqu.e33chat.ChatBubbleClientSetup.config().layers().enter();
        var previous = viewport.enter();
        float opacityBefore = UiFeedback.opacity();
        slide.frame(net.minecraft.util.Util.getMeasuringTimeMs(), UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        g.getMatrices().pushMatrix();
        try {
            g.getMatrices().scale(viewport.poseScale(), viewport.poseScale());
            if (com.niuqu.e33chat.ChatBubbleClientSetup.config().blurEnabled()) {
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(g, width, height, slide.backdrop(com.niuqu.e33chat.ChatBubbleClientSetup.config().blurStrength()));
            }
            UiFeedback.opacity(opacityBefore * slide.alpha());
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY) - slide.offset(), partialTick);
        } finally {
            UiFeedback.opacity(opacityBefore);
            g.getMatrices().popMatrix();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }
    private int panelHalf() { return Math.min(122, width/2 - UiTokens.SM); }

    private void renderInterface(DrawContext g, int mx, int my, float delta) {
        var c = ChatBubbleTheme.preset(ChatBubbleClientSetup.config().theme()).colors();
        int x = width/2, y = height/2;
        RoundRectRenderer.rect(g, 0, 0, width, height, c.scrim());
        g.getMatrices().translate(0, slide.offset());
        RoundRectRenderer.floatingPanel(g, x-panelHalf(), y-40, 2*panelHalf(), 80, c.popupBg(), 1f);
        UiLabel.centered(g, title.getString(), DesktopLabels.Style.HEADING, x, y-25, 2*(panelHalf()-UiTokens.XL), c.textPrimary());
        UiLabel.centered(g, message.getString(), x, y-UiTokens.LG, 2*(panelHalf()-UiTokens.XL), c.textSecondary());
        yes.destructive(c);
        yes.render(g, mx, my, delta);
        no.render(g, mx, my, delta);
    }
}
