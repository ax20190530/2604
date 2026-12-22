package com.jtrs.basestation.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.DataSession;
import com.jtrs.basestation.service.StationService;

@Tag(name = "数据连接台账", description = "基站侧数据连接会话查询")
@RestController
@RequestMapping("/api/data-sessions")
public class DataSessionController {

    private final StationService stationService;

    public DataSessionController(StationService stationService) {
        this.stationService = stationService;
    }

    @Operation(summary = "查询数据连接会话", description = "按时间倒序返回全部数据连接会话（含速率、时长与估算流量）")
    @GetMapping
    public List<DataSession> list() {
        return stationService.listDataSessions();
    }
}
