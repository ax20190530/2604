package com.jtrs.basestation.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.SmsRecord;

public interface SmsRecordRepository extends JpaRepository<SmsRecord, Long> {

    List<SmsRecord> findAllByOrderByCreatedAtDescIdDesc();

    List<SmsRecord> findByAccountOrderByCreatedAtDescIdDesc(String account);
}
