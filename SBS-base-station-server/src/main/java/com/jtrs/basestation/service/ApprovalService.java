package com.jtrs.basestation.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jtrs.basestation.domain.ApprovalRequest;
import com.jtrs.basestation.domain.ApprovalSetting;
import com.jtrs.basestation.domain.CallSession;
import com.jtrs.basestation.domain.DataSession;
import com.jtrs.basestation.domain.RegistrationRecord;
import com.jtrs.basestation.domain.SmsRecord;
import com.jtrs.basestation.repo.ApprovalRequestRepository;
import com.jtrs.basestation.repo.ApprovalSettingRepository;
import com.jtrs.basestation.support.ApiException;

/** 基站业务审批中心：注册 / 通话 / 短信 / 数据连接统一进入待审批队列，操作台人工通过或拒绝，也支持按业务类型自动通过。 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);

    public static final List<String> BIZ_TYPES =
            Arrays.asList("REGISTRATION", "CALL", "SMS", "DATA");

    private final ApprovalRequestRepository approvalRepo;
    private final ApprovalSettingRepository settingRepo;
    private final StationService stationService;
    private final ConsoleEventService events;
    private final OperationLogService opLog;
    private final ObjectMapper objectMapper;

    public ApprovalService(ApprovalRequestRepository approvalRepo, ApprovalSettingRepository settingRepo,
            @Lazy StationService stationService, ConsoleEventService events, OperationLogService opLog,
            ObjectMapper objectMapper) {
        this.approvalRepo = approvalRepo;
        this.settingRepo = settingRepo;
        this.stationService = stationService;
        this.events = events;
        this.opLog = opLog;
        this.objectMapper = objectMapper;
    }

    /** 启动时补齐 4 类业务的审批模式配置，默认全部人工审批。 */
    @EventListener(ApplicationReadyEvent.class)
    public void initSettings() {
        for (String bizType : BIZ_TYPES) {
            if (!settingRepo.findById(bizType).isPresent()) {
                settingRepo.save(new ApprovalSetting(bizType, false));
            }
        }
        log.info("审批模式初始化完成：{}", listSettings());
    }

    public boolean isAutoApprove(String bizType) {
        Optional<ApprovalSetting> setting = settingRepo.findById(bizType);
        return setting.isPresent() && setting.get().isAutoApprove();
    }

    public List<ApprovalSetting> listSettings() {
        List<ApprovalSetting> result = new ArrayList<>();
        for (String bizType : BIZ_TYPES) {
            result.add(settingRepo.findById(bizType).orElse(new ApprovalSetting(bizType, false)));
        }
        return result;
    }

    public List<ApprovalSetting> updateSetting(String bizTypeRaw, boolean autoApprove, String operator) {
        String bizType = normalizeBizType(bizTypeRaw);
        ApprovalSetting setting = settingRepo.findById(bizType)
                .orElseGet(() -> new ApprovalSetting(bizType, false));
        setting.setAutoApprove(autoApprove);
        settingRepo.save(setting);
        if (operator != null) {
            opLog.log(operator, "APPROVAL_SETTING", bizType,
                    (autoApprove ? "开启" : "关闭") + bizType + " 自动通过");
        }
        events.publish("approval.setting", null, "审批模式变更",
                bizType + " 已切换为" + (autoApprove ? "自动通过" : "人工审批"), null);
        return listSettings();
    }

    public List<ApprovalRequest> list(String statusRaw) {
        String status = trim(statusRaw);
        if (status == null) {
            return approvalRepo.findAllByOrderByCreatedAtDescIdDesc();
        }
        return approvalRepo.findByStatusOrderByCreatedAtDescIdDesc(status.toUpperCase());
    }

    public long pendingCount() {
        return approvalRepo.countByStatus("PENDING");
    }

    public boolean hasPending(String bizType, String account) {
        return approvalRepo.findFirstByBizTypeAndAccountAndStatusOrderByCreatedAtDescIdDesc(
                bizType, account, "PENDING").isPresent();
    }

    public ApprovalRequest createPending(String bizType, String account, String target, String title,
            String detail, Map<String, Object> payload, Long resultId) {
        synchronized (StationService.LOCK) {
            ApprovalRequest request = new ApprovalRequest();
            request.setBizType(bizType);
            request.setAccount(account);
            request.setTarget(target);
            request.setTitle(title);
            request.setDetail(detail);
            request.setPayload(writePayload(payload));
            request.setStatus("PENDING");
            request.setResultId(resultId);
            request.setCreatedAt(LocalDateTime.now());
            ApprovalRequest saved = approvalRepo.save(request);
            publishCreated(saved);
            return saved;
        }
    }

    public ApprovalRequest approve(long id, String operator, String remark) {
        synchronized (StationService.LOCK) {
            ApprovalRequest approval = requirePending(id);
            Object result = stationService.executeApproval(approval, operator);
            approval.setStatus("APPROVED");
            approval.setDecidedBy(operator);
            approval.setDecidedAt(LocalDateTime.now());
            approval.setRemark(trim(remark) == null ? "操作员审批通过" : trim(remark));
            Long resultId = resultIdOf(result);
            if (resultId != null) {
                approval.setResultId(resultId);
            }
            ApprovalRequest saved = approvalRepo.save(approval);
            opLog.log(operator, "APPROVAL_APPROVE", saved.getAccount(),
                    "审批通过 #" + saved.getId() + " " + bizLabel(saved.getBizType())
                            + (saved.getTarget() == null ? "" : " -> " + saved.getTarget()));
            publishDecided(saved, true, saved.getRemark());
            return saved;
        }
    }

    public ApprovalRequest reject(long id, String operator, String reason) {
        synchronized (StationService.LOCK) {
            ApprovalRequest approval = requirePending(id);
            String remark = trim(reason) == null ? "操作员拒绝" : trim(reason);
            approval.setStatus("REJECTED");
            approval.setDecidedBy(operator);
            approval.setDecidedAt(LocalDateTime.now());
            approval.setRemark(remark);
            ApprovalRequest saved = approvalRepo.save(approval);
            stationService.handleApprovalRejected(saved, remark);
            opLog.log(operator, "APPROVAL_REJECT", saved.getAccount(),
                    "拒绝审批 #" + saved.getId() + " " + bizLabel(saved.getBizType())
                            + "，原因：" + remark);
            publishDecided(saved, false, remark);
            return saved;
        }
    }

    public void cancelPendingCall(Long callId, String reason) {
        if (callId == null) {
            return;
        }
        synchronized (StationService.LOCK) {
            for (ApprovalRequest approval : approvalRepo
                    .findByStatusAndBizTypeOrderByCreatedAtDescIdDesc("PENDING", "CALL")) {
                if (callId.equals(approval.getResultId())) {
                    approval.setStatus("CANCELLED");
                    approval.setDecidedBy("SYSTEM");
                    approval.setDecidedAt(LocalDateTime.now());
                    approval.setRemark(reason);
                    ApprovalRequest saved = approvalRepo.save(approval);
                    publishDecided(saved, false, reason);
                }
            }
        }
    }

    public void cancelPendingForAccount(String account, String reason) {
        synchronized (StationService.LOCK) {
            List<ApprovalRequest> pendings = approvalRepo.findByStatusAndAccount("PENDING", account);
            for (ApprovalRequest approval : pendings) {
                approval.setStatus("CANCELLED");
                approval.setDecidedBy("SYSTEM");
                approval.setDecidedAt(LocalDateTime.now());
                approval.setRemark(reason);
                ApprovalRequest saved = approvalRepo.save(approval);
                stationService.handleApprovalRejected(saved, reason);
                publishDecided(saved, false, reason);
            }
        }
    }

    public Map<String, Object> payloadOf(ApprovalRequest approval) {
        String payload = approval.getPayload();
        if (payload == null || payload.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(payload, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception ex) {
            return new LinkedHashMap<>();
        }
    }

    private ApprovalRequest requirePending(long id) {
        ApprovalRequest approval = approvalRepo.findById(id)
                .orElseThrow(() -> ApiException.notFound("审批申请不存在：" + id));
        if (!"PENDING".equals(approval.getStatus())) {
            throw ApiException.conflict("审批申请 #" + id + " 已处理（当前状态：" + approval.getStatus() + "）");
        }
        return approval;
    }

    private String normalizeBizType(String raw) {
        String bizType = trim(raw);
        if (bizType == null) {
            throw ApiException.badRequest("缺少业务类型");
        }
        bizType = bizType.toUpperCase();
        if (!BIZ_TYPES.contains(bizType)) {
            throw ApiException.badRequest("不支持的业务类型：" + raw + "（可用：REGISTRATION / CALL / SMS / DATA）");
        }
        return bizType;
    }

    private Long resultIdOf(Object result) {
        if (result instanceof RegistrationRecord) {
            return ((RegistrationRecord) result).getId();
        }
        if (result instanceof CallSession) {
            return ((CallSession) result).getId();
        }
        if (result instanceof SmsRecord) {
            return ((SmsRecord) result).getId();
        }
        if (result instanceof DataSession) {
            return ((DataSession) result).getId();
        }
        return null;
    }

    private String bizLabel(String bizType) {
        if ("REGISTRATION".equals(bizType)) {
            return "网络注册";
        }
        if ("CALL".equals(bizType)) {
            return "语音通话";
        }
        if ("SMS".equals(bizType)) {
            return "短信发送";
        }
        if ("DATA".equals(bizType)) {
            return "数据连接";
        }
        return bizType;
    }

    private void publishCreated(ApprovalRequest approval) {
        Map<String, Object> data = approvalData(approval);
        events.publish("approval.created", approval.getAccount(), "新的待审批业务",
                approval.getTitle() + " · 终端 " + approval.getAccount()
                        + (approval.getTarget() == null ? "" : " -> " + approval.getTarget()), data);
    }

    private void publishDecided(ApprovalRequest approval, boolean approved, String remark) {
        Map<String, Object> data = approvalData(approval);
        data.put("approved", approved);
        data.put("remark", remark);
        events.publish("approval.decided", approval.getAccount(),
                approved ? "审批已通过" : "审批已拒绝",
                "申请 #" + approval.getId() + " · " + approval.getTitle()
                        + (approved ? "" : "，原因：" + remark), data);
    }

    private Map<String, Object> approvalData(ApprovalRequest approval) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("approvalId", approval.getId());
        data.put("bizType", approval.getBizType());
        data.put("account", approval.getAccount());
        data.put("target", approval.getTarget());
        data.put("status", approval.getStatus());
        return data;
    }

    private String writePayload(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return null;
        }
        try {
            String text = objectMapper.writeValueAsString(payload);
            return text.length() > 1000 ? text.substring(0, 1000) : text;
        } catch (Exception ex) {
            return null;
        }
    }

    private String trim(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
