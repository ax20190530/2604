package com.jtrs.terminal.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

/** GPS / 卫星链路读数（单例，id 固定为 1）。 */
@Entity
@Table(name = "gps_report")
public class GpsReport {

    @Id
    private Long id;

    private String network;

    private String provider;

    private String ip;

    private String position;

    private String gpsTime;

    private String softwareVersion;

    private String fix;

    private String level;

    private String snr;

    private String gnss;

    private Integer gnssCount;

    private Double strengthPercent;

    /** 待注册 / 注册中 / 注册失败 / 就绪 */
    private String terminalState;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNetwork() {
        return network;
    }

    public void setNetwork(String network) {
        this.network = network;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getGpsTime() {
        return gpsTime;
    }

    public void setGpsTime(String gpsTime) {
        this.gpsTime = gpsTime;
    }

    public String getSoftwareVersion() {
        return softwareVersion;
    }

    public void setSoftwareVersion(String softwareVersion) {
        this.softwareVersion = softwareVersion;
    }

    public String getFix() {
        return fix;
    }

    public void setFix(String fix) {
        this.fix = fix;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public String getSnr() {
        return snr;
    }

    public void setSnr(String snr) {
        this.snr = snr;
    }

    public String getGnss() {
        return gnss;
    }

    public void setGnss(String gnss) {
        this.gnss = gnss;
    }

    public Integer getGnssCount() {
        return gnssCount;
    }

    public void setGnssCount(Integer gnssCount) {
        this.gnssCount = gnssCount;
    }

    public Double getStrengthPercent() {
        return strengthPercent;
    }

    public void setStrengthPercent(Double strengthPercent) {
        this.strengthPercent = strengthPercent;
    }

    public String getTerminalState() {
        return terminalState;
    }

    public void setTerminalState(String terminalState) {
        this.terminalState = terminalState;
    }
}
