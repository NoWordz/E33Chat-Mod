package com.niuqu.e33chat.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Child screens own one viewport. Widgets always receive logical coordinates. */
public abstract class EcScreen extends Screen {
    protected final UiFeedback feedback = new UiFeedback();
    private UiViewport viewport;
    protected String armedAction;

    protected EcScreen(Component title) { super(title); }

    @Override protected final void init() {
        armedAction = null;
        viewport = ChatBubbleHudOverlay.hudViewport();
        width = viewport.width();
        height = viewport.height();
        layoutScreen();
    }
    protected abstract void layoutScreen();

    @Override public final void render(GuiGraphics g, int x, int y, float tick) {
        var glassBefore = com.niuqu.e33chat.config.ChatBubbleConfig.GLASS_MODE.get().enter();
        var previous = viewport.enter();
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            if (GlassMode.current() != GlassMode.DEFAULT && com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_ENABLED.get()) {
                g.flush();
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(width, height);
            }
            renderContent(g, viewport.pointer(x), viewport.pointer(y), tick);
        } finally {
            pose.popPose();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }
    protected abstract void renderContent(GuiGraphics g, int mouseX, int mouseY, float tick);
    protected final void renderWidgets(GuiGraphics g, int x, int y, float tick) {
        super.render(g, x, y, tick);
    }

    protected final void action(GuiGraphics g, ChatBubbleTheme.Colors c, String key, String label,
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
