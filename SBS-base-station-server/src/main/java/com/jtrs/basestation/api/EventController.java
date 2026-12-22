package com.jtrs.basestation.api;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.service.ConsoleEventService;

@Tag(name = "实时事件", description = "操作台实时事件缓冲查询（配合 WebSocket /ws/console-events）")
@RestController
@RequestMapping("/api/events")
public class EventController {

    private final ConsoleEventService consoleEventService;

    public EventController(ConsoleEventService consoleEventService) {
        this.consoleEventService = consoleEventService;
    }

    @Operation(summary = "查询最近实时事件", description = "返回内存中最近的业务事件（最多 60 条，新的在前），服务重启后清空")
    @GetMapping("/recent")
    public List<Map<String, Object>> recent(@RequestParam(required = false, defaultValue = "30") int limit) {
        return consoleEventService.recent(limit);
    }
}
