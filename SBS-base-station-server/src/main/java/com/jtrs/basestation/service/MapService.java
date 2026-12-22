package com.jtrs.basestation.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.annotation.PostConstruct;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * 基站侧地图数据：卫星星座与点波束波束覆盖区来自 resources/seed/map-overview.json（与终端侧同一套 BGAN 星座种子），
 * 终端位置来自各终端登录/注册时上报并存入 bs_terminal 的经纬度。
 */
@Service
public class MapService {

    private static final String SEED_PATH = "seed/map-overview.json";

    private final ObjectMapper objectMapper;
    private final StationService stationService;

    private List<Map<String, Object>> satellites = new ArrayList<>();
    private List<Map<String, Object>> spotBeamsB = new ArrayList<>();
    private List<Map<String, Object>> spotBeamsG = new ArrayList<>();

    public MapService(ObjectMapper objectMapper, StationService stationService) {
        this.objectMapper = objectMapper;
        this.stationService = stationService;
    }

    @PostConstruct
    public void loadSeed() {
        try (InputStream in = new ClassPathResource(SEED_PATH).getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            satellites = convertList(root.get("satellites"));
            spotBeamsB = convertList(root.get("spotBeamsB"));
            spotBeamsG = convertList(root.get("spotBeamsG"));
        } catch (IOException ex) {
            throw new IllegalStateException("加载基站地图种子失败：" + SEED_PATH + "，" + ex.getMessage(), ex);
        }
    }

    /** 基站视角地图总览：卫星、B/G 体制点波束、已上报位置的终端列表。 */
    public Map<String, Object> overview() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("serverTime", System.currentTimeMillis());
        map.put("satellites", satellites);
        map.put("spotBeamsB", spotBeamsB);
        map.put("spotBeamsG", spotBeamsG);
        map.put("terminals", stationService.listMapTerminals());
        return map;
    }

    private List<Map<String, Object>> convertList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return new ArrayList<>();
        }
        return objectMapper.convertValue(node, new TypeReference<List<Map<String, Object>>>() {
        });
    }
}
