package com.jtrs.terminal.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

/** 卫星位置与链路参数（原前端 satelliteList 模拟数据，改由后台提供）。 */
@Entity
@Table(name = "map_satellite")
public class MapSatellite {

    @Id
    private Long id;

    private String name;

    private String track;

    private Integer isUse;

    private Long frequency;

    /** 轨道经度，如 143.5E / 98.0W */
    private String location;

    private Double bearing;

    private Double elevation;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTrack() {
        return track;
    }

    public void setTrack(String track) {
        this.track = track;
    }

    public Integer getIsUse() {
        return isUse;
    }

    public void setIsUse(Integer isUse) {
        this.isUse = isUse;
    }

    public Long getFrequency() {
        return frequency;
    }

    public void setFrequency(Long frequency) {
        this.frequency = frequency;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public Double getBearing() {
        return bearing;
    }

    public void setBearing(Double bearing) {
        this.bearing = bearing;
    }

    public Double getElevation() {
        return elevation;
    }

    public void setElevation(Double elevation) {
        this.elevation = elevation;
    }
}
