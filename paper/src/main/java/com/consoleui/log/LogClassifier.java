package com.consoleui.log;

import java.util.regex.Pattern;

/**
 * 日志分类器: 根据日志级别、来源与消息内容, 把日志归入高辨识度的类别
 * (服务端日志为英文, 特征匹配基于英文原文)
 */
public final class LogClassifier {

    private static final Pattern CHAT_BRACKET = Pattern.compile("^<[A-Za-z0-9_]{1,16}>\\s");
    private static final Pattern CHAT_PREFIX = Pattern.compile("^\\[?\\w+\\]?\\s*[A-Za-z0-9_]{1,16}:\\s");
    private static final Pattern COMMAND = Pattern.compile("(?i)issued server command:?\\s*/?[a-z0-9_]+");
    private static final Pattern DEATH = Pattern.compile("(?i)(was slain by|was shot by|was killed by|was blown up by"
            + "|was pricked to death|was squashed by|was poked to death|was knocked into the void"
            + "|was fireballed by|was struck by lightning|was burnt to a crisp|was burned to death"
            + "|went up in flames|hit the ground too hard|fell from a high place|fell off a ladder"
            + "|fell out of the world|drowned|suffocated in a wall|suffocated|withered away"
            + "|was impaled by|experienced kinetic energy|died|blew up|starved to death)");
    private static final Pattern ACHIEVE = Pattern.compile("(?i)(has made the advancement|has reached the goal"
            + "|has completed the challenge|has earned the achievement|has completed the advancement)");
    private static final Pattern JOIN = Pattern.compile("(?i)joined the game");
    private static final Pattern QUIT = Pattern.compile("(?i)(left the game|lost connection:|disconnected)");
    private static final Pattern SAVE = Pattern.compile("(?i)(saved the game|saving (chunks|players|world|the world)"
            + "|flushing chunk saves|saving worlds|unloading world)");
    private static final Pattern SYSTEM = Pattern.compile("(?i)(starting minecraft server|preparing level"
            + "|done \\(|stopping server|closing server|shutting down|server thread|starting server"
            + "|stopping the server|initializing|loading properties|enabling|disabling)");

    private LogClassifier() {
    }

    /**
     * 分类一条日志
     *
     * @param logger  日志来源
     * @param message 消息内容
     * @param level   日志级别 (INFO/WARN/ERROR/...)
     */
    public static LogCategory classify(String logger, String message, String level) {
        String lvl = level == null ? "" : level.toUpperCase();
        // 错误与警告优先于内容特征
        if (lvl.equals("FATAL") || lvl.equals("ERROR") || lvl.equals("SEVERE")) return LogCategory.ERROR;
        if (lvl.equals("WARN") || lvl.equals("WARNING")) return LogCategory.WARN;

        String m = message == null ? "" : message;
        if (m.isEmpty()) return LogCategory.INFO;

        // 玩家聊天: <Steve> hi 或 [notch] Steve: hi
        if (CHAT_BRACKET.matcher(m).find() || CHAT_PREFIX.matcher(m).find()) return LogCategory.CHAT;
        // 玩家执行命令
        if (COMMAND.matcher(m).find()) return LogCategory.COMMAND;
        // 死亡与伤害
        if (DEATH.matcher(m).find()) return LogCategory.DEATH;
        // 成就
        if (ACHIEVE.matcher(m).find()) return LogCategory.ACHIEVE;
        // 进出服务器
        if (JOIN.matcher(m).find()) return LogCategory.JOIN;
        if (QUIT.matcher(m).find()) return LogCategory.QUIT;
        // 存档
        if (SAVE.matcher(m).find()) return LogCategory.SAVE;
        // 生命周期
        if (SYSTEM.matcher(m).find()) return LogCategory.SYSTEM;

        return LogCategory.INFO;
    }
}
