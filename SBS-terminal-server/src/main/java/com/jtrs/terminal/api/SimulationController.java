package com.jtrs.terminal.api;

import java.util.Map;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.service.TerminalService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 模拟控制：手动触发一次模拟来电 / 模拟收信（后台另有定时任务自动触发）。 */
@Tag(name = "模拟控制", description = "手动触发模拟来电与模拟收信，便于演示与联调")
@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final TerminalService terminalService;

    public SimulationController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Operation(
            summary = "手动触发模拟事件",
            description = "type=call 模拟一通来电（当前存在通话时返回 409）；type=sms 模拟一条上行短信。"
                    + "后台在注册完成后也会按固定间隔自动触发这两类事件。")
    @PostMapping("/trigger")
    public AppState trigger(@RequestBody Map<String, String> payload) {
        return terminalService.triggerSimulation(payload.get("type"));
    }
}
