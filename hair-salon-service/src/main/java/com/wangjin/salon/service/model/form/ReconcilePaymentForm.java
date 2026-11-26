package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/** 支付流水费用确认表单；账单导入器也复用同一字段契约。 */
@Data
@Schema(description = "支付流水对账确认表单")
public class ReconcilePaymentForm {
    /** 渠道商户号。 */
    @Schema(description = "渠道商户号")
    @NotBlank(message = "渠道商户号不能为空")
    @Size(max = 128, message = "渠道商户号长度不能超过128")
    private String merchantAccountId;
    /** 渠道手续费，已确认时允许为0。 */
    @Schema(description = "渠道手续费（元，已确认时允许为0）")
    @NotNull(message = "渠道手续费不能为空")
    @DecimalMin(value = "0", message = "渠道手续费不能为负数")
    @Digits(integer = 10, fraction = 2, message = "渠道手续费最多保留2位小数")
    private BigDecimal feeAmount;
    @Schema(description = "商家费前交易所得（元）")
    @NotNull(message = "商家费前所得不能为空")
    @DecimalMin(value = "0", message = "商家费前所得不能为负数")
    @Digits(integer = 10, fraction = 2, message = "商家费前所得最多保留2位小数")
    private BigDecimal merchantGrossAmount;
    /** 商家实收净额。 */
    @Schema(description = "商家实收净额（元）")
    @NotNull(message = "商家实收不能为空")
    @DecimalMin(value = "0", message = "商家实收不能为负数")
    @Digits(integer = 10, fraction = 2, message = "商家实收最多保留2位小数")
    private BigDecimal merchantAmount;
    /** 平台结算到账日期。 */
    @Schema(description = "平台结算到账日期")
    private LocalDate settleDate;
    /** 对账批次ID。 */
    @Schema(description = "对账批次ID")
    @Positive(message = "对账批次ID必须为正数")
    private Long statementBatchId;
    /** 原始账单交易号，用于核对本地支付流水。 */
    @Schema(description = "渠道交易号")
    @NotBlank(message = "渠道交易号不能为空")
    @Size(max = 128, message = "渠道交易号长度不能超过128")
    private String transactionId;
    /** 对账说明。 */
    @Schema(description = "对账说明")
    @NotBlank(message = "对账说明不能为空")
    @Size(max = 500, message = "对账说明长度不能超过500")
    private String reason;
    @Schema(description = "平台凭证或私有对象存储引用")
    @NotBlank(message = "对账凭证不能为空")
    @Size(max = 500, message = "对账凭证长度不能超过500")
    private String evidenceReference;
}
