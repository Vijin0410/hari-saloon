package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Data
@Schema(description = "本人工作及提成变动明细")
public class MyWorkRecordVO {
    @Schema(description = "明细标识")
    private String rowKey;

    @Schema(description = "业务日期")
    private LocalDate businessDate;

    @Schema(description = "成交时间")
    private LocalTime paidTime;

    @Schema(description = "门店名称")
    private String storeName;

    @Schema(description = "业务来源")
    private String sourceType;

    @Schema(description = "单号")
    private String sourceNo;

    @Schema(description = "项目名称")
    private String itemName;

    @Schema(description = "服务角色")
    private String staffRole;

    @Schema(description = "成交数量")
    private Integer quantity;

    @Schema(description = "成交行小计或充值本金")
    private BigDecimal amount;

    @Schema(description = "本人提成变动")
    private BigDecimal commissionAmount;

    @Schema(description = "提成状态")
    private String status;

    @Schema(description = "记录类型")
    private String direction;
}
