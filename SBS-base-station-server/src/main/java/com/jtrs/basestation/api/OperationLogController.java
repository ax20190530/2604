package com.jtrs.basestation.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.OperationLog;
import com.jtrs.basestation.service.OperationLogService;

@Tag(name = "操作审计", description = "操作台值班员关键操作留痕（呼叫、挂断、下发短信、强制释放、告警确认）")
@RestController
@RequestMapping("/api/operation-logs")
public class OperationLogController {

    private final OperationLogService operationLogService;

    public OperationLogController(OperationLogService operationLogService) {
        this.operationLogService = operationLogService;
    }

    @Operation(summary = "查询操作审计日志", description = "按时间倒序返回操作员、动作、目标与说明")
    @GetMapping
    public List<OperationLog> list() {
        return operationLogService.list();
    }
}
