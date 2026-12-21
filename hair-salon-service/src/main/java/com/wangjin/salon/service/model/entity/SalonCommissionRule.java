package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 员工提成规则，发布后规则只读。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_commission_rule")
public class SalonCommissionRule extends BaseTenantEntity<Long> {
    /** 规则名称。 */
    private String name;
    /** 门店ID，空表示租户默认规则。 */
    private Long storeId;
    /** 来源类型（SERVICE/GOODS/RECHARGE）。 */
    private String sourceType;
    /** 指定员工ID，空表示所有员工。 */
    private Long staffId;
    /** 指定项目ID，空表示业务默认。 */
    private Long itemId;
    /** 计算模式（PERCENT/FIXED/TIERED）。 */
    private String mode;
    /** 基数类型（LABOR/NET）。 */
    private String basis;
    /** 提成比例，0.2表示20%。 */
    private BigDecimal rate;
    /** 单行或单笔提成分档门槛。 */
    private BigDecimal tierThreshold;
    /** 超过门槛部分的提成比例。 */
    private BigDecimal tierRate;
    /** 固定提成金额（每个单位）。 */
    private BigDecimal fixedAmount;
    /** 助理分配比例，主员工份额为1减此值。 */
    private BigDecimal assistantShare;
    /** 退款是否冲回（1是0否）。 */
    private Integer refundClawback;
    /** 生效日期。 */
    private LocalDate startDate;
    /** 失效日期，空表示长期。 */
    private LocalDate endDate;
    /** 状态（DRAFT/PUBLISHED/DISABLED）。 */
    private String status;
    /** 发布版本号。 */
    private Integer versionNo;
    /** 不可变发布快照。 */
    private String ruleSnapshot;
}
