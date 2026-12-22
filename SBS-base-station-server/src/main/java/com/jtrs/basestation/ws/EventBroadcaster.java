package com.jtrs.basestation.ws;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import com.fasterxml.jackson.databind.ObjectMapper;

/** 管理终端 WebSocket 连接，并向指定终端账号推送事件（来电振铃、新短信、注册结果等）。 */
@Component
public class EventBroadcaster {

    private static final Logger log = LoggerFactory.getLogger(EventBroadcaster.class);

    private final Map<String, Set<WebSocketSession>> sessionsByAccount = new ConcurrentHashMap<>();
    private final Set<WebSocketSession> consoleSessions = new CopyOnWriteArraySet<>();
    private final ObjectMapper objectMapper;

    public EventBroadcaster(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void registerConsole(WebSocketSession session) {
        consoleSessions.add(session);
    }

    public void unregisterConsole(WebSocketSession session) {
        consoleSessions.remove(session);
    }

    /** 向所有已连接的操作台推送实时事件。 */
    public void broadcastConsole(Map<String, Object> payload) {
        if (consoleSessions.isEmpty()) {
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            log.warn("控制台事件序列化失败：{}", ex.getMessage());
            return;
        }
        for (WebSocketSession session : consoleSessions) {
            if (!session.isOpen()) {
                consoleSessions.remove(session);
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(json));
                }
            } catch (IOException ex) {
                log.warn("向控制台推送事件失败：{}", ex.getMessage());
                consoleSessions.remove(session);
            }
        }
    }

    public void register(String account, WebSocketSession session) {
        sessionsByAccount.computeIfAbsent(account, key -> new CopyOnWriteArraySet<>()).add(session);
    }

    public void unregister(WebSocketSession session) {
        String account = accountOf(session);
        if (account == null) {
            return;
        }
        Set<WebSocketSession> sessions = sessionsByAccount.get(account);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                sessionsByAccount.remove(account);
            }
        }
    }

    public boolean isOnline(String account) {
        Set<WebSocketSession> sessions = sessionsByAccount.get(account);
        if (sessions == null) {
            return false;
        }
        for (WebSocketSession session : sessions) {
            if (session.isOpen()) {
                return true;
            }
        }
        return false;
    }

    public void broadcast(String account, Map<String, Object> payload) {
        Set<WebSocketSession> sessions = sessionsByAccount.get(account);
        if (sessions == null || sessions.isEmpty()) {
            log.debug("终端 {} 未建立 WebSocket 连接，跳过事件推送：{}", account, payload.get("type"));
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            log.warn("事件序列化失败：{}", ex.getMessage());
            return;
        }
        for (WebSocketSession session : sessions) {
            if (!session.isOpen()) {
                sessions.remove(session);
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(json));
                }
                log.debug("已向终端 {} 推送事件 {}", account, payload.get("type"));
            } catch (IOException ex) {
                log.warn("向终端 {} 推送事件失败：{}", account, ex.getMessage());
                sessions.remove(session);
            }
        }
    }

    private String accountOf(WebSocketSession session) {
        Object value = session.getAttributes().get(TerminalEventWebSocketHandler.ATTR_ACCOUNT);
        return value == null ? null : String.valueOf(value);
    }
}
