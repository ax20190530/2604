package com.jtrs.terminal.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.TerminalState;

public interface TerminalStateRepository extends JpaRepository<TerminalState, Long> {
}
