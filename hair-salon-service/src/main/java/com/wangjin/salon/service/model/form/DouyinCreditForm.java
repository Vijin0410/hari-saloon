package com.wangjin.salon.service.model.form;

import lombok.Data;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "绑定储值券")
public class DouyinCreditForm {
    @Schema(description = "充值本金")
    @NotNull @DecimalMin("0.01") @Digits(integer=8,fraction=2)
    private java.math.BigDecimal principal;
    @Schema(description = "赠送金额")
    @NotNull @DecimalMin("0") @Digits(integer=8,fraction=2)
    private java.math.BigDecimal gift;
}
