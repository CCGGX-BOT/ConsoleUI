package com.consoleui.web;

import com.consoleui.ConsoleUIPlugin;
import com.consoleui.config.ConfigManager;
import com.consoleui.log.LogEntry;
import com.consoleui.log.LogStore;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 嵌入式 Web 服务器 (JDK 自带 HttpServer, 零第三方依赖)
 * <p>
 * 路由:
 *  GET  /                  -> Web UI (index.html)
 *  GET  /style.css 等静态资源
 *  GET  /api/status        -> 服务器状态 JSON
 *  GET  /api/logs          -> 历史日志 (since=序号&limit=条数)
 *  GET  /api/logs/stream   -> SSE 实时日志流
 *  POST /api/command       -> 执行控制台命令 {"command":"..."}
 */
public final class WebServer {

    private final ConsoleUIPlugin plugin;
    private final ConfigManager config;
    private final LogStore logStore;
    private final Gson gson = new Gson();

    private final Map<String, byte[]> staticFiles = new HashMap<>();
    private final Map<String, String> contentTypes = new HashMap<>();
    private final List<HttpExchange> sseClients = new CopyOnWriteArrayList<>();

    private HttpServer server;
    private boolean running;

    public WebServer(ConsoleUIPlugin plugin, ConfigManager config, LogStore logStore) {
        this.plugin = plugin;
        this.config = config;
        this.logStore = logStore;
        loadStatic();
    }

    private void loadStatic() {
        contentTypes.put("/index.html", "text/html; charset=utf-8");
        contentTypes.put("/style.css", "text/css; charset=utf-8");
        contentTypes.put("/app.js", "application/javascript; charset=utf-8");
        contentTypes.put("/favicon.svg", "image/svg+xml");
        load("/web/index.html", "/index.html");
        load("/web/style.css", "/style.css");
        load("/web/app.js", "/app.js");
        load("/web/favicon.svg", "/favicon.svg");
    }

    private void load(String resource, String path) {
        try (InputStream in = getClass().getResourceAsStream(resource)) {
            if (in != null) {
                staticFiles.put(path, in.readAllBytes());
            }
        } catch (IOException ignored) {
        }
    }

    public void start() {
        if (running) return;
        try {
            server = HttpServer.create(new InetSocketAddress(config.getHost(), config.getPort()), 0);
            server.createContext("/", this::handle);
            server.setExecutor(Executors.newCachedThreadPool());
            server.start();
            running = true;
            if (!isLoopback(config.getHost())) {
                plugin.getLogger().warning("Web UI 监听在 " + config.getHost()
                        + ", 局域网内任何人都可访问, 请务必设置强令牌!");
            }
        } catch (IOException e) {
            plugin.getLogger().severe("Web UI 启动失败: " + e.getMessage());
        }
    }

    public void stop() {
        if (!running) return;
        for (HttpExchange ex : sseClients) {
            try {
                ex.close();
            } catch (Exception ignored) {
            }
        }
        sseClients.clear();
        server.stop(0);
        running = false;
        server = null;
    }

    public void restart() {
        stop();
        start();
    }

    /** 对外展示的访问地址 */
    public String getUrl() {
        String host = config.getHost();
        if (isLoopback(host)) {
            return "http://localhost:" + config.getPort() + "/";
        }
        if ("0.0.0.0".equals(host)) {
            return "http://" + lanIp() + ":" + config.getPort() + "/";
        }
        return "http://" + host + ":" + config.getPort() + "/";
    }

    private boolean isLoopback(String host) {
        return "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host) || "::1".equals(host);
    }

    /** 探测局域网 IPv4 地址 (仅用于展示) */
    private String lanIp() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (a instanceof java.net.Inet4Address && !a.isLoopbackAddress()) {
                        return a.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "127.0.0.1";
    }

    private void handle(HttpExchange ex) throws IOException {
        boolean sse = false;
        try {
            String path = ex.getRequestURI().getPath();

            // 静态资源
            if (path.equals("/") || path.endsWith(".html") || path.endsWith(".css")
                    || path.endsWith(".js") || path.equals("/favicon.svg")) {
                serveStatic(ex, path);
                return;
            }

            if (path.startsWith("/api/")) {
                if (!authorized(ex)) {
                    sendJson(ex, 401, "{\"ok\":false,\"error\":\"unauthorized\"}");
                    return;
                }
                if (path.equals("/api/status")) {
                    sendJson(ex, 200, gson.toJson(new StatusCollector(plugin).collect()));
                } else if (path.equals("/api/logs")) {
                    handleLogs(ex);
                } else if (path.equals("/api/logs/stream")) {
                    handleStream(ex);
                    sse = true; // 流式连接由子线程管理, 不在此关闭
                } else if (path.equals("/api/command")) {
                    handleCommand(ex);
                } else {
                    sendJson(ex, 404, "{\"ok\":false,\"error\":\"not found\"}");
                }
                return;
            }

            sendJson(ex, 404, "{\"ok\":false,\"error\":\"not found\"}");
        } catch (Exception e) {
            plugin.getLogger().warning("Web 请求处理出错: " + e);
            try {
                sendJson(ex, 500, "{\"ok\":false,\"error\":\"internal error\"}");
            } catch (Exception ignored) {
            }
        } finally {
            if (!sse) {
                ex.close();
            }
        }
    }

