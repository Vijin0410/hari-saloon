package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "月度差额凭据")
public class MonthAdjustmentVO {
    @Schema(description = "记录ID")
    private Long id;
    @Schema(description = "原工资单ID")
    private Long costId;
    @Schema(description = "调整类别")
    private String kind;
    @Schema(description = "凭据编号")
    private String evidence;
    @Schema(description = "调整金额")
    private BigDecimal amount;
    @Schema(description = "本次核定提成总额")
    private BigDecimal commission;
    @Schema(description = "本次提成结算单号")
    private String settlementIds;
    @Schema(description = "申请说明")
    private String reason;
    @Schema(description = "申请人ID")
    private Long createBy;
    @Schema(description = "申请时间")
    private LocalDateTime createTime;
    @JsonIgnore
    @Schema(description = "内部汇总归属门店ID", hidden = true)
    private Long storeId;
}
