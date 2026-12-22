package com.jtrs.basestation.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.jtrs.basestation.domain.Alarm;
import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.repo.AlarmRepository;
import com.jtrs.basestation.repo.BaseTerminalRepository;
import com.jtrs.basestation.support.ApiException;
import com.jtrs.basestation.support.Defaults;
import com.jtrs.basestation.ws.EventBroadcaster;

/** 告警中心：注册失败、终端离线（15 秒宽限）、信道占满三类规则的产生、确认与自动恢复。 */
@Service
public class AlarmService {

    private static final Logger log = LoggerFactory.getLogger(AlarmService.class);
    private static final List<String> ACTIVE_STATUSES = Arrays.asList("OPEN", "ACKED");

    private final AlarmRepository alarmRepo;
    private final BaseTerminalRepository terminalRepo;
    private final ConsoleEventService events;
    private final EventBroadcaster broadcaster;
    private final OperationLogService opLog;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(new ThreadFactory() {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "alarm-offline-check");
            thread.setDaemon(true);
            return thread;
        }
    });

    public AlarmService(AlarmRepository alarmRepo, BaseTerminalRepository terminalRepo,
            ConsoleEventService events, EventBroadcaster broadcaster, OperationLogService opLog) {
        this.alarmRepo = alarmRepo;
        this.terminalRepo = terminalRepo;
        this.events = events;
        this.broadcaster = broadcaster;
        this.opLog = opLog;
    }

    public synchronized List<Alarm> list(String status) {
        if (status == null || status.trim().isEmpty()) {
            return alarmRepo.findAllByOrderByCreatedAtDescIdDesc();
        }
        return alarmRepo.findByStatusOrderByCreatedAtDescIdDesc(status.trim().toUpperCase(Locale.ROOT));
    }

    public synchronized List<Alarm> activeTop(int limit) {
        List<Alarm> list = alarmRepo.findByStatusInOrderByCreatedAtDescIdDesc(ACTIVE_STATUSES);
        if (list.size() <= limit) {
            return list;
        }
        return new ArrayList<>(list.subList(0, limit));
    }

    public synchronized long countOpen() {
        return alarmRepo.countByStatus("OPEN");
    }

    /** 注册受理完成后调用：失败产生告警；成功时检查是否已占满全部信道。 */
    public synchronized void onRegistrationResult(String account, boolean success, String reason) {
        if (success) {
            checkChannelFull();
            return;
        }
        createOpen("REG_FAILED", "warning", account, "终端注册失败",
                "终端 " + account + " 注册失败：" + reason);
        checkChannelFull();
    }

    public synchronized void checkChannelFull() {
        int occupied = countOccupiedChannels();
        if (occupied >= Defaults.CHANNEL_CAPACITY) {
            createOpen("CHANNEL_FULL", "warning", null, "信道资源已满",
                    "基站 " + Defaults.CHANNEL_CAPACITY + " 条信道已全部占用，新终端注册将被拒绝");
        } else {
            clearActive("CHANNEL_FULL", null);
        }
    }

    /** 终端释放注册资源（正常退出或基站强制释放）后清理离线告警并检查信道占用。 */
    public synchronized void onRelease(String account) {
        clearActive("TERMINAL_OFFLINE", account);
        checkChannelFull();
    }

    public synchronized void onTerminalOnline(String account) {
        clearActive("TERMINAL_OFFLINE", account);
    }

    /** 事件通道断开后延迟 15 秒复查，仍离线且已注册则产生离线告警。 */
    public void onTerminalOffline(final String account) {
        if (account == null || account.trim().isEmpty()) {
            return;
        }
        scheduler.schedule(new Runnable() {
            @Override
            public void run() {
                checkOffline(account);
            }
        }, 15, TimeUnit.SECONDS);
    }

    private synchronized void checkOffline(String account) {
        try {
            if (broadcaster.isOnline(account)) {
                return;
            }
            BaseTerminal terminal = terminalRepo.findByAccount(account).orElse(null);
            if (terminal == null || !terminal.isRegistered()) {
                return;
            }
            createOpen("TERMINAL_OFFLINE", "critical", account, "终端离线",
                    "终端 " + account + " 已注册，但事件通道断开超过 15 秒");
        } catch (RuntimeException ex) {
            log.warn("终端离线告警检查失败：{}", ex.getMessage());
        }
    }

    public synchronized Alarm ack(long id, String operator) {
        Alarm alarm = alarmRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("告警不存在：" + id));
        if ("CLEARED".equals(alarm.getStatus())) {
            throw ApiException.conflict("告警已恢复，无需确认");
        }
        if ("ACKED".equals(alarm.getStatus())) {
            throw ApiException.conflict("告警已由 " + alarm.getAckedBy() + " 确认");
        }
        if (!"OPEN".equals(alarm.getStatus())) {
            throw ApiException.conflict("告警状态不允许确认");
        }
        alarm.setStatus("ACKED");
        alarm.setAckedAt(LocalDateTime.now());
        alarm.setAckedBy(operator);
        Alarm saved = alarmRepo.save(alarm);
        opLog.log(operator, "ALARM_ACK", saved.getAccount() == null ? "系统" : saved.getAccount(),
                "确认告警 #" + saved.getId() + "：" + saved.getTitle());
        publishUpdated(saved, "告警已确认", "操作员 " + operator + " 确认了告警 #" + saved.getId());
        return saved;
    }

    public synchronized List<Alarm> ackAll(String operator) {
        List<Alarm> openAlarms = alarmRepo.findByStatusOrderByCreatedAtDescIdDesc("OPEN");
        List<Alarm> acked = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Alarm alarm : openAlarms) {
            alarm.setStatus("ACKED");
            alarm.setAckedAt(now);
            alarm.setAckedBy(operator);
            Alarm saved = alarmRepo.save(alarm);
            acked.add(saved);
            publishUpdated(saved, "告警已确认", "操作员 " + operator + " 批量确认了告警 #" + saved.getId());
        }
        if (!acked.isEmpty()) {
            opLog.log(operator, "ALARM_ACK", "全部", "批量确认未处理告警 " + acked.size() + " 条");
        }
        return acked;
    }

    private int countOccupiedChannels() {
        Set<Integer> channels = new HashSet<>();
        for (BaseTerminal terminal : terminalRepo.findAll()) {
            if (terminal.isRegistered() && terminal.getChannelNo() != null) {
                channels.add(terminal.getChannelNo());
            }
        }
        return channels.size();
    }

    private Alarm createOpen(String type, String severity, String account, String title, String detail) {
        Alarm existing = findActive(type, account);
        if (existing != null) {
            return existing;
        }
        Alarm alarm = new Alarm();
        alarm.setType(type);
        alarm.setSeverity(severity);
        alarm.setAccount(account);
        alarm.setTitle(title);
        alarm.setDetail(detail);
        alarm.setStatus("OPEN");
        alarm.setCreatedAt(LocalDateTime.now());
        Alarm saved = alarmRepo.save(alarm);
        events.publish("alarm.created", account, title, detail, alarmData(saved));
        return saved;
    }

    private void clearActive(String type, String account) {
        for (Alarm alarm : findActiveList(type, account)) {
            alarm.setStatus("CLEARED");
            alarm.setClearedAt(LocalDateTime.now());
            Alarm saved = alarmRepo.save(alarm);
            publishUpdated(saved, "告警已恢复",
                    "告警 #" + saved.getId() + "（" + saved.getTitle() + "）已恢复");
        }
    }

    private Alarm findActive(String type, String account) {
        List<Alarm> list = findActiveList(type, account);
        return list.isEmpty() ? null : list.get(0);
    }

    private List<Alarm> findActiveList(String type, String account) {
        if (account == null) {
            return alarmRepo.findByTypeAndAccountIsNullAndStatusInOrderByCreatedAtDescIdDesc(type, ACTIVE_STATUSES);
        }
        return alarmRepo.findByTypeAndAccountAndStatusInOrderByCreatedAtDescIdDesc(type, account, ACTIVE_STATUSES);
    }

    private void publishUpdated(Alarm alarm, String title, String detail) {
        events.publish("alarm.updated", alarm.getAccount(), title, detail, alarmData(alarm));
    }

    private Map<String, Object> alarmData(Alarm alarm) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("alarm", alarm);
        return data;
    }
}
