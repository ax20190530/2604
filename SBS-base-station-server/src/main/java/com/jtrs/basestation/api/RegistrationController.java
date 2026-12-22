package com.jtrs.basestation.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.RegistrationRecord;
import com.jtrs.basestation.service.StationService;

@Tag(name = "注册管理", description = "终端网络注册受理记录")
@RestController
@RequestMapping("/api/registrations")
public class RegistrationController {

    private final StationService stationService;

    public RegistrationController(StationService stationService) {
        this.stationService = stationService;
    }

    @Operation(summary = "查询注册记录", description = "按时间倒序返回全部终端注册受理记录（含资源分配结果与失败原因）")
    @GetMapping
    public List<RegistrationRecord> list() {
        return stationService.listRegistrations();
    }
}
