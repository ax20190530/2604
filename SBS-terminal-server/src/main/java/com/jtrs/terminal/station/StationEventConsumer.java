package com.jtrs.terminal.station;

import java.io.IOException;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtrs.terminal.service.TerminalService;

/** 消费基站 WebSocket 推送的事件，驱动终端本地状态机（来电振铃、新短信、对端挂断、注册结果）。 */
@Component
public class StationEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(StationEventConsumer.class);

    private final TerminalService terminalService;
    private final StationClient stationClient;
    private final ObjectMapper objectMapper;

    public StationEventConsumer(TerminalService terminalService, StationClient stationClient,
            ObjectMapper objectMapper) {
        this.terminalService = terminalService;
        this.stationClient = stationClient;
        this.objectMapper = objectMapper;
    }

    @EventListener
    public void onStationEvent(StationEventMessage message) {
        Map<String, Object> payload;
        try {
            payload = objectMapper.readValue(message.getPayload(), new TypeReference<Map<String, Object>>() {
            });
        } catch (IOException ex) {
            log.warn("解析基站事件失败：{}", ex.getMessage());
            return;
        }
        String type = asString(payload.get("type"));
        if ("call.incoming".equals(type)) {
            Long callId = asLong(payload.get("callId"));
            String peer = asString(payload.get("peer"));
            boolean accepted;
            try {
                accepted = terminalService.handleStationIncomingCall(callId, peer);
            } catch (RuntimeException ex) {
                log.warn("处理基站来电事件失败：{}", ex.getMessage());
                accepted = false;
            }
            if (!accepted && callId != null) {
                String account = terminalService.currentOperator();
                if (account != null) {
                    try {
                        stationClient.reject(account, callId);
                        log.info("终端忙线，已自动拒接基站来电 callId={}", callId);
                    } catch (RuntimeException ex) {
                        log.debug("自动拒接基站来电失败：{}", ex.getMessage());
                    }
                }
            }
        } else if ("sms.incoming".equals(type)) {
            try {
                terminalService.handleStationIncomingSms(asString(payload.get("peer")), asString(payload.get("body")));
            } catch (RuntimeException ex) {
                log.warn("处理基站短信事件失败：{}", ex.getMessage());
            }
        } else if ("registration.result".equals(type)) {
            try {
                terminalService.handleStationRegistrationResult(asString(payload.get("status")),
                        asString(payload.get("reason")));
            } catch (RuntimeException ex) {
                log.warn("处理基站注册审批结果事件失败：{}", ex.getMessage());
            }
        } else if ("call.approved".equals(type)) {
            try {
                terminalService.handleStationCallApproved(asLong(payload.get("callId")),
                        asString(payload.get("peer")), asString(payload.get("status")));
            } catch (RuntimeException ex) {
                log.warn("处理基站呼叫审批通过事件失败：{}", ex.getMessage());
            }
        } else if ("call.answered".equals(type)) {
            try {
                terminalService.handleStationCallApproved(asLong(payload.get("callId")),
                        asString(payload.get("peer")), "ACTIVE");
            } catch (RuntimeException ex) {
                log.warn("处理基站通话接通事件失败：{}", ex.getMessage());
            }
        } else if ("call.rejected".equals(type)) {
            try {
                terminalService.handleStationCallRejected(asLong(payload.get("callId")),
                        asString(payload.get("reason")));
            } catch (RuntimeException ex) {
                log.warn("处理基站呼叫拒绝事件失败：{}", ex.getMessage());
            }
        } else if ("call.ended".equals(type)) {
            try {
                String endReason = asString(payload.get("endReason"));
                if (endReason == null) {
                    endReason = asString(payload.get("reason"));
                }
                terminalService.handleStationCallEnded(asLong(payload.get("callId")), endReason);
            } catch (RuntimeException ex) {
                log.warn("处理基站挂断事件失败：{}", ex.getMessage());
            }
        } else if ("sms.sent".equals(type)) {
            try {
                terminalService.handleStationSmsSent(asString(payload.get("peer")), asString(payload.get("body")));
            } catch (RuntimeException ex) {
                log.warn("处理基站短信审批通过事件失败：{}", ex.getMessage());
            }
        } else if ("sms.rejected".equals(type)) {
            try {
                terminalService.handleStationSmsRejected(asString(payload.get("peer")),
                        asString(payload.get("reason")));
            } catch (RuntimeException ex) {
                log.warn("处理基站短信拒绝事件失败：{}", ex.getMessage());
            }
        } else if ("data.approved".equals(type)) {
            try {
                terminalService.handleStationDataApproved(asInteger(payload.get("rateKbps")));
            } catch (RuntimeException ex) {
                log.warn("处理基站数据审批通过事件失败：{}", ex.getMessage());
            }
        } else if ("data.rejected".equals(type)) {
            try {
                terminalService.handleStationDataRejected(asInteger(payload.get("rateKbps")),
                        asString(payload.get("reason")));
            } catch (RuntimeException ex) {
                log.warn("处理基站数据拒绝事件失败：{}", ex.getMessage());
            }
        } else if ("data.closed".equals(type)) {
            try {
                terminalService.handleStationDataClosed(asInteger(payload.get("rateKbps")),
                        asString(payload.get("reason")));
            } catch (RuntimeException ex) {
                log.warn("处理基站数据断开事件失败：{}", ex.getMessage());
            }
        } else if ("registration.released".equals(type)) {
            try {
                terminalService.handleStationRegistrationReleased(asString(payload.get("reason")));
            } catch (RuntimeException ex) {
                log.warn("处理基站释放注册资源事件失败：{}", ex.getMessage());
            }
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            terminalService.restoreStationLink();
        } catch (RuntimeException ex) {
            log.debug("启动恢复基站事件通道失败：{}", ex.getMessage());
        }
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer asInteger(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
