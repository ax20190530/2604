package com.jtrs.basestation.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.CallSession;

public interface CallSessionRepository extends JpaRepository<CallSession, Long> {

    List<CallSession> findAllByOrderByStartedAtDescIdDesc();

    Optional<CallSession> findFirstByAccountAndStatusInOrderByStartedAtDescIdDesc(
            String account, Collection<String> statuses);

    Optional<CallSession> findFirstByAccountAndStatusOrderByStartedAtDescIdDesc(String account, String status);

    List<CallSession> findByAccountOrderByStartedAtDescIdDesc(String account);

    List<CallSession> findByStatusInOrderByStartedAtDescIdDesc(Collection<String> statuses);
}
