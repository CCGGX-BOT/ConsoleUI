package com.consoleui.log;

import com.consoleui.config.HighlightRule;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.message.SimpleMessage;
import org.apache.logging.log4j.util.StringMap;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * 日志着色器: 在消息送达控制台前注入 ANSI 颜色
 * 1) 按日志级别给整行着色
 * 2) 按高亮规则给命中的子串着色
 * <p>
 * 注: 故意不实现 log4j 的 RewritePolicy 接口 (该接口的配套 RewriteAppender 在
 * 不同 log4j2 版本间 API 变动较大), 由 ColorConsoleAppender 直接调用本类。
 */
public final class ColorRewritePolicy {

    private final boolean enabled;
    private final List<HighlightRule> rules;
    private final Map<String, String> levelColors;

    public ColorRewritePolicy(boolean enabled, List<HighlightRule> rules, Map<String, String> levelColors) {
        this.enabled = enabled;
        this.rules = rules;
        this.levelColors = levelColors;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** 改写日志事件: 返回带 ANSI 颜色的新事件; 无变化时返回原事件 */
    public LogEvent rewrite(LogEvent source) {
        if (!enabled) return source;

        String raw = source.getMessage() == null ? "" : source.getMessage().getFormattedMessage();
        // 已经带 ANSI 或为空则跳过
        if (raw.isEmpty() || raw.indexOf('\u001b') >= 0) return source;

        String colored = apply(raw, source.getLevel() == null ? "INFO" : source.getLevel().name());
        if (colored == null || colored.equals(raw)) return source;

        // 重建事件 (保留全部字段, 仅替换消息)
        Log4jLogEvent.Builder b = Log4jLogEvent.newBuilder();
        b.setLoggerName(source.getLoggerName())
         .setMarker(source.getMarker())
         .setLoggerFqcn(source.getLoggerFqcn())
         .setLevel(source.getLevel())
         .setMessage(new SimpleMessage(colored))
         .setThrown(source.getThrown())
         .setThrownProxy(source.getThrownProxy())
         .setContextStack(source.getContextStack())
         .setContextData((StringMap) source.getContextData())
         .setThreadName(source.getThreadName())
         .setThreadId(source.getThreadId())
         .setThreadPriority(source.getThreadPriority())
         .setSource(source.getSource())
         .setTimeMillis(source.getTimeMillis())
         .setNanoTime(source.getNanoTime())
         .setEndOfBatch(source.isEndOfBatch())
         .setIncludeLocation(source.isIncludeLocation());
        return b.build();
    }

    private String apply(String message, String level) {
        String levelColor = levelColors.get(level);
        String colored = AnsiPalette.colorize(message, levelColor, false);
        for (HighlightRule rule : rules) {
            colored = highlightSubstring(colored, rule);
        }
        return colored;
    }

    /** 把命中正则的子串染成规则颜色 */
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
