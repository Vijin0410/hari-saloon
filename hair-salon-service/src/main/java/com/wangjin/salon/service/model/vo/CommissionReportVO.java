package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.util.List;
@Data
@Schema(description = "员工提成报表")
public class CommissionReportVO {
    @Schema(description = "明细") private List<CommissionRecordVO> records;
    @Schema(description = "业绩面额合计") private BigDecimal faceAmount;
    @Schema(description = "应计提成合计") private BigDecimal commissionAmount;
    @Schema(description = "待处理数量") private Long pendingCount;
    @Schema(description = "已结算金额") private BigDecimal settledAmount;
    @Schema(description = "筛选范围内明细总数") private Long total;
    @Schema(description = "提成金额尚未确定的记录数") private Long unpricedCount;
    @Schema(description = "服务、商品、充值分类汇总") private List<CommissionGroupVO> sources;
    @Schema(description = "按业务日期汇总的趋势") private List<CommissionGroupVO> trend;
    @Schema(description = "按应计提成降序的员工排行，包含退款与更正") private List<CommissionGroupVO> staff;
    @Schema(description = "消费客次，同一订单只计一次")
    private Long visits;
    @Schema(description = "每客次参与的消费金额，暂无客次时为空")
    private BigDecimal averageTicket;
}
