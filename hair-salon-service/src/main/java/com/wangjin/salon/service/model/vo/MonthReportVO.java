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
    @Schema(description = "财务明细指纹")
    private String fingerprint;
    @Schema(description = "调整记录")
    private List<MonthAdjustmentVO> adjustments;
    @Schema(description = "工资异议")
    private List<SalaryIssueVO> issues;
    @Schema(description = "关账前待处理事项")
    private List<String> blockers;
    @Schema(description = "关账送审历史")
    private List<MonthCloseVO> history;
    @Schema(description = "与最近通过的版本存在差异")
    private boolean changed;
}
