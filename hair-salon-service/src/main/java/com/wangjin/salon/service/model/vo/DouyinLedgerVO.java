package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "账单比对结果")
public class DouyinLedgerVO {
    @Schema(description = "平台明细ID")
    private String ledgerId;
    @Schema(description = "抖音订单号")
    private String platformOrder;
    @Schema(description = "本地单号")
    private String orderNo;
    @Schema(description = "账单支付金额")
    private BigDecimal paid;
    @Schema(description = "核销时用户实付")
    private BigDecimal buyerPaid;
    @Schema(description = "核对结果")
    private String comparison;
}
