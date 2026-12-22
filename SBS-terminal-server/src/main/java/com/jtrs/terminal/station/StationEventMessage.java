package com.jtrs.terminal.station;

/** 基站 WebSocket 推送事件的原始消息包装（由 StationLinkService 发布，StationEventConsumer 消费）。 */
public class StationEventMessage {

    private final String payload;

    public StationEventMessage(String payload) {
        this.payload = payload;
    }

    public String getPayload() {
        return payload;
    }
}
