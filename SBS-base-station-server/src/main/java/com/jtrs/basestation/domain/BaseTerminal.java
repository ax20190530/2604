package com.jtrs.basestation.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import javax.persistence.Transient;

/** 基站侧归户的终端档案（以终端登录账号作为唯一标识）。 */
@Entity
@Table(name = "bs_terminal")
public class BaseTerminal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String account;

    private String satelliteId;

    private String spotBeamId;

    private Integer channelNo;

    /** 是否已完成网络注册 */
    private boolean registered;

    private LocalDateTime lastSeen;

    private LocalDateTime createdAt;

    /** 终端上报的地图位置：经度 */
    private Double longitude;

    /** 终端上报的地图位置：纬度 */
    private Double latitude;

    /** 终端当前所在卫星 id（对应地图种子 map-satellite.id，如 5 = Asia-Pacific (4-F2)） */
    private Long mapSatelliteId;

    /** 终端额度余额（初始 100.00；通话/短信/数据扣费，操作台可充值） */
    @Column(precision = 12, scale = 2)
    private BigDecimal balance;

    /** 非持久化字段：终端后端是否已通过 WebSocket 连上基站 */
    @Transient
    private boolean online;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAccount() {
        return account;
    }

    public void setAccount(String account) {
        this.account = account;
    }

    public String getSatelliteId() {
        return satelliteId;
    }

    public void setSatelliteId(String satelliteId) {
        this.satelliteId = satelliteId;
    }

    public String getSpotBeamId() {
        return spotBeamId;
    }

    public void setSpotBeamId(String spotBeamId) {
        this.spotBeamId = spotBeamId;
    }

    public Integer getChannelNo() {
        return channelNo;
    }

    public void setChannelNo(Integer channelNo) {
        this.channelNo = channelNo;
    }

    public boolean isRegistered() {
        return registered;
    }

    public void setRegistered(boolean registered) {
        this.registered = registered;
    }

    public LocalDateTime getLastSeen() {
        return lastSeen;
    }

    public void setLastSeen(LocalDateTime lastSeen) {
        this.lastSeen = lastSeen;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Long getMapSatelliteId() {
        return mapSatelliteId;
    }

    public void setMapSatelliteId(Long mapSatelliteId) {
        this.mapSatelliteId = mapSatelliteId;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }
}
