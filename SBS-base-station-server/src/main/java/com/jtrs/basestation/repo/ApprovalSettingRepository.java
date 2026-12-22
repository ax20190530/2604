package com.jtrs.basestation.repo;

import org.springframework.data.jpa.repository.JpaRepository;

import com.jtrs.basestation.domain.ApprovalSetting;

public interface ApprovalSettingRepository extends JpaRepository<ApprovalSetting, String> {
}
