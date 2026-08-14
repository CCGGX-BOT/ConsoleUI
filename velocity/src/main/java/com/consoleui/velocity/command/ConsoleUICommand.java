package com.consoleui.velocity.command;

import com.consoleui.velocity.ConsoleUIVelocityPlugin;
import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

import java.util.List;

/**
 * /consoleui 管理命令 (Velocity 版)
 *   /consoleui        查看信息
 *   /consoleui url    显示 Web 地址与令牌
 *   /consoleui reload 重载配置
 *   /consoleui token  重新生成令牌
 */
public final class ConsoleUICommand implements SimpleCommand {

    private final ConsoleUIVelocityPlugin plugin;

    public ConsoleUICommand(ConsoleUIVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void execute(SimpleCommand.Invocation invocation) {
        CommandSource source = invocation.source();
        String[] args = invocation.arguments();

        if (args.length == 0) {
            source.sendMessage(Component.text("[ConsoleUI] ", NamedTextColor.GREEN)
                    .append(Component.text("Web 控制台: ", NamedTextColor.WHITE))
                    .append(Component.text(plugin.getWebServer().getUrl(), NamedTextColor.AQUA)));
            source.sendMessage(Component.text("[ConsoleUI] ", NamedTextColor.GREEN)
                    .append(Component.text("访问令牌: ", NamedTextColor.WHITE))
                    .append(Component.text(plugin.getConfigManager().getToken(), NamedTextColor.YELLOW)));
            source.sendMessage(Component.text("  子命令: url | reload | token", NamedTextColor.GRAY));
            return;
        }
        switch (args[0].toLowerCase()) {
            case "url" -> {
                source.sendMessage(Component.text("[ConsoleUI] ", NamedTextColor.GREEN)
                        .append(Component.text("Web 控制台地址: ", NamedTextColor.WHITE))
                        .append(Component.text(plugin.getWebServer().getUrl(), NamedTextColor.AQUA)));
                source.sendMessage(Component.text("[ConsoleUI] ", NamedTextColor.GREEN)
                        .append(Component.text("访问令牌: ", NamedTextColor.WHITE))
                        .append(Component.text(plugin.getConfigManager().getToken(), NamedTextColor.YELLOW)));
            }
            case "reload" -> {
                plugin.reloadAll();
                source.sendMessage(Component.text("[ConsoleUI] 配置已重新加载", NamedTextColor.GREEN));
            }
            case "token" -> {
                plugin.getConfigManager().regenerateToken();
                plugin.reloadAll();
                source.sendMessage(Component.text("[ConsoleUI] 新令牌: ", NamedTextColor.GREEN)
                        .append(Component.text(plugin.getConfigManager().getToken(), NamedTextColor.YELLOW)));
            }
            default -> source.sendMessage(Component.text("[ConsoleUI] 未知子命令: " + args[0], NamedTextColor.RED));
        }
    }

    @Override
    public List<String> suggest(SimpleCommand.Invocation invocation) {
        String[] args = invocation.arguments();
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            return List.of("url", "reload", "token").stream()
                    .filter(s -> s.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
