package com.jtrs.basestation.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.RegistrationRecord;

public interface RegistrationRecordRepository extends JpaRepository<RegistrationRecord, Long> {

    List<RegistrationRecord> findAllByOrderByRequestTimeDescIdDesc();

    List<RegistrationRecord> findByAccountOrderByRequestTimeDescIdDesc(String account);
}
