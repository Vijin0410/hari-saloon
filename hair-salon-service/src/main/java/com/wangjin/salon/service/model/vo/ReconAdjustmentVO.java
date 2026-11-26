package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;
@Data
@Schema(description = "支付费用确认及差异审计")
public class ReconAdjustmentVO {
    @Schema(description = "审计ID") private Long id;
    @Schema(description = "支付流水ID") private Long payRecordId;
    @Schema(description = "账单批次ID") private Long batchId;
    @Schema(description = "账单明细ID") private Long statementLineId;
    @Schema(description = "调整类型") private String adjustmentType;
    @Schema(description = "原手续费") private BigDecimal beforeFeeAmount;
    @Schema(description = "新手续费") private BigDecimal afterFeeAmount;
    @Schema(description = "原交易净额") private BigDecimal beforeMerchantAmount;
    @Schema(description = "新交易净额") private BigDecimal afterMerchantAmount;
    @Schema(description = "原因") private String reason;
    @Schema(description = "来源") private String source;
    @Schema(description = "凭证引用") private String evidenceReference;
    @Schema(description = "操作人ID") private Long createBy;
    @Schema(description = "操作时间") private LocalDateTime createTime;
}
