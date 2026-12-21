package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "费用明细或工资单")
public class MonthCostVO {
    @Schema(description = "凭据ID")
    private Long id;
    @Schema(description = "归属员工ID")
    private Long staffId;
    @Schema(description = "类别")
    private String category;
    @Schema(description = "凭据编号")
    private String evidence;
    @Schema(description = "底薪或成本金额")
    private BigDecimal amount;
    @Schema(description = "保底金额")
    private BigDecimal guarantee;
    @Schema(description = "补贴奖金")
    private BigDecimal bonus;
    @Schema(description = "代扣")
    private BigDecimal deduction;
    @Schema(description = "额外雇主成本")
    private BigDecimal employer;
    @Schema(description = "人员姓名")
    private String staffName;
    @Schema(description = "计提金额")
    private BigDecimal commission;
    @Schema(description = "发放提成快照")
    private BigDecimal paidCommission;
    @Schema(description = "应发工资")
    private BigDecimal gross;
    @Schema(description = "实发工资")
    private BigDecimal net;
    @Schema(description = "未月结条数")
    private Long pending;
    @Schema(description = "发放登记时间")
    private LocalDateTime paidAt;
    @Schema(description = "关联提成结算单号")
    private String settlementIds;
    @Schema(description = "最新提成结算单号")
    private String currentSettlementIds;
    @Schema(description = "累计工资补扣")
    private BigDecimal adjustment;
    @Schema(description = "保底后待处理提成差额")
    private BigDecimal difference;
    @Schema(description = "最近核定的提成总额")
    private BigDecimal verifiedCommission;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "计薪时使用的薪酬档ID")
    private Long profileId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "核实计薪工时")
    private BigDecimal workHours;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "计薪时薪")
    private BigDecimal hourlyRate;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "跨店分摊组ID")
    private Long allocationId;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "门店分摊权重")
    private Integer allocationWeight;
    @JsonIgnore
    @Schema(description = "内部汇总归属门店ID", hidden = true)
    private Long storeId;
}
