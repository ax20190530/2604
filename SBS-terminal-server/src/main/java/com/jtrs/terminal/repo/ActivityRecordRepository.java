package com.jtrs.terminal.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.ActivityRecord;

public interface ActivityRecordRepository extends JpaRepository<ActivityRecord, Long> {

    List<ActivityRecord> findAllByOrderByTimeDescIdDesc();
}
