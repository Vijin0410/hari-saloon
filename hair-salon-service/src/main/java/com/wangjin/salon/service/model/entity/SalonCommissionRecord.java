package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 员工提成台账；退款、更正以反向记录处理，原记录保持不变。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_commission_record")
public class SalonCommissionRecord extends BaseTenantEntity<Long> {
    /** 门店ID。 */
    private Long storeId;
    /** 员工ID，缺归属时为空。 */
    private Long staffId;
    /** 员工名称快照。 */
    private String staffName;
    /** 来源类型（SERVICE/GOODS/RECHARGE）。 */
    private String sourceType;
    /** 来源订单或充值单ID。 */
    private Long sourceId;
    /** 原单号快照。 */
    private String sourceNo;
    /** 来源订单行ID，充值为0。 */
    private Long sourceItemId;
    /** 项目名称快照。 */
    private String itemName;
    /** 归属角色（MAIN/ASSISTANT/SALES）。 */
    private String staffRole;
    /** 业绩面额（分摊后）。 */
    private BigDecimal faceAmount;
    /** 独立劳动计提基数（分摊前）。 */
    private BigDecimal laborBasis;
    /** 经营净值（未确认时为空）。 */
    private BigDecimal netBasis;
    /** 命中规则ID，未命中时为空。 */
    private Long ruleId;
    /** 规则版本号。 */
    private Integer ruleVersion;
    /** 成交时完整规则快照。 */
    private String ruleSnapshot;
    /** 人员分配份额。 */
    private BigDecimal share;
    /** 应计金额，待资金/规则确认时为空。 */
    private BigDecimal commissionAmount;
    /** 业务发生日期。 */
    private LocalDate businessDate;
    /** 计入结算月份（yyyy-MM）。 */
    private String period;
    /** 状态（NEEDS_RULE/NEEDS_STAFF/PENDING_FUNDS/PENDING/CONFIRMED/SETTLED）。 */
    private String status;
    /** 方向（ACCRUAL/REFUND/CORRECTION）。 */
    private String direction;
    /** 反向调整关联原台账ID。 */
    private Long originalRecordId;
    /** 退款ID，正常计提为0。 */
    private Long refundId;
    /** 所属结算单ID。 */
    private Long settlementId;
    /** 操作/调整原因。 */
    private String reason;
}
