package com.niuqu.e33chat.render;

public record ChatLayout(int panelX, int panelW, int titleY, int msgTop, int msgBottom,
                         int barTop, int screenW, int screenH) {

    public static final int TITLE_H = 24;
    public static final int BAR_H = ComposerLayout.HEIGHT;
    public static final int PAD = ComposerLayout.MESSAGE_PAD;
    static final int NOTIF_H = 14;
    public static final int SIDEBAR_W = 90;

}
