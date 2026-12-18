package com.jtrs.terminal.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.jtrs.terminal.dto.AppState;

/**
 * 后台模拟来电：网络注册完成后定时生成一通来电。
 * 已有通话或来电未接听时，incomingCall 会返回 409，这里直接忽略，不会重复打扰。
 */
@Component
public class CallSimulator {

    private static final Logger log = LoggerFactory.getLogger(CallSimulator.class);

    private final TerminalService terminalService;

    public CallSimulator(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Scheduled(
            initialDelayString = "${jtrs.simulation.call-initial-delay-ms:45000}",
            fixedDelayString = "${jtrs.simulation.call-interval-ms:90000}")
    public void simulateIncomingCall() {
        try {
            AppState state = terminalService.snapshot();
            if (state.registration() == null || !"ready".equals(state.registration().status())) {
                return;
            }
            terminalService.incomingCall();
            log.debug("后台已模拟一通来电");
        } catch (RuntimeException ex) {
            log.debug("本次模拟来电跳过：{}", ex.getMessage());
        }
    }
}
