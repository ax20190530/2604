package com.jtrs.basestation.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.jtrs.basestation.domain.Alarm;
import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.domain.CallSession;
import com.jtrs.basestation.domain.DataSession;
import com.jtrs.basestation.domain.OperationLog;
import com.jtrs.basestation.domain.RegistrationRecord;
import com.jtrs.basestation.domain.SmsRecord;
import com.jtrs.basestation.repo.AlarmRepository;
import com.jtrs.basestation.repo.BaseTerminalRepository;
import com.jtrs.basestation.repo.CallSessionRepository;
import com.jtrs.basestation.repo.DataSessionRepository;
import com.jtrs.basestation.repo.OperationLogRepository;
import com.jtrs.basestation.repo.RegistrationRecordRepository;
import com.jtrs.basestation.repo.SmsRecordRepository;
import com.jtrs.basestation.support.ApiException;
import com.jtrs.basestation.ws.EventBroadcaster;

/** 终端 360 视图：聚合单个终端的注册、通话、短信、数据、告警、操作审计为统一时间线。 */
@Service
public class TimelineService {

    private static final int LIMIT = 200;

    private final BaseTerminalRepository terminalRepo;
    private final RegistrationRecordRepository regRepo;
    private final CallSessionRepository callRepo;
    private final SmsRecordRepository smsRepo;
    private final DataSessionRepository dataRepo;
    private final AlarmRepository alarmRepo;
    private final OperationLogRepository opRepo;
    private final ResourceService resourceService;
    private final EventBroadcaster broadcaster;

    public TimelineService(BaseTerminalRepository terminalRepo, RegistrationRecordRepository regRepo,
            CallSessionRepository callRepo, SmsRecordRepository smsRepo, DataSessionRepository dataRepo,
            AlarmRepository alarmRepo, OperationLogRepository opRepo, ResourceService resourceService,
            EventBroadcaster broadcaster) {
        this.terminalRepo = terminalRepo;
        this.regRepo = regRepo;
        this.callRepo = callRepo;
        this.smsRepo = smsRepo;
        this.dataRepo = dataRepo;
        this.alarmRepo = alarmRepo;
        this.opRepo = opRepo;
        this.resourceService = resourceService;
        this.broadcaster = broadcaster;
    }

    public Map<String, Object> timeline(String accountRaw) {
        String account = accountRaw == null ? null : accountRaw.trim();
        if (account == null || account.isEmpty()) {
            throw ApiException.badRequest("缺少终端账号");
        }
        BaseTerminal terminal = terminalRepo.findByAccount(account)
                .orElseThrow(() -> ApiException.notFound("终端档案不存在：" + account));
        terminal.setOnline(broadcaster.isOnline(account));

        List<Map<String, Object>> items = new ArrayList<>();
        for (RegistrationRecord record : regRepo.findByAccountOrderByRequestTimeDescIdDesc(account)) {
            String satellite = record.getSatelliteId() == null ? "" : " · " + record.getSatelliteId()
                    + " / " + record.getSpotBeamId()
                    + (record.getChannelNo() == null ? "" : " / CH" + pad2(record.getChannelNo()));
            items.add(item("REGISTRATION", localTime(record.getRequestTime()),
                    "SUCCESS".equals(record.getStatus()) ? "网络注册成功" : "网络注册失败",
                    (record.getReason() == null ? "" : record.getReason()) + satellite,
                    record.getStatus()));
        }
        for (CallSession call : callRepo.findByAccountOrderByStartedAtDescIdDesc(account)) {
            String direction = "OUTBOUND".equals(call.getDirection()) ? "终端呼出" : "基站呼入终端";
            String title = direction + " · 对端 " + call.getPeer();
            StringBuilder detail = new StringBuilder("状态 ").append(call.getStatus());
            if (call.getDurationSeconds() != null) {
                detail.append(" · 时长 ").append(call.getDurationSeconds()).append(" 秒");
            }
            if (call.getEndReason() != null) {
                detail.append(" · ").append(call.getEndReason());
            }
            items.add(item("CALL", localTime(call.getStartedAt()), title, detail.toString(), call.getStatus()));
        }
        for (SmsRecord sms : smsRepo.findByAccountOrderByCreatedAtDescIdDesc(account)) {
            String direction = "MO".equals(sms.getDirection()) ? "终端上行短信" : "基站下行短信";
            items.add(item("SMS", localTime(sms.getCreatedAt()),
                    direction + " · 对端 " + sms.getPeer(),
                    (sms.getBody() == null ? "" : sms.getBody()) + "（来源 " + sms.getSource() + "）",
                    sms.getDirection()));
        }
        for (DataSession session : dataRepo.findByAccountOrderByStartedAtDescIdDesc(account)) {
            String title = session.getRateKbps() + " kbps 数据连接";
            StringBuilder detail = new StringBuilder("状态 ").append(session.getStatus());
            if (session.getDurationSeconds() != null) {
                detail.append(" · 时长 ").append(session.getDurationSeconds()).append(" 秒");
            }
            if (session.getEstimatedBytes() != null) {
                detail.append(" · 估算流量 ").append(session.getEstimatedBytes()).append(" 字节");
            }
            items.add(item("DATA", localTime(session.getStartedAt()), title, detail.toString(), session.getStatus()));
        }
        for (Alarm alarm : alarmRepo.findByAccountOrderByCreatedAtDescIdDesc(account)) {
            items.add(item("ALARM", localTime(alarm.getCreatedAt()),
                    "告警：" + alarm.getTitle(),
                    alarm.getDetail() + "（状态 " + alarm.getStatus() + "）",
                    alarm.getStatus()));
        }
        for (OperationLog log : opRepo.findByTargetOrderByCreatedAtDescIdDesc(account)) {
            items.add(item("OPERATION", localTime(log.getCreatedAt()),
                    "操作员 " + log.getOperator() + " · " + log.getAction(),
                    log.getDetail(), log.getAction()));
        }

        items.sort((a, b) -> {
            LocalDateTime left = (LocalDateTime) a.get("time");
            LocalDateTime right = (LocalDateTime) b.get("time");
            if (left == null && right == null) {
                return 0;
            }
            if (left == null) {
                return 1;
            }
            if (right == null) {
                return -1;
            }
            return right.compareTo(left);
        });
        if (items.size() > LIMIT) {
            items = new ArrayList<>(items.subList(0, LIMIT));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("account", account);
        result.put("serverTime", System.currentTimeMillis());
        result.put("terminal", terminal);
        result.put("activeCall", resourceService.activeCall(account));
        result.put("activeData", resourceService.activeData(account));
        result.put("timeline", items);
        return result;
    }

    private Map<String, Object> item(String kind, LocalDateTime time, String title, String detail, String status) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("kind", kind);
        item.put("time", time);
        item.put("title", title);
        item.put("detail", detail);
        item.put("status", status);
        return item;
    }

    private LocalDateTime localTime(LocalDateTime time) {
        return time == null ? LocalDateTime.now() : time;
    }

    private String pad2(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }
}
