package com.jtrs.basestation.api;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.service.StationService;

@Tag(name = "操作台总览", description = "基站运行总览统计与最近业务记录")
@RestController
@RequestMapping("/api")
public class OverviewController {

    private final StationService stationService;

    public OverviewController(StationService stationService) {
        this.stationService = stationService;
    }

    @Operation(summary = "获取运行总览", description = "返回在线/注册终端数、注册记录、通话、短信、数据连接统计及最近记录")
    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return stationService.overview();
    }
}
