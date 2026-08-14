# ConsoleUI-Velocity · 群组服日志 Web 控制台

面向 **Velocity 群组服代理** 的日志控制台插件：浏览器查看代理实时日志、跨服玩家、所有后端子服状态，并执行代理命令。

![status](https://img.shields.io/badge/Velocity-3.3%2B-blue) ![java](https://img.shields.io/badge/Java-17%2B-orange)

> 配套插件：[ConsoleUI (Paper 版)](https://github.com/CCGGX-BOT/ConsoleUI) —— 各子服独立安装，本插件负责代理层。

---

## ✨ 功能特性

- **实时代理日志**：SSE 实时推送 + 历史回看，按级别/关键字筛选，带彩色**类别徽标**（错误/警告/加入/离开/命令/系统…）
- **群组服务器视图**：显示所有后端子服的在线状态、在线人数、ping 延迟（绿点在线 / 红点离线）
- **跨服玩家**：玩家头像、Ping、**当前所在服务器**，一键踢出 / 换服
- **命令终端**：直接执行 Velocity 代理命令（如 `send`、`server`、`glist`），带历史记录与快捷命令
- **代理插件列表**：查看代理端已加载的全部插件
- **令牌鉴权**：所有 API 请求需携带令牌
- **控制台 ANSI 美化**：代理控制台输出按类别着色（可选开关）

## 📦 环境要求

- **Velocity 3.3.0+**（Java 17+）
- 构建：Maven 3.6+

## 🔨 构建

```bash
cd velocity-console-ui
mvn package
```

构建产物：`target/ConsoleUI-Velocity-1.0.0.jar`（已内嵌配置解析库，无额外依赖）

## 📥 安装

1. 把 `ConsoleUI-Velocity-1.0.0.jar` 放入 Velocity 代理的 `plugins` 文件夹
2. 重启代理（或 `/velocity reload`）
3. 控制台显示地址与令牌，浏览器打开即可：
   ```
   ConsoleUI (Velocity) v1.0.0 已启用
   群组服日志 Web 控制台: http://localhost:25567/
   访问令牌: xxxx
   ```
4. 代理控制台输入 `/consoleui`（或 `/vconsoleui`）可随时查看

## 🎮 命令

| 命令 | 说明 |
|------|------|
| `/consoleui` | 查看 Web 地址与令牌 |
| `/consoleui url` | 显示地址 |
| `/consoleui reload` | 重载配置 |
| `/consoleui token` | 重新生成令牌 |

## ⚙️ 配置 (`plugins/consoleui/config.yml`)

```yaml
web:
  host: 127.0.0.1   # 0.0.0.0 允许局域网访问 (务必设强令牌)
  port: 25567       # 与 Paper 版 25566 区分
  token: ""         # 留空自动生成

console:
  colorize: true
  history-size: 2000
  categories:       # 类别颜色
    ERROR: red
    WARN: gold
    JOIN: green
    QUIT: aqua
    CHAT: purple
    COMMAND: blue
    ...
  highlight-rules:  # 正则高亮
    - pattern: "(ERROR|SEVERE|Exception|Stacktrace)"
      color: red
      bold: true
```

## 🏗️ 群组服部署建议

```
浏览器
  │
  ▼
Velocity 代理 (ConsoleUI-Velocity :25567)  ← 代理日志/跨服玩家/子服状态
  ├── lobby 子服 (ConsoleUI-Paper :25566)  ← 各子服日志
  ├── survival 子服 (ConsoleUI-Paper :25566)
  └── minigame 子服 (ConsoleUI-Paper :25566)
```

每台服务器一个端口，浏览器分别打开即可分别管理；代理页能总览全部子服在线情况。

## 🔐 安全

- 默认只监听 `127.0.0.1`；开放局域网时务必设置强令牌并放行防火墙端口
- 令牌明文保存在 `config.yml`，泄露后用 `/consoleui token` 更换

---

> 本项目仅用于服务器管理用途，与 Mojang 无关。Minecraft 是 Mojang AB 的商标。
