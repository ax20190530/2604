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

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jtrs.terminal.auth.AuthService;
import com.jtrs.terminal.domain.ActivityRecord;
import com.jtrs.terminal.domain.DataConnection;
import com.jtrs.terminal.domain.MapDevice;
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
import com.jtrs.terminal.repo.MapDeviceRepository;
import com.jtrs.terminal.repo.SettingItemRepository;
import com.jtrs.terminal.repo.SmsMessageRepository;
import com.jtrs.terminal.repo.TerminalStateRepository;
import com.jtrs.terminal.station.StationClient;
import com.jtrs.terminal.station.StationLinkService;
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
    private static final String VOICE_DIALING = "DIALING";
    private static final String VOICE_INCOMING = "INCOMING";
    private static final String VOICE_ACTIVE = "ACTIVE";

    private static final String STATE_PENDING = "注册中";
    private static final String STATE_FAILED = "注册失败";
    private static final String STATE_READY = "就绪";
    private static final String STATE_IDLE = "待注册";

    private final TerminalStateRepository stateRepo;
    private final GpsReportRepository gpsRepo;
    private final MapDeviceRepository mapDeviceRepo;
    private final ActivityRecordRepository recordRepo;
    private final SmsMessageRepository smsRepo;
    private final DataConnectionRepository connRepo;
    private final SettingItemRepository settingRepo;
    private final StateAssembler assembler;
    private final AlarmService alarmService;
    private final AuthService authService;
    private final StationClient stationClient;
    private final StationLinkService stationLinkService;
    private final TransactionTemplate tx;

    public TerminalService(TerminalStateRepository stateRepo, GpsReportRepository gpsRepo,
            MapDeviceRepository mapDeviceRepo,
            ActivityRecordRepository recordRepo, SmsMessageRepository smsRepo,
            DataConnectionRepository connRepo, SettingItemRepository settingRepo,
            StateAssembler assembler, AlarmService alarmService, AuthService authService,
            StationClient stationClient, StationLinkService stationLinkService,
            PlatformTransactionManager txManager) {
        this.stateRepo = stateRepo;
        this.gpsRepo = gpsRepo;
        this.mapDeviceRepo = mapDeviceRepo;
        this.recordRepo = recordRepo;
        this.smsRepo = smsRepo;
        this.connRepo = connRepo;
        this.settingRepo = settingRepo;
        this.assembler = assembler;
        this.alarmService = alarmService;
        this.authService = authService;
        this.stationClient = stationClient;
        this.stationLinkService = stationLinkService;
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
        LoginResponse response = inTx(() -> {
            TerminalState state = loadState();
            state.setOperator(account);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);
            String token = authService.issue(account);
            return new LoginResponse(token, build());
        });
        // 登录后建立终端到基站的事件通道（接收来电振铃、新短信等基站主动事件）
        stationLinkService.connect(account);
        // 同步终端地图位置到基站，操作台地图即可标注该终端
        syncLocationToStation(account);
        return response;
    }

    public void logout(String token) {
        final String account = currentOperator();
        final Long activeStationCallId = inTx(() -> loadState().getStationCallId());
        if (account != null && activeStationCallId != null) {
            try {
                stationClient.hangup(account, activeStationCallId);
            } catch (RuntimeException ignored) {
                // 基站侧会话可能已结束，忽略并继续退出流程
            }
        }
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
            state.setStationCallId(null);
            state.setStartedAt(null);
            state.setRejectReason(null);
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
        if (account != null) {
            try {
                stationClient.releaseRegistration(account);
            } catch (RuntimeException ignored) {
                // 基站不可达时仍允许本地退出
            }
        }
        stationLinkService.disconnect();
    }

    /* ---------------- 网络注册 ---------------- */

    /**
     * 提交网络注册：终端先进入 PENDING，再调用基站受理接口（自动校验并分配卫星/波束/信道），
     * 按基站返回结果落到 READY / FAILED。基站不可达时同样落为 FAILED 并推送告警。
     */
    public AppState submitRegistration(boolean failNext) {
        final String account = inTx(() -> {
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
            return state.getOperator();
        });

        StationClient.RegistrationResult result = null;
        String errorMessage = null;
        try {
            // 注册前确保基站侧终端位置为最新（供操作台地图标注）
            syncLocationToStation(account);
            result = stationClient.register(account, failNext);
        } catch (RuntimeException ex) {
            errorMessage = ex.getMessage();
        }
        final StationClient.RegistrationResult baseResult = result;
        final String baseError = errorMessage;
        return inTx(() -> {
            TerminalState state = loadState();
            if (!REG_PENDING.equals(state.getRegistration())) {
                return build();
            }
            if (baseResult != null && "PENDING".equals(baseResult.getStatus())) {
                // 已进入基站操作台待审批队列：保持“注册中”，等待 registration.result 事件回执
                state.setPendingWillFail(false);
                state.setPendingUntil(null);
                state.setSyncTime(LocalDateTime.now());
                stateRepo.save(state);
                GpsReport gps = loadGps();
                gps.setTerminalState(STATE_PENDING);
                gpsRepo.save(gps);
                alarmService.push("REG_WAIT", "warn", "网络注册申请已提交，等待基站操作员审批。");
                return build();
            }
            boolean success = baseResult != null && "SUCCESS".equals(baseResult.getStatus());
            String failReason = baseResult != null
                    ? baseResult.getReason()
                    : (baseError == null ? "基站服务不可达" : baseError);
            state.setRegistration(success ? REG_READY : REG_FAILED);
            state.setPendingWillFail(false);
            state.setPendingUntil(null);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);

            GpsReport gps = loadGps();
            gps.setTerminalState(success ? STATE_READY : STATE_FAILED);
            gpsRepo.save(gps);
            if (!success) {
                alarmService.push("ERR_REG", "error", "网络注册失败：" + failReason + "，请重新发起注册。");
            }
            return build();
        });
    }

    /** 处理基站推送的注册审批结果（人工审批通过/拒绝）：将本地 PENDING 状态落为 READY / FAILED。 */
    public void handleStationRegistrationResult(String statusRaw, String reasonRaw) {
        final boolean success = "SUCCESS".equalsIgnoreCase(trim(statusRaw));
        final String reason = trim(reasonRaw);
        inTx(() -> {
            TerminalState state = loadState();
            if (!REG_PENDING.equals(state.getRegistration())) {
                return null;
            }
            state.setRegistration(success ? REG_READY : REG_FAILED);
            state.setPendingWillFail(false);
            state.setPendingUntil(null);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);

            GpsReport gps = loadGps();
            gps.setTerminalState(success ? STATE_READY : STATE_FAILED);
            gpsRepo.save(gps);
            if (!success) {
                alarmService.push("ERR_REG", "error", "网络注册失败："
                        + (reason == null ? "基站审批拒绝" : reason) + "，请重新发起注册。");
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

    /** 处理基站强制释放事件：复位本地注册状态为待注册，并提示用户重新发起网络注册。 */
    public void handleStationRegistrationReleased(String reasonRaw) {
        final String reason = trim(reasonRaw) == null ? "基站已释放注册资源" : trim(reasonRaw);
        Boolean changed = inTx(() -> {
            TerminalState state = loadState();
            if (REG_IDLE.equals(state.getRegistration())) {
                return Boolean.FALSE;
            }
            state.setRegistration(REG_IDLE);
            state.setPendingUntil(null);
            state.setPendingWillFail(false);
            state.setSyncTime(LocalDateTime.now());
            stateRepo.save(state);
            GpsReport gps = loadGps();
            gps.setTerminalState(STATE_IDLE);
            gpsRepo.save(gps);
            return Boolean.TRUE;
        });
        if (Boolean.TRUE.equals(changed)) {
            alarmService.push("REL_REG", "warn", "基站已释放您的注册资源：" + reason + "，请重新发起网络注册。");
        }
    }

    /* ---------------- 话音 ---------------- */

    /** 主动呼出：提交基站审批/接续；待审批时进入拨号等待态，审批通过后开始读秒，拒绝则展示原因。 */
    public AppState dial(String number) {
        final String target = trim(number);
        if (target == null) {
            throw ApiException.badRequest("请输入被叫号码");
        }
        inTx(() -> {
            requireVoiceIdle(loadState(), "当前存在通话，无法拨号");
            return null;
        });
        StationClient.CallResult call = stationClient.dial(currentOperator(), target);
        final String peer = call != null && trim(call.getPeer()) != null ? trim(call.getPeer()) : target;
        if (call != null && "PENDING_APPROVAL".equals(call.getStatus())) {
            final Long pendingCallId = call.getId();
            return inTx(() -> {
                TerminalState state = loadState();
                requireVoiceIdle(state, "当前存在通话，无法拨号");
                ActivityRecord record = newRecord("电话", "呼出", "呼叫申请", peer, "等待基站审批", null);
                state.setVoiceState(VOICE_DIALING);
                state.setNumber(peer);
                state.setPeer(peer);
                state.setDirection("呼出");
                state.setStartedAt(Instant.now());
                state.setSessionRecordId(record.getId());
                state.setStationCallId(pendingCallId);
                state.setRejectReason(null);
                stateRepo.save(state);
                alarmService.push("CALL_WAIT", "warn", "呼叫申请已提交，等待基站操作员审批。");
                return build();
            });
        }
        final Long stationCallId = call == null ? null : call.getId();
        return activateOutgoingCall(stationCallId, peer, "主动呼出");
    }

    /** 将本地状态切换为呼出通话中（同步接通或基站审批通过后调用），开始通话读秒。 */
    private AppState activateOutgoingCall(Long stationCallId, String peer, String event) {
        return inTx(() -> {
            TerminalState state = loadState();
            if (VOICE_ACTIVE.equals(state.getVoiceState()) && stationCallId != null
                    && stationCallId.equals(state.getStationCallId())) {
                return build();
            }
            boolean dialing = VOICE_DIALING.equals(state.getVoiceState());
            if (!dialing) {
                requireVoiceIdle(state, "当前存在通话，无法拨号");
            } else if (stationCallId != null && state.getStationCallId() != null
                    && !stationCallId.equals(state.getStationCallId())) {
                return build();
            }
            ActivityRecord record;
            if (dialing && state.getSessionRecordId() != null) {
                record = requireRecord(state.getSessionRecordId());
                record.setEvent(event);
                record.setStatus("通话中");
                recordRepo.save(record);
            } else {
                record = newRecord("电话", "呼出", event, peer, "通话中", null);
            }
            state.setVoiceState(VOICE_ACTIVE);
            state.setNumber(peer);
            state.setPeer(peer);
            state.setDirection("呼出");
            state.setStartedAt(Instant.now());
            state.setSessionRecordId(record.getId());
            state.setStationCallId(stationCallId != null ? stationCallId : state.getStationCallId());
            state.setRejectReason(null);
            stateRepo.save(state);
            return build();
        });
    }

    /** 处理基站推送的呼叫审批通过事件：主叫终端由拨号等待进入通话并开始读秒。 */
    public void handleStationCallApproved(Long callId, String peerRaw, String statusRaw) {
        final String peer = trim(peerRaw) == null ? "9002" : trim(peerRaw);
        inTx(() -> {
            TerminalState state = loadState();
            if (VOICE_ACTIVE.equals(state.getVoiceState()) && callId != null
                    && callId.equals(state.getStationCallId())) {
                return null;
            }
            if (!VOICE_IDLE.equals(state.getVoiceState()) && !VOICE_DIALING.equals(state.getVoiceState())) {
                return null;
            }
            String event = "RINGING".equalsIgnoreCase(trim(statusRaw)) ? "基站已授权，等待对方接听" : "基站已授权接通";
            activateOutgoingCall(callId, peer, event);
            return null;
        });
    }

    /** 处理基站推送的呼叫申请被拒绝事件：结束拨号等待并保存拒绝原因供终端直接展示。 */
    public void handleStationCallRejected(Long callId, String reasonRaw) {
        final String reason = trim(reasonRaw) == null ? "基站审批拒绝" : trim(reasonRaw);
        inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_DIALING.equals(state.getVoiceState())) {
                return null;
            }
            if (callId != null && state.getStationCallId() != null
                    && !callId.equals(state.getStationCallId())) {
                return null;
            }
            if (state.getSessionRecordId() != null) {
                ActivityRecord record = recordRepo.findById(state.getSessionRecordId()).orElse(null);
                if (record != null) {
                    record.setEvent("基站拒绝呼叫");
                    record.setStatus("基站拒绝");
                    recordRepo.save(record);
                }
            }
            state.setVoiceState(VOICE_IDLE);
            state.setSessionRecordId(null);
            state.setStationCallId(null);
            state.setStartedAt(null);
            state.setRejectReason(reason);
            stateRepo.save(state);
            alarmService.push("CALL_REJ", "warn", "呼叫申请被基站拒绝：" + reason);
            return null;
        });
    }

    /** 拨号等待超时扫描：超过超时时间基站仍未处理，则通知基站取消申请并按无人接听处理。 */
    @Scheduled(fixedDelay = 1000L)
    public void dialTimeoutTick() {
        try {
            final Long timedOutCallId = inTx(() -> {
                TerminalState state = loadState();
                if (!VOICE_DIALING.equals(state.getVoiceState()) || state.getStartedAt() == null) {
                    return null;
                }
                long waiting = Duration.between(state.getStartedAt(), Instant.now()).getSeconds();
                return waiting >= Defaults.DIAL_TIMEOUT_SECONDS ? state.getStationCallId() : null;
            });
            if (timedOutCallId == null) {
                return;
            }
            if (timedOutCallId != null) {
                try {
                    stationClient.hangup(currentOperator(), timedOutCallId);
                } catch (RuntimeException ignored) {
                    // 基站侧可能已处理或不可达，本地仍按超时收尾
                }
            }
            inTx(() -> {
                TerminalState state = loadState();
                if (!VOICE_DIALING.equals(state.getVoiceState()) || state.getStartedAt() == null) {
                    return null;
                }
                if (state.getStationCallId() != null && !state.getStationCallId().equals(timedOutCallId)) {
                    return null;
                }
                if (state.getSessionRecordId() != null) {
                    ActivityRecord record = recordRepo.findById(state.getSessionRecordId()).orElse(null);
                    if (record != null) {
                        record.setEvent("呼叫超时");
                        record.setStatus("无人接听");
                        recordRepo.save(record);
                    }
                }
                state.setVoiceState(VOICE_IDLE);
                state.setSessionRecordId(null);
                state.setStationCallId(null);
                state.setStartedAt(null);
                state.setRejectReason("无人接听：基站未在 " + Defaults.DIAL_TIMEOUT_SECONDS + " 秒内处理呼叫申请");
                stateRepo.save(state);
                alarmService.push("CALL_TIMEOUT", "warn",
                        "呼叫超时无人接听，已自动取消呼叫申请：" + state.getPeer());
                return null;
            });
        } catch (RuntimeException ignored) {
            // 定时任务不因单次异常中断
        }
    }

    /** 手动触发一次基站呼入来电（经基站事件通道异步送达，稍后查询状态可见来电）。 */
    public AppState incomingCall() {
        stationClient.triggerSimulation(currentOperator(), "call");
        return snapshot();
    }

    /** 接听基站呼入的来电：先在基站侧完成接听（ACTIVE），再更新本地状态。 */
    public AppState answerCall() {
        final Long stationCallId = inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_INCOMING.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有待接来电");
            }
            return state.getStationCallId();
        });
        if (stationCallId != null) {
            stationClient.answer(currentOperator(), stationCallId);
        }
        return inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_INCOMING.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有待接来电");
            }
            ActivityRecord session = requireSession(state);
            session.setEvent("来电接听");
            session.setStatus("通话中");
            recordRepo.save(session);

            String peer = state.getPeer() != null ? state.getPeer() : "9002";
            state.setVoiceState(VOICE_ACTIVE);
            state.setStartedAt(Instant.now());
            state.setDirection("呼入");
            state.setPeer(peer);
            state.setNumber(peer);
            stateRepo.save(state);
            return build();
        });
    }

    /** 拒接基站呼入的来电：通知基站结束振铃，再清理本地状态。 */
    public AppState rejectCall() {
        final Long stationCallId = inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_INCOMING.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有待接来电");
            }
            return state.getStationCallId();
        });
        if (stationCallId != null) {
            try {
                stationClient.reject(currentOperator(), stationCallId);
            } catch (RuntimeException ignored) {
                // 基站侧会话可能已结束，本地仍继续清理
            }
        }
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
            state.setStationCallId(null);
            state.setStartedAt(null);
            stateRepo.save(state);
            return build();
        });
    }

    /** 挂断当前通话/取消拨号等待：通知基站结束会话（振铃中挂断等同拒接），本地记录时长。 */
    public AppState hangupCall() {
        final String voiceState = inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_DIALING.equals(state.getVoiceState()) && !VOICE_INCOMING.equals(state.getVoiceState())
                    && !VOICE_ACTIVE.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有进行中的通话");
            }
            return state.getVoiceState();
        });
        final Long stationCallId = inTx(() -> loadState().getStationCallId());
        Integer baseDuration = null;
        if (stationCallId != null) {
            try {
                if (VOICE_INCOMING.equals(voiceState)) {
                    stationClient.reject(currentOperator(), stationCallId);
                } else {
                    StationClient.CallResult result = stationClient.hangup(currentOperator(), stationCallId);
                    if (result != null) {
                        baseDuration = result.getDurationSeconds();
                    }
                }
            } catch (RuntimeException ignored) {
                // 基站侧会话可能已结束，本地仍继续清理
            }
        }
        final Integer durationSeconds = baseDuration;
        return inTx(() -> {
            TerminalState state = loadState();
            if (VOICE_DIALING.equals(state.getVoiceState())) {
                if (state.getSessionRecordId() != null) {
                    ActivityRecord pending = recordRepo.findById(state.getSessionRecordId()).orElse(null);
                    if (pending != null) {
                        pending.setEvent("取消呼叫");
                        pending.setStatus("已取消");
                        recordRepo.save(pending);
                    }
                }
                state.setVoiceState(VOICE_IDLE);
                state.setSessionRecordId(null);
                state.setStationCallId(null);
                state.setStartedAt(null);
                state.setRejectReason(null);
                stateRepo.save(state);
                return build();
            }
            if (VOICE_INCOMING.equals(state.getVoiceState())) {
                ActivityRecord session = requireSession(state);
                session.setEvent("拒绝来电");
                session.setStatus("已拒接");
                recordRepo.save(session);
                state.setVoiceState(VOICE_IDLE);
                state.setSessionRecordId(null);
                state.setStationCallId(null);
                state.setStartedAt(null);
                stateRepo.save(state);
                return build();
            }
            if (!VOICE_ACTIVE.equals(state.getVoiceState())) {
                throw ApiException.conflict("当前没有进行中的通话");
            }
            ActivityRecord session = requireSession(state);
            session.setStatus("正常挂断");
            session.setDurationSeconds(durationSeconds != null ? durationSeconds
                    : (state.getStartedAt() == null ? 0 : elapsedSeconds(state.getStartedAt())));
            recordRepo.save(session);

            state.setVoiceState(VOICE_IDLE);
            state.setSessionRecordId(null);
            state.setStationCallId(null);
            state.setStartedAt(null);
            stateRepo.save(state);
            return build();
        });
    }

    /* ---------------- 短信 ---------------- */

    /** 发送短信：先提交基站短信中心，基站存储后对虚拟对端自动回复并通过事件通道推回本地收件箱。 */
    public AppState sendSms(String peer, String body) {
        final String target = trim(peer);
        final String content = trim(body);
        if (target == null) {
            throw ApiException.badRequest("请输入短信接收终端");
        }
        if (content == null || content.length() > 70) {
            throw ApiException.badRequest("短信正文需为 1-70 个字符");
        }
        StationClient.SmsResult result = stationClient.sendSms(currentOperator(), target, content);
        if (result != null && "PENDING".equals(result.getStatus())) {
            return inTx(() -> {
                newRecord("短信", "呼出", "短信申请", target, "等待基站审批", content);
                alarmService.push("SMS_WAIT", "warn", "短信发送申请已提交，等待基站操作员审批。");
                return build();
            });
        }
        return inTx(() -> {
            saveOutgoingSms(target, content);
            return build();
        });
    }

    private void saveOutgoingSms(String peer, String body) {
        SmsMessage message = new SmsMessage();
        message.setBox("out");
        message.setPeer(peer);
        message.setBody(body);
        message.setTime(LocalDateTime.now());
        message.setRead(true);
        message.setStar(false);
        smsRepo.save(message);
        newRecord("短信", "呼出", "发送短信", peer, "已发送", body);
    }

    /** 处理基站推送的短信审批通过事件：写入本地发件箱与通信记录。 */
    public void handleStationSmsSent(String peerRaw, String bodyRaw) {
        final String peer = trim(peerRaw) == null ? "9002" : trim(peerRaw);
        final String body = trim(bodyRaw) == null ? "" : trim(bodyRaw);
        inTx(() -> {
            for (ActivityRecord record : recordRepo.findAllByOrderByTimeDescIdDesc()) {
                if ("等待基站审批".equals(record.getStatus()) && "短信".equals(record.getType())) {
                    record.setStatus("已发送");
                    recordRepo.save(record);
                    break;
                }
            }
            saveOutgoingSms(peer, body);
            return null;
        });
    }

    /** 处理基站推送的短信申请被拒绝事件。 */
    public void handleStationSmsRejected(String peerRaw, String reasonRaw) {
        final String peer = trim(peerRaw) == null ? "9002" : trim(peerRaw);
        final String reason = trim(reasonRaw) == null ? "基站审批拒绝" : trim(reasonRaw);
        inTx(() -> {
            for (ActivityRecord record : recordRepo.findAllByOrderByTimeDescIdDesc()) {
                if ("等待基站审批".equals(record.getStatus()) && "短信".equals(record.getType())) {
                    record.setStatus("基站拒绝");
                    recordRepo.save(record);
                    break;
                }
            }
            alarmService.push("SMS_REJ", "warn", "向 " + peer + " 发送短信被基站拒绝：" + reason);
            return null;
        });
    }

    /** 手动触发一条基站下发短信（经基站事件通道异步送达，稍后查询状态可见）。 */
    public AppState receiveSms() {
        stationClient.triggerSimulation(currentOperator(), "sms");
        return snapshot();
    }

    /**
     * 手动触发一次基站短信事件；收件箱超过 {@link Defaults#INBOX_LIMIT} 条时由事件处理逻辑清理最旧的未收藏短信。
     */
    public AppState simulateInboundSms() {
        stationClient.triggerSimulation(currentOperator(), "sms");
        return snapshot();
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

    /** 建立数据连接：先在基站申请数据会话（速率由基站受理），再记录本地连接状态。 */
    public AppState connectData(int rate) {
        requireRate(rate);
        inTx(() -> {
            if (connRepo.findByRate(rate).isPresent()) {
                throw ApiException.conflict(rate + " kbps 数据连接已建立");
            }
            return null;
        });
        StationClient.DataResult result = stationClient.connectData(currentOperator(), rate);
        if (result != null && "PENDING_APPROVAL".equals(result.getStatus())) {
            return inTx(() -> {
                newRecord("数据", "—", "数据连接申请", rate + " kbps", "等待基站审批", null);
                alarmService.push("DATA_WAIT", "warn", "数据连接申请已提交，等待基站操作员审批。");
                return build();
            });
        }
        return inTx(() -> {
            saveLocalDataConnection(rate);
            return build();
        });
    }

    private void saveLocalDataConnection(int rate) {
        if (connRepo.findByRate(rate).isPresent()) {
            return;
        }
        DataConnection connection = new DataConnection();
        connection.setRate(rate);
        connection.setApn(Defaults.DATA_APN);
        connection.setConnectedAt(LocalDateTime.now());
        connRepo.save(connection);
        newRecord("数据", "—", "建立数据连接", rate + " kbps", "已连接", null);
    }

    /** 处理基站推送的数据连接审批通过事件：写入本地连接状态。 */
    public void handleStationDataApproved(Integer rateKbps) {
        if (rateKbps == null) {
            return;
        }
        final int rate = rateKbps;
        inTx(() -> {
            for (ActivityRecord record : recordRepo.findAllByOrderByTimeDescIdDesc()) {
                if ("等待基站审批".equals(record.getStatus()) && "数据".equals(record.getType())) {
                    record.setStatus("已连接");
                    recordRepo.save(record);
                    break;
                }
            }
            saveLocalDataConnection(rate);
            return null;
        });
    }

    /** 处理基站推送的数据连接申请被拒绝事件。 */
    public void handleStationDataRejected(Integer rateKbps, String reasonRaw) {
        final String rate = rateKbps == null ? "" : String.valueOf(rateKbps) + " kbps ";
        final String reason = trim(reasonRaw) == null ? "基站审批拒绝" : trim(reasonRaw);
        inTx(() -> {
            for (ActivityRecord record : recordRepo.findAllByOrderByTimeDescIdDesc()) {
                if ("等待基站审批".equals(record.getStatus()) && "数据".equals(record.getType())) {
                    record.setStatus("基站拒绝");
                    recordRepo.save(record);
                    break;
                }
            }
            alarmService.push("DATA_REJ", "warn", rate + "数据连接申请被基站拒绝：" + reason);
            return null;
        });
    }

    /** 处理基站因余额耗尽等原因断开数据连接的事件：移除本地连接并提示用户。 */
    public void handleStationDataClosed(Integer rateKbps, String reasonRaw) {
        if (rateKbps == null) {
            return;
        }
        final int rate = rateKbps;
        final String reason = trim(reasonRaw) == null ? "基站已断开数据连接" : trim(reasonRaw);
        inTx(() -> {
            DataConnection connection = connRepo.findByRate(rate).orElse(null);
            if (connection != null) {
                connRepo.delete(connection);
            }
            newRecord("数据", "—", "断开数据连接", rate + " kbps", "基站已断开", null);
            alarmService.push("DATA_CLOSED", "warn", rate + " kbps 数据连接已断开：" + reason);
            return null;
        });
    }

    /** 断开数据连接：先在基站关闭数据会话并结算时长流量，再清理本地连接状态。 */
    public AppState disconnectData(int rate) {
        requireRate(rate);
        inTx(() -> {
            if (!connRepo.findByRate(rate).isPresent()) {
                throw ApiException.conflict(rate + " kbps 数据连接未建立");
            }
            return null;
        });
        try {
            stationClient.disconnectData(currentOperator(), rate);
        } catch (ApiException ex) {
            // 基站侧会话不存在（例如历史本地连接）时仍允许完成本地断开
            if (ex.getStatus() != org.springframework.http.HttpStatus.CONFLICT) {
                throw ex;
            }
        }
        return inTx(() -> {
            DataConnection connection = connRepo.findByRate(rate)
                    .orElseThrow(() -> ApiException.conflict(rate + " kbps 数据连接未建立"));
            connRepo.delete(connection);
            newRecord("数据", "—", "断开数据连接", rate + " kbps", "已断开", null);
            return build();
        });
    }

    /* ---------------- 基站联动（事件回调与账号辅助） ---------------- */

    /** 当前终端登录账号（作为基站侧终端标识）。 */
    public String currentOperator() {
        try {
            return inTx(() -> loadState().getOperator());
        } catch (RuntimeException ex) {
            return null;
        }
    }

    /** 终端后端启动时，若已有登录账号则恢复与基站的事件通道连接，并同步地图位置。 */
    public void restoreStationLink() {
        final String account = currentOperator();
        if (account != null && !account.trim().isEmpty()) {
            stationLinkService.connect(account);
            syncLocationToStation(account);
        } else {
            stationLinkService.disconnect();
        }
    }

    /** 把终端地图位置（map_device 单例的经纬度与所在卫星）同步到基站，供操作台地图标注终端位置。 */
    public void syncLocationToStation(String account) {
        if (account == null || account.trim().isEmpty()) {
            return;
        }
        try {
            final MapDevice device = inTx(() -> mapDeviceRepo.findById(1L).orElse(null));
            if (device != null && device.getLongitude() != null && device.getLatitude() != null) {
                stationClient.updateLocation(account.trim(), device.getLongitude(), device.getLatitude(),
                        device.getSatelliteId());
            }
        } catch (RuntimeException ignored) {
            // 基站暂不可达时不阻塞登录/注册流程（后续注册调用会再次触发同步）
        }
    }

    /**
     * 处理基站推送的来电事件：终端空闲时进入来电等待状态并记录基站 CallId；
     * 若终端忙线返回 false（由事件消费者通知基站自动拒接）。
     */
    public boolean handleStationIncomingCall(Long callId, String peerRaw) {
        final String peer = trim(peerRaw) == null ? "9002" : trim(peerRaw);
        Boolean accepted = inTx(() -> {
            TerminalState state = loadState();
            if (!VOICE_IDLE.equals(state.getVoiceState())) {
                return Boolean.FALSE;
            }
            ActivityRecord record = newRecord("电话", "呼入", "来电呼入", peer, "等待接听", null);
            state.setVoiceState(VOICE_INCOMING);
            state.setNumber(peer);
            state.setPeer(peer);
            state.setDirection("呼入");
            state.setStartedAt(null);
            state.setSessionRecordId(record.getId());
            state.setStationCallId(callId);
            stateRepo.save(state);
            return Boolean.TRUE;
        });
        return Boolean.TRUE.equals(accepted);
    }

    /** 处理基站推送的通话结束事件（对端挂断/余额不足中断）：结束本地通话记录并释放语音状态。 */
    public void handleStationCallEnded(Long callId, String endReasonRaw) {
        final String endReason = trim(endReasonRaw);
        inTx(() -> {
            TerminalState state = loadState();
            boolean active = VOICE_ACTIVE.equals(state.getVoiceState());
            boolean incoming = VOICE_INCOMING.equals(state.getVoiceState());
            if (!active && !incoming) {
                if (endReason != null && endReason.contains("余额")) {
                    alarmService.push("CALL_CUT", "warn", "通话已中断：" + endReason);
                }
                return null;
            }
            if (callId != null && state.getStationCallId() != null
                    && !callId.equals(state.getStationCallId())) {
                return null;
            }
            boolean balanceCut = endReason != null && endReason.contains("余额");
            if (state.getSessionRecordId() != null) {
                ActivityRecord session = recordRepo.findById(state.getSessionRecordId()).orElse(null);
                if (session != null) {
                    if (active) {
                        session.setStatus(balanceCut ? "余额不足中断" : "对方已挂断");
                        session.setDurationSeconds(
                                state.getStartedAt() == null ? 0 : elapsedSeconds(state.getStartedAt()));
                    } else {
                        session.setEvent(balanceCut ? "通话中断" : "来电挂断");
                        session.setStatus(balanceCut ? "余额不足中断" : "未接来电");
                    }
                    recordRepo.save(session);
                }
            }
            if (balanceCut) {
                alarmService.push("CALL_CUT", "warn", "通话已中断：" + endReason);
            }
            state.setVoiceState(VOICE_IDLE);
            state.setSessionRecordId(null);
            state.setStationCallId(null);
            state.setStartedAt(null);
            stateRepo.save(state);
            return null;
        });
    }

    /** 处理基站推送的下行短信事件：写入本地收件箱与通信台账。 */
    public void handleStationIncomingSms(String peerRaw, String bodyRaw) {
        final String peer = trim(peerRaw) == null ? "9002" : trim(peerRaw);
        final String body = trim(bodyRaw) == null ? Defaults.RECEIVE_SMS_BODY : trim(bodyRaw);
        inTx(() -> {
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
            return null;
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
