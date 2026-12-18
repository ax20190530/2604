package com.jtrs.terminal.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.service.TerminalService;

@Tag(name = "数据连接", description = "卫星数据业务链路的建立与断开")
@RestController
@RequestMapping("/api/data")
public class DataController {

    private final TerminalService terminalService;

    public DataController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Operation(summary = "建立数据连接", description = "按指定速率申请并建立卫星数据链路")
    @PostMapping("/{rate}/connect")
    public AppState connect(@Parameter(description = "数据速率（bps）") @PathVariable int rate) {
        return terminalService.connectData(rate);
    }

    @Operation(summary = "断开数据连接", description = "释放当前卫星数据链路")
    @PostMapping("/{rate}/disconnect")
    public AppState disconnect(@Parameter(description = "数据速率（bps）") @PathVariable int rate) {
        return terminalService.disconnectData(rate);
    }
}
