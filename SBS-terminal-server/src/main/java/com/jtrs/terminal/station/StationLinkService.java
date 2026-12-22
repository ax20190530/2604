package com.jtrs.terminal.station;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.util.concurrent.ListenableFuture;
import org.springframework.util.concurrent.ListenableFutureCallback;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.WebSocketClient;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 终端到基站的事件通道（WebSocket 客户端）。
 * 终端登录后以 account 建立连接，接收基站推送的来电振铃、新短信、通话结束等事件；
 * 断线后每秒自动重连，退出登录时主动断开。
 */
@Component
public class StationLinkService {

    private static final Logger log = LoggerFactory.getLogger(StationLinkService.class);

    private final ApplicationEventPublisher publisher;
    private final String wsUrl;
    private final WebSocketClient client = new StandardWebSocketClient();
    private final ScheduledExecutorService reconnector = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "station-ws-reconnect");
            thread.setDaemon(true);
            return thread;
        }
    });
    private final Object lock = new Object();

    private volatile String targetAccount;
    private volatile WebSocketSession wsSession;
    private volatile boolean shuttingDown = true;
    private boolean reconnectPending;

    public StationLinkService(ApplicationEventPublisher publisher,
            @Value("${base-station.ws-url:ws://127.0.0.1:3031/ws/terminal-events}") String wsUrl) {
        this.publisher = publisher;
        this.wsUrl = wsUrl == null || wsUrl.trim().isEmpty() ? "ws://127.0.0.1:3031/ws/terminal-events" : wsUrl.trim();
    }

    /** 为指定终端账号建立（或保持）事件通道连接。 */
    public void connect(String account) {
        String key = account == null ? "" : account.trim();
        if (key.isEmpty()) {
            return;
        }
        synchronized (lock) {
            if (key.equals(targetAccount) && wsSession != null && wsSession.isOpen()) {
                return;
            }
            shuttingDown = false;
            targetAccount = key;
            closeCurrent();
            open(key);
        }
    }

    /** 断开事件通道（终端退出登录时调用）。 */
    public void disconnect() {
        synchronized (lock) {
            shuttingDown = true;
            targetAccount = null;
            reconnectPending = false;
            closeCurrent();
        }
    }

    public boolean isConnected() {
        WebSocketSession session = wsSession;
        return session != null && session.isOpen();
    }

    private void open(final String account) {
        final String url = wsUrl + (wsUrl.indexOf('?') >= 0 ? "&" : "?") + "account=" + encode(account);
        TextWebSocketHandler handler = new TextWebSocketHandler() {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) {
                synchronized (lock) {
                    if (account.equals(targetAccount) && !shuttingDown) {
                        wsSession = session;
                        log.info("已连接基站事件通道：account={}，session={}", account, session.getId());
                    } else {
                        closeQuietly(session);
                    }
                }
            }

            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) {
                publisher.publishEvent(new StationEventMessage(message.getPayload()));
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
                synchronized (lock) {
                    if (session == wsSession) {
                        wsSession = null;
                    }
                }
                log.info("基站事件通道已断开：account={}，status={}", account, status);
                scheduleReconnect();
            }

            @Override
            public void handleTransportError(WebSocketSession session, Throwable exception) {
                log.warn("基站事件通道传输异常：account={}，原因={}", account, exception.getMessage());
                synchronized (lock) {
                    if (session == wsSession) {
                        wsSession = null;
                    }
                }
                scheduleReconnect();
            }
        };
        try {
            ListenableFuture<WebSocketSession> future = client.doHandshake(handler, url);
            future.addCallback(new ListenableFutureCallback<WebSocketSession>() {
                @Override
                public void onSuccess(WebSocketSession session) {
                    synchronized (lock) {
                        if (account.equals(targetAccount) && !shuttingDown) {
                            wsSession = session;
                        }
                    }
                }

                @Override
                public void onFailure(Throwable ex) {
                    log.warn("连接基站事件通道失败：account={}，原因={}", account, ex.getMessage());
                    scheduleReconnect();
                }
            });
        } catch (RuntimeException ex) {
            log.warn("发起基站事件通道连接异常：account={}，原因={}", account, ex.getMessage());
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        synchronized (lock) {
            if (shuttingDown || targetAccount == null || reconnectPending) {
                return;
            }
            reconnectPending = true;
            final String account = targetAccount;
            reconnector.schedule(new Runnable() {
                @Override
                public void run() {
                    synchronized (lock) {
                        reconnectPending = false;
                        if (shuttingDown || !account.equals(targetAccount)) {
                            return;
                        }
                        if (wsSession != null && wsSession.isOpen()) {
                            return;
                        }
                        log.info("重连基站事件通道：account={}", account);
                        open(account);
                    }
                }
            }, 1000, TimeUnit.MILLISECONDS);
        }
    }

    private void closeCurrent() {
        WebSocketSession session = wsSession;
        wsSession = null;
        closeQuietly(session);
    }

    private void closeQuietly(WebSocketSession session) {
        if (session == null) {
            return;
        }
        try {
            if (session.isOpen()) {
                session.close();
            }
        } catch (Exception ignored) {
            // 关闭失败不影响后续重连或退出
        }
    }

    private String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            return value;
        }
    }
}
