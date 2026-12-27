package com.niuqu.e33chat.config;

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
        int y = height/2 + UiTokens.LG;
        yes = addRenderableWidget(new GlassButton(Component.translatable("gui.yes"), b -> answer.accept(true), width/2-98-UiTokens.XS, y, 98, 20));
        no = addRenderableWidget(new GlassButton(Component.translatable("gui.no"), b -> answer.accept(false), width/2+UiTokens.XS, y, 98, 20));
    }

    @Override public void onClose() { answer.accept(false); }
    @Override public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(viewport.logical(x), viewport.logical(y), button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        return super.mouseReleased(viewport.logical(x), viewport.logical(y), button);
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        var previous = viewport.enter();
        g.pose().pushPose();
        try {
            g.pose().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY), partialTick);
        } finally {
            g.pose().popPose();
            UiViewport.restore(previous);
        }
    }
    private void renderInterface(GuiGraphics g, int mx, int my, float delta) {
        var c = ChatBubbleConfig.THEME.get().colors();
        int x = width/2, y = height/2;
        RoundRectRenderer.rect(g, 0, 0, width, height, 0x66000000);
        RoundRectRenderer.floatingPanel(g, x-146, y-40, 292, 80, c.popupBg(), 1f);
        UiLabel.centered(g, title.getString(), x, y-25, 272, c.textPrimary());
        UiLabel.centered(g, message.getString(), x, y-UiTokens.LG, 272, c.textPrimary());
        yes.render(g, mx, my, delta);
        no.render(g, mx, my, delta);
    }
}
