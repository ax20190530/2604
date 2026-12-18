package com.jtrs.terminal.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.RecordView;
import com.jtrs.terminal.service.TerminalService;

@Tag(name = "通信台账", description = "通话与短消息通信明细记录的查询")
@RestController
@RequestMapping("/api/records")
public class RecordsController {

    private final TerminalService terminalService;

    public RecordsController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    @Operation(summary = "查询通信台账", description = "按类型、方向与关键字筛选通信记录列表")
    @GetMapping
    public List<RecordView> list(
            @Parameter(description = "记录类型：call 通话、sms 短信") @RequestParam(required = false) String type,
            @Parameter(description = "通信方向：in 入向、out 出向") @RequestParam(required = false) String direction,
            @Parameter(description = "关键字，匹配对端号码等内容") @RequestParam(required = false) String query) {
        return terminalService.queryRecords(type, direction, query);
    }

    @Operation(summary = "获取台账详情", description = "按记录 ID 查询单条通信记录的完整信息")
    @GetMapping("/{id}")
    public RecordView detail(@Parameter(description = "通信记录 ID") @PathVariable long id) {
        return terminalService.queryRecord(id);
    }
}
