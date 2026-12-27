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
        int hovered = panel.hit(mx, my);
        if (hovered >= 0 && (mx != e33chat$lastX || my != e33chat$lastY) && selection != inWindowIndex + hovered)
            select(inWindowIndex + hovered);
        e33chat$lastX = mx;
        e33chat$lastY = my;
        e33chat$feedback.frame(net.minecraft.util.Util.getMeasuringTimeMs(), com.niuqu.e33chat.ChatBubbleClientSetup.config().animationEnabled());
        var colors = Appearance.snapshot();
        int left = panel.x() + CommandPanel.PAD, right = panel.x() + panel.width() - CommandPanel.PAD;
        RoundRectRenderer.floatingPanel(g, panel.x(), panel.y(), panel.width(), panel.height(), colors.popupBg(), 1f);
        for (int i = 0; i < panel.rows(); i++) {
            int top = panel.top(i), index = inWindowIndex + i;
            float level = e33chat$feedback.level(i, UiFeedback.Family.ROW, hovered == i, false);
            int bg = index == selection ? colors.sidebarItemSelected() : colors.popupBg();
            RoundRectRenderer.fill(g, left, top, right, top + CommandPanel.ROW, UiTokens.CONTROL_RADIUS,
                UiFeedback.tint(bg, colors.sidebarItemHover(), level * (index == selection ? .35f : 1f)));
            UiLabel.draw(g, suggestions.get(index).getText(), DesktopLabels.Style.BODY,
                left + UiTokens.MD, top + CommandPanel.ROW / 2, right - left - 2 * UiTokens.MD, colors.textPrimary(), false);
        }
        if (suggestions.size() > panel.rows()) {
            int h = panel.rows() * CommandPanel.ROW;
            int start = panel.top(0) + h * inWindowIndex / suggestions.size();
            RoundRectRenderer.fill(g, right, start, right + UiTokens.XS, start + h * panel.rows() / suggestions.size(),
                UiTokens.HAIRLINE, colors.textSecondary());
        }
        if (hovered >= 0) {
            var hint = suggestions.get(inWindowIndex + hovered).getTooltip();
            if (hint != null) UiLabel.tooltip(g, List.of(net.minecraft.text.Texts.toText(hint).asOrderedText()), mx + UiTokens.MD, my - UiTokens.MD, screen.composer().x(), screen.composer().x()+screen.composer().width());
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void e33chat$wheel(double delta, CallbackInfoReturnable<Boolean> ci) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        boolean inside = screen.commandScrollInside(panel);
        if (inside && delta != 0) {
            inWindowIndex = Math.max(0, Math.min(suggestions.size() - panel.rows(), inWindowIndex - (int)Math.signum(delta)));
            e33chat$lastX = Integer.MIN_VALUE;
        }
        ci.setReturnValue(inside);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void e33chat$click(int mx, int my, int button, CallbackInfoReturnable<Boolean> ci) {
        if (!(MinecraftClient.getInstance().currentScreen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        int row = panel.hit(mx, my);
        if (row >= 0 && button == 0) {
            select(inWindowIndex + row);
            complete();
        }
        ci.setReturnValue(panel.contains(mx, my));
    }
}
