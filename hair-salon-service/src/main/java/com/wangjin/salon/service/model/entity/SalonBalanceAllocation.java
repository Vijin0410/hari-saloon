package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/** 储值批次消费、退款和撤销分配明细。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_balance_allocation")
public class SalonBalanceAllocation extends BaseTenantEntity<Long> {
    /** 分配方向：消费。 */
    public static final String DIRECTION_CONSUME = "CONSUME";
    /** 分配方向：退款。 */
    public static final String DIRECTION_REFUND = "REFUND";
    /** 分配方向：撤销。 */
    public static final String DIRECTION_REVERSAL = "REVERSAL";
    /** 会员ID。 */
    private Long memberId;
    /** 储值批次ID。 */
    private Long batchId;
    /** 方向（CONSUME/REFUND/REVERSAL）。 */
    private String direction;
    /** 订单ID。 */
    private Long orderId;
    /** 订单行ID。 */
    private Long orderItemId;
    /** 退款单ID。 */
    private Long refundId;
    /** 原消费分配ID。 */
    private Long sourceAllocationId;
    /** 顾客权益面额。 */
    private BigDecimal faceAmount;
    /** 本金面额。 */
    private BigDecimal principalAmount;
    /** 赠送面额。 */
    private BigDecimal giftAmount;
    /** 商家净入账价值。 */
    private BigDecimal netValueAmount;
}
