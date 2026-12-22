package com.jtrs.terminal.dto;

/** 话音状态视图。 */
public final class VoiceView {

    private final String state;
    private final String number;
    private final String peer;
    private final String direction;
    private final Long startedAt;
    private final Long durationSeconds;
    private final Long sessionRecordId;
    private final String rejectReason;
    private final int dialTimeoutSeconds;

    public VoiceView(String state, String number, String peer, String direction, Long startedAt,
            Long durationSeconds, Long sessionRecordId, String rejectReason, int dialTimeoutSeconds) {
        this.state = state;
        this.number = number;
        this.peer = peer;
        this.direction = direction;
        this.startedAt = startedAt;
        this.durationSeconds = durationSeconds;
        this.sessionRecordId = sessionRecordId;
        this.rejectReason = rejectReason;
        this.dialTimeoutSeconds = dialTimeoutSeconds;
    }

    public String state() {
        return state;
    }

    public String number() {
        return number;
    }

    public String peer() {
        return peer;
    }

    public String direction() {
        return direction;
    }

    public Long startedAt() {
        return startedAt;
    }

    public Long durationSeconds() {
        return durationSeconds;
    }

    public Long sessionRecordId() {
        return sessionRecordId;
    }

    public String rejectReason() {
        return rejectReason;
    }

    public int dialTimeoutSeconds() {
        return dialTimeoutSeconds;
    }
}
