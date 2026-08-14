package com.consoleui.velocity.log;

/** 日志类别: 用于给不同类型的日志分配不同的辨识色 */
public enum LogCategory {
    ERROR("错误"),
    WARN("警告"),
    JOIN("加入"),
    QUIT("离开"),
    CHAT("聊天"),
    COMMAND("命令"),
    DEATH("死亡"),
    ACHIEVE("成就"),
    SAVE("存档"),
    SYSTEM("系统"),
    INFO("信息");

    private final String label;

    LogCategory(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
