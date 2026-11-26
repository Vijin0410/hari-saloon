package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "充值撤销或整批退卡预览及处理结果")
public class RechargeRefundVO {
    @Schema(description = "退款单ID，预览为空")
    private Long id;
    @Schema(description = "原充值单ID")
    private Long rechargeOrderId;
    @Schema(description = "原批次ID")
    private Long batchId;
    @Schema(description = "商户退款单号")
    private String refundNo;
    @Schema(description = "退款类型")
    private String refundType;
    @Schema(description = "应退顾客本金")
    private BigDecimal principalAmount;
    @Schema(description = "撤回赠送面额")
    private BigDecimal giftAmount;
    @Schema(description = "撤回冻结面额")
    private BigDecimal frozenAmount;
    @Schema(description = "撤回待核销净值；费用未知时为空")
    private BigDecimal netValueAmount;
    @Schema(description = "资金退回方式")
    private Integer payMethod;
    @Schema(description = "原路退款渠道；线下为空")
    private String channel;
    @Schema(description = "处理状态")
    private String status;
    @Schema(description = "渠道退款单号")
    private String channelRefundNo;
    @Schema(description = "退款原因及协议说明")
    private String reason;
    @Schema(description = "线下退款凭证")
    private String evidenceReference;
    @Schema(description = "待处理或失败说明")
    private String lastError;
    @Schema(description = "成功时间")
    private LocalDateTime successTime;
}
