package com.jtrs.terminal.domain;

import java.time.Instant;
import java.time.LocalDateTime;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

/** 终端单例状态（id 固定为 1）。 */
@Entity
@Table(name = "terminal_state")
public class TerminalState {

    @Id
    private Long id;

    private String operator;

    /** IDLE / PENDING / READY / FAILED */
    private String registration;

    private boolean pendingWillFail;

    private Instant pendingUntil;

    private LocalDateTime syncTime;

    /** IDLE / INCOMING / ACTIVE */
    private String voiceState;

    private String number;

    private String peer;

    private String direction;

    private Instant startedAt;

    private Long sessionRecordId;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = operator;
    }

    public String getRegistration() {
        return registration;
    }

    public void setRegistration(String registration) {
        this.registration = registration;
    }

    public boolean isPendingWillFail() {
        return pendingWillFail;
    }

    public void setPendingWillFail(boolean pendingWillFail) {
        this.pendingWillFail = pendingWillFail;
    }

    public Instant getPendingUntil() {
        return pendingUntil;
    }

    public void setPendingUntil(Instant pendingUntil) {
        this.pendingUntil = pendingUntil;
    }

    public LocalDateTime getSyncTime() {
        return syncTime;
    }

    public void setSyncTime(LocalDateTime syncTime) {
        this.syncTime = syncTime;
    }

    public String getVoiceState() {
        return voiceState;
    }

    public void setVoiceState(String voiceState) {
        this.voiceState = voiceState;
    }

    public String getNumber() {
        return number;
    }

    public void setNumber(String number) {
        this.number = number;
    }

    public String getPeer() {
        return peer;
    }

    public void setPeer(String peer) {
        this.peer = peer;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Long getSessionRecordId() {
        return sessionRecordId;
    }

    public void setSessionRecordId(Long sessionRecordId) {
        this.sessionRecordId = sessionRecordId;
    }
}
