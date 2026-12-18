package com.jtrs.terminal.service;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtrs.terminal.domain.ActivityRecord;
import com.jtrs.terminal.domain.AlarmLog;
import com.jtrs.terminal.domain.GpsReport;
import com.jtrs.terminal.domain.MapDevice;
import com.jtrs.terminal.domain.MapSatellite;
import com.jtrs.terminal.domain.MapSpotBeam;
import com.jtrs.terminal.domain.SettingItem;
import com.jtrs.terminal.domain.SmsMessage;
import com.jtrs.terminal.domain.TerminalState;
import com.jtrs.terminal.repo.ActivityRecordRepository;
import com.jtrs.terminal.repo.AlarmLogRepository;
import com.jtrs.terminal.repo.GpsReportRepository;
import com.jtrs.terminal.repo.MapDeviceRepository;
import com.jtrs.terminal.repo.MapSatelliteRepository;
import com.jtrs.terminal.repo.MapSpotBeamRepository;
import com.jtrs.terminal.repo.SettingItemRepository;
import com.jtrs.terminal.repo.SmsMessageRepository;
import com.jtrs.terminal.repo.TerminalStateRepository;
import com.jtrs.terminal.support.Defaults;
import com.jtrs.terminal.support.Times;

/** 首次启动写入演示种子数据（表非空时跳过）。 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final String MAP_SEED = "seed/map-overview.json";

    private final TerminalStateRepository stateRepo;
    private final GpsReportRepository gpsRepo;
    private final ActivityRecordRepository recordRepo;
    private final SmsMessageRepository smsRepo;
    private final SettingItemRepository settingRepo;
    private final MapDeviceRepository mapDeviceRepo;
    private final MapSatelliteRepository mapSatelliteRepo;
    private final MapSpotBeamRepository mapSpotBeamRepo;
    private final AlarmLogRepository alarmRepo;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tx;

    public DataSeeder(TerminalStateRepository stateRepo, GpsReportRepository gpsRepo,
            ActivityRecordRepository recordRepo, SmsMessageRepository smsRepo,
            SettingItemRepository settingRepo, MapDeviceRepository mapDeviceRepo,
            MapSatelliteRepository mapSatelliteRepo, MapSpotBeamRepository mapSpotBeamRepo,
            AlarmLogRepository alarmRepo,
            ObjectMapper objectMapper, PlatformTransactionManager txManager) {
        this.stateRepo = stateRepo;
        this.gpsRepo = gpsRepo;
        this.recordRepo = recordRepo;
        this.smsRepo = smsRepo;
        this.settingRepo = settingRepo;
        this.mapDeviceRepo = mapDeviceRepo;
        this.mapSatelliteRepo = mapSatelliteRepo;
        this.mapSpotBeamRepo = mapSpotBeamRepo;
        this.alarmRepo = alarmRepo;
        this.objectMapper = objectMapper;
        this.tx = new TransactionTemplate(txManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(status -> {
            seedState();
            seedGps();
            seedRecords();
            seedSms();
            seedSettings();
            seedMap();
            seedAlarms();
        });
    }

    private void seedState() {
        if (stateRepo.findById(1L).isPresent()) {
            return;
        }
        TerminalState state = new TerminalState();
        state.setId(1L);
        state.setOperator(null);
        state.setRegistration("IDLE");
        state.setPendingWillFail(false);
        state.setPendingUntil(null);
        state.setSyncTime(null);
        state.setVoiceState("IDLE");
        stateRepo.save(state);
    }

    private void seedGps() {
        if (gpsRepo.findById(1L).isPresent()) {
            return;
        }
        GpsReport gps = new GpsReport();
        gps.setId(1L);
        gps.setNetwork("BGAN");
        gps.setProvider("Galaxy 1 Communications LLC");
        gps.setIp("192.168.0.1");
        gps.setPosition("N31°21′ E121°35′");
        gps.setGpsTime("17:32:42 UTC");
        gps.setSoftwareVersion("3.6.3.3");
        gps.setFix("3D 定位");
        gps.setLevel("−68 dBm");
        gps.setSnr("12.6 dB");
        gps.setGnss("GPS + GLONASS");
        gps.setGnssCount(11);
        gps.setStrengthPercent(57.1);
        gps.setTerminalState("待注册");
        gpsRepo.save(gps);
    }

    private void seedAlarms() {
        if (alarmRepo.count() > 0) {
            return;
        }
        LocalDateTime base = LocalDateTime.now().withNano(0);
        alarm("ERR_SYS", "warn", "内存占用超过 85%，建议清理缓存或重启设备。", base.minusMinutes(37));
        alarm("ERR_AUTH", "error", "传输保密密钥 TSK6 校验失败，重试次数达到上限。", base.minusMinutes(26));
        alarm("ERR_CONN", "error", "目标电台 192.168.1.100 连接超时，请检查物理链路。", base.minusMinutes(11));
        alarm("ERR_TEST", "warn", "链路状态自检：模拟告警推送验证。", base.minusMinutes(2));
        alarm("ERR_WS", "error", "WebSocket 告警推送验证。", base.minusSeconds(35));
    }

    private void alarm(String code, String level, String message, LocalDateTime time) {
        AlarmLog item = new AlarmLog();
        item.setCode(code);
        item.setLevel(level);
        item.setMessage(message);
        item.setTime(time);
        alarmRepo.save(item);
    }

    private void seedRecords() {
        if (recordRepo.count() > 0) {
            return;
        }
        // 按时间升序写入，保证 id 自增顺序与时间一致
        record("短信", "2026-11-25 13:40:00", "呼入", "接收短信", "9002", "已接收", null,
                "请各终端保持通信链路畅通，整点上报位置。");
        record("电话", "2026-11-25 13:48:26", "呼出", "主动呼出", "9003", "正常挂断", 76, null);
        record("短信", "2026-11-25 13:52:18", "呼入", "接收短信", "9003", "已接收", null,
                "语音测试完成，接收清晰。");
        record("电话", "2026-11-25 13:54:30", "呼入", "来电接听", "9002", "正常挂断", 42, null);
        record("数据", "2026-11-25 13:55:00", "—", "建立数据连接", "64 kbps", "已连接", null, null);
        record("数据", "2026-11-25 13:56:00", "—", "断开数据连接", "64 kbps", "已断开", null, null);
    }

    private void record(String type, String time, String direction, String event, String peer, String status,
            Integer durationSeconds, String body) {
        ActivityRecord item = new ActivityRecord();
        item.setType(type);
        item.setTime(LocalDateTime.parse(time, Times.PATTERN));
        item.setDirection(direction);
        item.setEvent(event);
        item.setPeer(peer);
        item.setStatus(status);
        item.setDurationSeconds(durationSeconds);
        item.setBody(body);
        recordRepo.save(item);
    }

    private void seedSms() {
        if (smsRepo.count() > 0) {
            return;
        }
        // 先写 9002（id=1），再写 9003（id=2），与前端演示数据一致
        sms("in", "9002", "请各终端保持通信链路畅通，整点上报位置。", "2026-11-25 13:40:00", true);
        sms("in", "9003", "语音测试完成，接收清晰。", "2026-11-25 13:52:18", false);
    }

    private void sms(String box, String peer, String body, String time, boolean read) {
        SmsMessage message = new SmsMessage();
        message.setBox(box);
        message.setPeer(peer);
        message.setBody(body);
        message.setTime(LocalDateTime.parse(time, Times.PATTERN));
        message.setRead(read);
        message.setStar(false);
        smsRepo.save(message);
    }

    private void seedSettings() {
        Defaults.SETTINGS.forEach((key, value) -> {
            if (!settingRepo.findById(key).isPresent()) {
                settingRepo.save(new SettingItem(key, value));
            }
        });
    }

    /** 地图数据：卫星、点波束、终端位置（种子文件在 resources/seed/map-overview.json）。 */
    private void seedMap() {
        if (mapSatelliteRepo.count() > 0 || mapSpotBeamRepo.count() > 0 || mapDeviceRepo.count() > 0) {
            return;
        }
        try (InputStream in = new ClassPathResource(MAP_SEED).getInputStream()) {
            JsonNode root = objectMapper.readTree(in);
            seedMapDevice(root.path("device"));
            root.path("satellites").forEach(node -> mapSatelliteRepo.save(toSatellite(node)));
            root.path("spotBeamsB").forEach(node -> mapSpotBeamRepo.save(toSpotBeam(node)));
            root.path("spotBeamsG").forEach(node -> mapSpotBeamRepo.save(toSpotBeam(node)));
        } catch (IOException e) {
            throw new IllegalStateException("地图种子数据加载失败：" + MAP_SEED, e);
        }
    }

    private void seedMapDevice(JsonNode node) {
        MapDevice device = new MapDevice();
        device.setId(1L);
        device.setLongitude(node.path("longitude").asDouble());
        device.setLatitude(node.path("latitude").asDouble());
        device.setAltitude(node.path("altitude").asDouble());
        device.setSatelliteId(node.path("satelliteId").asLong());
        device.setCreateTime(text(node, "createTime"));
        mapDeviceRepo.save(device);
    }

    private MapSatellite toSatellite(JsonNode node) {
        MapSatellite satellite = new MapSatellite();
        satellite.setId(node.path("id").asLong());
        satellite.setName(text(node, "name"));
        satellite.setTrack(text(node, "track"));
        satellite.setIsUse(node.path("isUse").asInt());
        satellite.setFrequency(node.path("frequency").asLong());
        satellite.setLocation(text(node, "location"));
        satellite.setBearing(node.path("bearing").asDouble());
        satellite.setElevation(node.path("elevation").asDouble());
        return satellite;
    }

    private MapSpotBeam toSpotBeam(JsonNode node) {
        MapSpotBeam beam = new MapSpotBeam();
        beam.setId(node.path("id").asLong());
        beam.setSpotBeamId(node.path("spotBeamId").asInt());
        beam.setSatelliteId(node.path("satelliteId").asLong());
        beam.setSystemType(text(node, "systemType"));
        beam.setBeamType(node.path("beamType").asInt());
        beam.setPosition(text(node, "position"));
        beam.setFwdFreq(text(node, "fwdFreq"));
        beam.setRetFreq(text(node, "retFreq"));
        beam.setUpdateTime(text(node, "updateTime"));
        return beam;
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }
}
