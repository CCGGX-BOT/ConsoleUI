# ConsoleUI · Minecraft 服务器控制台美化插件 (Monorepo)

带 **Web 图形界面** 的 Minecraft 服务器控制台美化插件全家桶，支持 **Paper 单服** 与 **Velocity 群组服** 两种架构。

## 📦 仓库结构

| 目录 | 说明 | 端口 |
|------|------|------|
| [`paper/`](paper/) | **Paper 服务器版**：日志分类着色 + Web 控制台 (TPS/内存图表、玩家/插件管理) | `25566` |
| [`velocity/`](velocity/) | **Velocity 代理版**：群组服日志 + 全部后端子服状态 + 跨服玩家管理 | `25567` |

## ✨ 核心特性

### 🎨 日志分类着色 (两个版本都有)
不同种类的记录各配一色，一眼可辨：

| 类别 | 颜色 | 类别 | 颜色 |
|------|------|------|------|
| 错误 | 🔴 红 | 聊天 | 🟣 紫 |
| 警告 | 🟡 金 | 命令 | 🔵 蓝 |
| 加入 | 🟢 绿 | 死亡 | 亮红 |
| 离开 | 青 | 成就 | 亮黄 |
| 存档 | 亮绿 | 系统 | 灰 |

服务器控制台输出 ANSI 彩色，Web 控制台显示彩色类别徽标，规则全部可配置。

### 🖥️ Web 控制台
- 实时日志流 (SSE) + 历史回看，级别/关键字筛选，暂停滚动
- 命令终端（历史记录、快捷命令）
- **Paper 版**：TPS/MSPT/内存实时图表、玩家踢出/封禁/OP、插件启停
- **Velocity 版**：所有后端子服在线状态与延迟、跨服玩家换服/踢出
- 令牌鉴权 + 主题/字号/字体自定义

## 🔨 构建

```bash
# Paper 版
cd paper && mvn package          # 产物: paper/target/ConsoleUI-1.0.0.jar

# Velocity 版
cd velocity && mvn package       # 产物: velocity/target/ConsoleUI-Velocity-1.0.0.jar
```

## 📥 安装

- **Paper 版**：放入子服 `plugins/` 目录重启
- **Velocity 版**：放入代理 `plugins/` 目录重启

浏览器打开控制台打印的地址（本机 `http://localhost:25566/` 或 `:25567`），输入令牌即可。

详细文档见各子目录 `README.md`。

## 🏗️ 群组服部署建议

```
浏览器
  │
  ▼
Velocity 代理 (ConsoleUI-Velocity :25567)  ← 代理日志/跨服玩家/子服状态
  ├── lobby 子服 (ConsoleUI-Paper :25566)
  ├── survival 子服 (ConsoleUI-Paper :25566)
  └── minigame 子服 (ConsoleUI-Paper :25566)
```

## 🔐 安全

- 默认只监听 `127.0.0.1`；开放局域网访问时务必设置强令牌并放行防火墙端口
- 令牌明文保存在各自 `config.yml`，泄露后用 `/consoleui token` 更换

## 🧩 技术栈

Java 17 · Paper API / Velocity API · Log4j2 动态注入 · JDK 内置 HttpServer · SSE · Gson · 原生 JS 前端（无框架）

---

> 本项目仅用于服务器管理用途，与 Mojang 无关。Minecraft 是 Mojang AB 的商标。
