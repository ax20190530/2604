package com.jtrs.basestation.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.Alarm;
import com.jtrs.basestation.service.AlarmService;

@Tag(name = "告警中心", description = "基站告警查询、确认与自动恢复")
@RestController
@RequestMapping("/api/alarms")
public class AlarmController {

    private final AlarmService alarmService;

    public AlarmController(AlarmService alarmService) {
        this.alarmService = alarmService;
    }

    @Operation(summary = "查询告警列表", description = "按时间倒序返回告警，可通过 status 过滤 OPEN / ACKED / CLEARED；不传返回全部")
    @GetMapping
    public List<Alarm> list(@RequestParam(required = false) String status) {
        return alarmService.list(status);
    }

    @Operation(summary = "确认单条告警", description = "将未确认告警置为已确认并写入操作审计；已恢复或已确认的告警返回 409")
    @PostMapping("/{id}/ack")
    public Alarm ack(@Parameter(description = "告警 ID") @PathVariable long id,
            @RequestAttribute("consoleAccount") String operator) {
        return alarmService.ack(id, operator);
    }

    @Operation(summary = "确认全部未处理告警", description = "批量确认当前所有 OPEN 状态告警，返回本次确认的告警列表")
    @PostMapping("/ack-all")
    public List<Alarm> ackAll(@RequestAttribute("consoleAccount") String operator) {
        return alarmService.ackAll(operator);
    }
}
