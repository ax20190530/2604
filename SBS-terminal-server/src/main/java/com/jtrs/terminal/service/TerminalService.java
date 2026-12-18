package com.jtrs.terminal.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jtrs.terminal.auth.AuthService;
import com.jtrs.terminal.domain.ActivityRecord;
import com.jtrs.terminal.domain.DataConnection;
import com.jtrs.terminal.domain.GpsReport;
import com.jtrs.terminal.domain.SettingItem;
import com.jtrs.terminal.domain.SmsMessage;
import com.jtrs.terminal.domain.TerminalState;
import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.dto.LoginResponse;
import com.jtrs.terminal.dto.RecordView;
import com.jtrs.terminal.dto.ReportView;
import com.jtrs.terminal.dto.SmsView;
import com.jtrs.terminal.repo.ActivityRecordRepository;
import com.jtrs.terminal.repo.DataConnectionRepository;
import com.jtrs.terminal.repo.GpsReportRepository;
import com.jtrs.terminal.repo.SettingItemRepository;
import com.jtrs.terminal.repo.SmsMessageRepository;
import com.jtrs.terminal.repo.TerminalStateRepository;
import com.jtrs.terminal.support.ApiException;
import com.jtrs.terminal.support.Defaults;
import com.jtrs.terminal.support.StateAssembler;

/**
 * 终端业务服务。所有写操作在单例锁内完成，并显式用 TransactionTemplate 包住，
 * 保证事务提交发生在释放锁之前，避免定时扫描与请求互相读到中间状态。
 */
@Service
public class TerminalService {

    private static final Object LOCK = new Object();
    private static final int RECORD_LIMIT = 200;

    private static final String REG_IDLE = "IDLE";
    private static final String REG_PENDING = "PENDING";
    private static final String REG_READY = "READY";
    private static final String REG_FAILED = "FAILED";

    private static final String VOICE_IDLE = "IDLE";
    private static final String VOICE_INCOMING = "INCOMING";
    private static final String VOICE_ACTIVE = "ACTIVE";

    private static final String STATE_PENDING = "注册中";
    private static final String STATE_FAILED = "注册失败";
    private static final String STATE_READY = "就绪";
    private static final String STATE_IDLE = "待注册";

    private final TerminalStateRepository stateRepo;
    private final GpsReportRepository gpsRepo;
    private final ActivityRecordRepository recordRepo;
    private final SmsMessageRepository smsRepo;
    private final DataConnectionRepository connRepo;
    private final SettingItemRepository settingRepo;
    private final StateAssembler assembler;
    private final AlarmService alarmService;
    private final AuthService authService;
    private final TransactionTemplate tx;

    public TerminalService(TerminalStateRepository stateRepo, GpsReportRepository gpsRepo,
            ActivityRecordRepository recordRepo, SmsMessageRepository smsRepo,
            DataConnectionRepository connRepo, SettingItemRepository settingRepo,
            StateAssembler assembler, AlarmService alarmService, AuthService authService,
            PlatformTransactionManager txManager) {
        this.stateRepo = stateRepo;
        this.gpsRepo = gpsRepo;
        this.recordRepo = recordRepo;
        this.smsRepo = smsRepo;
        this.connRepo = connRepo;
        this.settingRepo = settingRepo;
        this.assembler = assembler;
        this.alarmService = alarmService;
        this.authService = authService;
        this.tx = new TransactionTemplate(txManager);
    }

    /* ---------------- 读取 ---------------- */

    public AppState snapshot() {
        return inTx(this::build);
    }

    public List<RecordView> queryRecords(String type, String direction, String query) {
        return inTx(() -> {
            String kind = trim(type);
            String dir = trim(direction);
            String trimmedQuery = trim(query);
            String keyword = trimmedQuery == null ? null : trimmedQuery.toLowerCase(Locale.ROOT);
            List<ActivityRecord> matched = new ArrayList<>();
            for (ActivityRecord record : recordRepo.findAllByOrderByTimeDescIdDesc()) {
                if (kind != null && !kind.equals(record.getType())) {
                    continue;
                }
                if (dir != null && !dir.equals(record.getDirection())) {
                    continue;
                }
                if (keyword != null && !matches(record, keyword)) {
                    continue;
                }
                matched.add(record);
                if (matched.size() >= RECORD_LIMIT) {
                    break;
                }
            }
            return assembler.recordViews(matched);
        });
    }

