package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** 已校验规范化账单导入；原渠道格式由独立适配器处理。 */
@Data
@Schema(description = "规范化平台账单导入表单")
public class ReconStatementImportForm {
    @Schema(description = "归属门店ID（跨店账单按门店分区导入）")
    @NotNull(message = "门店不能为空") @Positive(message = "门店ID必须为正数")
    private Long storeId;
    @Schema(description = "支付渠道")
    @NotBlank(message = "支付渠道不能为空") @Pattern(regexp = "wxpay|alipay|shouqianba|saibe|fuzhanggui|manual", message = "支付渠道不正确")
    private String channel;
    @Schema(description = "渠道商户号")
    @NotBlank(message = "渠道商户号不能为空") @Size(max = 128, message = "渠道商户号长度不能超过128")
    private String merchantAccountId;
    @Schema(description = "账单日期")
    @NotNull(message = "账单日期不能为空") @PastOrPresent(message = "账单日期不能晚于今天")
    private LocalDate statementDate;
    @Schema(description = "平台账单批次号")
    @NotBlank(message = "平台账单批次号不能为空") @Size(max = 128, message = "平台账单批次号长度不能超过128")
    private String statementNo;
    @Schema(description = "原始账单私有对象存储引用")
    @NotBlank(message = "原始账单引用不能为空") @Size(max = 500, message = "原始账单引用长度不能超过500")
    private String sourceFile;
    @Schema(description = "已确认平台结算到账金额（未知不传）")
    @DecimalMin(value = "0", message = "平台结算到账不能为负数") @Digits(integer = 10, fraction = 2, message = "平台结算到账最多保留2位小数")
    private BigDecimal platformSettleAmount;
    @Schema(description = "已确认银行到账金额（未知不传）")
    @DecimalMin(value = "0", message = "银行到账不能为负数") @Digits(integer = 10, fraction = 2, message = "银行到账最多保留2位小数")
    private BigDecimal bankSettleAmount;
    @Schema(description = "支付交易明细（本入口暂不接退款/调账行）")
    @NotEmpty(message = "账单明细不能为空") @Size(max = 1000, message = "单批最多导入1000条") @Valid
    private List<Line> lines;

    @Data
    @Schema(description = "规范化平台支付账单明细")
    public static class Line {
        @Schema(description = "渠道交易号")
        @NotBlank(message = "渠道交易号不能为空") @Size(max = 128, message = "渠道交易号长度不能超过128")
        private String transactionId;
        @Schema(description = "商户订单号")
        @NotBlank(message = "商户订单号不能为空") @Size(max = 64, message = "商户订单号长度不能超过64")
        private String outTradeNo;
        @Schema(description = "原支付订单金额")
        @NotNull(message = "账单订单金额不能为空") @DecimalMin(value = "0", message = "账单订单金额不能为负数") @Digits(integer = 10, fraction = 2, message = "账单订单金额最多保留2位小数")
        private BigDecimal amount;
        @Schema(description = "顾客实付金额（未知不传）")
        @DecimalMin(value = "0", message = "顾客实付不能为负数") @Digits(integer = 10, fraction = 2, message = "顾客实付最多保留2位小数")
        private BigDecimal payerAmount;
        @Schema(description = "商家费前交易所得")
        @NotNull(message = "商家费前所得不能为空") @DecimalMin(value = "0", message = "商家费前所得不能为负数") @Digits(integer = 10, fraction = 2, message = "商家费前所得最多保留2位小数")
        private BigDecimal merchantGrossAmount;
        @Schema(description = "渠道手续费")
        @NotNull(message = "渠道手续费不能为空") @DecimalMin(value = "0", message = "渠道手续费不能为负数") @Digits(integer = 10, fraction = 2, message = "渠道手续费最多保留2位小数")
        private BigDecimal feeAmount;
        @Schema(description = "商家交易净额")
        @NotNull(message = "商家实收不能为空") @DecimalMin(value = "0", message = "商家实收不能为负数") @Digits(integer = 10, fraction = 2, message = "商家实收最多保留2位小数")
        private BigDecimal merchantAmount;
        @Schema(description = "结算到账日期（未知不传）")
        @PastOrPresent(message = "结算日期不能晚于今天")
        private LocalDate settleDate;
        @Schema(description = "原始账单行（不含密钥或凭证）")
        @NotBlank(message = "原始账单行不能为空") @Size(max = 10000, message = "原始账单行长度不能超过10000")
        private String rawLine;
    }
}
