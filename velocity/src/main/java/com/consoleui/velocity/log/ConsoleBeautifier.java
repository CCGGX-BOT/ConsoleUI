package com.consoleui.velocity.log;

import com.consoleui.velocity.ConsoleUIVelocityPlugin;
import com.consoleui.velocity.config.ConfigManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;

/**
 * 控制台美化器: Log4j2 动态集成 (采集 Appender + ANSI 着色包装)
 * 卸载时自动还原, 不破坏代理原有控制台输出
 */
public final class ConsoleBeautifier {

    private final ConsoleUIVelocityPlugin plugin;
    private final LogStore store;
    private final ConfigManager config;

    private boolean installed = false;
    private Appender originalConsole;

    public ConsoleBeautifier(ConsoleUIVelocityPlugin plugin, LogStore store, ConfigManager config) {
        this.plugin = plugin;
        this.store = store;
        this.config = config;
    }

    public synchronized void install() {
        if (installed) return;
        try {
            LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
            Configuration cfg = ctx.getConfiguration();

            CaptureAppender capture = new CaptureAppender("ConsoleUI-Capture", store);
            capture.start();
            cfg.getRootLogger().addAppender(capture, null, null);

            if (config.colorizeEnabled()) {
                Appender console = findConsoleAppender(cfg);
                if (console != null && !(console instanceof ColorConsoleAppender)) {
                    originalConsole = console;
                    cfg.getRootLogger().removeAppender(console.getName());

                    ColorRewritePolicy policy = new ColorRewritePolicy(true,
                            config.getHighlightRules(), config.getCategoryColors(), config.getLevelColors());
                    ColorConsoleAppender colorAppender =
                            new ColorConsoleAppender("ConsoleUI-Color", console, policy);
                    colorAppender.start();
                    cfg.getRootLogger().addAppender(colorAppender, null, null);
                }
            }

            ctx.updateLoggers();
            installed = true;
        } catch (Throwable t) {
            plugin.getLogger().warn("控制台美化初始化失败: " + t.getMessage());
        }
    }

    public synchronized void restore() {
        if (!installed) return;
        try {
            LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
            Configuration cfg = ctx.getConfiguration();
            cfg.getRootLogger().removeAppender("ConsoleUI-Capture");
            cfg.getRootLogger().removeAppender("ConsoleUI-Color");
            if (originalConsole != null) {
                cfg.getRootLogger().addAppender(originalConsole, null, null);
                originalConsole = null;
            }
            ctx.updateLoggers();
        } catch (Throwable t) {
            plugin.getLogger().warn("恢复控制台输出失败: " + t.getMessage());
        } finally {
            installed = false;
        }
    }

    private Appender findConsoleAppender(Configuration cfg) {
        for (Appender appender : cfg.getRootLogger().getAppenders().values()) {
            String name = appender.getName();
            String cls = appender.getClass().getSimpleName();
            if ("TerminalConsole".equals(name) || "Console".equals(name) || "STDOUT".equals(name)
                    || cls.contains("TerminalConsole") || cls.contains("ConsoleAppender")) {
                return appender;
            }
        }
        return null;
    }
}
