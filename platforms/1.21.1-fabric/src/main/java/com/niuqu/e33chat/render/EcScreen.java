package com.niuqu.e33chat.render;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Child screens own one viewport. Widgets always receive logical coordinates. */
public abstract class EcScreen extends Screen {
    protected final UiFeedback feedback = new UiFeedback();
    private UiViewport viewport;
    protected String armedAction;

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
        var glassBefore = com.niuqu.e33chat.ChatBubbleClientSetup.config().glassMode().enter();
        var previous = viewport.enter();
        feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        var pose = g.getMatrices();
        pose.push();
        try {
            pose.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            if (GlassMode.current() != GlassMode.DEFAULT && com.niuqu.e33chat.ChatBubbleClientSetup.config().blurEnabled()) {
                g.draw();
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(width, height);
            }
            renderContent(g, viewport.pointer(x), viewport.pointer(y), tick);
        } finally {
            pose.pop();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }
    protected abstract void renderContent(DrawContext g, int mouseX, int mouseY, float tick);
    protected final void renderWidgets(DrawContext g, int x, int y, float tick) {
        super.render(g, x, y, tick);
    }

    protected final void action(DrawContext g, ChatBubbleTheme.Colors c, String key, String label,
                                int x, int y, int w, int h, boolean hot, boolean primary) {
        float state = feedback.level(key, UiFeedback.Family.ACTION, hot, false);
        if (hot && key.equals(armedAction)) state = 1.5f;
        RoundRectRenderer.control(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius, c.action(state, primary));
        UiLabel.centered(g, label, x+w/2, y+h/2, w-UiTokens.MD, c.textPrimary());
    }

    @Override public final boolean mouseClicked(double x, double y, int b) {
        return logicalClicked(viewport.logical(x), viewport.logical(y), b);
    }
    protected boolean logicalClicked(double x, double y, int b) {
        return super.mouseClicked(x, y, b);
    }

    @Override public final boolean mouseReleased(double x, double y, int b) {
        return logicalReleased(viewport.logical(x), viewport.logical(y), b);
    }
    protected boolean logicalReleased(double x, double y, int b) {
        return super.mouseReleased(x, y, b);
    }

    @Override public final boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        return logicalDragged(viewport.logical(x), viewport.logical(y), b, viewport.logical(dx), viewport.logical(dy));
    }
    protected boolean logicalDragged(double x, double y, int b, double dx, double dy) {
        return super.mouseDragged(x, y, b, dx, dy);
    }

    @Override public final boolean mouseScrolled(double x, double y, double sx, double sy) {
        return logicalScrolled(viewport.logical(x), viewport.logical(y), sx, sy);
    }
    protected boolean logicalScrolled(double x, double y, double sx, double sy) {
        return super.mouseScrolled(x, y, sx, sy);
    }
}
