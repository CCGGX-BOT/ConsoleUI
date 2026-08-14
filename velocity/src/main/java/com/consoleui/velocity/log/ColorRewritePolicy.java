package com.consoleui.velocity.log;

import com.consoleui.velocity.config.HighlightRule;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.message.SimpleMessage;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * 日志着色器: 在消息送达控制台前注入 ANSI 颜色
 * 1) 按日志类别着色 (错误红/警告金/加入绿/离开青/聊天紫/命令蓝...)
 * 2) 按高亮规则给命中的子串着色
 */
public final class ColorRewritePolicy {

    private final boolean enabled;
    private final List<HighlightRule> rules;
    private final Map<String, String> categoryColors;
    private final Map<String, String> levelColors;

    public ColorRewritePolicy(boolean enabled, List<HighlightRule> rules,
                              Map<String, String> categoryColors, Map<String, String> levelColors) {
        this.enabled = enabled;
        this.rules = rules;
        this.categoryColors = categoryColors;
        this.levelColors = levelColors;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public LogEvent rewrite(LogEvent source) {
        if (!enabled) return source;

        String raw = source.getMessage() == null ? "" : source.getMessage().getFormattedMessage();
        if (raw.isEmpty() || raw.indexOf('\u001b') >= 0) return source;

        String colored = apply(raw, source.getLoggerName(),
                source.getLevel() == null ? "INFO" : source.getLevel().name());
        if (colored == null || colored.equals(raw)) return source;

        // 只复制跨版本稳定的字段, 避免 log4j 版本差异
        Log4jLogEvent.Builder b = Log4jLogEvent.newBuilder();
        b.setLoggerName(source.getLoggerName())
         .setLevel(source.getLevel())
         .setMessage(new SimpleMessage(colored))
         .setThrown(source.getThrown())
         .setThreadName(source.getThreadName())
         .setTimeMillis(source.getTimeMillis())
         .setEndOfBatch(source.isEndOfBatch());
        return b.build();
    }

    private String apply(String message, String logger, String level) {
        LogCategory category = LogClassifier.classify(logger, message, level);

        String color = categoryColors.get(category.name());
        if (color == null || color.isEmpty()) {
            color = levelColors.get(level);
        }
        boolean bold = category == LogCategory.ERROR || category == LogCategory.WARN;

        String colored = AnsiPalette.colorize(message, color, bold);
        for (HighlightRule rule : rules) {
            colored = highlightSubstring(colored, rule);
        }
        return colored;
    }

    private String highlightSubstring(String message, HighlightRule rule) {
        String open = AnsiPalette.code(rule.getColor());
        if (open.isEmpty()) return message;

        Matcher m = rule.getPattern().matcher(message);
        StringBuffer sb = new StringBuffer();
        String prefix = rule.isBold() ? AnsiPalette.BOLD : "";
        while (m.find()) {
            String replacement = prefix + open + Matcher.quoteReplacement(m.group()) + AnsiPalette.RESET;
            m.appendReplacement(sb, replacement);
        }
        m.appendTail(sb);
        return sb.toString();
    }
}
