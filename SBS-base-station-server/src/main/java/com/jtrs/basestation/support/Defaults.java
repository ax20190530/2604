package com.jtrs.basestation.support;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** 基站默认常量：虚拟对端、信道资源、额度计费与短信自动回复文案。 */
public final class Defaults {

    /** 终端初始额度余额 */
    public static final BigDecimal INITIAL_BALANCE = new BigDecimal("100.00");

    /** 语音通话计费：0.50 额度/秒（终端呼出，接通起算） */
    public static final BigDecimal VOICE_RATE_PER_SECOND = new BigDecimal("0.50");

    /** 短信计费：1.00 额度/条（终端上行 MO） */
    public static final BigDecimal SMS_FEE = new BigDecimal("1.00");

    /** 数据连接计费：0.01 额度/(kbps·秒) */
    public static final BigDecimal DATA_RATE_PER_KBPS_SECOND = new BigDecimal("0.01");

    /** 振铃超时秒数：超过后基站自动结束振铃会话，避免长期占用通话链路 */
    public static final int RINGING_TIMEOUT_SECONDS = 60;

    /** 基站内置虚拟对端号码（沿用终端侧原有对端号码） */
    public static final List<String> VIRTUAL_PEERS =
            Collections.unmodifiableList(Arrays.asList("9002", "9003"));

    /** 信道资源池容量：接收通道 6 路 + 发射通道 6 路，共 12 路 */
    public static final int RECEIVE_CHANNEL_COUNT = 6;
    public static final int TRANSMIT_CHANNEL_COUNT = 6;
    public static final int CHANNEL_CAPACITY = RECEIVE_CHANNEL_COUNT + TRANSMIT_CHANNEL_COUNT;

    /** 计费功能开关：当前阶段暂时停用并隐藏计费/额度扣费与拦截，保留审批授权逻辑 */
    public static final boolean BILLING_ENABLED = false;

    /** 基站可分配卫星数量（轮流分配 SAT-01..SAT-04） */
    public static final int SATELLITE_COUNT = 4;

    /** 支持的数据速率档位（kbps） */
    public static final List<Integer> RATES =
            Collections.unmodifiableList(Arrays.asList(16, 32, 64, 128, 256));

    /** 虚拟对端自动回复短信文案 */
    public static final String[] AUTO_REPLY_BODIES = {
            "基站收到，链路正常，请继续保持值守。",
            "已收到你的短信，当前位置信号良好。",
            "指令已确认，按计划执行，如有变化及时回报。",
            "收到，请保持终端开机，等待后续通知。",
            "链路测试进行中，请留意状态变化。"
    };

    private Defaults() {
    }

    public static boolean isVirtualPeer(String peer) {
        return peer != null && VIRTUAL_PEERS.contains(peer);
    }

    public static boolean isSupportedRate(int rate) {
        return RATES.contains(rate);
    }
}
