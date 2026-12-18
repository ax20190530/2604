package com.jtrs.terminal.dto;

import java.util.List;
import java.util.Map;

/** 完整前端状态。字段名与前端契约严格一致。 */
public final class AppState {

    private final long serverTime;
    private final String operator;
    private final RegistrationView registration;
    private final ReportView report;
    private final VoiceView voice;
    private final List<Integer> connectedRates;
    private final Map<String, String> settings;
    private final List<SmsView> sms;
    private final List<RecordView> records;
    private final List<AlarmView> alarms;
    private final int unreadCount;

    public AppState(long serverTime, String operator, RegistrationView registration, ReportView report,
            VoiceView voice, List<Integer> connectedRates, Map<String, String> settings, List<SmsView> sms,
            List<RecordView> records, List<AlarmView> alarms, int unreadCount) {
        this.serverTime = serverTime;
        this.operator = operator;
        this.registration = registration;
        this.report = report;
        this.voice = voice;
        this.connectedRates = connectedRates;
        this.settings = settings;
        this.sms = sms;
        this.records = records;
        this.alarms = alarms;
        this.unreadCount = unreadCount;
    }

    public long serverTime() {
        return serverTime;
    }

    public String operator() {
        return operator;
    }

    public RegistrationView registration() {
        return registration;
    }

    public ReportView report() {
        return report;
    }

    public VoiceView voice() {
        return voice;
    }

    public List<Integer> connectedRates() {
        return connectedRates;
    }

    public Map<String, String> settings() {
        return settings;
    }

    public List<SmsView> sms() {
        return sms;
    }

    public List<RecordView> records() {
        return records;
    }

    public List<AlarmView> alarms() {
        return alarms;
    }

    public int unreadCount() {
        return unreadCount;
    }
}
