package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.util.List;

@Data
@Schema(description = "本人已发工资")
public class MySalaryVO {
    @Schema(description = "记录ID")
    private Long id;
    @Schema(description = "门店ID")
    private Long storeId;
    @Schema(description = "门店名称")
    private String storeName;
    @Schema(description = "底薪")
    private BigDecimal amount;
    @Schema(description = "保底金额")
    private BigDecimal guarantee;
    @Schema(description = "补贴奖金")
    private BigDecimal bonus;
    @Schema(description = "代扣")
    private BigDecimal deduction;
    @Schema(description = "发放提成快照")
    private BigDecimal paidCommission;
    @Schema(description = "已登记补扣合计")
    private BigDecimal adjustment;
    @Schema(description = "含补扣实发金额")
    private BigDecimal net;
    @Schema(description = "发放时间")
    private LocalDateTime paidAt;
    @Schema(description = "本人异议及答复")
    private List<SalaryIssueVO> issues;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "核实计薪工时")
    private BigDecimal workHours;
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "计薪时薪")
    private BigDecimal hourlyRate;
}
