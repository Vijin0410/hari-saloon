package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.time.LocalDateTime;
import java.math.BigDecimal;

@Data
@Schema(description = "关账送审记录")
public class MonthCloseVO {
    @Schema(description = "记录ID")
    private Long id;
    @Schema(description = "版本号")
    private Integer revision;
    @Schema(description = "审核状态")
    private String status;
    @Schema(description = "送审时管理利润")
    private BigDecimal profit;
    @Schema(description = "申请说明")
    private String reason;
    @Schema(description = "申请人ID")
    private Long createBy;
    @Schema(description = "申请时间")
    private LocalDateTime createTime;
    @Schema(description = "复核意见")
    private String reply;
    @Schema(description = "复核人ID")
    private Long reviewBy;
    @Schema(description = "复核时间")
    private LocalDateTime reviewTime;
}
