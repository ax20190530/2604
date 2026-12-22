package com.jtrs.terminal.support;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 演示用默认值。 */
public final class Defaults {

    /** 配置项默认值（顺序即前端展示顺序）。 */
    public static final Map<String, String> SETTINGS = new LinkedHashMap<>();

    static {
        SETTINGS.put("IMSI", "901000000000001");
        SETTINGS.put("APN 地址", "");
        SETTINGS.put("APN 名称", "");
        SETTINGS.put("APN 类型", "默认");
        SETTINGS.put("软路由 IP", "");
        SETTINGS.put("IMEI", "351000000000001");
        SETTINGS.put("版本", "出口版");
        SETTINGS.put("终端列表", "9001");
        SETTINGS.put("接收衰减（dB）", "");
        SETTINGS.put("发送功率（W）", "");
        SETTINGS.put("时间同步源", "GPS/北斗");
    }

    public static final List<Integer> RATES = Collections.unmodifiableList(Arrays.asList(16, 32, 64, 128, 256));

    public static final String DATA_APN = "BGAN.INMARSAT.COM";

    public static final String RECEIVE_SMS_BODY = "指挥中心：请确认当前链路状态。";

    /** 后台模拟上行短信时可选的正文，避免每次内容完全一样 */
    public static final String[] SIMULATED_INBOUND_BODIES = {
            "指挥中心：请确认当前链路状态。",
            "指挥中心：18:00 前回报本班值守情况。",
            "调度台：卫星链路已切换至备用信道，请复核。",
            "值守终端：收到请回复当前 GPS 定位。",
            "指挥中心：加密密钥 K-07 已下发，注意查收。",
            "调度台：今晚 22:00 进行链路测试，请保持开机。"
    };

    /** 后台自动模拟收信时，收件箱最多保留的非收藏短信条数 */
    public static final int INBOX_LIMIT = 24;

    /** 拨号等待超时时间（秒）：超过该时间基站仍未审批，则按无人接听自动取消呼叫 */
    public static final int DIAL_TIMEOUT_SECONDS = 30;

    private Defaults() {
    }
}
