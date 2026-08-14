package com.consoleui.config;

import java.util.regex.Pattern;

/** 一条日志高亮规则: 正则 + 颜色 + 是否加粗 */
public final class HighlightRule {

    private final Pattern pattern;
    private final String color;
    private final boolean bold;

    public HighlightRule(Pattern pattern, String color, boolean bold) {
        this.pattern = pattern;
        this.color = color;
        this.bold = bold;
    }

    public Pattern getPattern() {
        return pattern;
    }

    public String getColor() {
        return color;
    }

    public boolean isBold() {
        return bold;
    }
}
