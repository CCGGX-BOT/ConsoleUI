package com.consoleui.log;

import com.consoleui.config.HighlightRule;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.impl.Log4jLogEvent;
import org.apache.logging.log4j.message.SimpleMessage;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * 日志着色器: 在消息送达控制台前注入 ANSI 颜色
 * 1) 按日志类别着色 (错误红/警告金/加入绿/离开青/聊天紫/命令蓝...), 大幅提升辨识度
 * 2) 按高亮规则给命中的子串着色
 * <p>
 * 注: 故意不实现 log4j 的 RewritePolicy 接口 (该接口的配套 RewriteAppender 在
 * 不同 log4j2 版本间 API 变动较大), 由 ColorConsoleAppender 直接调用本类。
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

    /** 改写日志事件: 返回带 ANSI 颜色的新事件; 无变化时返回原事件 */
    public LogEvent rewrite(LogEvent source) {
        if (!enabled) return source;

        String raw = source.getMessage() == null ? "" : source.getMessage().getFormattedMessage();
        // 已经带 ANSI 或为空则跳过
        if (raw.isEmpty() || raw.indexOf('\u001b') >= 0) return source;

        String colored = apply(raw, source.getLoggerName(),
                source.getLevel() == null ? "INFO" : source.getLevel().name());
        if (colored == null || colored.equals(raw)) return source;

        // 重建事件 (只复制跨版本稳定的字段, 避免 log4j 版本差异导致 NoSuchMethodError)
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

        // 类别色优先, 未配置时回退到级别色, 最后默认白色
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
