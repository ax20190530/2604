package com.jtrs.basestation.repo;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.Alarm;

public interface AlarmRepository extends JpaRepository<Alarm, Long> {

    List<Alarm> findAllByOrderByCreatedAtDescIdDesc();

    List<Alarm> findByStatusOrderByCreatedAtDescIdDesc(String status);

    List<Alarm> findByStatusInOrderByCreatedAtDescIdDesc(Collection<String> statuses);

    List<Alarm> findByAccountOrderByCreatedAtDescIdDesc(String account);

    List<Alarm> findByTypeAndAccountAndStatusInOrderByCreatedAtDescIdDesc(
            String type, String account, Collection<String> statuses);

    List<Alarm> findByTypeAndAccountIsNullAndStatusInOrderByCreatedAtDescIdDesc(
            String type, Collection<String> statuses);

    long countByStatus(String status);
}
