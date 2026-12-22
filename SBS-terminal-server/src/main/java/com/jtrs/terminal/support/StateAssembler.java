package com.jtrs.terminal.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.jtrs.terminal.domain.ActivityRecord;
import com.jtrs.terminal.domain.DataConnection;
import com.jtrs.terminal.domain.GpsReport;
import com.jtrs.terminal.domain.SmsMessage;
import com.jtrs.terminal.domain.TerminalState;
import com.jtrs.terminal.dto.AlarmView;
import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.dto.RecordView;
import com.jtrs.terminal.dto.RegistrationView;
import com.jtrs.terminal.dto.ReportView;
import com.jtrs.terminal.dto.SmsView;
import com.jtrs.terminal.dto.VoiceView;
import com.jtrs.terminal.service.AlarmService;

/** 集中把实体装配成前端契约 DTO，避免各 Controller 重复拼装。 */
@Component
public class StateAssembler {

    private final AlarmService alarmService;

    public StateAssembler(AlarmService alarmService) {
        this.alarmService = alarmService;
    }

    public AppState assemble(TerminalState terminal, GpsReport gps, List<DataConnection> connections,
            Map<String, String> settings, List<SmsMessage> messages, List<ActivityRecord> records) {
        return new AppState(
                System.currentTimeMillis(),
                terminal.getOperator(),
                registration(terminal, gps),
                report(gps),
                voice(terminal),
                rates(connections),
                settings,
                smsViews(messages),
                recordViews(records),
                alarmViews(),
                unreadCount(messages));
    }

    private List<AlarmView> alarmViews() {
        return alarmService.list();
    }

    public RegistrationView registration(TerminalState terminal, GpsReport gps) {
        String status = lower(terminal.getRegistration());
        return new RegistrationView(status, Times.format(terminal.getSyncTime()), gps.getTerminalState());
    }

    public ReportView report(GpsReport gps) {
        return new ReportView(
                gps.getNetwork(),
                gps.getProvider(),
                gps.getIp(),
                gps.getPosition(),
                gps.getGpsTime(),
                gps.getSoftwareVersion(),
                gps.getFix(),
                gps.getLevel(),
                gps.getSnr(),
                gps.getGnss(),
                gps.getGnssCount(),
                gps.getStrengthPercent(),
                gps.getTerminalState());
    }

    public VoiceView voice(TerminalState terminal) {
        boolean active = "ACTIVE".equals(terminal.getVoiceState());
        Long elapsed = null;
        if (active && terminal.getStartedAt() != null) {
            elapsed = Math.max(0, Duration.between(terminal.getStartedAt(), Instant.now()).getSeconds());
        }
        return new VoiceView(
                lower(terminal.getVoiceState()),
                terminal.getNumber(),
                terminal.getPeer(),
                terminal.getDirection(),
                terminal.getStartedAt() == null ? null : terminal.getStartedAt().toEpochMilli(),
                elapsed,
                terminal.getSessionRecordId(),
                terminal.getRejectReason(),
                Defaults.DIAL_TIMEOUT_SECONDS);
    }

    public List<Integer> rates(List<DataConnection> connections) {
        List<Integer> result = new ArrayList<>();
        connections.forEach(conn -> result.add(conn.getRate()));
        result.sort(Integer::compareTo);
        return result;
    }

    public List<SmsView> smsViews(List<SmsMessage> messages) {
        List<SmsView> result = new ArrayList<>(messages.size());
        for (SmsMessage message : messages) {
            result.add(new SmsView(
                    message.getId(),
                    message.getBox(),
                    message.getPeer(),
                    message.getBody(),
                    Times.format(message.getTime()),
                    message.isRead(),
                    message.isStar()));
        }
        return result;
    }

    public List<RecordView> recordViews(List<ActivityRecord> records) {
        List<RecordView> result = new ArrayList<>(records.size());
        for (ActivityRecord record : records) {
            result.add(new RecordView(
                    record.getId(),
                    record.getType(),
                    Times.format(record.getTime()),
                    record.getDirection(),
                    record.getEvent(),
                    record.getPeer(),
                    record.getStatus(),
                    Times.clock(record.getDurationSeconds()),
                    record.getDurationSeconds(),
                    record.getBody()));
        }
        return result;
    }

    public int unreadCount(List<SmsMessage> messages) {
        int count = 0;
        for (SmsMessage message : messages) {
            if ("in".equals(message.getBox()) && !message.isRead()) {
                count++;
            }
        }
        return count;
    }

    /** 配置项补齐默认键，保持展示顺序。 */
    public Map<String, String> settings(Map<String, String> stored) {
        Map<String, String> result = new LinkedHashMap<>();
        Defaults.SETTINGS.keySet().forEach(key -> result.put(key, stored.getOrDefault(key, Defaults.SETTINGS.get(key))));
        stored.forEach((key, value) -> result.putIfAbsent(key, value));
        return result;
    }

    private String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }
}
