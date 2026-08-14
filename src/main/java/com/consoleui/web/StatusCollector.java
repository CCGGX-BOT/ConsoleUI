package com.consoleui.web;

import com.consoleui.ConsoleUIPlugin;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.IntSupplier;

/**
 * 服务器状态收集器: 汇总 TPS / 内存 / 玩家 / 世界 / 插件等信息供 Web UI 展示
 * Paper 专有方法 (getTPS 等) 全部做了容错, 缺失时返回 null
 */
public final class StatusCollector {

    private final ConsoleUIPlugin plugin;

    public StatusCollector(ConsoleUIPlugin plugin) {
        this.plugin = plugin;
    }

    public Map<String, Object> collect() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("ok", true);

        // ---- 服务器信息 ----
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("name", safe(() -> Bukkit.getServer().getName()));
        server.put("version", safe(() -> Bukkit.getVersion()));
        server.put("bukkitVersion", safe(() -> Bukkit.getBukkitVersion()));
        // getMotd 已标记弃用但运行时完全正常, 无替代 API
        @SuppressWarnings("deprecation")
        String motd = safe(() -> Bukkit.getMotd());
        server.put("motd", stripColor(motd));
        server.put("onlineMode", safe(() -> Bukkit.getOnlineMode()));
        server.put("maxPlayers", safe(() -> Bukkit.getMaxPlayers()));
        server.put("whitelist", safe(() -> Bukkit.hasWhitelist()));
        server.put("uptimeSeconds", plugin.getUptimeSeconds());
        root.put("server", server);

        // ---- TPS / MSPT ----
        root.put("tps", safe(() -> Bukkit.getTPS()));
        root.put("mspt", safe(() -> Math.round(Bukkit.getAverageTickTime() * 10.0) / 10.0));

        // ---- 内存 ----
        Runtime rt = Runtime.getRuntime();
        Map<String, Object> memory = new LinkedHashMap<>();
        memory.put("usedMb", (rt.totalMemory() - rt.freeMemory()) / 1048576L);
        memory.put("totalMb", rt.totalMemory() / 1048576L);
        memory.put("maxMb", rt.maxMemory() / 1048576L);
        memory.put("freeMb", rt.freeMemory() / 1048576L);
        root.put("memory", memory);

        // ---- 玩家 ----
        Map<String, Object> players = new LinkedHashMap<>();
        List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());
        players.put("online", online.size());
        players.put("max", safe(() -> Bukkit.getMaxPlayers()));
        List<Map<String, Object>> playerList = new ArrayList<>();
        for (Player p : online) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getName());
            m.put("uuid", p.getUniqueId().toString());
            m.put("ping", safeInt(p::getPing));
            m.put("health", Math.round(p.getHealth() * 10.0) / 10.0);
            m.put("gamemode", p.getGameMode().name());
            m.put("world", p.getWorld().getName());
            playerList.add(m);
        }
        players.put("list", playerList);
        root.put("players", players);

        // ---- 世界 ----
        List<Map<String, Object>> worlds = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", w.getName());
            m.put("players", w.getPlayers().size());
            m.put("entities", w.getEntityCount());
            m.put("chunks", w.getLoadedChunks().length);
            m.put("time", w.getTime());
            worlds.add(m);
        }
        root.put("worlds", worlds);

        // ---- 插件 ----
        List<Map<String, Object>> plugins = new ArrayList<>();
        for (var p : Bukkit.getPluginManager().getPlugins()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getName());
            m.put("version", p.getPluginMeta() == null ? "?" : p.getPluginMeta().getVersion());
            m.put("enabled", p.isEnabled());
            plugins.add(m);
        }
        root.put("plugins", plugins);

        return root;
    }

    private static String stripColor(String s) {
        return s == null ? "" : s.replaceAll("§.", "");
    }

    private static <T> T safe(Supplier<T> s) {
        try {
            return s.get();
        } catch (Throwable t) {
            return null;
        }
    }

    private static int safeInt(IntSupplier s) {
        try {
            return s.getAsInt();
        } catch (Throwable t) {
            return 0;
        }
    }
}
