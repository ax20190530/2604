package com.jtrs.terminal.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.MapSpotBeam;

public interface MapSpotBeamRepository extends JpaRepository<MapSpotBeam, Long> {

    List<MapSpotBeam> findAllByOrderByIdAsc();
}
