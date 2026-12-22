package com.jtrs.basestation.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** 按秒计费调度：通话 0.50/秒（终端呼出）、数据 0.01/(kbps·秒)，余额耗尽自动中断业务。 */
@Service
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);

    private final StationService stationService;

    public BillingService(StationService stationService) {
        this.stationService = stationService;
    }

    @Scheduled(fixedDelay = 1000L, initialDelay = 1000L)
    public void tick() {
        try {
            stationService.billingTick();
        } catch (RuntimeException ex) {
            log.warn("计费调度执行失败：{}", ex.getMessage());
        }
    }
}
