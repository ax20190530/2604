package com.jtrs.terminal.api;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AlarmView;
import com.jtrs.terminal.service.AlarmService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 系统告警日志查询与清空。 */
@Tag(name = "系统告警", description = "顶部栏告警弹层的数据来源")
@RestController
@RequestMapping("/api/alarms")
public class AlarmController {

    private final AlarmService alarmService;

    public AlarmController(AlarmService alarmService) {
        this.alarmService = alarmService;
    }

    @Operation(summary = "查询告警记录", description = "按时间倒序返回最近 60 条系统告警")
    @GetMapping
    public List<AlarmView> list() {
        return alarmService.list();
    }

    @Operation(summary = "清空告警记录", description = "删除全部历史告警，返回 204")
    @DeleteMapping
    public ResponseEntity<Void> clear() {
        alarmService.clear();
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "清空告警记录（兼容 POST）", description = "等价于 DELETE /api/alarms，便于网页调试台一键调用")
    @PostMapping("/clear")
    public ResponseEntity<Void> clearByPost() {
        alarmService.clear();
        return ResponseEntity.noContent().build();
    }
}
