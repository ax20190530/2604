package com.jtrs.basestation.api;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.service.MapService;

@Tag(name = "地图数据", description = "基站视角的卫星覆盖与终端位置地图数据")
@RestController
@RequestMapping("/api/map")
public class MapController {

    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    @Operation(summary = "获取卫星覆盖与终端位置", description = "返回卫星列表、B/G 体制点波束覆盖区，以及已上报位置的终端列表（含经纬度、在线/注册状态与资源分配）")
    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return mapService.overview();
    }
}
