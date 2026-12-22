package com.jtrs.basestation.service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.domain.CallSession;
import com.jtrs.basestation.domain.DataSession;
import com.jtrs.basestation.repo.BaseTerminalRepository;
import com.jtrs.basestation.repo.CallSessionRepository;
import com.jtrs.basestation.repo.DataSessionRepository;
import com.jtrs.basestation.support.Defaults;
import com.jtrs.basestation.ws.EventBroadcaster;

/** 运行态势快照：一次请求返回当前指标、16 路信道资源、活跃通话/数据、未处理告警与最近事件。 */
@Service
public class SituationService {

    private final BaseTerminalRepository terminalRepo;
    private final CallSessionRepository callRepo;
    private final DataSessionRepository dataRepo;
    private final ResourceService resourceService;
    private final AlarmService alarmService;
    private final ConsoleEventService events;
    private final EventBroadcaster broadcaster;

    public SituationService(BaseTerminalRepository terminalRepo, CallSessionRepository callRepo,
            DataSessionRepository dataRepo, ResourceService resourceService, AlarmService alarmService,
            ConsoleEventService events, EventBroadcaster broadcaster) {
        this.terminalRepo = terminalRepo;
        this.callRepo = callRepo;
        this.dataRepo = dataRepo;
        this.resourceService = resourceService;
        this.alarmService = alarmService;
        this.events = events;
        this.broadcaster = broadcaster;
    }

    public Map<String, Object> snapshot() {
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
        List<CallSession> activeCalls = callRepo
                .findByStatusInOrderByStartedAtDescIdDesc(Arrays.asList("RINGING", "ACTIVE"));
        int ringingCalls = 0;
        int talkingCalls = 0;
        for (CallSession call : activeCalls) {
            if ("RINGING".equals(call.getStatus())) {
                ringingCalls++;
            } else if ("ACTIVE".equals(call.getStatus())) {
                talkingCalls++;
            }
        }
        List<DataSession> activeData = dataRepo.findByStatusOrderByStartedAtDescIdDesc("ACTIVE");
        List<Map<String, Object>> channels = resourceService.channels();
        int occupied = 0;
        for (Map<String, Object> channel : channels) {
            if ("OCCUPIED".equals(channel.get("status"))) {
                occupied++;
            }
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalTerminals", terminals.size());
        summary.put("onlineTerminals", onlineTerminals);
        summary.put("registeredTerminals", registeredTerminals);
        summary.put("channelCapacity", Defaults.CHANNEL_CAPACITY);
        summary.put("occupiedChannels", occupied);
        summary.put("channelUsagePercent",
                (int) Math.round(occupied * 100.0 / Defaults.CHANNEL_CAPACITY));
        summary.put("activeCalls", talkingCalls);
        summary.put("ringingCalls", ringingCalls);
        summary.put("activeDataSessions", activeData.size());
        summary.put("openAlarms", alarmService.countOpen());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("serverTime", System.currentTimeMillis());
        result.put("summary", summary);
        result.put("channels", channels);
        result.put("activeCalls", activeCalls);
        result.put("activeData", activeData);
        result.put("alarms", alarmService.activeTop(6));
        result.put("recentEvents", events.recent(30));
        return result;
    }
}
