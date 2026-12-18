package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@Schema(description = "撤销团购核销")
public class DouyinCancelForm {
    @Schema(description = "撤销原因")
    @NotBlank(message = "请填写撤销原因") @Size(max = 200, message = "撤销原因不超过200字")
    private String reason;
}
