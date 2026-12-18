package com.jtrs.terminal.dto;

/** 注册信息视图：status 为小写 idle/pending/ready/failed。 */
public final class RegistrationView {

    private final String status;
    private final String syncTime;
    private final String terminalState;

    public RegistrationView(String status, String syncTime, String terminalState) {
        this.status = status;
        this.syncTime = syncTime;
        this.terminalState = terminalState;
    }

    public String status() {
        return status;
    }

    public String syncTime() {
        return syncTime;
    }

    public String terminalState() {
        return terminalState;
    }
}
