package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/** 支付费用和净值回填调整审计。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_recon_adjustment")
public class SalonReconAdjustment extends BaseTenantEntity<Long> {
    /** 归属门店ID。 */
    private Long storeId;
    /** 支付流水ID。 */
    private Long payRecordId;
    /** 退款分摊明细ID。 */
    private Long refundPaymentId;
    /** 对账批次ID。 */
    private Long batchId;
    /** 调整类型。 */
    private String adjustmentType;
    /** 调整前手续费。 */
    private BigDecimal beforeFeeAmount;
    /** 调整后手续费。 */
    private BigDecimal afterFeeAmount;
    /** 调整前商家实收。 */
    private BigDecimal beforeMerchantAmount;
    /** 调整后商家实收。 */
    private BigDecimal afterMerchantAmount;
    /** 调整前退款手续费返还金额。 */
    private BigDecimal beforeReturnedFeeAmount;
    /** 调整后退款手续费返还金额。 */
    private BigDecimal afterReturnedFeeAmount;
    /** 调整原因。 */
    private String reason;
    /** 账单明细ID。 */
    private Long statementLineId;
    /** 确认来源（bill/manual）。 */
    private String source;
    /** 原始凭证或私有对象存储引用。 */
    private String evidenceReference;
}
