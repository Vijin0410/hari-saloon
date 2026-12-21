package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;
@Data
@Schema(description = "提成规则")
public class CommissionRuleVO {
    @Schema(description = "规则ID") private Long id;
    @Schema(description = "规则名称") private String name;
    @Schema(description = "门店ID") private Long storeId;
    @Schema(description = "来源类型") private String sourceType;
    @Schema(description = "员工ID") private Long staffId;
    @Schema(description = "项目ID") private Long itemId;
    @Schema(description = "计算模式") private String mode;
    @Schema(description = "基数类型") private String basis;
    @Schema(description = "比例") private BigDecimal rate;
    @Schema(description = "固定金额") private BigDecimal fixedAmount;
    @Schema(description = "助理份额") private BigDecimal assistantShare;
    @Schema(description = "退款回冲") private Integer refundClawback;
    @Schema(description = "生效日期") private LocalDate startDate;
    @Schema(description = "失效日期") private LocalDate endDate;
    @Schema(description = "发布状态") private String status;
    @Schema(description = "版本号") private Integer versionNo;
    @Schema(description = "单行或单笔提成分档门槛")
    private BigDecimal tierThreshold;
    @Schema(description = "超过门槛部分的提成比例")
    private BigDecimal tierRate;
}
