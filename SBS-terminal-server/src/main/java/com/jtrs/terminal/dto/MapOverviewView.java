package com.jtrs.terminal.dto;

import java.util.List;

/**
 * 地图概览：卫星列表 + 点波束覆盖区 + 终端位置。
 * 字段名与前端地图组件（OpenLayersMap）已有的入参保持一致，前端拿到即可直接渲染。
 */
public final class MapOverviewView {

    private final Device device;
    private final List<Satellite> satellites;
    private final List<Beam> spotBeamsB;
    private final List<Beam> spotBeamsG;

    public MapOverviewView(Device device, List<Satellite> satellites, List<Beam> spotBeamsB,
            List<Beam> spotBeamsG) {
        this.device = device;
        this.satellites = satellites;
        this.spotBeamsB = spotBeamsB;
        this.spotBeamsG = spotBeamsG;
    }

    public Device device() {
        return device;
    }

    public List<Satellite> satellites() {
        return satellites;
    }

    public List<Beam> spotBeamsB() {
        return spotBeamsB;
    }

    public List<Beam> spotBeamsG() {
        return spotBeamsG;
    }

    /** 终端（设备）位置 */
    public static final class Device {

        private final Long id;
        private final Double longitude;
        private final Double latitude;
        private final Double altitude;
        private final Long satelliteId;
        private final String createTime;

        public Device(Long id, Double longitude, Double latitude, Double altitude, Long satelliteId,
                String createTime) {
            this.id = id;
            this.longitude = longitude;
            this.latitude = latitude;
            this.altitude = altitude;
            this.satelliteId = satelliteId;
            this.createTime = createTime;
        }

        public Long id() {
            return id;
        }

        public Double longitude() {
            return longitude;
        }

        public Double latitude() {
            return latitude;
        }

        public Double altitude() {
            return altitude;
        }

        public Long satelliteId() {
            return satelliteId;
        }

        public String createTime() {
            return createTime;
        }
    }

    /** 卫星 */
    public static final class Satellite {

        private final Long id;
        private final String name;
        private final String track;
        private final Integer isUse;
        private final Long frequency;
        private final String location;
        private final Double bearing;
        private final Double elevation;

        public Satellite(Long id, String name, String track, Integer isUse, Long frequency, String location,
                Double bearing, Double elevation) {
            this.id = id;
            this.name = name;
            this.track = track;
            this.isUse = isUse;
            this.frequency = frequency;
            this.location = location;
            this.bearing = bearing;
            this.elevation = elevation;
        }

        public Long id() {
            return id;
        }

        public String name() {
            return name;
        }

        public String track() {
            return track;
        }

        public Integer isUse() {
            return isUse;
        }

        public Long frequency() {
            return frequency;
        }

        public String location() {
            return location;
        }

        public Double bearing() {
            return bearing;
        }

        public Double elevation() {
            return elevation;
        }
    }

    /** 点波束覆盖区 */
    public static final class Beam {

        private final Long id;
        private final Integer spotBeamId;
        private final Long satelliteId;
        private final String systemType;
        private final Integer beamType;
        private final String position;
        private final String fwdFreq;
        private final String retFreq;
        private final String updateTime;

        public Beam(Long id, Integer spotBeamId, Long satelliteId, String systemType, Integer beamType,
                String position, String fwdFreq, String retFreq, String updateTime) {
            this.id = id;
            this.spotBeamId = spotBeamId;
            this.satelliteId = satelliteId;
            this.systemType = systemType;
            this.beamType = beamType;
            this.position = position;
            this.fwdFreq = fwdFreq;
            this.retFreq = retFreq;
            this.updateTime = updateTime;
        }

        public Long id() {
            return id;
        }

        public Integer spotBeamId() {
            return spotBeamId;
        }

        public Long satelliteId() {
            return satelliteId;
        }

        public String systemType() {
            return systemType;
        }

        public Integer beamType() {
            return beamType;
        }

        public String position() {
            return position;
        }

        public String fwdFreq() {
            return fwdFreq;
        }

        public String retFreq() {
            return retFreq;
        }

        public String updateTime() {
            return updateTime;
        }
    }
}
