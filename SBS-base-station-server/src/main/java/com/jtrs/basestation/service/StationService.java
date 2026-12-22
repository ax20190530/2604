package com.jtrs.basestation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.stereotype.Service;

import com.jtrs.basestation.domain.ApprovalRequest;
import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.domain.CallSession;
import com.jtrs.basestation.domain.DataSession;
import com.jtrs.basestation.domain.RegistrationRecord;
import com.jtrs.basestation.domain.SmsRecord;
import com.jtrs.basestation.repo.BaseTerminalRepository;
import com.jtrs.basestation.repo.CallSessionRepository;
import com.jtrs.basestation.repo.DataSessionRepository;
import com.jtrs.basestation.repo.RegistrationRecordRepository;
import com.jtrs.basestation.repo.SmsRecordRepository;
import com.jtrs.basestation.support.ApiException;
import com.jtrs.basestation.support.Defaults;
import com.jtrs.basestation.ws.EventBroadcaster;

/**
 * 基站核心业务：终端注册受理、语音接续、短信中心、数据连接会话。
 * 单机演示场景，所有状态变更在统一锁内完成。
 */
@Service
public class StationService {

    public static final Object LOCK = new Object();
    private static final int RECENT_LIMIT = 5;

    private final BaseTerminalRepository terminalRepo;
    private final RegistrationRecordRepository regRepo;
    private final CallSessionRepository callRepo;
    private final SmsRecordRepository smsRepo;
    private final DataSessionRepository dataRepo;
    private final EventBroadcaster broadcaster;
    private final ConsoleEventService events;
    private final AlarmService alarmService;
    private final OperationLogService opLog;
    private final ApprovalService approvalService;
    private final BalanceService balanceService;

    public StationService(BaseTerminalRepository terminalRepo, RegistrationRecordRepository regRepo,
            CallSessionRepository callRepo, SmsRecordRepository smsRepo, DataSessionRepository dataRepo,
            EventBroadcaster broadcaster, ConsoleEventService events, AlarmService alarmService,
            OperationLogService opLog, ApprovalService approvalService, BalanceService balanceService) {
        this.terminalRepo = terminalRepo;
        this.regRepo = regRepo;
        this.callRepo = callRepo;
        this.smsRepo = smsRepo;
        this.dataRepo = dataRepo;
        this.broadcaster = broadcaster;
        this.events = events;
        this.alarmService = alarmService;
        this.opLog = opLog;
        this.approvalService = approvalService;
        this.balanceService = balanceService;
    }

    /* ---------------- 网络注册 ---------------- */

    /**
     * 终端提交网络注册：默认进入操作台待审批队列；人工通过后分配卫星/波束/信道。
     * 若审批模式配置为自动通过则直接受理；failNext=true 模拟鉴权失败。
     */
    public RegistrationRecord register(String account, boolean failNext) {
        synchronized (LOCK) {
            BaseTerminal terminal = ensureTerminal(account);
            if (approvalService.isAutoApprove("REGISTRATION")) {
                return executeRegistration(account, failNext, null);
            }
            if (approvalService.hasPending("REGISTRATION", account)) {
                throw ApiException.conflict("终端 " + account + " 已有待审批的网络注册申请，请等待操作台处理");
            }
            LocalDateTime now = LocalDateTime.now();
            RegistrationRecord pending = new RegistrationRecord();
            pending.setAccount(account);
            pending.setFailNext(failNext);
            pending.setRequestTime(now);
            pending.setStatus("PENDING");
            pending.setReason("等待基站操作员审批网络注册申请，审批通过后分配卫星/波束/信道");
            RegistrationRecord saved = regRepo.save(pending);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("failNext", failNext);
            approvalService.createPending("REGISTRATION", account, null, "网络注册申请",
                    "终端 " + account + " 申请接入基站网络"
                            + (failNext ? "，模拟鉴权失败" : ""),
                    payload, saved.getId());
            terminal.setLastSeen(now);
            terminalRepo.save(terminal);
            return saved;
        }
    }

    /** 执行网络注册授权：分配卫星/波束/信道并记录结果，推送终端与操作台。 */
    private RegistrationRecord executeRegistration(String account, boolean failNext, RegistrationRecord existing) {
        BaseTerminal terminal = ensureTerminal(account);
        LocalDateTime now = LocalDateTime.now();
        RegistrationRecord record = existing == null ? new RegistrationRecord() : existing;
        record.setAccount(account);
        record.setFailNext(failNext);
        if (record.getRequestTime() == null) {
            record.setRequestTime(now);
        }
        if (failNext) {
            record.setStatus("FAILED");
            record.setReason("终端鉴权未通过（模拟失败）");
            clearAllocation(terminal);
        } else {
            int channel = allocateChannel(account);
            if (channel == 0) {
                record.setStatus("FAILED");
                record.setReason("波束信道资源已满，注册被拒绝");
                clearAllocation(terminal);
            } else {
                String satelliteId = "SAT-0" + (((channel - 1) % Defaults.SATELLITE_COUNT) + 1);
                String spotBeamId = "BEAM-B-" + pad2(channel);
                record.setStatus("SUCCESS");
                record.setSatelliteId(satelliteId);
                record.setSpotBeamId(spotBeamId);
                record.setChannelNo(channel);
                record.setReason("注册成功，已分配 " + satelliteId + " 波束 " + spotBeamId + " / 信道 CH" + pad2(channel));
                terminal.setRegistered(true);
                terminal.setSatelliteId(satelliteId);
                terminal.setSpotBeamId(spotBeamId);
                terminal.setChannelNo(channel);
            }
        }
        record.setFinishTime(LocalDateTime.now());
        record.setDurationMs(Duration.between(record.getRequestTime(), record.getFinishTime()).toMillis());
        RegistrationRecord saved = regRepo.save(record);

        terminal.setLastSeen(now);
        terminalRepo.save(terminal);

        broadcaster.broadcast(account, event("registration.result",
                "recordId", saved.getId(),
                "account", account,
                "status", saved.getStatus(),
                "satelliteId", saved.getSatelliteId(),
                "spotBeamId", saved.getSpotBeamId(),
                "channelNo", saved.getChannelNo(),
                "reason", saved.getReason()));
        boolean success = "SUCCESS".equals(saved.getStatus());
        Map<String, Object> regData = new LinkedHashMap<>();
        regData.put("recordId", saved.getId());
        regData.put("status", saved.getStatus());
        regData.put("satelliteId", saved.getSatelliteId());
        regData.put("spotBeamId", saved.getSpotBeamId());
        regData.put("channelNo", saved.getChannelNo());
        events.publish("registration.result", account, success ? "网络注册成功" : "网络注册失败",
                saved.getReason(), regData);
        alarmService.onRegistrationResult(account, success, saved.getReason());
        return saved;
    }

    /** 终端退出登录时释放已占用的波束与信道资源。 */
    public BaseTerminal releaseRegistration(String account) {
        synchronized (LOCK) {
            BaseTerminal terminal = requireExistingTerminal(account);
            approvalService.cancelPendingForAccount(account, "终端释放注册资源，待审批申请自动取消");
            String detail = "终端退出登录，释放 " + allocationText(terminal);
            clearAllocation(terminal);
            terminal.setLastSeen(LocalDateTime.now());
            BaseTerminal saved = terminalRepo.save(terminal);
            events.publish("registration.released", account, "终端释放注册资源", detail, null);
            alarmService.onRelease(account);
            return saved;
        }
    }

