package com.jtrs.terminal.dto;

/** 短信视图。 */
public final class SmsView {

    private final Long id;
    private final String box;
    private final String peer;
    private final String body;
    private final String time;
    private final boolean read;
    private final boolean star;

    public SmsView(Long id, String box, String peer, String body, String time, boolean read, boolean star) {
        this.id = id;
        this.box = box;
        this.peer = peer;
        this.body = body;
        this.time = time;
        this.read = read;
        this.star = star;
    }

    public Long id() {
        return id;
    }

    public String box() {
        return box;
    }

    public String peer() {
        return peer;
    }

    public String body() {
        return body;
    }

    public String time() {
        return time;
    }

    public boolean read() {
        return read;
    }

    public boolean star() {
        return star;
    }
}
