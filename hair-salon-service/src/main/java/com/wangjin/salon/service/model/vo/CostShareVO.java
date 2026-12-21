package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;

@Data
@Schema(description = "分店凭据预览")
public class CostShareVO {
    @Schema(description = "门店ID")
    private Long storeId;
    @Schema(description = "门店名称")
    private String storeName;
    @Schema(description = "门店分摊权重")
    private Integer weight;
    @Schema(description = "底薪或费用")
    private BigDecimal amount;
    @Schema(description = "分摊保底")
    private BigDecimal guarantee;
    @Schema(description = "分摊补贴")
    private BigDecimal bonus;
    @Schema(description = "分摊代扣")
    private BigDecimal deduction;
    @Schema(description = "分摊雇主额外成本")
    private BigDecimal employer;
}
