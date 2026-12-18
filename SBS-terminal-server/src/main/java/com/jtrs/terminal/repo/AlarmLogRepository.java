package com.jtrs.terminal.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.AlarmLog;

public interface AlarmLogRepository extends JpaRepository<AlarmLog, Long> {

    List<AlarmLog> findAllByOrderByTimeDescIdDesc();
}