    /** 操作台强制释放终端注册资源：存在进行中通话/数据连接时拒绝，释放后通知终端复位注册状态。 */
    public BaseTerminal forceRelease(String accountRaw, String operator) {
        synchronized (LOCK) {
            String account = trim(accountRaw);
            if (account == null) {
                throw ApiException.badRequest("缺少终端账号");
            }
            BaseTerminal terminal = requireExistingTerminal(account);
            if (!terminal.isRegistered()) {
                throw ApiException.conflict("终端 " + account + " 当前未注册，无需释放资源");
            }
            CallSession activeCall = activeOrRingingCall(account);
            if (activeCall != null) {
                throw ApiException.conflict("终端 " + account + " 存在进行中或待审批的通话（#" + activeCall.getId()
                        + "），请先挂断或等待审批完成后再释放资源");
            }
            Optional<DataSession> activeData = dataRepo
                    .findFirstByAccountAndStatusOrderByStartedAtDescIdDesc(account, "ACTIVE");
            if (activeData.isPresent()) {
                throw ApiException.conflict("终端 " + account + " 存在活跃数据连接（"
                        + activeData.get().getRateKbps() + " kbps），请先断开后再释放资源");
            }
            LocalDateTime now = LocalDateTime.now();
            approvalService.cancelPendingForAccount(account, "基站强制释放注册资源，待审批申请自动取消");
            String detail = "释放 " + allocationText(terminal);
            clearAllocation(terminal);
            terminal.setLastSeen(now);
            BaseTerminal saved = terminalRepo.save(terminal);
            saved.setOnline(broadcaster.isOnline(account));
            broadcaster.broadcast(account, event("registration.released",
                    "account", account,
                    "reason", "基站操作员 " + operator + " 强制释放了注册资源",
                    "time", now.toString()));
            opLog.log(operator, "FORCE_RELEASE", account, detail);
            events.publish("registration.released", account, "基站强制释放注册资源",
                    "操作员 " + operator + " " + detail, null);
            alarmService.onRelease(account);
            return saved;
        }
    }

    /** 终端上报地图位置（经纬度与所在卫星），供操作台地图展示终端位置。 */
    public BaseTerminal updateLocation(String account, Double longitude, Double latitude, Long mapSatelliteId) {
        synchronized (LOCK) {
            if (longitude == null || latitude == null) {
                throw ApiException.badRequest("缺少终端位置坐标（longitude / latitude）");
            }
            if (longitude < -180 || longitude > 180 || latitude < -90 || latitude > 90) {
                throw ApiException.badRequest("终端位置坐标超出范围");
            }
            BaseTerminal terminal = ensureTerminal(account);
            terminal.setLongitude(longitude);
            terminal.setLatitude(latitude);
            if (mapSatelliteId != null) {
                terminal.setMapSatelliteId(mapSatelliteId);
            }
            touch(terminal, LocalDateTime.now());
            events.publish("location.updated", terminal.getAccount(), "终端位置更新",
                    "经度 " + longitude + "，纬度 " + latitude, null);
            return terminal;
        }
    }

    /** 地图展示用终端列表：仅返回已上报过位置的终端（附带在线状态）。 */
    public List<BaseTerminal> listMapTerminals() {
        List<BaseTerminal> result = new ArrayList<>();
        for (BaseTerminal terminal : terminalRepo.findAllByOrderByLastSeenDescIdDesc()) {
            if (terminal.getLongitude() != null && terminal.getLatitude() != null) {
                terminal.setOnline(broadcaster.isOnline(terminal.getAccount()));
                result.add(terminal);
            }
        }
        return result;
    }

    /** 终端事件通道建立时登记/刷新终端档案（控制台即可看到在线终端，即使尚未注册）。 */
    public void markOnline(String account) {
        synchronized (LOCK) {
            BaseTerminal terminal = ensureTerminal(account);
            touch(terminal, LocalDateTime.now());
            events.publish("terminal.online", terminal.getAccount(), "终端上线", "事件通道已连接", null);
            alarmService.onTerminalOnline(terminal.getAccount());
        }
    }

    /** 终端事件通道断开（且无其他活跃连接）时调用：发布离线事件并按规则延迟产生离线告警。 */
    public void markOffline(String account) {
        synchronized (LOCK) {
            String key = trim(account);
            if (key == null) {
                return;
            }
            Optional<BaseTerminal> existing = terminalRepo.findByAccount(key);
            if (!existing.isPresent()) {
                return;
            }
            BaseTerminal terminal = existing.get();
            events.publish("terminal.offline", key, "终端离线",
                    terminal.isRegistered() ? "已注册终端的事件通道断开" : "事件通道断开", null);
            if (terminal.isRegistered()) {
                alarmService.onTerminalOffline(key);
            }
        }
    }

    /* ---------------- 语音通话（终端发起） ---------------- */

