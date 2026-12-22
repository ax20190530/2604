package com.jtrs.basestation.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.BaseTerminal;

public interface BaseTerminalRepository extends JpaRepository<BaseTerminal, Long> {

    Optional<BaseTerminal> findByAccount(String account);

    List<BaseTerminal> findAllByOrderByLastSeenDescIdDesc();
}
