package com.jtrs.basestation.api;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.jtrs.basestation.domain.ApprovalRequest;
import com.jtrs.basestation.domain.ApprovalSetting;
import com.jtrs.basestation.service.ApprovalService;

@Tag(name = "审批中心", description = "注册/通话/短信/数据连接统一审批：待审批列表、通过/拒绝、按业务类型配置自动通过")
@RestController
@RequestMapping("/api")
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @Operation(summary = "查询审批申请列表", description = "可按状态过滤：PENDING（待审批）/ APPROVED / REJECTED / CANCELLED；不传返回全部")
    @GetMapping("/approvals")
    public List<ApprovalRequest> list(
            @Parameter(description = "审批状态过滤") @RequestParam(required = false) String status) {
        return approvalService.list(status);
    }

    @Operation(summary = "审批通过", description = "操作台通过指定待审批申请：基站执行对应授权（分配信道/接续通话/发送短信/建立数据连接）并通知终端")
    @PostMapping("/approvals/{id}/approve")
    public ApprovalRequest approve(@Parameter(description = "审批申请 ID") @PathVariable long id,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestAttribute("consoleAccount") String operator) {
        String remark = body == null || body.get("remark") == null ? null : String.valueOf(body.get("remark"));
        return approvalService.approve(id, operator, remark);
    }

    @Operation(summary = "审批拒绝", description = "操作台拒绝指定待审批申请，并向终端推送拒绝结果与原因")
    @PostMapping("/approvals/{id}/reject")
    public ApprovalRequest reject(@Parameter(description = "审批申请 ID") @PathVariable long id,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestAttribute("consoleAccount") String operator) {
        String reason = body == null || body.get("reason") == null ? null : String.valueOf(body.get("reason"));
        return approvalService.reject(id, operator, reason);
    }

    @Operation(summary = "查询审批模式配置", description = "返回 4 类业务（REGISTRATION/CALL/SMS/DATA）当前为人工审批还是自动通过")
    @GetMapping("/approval-settings")
    public List<ApprovalSetting> settings() {
        return approvalService.listSettings();
    }

    @Operation(summary = "设置业务审批模式", description = "按业务类型开启/关闭自动通过：autoApprove=true 自动通过，false 人工审批（默认）")
    @PutMapping("/approval-settings/{bizType}")
    public List<ApprovalSetting> updateSetting(
            @Parameter(description = "业务类型：REGISTRATION / CALL / SMS / DATA") @PathVariable String bizType,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestAttribute("consoleAccount") String operator) {
        boolean autoApprove = body != null && Boolean.TRUE.equals(body.get("autoApprove"));
        return approvalService.updateSetting(bizType, autoApprove, operator);
    }
}
