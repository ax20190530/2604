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

/** 测试事件入口：请求基站以虚拟对端身份触发一次来电 / 短信，终端通过基站事件通道接收。 */
@Tag(name = "测试事件控制", description = "向基站触发测试来电与短信事件，便于演示与联调")
@RestController
@RequestMapping("/api/simulation")
public class SimulationController {

    private final TerminalService terminalService;

    public SimulationController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Operation(
            summary = "手动触发基站测试事件",
            description = "type=call 请求基站以虚拟对端身份呼入终端（当前存在通话时返回 409）；"
                    + "type=sms 请求基站下发一条测试短信。事件经基站 WebSocket 通道异步送达，稍后查询状态可见。")
    @PostMapping("/trigger")
    public AppState trigger(@RequestBody Map<String, String> payload) {
        return terminalService.triggerSimulation(payload.get("type"));
    }
}
