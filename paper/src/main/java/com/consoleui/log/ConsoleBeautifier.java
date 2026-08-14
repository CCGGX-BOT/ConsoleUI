package com.consoleui.log;

import com.consoleui.config.ConfigManager;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 控制台美化器: 负责 Log4j2 的动态集成
 * - 安装: 挂载采集 Appender + 用 ColorConsoleAppender 包裹原控制台 Appender 注入 ANSI 颜色
 * - 恢复: 卸载时还原原始控制台输出, 保证 /reload 或卸载插件后控制台不受影响
 */
public final class ConsoleBeautifier {

    private final JavaPlugin plugin;
    private final LogStore store;
    private final ConfigManager config;

    private boolean installed = false;
    private Appender originalConsole;

    public ConsoleBeautifier(JavaPlugin plugin, LogStore store, ConfigManager config) {
        this.plugin = plugin;
        this.store = store;
        this.config = config;
    }

    public synchronized void install() {
        if (installed) return;
        try {
            LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
            Configuration cfg = ctx.getConfiguration();

            // 1) 采集 Appender (Web UI 数据源)
            CaptureAppender capture = new CaptureAppender("ConsoleUI-Capture", store);
            capture.start();
            cfg.getRootLogger().addAppender(capture, null, null);

            // 2) 控制台 ANSI 美化 (包裹原控制台 Appender)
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
            plugin.getLogger().warning("控制台美化初始化失败: " + t.getMessage());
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
            plugin.getLogger().warning("恢复控制台输出失败: " + t.getMessage());
        } finally {
            installed = false;
        }
    }

    /** 在根 Logger 的 Appender 中找到服务器控制台 Appender (兼容 Paper / 原版名称) */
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
