package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
@Data
@Schema(description = "员工提成报表")
public class CommissionReportVO {
    @Schema(description = "明细") private List<CommissionRecordVO> records;
    @Schema(description = "业绩面额合计") private BigDecimal faceAmount;
    @Schema(description = "应计提成合计") private BigDecimal commissionAmount;
    @Schema(description = "待处理数量") private Long pendingCount;
    @Schema(description = "已结算金额") private BigDecimal settledAmount;
}
