package com.consoleui.config;

import com.consoleui.ConsoleUIPlugin;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 配置管理: 读取 config.yml, 首次启动自动生成访问令牌
 */
public final class ConfigManager {

    private final ConsoleUIPlugin plugin;
    private FileConfiguration config;

    public ConfigManager(ConsoleUIPlugin plugin) {
        this.plugin = plugin;
        load();
    }

    public void load() {
        this.config = plugin.getConfig();
        // 令牌为空时自动生成并保存
        if (config.getString("web.token", "").isEmpty()) {
            config.set("web.token", UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            plugin.saveConfig();
        }
    }

    public void reload() {
        plugin.reloadConfig();
        load();
    }

    public void regenerateToken() {
        config.set("web.token", UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        plugin.saveConfig();
    }

    public String getHost() {
        return config.getString("web.host", "127.0.0.1");
    }

    public int getPort() {
        return config.getInt("web.port", 25566);
    }

    public String getToken() {
        return config.getString("web.token", "");
    }

    public boolean colorizeEnabled() {
        return config.getBoolean("console.colorize", true);
    }

    public int getHistorySize() {
        return Math.max(100, config.getInt("console.history-size", 2000));
    }

    /** 解析高亮规则 */
    public List<HighlightRule> getHighlightRules() {
        List<HighlightRule> rules = new ArrayList<>();
        for (Map<?, ?> raw : config.getMapList("console.highlight-rules")) {
            Object pattern = raw.get("pattern");
            Object color = raw.get("color");
            if (pattern == null || color == null) continue;
            try {
                Object boldRaw = raw.get("bold");
                boolean bold = boldRaw != null && Boolean.parseBoolean(String.valueOf(boldRaw));
                rules.add(new HighlightRule(Pattern.compile(String.valueOf(pattern)), String.valueOf(color), bold));
            } catch (PatternSyntaxException e) {
                plugin.getLogger().warning("高亮规则正则无效, 已跳过: " + pattern);
            }
        }
        return rules;
    }

    /** 解析级别默认颜色 */
    public Map<String, String> getLevelColors() {
        Map<String, String> map = new LinkedHashMap<>();
        if (config.getConfigurationSection("console.level-colors") == null) return map;
        for (String key : config.getConfigurationSection("console.level-colors").getKeys(false)) {
            map.put(key, config.getString("console.level-colors." + key));
        }
        return map;
    }

    /** 解析日志类别颜色 (加入/离开/聊天/命令/死亡... 各配一色, 提升辨识度) */
    public Map<String, String> getCategoryColors() {
        Map<String, String> map = new LinkedHashMap<>();
        if (config.getConfigurationSection("console.categories") == null) return map;
        for (String key : config.getConfigurationSection("console.categories").getKeys(false)) {
            map.put(key, config.getString("console.categories." + key));
        }
        return map;
    }
}
