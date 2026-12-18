package com.jtrs.terminal.api;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.terminal.dto.AppState;
import com.jtrs.terminal.dto.SmsView;
import com.jtrs.terminal.service.TerminalService;
import com.jtrs.terminal.support.ApiException;

@Tag(name = "短信管理", description = "短消息收发、阅读状态与收藏管理")
@RestController
@RequestMapping("/api/sms")
public class SmsController {

    private final TerminalService terminalService;

    public SmsController(TerminalService terminalService) {
        this.terminalService = terminalService;
    }

    public static class SendRequest {
        private String peer;
        private String body;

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

    @Operation(summary = "查询短信列表", description = "按信箱类型筛选短消息列表，不传则返回全部")
    @GetMapping
    public List<SmsView> list(
            @Parameter(description = "信箱类型：inbox 收件箱、outbox 发件箱") @RequestParam(required = false) String box) {
        return terminalService.listSms(box);
    }

    @Operation(summary = "发送短信", description = "向指定对端号码发送短消息")
    @PostMapping("/send")
    public AppState send(@RequestBody(required = false) SendRequest request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return terminalService.sendSms(request.getPeer(), request.getBody());
    }

    @Operation(summary = "模拟接收短信", description = "生成一条模拟上行短消息，用于演示收件箱")
    @PostMapping("/receive")
    public AppState receive() {
        return terminalService.receiveSms();
    }

    @Operation(summary = "收件箱全部标记已读", description = "将收件箱内所有短消息批量置为已读")
    @PostMapping("/read-all")
    public AppState readAll() {
        return terminalService.readAllSms();
    }

    @Operation(summary = "标记短信已读", description = "将指定短消息置为已读状态")
    @PostMapping("/{id}/read")
    public AppState read(@Parameter(description = "短消息 ID") @PathVariable long id) {
        return terminalService.markSmsRead(id);
    }

    @Operation(summary = "标记短信未读", description = "将指定短消息置为未读状态")
    @PostMapping("/{id}/unread")
    public AppState unread(@Parameter(description = "短消息 ID") @PathVariable long id) {
        return terminalService.markSmsUnread(id);
    }

    @Operation(summary = "收藏或取消收藏短信", description = "切换指定短消息的收藏状态")
    @PostMapping("/{id}/star")
    public AppState star(@Parameter(description = "短消息 ID") @PathVariable long id) {
        return terminalService.toggleSmsStar(id);
    }

    @Operation(summary = "删除短信", description = "按 ID 删除指定短消息")
    @DeleteMapping("/{id}")
    public AppState delete(@Parameter(description = "短消息 ID") @PathVariable long id) {
        return terminalService.deleteSms(id);
    }
}
