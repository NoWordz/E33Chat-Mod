package com.niuqu.e33chat.config;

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
        int y = height/2 + UiTokens.LG;
        yes = addDrawableChild(new GlassButton(Text.translatable("gui.yes"), b -> answer.accept(true), width/2-98-UiTokens.XS, y, 98, 20));
        no = addDrawableChild(new GlassButton(Text.translatable("gui.no"), b -> answer.accept(false), width/2+UiTokens.XS, y, 98, 20));
    }

    @Override public void close() { answer.accept(false); }
    @Override public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(viewport.logical(x), viewport.logical(y), button);
    }
    @Override public boolean mouseReleased(double x, double y, int button) {
        return super.mouseReleased(viewport.logical(x), viewport.logical(y), button);
    }
    @Override public void render(DrawContext g, int mouseX, int mouseY, float partialTick) {
        var previous = viewport.enter();
        g.getMatrices().push();
        try {
            g.getMatrices().scale(viewport.poseScale(), viewport.poseScale(), 1f);
            renderInterface(g, viewport.pointer(mouseX), viewport.pointer(mouseY), partialTick);
        } finally {
            g.getMatrices().pop();
            UiViewport.restore(previous);
        }
    }
    private void renderInterface(DrawContext g, int mx, int my, float delta) {
        var c = ChatBubbleTheme.preset(ChatBubbleClientSetup.config().theme()).colors();
        int x = width/2, y = height/2;
        RoundRectRenderer.rect(g, 0, 0, width, height, 0x66000000);
        RoundRectRenderer.floatingPanel(g, x-146, y-40, 292, 80, c.popupBg(), 1f);
        UiLabel.centered(g, title.getString(), x, y-25, 272, c.textPrimary());
        UiLabel.centered(g, message.getString(), x, y-UiTokens.LG, 272, c.textPrimary());
        yes.render(g, mx, my, delta);
        no.render(g, mx, my, delta);
    }
}
