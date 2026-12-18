package com.jtrs.terminal.dto;

/** 告警记录视图。 */
public final class AlarmView {

    private final Long id;
    private final String time;
    private final String code;
    private final String level;
    private final String message;

    public AlarmView(Long id, String time, String code, String level, String message) {
        this.id = id;
        this.time = time;
        this.code = code;
        this.level = level;
        this.message = message;
    }

    public Long id() {
        return id;
    }

    public String time() {
        return time;
    }

    public String code() {
        return code;
    }

    public String level() {
        return level;
    }

    public String message() {
        return message;
    }
}
