package com.consoleui.log;

import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

/**
 * 包装 Appender: 在消息送达原控制台 Appender 前, 用 ColorRewritePolicy 注入 ANSI 颜色。
 * 相比 log4j 官方 RewriteAppender (API 在各版本间变化大), 这个自定义包装只依赖稳定的
 * AbstractAppender 接口, 兼容更多 log4j2 版本。
 */
public final class ColorConsoleAppender extends AbstractAppender {

    private final Appender delegate;
    private final ColorRewritePolicy policy;

    public ColorConsoleAppender(String name, Appender delegate, ColorRewritePolicy policy) {
        super(name, null, null, false, Property.EMPTY_ARRAY);
        this.delegate = delegate;
        this.policy = policy;
    }

    @Override
    public void append(LogEvent event) {
        delegate.append(policy.rewrite(event));
    }
}
