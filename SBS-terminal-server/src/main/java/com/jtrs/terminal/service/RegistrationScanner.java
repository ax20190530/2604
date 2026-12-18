package com.jtrs.terminal.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 后台每 200ms 扫描一次注册请求，独立 Bean 保证事务代理生效。 */
@Component
public class RegistrationScanner {

    private final TerminalService terminalService;

    public RegistrationScanner(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Scheduled(fixedDelay = 200)
    public void scan() {
        try {
            terminalService.completePendingRegistrations();
        } catch (RuntimeException ignored) {
            // 扫描失败不中断后续调度
        }
    }
}
