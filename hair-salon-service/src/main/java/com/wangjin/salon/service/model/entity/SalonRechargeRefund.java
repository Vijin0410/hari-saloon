package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 充值撤销/批次退卡单据；资金确认成功后才撤销原权益。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_recharge_refund")
public class SalonRechargeRefund extends BaseTenantEntity<Long> {
    /** 原充值单ID。 */
    private Long rechargeOrderId;
    /** 原充值批次ID。 */
    private Long batchId;
    /** 会员ID。 */
    private Long memberId;
    /** 充值门店ID。 */
    private Long storeId;
    /** 商户退款单号（渠道幂等键）。 */
    private String refundNo;
    /** 退款类型（REVERSAL未消费撤销/RETURN_CARD剩余批次退卡）。 */
    private String refundType;
    /** 应退顾客本金，禁止扣除平台手续费。 */
    private BigDecimal principalAmount;
    /** 随本金撤回的剩余赠送面额。 */
    private BigDecimal giftAmount;
    /** 撤回的冻结赠送面额。 */
    private BigDecimal frozenAmount;
    /** 撤回的待核销净值，费用未知时为空。 */
    private BigDecimal netValueAmount;
    /** 资金退回方式（原充值支付方式）。 */
    private Integer payMethod;
    /** 原渠道支付流水ID，线下充值为空。 */
    private Long payRecordId;
    /** 原路退款渠道，线下充值为空。 */
    private String channel;
    /** 状态（REQUESTED待执行/PROCESSING渠道处理中/SUCCESS成功/FAILED失败）。 */
    private String status;
    /** 渠道退款单号。 */
    private String channelRefundNo;
    /** 渠道原始结果。 */
    private String rawPayload;
    /** 原因及协议说明。 */
    private String reason;
    /** 线下退款或替代支付凭证。 */
    private String evidenceReference;
    /** 最后失败或待处理说明。 */
    private String lastError;
    /** 成功时间。 */
    private LocalDateTime successTime;
}
