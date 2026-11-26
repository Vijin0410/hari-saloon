package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 平台账单明细及本地支付流水匹配结果。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_recon_statement_line")
public class SalonReconStatementLine extends BaseTenantEntity<Long> {
    /** 对账批次ID。 */
    private Long batchId;
    /** 支付渠道。 */
    private String channel;
    /** 渠道商户号。 */
    private String merchantAccountId;
    /** 渠道交易号。 */
    private String transactionId;
    /** 商户订单号。 */
    private String outTradeNo;
    /** 交易类型。 */
    private String tradeType;
    /** 渠道交易状态。 */
    private String tradeStatus;
    /** 账单订单金额。 */
    private BigDecimal amount;
    /** 用户实付金额。 */
    private BigDecimal payerAmount;
    /** 渠道手续费。 */
    private BigDecimal feeAmount;
    /** 商家费前交易所得。 */
    private BigDecimal merchantGrossAmount;
    /** 商家实收金额。 */
    private BigDecimal merchantAmount;
    /** 结算日期。 */
    private LocalDate settleDate;
    /** 原始账单行。 */
    private String rawLine;
    /** 匹配状态。 */
    private String matchStatus;
    /** 本地支付流水ID。 */
    private Long payRecordId;
    /** 差异说明。 */
    private String differenceReason;
}
