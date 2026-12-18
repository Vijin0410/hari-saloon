package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "门店月度核算")
public class MonthReportVO {
    @Schema(description = "工资与费用")
    private List<MonthCostVO> rows;
    @Schema(description = "已确认净收入")
    private BigDecimal revenue;
    @Schema(description = "待确认净值对应金额")
    private BigDecimal pending;
    @Schema(description = "雇主工资成本")
    private BigDecimal salaries;
    @Schema(description = "其他成本")
    private BigDecimal expenses;
    @Schema(description = "管理利润暂估")
    private BigDecimal estimatedProfit;
    @Schema(description = "未登记工资的员工数")
    private Long missing;
}
