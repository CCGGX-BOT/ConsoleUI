package com.consoleui.log;

import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * Log4j2 采集 Appender: 把每条日志分类并写入 LogStore (供 Web UI 回看与实时推送)
 * 不干扰原有控制台/文件输出
 */
public final class CaptureAppender extends AbstractAppender {

    private final LogStore store;

    public CaptureAppender(String name, LogStore store) {
        super(name, null, null, false, Property.EMPTY_ARRAY);
        this.store = store;
    }

    @Override
    public void append(LogEvent event) {
        String message = event.getMessage() == null ? "" : event.getMessage().getFormattedMessage();
        if (message.isEmpty()) return;

        String level = event.getLevel() == null ? "INFO" : event.getLevel().name();
        String logger = event.getLoggerName();
        long time = event.getTimeMillis();
        LogCategory category = LogClassifier.classify(logger, message, level);

        // 多行消息拆成多条记录
        if (message.indexOf('\n') >= 0) {
            for (String line : message.split("\n", -1)) {
                if (!line.isEmpty()) {
                    store.push(new LogEntry(0, time, level, category.name(), logger, line));
                }
            }
        } else {
            store.push(new LogEntry(0, time, level, category.name(), logger, message));
        }
    }
}
