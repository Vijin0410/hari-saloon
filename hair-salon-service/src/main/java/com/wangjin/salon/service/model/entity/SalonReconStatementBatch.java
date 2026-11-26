package com.wangjin.salon.service.model.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.wangjin.common.base.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 平台支付及结算账单批次。 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("salon_recon_statement_batch")
public class SalonReconStatementBatch extends BaseTenantEntity<Long> {
    /** 账单归属门店ID（跨门店原文件按门店分区导入）。 */
    private Long storeId;
    /** 平台账单批次号。 */
    private String statementNo;
    /** 规范化账单内容SHA256，用于重复导入校验。 */
    private String contentHash;
    /** 支付渠道。 */
    private String channel;
    /** 渠道商户号。 */
    private String merchantAccountId;
    /** 账单日期。 */
    private LocalDate statementDate;
    /** 批次状态。 */
    private String status;
    /** 原始账单引用。 */
    private String sourceFile;
    /** 账单总笔数。 */
    private Integer totalCount;
    /** 账单总金额。 */
    private BigDecimal totalAmount;
    /** 已匹配笔数。 */
    private Integer matchedCount;
    /** 差异笔数。 */
    private Integer exceptionCount;
    /** 平台结算到账金额。 */
    private BigDecimal platformSettleAmount;
    /** 银行到账金额。 */
    private BigDecimal bankSettleAmount;
    /** 错误说明。 */
    private String errorMessage;
}
