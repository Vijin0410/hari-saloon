package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "本人工作量及提成汇总")
public class MyWorkReportVO {
    @Schema(description = "参与服务次数（按数量）")
    private long serviceCount;

    @Schema(description = "其中助理次数")
    private long assistantCount;

    @Schema(description = "商品件数")
    private long goodsCount;

    @Schema(description = "商品成交额（退款前）")
    private BigDecimal goodsAmount;

    @Schema(description = "充值笔数")
    private long rechargeCount;

    @Schema(description = "充值本金（撤销前）")
    private BigDecimal rechargeAmount;

    @Schema(description = "已定价净提成")
    private BigDecimal commissionAmount;

    @Schema(description = "其中服务提成")
    private BigDecimal serviceCommission;

    @Schema(description = "其中商品提成")
    private BigDecimal goodsCommission;

    @Schema(description = "其中充值提成")
    private BigDecimal rechargeCommission;

    @Schema(description = "其中已结算")
    private BigDecimal settledAmount;

    @Schema(description = "其中退款冲回")
    private BigDecimal refundAmount;

    @Schema(description = "待定价条数")
    private long unpricedCount;

    @Schema(description = "明细总数")
    private long total;

    @Schema(description = "有工作或提成变动的日期，独立于明细分类和分页")
    private List<MyWorkDayVO> trend;

    @Schema(description = "本人记录")
    private List<MyWorkRecordVO> records;
    @Schema(description = "消费客次，同一订单只计一次")
    private Long visits;
    @Schema(description = "每客次参与的消费金额，暂无客次时为空")
    private BigDecimal averageTicket;
}
