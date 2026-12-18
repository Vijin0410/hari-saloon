package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Schema(description = "团购服务分项")
public class DouyinLineForm {
    @Schema(description = "服务项目ID")
    @NotNull(message = "请选择服务项目") @Positive
    private Long serviceId;
    @Schema(description = "单次预计费前应收")
    @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2)
    private BigDecimal amount;
}