    // ---------- 路由实现 ----------

    private void serveStatic(HttpExchange ex, String path) throws IOException {
        String key = path.equals("/") ? "/index.html" : path;
        byte[] data = staticFiles.get(key);
        if (data == null) {
            sendJson(ex, 404, "{\"ok\":false,\"error\":\"not found\"}");
            return;
        }
        ex.getResponseHeaders().set("Content-Type", contentTypes.getOrDefault(key, "application/octet-stream"));
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, data.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(data);
        }
    }

    private void handleLogs(HttpExchange ex) throws IOException {
        String query = ex.getRequestURI().getQuery();
        long since = parseLong(query, "since", 0);
        int limit = (int) parseLong(query, "limit", 500);
        limit = Math.max(1, Math.min(limit, 5000));
        List<LogEntry> logs = logStore.since(since, limit);
        String json = gson.toJson(Map.of("seq", logStore.lastSeq(), "logs", logs));
        sendJson(ex, 200, json);
    }

    /** SSE 实时日志流 */
    private void handleStream(HttpExchange ex) throws IOException {
        ex.getResponseHeaders().set("Content-Type", "text/event-stream; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.getResponseHeaders().set("Connection", "keep-alive");
        ex.sendResponseHeaders(200, 0);
        sseClients.add(ex);

        OutputStream out = ex.getResponseBody();
        out.write("retry: 3000\n\n".getBytes(StandardCharsets.UTF_8));
        out.flush();

        LogStore.Subscriber sub = logStore.subscribe();
        Thread t = new Thread(() -> {
            try {
                while (!Thread.currentThread().isInterrupted()) {
                    LogEntry entry = sub.poll(15, TimeUnit.SECONDS);
                    if (entry != null) {
                        String json = gson.toJson(entry);
                        out.write(("data: " + json + "\n\n").getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    } else {
                        // 心跳, 保持连接活跃
                        out.write(": ping\n\n".getBytes(StandardCharsets.UTF_8));
                        out.flush();
                    }
                }
            } catch (IOException e) {
                // 客户端断开, 正常结束
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                logStore.unsubscribe(sub);
                sseClients.remove(ex);
                try {
                    ex.close();
                } catch (Exception ignored) {
                }
            }
        }, "ConsoleUI-SSE");
        t.setDaemon(true);
        t.start();
    }

    private void handleCommand(HttpExchange ex) throws IOException {
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod())) {
            sendJson(ex, 405, "{\"ok\":false,\"error\":\"method not allowed\"}");
            return;
        }
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String cmd;
        try {
            JsonObject obj = JsonParser.parseString(body).getAsJsonObject();
            cmd = obj.get("command").getAsString();
        } catch (Exception e) {
            sendJson(ex, 400, "{\"ok\":false,\"error\":\"invalid json\"}");
            return;
        }
        if (cmd == null || cmd.isBlank()) {
            sendJson(ex, 400, "{\"ok\":false,\"error\":\"empty command\"}");
            return;
        }
        // 必须在主线程调度, 否则可能被插件跳过 (isPrimaryThread 检查)
        final String finalCmd = cmd;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            try {
                plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), finalCmd);
            } catch (Throwable t) {
                plugin.getLogger().warning("执行控制台命令失败: " + finalCmd + " -> " + t);
            }
        });
        sendJson(ex, 200, "{\"ok\":true}");
    }

    // ---------- 工具 ----------

    private boolean authorized(HttpExchange ex) {
        String token = config.getToken();
        if (token == null || token.isEmpty()) return true;
        String query = ex.getRequestURI().getQuery();
        if (query != null && query.contains("token=" + token)) return true;
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        return auth != null && auth.startsWith("Bearer ") && auth.substring(7).equals(token);
    }

    private long parseLong(String query, String key, long def) {
        if (query == null) return def;
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) {
                try {
                    return Long.parseLong(kv[1]);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return def;
    }

    private void sendJson(HttpExchange ex, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
