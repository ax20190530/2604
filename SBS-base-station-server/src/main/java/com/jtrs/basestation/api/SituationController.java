package com.jtrs.basestation.api;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.service.SituationService;

@Tag(name = "运行态势", description = "操作台首页态势快照：当前指标、信道资源、活跃会话、未处理告警与最近事件")
@RestController
@RequestMapping("/api/situation")
public class SituationController {

    private final SituationService situationService;

    public SituationController(SituationService situationService) {
        this.situationService = situationService;
    }

    @Operation(summary = "获取运行态势快照", description = "一次返回当前在线/注册终端、信道占用、活跃通话/数据、未处理告警与最近 30 条实时事件")
    @GetMapping
    public Map<String, Object> snapshot() {
        return situationService.snapshot();
    }
}
