package com.consoleui.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import com.consoleui.velocity.command.ConsoleUICommand;
import com.consoleui.velocity.config.ConfigManager;
import com.consoleui.velocity.log.ConsoleBeautifier;
import com.consoleui.velocity.log.LogStore;
import com.consoleui.velocity.web.WebServer;
import org.slf4j.Logger;

import java.nio.file.Path;

/**
 * ConsoleUI (Velocity 群组服版) 主插件类
 * 功能: 代理日志 Web 控制台 + 群组服状态 (所有后端子服/跨服玩家) + 命令执行
 */
@Plugin(
        id = "consoleui",
        name = "ConsoleUI",
        version = "1.0.0",
        description = "群组服 Velocity 代理日志 Web 控制台",
        authors = {"ConsoleUI"}
)
public final class ConsoleUIVelocityPlugin {

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataDirectory;

    private ConfigManager config;
    private LogStore logStore;
    private ConsoleBeautifier beautifier;
    private WebServer webServer;
    private long startedAt;

    @Inject
    public ConsoleUIVelocityPlugin(ProxyServer proxy, @DataDirectory Path dataDirectory, Logger logger) {
        this.proxy = proxy;
        this.dataDirectory = dataDirectory;
        this.logger = logger;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        this.startedAt = System.currentTimeMillis();

        this.config = new ConfigManager(this);
        this.logStore = new LogStore(config.getHistorySize());

        // 代理日志采集 + 控制台 ANSI 美化
        this.beautifier = new ConsoleBeautifier(this, logStore, config);
        this.beautifier.install();

        // Web 服务器
        this.webServer = new WebServer(this, config, logStore);
        this.webServer.start();

        // 命令: /consoleui (别名 /vconsoleui)
        CommandManager cm = proxy.getCommandManager();
        CommandMeta meta = cm.metaBuilder("consoleui").aliases("vconsoleui").build();
        cm.register(meta, new ConsoleUICommand(this));

        printBanner();
    }

    @Subscribe
    public void onProxyShutdown(ProxyShutdownEvent event) {
        if (webServer != null) webServer.stop();
        if (beautifier != null) beautifier.restore();
    }

    public void reloadAll() {
        getLogger().info("重新加载配置…");
        config.reload();
        beautifier.restore();
        beautifier.install();
        webServer.restart();
        getLogger().info("配置已重新加载, Web UI: " + webServer.getUrl());
    }

    public ProxyServer getProxy() { return proxy; }
    public Logger getLogger() { return logger; }
    public Path getDataDirectory() { return dataDirectory; }
    public ConfigManager getConfigManager() { return config; }
    public WebServer getWebServer() { return webServer; }
    public long getUptimeSeconds() { return (System.currentTimeMillis() - startedAt) / 1000; }

    private void printBanner() {
        getLogger().info("==============================================");
        getLogger().info(" ConsoleUI (Velocity) v1.0.0 已启用");
        getLogger().info(" 群组服日志 Web 控制台: " + webServer.getUrl());
        getLogger().info(" 访问令牌: " + config.getToken());
        getLogger().info(" 管理命令: /consoleui <url|reload|token>");
        getLogger().info("==============================================");
    }
}
