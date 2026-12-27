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
        int hovered = panel.hit(mx, my);
        if (hovered >= 0 && (mx != e33chat$lastX || my != e33chat$lastY) && current != offset + hovered)
            select(offset + hovered);
        e33chat$lastX = mx;
        e33chat$lastY = my;
        e33chat$feedback.frame(net.minecraft.Util.getMillis(), com.niuqu.e33chat.config.ChatBubbleConfig.ANIMATION_ENABLED.get());
        var colors = Appearance.snapshot();
        int left = panel.x() + CommandPanel.PAD, right = panel.x() + panel.width() - CommandPanel.PAD;
        RoundRectRenderer.floatingPanel(g, panel.x(), panel.y(), panel.width(), panel.height(), colors.popupBg(), 1f);
        for (int i = 0; i < panel.rows(); i++) {
            int top = panel.top(i), index = offset + i;
            float level = e33chat$feedback.level(i, UiFeedback.Family.ROW, hovered == i, false);
            int bg = index == current ? colors.sidebarItemSelected() : colors.popupBg();
            RoundRectRenderer.fill(g, left, top, right, top + CommandPanel.ROW, UiTokens.CONTROL_RADIUS,
                UiFeedback.tint(bg, colors.sidebarItemHover(), level * (index == current ? .35f : 1f)));
            UiLabel.draw(g, suggestionList.get(index).getText(), DesktopLabels.Style.BODY,
                left + UiTokens.MD, top + CommandPanel.ROW / 2, right - left - 2 * UiTokens.MD, colors.textPrimary(), false);
        }
        if (suggestionList.size() > panel.rows()) {
            int h = panel.rows() * CommandPanel.ROW;
            int start = panel.top(0) + h * offset / suggestionList.size();
            RoundRectRenderer.fill(g, right, start, right + UiTokens.XS, start + h * panel.rows() / suggestionList.size(),
                UiTokens.HAIRLINE, colors.textSecondary());
        }
        if (hovered >= 0) {
            var hint = suggestionList.get(offset + hovered).getTooltip();
            if (hint != null) UiLabel.tooltip(g, List.of(net.minecraft.network.chat.ComponentUtils.fromMessage(hint).getVisualOrderText()), mx + UiTokens.MD, my - UiTokens.MD, screen.composer().x(), screen.composer().x()+screen.composer().width());
        }
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void e33chat$wheel(double delta, CallbackInfoReturnable<Boolean> ci) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        boolean inside = screen.commandScrollInside(panel);
        if (inside && delta != 0) {
            offset = Math.max(0, Math.min(suggestionList.size() - panel.rows(), offset - (int)Math.signum(delta)));
            e33chat$lastX = Integer.MIN_VALUE;
        }
        ci.setReturnValue(inside);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void e33chat$click(int mx, int my, int button, CallbackInfoReturnable<Boolean> ci) {
        if (!(Minecraft.getInstance().screen instanceof ChatBubbleScreen screen)) return;
        var panel = e33chat$panel(screen);
        int row = panel.hit(mx, my);
        if (row >= 0 && button == 0) {
            select(offset + row);
            useSuggestion();
        }
        ci.setReturnValue(panel.contains(mx, my));
    }
}
