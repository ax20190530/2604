package com.jtrs.basestation.api;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.service.StationService;
import com.jtrs.basestation.service.TimelineService;

@Tag(name = "终端管理", description = "基站归户的终端档案、在线状态、终端时间线与强制释放")
@RestController
@RequestMapping("/api/terminals")
public class TerminalController {

    private final StationService stationService;
    private final TimelineService timelineService;

    public TerminalController(StationService stationService, TimelineService timelineService) {
        this.stationService = stationService;
        this.timelineService = timelineService;
    }

    @Operation(summary = "查询终端列表", description = "返回所有接入过基站的终端及其注册/在线状态")
    @GetMapping
    public List<BaseTerminal> list() {
        return stationService.listTerminals();
    }

    @Operation(summary = "查询终端详情时间线", description = "返回终端档案、当前活跃通话/数据，以及注册/通话/短信/数据/告警/操作审计的聚合时间线")
    @GetMapping("/{account}/timeline")
    public Map<String, Object> timeline(@Parameter(description = "终端账号") @PathVariable String account) {
        return timelineService.timeline(account);
    }

    @Operation(summary = "强制释放终端注册资源", description = "释放终端占用的卫星/波束/信道并通知终端复位注册状态；存在进行中通话或活跃数据连接时返回 409")
    @PostMapping("/{account}/release")
    public BaseTerminal release(@Parameter(description = "终端账号") @PathVariable String account,
            @RequestAttribute("consoleAccount") String operator) {
        return stationService.forceRelease(account, operator);
    }
}
