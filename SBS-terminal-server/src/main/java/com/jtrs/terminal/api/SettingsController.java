package com.jtrs.terminal.api;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.dto.ReportView;
import com.jtrs.terminal.service.TerminalService;

@Tag(name = "参数设置", description = "演示参数读取与保存，附带 GPS 链路读数")
@RestController
@RequestMapping("/api")
public class SettingsController {

    private final TerminalService terminalService;

    public SettingsController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Operation(summary = "获取演示配置", description = "读取当前终端演示参数配置项")
    @GetMapping("/settings")
    public Map<String, String> settings() {
        return terminalService.settings();
    }

    @Operation(summary = "保存演示配置", description = "按提交的键值对更新演示参数配置")
    @PutMapping("/settings")
    public AppState updateSettings(@RequestBody(required = false) Map<String, Object> payload) {
        return terminalService.updateSettings(payload);
    }

    @Operation(summary = "获取 GPS 与卫星链路读数", description = "返回定位坐标、卫星方位与链路质量等读数")
    @GetMapping("/gps")
    public ReportView gps() {
        return terminalService.gpsReport();
    }
}
