package com.niuqu.e33chat.config;

import java.nio.file.*;
import java.io.IOException;

public final class Announcement {
    public static final String BODY = """
        历经3个月的沉寂，E33Chat作者终于想起了这个mod，并在v3.0.0重构了它
        1，UI重构：从原版直画改为GLSL自绘，并重构了布局与交互（仍处于测试版且在优化中，若您喜欢旧版UI可回退至v2.4.17）
        2，文字渲染重构：从原版文字改为读取系统字体
        3，主题功能：新增多款主题预设（后续将新增更高自由度的主题搭配系统）
        更多内容：[changelog]
        发现问题或想提建议？[issue]
        QQ群：1082571033

        *若您喜欢E33Chat的聊天体验，不妨试试[AtomChat]！
        """;
    public static String link(String line) {
        if (line.contains("[changelog]")) return "https://github.com/NoWordz/E33Chat-Mod/releases";
        if (line.contains("[issue]")) return "https://github.com/NoWordz/E33Chat-Mod/issues";
        if (line.contains("[AtomChat]")) return "https://www.curseforge.com/minecraft/mc-mods/atomchat";
        return null;
    }

    private final Path receipt;
    private long start;
    private boolean visible;
    public Announcement(Path receipt) { this.receipt = receipt; }
    public boolean read() { return Files.isRegularFile(receipt); }
    public void shown(long now) {
        if (!visible) { visible = true; start = now; }
    }
    public int remaining(long now) {
        return visible ? (int)Math.max(0, 5 - (now - start) / 1000) : 5;
    }
    public boolean confirm(long now) throws IOException {
        if (remaining(now) != 0) return false;
        Files.createDirectories(receipt.getParent());
        if (!read()) Files.createFile(receipt);
        return true;
    }
}
