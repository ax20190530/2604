package com.jtrs.basestation.api;

import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.BaseTerminal;
import com.jtrs.basestation.domain.CallSession;
import com.jtrs.basestation.domain.DataSession;
import com.jtrs.basestation.domain.RegistrationRecord;
import com.jtrs.basestation.domain.SmsRecord;
import com.jtrs.basestation.service.StationService;
import com.jtrs.basestation.support.ApiException;

/** 终端接入接口：由终端后端调用，请求头 X-Terminal-Account 标识终端账号。 */
@Tag(name = "终端接入接口", description = "供终端后端调用的注册、通话、短信、数据连接与测试事件接口，需携带 X-Terminal-Account")
@RestController
@RequestMapping("/api/station")
public class StationController {

    private final StationService stationService;

    public StationController(StationService stationService) {
        this.stationService = stationService;
    }

    @Operation(summary = "终端提交网络注册", description = "基站自动受理并分配卫星/波束/信道；请求体可传 failNext=true 模拟鉴权失败")
    @PostMapping("/registration")
    public RegistrationRecord registration(
            @Parameter(description = "终端账号（由终端登录账号透传）") @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        boolean failNext = payload != null && Boolean.TRUE.equals(payload.get("failNext"));
        return stationService.register(account, failNext);
    }

    @Operation(summary = "终端释放网络注册", description = "终端退出登录时释放已占用的波束与信道资源")
    @PostMapping("/registration/release")
    public com.jtrs.basestation.domain.BaseTerminal releaseRegistration(
            @RequestHeader("X-Terminal-Account") String account) {
        return stationService.releaseRegistration(account);
    }

    @Operation(summary = "终端上报地图位置", description = "终端后端上报当前经纬度与所在卫星 id，基站据此在操作台地图上标注终端位置")
    @PostMapping("/location")
    public BaseTerminal location(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        if (payload == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return stationService.updateLocation(account,
                asDouble(payload.get("longitude"), "longitude"),
                asDouble(payload.get("latitude"), "latitude"),
                asLong(payload.get("satelliteId")));
    }

    @Operation(summary = "终端发起呼叫", description = "终端拨号到虚拟对端（9002/9003），基站接续并自动应答")
    @PostMapping("/calls/dial")
    public CallSession dial(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        String number = payload == null ? null : asString(payload.get("number"));
        return stationService.terminalDial(account, number);
    }

    @Operation(summary = "终端接听来电", description = "终端接听基站呼入的来电；请求体可传 callId，不传则匹配当前振铃中的来电")
    @PostMapping("/calls/answer")
    public CallSession answer(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        return stationService.terminalAnswer(account, asLong(payload == null ? null : payload.get("callId")));
    }

    @Operation(summary = "终端拒接来电", description = "终端拒绝基站呼入的来电；请求体可传 callId")
    @PostMapping("/calls/reject")
    public CallSession reject(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        return stationService.terminalReject(account, asLong(payload == null ? null : payload.get("callId")));
    }

    @Operation(summary = "终端挂断通话", description = "终端结束当前通话会话；请求体可传 callId，不传则挂断当前活动通话")
    @PostMapping("/calls/hangup")
    public CallSession hangup(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        return stationService.terminalHangup(account, asLong(payload == null ? null : payload.get("callId")));
    }

    @Operation(summary = "终端发送短信", description = "基站接收终端上行短信（MO）；对端为虚拟号码时生成自动回复并推送终端")
    @PostMapping("/sms/send")
    public SmsRecord sendSms(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        if (payload == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return stationService.terminalSendSms(account,
                asString(payload.get("peer")), asString(payload.get("body")));
    }

    @Operation(summary = "终端申请建立数据连接", description = "按速率档位（16/32/64/128/256 kbps）建立数据会话")
    @PostMapping("/data/{rate}/connect")
    public DataSession connectData(
            @RequestHeader("X-Terminal-Account") String account,
            @Parameter(description = "数据速率（kbps）") @PathVariable int rate) {
        return stationService.terminalConnectData(account, rate);
    }

    @Operation(summary = "终端申请断开数据连接", description = "关闭指定速率的数据会话，结算时长与估算流量")
    @PostMapping("/data/{rate}/disconnect")
    public DataSession disconnectData(
            @RequestHeader("X-Terminal-Account") String account,
            @Parameter(description = "数据速率（kbps）") @PathVariable int rate) {
        return stationService.terminalDisconnectData(account, rate);
    }

    @Operation(summary = "触发一次测试事件", description = "type=call 由虚拟对端呼入终端；type=sms 由虚拟对端下发一条短信")
    @PostMapping("/simulation/trigger")
    public Map<String, Object> simulationTrigger(
            @RequestHeader("X-Terminal-Account") String account,
            @RequestBody(required = false) Map<String, Object> payload) {
        String type = payload == null ? null : asString(payload.get("type"));
        return stationService.simulationTrigger(account, type);
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Double asDouble(Object value, String field) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Double.valueOf(text);
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 格式不正确：" + text);
        }
    }

    private Long asLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(text);
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("callId 格式不正确：" + text);
        }
    }
}
