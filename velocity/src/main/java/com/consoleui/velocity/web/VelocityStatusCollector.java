package com.consoleui.velocity.web;

import com.consoleui.velocity.ConsoleUIVelocityPlugin;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerPing;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * 群组服状态收集器: 汇总代理信息 / 跨服玩家 / 所有后端子服 / 内存 / 插件
 * 所有 velocity API 调用均容错
 */
public final class VelocityStatusCollector {

    private final ConsoleUIVelocityPlugin plugin;

    public VelocityStatusCollector(ConsoleUIVelocityPlugin plugin) {
        this.plugin = plugin;
    }

    public Map<String, Object> collect() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("ok", true);

        // ---- 代理信息 ----
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("name", safe(() -> plugin.getProxy().getVersion().getName()));
        server.put("version", safe(() -> plugin.getProxy().getVersion().getVersion()));
        server.put("onlineMode", safe(() -> plugin.getProxy().getConfiguration().isOnlineMode()));
        server.put("uptimeSeconds", plugin.getUptimeSeconds());
        root.put("server", server);

        // ---- 跨服玩家 ----
        Map<String, Object> players = new LinkedHashMap<>();
        players.put("online", safe(() -> plugin.getProxy().getPlayerCount()));
        players.put("max", -1);
        List<Map<String, Object>> playerList = new ArrayList<>();
        for (Player p : plugin.getProxy().getAllPlayers()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", p.getUsername());
            m.put("uuid", p.getUniqueId().toString());
            m.put("ping", safe(() -> p.getPing()));
            m.put("currentServer", p.getCurrentServer()
                    .map(sc -> sc.getServerInfo().getName()).orElse("(未连接)"));
            playerList.add(m);
        }
        players.put("list", playerList);
        root.put("players", players);

        // ---- 后端子服 (群组服核心视角) ----
        List<Map<String, Object>> servers = new ArrayList<>();
        for (RegisteredServer rs : plugin.getProxy().getAllServers()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", rs.getServerInfo().getName());
            m.put("online", safeInt(() -> rs.getPlayersConnected().size()));
            // 测延迟: ping 一次并记录耗时
            long start = System.nanoTime();
            boolean reachable;
            long pingMs;
            try {
                rs.ping().get(2, TimeUnit.SECONDS);
                reachable = true;
                pingMs = Math.max(0, (System.nanoTime() - start) / 1_000_000L);
            } catch (Exception e) {
                reachable = false;
                pingMs = -1;
            }
            m.put("reachable", reachable);
            m.put("ping", pingMs);
            servers.add(m);
        }
        root.put("servers", servers);

        // ---- 内存 ----
        Runtime rt = Runtime.getRuntime();
        Map<String, Object> memory = new LinkedHashMap<>();
        memory.put("usedMb", (rt.totalMemory() - rt.freeMemory()) / 1048576L);
        memory.put("totalMb", rt.totalMemory() / 1048576L);
        memory.put("maxMb", rt.maxMemory() / 1048576L);
        memory.put("freeMb", rt.freeMemory() / 1048576L);
        root.put("memory", memory);

        // ---- 插件 ----
        List<Map<String, Object>> plugins = new ArrayList<>();
        for (var pc : plugin.getProxy().getPluginManager().getPlugins()) {
            Map<String, Object> m = new LinkedHashMap<>();
            var d = pc.getDescription();
            m.put("id", d.getId());
            m.put("name", d.getName().orElse("?"));
            m.put("version", d.getVersion().orElse("?"));
            m.put("enabled", true);
            plugins.add(m);
        }
        root.put("plugins", plugins);

        return root;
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

    @FunctionalInterface
    interface IntSupplier {
        int getAsInt();
    }
}
