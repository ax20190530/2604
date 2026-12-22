package com.jtrs.basestation.repo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.ApprovalRequest;

public interface ApprovalRequestRepository extends JpaRepository<ApprovalRequest, Long> {

    List<ApprovalRequest> findAllByOrderByCreatedAtDescIdDesc();

    List<ApprovalRequest> findByStatusOrderByCreatedAtDescIdDesc(String status);

    List<ApprovalRequest> findByStatusAndAccountOrderByCreatedAtDescIdDesc(String status, String account);

    Optional<ApprovalRequest> findFirstByBizTypeAndAccountAndStatusOrderByCreatedAtDescIdDesc(
            String bizType, String account, String status);

    List<ApprovalRequest> findByStatusAndAccount(String status, String account);

    List<ApprovalRequest> findByStatusAndBizTypeOrderByCreatedAtDescIdDesc(String status, String bizType);

    long countByStatus(String status);
}
