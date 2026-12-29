package com.niuqu.e33chat.mixin;

import com.niuqu.e33chat.render.ChatBubbleScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.CommandSuggestions;
import com.niuqu.e33chat.render.*;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.List;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CommandSuggestions.SuggestionsList.class)
public abstract class CommandPanelMixin {
    @Shadow @Final private List<Suggestion> suggestionList;
    @Shadow @Final private net.minecraft.client.renderer.Rect2i rect;
    @Shadow private int offset;
    @Shadow private int current;
    @Shadow public abstract void select(int index);
    @Shadow public abstract void useSuggestion();
    @Unique private final UiFeedback e33chat$feedback = new UiFeedback();
    @Unique private int e33chat$lastX = Integer.MIN_VALUE, e33chat$lastY;
    @Unique private final SmoothScrollPane e33chat$scroll = new SmoothScrollPane(net.minecraft.Util::getMillis);
    // A key event may move the selection before the next frame is drawn.
    @Unique private int e33chat$drawnPixels;
    @Unique private int e33chat$width = -1;

    @Unique private CommandPanel e33chat$panel(ChatBubbleScreen screen) {
        if (e33chat$width < 0) {
            e33chat$width = 0;
            for (Suggestion entry : suggestionList)
                e33chat$width = Math.max(e33chat$width, UiLabel.bodyWidth(entry.getText()));
        }
        return CommandPanel.fit(screen.composer(), rect.getX(), e33chat$width, suggestionList.size());
    }

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void e33chat$draw(GuiGraphics g, int mx, int my, CallbackInfo ci) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen screen)) return;
        ci.cancel();
        var panel = e33chat$panel(screen);
        int max = (suggestionList.size() - panel.rows()) * CommandPanel.ROW;
        // Vanilla changes the first visible row when navigating with the keyboard.
        if (offset != e33chat$scroll.offset() / CommandPanel.ROW) {
            e33chat$scroll.setOffset(offset * CommandPanel.ROW);
        }
        int previous = e33chat$scroll.offset();
        e33chat$scroll.tick(max, com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        int pixels = e33chat$scroll.offset();
        e33chat$drawnPixels = pixels;
        offset = pixels / CommandPanel.ROW;
        int hovered = panel.hit(mx, my, pixels);
        if (hovered >= 0 && (mx != e33chat$lastX || my != e33chat$lastY || pixels != previous) && current != hovered)
            select(hovered);
        e33chat$lastX = mx;
        e33chat$lastY = my;
        e33chat$feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var colors = Appearance.snapshot();
        int left = panel.x() + CommandPanel.PAD, right = panel.x() + panel.width() - CommandPanel.PAD;
        RoundRectRenderer.floatingPanel(g, panel.x(), panel.y(), panel.width(), panel.height(), colors.popupBg(), 1f);
        RoundRectRenderer.clip(g, left, panel.top(0), right, panel.top(panel.rows()));
        for (int index = offset; index < suggestionList.size(); index++) {
            int top = panel.top(index) - pixels;
            if (top >= panel.top(panel.rows())) break;
            float level = e33chat$feedback.level(index, UiFeedback.Family.ROW, hovered == index, false);
            RoundRectRenderer.inset(g, left, top, right, top + CommandPanel.ROW, UiTokens.CONTROL_RADIUS,
                colors.popupItem(index == current, level, 1f));
            UiLabel.draw(g, suggestionList.get(index).getText(), DesktopLabels.Style.BODY,
                left + UiTokens.MD, top + CommandPanel.ROW / 2, right - left - 2 * UiTokens.MD, colors.textPrimary(), false);
        }
        g.disableScissor();
        RoundRectRenderer.popupThumb(g, right, panel.top(0), panel.rows() * CommandPanel.ROW,
                pixels, max, colors.scrollbar());
        if (hovered >= 0) {
            var hint = suggestionList.get(hovered).getTooltip();
            if (hint != null) UiLabel.tooltip(g, List.of(net.minecraft.network.chat.ComponentUtils.fromMessage(hint).getVisualOrderText()), mx + UiTokens.MD, my - UiTokens.MD, screen.composer().x(), screen.composer().x()+screen.composer().width());
        }
    }

    @Inject(method = "keyPressed", at = @At("RETURN"))
    private void e33chat$keyboard(int key, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> ci) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen screen)) return;
        if (ci.getReturnValueZ()) {
            offset = e33chat$panel(screen).reveal(offset, current);
            e33chat$scroll.setOffset(offset * CommandPanel.ROW);
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void e33chat$wheel(double delta, CallbackInfoReturnable<Boolean> ci) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        boolean inside = screen.commandScrollInside(panel);
        if (inside && delta != 0) {
            int max = (suggestionList.size() - panel.rows()) * CommandPanel.ROW;
            e33chat$scroll.wheel(delta, CommandPanel.ROW, max, 120);
        }
        ci.setReturnValue(inside);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void e33chat$click(int mx, int my, int button, CallbackInfoReturnable<Boolean> ci) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        int row = panel.hit(mx, my, e33chat$drawnPixels);
        if (row >= 0 && button == 0) {
            select(row);
            useSuggestion();
        }
        ci.setReturnValue(panel.contains(mx, my));
    }
}
