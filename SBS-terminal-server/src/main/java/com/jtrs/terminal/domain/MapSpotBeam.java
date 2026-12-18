package com.jtrs.terminal.domain;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

/** 点波束覆盖区（原前端 spotBeamDataB 模拟数据，改由后台提供）。 */
@Entity
@Table(name = "map_spot_beam")
public class MapSpotBeam {

    @Id
    private Long id;

    /** 波束号，前端以此做选中标识 */
    private Integer spotBeamId;

    private Long satelliteId;

    /** 通信体制：B = BGAN，G = GSPS */
    private String systemType;

    /** 1 = 区域（宽点）波束，2 = 窄点波束 */
    private Integer beamType;

    /** 覆盖区经纬度串，形如 [[12,-140],[24,-141]] */
    @Column(columnDefinition = "TEXT")
    private String position;

    @Column(columnDefinition = "TEXT")
    private String fwdFreq;

    @Column(columnDefinition = "TEXT")
    private String retFreq;

    private String updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getSpotBeamId() {
        return spotBeamId;
    }

    public void setSpotBeamId(Integer spotBeamId) {
        this.spotBeamId = spotBeamId;
    }

    public Long getSatelliteId() {
        return satelliteId;
    }

    public void setSatelliteId(Long satelliteId) {
        this.satelliteId = satelliteId;
    }

    public String getSystemType() {
        return systemType;
    }

    public void setSystemType(String systemType) {
        this.systemType = systemType;
    }

    public Integer getBeamType() {
        return beamType;
    }

    public void setBeamType(Integer beamType) {
        this.beamType = beamType;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getFwdFreq() {
        return fwdFreq;
    }

    public void setFwdFreq(String fwdFreq) {
        this.fwdFreq = fwdFreq;
    }

    public String getRetFreq() {
        return retFreq;
    }

    public void setRetFreq(String retFreq) {
        this.retFreq = retFreq;
    }

    public String getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(String updateTime) {
        this.updateTime = updateTime;
    }
}
