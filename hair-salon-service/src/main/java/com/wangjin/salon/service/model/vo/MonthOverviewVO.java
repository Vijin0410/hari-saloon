package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "授权门店月报汇总")
public class MonthOverviewVO {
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
    @Schema(description = "各门店月报摘要")
    private List<MonthStoreVO> stores;
}
