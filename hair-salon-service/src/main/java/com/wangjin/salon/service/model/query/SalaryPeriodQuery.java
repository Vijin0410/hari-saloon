package com.wangjin.salon.service.model.query;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "本人工资月份")
public class SalaryPeriodQuery {
    @Schema(description = "工资归属月")
    @NotBlank @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])", message = "请选择月份")
    private String period;
}
