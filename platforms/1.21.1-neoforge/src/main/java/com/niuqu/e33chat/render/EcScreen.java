package com.niuqu.e33chat.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Child screens own one viewport. Widgets always receive logical coordinates. */
public abstract class EcScreen extends Screen {
    protected final UiFeedback feedback = new UiFeedback();
    private UiViewport viewport;
    protected final UiFeedback.ScreenSlide slide = new UiFeedback.ScreenSlide();
    protected boolean slidesIn() { return false; }
    protected void backdrop(GuiGraphics g) {}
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
        var glassBefore = com.niuqu.e33chat.config.ChatBubbleConfig.layers().enter();
        var previous = viewport.enter();
        float opacityBefore = UiFeedback.opacity();
        if (slidesIn()) slide.frame(net.minecraft.Util.getMillis(), UiFeedback.POPUP_TRAVEL, com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.scale(viewport.poseScale(), viewport.poseScale(), 1f);
            if (usesBackdrop() && com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_ENABLED.get()) {
                g.flush();
                com.niuqu.e33chat.render.BlurRenderer.blurPanel(width, height, slidesIn() ? slide.backdrop(com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_STRENGTH.get()) : com.niuqu.e33chat.config.ChatBubbleConfig.BLUR_STRENGTH.get());
            }
            backdrop(g);
            if (slidesIn()) {
                UiFeedback.opacity(opacityBefore * slide.alpha());
                pose.translate(0, slide.offset(), 0);
            }
            renderContent(g, viewport.pointer(x), viewport.pointer(y) - slide.offset(), tick);
        } finally {
            UiFeedback.opacity(opacityBefore);
            pose.popPose();
            UiViewport.restore(previous);
            GlassMode.restore(glassBefore);
        }
    }
    protected boolean usesBackdrop() { return true; }

    protected abstract void renderContent(GuiGraphics g, int mouseX, int mouseY, float tick);
    protected final void renderWidgets(GuiGraphics g, int x, int y, float tick) {
        super.render(g, x, y, tick);
    }

    protected final void action(GuiGraphics g, ChatBubbleTheme.Colors c, String key, String label,
                                int x, int y, int w, int h, boolean hot, boolean primary) {
        action(g, c, key, label, x, y, w, h, hot, primary, null);
    }

    protected final void action(GuiGraphics g, ChatBubbleTheme.Colors c, String key, String label,
                                int x, int y, int w, int h, boolean hot, boolean primary, Integer brand) {
        float state = feedback.level(key, UiFeedback.Family.ACTION, hot, false);
        state = feedback.heldLevel(key, state, hot && key.equals(armedAction));
        y += UiFeedback.pressOffset(state);
        RoundRectRenderer.control(g, x, y, x+w, y+h, UiFeedback.Family.ACTION.radius, brand == null ? c.action(state, primary) : ChatBubbleTheme.Colors.brandedAction(brand, state), state);
        UiLabel.centered(g, label, x+w/2, y+h/2, w-UiTokens.MD, brand == null ? c.textPrimary() : 0xffffffff);
    }

    @Override public final boolean mouseClicked(double x, double y, int b) {
        return logicalClicked(viewport.logical(x), viewport.logical(y) - slide.offset(), b);
    }
    protected boolean logicalClicked(double x, double y, int b) {
        return super.mouseClicked(x, y, b);
    }

    @Override public final boolean mouseReleased(double x, double y, int b) {
        return logicalReleased(viewport.logical(x), viewport.logical(y) - slide.offset(), b);
    }
    protected boolean logicalReleased(double x, double y, int b) {
        return super.mouseReleased(x, y, b);
    }

    @Override public final boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        return logicalDragged(viewport.logical(x), viewport.logical(y) - slide.offset(), b, viewport.logical(dx), viewport.logical(dy));
    }
    protected boolean logicalDragged(double x, double y, int b, double dx, double dy) {
        return super.mouseDragged(x, y, b, dx, dy);
    }

    @Override public final boolean mouseScrolled(double x, double y, double sx, double sy) {
        return logicalScrolled(viewport.logical(x), viewport.logical(y) - slide.offset(), sx, sy);
    }
    protected boolean logicalScrolled(double x, double y, double sx, double sy) {
        return super.mouseScrolled(x, y, sx, sy);
    }
}
