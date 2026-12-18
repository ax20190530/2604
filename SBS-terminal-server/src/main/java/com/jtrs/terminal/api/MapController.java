package com.jtrs.terminal.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.MapOverviewView;
import com.jtrs.terminal.service.MapService;

@Tag(name = "地图数据", description = "卫星覆盖、点波束与终端位置的地图渲染数据")
@RestController
@RequestMapping("/api/map")
public class MapController {

    private final MapService mapService;

    public MapController(MapService mapService) {
        this.mapService = mapService;
    }

    /** 地图概览：卫星列表、B/G 体制点波束、终端位置 */
    @Operation(summary = "获取卫星与点波束数据", description = "返回卫星列表、B/G 体制点波束及终端位置，用于地图概览")
    @GetMapping("/overview")
    public MapOverviewView overview() {
        return mapService.overview();
    }
}
