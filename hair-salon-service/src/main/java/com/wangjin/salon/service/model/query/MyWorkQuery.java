package com.wangjin.salon.service.model.query;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.time.LocalDate;

@Data
@Schema(description = "本人工作记录查询")
public class MyWorkQuery {
    @Schema(description = "开始日期（含）")
    @NotNull(message = "请选择开始日期")
    private LocalDate startDate;

    @Schema(description = "结束日期（含）")
    @NotNull(message = "请选择结束日期")
    private LocalDate endDate;

    @Schema(description = "明细分类（服务、商品、充值）")
    @Pattern(regexp = "SERVICE|GOODS|RECHARGE", message = "业务来源不正确")
    private String sourceType;

    @Schema(description = "页码")
    @Min(1)
    private int pageNum = 1;

    @Schema(description = "每页数量")
    @Min(1) @Max(100)
    private int pageSize = 10;
}
