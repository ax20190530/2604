package com.jtrs.terminal.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.service.TerminalService;

@Tag(name = "通话管理", description = "卫星电话呼出、来电处理与通话生命周期控制")
@RestController
@RequestMapping("/api/calls")
public class CallsController {

    private final TerminalService terminalService;

    public CallsController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    public static class DialRequest {
        private String number;

        public String getNumber() {
            return number;
        }

        public void setNumber(String number) {
            this.number = number;
        }
    }

    @Operation(summary = "主动呼出", description = "按被叫号码发起卫星语音呼叫")
    @PostMapping("/dial")
    public AppState dial(@RequestBody(required = false) DialRequest request) {
        return terminalService.dial(request == null ? null : request.getNumber());
    }

    @Operation(summary = "模拟来电", description = "生成一通模拟来电，用于演示来电接听与拒接")
    @PostMapping("/incoming")
    public AppState incoming() {
        return terminalService.incomingCall();
    }

    @Operation(summary = "接听通话", description = "接听当前来电并进入通话中状态")
    @PostMapping("/answer")
    public AppState answer() {
        return terminalService.answerCall();
    }

    @Operation(summary = "拒接通话", description = "拒绝当前来电并记录为未接")
    @PostMapping("/reject")
    public AppState reject() {
        return terminalService.rejectCall();
    }

    @Operation(summary = "挂断通话", description = "结束当前通话并释放链路")
    @PostMapping("/hangup")
    public AppState hangup() {
        return terminalService.hangupCall();
    }
}
