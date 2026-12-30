package com.niuqu.e33chat.mixin;

import com.niuqu.e33chat.ChatBubbleScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatInputSuggestor;
import net.minecraft.client.util.math.Rect2i;
import com.niuqu.e33chat.render.*;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.List;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChatInputSuggestor.SuggestionWindow.class)
public abstract class CommandPanelMixin {
    @Shadow @Final private List<Suggestion> suggestions;
    @Shadow @Final private Rect2i area;
    @Shadow private int inWindowIndex;
    @Shadow private int selection;
    @Shadow public abstract void select(int index);
    @Shadow public abstract void complete();
    @Unique private final UiFeedback e33chat$feedback = new UiFeedback();
    @Unique private int e33chat$lastX = Integer.MIN_VALUE, e33chat$lastY;
    @Unique private final SmoothScrollPane e33chat$scroll = new SmoothScrollPane(net.minecraft.util.Util::getMeasuringTimeMs);
    // A key event may move the selection before the next frame is drawn.
    @Unique private int e33chat$drawnPixels;
    @Unique private int e33chat$width = -1;

    @Unique private CommandPanel e33chat$panel(ChatBubbleScreen screen) {
        if (e33chat$width < 0) {
            e33chat$width = 0;
            for (Suggestion entry : suggestions)
                e33chat$width = Math.max(e33chat$width, UiLabel.bodyWidth(entry.getText()));
        }
        return CommandPanel.fit(screen.composer(), area.getX(), e33chat$width, suggestions.size());
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void e33chat$draw(DrawContext g, int mx, int my, CallbackInfo ci) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen screen)) return;
        ci.cancel();
        var panel = e33chat$panel(screen);
        int max = (suggestions.size() - panel.rows()) * CommandPanel.ROW;
        // Vanilla changes the first visible row when navigating with the keyboard.
        if (inWindowIndex != e33chat$scroll.offset() / CommandPanel.ROW) {
            e33chat$scroll.setOffset(inWindowIndex * CommandPanel.ROW);
        }
        int previous = e33chat$scroll.offset();
        e33chat$scroll.tick(max, com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        int pixels = e33chat$scroll.offset();
        e33chat$drawnPixels = pixels;
        inWindowIndex = pixels / CommandPanel.ROW;
        int hovered = panel.hit(mx, my, pixels);
        if (hovered >= 0 && (mx != e33chat$lastX || my != e33chat$lastY || pixels != previous) && selection != hovered)
            select(hovered);
        e33chat$lastX = mx;
        e33chat$lastY = my;
        e33chat$feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        var colors = Appearance.snapshot();
        int left = panel.x() + CommandPanel.PAD, right = panel.x() + panel.width() - CommandPanel.PAD;
        RoundRectRenderer.floatingPanel(g, panel.x(), panel.y(), panel.width(), panel.height(), colors.popupBg(), 1f);
        RoundRectRenderer.clip(g, left, panel.top(0), right, panel.top(panel.rows()));
        for (int index = inWindowIndex; index < suggestions.size(); index++) {
            int top = panel.top(index) - pixels;
            if (top >= panel.top(panel.rows())) break;
            float level = e33chat$feedback.level(index, UiFeedback.Family.ROW, hovered == index, false);
            RoundRectRenderer.inset(g, left, top, right, top + CommandPanel.ROW, UiTokens.CONTROL_RADIUS,
                colors.popupItem(index == selection, level, 1f));
            UiLabel.draw(g, suggestions.get(index).getText(), DesktopLabels.Style.BODY,
                left + UiTokens.MD, top + CommandPanel.ROW / 2, right - left - 2 * UiTokens.MD, colors.textPrimary(), false);
        }
        g.disableScissor();
        RoundRectRenderer.popupThumb(g, right, panel.top(0), panel.rows() * CommandPanel.ROW,
                pixels, max, colors.scrollbar());
        if (hovered >= 0) {
            var hint = suggestions.get(hovered).getTooltip();
            if (hint != null) UiLabel.tooltip(g, List.of(net.minecraft.text.Texts.toText(hint).asOrderedText()), mx + UiTokens.MD, my - UiTokens.MD, screen.composer().x(), screen.composer().x()+screen.composer().width());
        }
    }

    @Inject(method = "keyPressed", at = @At("RETURN"))
    private void e33chat$keyboard(net.minecraft.client.input.KeyInput input, CallbackInfoReturnable<Boolean> ci) {
        int key = input.key();
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen screen)) return;
        if (ci.getReturnValueZ()) {
            inWindowIndex = e33chat$panel(screen).reveal(inWindowIndex, selection);
            e33chat$scroll.setOffset(inWindowIndex * CommandPanel.ROW);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void e33chat$wheel(double delta, CallbackInfoReturnable<Boolean> ci) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        boolean inside = screen.commandScrollInside(panel);
        if (inside && delta != 0) {
            int max = (suggestions.size() - panel.rows()) * CommandPanel.ROW;
            e33chat$scroll.wheel(delta, CommandPanel.ROW, max, 120);
        }
        ci.setReturnValue(inside);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void e33chat$click(int mx, int my, CallbackInfoReturnable<Boolean> ci) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        int row = panel.hit(mx, my, e33chat$drawnPixels);
        if (row >= 0) {
            select(row);
            complete();
        }
        ci.setReturnValue(panel.contains(mx, my));
    }
}
