package com.jtrs.basestation.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.OperationLog;

public interface OperationLogRepository extends JpaRepository<OperationLog, Long> {

    List<OperationLog> findAllByOrderByCreatedAtDescIdDesc();

    List<OperationLog> findByTargetOrderByCreatedAtDescIdDesc(String target);
}
