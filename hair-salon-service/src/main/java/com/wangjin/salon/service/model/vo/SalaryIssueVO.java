package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@Schema(description = "工资异议记录")
public class SalaryIssueVO {
    @Schema(description = "记录ID")
    private Long id;
    @Schema(description = "原工资单ID")
    private Long costId;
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
