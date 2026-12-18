package com.jtrs.terminal.repo;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.terminal.domain.SmsMessage;

public interface SmsMessageRepository extends JpaRepository<SmsMessage, Long> {

    List<SmsMessage> findAllByOrderByTimeDescIdDesc();

    List<SmsMessage> findByBoxOrderByTimeDescIdDesc(String box);

    List<SmsMessage> findByStarTrueOrderByTimeDescIdDesc();

    List<SmsMessage> findByBoxAndReadFalse(String box);
}
