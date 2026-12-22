package com.jtrs.basestation.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;

/** 业务审批模式配置：false=人工审批（默认），true=自动通过。 */
@Entity
@Table(name = "bs_approval_setting")
public class ApprovalSetting {

    @Id
    private String bizType;

    private boolean autoApprove;

    public ApprovalSetting() {
    }

    public ApprovalSetting(String bizType, boolean autoApprove) {
        this.bizType = bizType;
        this.autoApprove = autoApprove;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public boolean isAutoApprove() {
        return autoApprove;
    }

    public void setAutoApprove(boolean autoApprove) {
        this.autoApprove = autoApprove;
    }
}
