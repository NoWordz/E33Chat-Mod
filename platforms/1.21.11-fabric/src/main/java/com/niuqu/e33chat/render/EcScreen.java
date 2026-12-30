package com.niuqu.e33chat.render;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Child screens own one viewport. Widgets always receive logical coordinates. */
public abstract class EcScreen extends Screen {
    protected final UiFeedback feedback = new UiFeedback();
    private UiViewport viewport;
    protected final UiFeedback.ScreenSlide slide = new UiFeedback.ScreenSlide();
    protected boolean slidesIn() { return false; }
    protected void backdrop(DrawContext g) {}
    protected String armedAction;

    public static net.minecraft.client.gui.Click click(double x, double y, int button) {
        return new net.minecraft.client.gui.Click(x, y, new net.minecraft.client.input.MouseInput(button, 0));
    }

    protected EcScreen(Text title) { super(title); }

    @Override protected final void init() {
        armedAction = null;
        viewport = ChatBubbleHudOverlay.hudViewport();
        width = viewport.width();
        height = viewport.height();
        layoutScreen();
    }
    protected abstract void layoutScreen();

    @Override public final void render(DrawContext g, int x, int y, float tick) {
        var glassBefore = com.niuqu.e33chat.ChatBubbleClientSetup.config().layers().enter();
        var previous = viewport.enter();
        float opacityBefore = UiFeedback.opacity();
        if (slidesIn()) slide.frame(net.minecraft.util.Util.getMeasuringTimeMs(), UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        var pose = g.getMatrices();
        pose.pushMatrix();
        try {
            pose.scale(viewport.poseScale(), viewport.poseScale());
            if (usesBackdrop() && com.niuqu.e33chat.ChatBubbleClientSetup.config().blurEnabled()) {
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(g, width, height, slidesIn() ? slide.backdrop(com.niuqu.e33chat.ChatBubbleClientSetup.config().blurStrength()) : com.niuqu.e33chat.ChatBubbleClientSetup.config().blurStrength());
            }
            backdrop(g);
            if (slidesIn()) {
                UiFeedback.opacity(opacityBefore * slide.alpha());
                pose.translate(0, slide.offset());
            }
            renderContent(g, viewport.pointer(x), viewport.pointer(y) - slide.offset(), tick);
        } finally {
            UiFeedback.opacity(opacityBefore);
            pose.popMatrix();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }
    protected boolean usesBackdrop() { return true; }

    protected abstract void renderContent(DrawContext g, int mouseX, int mouseY, float tick);
    protected final void renderWidgets(DrawContext g, int x, int y, float tick) {
        super.render(g, x, y, tick);
    }

    protected final void action(DrawContext g, ChatBubbleTheme.Colors c, String key, String label,
                                int x, int y, int w, int h, boolean hot, boolean primary) {
        action(g, c, key, label, x, y, w, h, hot, primary, null);
    }

    protected final void action(DrawContext g, ChatBubbleTheme.Colors c, String key, String label,
                                int x, int y, int w, int h, boolean hot, boolean primary, Integer brand) {
        float state = feedback.level(key, UiFeedback.Family.ACTION, hot, false);
        state = feedback.heldLevel(key, state, hot && key.equals(armedAction));
        y += UiFeedback.pressOffset(state);
        RoundRectRenderer.control(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius, brand == null ? c.action(state, primary) : ChatBubbleTheme.Colors.brandedAction(brand, state), state);
        UiLabel.centered(g, label, x+w/2, y+h/2, w-UiTokens.MD, brand == null ? c.textPrimary() : 0xffffffff);
    }

    @Override public final boolean mouseClicked(net.minecraft.client.gui.Click click, boolean doubled) {
        double x = click.x(), y = click.y();
        int b = click.button();
        return logicalClicked(viewport.logical(x), viewport.logical(y) - slide.offset(), b);
    }
    protected boolean logicalClicked(double x, double y, int b) {
        return super.mouseClicked(com.niuqu.e33chat.render.EcScreen.click(x, y, b), false);
    }

    @Override public final boolean mouseReleased(net.minecraft.client.gui.Click click) {
        double x = click.x(), y = click.y();
        int b = click.button();
        return logicalReleased(viewport.logical(x), viewport.logical(y) - slide.offset(), b);
    }
    protected boolean logicalReleased(double x, double y, int b) {
        return super.mouseReleased(com.niuqu.e33chat.render.EcScreen.click(x, y, b));
    }

    @Override public final boolean mouseDragged(net.minecraft.client.gui.Click click, double dx, double dy) {
        double x = click.x(), y = click.y();
        int b = click.button();
        return logicalDragged(viewport.logical(x), viewport.logical(y) - slide.offset(), b, viewport.logical(dx), viewport.logical(dy));
    }
    protected boolean logicalDragged(double x, double y, int b, double dx, double dy) {
        return super.mouseDragged(com.niuqu.e33chat.render.EcScreen.click(x, y, b), dx, dy);
    }

    @Override public final boolean mouseScrolled(double x, double y, double sx, double sy) {
        return logicalScrolled(viewport.logical(x), viewport.logical(y) - slide.offset(), sx, sy);
    }
    protected boolean logicalScrolled(double x, double y, double sx, double sy) {
        return super.mouseScrolled(x, y, sx, sy);
    }
}
