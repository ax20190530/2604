package com.jtrs.terminal.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.MapDevice;

public interface MapDeviceRepository extends JpaRepository<MapDevice, Long> {
}
