package com.wangjin.salon.service.model.vo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
@Data
@Schema(description = "员工绩效分组统计")
public class CommissionGroupVO {
    @Schema(description = "分组标识") private String key;
    @Schema(description = "分组名称") private String label;
    @Schema(description = "业绩面额净额，含退款与更正") private BigDecimal faceAmount;
    @Schema(description = "已确定金额的应计提成净额") private BigDecimal commissionAmount;
    @Schema(description = "已结算提成金额") private BigDecimal settledAmount;
    @Schema(description = "台账记录数") private Long recordCount;
    @Schema(description = "待处理记录数") private Long pendingCount;
    @Schema(description = "提成金额尚未确定的记录数") private Long unpricedCount;
    @Schema(description = "消费客次，同一订单只计一次")
    private Long visits;
    @Schema(description = "每客次参与的消费金额，暂无客次时为空")
    private BigDecimal averageTicket;
}
