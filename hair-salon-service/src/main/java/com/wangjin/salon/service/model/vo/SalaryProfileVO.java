package com.wangjin.salon.service.model.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Schema(description = "员工薪酬档版本")
public class SalaryProfileVO {
    @Schema(description = "薪酬档ID")
    private Long id;
    @Schema(description = "生效月份")
    private String effectiveMonth;
    @Schema(description = "计薪方式")
    private String mode;
    @Schema(description = "月度底薪或每小时工资")
    private BigDecimal rate;
    @Schema(description = "月度保底金额")
    private BigDecimal guarantee;
    @Schema(description = "定薪依据")
    private String reason;
    @Schema(description = "停用时间")
    private LocalDateTime voidAt;
}
