package com.jtrs.basestation.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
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

/** 信道资源池：按现有分配规则（1..16 信道、卫星轮转、BEAM-B-信道号）实时计算占用与活跃业务。 */
@Service
public class ResourceService {

    private static final String[] TRANSMIT_FREQUENCIES = new String[] {
            "1626.50 MHz", "1646.50 MHz", "1660.50 MHz",
            "1530.00 MHz", "1545.00 MHz", "1559.00 MHz"
    };

    private final BaseTerminalRepository terminalRepo;
    private final CallSessionRepository callRepo;
    private final DataSessionRepository dataRepo;
    private final EventBroadcaster broadcaster;

    public ResourceService(BaseTerminalRepository terminalRepo, CallSessionRepository callRepo,
            DataSessionRepository dataRepo, EventBroadcaster broadcaster) {
        this.terminalRepo = terminalRepo;
        this.callRepo = callRepo;
        this.dataRepo = dataRepo;
        this.broadcaster = broadcaster;
    }

    public Map<String, Object> overview() {
        List<Map<String, Object>> channels = channels();
        int occupied = 0;
        for (Map<String, Object> item : channels) {
            if ("OCCUPIED".equals(item.get("status"))) {
                occupied++;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("serverTime", System.currentTimeMillis());
        result.put("channelCapacity", Defaults.CHANNEL_CAPACITY);
        result.put("occupiedChannels", occupied);
        result.put("channels", channels);
        return result;
    }

    public List<Map<String, Object>> channels() {
        Map<Integer, BaseTerminal> byChannel = new HashMap<>();
        for (BaseTerminal terminal : terminalRepo.findAll()) {
            if (terminal.isRegistered() && terminal.getChannelNo() != null
                    && terminal.getChannelNo() >= 1 && terminal.getChannelNo() <= Defaults.CHANNEL_CAPACITY) {
                byChannel.put(terminal.getChannelNo(), terminal);
            }
        }
        Map<String, CallSession> callByAccount = new HashMap<>();
        for (CallSession call : callRepo
                .findByStatusInOrderByStartedAtDescIdDesc(Arrays.asList("RINGING", "ACTIVE"))) {
            if (call.getAccount() != null && !callByAccount.containsKey(call.getAccount())) {
                callByAccount.put(call.getAccount(), call);
            }
        }
        Map<String, DataSession> dataByAccount = new HashMap<>();
        for (DataSession session : dataRepo.findByStatusOrderByStartedAtDescIdDesc("ACTIVE")) {
            if (session.getAccount() != null && !dataByAccount.containsKey(session.getAccount())) {
                dataByAccount.put(session.getAccount(), session);
            }
        }

        List<Map<String, Object>> list = new ArrayList<>();
        long epochSec = System.currentTimeMillis() / 1000L;
        for (int channel = 1; channel <= Defaults.CHANNEL_CAPACITY; channel++) {
            boolean receive = channel <= Defaults.RECEIVE_CHANNEL_COUNT;
            int linkNo = receive ? channel : channel - Defaults.RECEIVE_CHANNEL_COUNT;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("channelNo", channel);
            item.put("linkType", receive ? "RECEIVE" : "TRANSMIT");
            item.put("linkNo", linkNo);
            item.put("linkLabel", (receive ? "RX" : "TX") + pad2(linkNo));
            item.put("satelliteId", "SAT-0" + (((channel - 1) % Defaults.SATELLITE_COUNT) + 1));
            item.put("spotBeamId", "BEAM-B-" + pad2(channel));
            BaseTerminal terminal = byChannel.get(channel);
            boolean occupied = terminal != null;
            // 帧计数、误码率、信号幅度、通道类型、全球频点为基站信道遥测展示数据
            long dayTick = (epochSec % 86400L) / 3L;
            long frameCount = 86000L + channel * 13721L + dayTick * (receive ? 7L : 11L)
                    + (occupied ? 4200L : 0L);
            item.put("frameCount", frameCount);
            if (receive) {
                double bitErrorRate = 0.00006 + ((channel * 13) % 9) * 0.00001
                        + (occupied ? 0.00002 : 0.0);
                double signalAmplitude = -66.5 + channel * 0.85 - (occupied ? 1.1 : 0.0);
                item.put("bitErrorRate", Math.round(bitErrorRate * 1000000d) / 1000000d);
                item.put("signalAmplitude", Math.round(signalAmplitude * 10d) / 10d);
            } else {
                item.put("channelType", linkNo % 2 == 1 ? "全球波束" : "点波束");
                item.put("globalFrequency", TRANSMIT_FREQUENCIES[(linkNo - 1) % TRANSMIT_FREQUENCIES.length]);
            }
            if (terminal == null) {
                item.put("status", "FREE");
                item.put("account", null);
                item.put("online", false);
                item.put("activity", "IDLE");
                item.put("callId", null);
                item.put("callStatus", null);
                item.put("callPeer", null);
                item.put("dataSessionId", null);
                item.put("dataRateKbps", null);
                item.put("lastSeen", null);
            } else {
                CallSession call = callByAccount.get(terminal.getAccount());
                DataSession data = dataByAccount.get(terminal.getAccount());
                String activity = "IDLE";
                if (data != null) {
                    activity = "DATA";
                } else if (call != null) {
                    activity = "VOICE";
                }
                item.put("status", "OCCUPIED");
                item.put("account", terminal.getAccount());
                item.put("online", broadcaster.isOnline(terminal.getAccount()));
                item.put("activity", activity);
                item.put("callId", call == null ? null : call.getId());
                item.put("callStatus", call == null ? null : call.getStatus());
                item.put("callPeer", call == null ? null : call.getPeer());
                item.put("dataSessionId", data == null ? null : data.getId());
                item.put("dataRateKbps", data == null ? null : data.getRateKbps());
                item.put("lastSeen", terminal.getLastSeen());
            }
            list.add(item);
        }
        return list;
    }

    public CallSession activeCall(String account) {
        return callRepo.findFirstByAccountAndStatusInOrderByStartedAtDescIdDesc(
                account, Arrays.asList("RINGING", "ACTIVE")).orElse(null);
    }

    public DataSession activeData(String account) {
        return dataRepo.findFirstByAccountAndStatusOrderByStartedAtDescIdDesc(account, "ACTIVE").orElse(null);
    }

    public int countOccupiedChannels() {
        int count = 0;
        for (Map<String, Object> item : channels()) {
            if ("OCCUPIED".equals(item.get("status"))) {
                count++;
            }
        }
        return count;
    }

    private String pad2(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    /** 供时间线等场景复用的时间展示，保留原始 LocalDateTime 由 Jackson 序列化。 */
    public LocalDateTime now() {
        return LocalDateTime.now();
    }
}
