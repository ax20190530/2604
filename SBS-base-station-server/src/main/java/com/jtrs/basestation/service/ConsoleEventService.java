package com.jtrs.basestation.service;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.jtrs.basestation.ws.EventBroadcaster;

/**
 * 操作台实时事件中心：业务状态变化时写入内存事件缓冲（保留最近 60 条），
 * 并通过 WebSocket /ws/console-events 推送给所有已连接的操作台。
 */
@Service
public class ConsoleEventService {

    private static final int MAX_EVENTS = 60;

    private final EventBroadcaster broadcaster;
    private final Deque<Map<String, Object>> recent = new ArrayDeque<>();
    private long sequence;

    public ConsoleEventService(EventBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    public void publish(String type, String account, String title, String detail, Map<String, Object> data) {
        Map<String, Object> event = new LinkedHashMap<>();
        long id;
        synchronized (this) {
            id = ++sequence;
        }
        event.put("id", id);
        event.put("type", type);
        event.put("account", account);
        event.put("title", title);
        event.put("detail", detail);
        event.put("time", LocalDateTime.now());
        event.put("at", System.currentTimeMillis());
        if (data != null) {
            event.put("data", data);
        }
        synchronized (this) {
            recent.addFirst(event);
            while (recent.size() > MAX_EVENTS) {
                recent.removeLast();
            }
        }
        broadcaster.broadcastConsole(event);
    }

    /** 返回最近的实时事件（新的在前）。 */
    public List<Map<String, Object>> recent(int limit) {
        synchronized (this) {
            int size = Math.min(Math.max(limit, 1), recent.size());
            return new ArrayList<>(new ArrayList<>(recent).subList(0, size));
        }
    }
}
