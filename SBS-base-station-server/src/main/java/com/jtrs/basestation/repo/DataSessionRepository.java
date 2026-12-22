package com.jtrs.basestation.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.DataSession;

public interface DataSessionRepository extends JpaRepository<DataSession, Long> {

    List<DataSession> findAllByOrderByStartedAtDescIdDesc();

    Optional<DataSession> findFirstByAccountAndRateKbpsAndStatusOrderByStartedAtDescIdDesc(
            String account, Integer rateKbps, String status);

    List<DataSession> findByAccountOrderByStartedAtDescIdDesc(String account);

    java.util.Optional<DataSession> findFirstByAccountAndStatusOrderByStartedAtDescIdDesc(
            String account, String status);

    List<DataSession> findByStatusOrderByStartedAtDescIdDesc(String status);
}
