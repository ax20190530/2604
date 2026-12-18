package com.jtrs.terminal.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.service.TerminalService;

@Tag(name = "终端状态与网络注册", description = "终端整机状态快照与卫星网络注册流程")
@RestController
@RequestMapping("/api")
public class StateController {

    private final TerminalService terminalService;

    public StateController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Operation(summary = "获取终端完整状态", description = "返回信号、注册、通话、数据连接等整机状态快照")
    @GetMapping("/state")
    public AppState state() {
        return terminalService.snapshot();
    }

    public static class RegistrationRequest {
        private Boolean failNext;

        public Boolean getFailNext() {
            return failNext;
        }

        public void setFailNext(Boolean failNext) {
            this.failNext = failNext;
        }
    }

    @Operation(summary = "发起网络注册", description = "提交卫星网络注册，可传入 failNext=true 模拟一次注册失败")
    @PostMapping("/registration")
    public AppState register(@RequestBody(required = false) RegistrationRequest request) {
        boolean failNext = request != null && Boolean.TRUE.equals(request.getFailNext());
        return terminalService.submitRegistration(failNext);
    }

    /** 重置注册状态（已注册 / 失败 → 待注册），用于重新注册 */
    @Operation(summary = "重置注册状态", description = "将已注册或失败状态重置为待注册，便于重新注册")
    @PostMapping("/registration/reset")
    public AppState resetRegistration() {
        return terminalService.resetRegistration();
    }
}
