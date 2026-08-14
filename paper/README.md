# ConsoleUI · Paper 服务器控制台美化插件

一个带 **Web 图形界面** 的 Paper 服务器控制台美化插件。在浏览器里就能查看实时日志、执行命令、监控 TPS/内存、管理玩家与插件，同时让服务器控制台输出带颜色的高亮日志。

![status](https://img.shields.io/badge/Paper-1.20%2B-blue) ![java](https://img.shields.io/badge/Java-17%2B-orange) ![license](https://img.shields.io/badge/license-MIT-green)

---

## ✨ 功能特性

### 🎨 控制台美化 (Log4j2 集成)
- **日志分类着色**：不同种类的记录各配一色，一眼可辨——
  `错误`红 / `警告`金 / `加入`绿 / `离开`青 / `聊天`紫 / `命令`蓝 / `死亡`亮红 / `成就`亮黄 / `存档`亮绿 / `系统`灰
- 正则高亮规则：错误堆栈标红加粗等，规则全部可在 `config.yml` 自定义
- 动态注入 Log4j2，不破坏原控制台 (TerminalConsoleAppender)，卸载插件自动还原
- Web 控制台日志同样带彩色类别徽标

### 🖥️ Web 控制台 (零第三方依赖)
- 基于 JDK 内置 `HttpServer` + SSE 实时推送，插件内嵌服务器，无需额外安装任何东西
- **实时日志流**：关键字筛选、级别筛选、暂停滚动、一键清空
- **命令终端**：带历史记录 (↑/↓ 翻历史)、快捷命令按钮 (玩家列表/插件列表/TPS/保存世界)
- **状态监控**：TPS(1/5/15 分钟)、MSPT、内存实时折线图、世界列表
- **玩家管理**：皮肤头像、Ping、生命值，一键 **踢出 / 封禁 / OP / DeOP**
- **插件管理**：查看全部插件状态，一键启用 / 禁用 (Paper `/paper plugin`)
- **令牌鉴权**：所有 API 请求需携带令牌，防止未授权访问
- **界面自定义**：主题色、日志字号、终端字体 (存于 localStorage)

---

## 📦 环境要求

| 项目 | 要求 |
|------|------|
| 服务端 | **Paper 1.20+** (含 1.21.x) |
| Java | 17 或更高 |
| 构建工具 | Maven 3.6+ (仅构建时需要) |

> 依赖 Paper 专有 API (`getTPS` / `getAverageTickTime` / `getMotd` 等)，不支持 Spigot/原版服务端。

---

## 🔨 构建

```bash
cd paper-console-ui
mvn package          # 或直接双击 build.bat
```

构建产物：`target/ConsoleUI-1.0.0.jar`

## 📥 安装

1. 把 `ConsoleUI-1.0.0.jar` 放入服务器的 `plugins` 文件夹
2. 重启服务器
3. 控制台会显示 Web 地址和访问令牌，例如：
   ```
   [ConsoleUI] Web 控制台: http://localhost:25566/
   [ConsoleUI] 访问令牌: 4f8a2b9c1d3e5f7a
   ```
4. 浏览器打开该地址，输入令牌即可使用

---

## 🎮 游戏内命令

| 命令 | 说明 | 权限 |
|------|------|------|
| `/consoleui` | 查看 Web 地址与令牌 | `consoleui.admin` (默认 OP) |
| `/consoleui url` | 显示地址与令牌 | 同上 |
| `/consoleui reload` | 重载配置 (热生效) | 同上 |
| `/consoleui token` | 重新生成访问令牌 | 同上 |

---

## ⚙️ 配置说明 (`plugins/ConsoleUI/config.yml`)

```yaml
web:
  host: 127.0.0.1      # 127.0.0.1 仅本机; 0.0.0.0 允许局域网访问
  port: 25566          # Web UI 端口
  token: ""            # 留空则首次启动自动生成

console:
  colorize: true       # 控制台 ANSI 彩色美化开关
  history-size: 2000   # 内存保留日志条数
  level-colors:        # 级别默认颜色
    ERROR: red
    WARN: gold
    INFO: white
    DEBUG: gray
  highlight-rules:     # 正则高亮 (顺序匹配, 支持 bold)
    - pattern: "(ERROR|SEVERE|Exception|Stacktrace)"
      color: red
      bold: true
    - pattern: "joined the game"
      color: green
```

可用颜色：`black red green gold yellow blue purple magenta aqua cyan white gray` 以及 `light-*` 亮色系。

---

## 🔐 安全建议

- **默认绑定 `127.0.0.1`**，仅本机可访问，最安全
- 需要局域网访问时改为 `0.0.0.0`，**务必设置强令牌**，并在系统防火墙放行对应端口
- 令牌是明文保存在 `config.yml` 中的，请勿把配置文件发给他人
- 令牌泄露后可用 `/consoleui token` 立即更换

---

## 📡 HTTP API (供高级用户/二次开发)

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/api/status` | 服务器状态 (TPS/内存/玩家/世界/插件) |
| GET | `/api/logs?since=序号&limit=条数` | 历史日志 |
| GET | `/api/logs/stream?token=xxx` | SSE 实时日志流 |
| POST | `/api/command` | 执行控制台命令, body: `{"command":"say hi"}` |

鉴权方式：请求头 `Authorization: Bearer <token>`，或 URL 参数 `?token=<token>`。

---

## 🗂️ 项目结构

```
paper-console-ui/
├── pom.xml                          # Maven 配置 (Paper API 1.20.4)
├── build.bat                        # Windows 一键构建脚本
└── src/main/
    ├── java/com/consoleui/
    │   ├── ConsoleUIPlugin.java     # 主类
    │   ├── config/                  # 配置管理 + 高亮规则
    │   ├── log/                     # Log4j2 采集/着色/美化器
    │   ├── web/                     # HTTP 服务器 + 状态收集
    │   └── command/                 # /consoleui 命令
    └── resources/
        ├── plugin.yml
        ├── config.yml
        └── web/                     # 前端 (HTML/CSS/JS, 无框架)
```

## 🧩 技术栈

- **后端**：Java 17 · Paper API · Log4j2 (RewritePolicy/Appender) · JDK 内置 HttpServer · SSE · Gson
- **前端**：原生 HTML/CSS/JS · Canvas 折线图 · EventSource · 无任何外部 CDN 依赖

## ❓ 常见问题

**Q: 浏览器打不开 UI？**
A: 确认端口未被占用 (可在控制台看启动日志)；若改了 `host: 0.0.0.0` 还需放行防火墙端口。

**Q: 局域网手机/平板访问很卡？**
A: 实时日志流 + 2 秒一次状态轮询，局域网内完全没问题；外网访问建议加反向代理并启用 HTTPS。

**Q: 控制台颜色没生效？**
A: 检查 `console.colorize` 是否开启；部分面板 (如某些托管商) 的日志重定向会剥掉 ANSI 颜色，这是面板的限制，Web UI 不受影响。

**Q: 提示端口被占用？**
A: 修改 `config.yml` 的 `web.port` 后执行 `/consoleui reload`。

**Q: 支持 1.21 吗？**
A: 支持。插件使用 1.20.4 API 编译，向后兼容 1.21.x。

---

> 本项目仅用于服务器管理用途，与 Mojang 无关。Minecraft 是 Mojang AB 的商标。
