package com.jtrs.terminal.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.MapSatellite;

public interface MapSatelliteRepository extends JpaRepository<MapSatellite, Long> {

    List<MapSatellite> findAllByOrderByIdAsc();
}
