package com.jtrs.basestation.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import com.jtrs.basestation.ws.ConsoleEventWebSocketHandler;
import com.jtrs.basestation.ws.TerminalEventWebSocketHandler;

/**
 * WebSocket 入口：
 * 1) ws://127.0.0.1:3031/ws/terminal-events?account=xxx —— 终端接收基站推送的主动事件；
 * 2) ws://127.0.0.1:3031/ws/console-events?token=xxx —— 操作台接收全网实时事件。
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final TerminalEventWebSocketHandler terminalEventHandler;
    private final ConsoleEventWebSocketHandler consoleEventHandler;

    public WebSocketConfig(TerminalEventWebSocketHandler terminalEventHandler,
            ConsoleEventWebSocketHandler consoleEventHandler) {
        this.terminalEventHandler = terminalEventHandler;
        this.consoleEventHandler = consoleEventHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(terminalEventHandler, "/ws/terminal-events").setAllowedOrigins("*");
        registry.addHandler(consoleEventHandler, "/ws/console-events").setAllowedOrigins("*");
    }
}
