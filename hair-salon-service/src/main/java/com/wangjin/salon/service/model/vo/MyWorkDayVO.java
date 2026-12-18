package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Schema(description = "每日工作及提成")
public class MyWorkDayVO {
    @Schema(description = "业务日期")
    private LocalDate businessDate;

    @Schema(description = "参与服务次数")
    private long serviceCount;

    @Schema(description = "售出商品件数")
    private long goodsCount;

    @Schema(description = "充值本金")
    private BigDecimal rechargeAmount;

    @Schema(description = "当日已定价净提成")
    private BigDecimal commissionAmount;

    @Schema(description = "待定价或未匹配台账数")
    private long unpricedCount;
}
