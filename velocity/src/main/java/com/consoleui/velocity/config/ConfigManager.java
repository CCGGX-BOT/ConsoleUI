package com.consoleui.velocity.config;

import com.consoleui.velocity.ConsoleUIVelocityPlugin;
import org.yaml.snakeyaml.Yaml;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 配置管理 (Velocity 版): 读取 plugins/consoleui/config.yml
 * 首次启动自动从插件包复制配置并生成访问令牌
 */
public final class ConfigManager {

    private final ConsoleUIVelocityPlugin plugin;
    private final Path configFile;
    private Map<String, Object> root = new HashMap<>();

    public ConfigManager(ConsoleUIVelocityPlugin plugin) {
        this.plugin = plugin;
        this.configFile = plugin.getDataDirectory().resolve("config.yml");
        load();
    }

    @SuppressWarnings("unchecked")
    public void load() {
        try {
            if (!Files.exists(configFile)) {
                Files.createDirectories(configFile.getParent());
                try (InputStream in = getClass().getResourceAsStream("/config.yml");
                     OutputStream out = Files.newOutputStream(configFile)) {
                    if (in != null) in.transferTo(out);
                }
            }
            try (InputStream in = Files.newInputStream(configFile)) {
                Object o = new Yaml().load(in);
                if (o instanceof Map) {
                    root = (Map<String, Object>) o;
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warn("读取配置文件失败: " + e.getMessage());
        }
        // 令牌为空时自动生成
        if (getString("web.token", "").isEmpty()) {
            set("web.token", UUID.randomUUID().toString().replace("-", "").substring(0, 16));
            save();
        }
    }

    public void reload() {
        load();
    }

    public void regenerateToken() {
        set("web.token", UUID.randomUUID().toString().replace("-", "").substring(0, 16));
        save();
    }

    @SuppressWarnings("unchecked")
    public void set(String path, Object value) {
        String[] parts = path.split("\\.");
        Map<String, Object> cur = root;
        for (int i = 0; i < parts.length - 1; i++) {
            Object next = cur.get(parts[i]);
            if (!(next instanceof Map)) {
                next = new LinkedHashMap<String, Object>();
                cur.put(parts[i], next);
            }
            cur = (Map<String, Object>) next;
        }
        cur.put(parts[parts.length - 1], value);
    }

    public void save() {
        try {
            Yaml yaml = new Yaml();
            try (OutputStream out = Files.newOutputStream(configFile)) {
                yaml.dump(root, new java.io.OutputStreamWriter(out, java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception e) {
            plugin.getLogger().warn("保存配置文件失败: " + e.getMessage());
        }
    }

    // ---------- 读取辅助 ----------

    @SuppressWarnings("unchecked")
    private Object get(String path) {
        Object cur = root;
        for (String part : path.split("\\.")) {
            if (!(cur instanceof Map)) return null;
            cur = ((Map<String, Object>) cur).get(part);
            if (cur == null) return null;
        }
        return cur;
    }

    public String getString(String path, String def) {
        Object v = get(path);
        return v == null ? def : String.valueOf(v);
    }

    public int getInt(String path, int def) {
        Object v = get(path);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v != null) {
            try {
                return Integer.parseInt(String.valueOf(v));
            } catch (NumberFormatException ignored) {
            }
        }
        return def;
    }

    public boolean getBoolean(String path, boolean def) {
        Object v = get(path);
        if (v instanceof Boolean) return (Boolean) v;
        if (v != null) return Boolean.parseBoolean(String.valueOf(v));
        return def;
    }

    @SuppressWarnings("unchecked")
    public Map<String, String> getStringMap(String path) {
        Map<String, String> map = new LinkedHashMap<>();
        Object v = get(path);
        if (v instanceof Map) {
            for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                map.put(e.getKey(), String.valueOf(e.getValue()));
            }
        }
        return map;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> getMapList(String path) {
        List<Map<String, Object>> list = new ArrayList<>();
        Object v = get(path);
        if (v instanceof List) {
            for (Object item : (List<Object>) v) {
                if (item instanceof Map) {
                    list.add((Map<String, Object>) item);
                }
            }
        }
        return list;
    }

    // ---------- 业务取值 ----------

    public String getHost() { return getString("web.host", "127.0.0.1"); }
    public int getPort() { return getInt("web.port", 25567); }
    public String getToken() { return getString("web.token", ""); }
    public boolean colorizeEnabled() { return getBoolean("console.colorize", true); }
    public int getHistorySize() { return Math.max(100, getInt("console.history-size", 2000)); }

    public List<HighlightRule> getHighlightRules() {
        List<HighlightRule> rules = new ArrayList<>();
        for (Map<String, Object> raw : getMapList("console.highlight-rules")) {
            Object pattern = raw.get("pattern");
            Object color = raw.get("color");
            if (pattern == null || color == null) continue;
            try {
                Object boldRaw = raw.get("bold");
                boolean bold = boldRaw != null && Boolean.parseBoolean(String.valueOf(boldRaw));
                rules.add(new HighlightRule(Pattern.compile(String.valueOf(pattern)), String.valueOf(color), bold));
            } catch (PatternSyntaxException e) {
                plugin.getLogger().warn("高亮规则正则无效, 已跳过: " + pattern);
            }
        }
        return rules;
    }

    public Map<String, String> getCategoryColors() {
        return getStringMap("console.categories");
    }

    public Map<String, String> getLevelColors() {
        return getStringMap("console.level-colors");
    }
}
