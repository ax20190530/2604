package com.jtrs.basestation.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.SmsRecord;
import com.jtrs.basestation.service.StationService;
import com.jtrs.basestation.support.ApiException;

@Tag(name = "短信中心", description = "基站短信收发记录查询与下行短信下发")
@RestController
@RequestMapping("/api/sms")
public class SmsController {

    private final StationService stationService;

    public SmsController(StationService stationService) {
        this.stationService = stationService;
    }

    /** 操作台下发短信请求体。 */
    public static class SendRequest {
        private String account;
        private String peer;
        private String body;

        public String getAccount() {
            return account;
        }

        public void setAccount(String account) {
            this.account = account;
        }

        public String getPeer() {
            return peer;
        }

        public void setPeer(String peer) {
            this.peer = peer;
        }

        public String getBody() {
            return body;
        }

        public void setBody(String body) {
            this.body = body;
        }
    }

    @Operation(summary = "查询短信记录", description = "按时间倒序返回基站短信中心全部收发记录（MO 上行 / MT 下行）")
    @GetMapping
    public List<SmsRecord> list() {
        return stationService.listSms();
    }

    @Operation(summary = "下发短信到终端", description = "操作台以虚拟对端（9002/9003）身份向指定终端发送短信，终端实时收到")
    @PostMapping("/send")
    public SmsRecord send(@RequestBody(required = false) SendRequest request,
            @RequestAttribute("consoleAccount") String operator) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return stationService.consoleSendSms(request.getAccount(), request.getPeer(), request.getBody(), operator);
    }
}
