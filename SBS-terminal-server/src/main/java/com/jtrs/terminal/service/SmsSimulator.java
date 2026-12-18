package com.jtrs.terminal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.jtrs.terminal.dto.AppState;

/**
 * 后台模拟收信：网络注册完成后，定时生成一条上行短信，用于演示收件箱自动到达。
 * 间隔与初始延迟可通过 jtrs.sms.simulate-* 配置覆盖。
 */
@Component
public class SmsSimulator {

    private static final Logger log = LoggerFactory.getLogger(SmsSimulator.class);

    private final TerminalService terminalService;

    public SmsSimulator(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Scheduled(
            initialDelayString = "${jtrs.sms.simulate-initial-delay-ms:20000}",
            fixedDelayString = "${jtrs.sms.simulate-interval-ms:45000}")
    public void simulateInboundSms() {
        try {
            AppState state = terminalService.snapshot();
            if (state.registration() == null || !"ready".equals(state.registration().status())) {
                return;
            }
            terminalService.simulateInboundSms();
            log.debug("后台已模拟一条上行短信");
        } catch (RuntimeException ex) {
            log.warn("后台模拟收信失败：{}", ex.getMessage());
        }
    }
}
