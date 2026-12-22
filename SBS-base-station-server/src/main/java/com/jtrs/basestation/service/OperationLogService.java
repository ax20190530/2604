package com.jtrs.basestation.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;

import com.jtrs.basestation.domain.OperationLog;
import com.jtrs.basestation.repo.OperationLogRepository;

/** 操作审计日志：记录操作台值班员的关键动作（呼叫、挂断、下发短信、强制释放、告警确认）。 */
@Service
public class OperationLogService {

    private final OperationLogRepository repo;

    public OperationLogService(OperationLogRepository repo) {
        this.repo = repo;
    }

    public OperationLog log(String operator, String action, String target, String detail) {
        OperationLog item = new OperationLog();
        item.setOperator(operator == null || operator.trim().isEmpty() ? "SYSTEM" : operator.trim());
        item.setAction(action);
        item.setTarget(target);
        item.setDetail(detail);
        item.setCreatedAt(LocalDateTime.now());
        return repo.save(item);
    }

    public List<OperationLog> list() {
        return repo.findAllByOrderByCreatedAtDescIdDesc();
    }
}
