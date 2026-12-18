package com.jtrs.terminal.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.GpsReport;

public interface GpsReportRepository extends JpaRepository<GpsReport, Long> {
}
