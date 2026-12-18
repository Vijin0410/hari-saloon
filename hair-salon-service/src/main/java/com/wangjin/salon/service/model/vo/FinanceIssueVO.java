package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "本期资金及计提核对项")
public class FinanceIssueVO {
    @Schema(description = "核对项标识")
    private String issueKey;

    @Schema(description = "类别")
    private String category;

    @Schema(description = "业务单号")
    private String bizNo;

    @Schema(description = "门店")
    private String storeName;

    @Schema(description = "业务日期")
    private LocalDate businessDate;

    @Schema(description = "涉及金额（不代表损失）")
    private BigDecimal amount;

    @Schema(description = "待核对项目")
    private String itemName;
}
