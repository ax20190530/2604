package com.jtrs.terminal.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jtrs.terminal.domain.MapDevice;
import com.jtrs.terminal.domain.MapSatellite;
import com.jtrs.terminal.domain.MapSpotBeam;
import com.jtrs.terminal.dto.MapOverviewView;
import com.jtrs.terminal.repo.MapDeviceRepository;
import com.jtrs.terminal.repo.MapSatelliteRepository;
import com.jtrs.terminal.repo.MapSpotBeamRepository;

/** 地图数据服务：卫星、点波束、终端位置统一由后台提供。 */
@Service
public class MapService {

    private final MapDeviceRepository deviceRepo;
    private final MapSatelliteRepository satelliteRepo;
    private final MapSpotBeamRepository beamRepo;

    public MapService(MapDeviceRepository deviceRepo, MapSatelliteRepository satelliteRepo,
            MapSpotBeamRepository beamRepo) {
        this.deviceRepo = deviceRepo;
        this.satelliteRepo = satelliteRepo;
        this.beamRepo = beamRepo;
    }

    @Transactional(readOnly = true)
    public MapOverviewView overview() {
        MapOverviewView.Device device = deviceRepo.findById(1L).map(this::toDevice).orElse(null);

        List<MapOverviewView.Satellite> satellites = satelliteRepo.findAllByOrderByIdAsc().stream()
                .map(this::toSatellite)
                .collect(Collectors.toList());

        List<MapOverviewView.Beam> beams = beamRepo.findAllByOrderByIdAsc().stream()
                .map(this::toBeam)
                .collect(Collectors.toList());

        return new MapOverviewView(
                device,
                satellites,
                beams.stream().filter(beam -> "B".equals(beam.systemType())).collect(Collectors.toList()),
                beams.stream().filter(beam -> "G".equals(beam.systemType())).collect(Collectors.toList()));
    }

    private MapOverviewView.Device toDevice(MapDevice entity) {
        return new MapOverviewView.Device(entity.getId(), entity.getLongitude(), entity.getLatitude(),
                entity.getAltitude(), entity.getSatelliteId(), entity.getCreateTime());
    }

    private MapOverviewView.Satellite toSatellite(MapSatellite entity) {
        return new MapOverviewView.Satellite(entity.getId(), entity.getName(), entity.getTrack(), entity.getIsUse(),
                entity.getFrequency(), entity.getLocation(), entity.getBearing(), entity.getElevation());
    }

    private MapOverviewView.Beam toBeam(MapSpotBeam entity) {
        return new MapOverviewView.Beam(entity.getId(), entity.getSpotBeamId(), entity.getSatelliteId(),
                entity.getSystemType(), entity.getBeamType(), entity.getPosition(), entity.getFwdFreq(),
                entity.getRetFreq(), entity.getUpdateTime());
    }
}
