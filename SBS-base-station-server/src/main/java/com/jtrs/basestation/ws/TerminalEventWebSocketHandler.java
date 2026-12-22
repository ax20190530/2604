package com.jtrs.basestation.ws;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import com.jtrs.basestation.service.StationService;

/** 终端接入事件通道：终端后端以 ?account=账号 建立连接，基站通过该连接推送下行事件。 */
@Component
public class TerminalEventWebSocketHandler extends TextWebSocketHandler {

    public static final String ATTR_ACCOUNT = "wsAccount";

    private static final Logger log = LoggerFactory.getLogger(TerminalEventWebSocketHandler.class);

    private final EventBroadcaster broadcaster;
    private final StationService stationService;

    public TerminalEventWebSocketHandler(EventBroadcaster broadcaster, StationService stationService) {
        this.broadcaster = broadcaster;
        this.stationService = stationService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String account = queryParam(session.getUri() == null ? null : session.getUri().getQuery(), "account");
        if (account == null || account.trim().isEmpty()) {
            log.warn("终端事件通道缺少 account 参数，拒绝连接：{}", session.getId());
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        session.getAttributes().put(ATTR_ACCOUNT, account.trim());
        broadcaster.register(account.trim(), session);
        try {
            stationService.markOnline(account.trim());
        } catch (RuntimeException ex) {
            log.warn("登记在线终端档案失败：{}", ex.getMessage());
        }
        log.info("终端 {} 已连接基站事件通道（session={}）", account.trim(), session.getId());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
        Object account = session.getAttributes().get(ATTR_ACCOUNT);
        broadcaster.unregister(session);
        log.info("终端 {} 事件通道已断开（session={}，reason={}）", account, session.getId(), status.getReason());
        if (account != null && !broadcaster.isOnline(String.valueOf(account))) {
            try {
                stationService.markOffline(String.valueOf(account));
            } catch (RuntimeException ex) {
                log.warn("登记终端离线失败：{}", ex.getMessage());
            }
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        broadcaster.unregister(session);
        log.warn("终端事件通道传输异常（session={}）：{}", session.getId(), exception.getMessage());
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