    /**
     * 终端主动呼出：支持虚拟对端（9002/9003）与已接入终端账号（终端互拨）。
     * 默认先创建待审批通话（PENDING_APPROVAL）进入操作台审批；自动通过时立即接通。
     */
    public CallSession terminalDial(String account, String number) {
        synchronized (LOCK) {
            BaseTerminal terminal = requireRegistered(account);
            String peer = trim(number);
            if (peer == null) {
                throw ApiException.badRequest("请输入被叫号码");
            }
            if (!Defaults.isVirtualPeer(peer)) {
                if (account.equals(peer)) {
                    throw ApiException.badRequest("不能呼叫本终端：" + peer);
                }
                BaseTerminal target = terminalRepo.findByAccount(peer).orElse(null);
                if (target == null) {
                    throw ApiException.badRequest("对端号码不在基站服务区：" + peer
                            + "（可用：9002 / 9003 或已接入终端账号）");
                }
                if (!target.isRegistered()) {
                    throw ApiException.conflict("被叫终端 " + peer + " 尚未完成网络注册");
                }
                if (!broadcaster.isOnline(peer)) {
                    throw ApiException.conflict("被叫终端 " + peer + " 当前不在线（未连接基站事件通道）");
                }
            }
            if (activeOrRingingCall(account) != null) {
                throw ApiException.conflict("当前存在进行中的通话或待审批呼叫");
            }
            checkBalance(terminal, Defaults.VOICE_RATE_PER_SECOND, "发起语音通话");
            LocalDateTime now = LocalDateTime.now();
            CallSession call = new CallSession();
            call.setAccount(account);
            call.setDirection("OUTBOUND");
            call.setPeer(peer);
            call.setStatus("PENDING_APPROVAL");
            call.setStartedAt(now);
            CallSession saved = callRepo.save(call);
            touch(terminal, now);
            if (!approvalService.isAutoApprove("CALL")) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("callId", saved.getId());
                payload.put("peer", peer);
                approvalService.createPending("CALL", account, peer, "语音通话申请",
                        "终端 " + account + " 申请呼叫 " + peer,
                        payload, saved.getId());
                publishCallEvent(saved, "终端呼叫申请待审批");
                return saved;
            }
            return executeApprovedCall(saved, false);
        }
    }

    /** 执行已获批的呼叫：虚拟对端自动应答进入 ACTIVE；终端互拨下发振铃并等待被叫接听。 */
    private CallSession executeApprovedCall(CallSession call, boolean notifyCaller) {
        BaseTerminal caller = requireRegistered(call.getAccount());
        String peer = call.getPeer();
        BaseTerminal target = null;
        if (!Defaults.isVirtualPeer(peer)) {
            target = terminalRepo.findByAccount(peer).orElse(null);
            if (target == null || !target.isRegistered()) {
                throw ApiException.conflict("被叫终端 " + peer + " 未完成网络注册，无法接通");
            }
            if (!broadcaster.isOnline(peer)) {
                throw ApiException.conflict("被叫终端 " + peer + " 当前不在线，无法接通");
            }
            if (hasOtherCall(peer, call.getId())) {
                throw ApiException.conflict("被叫终端 " + peer + " 正在通话或有待处理呼叫，无法接通");
            }
        }
        LocalDateTime now = LocalDateTime.now();
        if (target == null) {
            call.setStatus("ACTIVE");
            call.setAnsweredAt(now);
            call.setEndedAt(null);
            call.setEndReason(null);
            CallSession saved = callRepo.save(call);
            touch(caller, now);
            if (notifyCaller) {
                broadcaster.broadcast(caller.getAccount(), event("call.approved",
                        "callId", saved.getId(),
                        "account", caller.getAccount(),
                        "peer", saved.getPeer(),
                        "status", saved.getStatus(),
                        "time", now.toString()));
            }
            publishCallEvent(saved, "基站审批通过并接通");
            return saved;
        }
        call.setStatus("RINGING");
        call.setAnsweredAt(null);
        call.setEndReason(null);
        CallSession saved = callRepo.save(call);
        touch(caller, now);
        if (notifyCaller) {
            broadcaster.broadcast(caller.getAccount(), event("call.approved",
                    "callId", saved.getId(),
                    "account", caller.getAccount(),
                    "peer", peer,
                    "status", "RINGING",
                    "time", now.toString()));
        }
        broadcaster.broadcast(peer, event("call.incoming",
                "callId", saved.getId(),
                "account", peer,
                "peer", caller.getAccount(),
                "number", caller.getAccount(),
                "time", now.toString()));
        publishCallEvent(saved, "基站审批通过，呼叫被叫终端 " + peer);
        return saved;
    }

    /** 终端接听来电：支持操作台呼入（INBOUND）与终端互拨（被叫为 peer）两种会话。 */
    public CallSession terminalAnswer(String account, Long callId) {
        synchronized (LOCK) {
            BaseTerminal terminal = requireRegistered(account);
            CallSession call = requireRingingCall(account, callId);
            LocalDateTime now = LocalDateTime.now();
            call.setStatus("ACTIVE");
            call.setAnsweredAt(now);
            touch(terminal, now);
            CallSession saved = callRepo.save(call);
            publishCallEvent(saved, "终端接听来电");
            if (!account.equals(saved.getAccount())) {
                broadcaster.broadcast(saved.getAccount(), event("call.answered",
                        "callId", saved.getId(),
                        "peer", account,
                        "status", "ACTIVE",
                        "time", now.toString()));
            }
            return saved;
        }
    }

    /** 终端拒接来电：振铃会话置为 REJECTED，并通知主叫终端。 */
    public CallSession terminalReject(String account, Long callId) {
        synchronized (LOCK) {
            CallSession call = requireRingingCall(account, callId);
            LocalDateTime now = LocalDateTime.now();
            call.setStatus("REJECTED");
            call.setEndedAt(now);
            call.setEndReason("终端拒接");
            CallSession saved = callRepo.save(call);
            publishCallEvent(saved, "终端拒接来电");
            broadcastCallTerminated(saved, null, "对方拒接", "终端拒接");
            return saved;
        }
    }

    /** 终端挂断/取消当前通话：支持待审批取消、振铃取消与通话中挂断。 */
    public CallSession terminalHangup(String account, Long callId) {
        synchronized (LOCK) {
            CallSession call;
            if (callId == null) {
                call = findCurrentCall(account);
                if (call == null) {
                    throw ApiException.conflict("当前没有进行中的通话");
                }
            } else {
                call = callRepo.findById(callId)
                        .orElseThrow(() -> ApiException.notFound("通话不存在：" + callId));
                if (!isCallParticipant(call, account)) {
                    throw ApiException.notFound("通话不存在：" + callId);
                }
            }
            LocalDateTime now = LocalDateTime.now();
            if ("PENDING_APPROVAL".equals(call.getStatus())) {
                call.setStatus("REJECTED");
                call.setEndedAt(now);
                call.setEndReason("终端取消呼叫");
                CallSession saved = callRepo.save(call);
                approvalService.cancelPendingCall(saved.getId(), "终端已取消呼叫");
                publishCallEvent(saved, "终端取消呼叫申请");
                return saved;
            }
            if ("RINGING".equals(call.getStatus())) {
                call.setStatus("REJECTED");
                call.setEndedAt(now);
                call.setEndReason(account.equals(call.getAccount()) ? "主叫取消呼叫" : "终端挂断（未接听）");
                CallSession saved = callRepo.save(call);
                publishCallEvent(saved, "终端挂断振铃会话");
                broadcastCallTerminated(saved, account, "对方挂断", saved.getEndReason());
                return saved;
            }
            if (!"ACTIVE".equals(call.getStatus())) {
                throw ApiException.conflict("通话已结束");
            }
            call.setStatus("ENDED");
            call.setEndedAt(now);
            call.setDurationSeconds(secondsBetween(call.getAnsweredAt(), now));
            call.setEndReason("正常挂断");
            CallSession saved = callRepo.save(call);
            publishCallEvent(saved, "终端挂断通话");
            broadcastCallTerminated(saved, account, "对端挂断", saved.getEndReason());
            return saved;
        }
    }

    /* ---------------- 语音通话（操作台发起 / 结束） ---------------- */

    /** 操作台以虚拟对端身份呼叫终端：创建 RINGING 会话并通过 WebSocket 推送来电事件。 */
    public CallSession consoleDial(String account, String number) {
        return consoleDial(account, number, "SYSTEM");
    }

    public CallSession consoleDial(String account, String number, String operator) {
        synchronized (LOCK) {
            BaseTerminal terminal = requireExistingTerminal(account);
            if (!terminal.isRegistered()) {
                throw ApiException.conflict("终端 " + account + " 尚未完成网络注册");
            }
            if (!broadcaster.isOnline(account)) {
                throw ApiException.conflict("终端 " + account + " 当前不在线（未连接基站事件通道）");
            }
            String peer = trim(number);
            if (peer == null || !Defaults.isVirtualPeer(peer)) {
                throw ApiException.badRequest("主叫对端号码仅支持 9002 / 9003");
            }
            if (activeOrRingingCall(account) != null) {
                throw ApiException.conflict("终端 " + account + " 当前存在进行中的通话");
            }
            LocalDateTime now = LocalDateTime.now();
            CallSession call = new CallSession();
            call.setAccount(account);
            call.setDirection("INBOUND");
            call.setPeer(peer);
            call.setStatus("RINGING");
            call.setStartedAt(now);
            CallSession saved = callRepo.save(call);
            touch(terminal, now);

            broadcaster.broadcast(account, event("call.incoming",
                    "callId", saved.getId(),
                    "account", account,
                    "peer", peer,
                    "number", peer,
                    "time", now.toString()));
            opLog.log(operator, "CONSOLE_DIAL", account, "操作台呼叫终端，对端 " + peer);
            publishCallEvent(saved, "操作台呼叫终端");
            return saved;
        }
    }

    /** 操作台挂断通话（释放基站侧链路并通知终端）。 */
    public CallSession consoleHangup(long callId) {
        return consoleHangup(callId, "SYSTEM");
    }

    public CallSession consoleHangup(long callId, String operator) {
        synchronized (LOCK) {
            CallSession call = callRepo.findById(callId)
                    .orElseThrow(() -> ApiException.notFound("通话不存在：" + callId));
            LocalDateTime now = LocalDateTime.now();
            boolean pendingApproval = "PENDING_APPROVAL".equals(call.getStatus());
            if (pendingApproval) {
                call.setStatus("REJECTED");
                call.setEndedAt(now);
                call.setEndReason("基站取消呼叫申请");
            } else if ("RINGING".equals(call.getStatus())) {
                call.setStatus("ENDED");
                call.setEndedAt(now);
                call.setEndReason("基站取消呼叫");
            } else if ("ACTIVE".equals(call.getStatus())) {
                call.setStatus("ENDED");
                call.setEndedAt(now);
                call.setDurationSeconds(secondsBetween(call.getAnsweredAt(), now));
                call.setEndReason("基站侧挂断");
            } else {
                throw ApiException.conflict("通话已结束");
            }
            CallSession saved = callRepo.save(call);
            if (pendingApproval) {
                approvalService.cancelPendingCall(saved.getId(), "基站操作员取消呼叫申请");
                broadcaster.broadcast(call.getAccount(), event("call.rejected",
                        "callId", saved.getId(),
                        "peer", saved.getPeer(),
                        "reason", saved.getEndReason(),
                        "time", now.toString()));
            } else {
                broadcastCallTerminated(saved, null, "对端挂断", saved.getEndReason());
            }
            opLog.log(operator, "CONSOLE_HANGUP", call.getAccount(),
                    "挂断通话 #" + call.getId() + "，对端 " + call.getPeer() + "，原因 " + saved.getEndReason());
            publishCallEvent(saved, "基站侧挂断通话");
            return saved;
        }
    }

    /* ---------------- 短信 ---------------- */

    /**
     * 终端上行短信：先校验额度（1.00/条），默认进入操作台待审批；
     * 审批通过后受理发送，虚拟对端自动回复。待审批期间返回 status=PENDING 的临时记录（不落库、不扣费）。
     */
    public SmsRecord terminalSendSms(String account, String peerRaw, String bodyRaw) {
        synchronized (LOCK) {
            BaseTerminal terminal = requireRegistered(account);
            String peer = trim(peerRaw);
            String body = trim(bodyRaw);
            if (peer == null) {
                throw ApiException.badRequest("请输入短信接收终端");
            }
            if (body == null || body.length() > 70) {
                throw ApiException.badRequest("短信正文需为 1-70 个字符");
            }
            checkBalance(terminal, Defaults.SMS_FEE, "发送短信");
            if (!approvalService.isAutoApprove("SMS")) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("peer", peer);
                payload.put("body", body);
                approvalService.createPending("SMS", account, peer, "短信发送申请",
                        "终端 " + account + " 申请向 " + peer + " 发送短信：" + brief(body),
                        payload, null);
                SmsRecord pending = new SmsRecord();
                pending.setAccount(account);
                pending.setDirection("MO");
                pending.setPeer(peer);
                pending.setBody(body);
                pending.setSource("TERMINAL");
                pending.setCreatedAt(LocalDateTime.now());
                pending.setStatus("PENDING");
                return pending;
            }
            return executeApprovedSms(account, peer, body, false);
        }
    }

    /** 执行短信授权：扣减 1.00 额度、写入 MO 记录、虚拟对端自动回复；fromApproval 时需通知终端已发送。 */
    private SmsRecord executeApprovedSms(String account, String peerRaw, String bodyRaw, boolean fromApproval) {
        BaseTerminal terminal = requireRegistered(account);
        String peer = trim(peerRaw);
        String body = trim(bodyRaw);
        if (peer == null) {
            throw ApiException.badRequest("请输入短信接收终端");
        }
        if (body == null || body.length() > 70) {
            throw ApiException.badRequest("短信正文需为 1-70 个字符");
        }
        checkBalance(terminal, Defaults.SMS_FEE, "发送短信");
        if (!balanceService.tryCharge(terminal, Defaults.SMS_FEE, "DEDUCT_SMS",
                "上行短信至 " + peer + "：" + brief(body))) {
            throw ApiException.paymentRequired("终端 " + account + " 额度不足，无法发送短信（当前余额 "
                    + balanceService.balanceOf(terminal) + "）");
        }
        LocalDateTime now = LocalDateTime.now();
        SmsRecord saved = saveSms(account, "MO", peer, body, "TERMINAL", now);
        touch(terminal, now);
        publishSmsEvent(saved, "终端上行短信");
        if (fromApproval) {
            broadcaster.broadcast(account, event("sms.sent",
                    "smsId", saved.getId(),
                    "account", account,
                    "peer", peer,
                    "body", body,
                    "time", now.toString()));
        }
        if (Defaults.isVirtualPeer(peer)) {
            String replyBody = Defaults.AUTO_REPLY_BODIES[
                    ThreadLocalRandom.current().nextInt(Defaults.AUTO_REPLY_BODIES.length)];
            SmsRecord reply = saveSms(account, "MT", peer, replyBody, "AUTO_REPLY", LocalDateTime.now());
            publishSmsEvent(reply, "对端自动回复短信");
            broadcaster.broadcast(account, event("sms.incoming",
                    "smsId", reply.getId(),
                    "account", account,
                    "peer", peer,
                    "body", replyBody,
                    "time", reply.getCreatedAt().toString()));
        }
        return saved;
    }

    /** 操作台下发短信到终端：写 MT 记录并通过 WebSocket 推送。 */
    public SmsRecord consoleSendSms(String accountRaw, String peerRaw, String bodyRaw) {
        return consoleSendSms(accountRaw, peerRaw, bodyRaw, "SYSTEM");
    }

    public SmsRecord consoleSendSms(String accountRaw, String peerRaw, String bodyRaw, String operator) {
        synchronized (LOCK) {
            String account = trim(accountRaw);
            if (account == null) {
                throw ApiException.badRequest("请选择目标终端");
            }
            BaseTerminal terminal = requireExistingTerminal(account);
            if (!terminal.isRegistered()) {
                throw ApiException.conflict("终端 " + account + " 尚未完成网络注册");
            }
            String peer = trim(peerRaw);
            if (peer == null || !Defaults.isVirtualPeer(peer)) {
                throw ApiException.badRequest("下发对端号码仅支持 9002 / 9003");
            }
            String body = trim(bodyRaw);
            if (body == null || body.length() > 70) {
                throw ApiException.badRequest("短信正文需为 1-70 个字符");
            }
            LocalDateTime now = LocalDateTime.now();
            SmsRecord saved = saveSms(account, "MT", peer, body, "CONSOLE", now);
            touch(terminal, now);
            opLog.log(operator, "CONSOLE_SMS", account, "向对端 " + peer + " 下发短信：" + brief(body));
            publishSmsEvent(saved, "操作台下发的短信");
            broadcaster.broadcast(account, event("sms.incoming",
                    "smsId", saved.getId(),
                    "account", account,
                    "peer", peer,
                    "body", body,
                    "time", now.toString()));
            return saved;
        }
    }

    /** 统一测试事件入口：type=call 生成一条基站呼入来电；type=sms 生成一条下行业务短信。 */
    public Map<String, Object> simulationTrigger(String account, String type) {
        String kind = type == null ? "" : type.trim().toLowerCase(java.util.Locale.ROOT);
        synchronized (LOCK) {
            if ("call".equals(kind)) {
                String peer = randomPeer();
                CallSession call = consoleDial(account, peer);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("type", "call");
                result.put("callId", call.getId());
                result.put("account", account);
                result.put("peer", peer);
                result.put("status", call.getStatus());
                return result;
            }
            if ("sms".equals(kind)) {
                String key = trim(account);
                if (key == null) {
                    throw ApiException.badRequest("缺少终端账号");
                }
                BaseTerminal terminal = requireRegistered(key);
                String peer = randomPeer();
                String body = Defaults.AUTO_REPLY_BODIES[
                        ThreadLocalRandom.current().nextInt(Defaults.AUTO_REPLY_BODIES.length)];
                LocalDateTime now = LocalDateTime.now();
                SmsRecord record = saveSms(key, "MT", peer, body, "SIMULATION", now);
                touch(terminal, now);
                publishSmsEvent(record, "测试短信触发");
                broadcaster.broadcast(key, event("sms.incoming",
                        "smsId", record.getId(),
                        "account", key,
                        "peer", peer,
                        "body", body,
                        "time", now.toString()));
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("type", "sms");
                result.put("smsId", record.getId());
                result.put("account", key);
                result.put("peer", peer);
                result.put("body", body);
                return result;
            }
            throw ApiException.badRequest("type 仅支持 call 或 sms");
        }
    }

    /* ---------------- 数据连接 ---------------- */

    /**
     * 终端申请建立数据连接：先校验额度（首秒费用 0.01×速率），默认进入待审批队列；
     * 待审批期间返回 status=PENDING_APPROVAL 的临时记录（不落库、不扣费）。
     */
    public DataSession terminalConnectData(String account, int rate) {
        synchronized (LOCK) {
            BaseTerminal terminal = requireRegistered(account);
            requireRate(rate);
            Optional<DataSession> active = dataRepo
                    .findFirstByAccountAndRateKbpsAndStatusOrderByStartedAtDescIdDesc(account, rate, "ACTIVE");
            if (active.isPresent()) {
                throw ApiException.conflict(rate + " kbps 数据连接已建立");
            }
            if (hasPendingData(account)) {
                throw ApiException.conflict("终端 " + account + " 已有待审批的数据连接申请，请等待操作台处理");
            }
            BigDecimal perSecond = dataFee(rate);
            checkBalance(terminal, perSecond, "建立 " + rate + " kbps 数据连接");
            if (!approvalService.isAutoApprove("DATA")) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("rateKbps", rate);
                approvalService.createPending("DATA", account, String.valueOf(rate), "数据连接申请",
                        "终端 " + account + " 申请建立 " + rate + " kbps 数据连接",
                        payload, null);
                DataSession pending = new DataSession();
                pending.setAccount(account);
                pending.setRateKbps(rate);
                pending.setStatus("PENDING_APPROVAL");
                pending.setStartedAt(LocalDateTime.now());
                return pending;
            }
            return executeConnectData(account, rate, false);
        }
    }

    /** 执行数据连接授权：再次校验额度并建立 ACTIVE 数据会话；审批流通过后推送 data.approved 通知终端。 */
    private DataSession executeConnectData(String account, int rate, boolean fromApproval) {
        BaseTerminal terminal = requireRegistered(account);
        requireRate(rate);
        Optional<DataSession> active = dataRepo
                .findFirstByAccountAndRateKbpsAndStatusOrderByStartedAtDescIdDesc(account, rate, "ACTIVE");
        if (active.isPresent()) {
            throw ApiException.conflict(rate + " kbps 数据连接已建立");
        }
        BigDecimal perSecond = dataFee(rate);
        checkBalance(terminal, perSecond, "建立 " + rate + " kbps 数据连接");
        LocalDateTime now = LocalDateTime.now();
        DataSession session = new DataSession();
        session.setAccount(account);
        session.setRateKbps(rate);
        session.setStatus("ACTIVE");
        session.setStartedAt(now);
        touch(terminal, now);
        DataSession saved = dataRepo.save(session);
        publishDataEvent(saved, "建立数据连接");
        if (fromApproval) {
            broadcaster.broadcast(account, event("data.approved",
                    "sessionId", saved.getId(),
                    "account", account,
                    "rateKbps", rate,
                    "status", "ACTIVE",
                    "time", now.toString()));
        }
        return saved;
    }

    /** 终端申请断开数据连接：关闭会话并结算时长与估算流量。 */
    public DataSession terminalDisconnectData(String account, int rate) {
        synchronized (LOCK) {
            requireRate(rate);
            DataSession session = dataRepo
                    .findFirstByAccountAndRateKbpsAndStatusOrderByStartedAtDescIdDesc(account, rate, "ACTIVE")
                    .orElseThrow(() -> ApiException.conflict(rate + " kbps 数据连接未建立"));
            LocalDateTime now = LocalDateTime.now();
            int seconds = secondsBetween(session.getStartedAt(), now);
            session.setStatus("CLOSED");
            session.setEndedAt(now);
            session.setDurationSeconds(seconds);
            session.setEstimatedBytes(rate * 1000L / 8L * seconds);
            DataSession saved = dataRepo.save(session);
            publishDataEvent(saved, "断开数据连接");
            return saved;
        }
    }

    /* ---------------- 审批执行 / 拒绝 / 额度 / 计费 ---------------- */

    /** 审批通过时执行对应业务授权（由 ApprovalService 在待审批状态校验后调用）。 */
    public Object executeApproval(ApprovalRequest approval, String operator) {
        synchronized (LOCK) {
            String bizType = approval.getBizType();
            Map<String, Object> payload = approvalService.payloadOf(approval);
            if ("REGISTRATION".equals(bizType)) {
                RegistrationRecord record = approval.getResultId() == null ? null
                        : regRepo.findById(approval.getResultId()).orElse(null);
                boolean failNext = record != null ? record.isFailNext()
                        : Boolean.TRUE.equals(payload.get("failNext"));
                return executeRegistration(approval.getAccount(), failNext, record);
            }
            if ("CALL".equals(bizType)) {
                Long callId = approval.getResultId();
                if (callId == null && payload.get("callId") != null) {
                    callId = Long.valueOf(String.valueOf(payload.get("callId")));
                }
                CallSession call = callId == null ? null : callRepo.findById(callId).orElse(null);
                if (call == null) {
                    throw ApiException.conflict("待审批的通话申请不存在或已被清理");
                }
                if (!"PENDING_APPROVAL".equals(call.getStatus())) {
                    throw ApiException.conflict("通话申请已处理（当前状态：" + call.getStatus() + "）");
                }
                BaseTerminal terminal = requireRegistered(call.getAccount());
                checkBalance(terminal, Defaults.VOICE_RATE_PER_SECOND, "发起语音通话");
                if (hasOtherCall(call.getAccount(), call.getId())) {
                    throw ApiException.conflict("终端 " + call.getAccount() + " 当前存在其他进行中的通话");
                }
                return executeApprovedCall(call, true);
            }
            if ("SMS".equals(bizType)) {
                String peer = payload.get("peer") == null ? approval.getTarget()
                        : String.valueOf(payload.get("peer"));
                String body = payload.get("body") == null ? null : String.valueOf(payload.get("body"));
                return executeApprovedSms(approval.getAccount(), peer, body, true);
            }
            if ("DATA".equals(bizType)) {
                int rate;
                try {
                    rate = Integer.parseInt(String.valueOf(approval.getTarget()).trim());
                } catch (NumberFormatException ex) {
                    throw ApiException.conflict("数据连接申请的速率参数无效");
                }
                return executeConnectData(approval.getAccount(), rate, true);
            }
            throw ApiException.conflict("未知审批业务类型：" + bizType);
        }
    }

    /** 审批被拒绝或自动取消：回写业务记录并向相关终端推送拒绝结果与原因。 */
    public void handleApprovalRejected(ApprovalRequest approval, String reasonRaw) {
        synchronized (LOCK) {
            String reason = trim(reasonRaw) == null ? "基站审批拒绝" : trim(reasonRaw);
            String bizType = approval.getBizType();
            String account = approval.getAccount();
            LocalDateTime now = LocalDateTime.now();
            boolean cancelled = "CANCELLED".equals(approval.getStatus());
            if ("REGISTRATION".equals(bizType)) {
                String message = (cancelled ? "注册申请已取消：" : "基站审批拒绝：") + reason;
                RegistrationRecord record = approval.getResultId() == null ? null
                        : regRepo.findById(approval.getResultId()).orElse(null);
                if (record != null && "PENDING".equals(record.getStatus())) {
                    record.setStatus("FAILED");
                    record.setReason(truncate(message, 255));
                    record.setFinishTime(now);
                    record.setDurationMs(Duration.between(
                            record.getRequestTime() == null ? now : record.getRequestTime(), now).toMillis());
                    regRepo.save(record);
                }
                if (!cancelled) {
                    broadcaster.broadcast(account, event("registration.result",
                            "recordId", record == null ? null : record.getId(),
                            "account", account,
                            "status", "FAILED",
                            "reason", message));
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("recordId", record == null ? null : record.getId());
                    data.put("status", "FAILED");
                    data.put("reason", message);
                    events.publish("registration.result", account, "网络注册被基站拒绝", message, data);
                    alarmService.onRegistrationResult(account, false, message);
                }
                return;
            }
            if ("CALL".equals(bizType)) {
                Long callId = approval.getResultId();
                CallSession call = callId == null ? null : callRepo.findById(callId).orElse(null);
                if (call != null && "PENDING_APPROVAL".equals(call.getStatus())) {
                    call.setStatus("REJECTED");
                    call.setEndedAt(now);
                    call.setEndReason(truncate((cancelled ? "呼叫申请已取消：" : "基站审批拒绝：") + reason, 100));
                    CallSession saved = callRepo.save(call);
                    if (!cancelled) {
                        broadcaster.broadcast(account, event("call.rejected",
                                "callId", saved.getId(),
                                "peer", saved.getPeer(),
                                "reason", reason,
                                "time", now.toString()));
                    }
                    publishCallEvent(saved, "基站拒绝呼叫申请");
                }
                return;
            }
            if ("SMS".equals(bizType)) {
                if (!cancelled) {
                    broadcaster.broadcast(account, event("sms.rejected",
                            "peer", approval.getTarget(),
                            "reason", reason,
                            "time", now.toString()));
                }
                return;
            }
            if ("DATA".equals(bizType)) {
                if (!cancelled) {
                    broadcaster.broadcast(account, event("data.rejected",
                            "rateKbps", approval.getTarget(),
                            "reason", reason,
                            "time", now.toString()));
                }
            }
        }
    }

    /** 按秒计费：终端呼出通话 0.50/秒，数据连接 0.01/(kbps·秒)；余额耗尽自动中断并通知终端。 */
    public void billingTick() {
        synchronized (LOCK) {
            LocalDateTime now = LocalDateTime.now();
            for (CallSession call : callRepo.findAll()) {
                if ("RINGING".equals(call.getStatus()) && call.getStartedAt() != null
                        && Duration.between(call.getStartedAt(), now).getSeconds() >= Defaults.RINGING_TIMEOUT_SECONDS) {
                    call.setStatus("ENDED");
                    call.setEndedAt(now);
                    call.setEndReason("振铃超时，基站自动结束");
                    CallSession timedOut = callRepo.save(call);
                    broadcastCallTerminated(timedOut, null, "振铃超时", timedOut.getEndReason());
                    publishCallEvent(timedOut, "振铃超时自动结束");
                    continue;
                }
                if (!Defaults.BILLING_ENABLED) {
                    continue;
                }
                if (!"ACTIVE".equals(call.getStatus()) || !"OUTBOUND".equals(call.getDirection())) {
                    continue;
                }
                BaseTerminal terminal = terminalRepo.findByAccount(call.getAccount()).orElse(null);
                if (terminal == null) {
                    continue;
                }
                boolean paid = balanceService.tryCharge(terminal, Defaults.VOICE_RATE_PER_SECOND, "DEDUCT_CALL",
                        "通话 #" + call.getId() + "（对端 " + call.getPeer() + "）计费 1 秒");
                if (!paid) {
                    call.setStatus("ENDED");
                    call.setEndedAt(now);
                    call.setDurationSeconds(secondsBetween(call.getAnsweredAt(), now));
                    call.setEndReason("余额不足，基站中断通话");
                    CallSession saved = callRepo.save(call);
                    broadcastCallTerminated(saved, null, "余额不足，基站中断通话", saved.getEndReason());
                    publishCallEvent(saved, "额度耗尽自动中断通话");
                    events.publish("balance.updated", call.getAccount(), "额度耗尽中断通话",
                            "终端 " + call.getAccount() + " 余额不足，通话 #" + call.getId() + " 已自动中断", null);
                }
            }
            for (DataSession session : dataRepo.findAll()) {
                if (!Defaults.BILLING_ENABLED) {
                    continue;
                }
                if (!"ACTIVE".equals(session.getStatus())) {
                    continue;
                }
                BaseTerminal terminal = terminalRepo.findByAccount(session.getAccount()).orElse(null);
                if (terminal == null) {
                    continue;
                }
                int rate = session.getRateKbps() == null ? 0 : session.getRateKbps();
                boolean paid = balanceService.tryCharge(terminal, dataFee(rate), "DEDUCT_DATA",
                        session.getRateKbps() + " kbps 数据连接 #" + session.getId() + " 计费 1 秒");
                if (!paid) {
                    LocalDateTime end = LocalDateTime.now();
                    int seconds = secondsBetween(session.getStartedAt(), end);
                    session.setStatus("CLOSED");
                    session.setEndedAt(end);
                    session.setDurationSeconds(seconds);
                    session.setEstimatedBytes(rate * 1000L / 8L * seconds);
                    DataSession saved = dataRepo.save(session);
                    publishDataEvent(saved, "额度耗尽自动断开数据连接");
                    broadcaster.broadcast(session.getAccount(), event("data.closed",
                            "sessionId", saved.getId(),
                            "rateKbps", rate,
                            "status", "CLOSED",
                            "reason", "余额不足，基站已断开数据连接",
                            "time", end.toString()));
                    events.publish("balance.updated", session.getAccount(), "额度耗尽断开数据连接",
                            "终端 " + session.getAccount() + " 余额不足，" + rate + " kbps 数据连接已自动断开", null);
                }
            }
        }
    }

    /** 操作台为终端充值额度，写入流水与操作审计。 */
    public BaseTerminal rechargeBalance(String accountRaw, BigDecimal amount, String operator) {
        synchronized (LOCK) {
            String account = trim(accountRaw);
            if (account == null) {
                throw ApiException.badRequest("缺少终端账号");
            }
            if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw ApiException.badRequest("充值额度必须大于 0");
            }
            if (amount.compareTo(new BigDecimal("1000000")) > 0) {
                throw ApiException.badRequest("单次充值额度过大");
            }
            BaseTerminal terminal = requireExistingTerminal(account);
            BigDecimal normalized = amount.setScale(2, RoundingMode.HALF_UP);
            BaseTerminal saved = balanceService.recharge(terminal, normalized,
                    "操作台充值（操作员 " + operator + "）");
            touch(saved, LocalDateTime.now());
            saved.setOnline(broadcaster.isOnline(account));
            opLog.log(operator, "RECHARGE", account,
                    "充值 " + normalized + " 额度，当前余额 " + saved.getBalance());
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("account", account);
            data.put("amount", normalized);
            data.put("balance", saved.getBalance());
            events.publish("balance.updated", account, "终端额度充值",
                    "操作员 " + operator + " 为终端 " + account + " 充值 " + normalized
                            + "，当前余额 " + saved.getBalance(),
                    data);
            return saved;
        }
    }

    /* ---------------- 操作台查询 ---------------- */

    /** 操作台总览统计与最近记录。 */
    public Map<String, Object> overview() {
        List<BaseTerminal> terminals = terminalRepo.findAll();
        int onlineTerminals = 0;
        int registeredTerminals = 0;
        for (BaseTerminal terminal : terminals) {
            if (broadcaster.isOnline(terminal.getAccount())) {
                onlineTerminals++;
            }
            if (terminal.isRegistered()) {
                registeredTerminals++;
            }
        }
        List<RegistrationRecord> registrations = regRepo.findAllByOrderByRequestTimeDescIdDesc();
        int successRegistrations = 0;
        int failedRegistrations = 0;
        for (RegistrationRecord record : registrations) {
            if ("SUCCESS".equals(record.getStatus())) {
                successRegistrations++;
            } else if ("FAILED".equals(record.getStatus())) {
                failedRegistrations++;
            }
        }
        List<CallSession> calls = callRepo.findAllByOrderByStartedAtDescIdDesc();
        int activeCalls = 0;
        int ringingCalls = 0;
        for (CallSession call : calls) {
            if ("ACTIVE".equals(call.getStatus())) {
                activeCalls++;
            } else if ("RINGING".equals(call.getStatus())) {
                ringingCalls++;
            }
        }
        List<SmsRecord> smses = smsRepo.findAllByOrderByCreatedAtDescIdDesc();
        int moSms = 0;
        int mtSms = 0;
        for (SmsRecord sms : smses) {
            if ("MO".equals(sms.getDirection())) {
                moSms++;
            } else if ("MT".equals(sms.getDirection())) {
                mtSms++;
            }
        }
        List<DataSession> dataSessions = dataRepo.findAllByOrderByStartedAtDescIdDesc();
        int activeDataSessions = 0;
        for (DataSession session : dataSessions) {
            if ("ACTIVE".equals(session.getStatus())) {
                activeDataSessions++;
            }
        }

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("serverTime", System.currentTimeMillis());
        map.put("totalTerminals", terminals.size());
        map.put("onlineTerminals", onlineTerminals);
        map.put("registeredTerminals", registeredTerminals);
        map.put("totalRegistrations", registrations.size());
        map.put("successRegistrations", successRegistrations);
        map.put("failedRegistrations", failedRegistrations);
        map.put("totalCalls", calls.size());
        map.put("activeCalls", activeCalls);
        map.put("ringingCalls", ringingCalls);
        map.put("totalSms", smses.size());
        map.put("moSms", moSms);
        map.put("mtSms", mtSms);
        map.put("totalDataSessions", dataSessions.size());
        map.put("activeDataSessions", activeDataSessions);
        map.put("pendingApprovals", approvalService.pendingCount());
        map.put("recentRegistrations", recent(registrations));
        map.put("recentCalls", recent(calls));
        map.put("recentSms", recent(smses));
        map.put("recentDataSessions", recent(dataSessions));
        return map;
    }

    public List<BaseTerminal> listTerminals() {
        List<BaseTerminal> terminals = terminalRepo.findAllByOrderByLastSeenDescIdDesc();
        for (BaseTerminal terminal : terminals) {
            terminal.setOnline(broadcaster.isOnline(terminal.getAccount()));
            terminal.setBalance(balanceService.balanceOf(terminal));
        }
        return terminals;
    }

    public List<RegistrationRecord> listRegistrations() {
        return regRepo.findAllByOrderByRequestTimeDescIdDesc();
    }

    public List<CallSession> listCalls() {
        return callRepo.findAllByOrderByStartedAtDescIdDesc();
    }

    public List<SmsRecord> listSms() {
        return smsRepo.findAllByOrderByCreatedAtDescIdDesc();
    }

    public List<DataSession> listDataSessions() {
        return dataRepo.findAllByOrderByStartedAtDescIdDesc();
    }

    /* ---------------- 内部工具 ---------------- */

    private BaseTerminal ensureTerminal(String account) {
        String key = trim(account);
        if (key == null) {
            throw ApiException.badRequest("缺少终端账号");
        }
        Optional<BaseTerminal> existing = terminalRepo.findByAccount(key);
        if (existing.isPresent()) {
            BaseTerminal terminal = existing.get();
            terminal.setBalance(balanceService.balanceOf(terminal));
            return terminal;
        }
        BaseTerminal terminal = new BaseTerminal();
        terminal.setAccount(key);
        terminal.setBalance(Defaults.INITIAL_BALANCE);
        terminal.setCreatedAt(LocalDateTime.now());
        terminal.setLastSeen(LocalDateTime.now());
        BaseTerminal saved = terminalRepo.save(terminal);
        balanceService.initNewTerminal(saved);
        return saved;
    }

    private BaseTerminal requireExistingTerminal(String account) {
        String key = trim(account);
        if (key == null) {
            throw ApiException.badRequest("缺少终端账号");
        }
        return terminalRepo.findByAccount(key)
                .orElseThrow(() -> ApiException.notFound("终端档案不存在：" + key));
    }

    private BaseTerminal requireRegistered(String account) {
        BaseTerminal terminal = requireExistingTerminal(account);
        if (!terminal.isRegistered()) {
            throw ApiException.conflict("终端 " + account + " 未完成网络注册，无法使用基站业务");
        }
        return terminal;
    }

    private void touch(BaseTerminal terminal, LocalDateTime now) {
        terminal.setLastSeen(now);
        terminalRepo.save(terminal);
    }

    private void clearAllocation(BaseTerminal terminal) {
        terminal.setRegistered(false);
        terminal.setSatelliteId(null);
        terminal.setSpotBeamId(null);
        terminal.setChannelNo(null);
    }

    /** 在 1..CHANNEL_CAPACITY 中分配一条未被其他已注册终端占用的信道，无空闲返回 0。 */
    private int allocateChannel(String account) {
        Set<Integer> used = new HashSet<>();
        for (BaseTerminal terminal : terminalRepo.findAll()) {
            if (terminal.isRegistered() && terminal.getChannelNo() != null
                    && !account.equals(terminal.getAccount())) {
                used.add(terminal.getChannelNo());
            }
        }
        for (int channel = 1; channel <= Defaults.CHANNEL_CAPACITY; channel++) {
            if (!used.contains(channel)) {
                return channel;
            }
        }
        return 0;
    }

    private CallSession activeOrRingingCall(String account) {
        return findParticipantCall(account, Arrays.asList("PENDING_APPROVAL", "RINGING", "ACTIVE"), null);
    }

    private CallSession findCurrentCall(String account) {
        return findParticipantCall(account, Arrays.asList("PENDING_APPROVAL", "RINGING", "ACTIVE"), null);
    }

    private boolean hasOtherCall(String account, Long excludeCallId) {
        return findParticipantCall(account, Arrays.asList("PENDING_APPROVAL", "RINGING", "ACTIVE"),
                excludeCallId) != null;
    }

    /** 查找与 account 相关（主叫 account 或被叫 peer）且处于指定状态的最近一条通话会话。 */
    private CallSession findParticipantCall(String account, List<String> statuses, Long excludeCallId) {
        for (CallSession call : callRepo.findAllByOrderByStartedAtDescIdDesc()) {
            if (excludeCallId != null && excludeCallId.equals(call.getId())) {
                continue;
            }
            if (!statuses.contains(call.getStatus())) {
                continue;
            }
            if (account.equals(call.getAccount()) || account.equals(call.getPeer())) {
                return call;
            }
        }
        return null;
    }

    private boolean isCallParticipant(CallSession call, String account) {
        return account.equals(call.getAccount()) || account.equals(call.getPeer());
    }

    private CallSession requireRingingCall(String account, Long callId) {
        CallSession call;
        if (callId == null) {
            call = findParticipantCall(account, Arrays.asList("RINGING"), null);
            if (call == null) {
                throw ApiException.conflict("当前没有待接听的来电");
            }
        } else {
            call = callRepo.findById(callId)
                    .orElseThrow(() -> ApiException.notFound("通话不存在：" + callId));
            if (!isCallParticipant(call, account)) {
                throw ApiException.notFound("通话不存在：" + callId);
            }
        }
        if (!"RINGING".equals(call.getStatus())) {
            throw ApiException.conflict("当前来电已结束或已接听");
        }
        return call;
    }

    /** 通知通话双方/相关终端会话已终止（excludeAccount 不为空时跳过该终端）。 */
    private void broadcastCallTerminated(CallSession call, String excludeAccount, String reason, String endReason) {
        Set<String> targets = new LinkedHashSet<>();
        if (call.getAccount() != null) {
            targets.add(call.getAccount());
        }
        if (call.getPeer() != null && terminalRepo.findByAccount(call.getPeer()).isPresent()) {
            targets.add(call.getPeer());
        }
        for (String target : targets) {
            if (excludeAccount != null && excludeAccount.equals(target)) {
                continue;
            }
            broadcaster.broadcast(target, event("call.ended",
                    "callId", call.getId(),
                    "account", target,
                    "peer", target.equals(call.getAccount()) ? call.getPeer() : call.getAccount(),
                    "reason", reason,
                    "endReason", endReason,
                    "time", LocalDateTime.now().toString()));
        }
    }

    private void checkBalance(BaseTerminal terminal, BigDecimal required, String action) {
        if (!Defaults.BILLING_ENABLED) {
            return;
        }
        BigDecimal balance = balanceService.balanceOf(terminal);
        if (balance.compareTo(required) < 0) {
            throw ApiException.paymentRequired("终端 " + terminal.getAccount() + " 额度不足，无法" + action
                    + "（当前余额 " + balance + "，至少需要 " + required + "）");
        }
    }

    private BigDecimal dataFee(int rate) {
        return Defaults.DATA_RATE_PER_KBPS_SECOND.multiply(BigDecimal.valueOf(rate))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private boolean hasPendingData(String account) {
        if (approvalService.hasPending("DATA", account)) {
            return true;
        }
        return false;
    }

    private String truncate(String text, int max) {
        if (text == null) {
            return null;
        }
        return text.length() <= max ? text : text.substring(0, max);
    }

    private SmsRecord saveSms(String account, String direction, String peer, String body, String source,
            LocalDateTime createdAt) {
        SmsRecord record = new SmsRecord();
        record.setAccount(account);
        record.setDirection(direction);
        record.setPeer(peer);
        record.setBody(body);
        record.setSource(source);
        record.setCreatedAt(createdAt);
        return smsRepo.save(record);
    }

    private void requireRate(int rate) {
        if (!Defaults.isSupportedRate(rate)) {
            throw ApiException.badRequest("不支持的数据速率：" + rate);
        }
    }

    private int secondsBetween(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            return 0;
        }
        return (int) Math.max(0, Duration.between(start, end).getSeconds());
    }

    private String randomPeer() {
        return Defaults.VIRTUAL_PEERS.get(ThreadLocalRandom.current().nextInt(Defaults.VIRTUAL_PEERS.size()));
    }

    private <T> List<T> recent(List<T> list) {
        if (list.size() <= RECENT_LIMIT) {
            return list;
        }
        return new ArrayList<>(list.subList(0, RECENT_LIMIT));
    }

    private String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String pad2(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    private String allocationText(BaseTerminal terminal) {
        String satellite = terminal.getSatelliteId() == null ? "无卫星" : terminal.getSatelliteId();
        String beam = terminal.getSpotBeamId() == null ? "无波束" : terminal.getSpotBeamId();
        String channel = terminal.getChannelNo() == null ? "无信道" : "CH" + pad2(terminal.getChannelNo());
        return satellite + " / " + beam + " / " + channel;
    }

    private void publishCallEvent(CallSession call, String title) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("callId", call.getId());
        data.put("direction", call.getDirection());
        data.put("peer", call.getPeer());
        data.put("status", call.getStatus());
        data.put("durationSeconds", call.getDurationSeconds());
        data.put("endReason", call.getEndReason());
        events.publish("call.updated", call.getAccount(), title,
                "对端 " + call.getPeer() + " · 状态 " + call.getStatus(), data);
    }

    private void publishSmsEvent(SmsRecord sms, String title) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("smsId", sms.getId());
        data.put("direction", sms.getDirection());
        data.put("peer", sms.getPeer());
        data.put("source", sms.getSource());
        data.put("body", sms.getBody());
        events.publish("sms.created", sms.getAccount(), title,
                "对端 " + sms.getPeer() + "：" + brief(sms.getBody()), data);
    }

    private void publishDataEvent(DataSession session, String title) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("sessionId", session.getId());
        data.put("rateKbps", session.getRateKbps());
        data.put("status", session.getStatus());
        data.put("durationSeconds", session.getDurationSeconds());
        data.put("estimatedBytes", session.getEstimatedBytes());
        events.publish("data.updated", session.getAccount(), title,
                session.getRateKbps() + " kbps · 状态 " + session.getStatus(), data);
    }

    private String brief(String text) {
        if (text == null) {
            return "";
        }
        return text.length() <= 40 ? text : text.substring(0, 40) + "…";
    }

    private Map<String, Object> event(String type, Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("type", type);
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }
}
