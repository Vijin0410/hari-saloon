package com.wangjin.salon.service.model.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "成功业务明细")
public class FinanceLedgerVO {

    @Schema(description = "业务单据ID")
    private Long id;

    @Schema(description = "租户ID")
    private Long tenantId;

    @Schema(description = "发生门店ID")
    private Long storeId;

    @Schema(description = "门店名称")
    private String storeName;

    @Schema(description = "业务类型（ORDER/RECHARGE/REFUND/RECHARGE_REFUND/CHANNEL_REFUND）")
    private String kind;

    @Schema(description = "业务单号")
    private String bizNo;

    @Schema(description = "关联原订单号")
    private String relatedNo;

    @Schema(description = "会员ID")
    private Long memberId;

    @Schema(description = "会员姓名（空为散客）")
    private String memberName;

    @Schema(description = "成功时间")
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime eventTime;

    @Schema(description = "业务金额（退款为正数，由类型区分）")
    private BigDecimal amount;

    @Schema(description = "充值赠送金额")
    private BigDecimal giftAmount;

    @Schema(description = "外部资金金额（不含余额与积分）")
    private BigDecimal externalAmount;

    @Schema(description = "积分抵扣或退回折算金额")
    private BigDecimal pointAmount;

    @Schema(description = "原业务操作人ID")
    private Long operatorId;

    @Schema(description = "消费或退款权益面额（含积分）")
    private BigDecimal faceAmount;
    @Schema(description = "本金核销或恢复面额")
    private BigDecimal principalAmount;
    @Schema(description = "赠送核销或恢复面额")
    private BigDecimal giftPaymentAmount;
    @Schema(description = "消费或退款费前收入（充值为0）")
    private BigDecimal grossRevenue;
    @Schema(description = "已确认净收入部分（退款为正数，由类型决定方向）")
    private BigDecimal confirmedNetRevenue;
    @Schema(description = "费后消费净收入（有待确认金额时为空）")
    private BigDecimal netRevenue;
    @Schema(description = "净值待确认的本金及外部金额")
    private BigDecimal pendingAmount;
    @Schema(description = "已确认支付手续费（充值费不重复计消费成本）")
    private BigDecimal channelFee;
}
