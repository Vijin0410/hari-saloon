package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 会员储值权益批次。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_member_balance_batch")
public class SalonMemberBalanceBatch extends BaseTenantEntity<Long> {
    /** 来源类型：充值。 */
    public static final String SOURCE_RECHARGE = "RECHARGE";
    /** 批次状态：可用。 */
    public static final String STATUS_ACTIVE = "ACTIVE";
    /** 充值门店ID。 */
    private Long storeId;
    /** 会员ID。 */
    private Long memberId;
    /** 来源充值单ID。 */
    private Long rechargeOrderId;
    /** 来源类型（RECHARGE/MANUAL/TRANSFER）。 */
    private String sourceType;
    /** 原始本金面额。 */
    private BigDecimal principalOriginal;
    /** 原始赠送面额。 */
    private BigDecimal giftOriginal;
    /** 剩余本金面额。 */
    private BigDecimal principalRemaining;
    /** 剩余赠送面额。 */
    private BigDecimal giftRemaining;
    /** 剩余冻结赠送面额。 */
    private BigDecimal frozenGiftRemaining;
    /** 赠送权益解冻时间。 */
    private LocalDateTime unfrozenTime;
    /** 约定赠送解冻截止时间。 */
    private LocalDateTime unlockAt;
    /** 赠送权益失效时间。 */
    private LocalDateTime expireTime;
    /** 活动限制快照。 */
    private String restrictionJson;
    /** 商家净入账总价值，费用确认前为空。 */
    private BigDecimal netValueTotal;
    /** 剩余商家净入账价值。 */
    private BigDecimal netValueRemaining;
    /** 费用状态（PENDING/CONFIRMED）。 */
    private String feeStatus;
    /** 批次状态（ACTIVE/EXPIRED/REVERSED）。 */
    private String status;
}
