package com.consoleui;

import com.consoleui.command.ConsoleUICommand;
import com.consoleui.config.ConfigManager;
import com.consoleui.log.ConsoleBeautifier;
import com.consoleui.log.LogStore;
import com.consoleui.web.WebServer;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * ConsoleUI 主插件类
 */
public final class ConsoleUIPlugin extends JavaPlugin {

    private ConfigManager config;
    private LogStore logStore;
    private ConsoleBeautifier beautifier;
    private WebServer webServer;
    private long startedAt;

    @Override
    public void onEnable() {
        this.startedAt = System.currentTimeMillis();
        saveDefaultConfig();

        // 配置 (令牌为空时自动生成)
        this.config = new ConfigManager(this);

        // 日志存储 (环形缓冲 + SSE 订阅)
        this.logStore = new LogStore(config.getHistorySize());

        // 日志美化: 采集 + 控制台 ANSI 着色
        this.beautifier = new ConsoleBeautifier(this, logStore, config);
        this.beautifier.install();

        // Web 服务器
        this.webServer = new WebServer(this, config, logStore);
        this.webServer.start();

        // 命令
        PluginCommand cmd = getCommand("consoleui");
        if (cmd != null) {
            ConsoleUICommand executor = new ConsoleUICommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }

        printBanner();
    }

    @Override
    public void onDisable() {
        if (webServer != null) webServer.stop();
        if (beautifier != null) beautifier.restore();
    }

    /** 重新加载配置并重启相关组件 */
    public void reloadAll() {
        getLogger().info("重新加载配置…");
        config.reload();
        beautifier.restore();
        beautifier.install();
        webServer.restart();
        getLogger().info("配置已重新加载, Web UI: " + webServer.getUrl());
    }

    public long getUptimeSeconds() {
        return (System.currentTimeMillis() - startedAt) / 1000;
    }

    public ConfigManager getConfigManager() {
        return config;
    }

    public WebServer getWebServer() {
        return webServer;
    }

    private void printBanner() {
        getLogger().info("==============================================");
        getLogger().info(" ConsoleUI 控制台美化插件 v" + getPluginMeta().getVersion() + " 已启用");
        getLogger().info(" Web 控制台: " + webServer.getUrl());
        getLogger().info(" 访问令牌: " + config.getToken());
        getLogger().info(" 管理命令: /consoleui <url|reload|token>");
        getLogger().info("==============================================");
    }
}
