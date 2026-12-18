package com.jtrs.terminal.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.DataConnection;

public interface DataConnectionRepository extends JpaRepository<DataConnection, Long> {

    Optional<DataConnection> findByRate(Integer rate);

    List<DataConnection> findAllByOrderByRateAsc();
}
