package com.jtrs.terminal.dto;

/** 台账记录视图；duration 为 mm:ss 字符串，durationSeconds 为秒数。 */
public final class RecordView {

    private final Long id;
    private final String type;
    private final String time;
    private final String direction;
    private final String event;
    private final String peer;
    private final String status;
    private final String duration;
    private final Integer durationSeconds;
    private final String body;

    public RecordView(Long id, String type, String time, String direction, String event, String peer,
            String status, String duration, Integer durationSeconds, String body) {
        this.id = id;
        this.type = type;
        this.time = time;
        this.direction = direction;
        this.event = event;
        this.peer = peer;
        this.status = status;
        this.duration = duration;
        this.durationSeconds = durationSeconds;
        this.body = body;
    }

    public Long id() {
        return id;
    }

    public String type() {
        return type;
    }

    public String time() {
        return time;
    }

    public String direction() {
        return direction;
    }

    public String event() {
        return event;
    }

    public String peer() {
        return peer;
    }

    public String status() {
        return status;
    }

    public String duration() {
        return duration;
    }

    public Integer durationSeconds() {
        return durationSeconds;
    }

    public String body() {
        return body;
    }
}
