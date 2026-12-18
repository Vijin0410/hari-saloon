package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "经营汇总（消费与资金分开）")
public class FinanceSummaryVO {

    @Schema(description = "成功消费订单数")
    private Long orderCount;

    @Schema(description = "成功充值笔数")
    private Long rechargeCount;

    @Schema(description = "成功退款笔数")
    private Long refundCount;

    @Schema(description = "消费会员数")
    private Long memberCount;

    @Schema(description = "新增会员数")
    private Long newMemberCount;

    @Schema(description = "消费实收（含会员余额，不含积分）")
    private BigDecimal consumptionAmount;

    @Schema(description = "成功资金退款（含余额退回）")
    private BigDecimal refundAmount;

    @Schema(description = "消费实收减当期成功退款")
    private BigDecimal netConsumption;

    @Schema(description = "充值本金（预收款）")
    private BigDecimal rechargeAmount;

    @Schema(description = "充值赠送（单列）")
    private BigDecimal rechargeGift;

    @Schema(description = "成功退卡及充值撤销的外部退款本金（不冲减消费收入）")
    private BigDecimal rechargeRefundAmount;

    @Schema(description = "外部收款（消费加充值，不含余额和积分）")
    private BigDecimal externalInflow;

    @Schema(description = "外部退款（不含余额退回）")
    private BigDecimal externalRefund;

    @Schema(description = "外部收款减外部退款")
    private BigDecimal netCashflow;

    @Schema(description = "积分抵扣折算金额")
    private BigDecimal pointAmount;

    @Schema(description = "期初本金账面余额（按会员归属门店流水累计）")
    private BigDecimal principalOpening;

    @Schema(description = "期间本金流水净变动")
    private BigDecimal principalChange;

    @Schema(description = "期末本金账面余额（含人工调整等全部本金变动）")
    private BigDecimal principalClosing;

    @Schema(description = "期初赠送面额（包含冻结部分）")
    private BigDecimal giftOpening;
    @Schema(description = "期间赠送面额净变动")
    private BigDecimal giftChange;
    @Schema(description = "期末赠送面额（包含冻结部分）")
    private BigDecimal giftClosing;
    @Schema(description = "期初冻结赠送面额")
    private BigDecimal frozenOpening;
    @Schema(description = "期间冻结赠送净变动")
    private BigDecimal frozenChange;
    @Schema(description = "期末冻结赠送面额")
    private BigDecimal frozenClosing;
    @Schema(description = "期初可用面额（本金加赠送减冻结）")
    private BigDecimal availableOpening;
    @Schema(description = "期间可用面额净变动")
    private BigDecimal availableChange;
    @Schema(description = "期末可用面额（本金加赠送减冻结）")
    private BigDecimal availableClosing;

    @Schema(description = "业务明细指纹（用于检测日结后补入数据）")
    private String fingerprint;

    @Schema(description = "消费权益面额（含积分，退款前）")
    private BigDecimal faceAmount;
    @Schema(description = "成功退款权益面额（含积分）")
    private BigDecimal refundFaceAmount;
    @Schema(description = "本金核销减本金恢复")
    private BigDecimal principalConsumed;
    @Schema(description = "赠送核销减赠送恢复")
    private BigDecimal giftConsumed;
    @Schema(description = "费前消费收入（已扣当期收入退款）")
    private BigDecimal grossRevenue;
    @Schema(description = "已确认部分消费净收入（已扣当期收入退款）")
    private BigDecimal confirmedNetRevenue;
    @Schema(description = "费后消费净收入（有待确认项时为空）")
    private BigDecimal netRevenue;
    @Schema(description = "净值待确认的本金及外部金额")
    private BigDecimal pendingAmount;
    @Schema(description = "已确认消费及充值渠道手续费")
    private BigDecimal channelFee;
    @Schema(description = "平台已对账交易净额（收款，退款另列）")
    private BigDecimal reconciledTransactionNet;
    @Schema(description = "平台待对账支付金额")
    private BigDecimal unreconciledAmount;
    @Schema(description = "已匹配平台结算到账金额；缺账单时为空")
    private BigDecimal platformSettleAmount;
    @Schema(description = "已匹配银行到账金额；缺凭证时为空")
    private BigDecimal bankSettleAmount;
    @Schema(description = "按银行到账日期单列的抖音手工核对金额")
    private BigDecimal douyinReceived = BigDecimal.ZERO;
    @Schema(description = "按核销日期统计的抖音未结预计应收")
    private BigDecimal douyinPending = BigDecimal.ZERO;
}
