package com.consoleui.command;

import com.consoleui.ConsoleUIPlugin;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.List;

/**
 * /consoleui 管理命令
 *   /consoleui        查看信息
 *   /consoleui url    显示 Web 地址与令牌
 *   /consoleui reload 重载配置
 *   /consoleui token  重新生成令牌
 */
public final class ConsoleUICommand implements CommandExecutor, TabCompleter {

    private final ConsoleUIPlugin plugin;

    public ConsoleUICommand(ConsoleUIPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage("§a[ConsoleUI] §fWeb 控制台: §b" + plugin.getWebServer().getUrl());
            sender.sendMessage("§a[ConsoleUI] §f访问令牌: §e" + plugin.getConfigManager().getToken());
            sender.sendMessage("§7  子命令: §furl §7| §freload §7| §ftoken");
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "url" -> {
                sender.sendMessage("§a[ConsoleUI] §fWeb 控制台地址: §b" + plugin.getWebServer().getUrl());
                sender.sendMessage("§a[ConsoleUI] §f访问令牌: §e" + plugin.getConfigManager().getToken());
            }
            case "reload" -> {
                plugin.reloadAll();
                sender.sendMessage("§a[ConsoleUI] §f配置已重新加载");
            }
            case "token" -> {
                plugin.getConfigManager().regenerateToken();
                plugin.reloadAll();
                sender.sendMessage("§a[ConsoleUI] §f新令牌: §e" + plugin.getConfigManager().getToken());
            }
            default -> sender.sendMessage("§c[ConsoleUI] §f未知子命令: " + args[0]);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            return List.of("url", "reload", "token").stream()
                    .filter(s -> s.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