    public RecordView queryRecord(long id) {
        return inTx(() -> assembler.recordViews(Collections.singletonList(requireRecord(id))).get(0));
    }

    public List<SmsView> listSms(String box) {
        String folder = trim(box);
        if (folder != null && !Arrays.asList("in", "out", "star").contains(folder)) {
            throw ApiException.badRequest("未知的短信分类：" + folder);
        }
        return inTx(() -> {
            List<SmsMessage> messages;
            if (folder == null) {
                messages = smsRepo.findAllByOrderByTimeDescIdDesc();
            } else if ("star".equals(folder)) {
                messages = smsRepo.findByStarTrueOrderByTimeDescIdDesc();
            } else {
                messages = smsRepo.findByBoxOrderByTimeDescIdDesc(folder);
            }
            return assembler.smsViews(messages);
        });
    }

    public Map<String, String> settings() {
        return inTx(this::settingsMap);
    }

    public ReportView gpsReport() {
        return inTx(() -> assembler.report(loadGps()));
    }

    /* ---------------- 登录 / 登出 ---------------- */

    public LoginResponse login(String account) {
        return inTx(() -> {
            TerminalState state = loadState();
            state.setOperator(account);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);
            String token = authService.issue(account);
            return new LoginResponse(token, build());
        });
    }

    public void logout(String token) {
        inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_IDLE.equals(state.getVoiceState())) {
                ActivityRecord session = state.getSessionRecordId() == null ? null
                        : recordRepo.findById(state.getSessionRecordId()).orElse(null);
                if (session != null) {
                    session.setStatus("会话已结束");
                    if (VOICE_ACTIVE.equals(state.getVoiceState()) && state.getStartedAt() != null) {
                        session.setDurationSeconds(elapsedSeconds(state.getStartedAt()));
                    }
                    recordRepo.save(session);
                }
            }
            state.setVoiceState(VOICE_IDLE);
            state.setSessionRecordId(null);
            state.setStartedAt(null);
            state.setNumber(null);
            state.setPeer(null);
            state.setDirection(null);
            state.setRegistration(REG_IDLE);
            state.setPendingUntil(null);
            state.setPendingWillFail(false);
            state.setOperator(null);
            state.setSyncTime(null);
            stateRepo.save(state);

            GpsReport gps = loadGps();
            gps.setTerminalState(STATE_IDLE);
            gpsRepo.save(gps);

            connRepo.deleteAll();
            return null;
        });
        authService.revoke(token);
    }

    /* ---------------- 网络注册 ---------------- */

    public AppState submitRegistration(boolean failNext) {
        return inTx(() -> {
            TerminalState state = loadState();
            if (!REG_IDLE.equals(state.getRegistration()) && !REG_FAILED.equals(state.getRegistration())) {
                throw ApiException.conflict("当前状态不可发起注册");
            }
            state.setRegistration(REG_PENDING);
            state.setPendingWillFail(failNext);
            state.setPendingUntil(Instant.now().plusMillis(850));
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);

            GpsReport gps = loadGps();
            gps.setTerminalState(STATE_PENDING);
            gpsRepo.save(gps);
            return build();
        });
    }

    /** 定时扫描：把到期的注册请求落成 READY / FAILED。 */
    public void completePendingRegistrations() {
        inTx(() -> {
            TerminalState state = loadState();
            if (!REG_PENDING.equals(state.getRegistration())) {
                return null;
            }
            Instant until = state.getPendingUntil();
            if (until == null || until.isAfter(Instant.now())) {
                return null;
            }
            boolean fail = state.isPendingWillFail();
            state.setRegistration(fail ? REG_FAILED : REG_READY);
            state.setPendingWillFail(false);
            state.setPendingUntil(null);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);

            GpsReport gps = loadGps();
            gps.setTerminalState(fail ? STATE_FAILED : STATE_READY);
            gpsRepo.save(gps);
            if (fail) {
                alarmService.push("ERR_REG", "error", "网络注册失败，卫星链路未建立，请重新发起注册。");
            }
            return null;
        });
    }

    /** 重置注册状态：已注册 / 注册失败 → 待注册，用于重新发起网络注册。 */
    public AppState resetRegistration() {
        return inTx(() -> {
            TerminalState state = loadState();
            if (REG_PENDING.equals(state.getRegistration())) {
                throw ApiException.conflict("注册进行中，无法重置");
            }
            state.setRegistration(REG_IDLE);
            state.setPendingUntil(null);
            state.setPendingWillFail(false);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);

            GpsReport gps = loadGps();
            gps.setTerminalState(STATE_IDLE);
            gpsRepo.save(gps);
            return build();
        });
    }

    /* ---------------- 话音 ---------------- */

    public AppState dial(String number) {
        String target = trim(number);
        if (target == null) {
            throw ApiException.badRequest("请输入被叫号码");
        }
        return inTx(() -> {
            TerminalState state = loadState();
            requireVoiceIdle(state, "当前存在通话，无法拨号");
            ActivityRecord record = newRecord("电话", "呼出", "主动呼出", target, "通话中", null);
            state.setVoiceState(VOICE_ACTIVE);
            state.setNumber(target);
            state.setPeer(target);
            state.setDirection("呼出");
            state.setStartedAt(Instant.now());
            state.setSessionRecordId(record.getId());
            stateRepo.save(state);
            return build();
        });
    }

    public AppState incomingCall() {        return inTx(() -> {
            TerminalState state = loadState();
            requireVoiceIdle(state, "当前存在通话，无法接入新来电");
            ActivityRecord record = newRecord("电话", "呼入", "来电呼入", "9002", "等待接听", null);
            state.setVoiceState(VOICE_INCOMING);
            state.setNumber("9002");
            state.setPeer("9002");
            state.setDirection("呼入");
            state.setStartedAt(null);
            state.setSessionRecordId(record.getId());
            stateRepo.save(state);
            return build();
        });
    }

    public AppState answerCall() {
        return inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_INCOMING.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有待接来电");
            }
            ActivityRecord session = requireSession(state);
            session.setEvent("来电接听");
            session.setStatus("通话中");
            recordRepo.save(session);

            state.setVoiceState(VOICE_ACTIVE);
            state.setStartedAt(Instant.now());
            state.setDirection("呼入");
            state.setPeer("9002");
            state.setNumber("9002");
            stateRepo.save(state);
            return build();
        });
    }

    public AppState rejectCall() {
        return inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_INCOMING.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有待接来电");
            }
            ActivityRecord session = requireSession(state);
            session.setEvent("拒绝来电");
            session.setStatus("已拒接");
            recordRepo.save(session);

            state.setVoiceState(VOICE_IDLE);
            state.setSessionRecordId(null);
            state.setStartedAt(null);
            stateRepo.save(state);
            return build();
        });
    }

    public AppState hangupCall() {
        return inTx(() -> {
            TerminalState state = loadState();
            if (VOICE_INCOMING.equals(state.getVoiceState())) {
                ActivityRecord session = requireSession(state);
                session.setEvent("拒绝来电");
                session.setStatus("已拒接");
                recordRepo.save(session);
                state.setVoiceState(VOICE_IDLE);
                state.setSessionRecordId(null);
                state.setStartedAt(null);
                stateRepo.save(state);
                return build();
            }
            if (!VOICE_ACTIVE.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有进行中的通话");
            }
            ActivityRecord session = requireSession(state);
            session.setStatus("正常挂断");
            session.setDurationSeconds(state.getStartedAt() == null ? 0 : elapsedSeconds(state.getStartedAt()));
            recordRepo.save(session);

            state.setVoiceState(VOICE_IDLE);
            state.setSessionRecordId(null);
            state.setStartedAt(null);
            stateRepo.save(state);
            return build();
        });
    }

    /* ---------------- 短信 ---------------- */

    public AppState sendSms(String peer, String body) {
        String target = trim(peer);
        String content = trim(body);
        if (target == null) {
            throw ApiException.badRequest("请输入短信接收终端");
        }
        if (content == null || content.length() > 70) {
            throw ApiException.badRequest("短信正文需为 1-70 个字符");
        }
        return inTx(() -> {
            SmsMessage message = new SmsMessage();
            message.setBox("out");
            message.setPeer(target);
            message.setBody(content);
            message.setTime(LocalDateTime.now());
            message.setRead(true);
            message.setStar(false);
            smsRepo.save(message);

            newRecord("短信", "呼出", "发送短信", target, "已发送", content);
            return build();
        });
    }

    public AppState receiveSms() {
        return inTx(() -> {
            SmsMessage message = new SmsMessage();
            message.setBox("in");
            message.setPeer("9002");
            message.setBody(Defaults.RECEIVE_SMS_BODY);
            message.setTime(LocalDateTime.now());
            message.setRead(false);
            message.setStar(false);
            smsRepo.save(message);

            newRecord("短信", "呼入", "接收短信", "9002", "已接收", Defaults.RECEIVE_SMS_BODY);
            return build();
        });
    }

    /**
     * 后台定时模拟一条上行短信（随机对端与正文）。
     * 收件箱超过 {@link Defaults#INBOX_LIMIT} 条时清理最旧的未收藏短信，避免演示数据无限增长。
     */
    public AppState simulateInboundSms() {
        return inTx(() -> {
            String[] peers = { "9002", "9003" };
            String[] bodies = Defaults.SIMULATED_INBOUND_BODIES;
            String peer = peers[ThreadLocalRandom.current().nextInt(peers.length)];
            String body = bodies[ThreadLocalRandom.current().nextInt(bodies.length)];

            SmsMessage message = new SmsMessage();
            message.setBox("in");
            message.setPeer(peer);
            message.setBody(body);
            message.setTime(LocalDateTime.now());
            message.setRead(false);
            message.setStar(false);
            smsRepo.save(message);

            newRecord("短信", "呼入", "接收短信", peer, "已接收", body);
            trimInbox();
            return build();
        });
    }

    /** 手动触发一次模拟事件：call=模拟来电，sms=模拟收信（后台定时任务复用同一套逻辑） */
    public AppState triggerSimulation(String type) {
        String kind = type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
        if ("call".equals(kind)) {
            return incomingCall();
        }
        if ("sms".equals(kind)) {
            return simulateInboundSms();
        }
        throw ApiException.badRequest("type 仅支持 call 或 sms");
    }

    /** 收件箱只保留最近若干条未收藏短信 */
    private void trimInbox() {
        int kept = 0;
        for (SmsMessage item : smsRepo.findByBoxOrderByTimeDescIdDesc("in")) {
            if (item.isStar()) {
                continue;
            }
            kept++;
            if (kept > Defaults.INBOX_LIMIT) {
                smsRepo.delete(item);
            }
        }
    }

    public AppState markSmsRead(long id) {
        return inTx(() -> {
            SmsMessage message = requireSms(id);
            message.setRead(true);
            smsRepo.save(message);
            return build();
        });
    }

    public AppState markSmsUnread(long id) {
        return inTx(() -> {
            SmsMessage message = requireSms(id);
            message.setRead(false);
            smsRepo.save(message);
            return build();
        });
    }

    public AppState toggleSmsStar(long id) {
        return inTx(() -> {
            SmsMessage message = requireSms(id);
            message.setStar(!message.isStar());
            smsRepo.save(message);
            return build();
        });
    }

    public AppState deleteSms(long id) {
        return inTx(() -> {
            smsRepo.delete(requireSms(id));
            return build();
        });
    }

    public AppState readAllSms() {
        return inTx(() -> {
            List<SmsMessage> unread = smsRepo.findByBoxAndReadFalse("in");
            unread.forEach(message -> message.setRead(true));
            smsRepo.saveAll(unread);
            return build();
        });
    }

    /* ---------------- 数据连接 ---------------- */

    public AppState connectData(int rate) {
        requireRate(rate);
        return inTx(() -> {
            if (connRepo.findByRate(rate).isPresent()) {
                throw ApiException.conflict(rate + " kbps 数据连接已建立");
            }
            DataConnection connection = new DataConnection();
            connection.setRate(rate);
            connection.setApn(Defaults.DATA_APN);
            connection.setConnectedAt(LocalDateTime.now());
            connRepo.save(connection);

            newRecord("数据", "—", "建立数据连接", rate + " kbps", "已连接", null);
            return build();
        });
    }

    public AppState disconnectData(int rate) {
        requireRate(rate);
        return inTx(() -> {
            DataConnection connection = connRepo.findByRate(rate)
                    .orElseThrow(() -> ApiException.conflict(rate + " kbps 数据连接未建立"));
            connRepo.delete(connection);
            newRecord("数据", "—", "断开数据连接", rate + " kbps", "已断开", null);
            return build();
        });
    }

    /* ---------------- 设置 ---------------- */

    public AppState updateSettings(Map<String, Object> payload) {
        if (payload == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return inTx(() -> {
            payload.forEach((key, value) -> {
                if (!Defaults.SETTINGS.containsKey(key)) {
                    return;
                }
                SettingItem item = settingRepo.findById(key).orElseGet(() -> new SettingItem(key, ""));
                item.setValue(value == null ? "" : String.valueOf(value));
                settingRepo.save(item);
            });
            return build();
        });
    }

    /* ---------------- 内部工具 ---------------- */

    private AppState build() {
        return assembler.assemble(loadState(), loadGps(), connRepo.findAllByOrderByRateAsc(), settingsMap(),
                smsRepo.findAllByOrderByTimeDescIdDesc(), recentRecords());
    }

    private List<ActivityRecord> recentRecords() {
        List<ActivityRecord> all = recordRepo.findAllByOrderByTimeDescIdDesc();
        return all.size() > RECORD_LIMIT ? new ArrayList<>(all.subList(0, RECORD_LIMIT)) : all;
    }

    private Map<String, String> settingsMap() {
        Map<String, String> stored = new LinkedHashMap<>();
        settingRepo.findAll().forEach(item -> stored.put(item.getKey(), item.getValue()));
        return assembler.settings(stored);
    }

    private ActivityRecord newRecord(String type, String direction, String event, String peer, String status,
            String body) {
        ActivityRecord record = new ActivityRecord();
        record.setType(type);
        record.setTime(LocalDateTime.now());
        record.setDirection(direction);
        record.setEvent(event);
        record.setPeer(peer);
        record.setStatus(status);
        record.setBody(body);
        return recordRepo.save(record);
    }

    private ActivityRecord requireSession(TerminalState state) {
        if (state.getSessionRecordId() == null) {
            throw ApiException.conflict("当前通话缺少关联记录");
        }
        return requireRecord(state.getSessionRecordId());
    }

    private ActivityRecord requireRecord(long id) {
        return recordRepo.findById(id).orElseThrow(() -> ApiException.notFound("记录不存在：" + id));
    }

    private SmsMessage requireSms(long id) {
        return smsRepo.findById(id).orElseThrow(() -> ApiException.notFound("短信不存在：" + id));
    }

    private void requireVoiceIdle(TerminalState state, String message) {
        if (!VOICE_IDLE.equals(state.getVoiceState())) {
            throw ApiException.conflict(message);
        }
    }

    private void requireRate(int rate) {
        if (!Defaults.RATES.contains(rate)) {
            throw ApiException.badRequest("不支持的数据速率：" + rate);
        }
    }

    private int elapsedSeconds(Instant startedAt) {
        return (int) Math.max(0, Duration.between(startedAt, Instant.now()).getSeconds());
    }

    private boolean matches(ActivityRecord record, String keyword) {
        String haystack = String.join(" ",
                nullSafe(record.getType()), nullSafe(record.getEvent()), nullSafe(record.getPeer()),
                nullSafe(record.getStatus()), nullSafe(record.getBody())).toLowerCase(Locale.ROOT);
        return haystack.contains(keyword);
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    private String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private TerminalState loadState() {
        return stateRepo.findById(1L).orElseThrow(() -> new IllegalStateException("终端状态未初始化"));
    }

    private GpsReport loadGps() {
        return gpsRepo.findById(1L).orElseThrow(() -> new IllegalStateException("GPS 读数未初始化"));
    }

    private <T> T inTx(Supplier<T> action) {
        synchronized (LOCK) {
            return tx.execute(status -> action.get());
        }
    }
}
