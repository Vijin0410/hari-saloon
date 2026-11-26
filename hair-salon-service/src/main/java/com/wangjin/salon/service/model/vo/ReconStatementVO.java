package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
@Data
@Schema(description = "平台账单批次及差异详情")
public class ReconStatementVO {
    @Schema(description = "批次ID") private Long id;
    @Schema(description = "归属门店ID") private Long storeId;
    @Schema(description = "支付渠道") private String channel;
    @Schema(description = "渠道商户号") private String merchantAccountId;
    @Schema(description = "账单日期") private LocalDate statementDate;
    @Schema(description = "平台账单批次号") private String statementNo;
    @Schema(description = "处理状态") private String status;
    @Schema(description = "账单笔数") private Integer totalCount;
    @Schema(description = "账单原支付金额") private BigDecimal totalAmount;
    @Schema(description = "已匹配笔数") private Integer matchedCount;
    @Schema(description = "差异笔数") private Integer exceptionCount;
    @Schema(description = "平台结算到账（未知为空）") private BigDecimal platformSettleAmount;
    @Schema(description = "银行到账（未知为空）") private BigDecimal bankSettleAmount;
    @Schema(description = "账单明细") private List<Line> lines;
    @Data
    @Schema(description = "平台账单匹配明细")
    public static class Line {
        @Schema(description = "明细ID") private Long id;
        @Schema(description = "渠道交易号") private String transactionId;
        @Schema(description = "商户订单号") private String outTradeNo;
        @Schema(description = "本地支付流水ID") private Long payRecordId;
        @Schema(description = "原支付金额") private BigDecimal amount;
        @Schema(description = "商家费前交易所得") private BigDecimal merchantGrossAmount;
        @Schema(description = "手续费") private BigDecimal feeAmount;
        @Schema(description = "商家交易净额") private BigDecimal merchantAmount;
        @Schema(description = "匹配状态") private String matchStatus;
        @Schema(description = "差异说明") private String differenceReason;
    }
}
