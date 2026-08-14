package com.consoleui.log;

/** 一条日志记录 */
public final class LogEntry {

    private final long seq;      // 全局递增序号, 用于增量拉取
    private final long time;     // 时间戳 (毫秒)
    private final String level;  // 日志级别 (INFO/WARN/ERROR/...)
    private final String logger; // 日志来源
    private final String message;// 消息内容

    public LogEntry(long seq, long time, String level, String logger, String message) {
        this.seq = seq;
        this.time = time;
        this.level = level;
        this.logger = logger;
        this.message = message;
    }

    public long getSeq() { return seq; }
    public long getTime() { return time; }
    public String getLevel() { return level; }
    public String getLogger() { return logger; }
    public String getMessage() { return message; }
}
