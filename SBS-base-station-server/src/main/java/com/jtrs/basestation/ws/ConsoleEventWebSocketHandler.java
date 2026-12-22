package com.jtrs.basestation.ws;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.jtrs.basestation.auth.AuthService;

/** 操作台实时事件通道：ws://127.0.0.1:3031/ws/console-events?token=操作台登录token */
@Component
public class ConsoleEventWebSocketHandler extends TextWebSocketHandler {

    public static final String ATTR_CONSOLE_ACCOUNT = "wsConsoleAccount";

    private static final Logger log = LoggerFactory.getLogger(ConsoleEventWebSocketHandler.class);

    private final EventBroadcaster broadcaster;
    private final AuthService authService;

    public ConsoleEventWebSocketHandler(EventBroadcaster broadcaster, AuthService authService) {
        this.broadcaster = broadcaster;
        this.authService = authService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String token = queryParam(session.getUri() == null ? null : session.getUri().getQuery(), "token");
        if (!authService.isValid(token)) {
            log.warn("操作台实时通道 token 无效，拒绝连接（session={}）", session.getId());
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        String account = authService.accountOf(token);
        session.getAttributes().put(ATTR_CONSOLE_ACCOUNT, account);
        broadcaster.registerConsole(session);
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage("{\"type\":\"console.ready\",\"title\":\"实时通道已连接\"}"));
            }
        } catch (Exception ignored) {
            // 握手提示发送失败不影响后续推送
        }
        log.info("操作台 {} 已连接实时事件通道（session={}）", account, session.getId());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        broadcaster.unregisterConsole(session);
        Object account = session.getAttributes().get(ATTR_CONSOLE_ACCOUNT);
        log.info("操作台 {} 实时事件通道已断开（session={}，reason={}）", account, session.getId(),
                status.getReason());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        broadcaster.unregisterConsole(session);
        log.warn("操作台实时事件通道传输异常（session={}）：{}", session.getId(), exception.getMessage());
    }

    private String queryParam(String query, String name) {
        if (query == null || query.isEmpty()) {
            return null;
        }
        String[] pairs = query.split("&");
        for (String pair : pairs) {
            int index = pair.indexOf('=');
            if (index <= 0) {
                continue;
            }
            String key = pair.substring(0, index);
            if (!name.equals(key)) {
                continue;
            }
            String value = pair.substring(index + 1);
            try {
                return URLDecoder.decode(value, "UTF-8");
            } catch (UnsupportedEncodingException ex) {
                return value;
            }
        }
        return null;
    }
}
