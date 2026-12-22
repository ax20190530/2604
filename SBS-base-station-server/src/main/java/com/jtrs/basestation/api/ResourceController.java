package com.jtrs.basestation.api;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.service.ResourceService;

@Tag(name = "资源池", description = "基站 16 条信道资源的实时占用与活跃业务")
@RestController
@RequestMapping("/api/resources")
public class ResourceController {

    private final ResourceService resourceService;

    public ResourceController(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    @Operation(summary = "查询信道资源池", description = "按信道 1..16 返回占用终端、在线状态、活跃通话/数据连接与最后活跃时间")
    @GetMapping
    public Map<String, Object> overview() {
        return resourceService.overview();
    }
}
