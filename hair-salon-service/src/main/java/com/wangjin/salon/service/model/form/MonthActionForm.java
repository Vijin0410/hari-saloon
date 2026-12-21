package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "门店月度操作")
public class MonthActionForm {
    @Schema(description = "说明")
    @NotBlank(message = "请填写说明") @Size(max = 255, message = "说明不能超过255字")
    private String reason;
}
