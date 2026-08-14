package com.consoleui.log;

import java.util.HashMap;
import java.util.Map;

/** ANSI 转义序列调色板 */
public final class AnsiPalette {

    public static final String RESET = "\u001b[0m";
    public static final String BOLD = "\u001b[1m";

    private static final Map<String, String> COLORS = new HashMap<>();

    static {
        COLORS.put("black", "\u001b[30m");
        COLORS.put("red", "\u001b[31m");
        COLORS.put("green", "\u001b[32m");
        COLORS.put("gold", "\u001b[33m");
        COLORS.put("yellow", "\u001b[33m");
        COLORS.put("blue", "\u001b[34m");
        COLORS.put("purple", "\u001b[35m");
        COLORS.put("magenta", "\u001b[35m");
        COLORS.put("aqua", "\u001b[36m");
        COLORS.put("cyan", "\u001b[36m");
        COLORS.put("white", "\u001b[37m");
        COLORS.put("gray", "\u001b[90m");
        COLORS.put("grey", "\u001b[90m");
        COLORS.put("dark-gray", "\u001b[90m");
        COLORS.put("light-red", "\u001b[91m");
        COLORS.put("light-green", "\u001b[92m");
        COLORS.put("light-yellow", "\u001b[93m");
        COLORS.put("light-blue", "\u001b[94m");
        COLORS.put("light-purple", "\u001b[95m");
        COLORS.put("light-aqua", "\u001b[96m");
    }

    private AnsiPalette() {
    }

    /** 颜色名 -> ANSI 前缀码; 未知颜色返回空串 */
    public static String code(String name) {
        String c = COLORS.get(name == null ? "" : name.toLowerCase());
        return c == null ? "" : c;
    }

    /** 给文本上色 (可选加粗), 末尾自动复位 */
    public static String colorize(String text, String color, boolean bold) {
        if (text == null || text.isEmpty()) return text;
        String c = code(color);
        if (c.isEmpty()) return text;
        return (bold ? BOLD : "") + c + text + RESET;
    }
}
