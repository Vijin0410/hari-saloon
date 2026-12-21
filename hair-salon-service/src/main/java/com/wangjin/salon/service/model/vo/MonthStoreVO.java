package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;

@Data
@Schema(description = "门店月报摘要")
public class MonthStoreVO {
    @Schema(description = "门店ID")
    private Long storeId;
    @Schema(description = "门店名称")
    private String storeName;
    @Schema(description = "已确认净收入")
    private BigDecimal revenue;
    @Schema(description = "净收入待确认金额")
    private BigDecimal pending;
    @Schema(description = "员工成本")
    private BigDecimal salaries;
    @Schema(description = "经营费用")
    private BigDecimal expenses;
    @Schema(description = "管理利润暂估")
    private BigDecimal estimatedProfit;
    @Schema(description = "最近通过的关账利润")
    private BigDecimal closedProfit;
    @Schema(description = "工资应登记人数")
    private int staffCount;
    @Schema(description = "工资已发放人数")
    private int paidCount;
    @Schema(description = "经营费用原始凭据数量")
    private int expenseCount;
}
