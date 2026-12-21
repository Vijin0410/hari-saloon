package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

@Data
@Schema(description = "人工核定缺规则或人员的原计提")
public class CommissionResolveForm {
    @Schema(description = "核定提成人员ID")
    @NotNull(message = "请选择归属员工") @Positive(message = "请选择归属员工")
    private Long staffId;
    @Schema(description = "本条核定提成")
    @NotNull @DecimalMin("0") @Digits(integer = 9, fraction = 2, message = "请输入非负金额，最多两位小数")
    private BigDecimal amount;
    @Schema(description = "人工核定依据")
    @NotBlank(message = "请填写核定依据") @Size(max = 180, message = "核定依据不能超过180字")
    private String reason;
}
