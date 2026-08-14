package com.consoleui.log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * 日志存储: 环形缓冲 (供 Web 回看) + 订阅者推送 (供 SSE 实时流)
 * 线程安全
 */
public final class LogStore {

    private final int capacity;
    private final ArrayDeque<LogEntry> buffer = new ArrayDeque<>();
    private final List<Subscriber> subscribers = new CopyOnWriteArrayList<>();
    private long nextSeq = 1;

    public LogStore(int capacity) {
        this.capacity = capacity;
    }

    /** 压入一条日志, 并广播给所有订阅者 */
    public synchronized void push(LogEntry raw) {
        LogEntry entry = new LogEntry(nextSeq++, raw.getTime(), raw.getLevel(),
                raw.getCategory(), raw.getLogger(), raw.getMessage());
        buffer.addLast(entry);
        while (buffer.size() > capacity) {
            buffer.removeFirst();
        }
        for (Subscriber s : subscribers) {
            s.enqueue(entry);
        }
    }

    /** 拉取 seq 之后的日志 (最多 limit 条, 取最新的) */
    public synchronized List<LogEntry> since(long sinceSeq, int limit) {
        List<LogEntry> out = new ArrayList<>();
        for (LogEntry e : buffer) {
            if (e.getSeq() > sinceSeq) out.add(e);
        }
        if (out.size() > limit) {
            out = new ArrayList<>(out.subList(out.size() - limit, out.size()));
        }
        return out;
    }

    public synchronized long lastSeq() {
        return buffer.isEmpty() ? 0 : buffer.getLast().getSeq();
    }

    public Subscriber subscribe() {
        Subscriber s = new Subscriber();
        subscribers.add(s);
        return s;
    }

    public void unsubscribe(Subscriber s) {
        subscribers.remove(s);
    }

    /** 单个 SSE 客户端的订阅队列 */
    public static final class Subscriber {
        private final BlockingQueue<LogEntry> queue = new ArrayBlockingQueue<>(1024);

        private void enqueue(LogEntry e) {
            if (!queue.offer(e)) {
                queue.poll();
                queue.offer(e);
            }
        }

        public LogEntry poll(long timeout, TimeUnit unit) throws InterruptedException {
            return queue.poll(timeout, unit);
        }
    }
}
