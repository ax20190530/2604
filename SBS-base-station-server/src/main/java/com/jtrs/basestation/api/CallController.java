package com.jtrs.basestation.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.CallSession;
import com.jtrs.basestation.service.StationService;
import com.jtrs.basestation.support.ApiException;

@Tag(name = "通话监控", description = "基站侧通话会话查询、主动呼叫终端与挂断")
@RestController
@RequestMapping("/api/calls")
public class CallController {

    private final StationService stationService;

    public CallController(StationService stationService) {
        this.stationService = stationService;
    }

    /** 操作台主动呼叫请求体。 */
    public static class DialRequest {
        private String account;
        private String number;

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public String getNumber() {
            return number;
        }

        public void setNumber(String number) {
            this.number = number;
        }
    }

    @Operation(summary = "查询通话会话", description = "按时间倒序返回全部通话会话（含呼入、呼出、时长与结束原因）")
    @GetMapping
    public List<CallSession> list() {
        return stationService.listCalls();
    }

    @Operation(summary = "主动呼叫终端", description = "操作台以虚拟对端（9002/9003）身份呼叫指定终端，终端将通过实时通道收到振铃")
    @PostMapping("/dial")
    public CallSession dial(@RequestBody(required = false) DialRequest request,
            @RequestAttribute("consoleAccount") String operator) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return stationService.consoleDial(request.getAccount(), request.getNumber(), operator);
    }

    @Operation(summary = "挂断通话", description = "基站侧结束指定通话会话，并通知终端对端已挂断")
    @PostMapping("/{id}/hangup")
    public CallSession hangup(@Parameter(description = "通话会话 ID") @PathVariable long id,
            @RequestAttribute("consoleAccount") String operator) {
        return stationService.consoleHangup(id, operator);
    }
}
