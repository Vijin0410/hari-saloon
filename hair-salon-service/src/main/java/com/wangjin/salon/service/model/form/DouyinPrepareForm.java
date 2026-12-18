package com.wangjin.salon.service.model.form;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import jakarta.validation.constraints.*;

@Data
@lombok.ToString(onlyExplicitlyIncluded = true)
@Schema(description = "团购验券准备")
public class DouyinPrepareForm {
    @Schema(description = "门店ID")
    @NotNull @Positive
    private Long storeId;

    @Schema(description = "手输券码")
    @NotBlank @Pattern(regexp = "[0-9]{6,32}", message = "请输入6至32位数字券码")
    private String code;
}
