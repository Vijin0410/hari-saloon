package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/** 充值活动发布版本，仅插入，不修改历史发布规则。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_recharge_activity_version")
public class SalonRechargeActivityVersion extends BaseTenantEntity<Long> {
    /** 活动模板ID。 */
    private Long activityId;
    /** 活动发布版本号。 */
    private Integer versionNo;
    /** 完整活动规则快照JSON。 */
    private String ruleSnapshot;
}
