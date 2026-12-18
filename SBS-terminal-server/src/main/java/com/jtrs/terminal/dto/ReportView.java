package com.jtrs.terminal.dto;

/** GPS / 卫星链路读数视图。 */
public final class ReportView {

    private final String network;
    private final String provider;
    private final String ip;
    private final String position;
    private final String gpsTime;
    private final String softwareVersion;
    private final String fix;
    private final String level;
    private final String snr;
    private final String gnss;
    private final Integer gnssCount;
    private final Double strengthPercent;
    private final String terminalState;

    public ReportView(String network, String provider, String ip, String position, String gpsTime,
            String softwareVersion, String fix, String level, String snr, String gnss, Integer gnssCount,
            Double strengthPercent, String terminalState) {
        this.network = network;
        this.provider = provider;
        this.ip = ip;
        this.position = position;
        this.gpsTime = gpsTime;
        this.softwareVersion = softwareVersion;
        this.fix = fix;
        this.level = level;
        this.snr = snr;
        this.gnss = gnss;
        this.gnssCount = gnssCount;
        this.strengthPercent = strengthPercent;
        this.terminalState = terminalState;
    }

    public String network() {
        return network;
    }

    public String provider() {
        return provider;
    }

    public String ip() {
        return ip;
    }

    public String position() {
        return position;
    }

    public String gpsTime() {
        return gpsTime;
    }

    public String softwareVersion() {
        return softwareVersion;
    }

    public String fix() {
        return fix;
    }

    public String level() {
        return level;
    }

    public String snr() {
        return snr;
    }

    public String gnss() {
        return gnss;
    }

    public Integer gnssCount() {
        return gnssCount;
    }

    public Double strengthPercent() {
        return strengthPercent;
    }

    public String terminalState() {
        return terminalState;
    }
}
