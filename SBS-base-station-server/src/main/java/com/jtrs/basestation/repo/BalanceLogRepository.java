package com.jtrs.basestation.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.BalanceLog;

public interface BalanceLogRepository extends JpaRepository<BalanceLog, Long> {

    List<BalanceLog> findByAccountOrderByCreatedAtDescIdDesc(String account);

    List<BalanceLog> findAllByOrderByCreatedAtDescIdDesc();
}
